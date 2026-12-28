"""Groq Chat Completions adapter for the approved text models."""

import asyncio
from contextlib import aclosing
from email.utils import parsedate_to_datetime
import json
import logging
import math
from random import random
from time import monotonic, time
from uuid import uuid4

import httpx
from jsonschema import Draft202012Validator

from .gemini_types import Failure, GatewayError, GenerationResult, StreamEvent, Usage


GROQ_URL = "https://api.groq.com/openai/v1/chat/completions"
TRANSIENT = {Failure.CONNECTION, Failure.TRANSIENT}
logger = logging.getLogger(__name__)


def retry_seconds(value):
    if not value:
        return None
    try:
        delay = float(value)
    except ValueError:
        try:
            delay = parsedate_to_datetime(value).timestamp() - time()
        except (TypeError, ValueError, OverflowError):
            return None
    return max(0, delay) if math.isfinite(delay) else None


def status_failure(status):
    if status == 429:
        return Failure.QUOTA
    if status in (401, 403):
        return Failure.AUTH
    if status in (408, 500, 502, 503, 504):
        return Failure.TRANSIENT
    if status == 404:
        return Failure.UNAVAILABLE
    return Failure.INVALID_REQUEST


def usage_from(value):
    if not isinstance(value, dict):
        return None
    details = value.get("completion_tokens_details") or {}
    counts = (value.get("prompt_tokens", 0), value.get("completion_tokens", 0), details.get("reasoning_tokens", 0))
    return Usage(*counts) if all(type(count) is int and count >= 0 for count in counts) else None


def guard_chunk(text, secret):
    if secret in text:
        raise GatewayError(Failure.INVALID_RESPONSE)
    for length in range(min(len(text), len(secret) - 1), 0, -1):
        if text.endswith(secret[:length]):
            return text[:-length], text[-length:]
    return text, ""


class GroqProvider:
    def __init__(self, key, *, free_confirmed=False, timeout=30, retries=1):
        self._key = key
        self.configured = bool(key and free_confirmed)
        self.timeout = timeout
        self.retries = retries
        self.cooldown_until = 0.0
        self.client = httpx.AsyncClient(timeout=timeout, trust_env=False, follow_redirects=False,
                                        limits=httpx.Limits(max_connections=8, max_keepalive_connections=4))

    async def close(self):
        await self.client.aclose()

    async def generate(self, request, model):
        async with aclosing(self._run(request, model, False)) as stream:
            async for event in stream:
                if event.result:
                    return event.result
        raise GatewayError(Failure.INVALID_RESPONSE)

    async def stream(self, request, model):
        async with aclosing(self._run(request, model, True)) as stream:
            async for event in stream:
                yield event

    def _payload(self, request, model, streaming):
        if not self.configured:
            raise GatewayError(Failure.CONFIG)
        if request.images or (streaming and request.schema):
            raise GatewayError(Failure.UNSUPPORTED)
        if self._key in request.prompt or self._key in request.instructions:
            raise GatewayError(Failure.INVALID_REQUEST)
        payload = {"model": model, "include_reasoning": False, "stream": streaming,
                   "messages": [{"role": "system", "content": request.instructions},
                                {"role": "user", "content": request.prompt}],
                   "max_completion_tokens": request.max_output_tokens or 2048,
                   "reasoning_effort": "medium" if model.endswith("120b") else "low"}
        if request.temperature is not None:
            payload["temperature"] = request.temperature
        if request.schema is not None:
            payload["response_format"] = {"type": "json_schema", "json_schema": {
                "name": "daily_learn_result", "strict": False, "schema": request.schema,
            }}
        return payload

    async def _run(self, request, model, streaming):
        payload = self._payload(request, model, streaming)
        request_id = uuid4().hex
        try:
            async with asyncio.timeout(self.timeout):
                for attempt in range(1, self.retries + 2):
                    if (remaining := self.cooldown_until - monotonic()) > 0:
                        raise GatewayError(Failure.QUOTA, remaining)
                    emitted = False
                    started = monotonic()
                    try:
                        async with aclosing(self._complete(request, payload, request_id, attempt)) as events:
                            async for event in events:
                                if event.result is not None:
                                    tokens = event.result.usage
                                    logger.info("groq_complete model=%s id=%s total_ms=%d input=%s output=%s attempts=%d",
                                                model, request_id, round((monotonic() - started) * 1000),
                                                tokens.input_tokens if tokens else None,
                                                tokens.output_tokens if tokens else None, attempt)
                                emitted = emitted or bool(event.text)
                                yield event
                        return
                    except GatewayError as error:
                        if emitted or error.category not in TRANSIENT or attempt > self.retries:
                            raise
                        await asyncio.sleep((0.25 + random() * 0.2) * (2 ** (attempt - 1)))
        except TimeoutError:
            raise GatewayError(Failure.DEADLINE) from None

    async def _complete(self, request, payload, request_id, attempt):
        headers = {"Authorization": f"Bearer {self._key}"}
        chunks = []
        started = monotonic()
        try:
            async with self.client.stream("POST", GROQ_URL, headers=headers, json=payload) as response:
                if response.status_code != 200:
                    failure = status_failure(response.status_code)
                    retry = retry_seconds(response.headers.get("Retry-After"))
                    if failure == Failure.QUOTA:
                        self.cooldown_until = max(self.cooldown_until, monotonic() + (retry if retry else 1))
                    raise GatewayError(failure, retry)
                if payload["stream"]:
                    end = False
                    finish = None
                    usage = None
                    pending = ""
                    async for line in response.aiter_lines():
                        if not line.startswith("data:"):
                            continue
                        data = line[5:].strip()
                        if data == "[DONE]":
                            end = True
                            break
                        event = json.loads(data)
                        usage = usage_from(event.get("usage") or (event.get("x_groq") or {}).get("usage")) or usage
                        if not event.get("choices"):
                            continue
                        choice = event["choices"][0]
                        finish = choice.get("finish_reason") or finish
                        delta = choice.get("delta", {}).get("content")
                        if delta:
                            if not isinstance(delta, str):
                                raise GatewayError(Failure.INVALID_RESPONSE)
                            safe, pending = guard_chunk(pending + delta, self._key)
                            if not chunks and safe:
                                logger.info("groq_first_token model=%s id=%s elapsed_ms=%d",
                                            payload["model"], request_id, round((monotonic() - started) * 1000))
                            if safe:
                                chunks.append(safe)
                                yield StreamEvent(text=safe)
                    if not end:
                        raise GatewayError(Failure.CONNECTION)
                    if pending and finish == "stop":
                        chunks.append(pending)
                        yield StreamEvent(text=pending)
                    content = "".join(chunks)
                else:
                    raw = await response.aread()
                    result = json.loads(raw)
                    choice = result["choices"][0]
                    finish = choice["finish_reason"]
                    content = choice["message"]["content"]
                    usage = usage_from(result.get("usage"))
        except httpx.RequestError:
            raise GatewayError(Failure.CONNECTION) from None
        except (ValueError, IndexError, TypeError, AttributeError, KeyError):
            raise GatewayError(Failure.INVALID_RESPONSE) from None
        if finish == "content_filter":
            raise GatewayError(Failure.SAFETY)
        if finish != "stop" or not isinstance(content, str) or not content.strip() or self._key in content:
            raise GatewayError(Failure.INVALID_RESPONSE)
        try:
            value = json.loads(content) if request.schema is not None else content
            if request.schema is not None and not Draft202012Validator(request.schema).is_valid(value):
                raise ValueError
        except (TypeError, ValueError, RecursionError):
            raise GatewayError(Failure.INVALID_RESPONSE) from None
        yield StreamEvent(result=GenerationResult(content, value, payload["model"], usage, request_id, attempt))
