"""Async Gemini Developer API transport. Raw provider errors stay private."""
import base64
from datetime import datetime, timezone
from email.utils import parsedate_to_datetime
import json
import re

import httpx

from .gemini_types import CATALOG, Chunk, Failure, GatewayError, Usage

API_BASE = "https://generativelanguage.googleapis.com/v1beta/models"
MAX_WIRE_BYTES = 2_000_000
VERSION = re.compile(r"[a-z][a-z0-9.-]{0,100}\Z")


def _json(raw):
    try:
        value = json.loads(raw)
    except (ValueError, RecursionError):
        raise GatewayError(Failure.INVALID_RESPONSE) from None
    if not isinstance(value, dict):
        raise GatewayError(Failure.INVALID_RESPONSE)
    return value


def payload_for(request, model, output_tokens, thinking, temperature):
    parts = [{"text": request.prompt}]
    parts.extend({"inlineData": {"mimeType": image.mime_type, "data": base64.b64encode(image.data).decode("ascii")}}
                 for image in request.images)
    config = {"maxOutputTokens": output_tokens}
    if thinking in model.thinking:
        config["thinkingConfig"] = {"thinkingLevel": thinking.upper()}
    if temperature is not None:
        config["temperature"] = temperature
    if request.schema is not None:
        config.update(responseMimeType="application/json", responseJsonSchema=request.schema)
    payload = {"contents": [{"role": "user", "parts": parts}], "generationConfig": config}
    if request.instructions:
        payload["systemInstruction"] = {"parts": [{"text": request.instructions}]}
    return payload


def _retry_after(header, details):
    if header:
        try:
            return float(int(header)) if header.isascii() and header.isdecimal() else max(
                0, (parsedate_to_datetime(header).astimezone(timezone.utc) - datetime.now(timezone.utc)).total_seconds()
            )
        except (ValueError, TypeError, OverflowError):
            pass
    for item in details:
        if item.get("@type") == "type.googleapis.com/google.rpc.RetryInfo":
            delay = item.get("retryDelay")
            if isinstance(delay, str) and re.fullmatch(r"[0-9]{1,8}(?:\.[0-9]{1,9})?s", delay):
                return float(delay[:-1])
    return None


def http_failure(status, headers, raw):
    try:
        error = _json(raw).get("error", {})
    except GatewayError:
        error = {}
    return _provider_failure(status, headers, error)


def _provider_failure(status, headers, error):
    error = error if isinstance(error, dict) else {}
    error_status = error.get("status")
    details = error.get("details")
    details = [item for item in details if isinstance(item, dict)] if isinstance(details, list) else []
    retry_after = _retry_after(headers.get("retry-after"), details)
    if status == 429 or error_status == "RESOURCE_EXHAUSTED" or any(
        item.get("@type") == "type.googleapis.com/google.rpc.QuotaFailure" for item in details
    ):
        for item in details:
            violations = item.get("violations")
            if item.get("@type") == "type.googleapis.com/google.rpc.QuotaFailure" and isinstance(violations, list):
                for violation in violations:
                    if isinstance(violation, dict) and any(
                        label in str(violation.get(field, "")).lower()
                        for field in ("quotaId", "quotaMetric") for label in ("perday", "per_day", "daily")
                    ):
                        retry_after = max(86_400, retry_after or 0)
        return GatewayError(Failure.QUOTA, retry_after)
    if status in (401, 403) or error_status in ("UNAUTHENTICATED", "PERMISSION_DENIED") or any(
        isinstance(item.get("reason"), str) and item["reason"].startswith("API_KEY_") for item in details
    ):
        return GatewayError(Failure.AUTH)
    if status == 404 or error_status == "NOT_FOUND":
        return GatewayError(Failure.UNAVAILABLE, retry_after)
    if status in (408, 500, 502, 503, 504) or error_status in ("DEADLINE_EXCEEDED", "INTERNAL", "UNAVAILABLE"):
        return GatewayError(Failure.TRANSIENT, retry_after)
    if 400 <= status < 500:
        return GatewayError(Failure.INVALID_REQUEST)
    return GatewayError(Failure.INVALID_RESPONSE)


def _chunk(data, model_id):
    if "error" in data:
        error = data["error"]
        code = error.get("code") if isinstance(error, dict) else None
        raise _provider_failure(code if type(code) is int else 0, {}, error)
    feedback = data.get("promptFeedback")
    if isinstance(feedback, dict) and feedback.get("blockReason") not in (None, "BLOCK_REASON_UNSPECIFIED"):
        raise GatewayError(Failure.SAFETY)
    metadata = data.get("usageMetadata")
    usage = None
    if isinstance(metadata, dict):
        counts = [metadata.get(key, 0) for key in ("promptTokenCount", "candidatesTokenCount", "thoughtsTokenCount")]
        if all(type(count) is int and 0 <= count <= 10**9 for count in counts):
            usage = Usage(*counts)
    version = data.get("modelVersion")
    if not isinstance(version, str) or not VERSION.fullmatch(version):
        version = None
    if version and not (version == model_id or version.startswith(model_id + "-")):
        raise GatewayError(Failure.UNAVAILABLE)
    candidates = data.get("candidates", [])
    if candidates == [] and usage is not None:
        return Chunk(usage=usage, model_version=version)
    if not isinstance(candidates, list) or len(candidates) != 1 or not isinstance(candidates[0], dict):
        raise GatewayError(Failure.INVALID_RESPONSE)
    candidate = candidates[0]
    finish = candidate.get("finishReason")
    if finish in ("SAFETY", "RECITATION", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII", "MODEL_ARMOR",
                  "LANGUAGE", "IMAGE_SAFETY", "IMAGE_PROHIBITED_CONTENT", "IMAGE_RECITATION"):
        raise GatewayError(Failure.SAFETY)
    if finish not in (None, "FINISH_REASON_UNSPECIFIED", "STOP"):
        raise GatewayError(Failure.INVALID_RESPONSE)
    content = candidate.get("content", {})
    parts = content.get("parts", []) if isinstance(content, dict) else None
    if not isinstance(parts, list) or any(not isinstance(part, dict) for part in parts):
        raise GatewayError(Failure.INVALID_RESPONSE)
    output = [part.get("text") for part in parts if part.get("thought") is not True]
    if any(not isinstance(part, str) for part in output):
        raise GatewayError(Failure.INVALID_RESPONSE)
    return Chunk("".join(output), usage, finish == "STOP", version)


async def _bounded_bytes(response):
    size = 0
    async for block in response.aiter_bytes():
        size += len(block)
        if size > MAX_WIRE_BYTES:
            raise GatewayError(Failure.INVALID_RESPONSE)
        yield block


async def _sse(response):
    buffer = b""
    lines = []
    async for block in _bounded_bytes(response):
        buffer += block
        while b"\n" in buffer:
            line, buffer = buffer.split(b"\n", 1)
            line = line.rstrip(b"\r")
            if not line and lines:
                yield _json(b"\n".join(lines))
                lines.clear()
            elif line.startswith(b"data:"):
                lines.append(line[5:].lstrip(b" "))
    if lines or buffer.strip():
        raise GatewayError(Failure.TRANSIENT)


class GeminiTransport:
    def __init__(self, http_transport=None):
        self.http_transport = http_transport

    async def exchange(self, model, credential, payload, *, streaming, timeout):
        if model not in CATALOG:
            raise GatewayError(Failure.UNSUPPORTED)
        method = "streamGenerateContent?alt=sse" if streaming else "generateContent"
        try:
            async with httpx.AsyncClient(transport=self.http_transport, timeout=timeout, trust_env=False,
                                         follow_redirects=False) as client:
                async with client.stream("POST", f"{API_BASE}/{model}:{method}", json=payload, headers={
                    "x-goog-api-key": credential.key,
                    "Accept": "text/event-stream" if streaming else "application/json",
                }) as response:
                    if response.status_code != 200:
                        # Error categories and headers are allowed out of the transport, never the body.
                        raw = b""
                        try:
                            async for block in _bounded_bytes(response):
                                raw += block
                                if len(raw) > 16_384:
                                    break
                        except (httpx.RequestError, GatewayError):
                            pass
                        raise http_failure(response.status_code, response.headers, raw)
                    if streaming:
                        async for value in _sse(response):
                            yield _chunk(value, model)
                    else:
                        raw = b"".join([block async for block in _bounded_bytes(response)])
                        yield _chunk(_json(raw), model)
        except httpx.RequestError:
            raise GatewayError(Failure.CONNECTION) from None
