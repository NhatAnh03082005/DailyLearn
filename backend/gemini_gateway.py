"""Shared Gemini gateway. Scheduling and quotas are process-local and thread-safe."""
import asyncio
from contextlib import aclosing
from dataclasses import dataclass
import json
import logging
import math
import random
from threading import Lock
from time import monotonic
from uuid import uuid4

from jsonschema import Draft202012Validator
from jsonschema.exceptions import SchemaError

from .gemini_config import Credential, Settings
from .gemini_policy import Circuit, Quota
from .gemini_transport import GeminiTransport, payload_for
from .gemini_types import CATALOG, FEATURES, Failure, GatewayError, GenerationResult, StreamEvent

LOGGER = logging.getLogger("dailylearn.gemini")
RETRYABLE = frozenset((Failure.TRANSIENT, Failure.CONNECTION, Failure.UNAVAILABLE))
IMAGE_TYPES = frozenset(("image/png", "image/jpeg", "image/webp"))
MAX_RESPONSE_CHARS = 1_000_000


@dataclass(frozen=True)
class Attempt:
    credential: Credential
    model: str
    circuits: list[tuple[str, Circuit, int]]
    number: int
    reason: str


def _contains_schema_ref(value):
    if isinstance(value, dict):
        # Property names are data within the properties map, not schema keywords.
        return any(key in ("$ref", "$dynamicRef", "$recursiveRef") or
                   (_contains_schema_ref(item) if key != "properties" or not isinstance(item, dict)
                    else any(_contains_schema_ref(schema) for schema in item.values()))
                   for key, item in value.items())
    return isinstance(value, list) and any(_contains_schema_ref(item) for item in value)


def _strict_json(text):
    def unique(pairs):
        value = dict(pairs)
        if len(value) != len(pairs):
            raise ValueError
        return value

    def invalid_constant(_):
        raise ValueError

    return json.loads(text, object_pairs_hook=unique, parse_constant=invalid_constant)


class GeminiGateway:
    def __init__(self, settings: Settings, transport=None, *, live_authorized=False, allow_paid=False,
                 clock=monotonic, sleep=asyncio.sleep, rng=None):
        self.settings = settings
        self.transport = transport or GeminiTransport()
        self.live_allowed = live_authorized and (settings.free_only or allow_paid)
        self.credentials = tuple(item for item in settings.credentials if item.enabled and item.project == settings.project)
        self._secrets = tuple(item.key for item in settings.credentials)
        self._lookahead = max(map(len, self._secrets), default=1) - 1
        self.clock = clock
        self.sleep = sleep
        self.rng = rng or random.SystemRandom()
        self.lock = Lock()
        self.cursor = 0
        self.model_circuits = {name: Circuit() for name in settings.models}
        self.credential_circuits = {item.alias: Circuit() for item in self.credentials}
        self.project_circuit = Circuit()
        self.app_quota = Quota(settings.app_limits)
        self.project_quota = Quota(settings.project_limits)
        self.auth_blocked = False
        self._metrics = dict(total=0, success=0, failed=0, rate_limited=0, retries=0, attempts=0, transitions=0,
                             active=0, latency_total_ms=0, latency_max_ms=0)

    @property
    def configured(self):
        return bool(self.credentials and self.live_allowed)

    def metrics(self):
        with self.lock:
            return dict(self._metrics)

    async def generate(self, request, *, model=None):
        async with aclosing(self._run(request, streaming=False, model_override=model)) as events:
            async for event in events:
                if event.result is not None:
                    return event.result
        raise GatewayError(Failure.INVALID_RESPONSE)

    async def stream(self, request):
        async with aclosing(self._run(request, streaming=True)) as events:
            async for event in events:
                yield event

    def _validate(self, request, streaming, model_override=None):
        if not self.credentials or not self.live_allowed:
            raise GatewayError(Failure.CONFIG)
        if request.feature not in FEATURES or not isinstance(request.prompt, str) or not request.prompt.strip():
            raise GatewayError(Failure.INVALID_REQUEST)
        if (not isinstance(request.instructions, str) or len(request.images) > 4 or
                any(img.mime_type not in IMAGE_TYPES or not isinstance(img.data, bytes) or
                    not 0 < len(img.data) <= 2_000_000 for img in request.images) or
                sum(len(img.data) for img in request.images) > 6_000_000):
            raise GatewayError(Failure.INVALID_REQUEST)
        output = self.settings.max_output_tokens if request.max_output_tokens is None else request.max_output_tokens
        temperature = self.settings.temperature if request.temperature is None else request.temperature
        if (type(output) is not int or not 1 <= output <= self.settings.max_output_tokens or
                (temperature is not None and (type(temperature) not in (float, int) or not math.isfinite(temperature)
                                              or not 0 <= temperature <= 2))):
            raise GatewayError(Failure.INVALID_REQUEST)
        schema = request.schema
        schema_json = ""
        validator = None
        try:
            if schema is not None:
                if not isinstance(schema, dict) or _contains_schema_ref(schema):
                    raise ValueError
                schema_json = json.dumps(schema, allow_nan=False)
                if len(schema_json) > 24_000:
                    raise ValueError
                Draft202012Validator.check_schema(schema)
                validator = Draft202012Validator(schema)
            serialized = request.prompt + request.instructions + schema_json
            if self._has_secret(serialized):
                raise ValueError
            # Conservative local admission estimate, not a provider token count.
            tokens = len(serialized.encode("utf-8")) + 256 + 8192 * len(request.images)
        except (ValueError, TypeError, RecursionError, SchemaError):
            raise GatewayError(Failure.INVALID_REQUEST) from None
        if model_override is not None:
            if model_override not in self.settings.models:
                raise GatewayError(Failure.UNSUPPORTED)
            candidates = (model_override,)
        else:
            candidates = self.settings.models if self.settings.fallback else self.settings.models[:1]
        eligible = []
        for name in candidates:
            model = CATALOG.get(name)
            if (model and (not self.settings.free_only or model.free)
                    and (not request.images or model.image)
                    and (schema is None or model.structured) and (not streaming or model.streaming)
                    and output <= model.output_tokens and tokens + (output if model.unified else 0) <= model.input_tokens):
                eligible.append(name)
        if not eligible:
            raise GatewayError(Failure.UNSUPPORTED)
        return eligible, tokens, output, temperature, validator

    def _has_secret(self, text):
        return any(secret in text for secret in self._secrets)

    def _enter(self):
        with self.lock:
            if self.auth_blocked:
                raise GatewayError(Failure.AUTH)
            if self._metrics["active"] >= min(self.settings.app_limits.concurrency,
                                              self.settings.project_limits.concurrency):
                raise GatewayError(Failure.OVERLOAD)
            self._metrics["active"] += 1

    def _state_change(self, circuit, before, name, attempt, request_id, feature):
        if circuit.state != before:
            self._metrics["transitions"] += 1
            LOGGER.info("gemini_circuit", extra={
                "request_id": request_id, "feature": feature, "model_id": attempt.model,
                "credential_id": attempt.credential.alias, "circuit": name,
                "state_from": before, "state_to": circuit.state,
            })

    def _reserve(self, model, tokens, number, reason, request_id, feature, preferred):
        with self.lock:
            now = self.clock()
            if self.auth_blocked:
                raise GatewayError(Failure.AUTH)
            if not self.project_circuit.eligible(now, self.settings):
                raise GatewayError(Failure.CONNECTION)
            model_circuit = self.model_circuits[model]
            if not model_circuit.eligible(now, self.settings):
                return None
            credential = preferred
            if credential is not None and not self.credential_circuits[credential.alias].eligible(now, self.settings):
                credential = None
            if credential is None:
                indices = ((self.cursor + offset) % len(self.credentials) for offset in range(len(self.credentials)))
                choice = next((i for i in indices if self.credential_circuits[self.credentials[i].alias]
                               .eligible(now, self.settings)), None)
                if choice is None:
                    raise GatewayError(Failure.CONNECTION)
                credential = self.credentials[choice]
            else:
                choice = None
            self.app_quota.check(now, tokens)
            self.project_quota.check(now, tokens)
            self.app_quota.reserve(now, tokens)
            self.project_quota.reserve(now, tokens)
            if choice is not None:
                self.cursor = (choice + 1) % len(self.credentials)
            self._metrics["attempts"] += 1
            self._metrics["retries"] += int(number > 1)
            booked = []
            attempt = Attempt(credential, model, booked, number, reason)
            for name, circuit in (("project", self.project_circuit), ("model", model_circuit),
                                  ("credential", self.credential_circuits[credential.alias])):
                before = circuit.state
                booked.append((name, circuit, circuit.acquire()))
                self._state_change(circuit, before, name, attempt, request_id, feature)
            return attempt

    def _finish_attempt(self, attempt, request_id, feature, started, error, usage, version):
        category = error.category if error is not None else None
        with self.lock:
            now = self.clock()
            if category == Failure.QUOTA:
                self.app_quota.block(now, error.retry_after)
                self.project_quota.block(now, error.retry_after)
            if category == Failure.AUTH:
                # Scope is deliberately sticky until operator action/restart.
                self.auth_blocked = True
            for name, circuit, ticket in attempt.circuits:
                if category is None:
                    outcome = "success"
                elif (name == "model" and category in (Failure.TRANSIENT, Failure.UNAVAILABLE)) or (
                        name in ("project", "credential") and category == Failure.CONNECTION):
                    outcome = "failure"
                else:
                    outcome = "neutral"
                before = circuit.state
                circuit.finish(ticket, outcome, now, self.settings, immediate=category == Failure.UNAVAILABLE,
                               retry_after=error.retry_after if error is not None else None)
                self._state_change(circuit, before, name, attempt, request_id, feature)
        LOGGER.info("gemini_attempt", extra={
            "request_id": request_id, "feature": feature, "model_id": attempt.model, "model_version": version,
            "credential_id": attempt.credential.alias, "attempt": attempt.number,
            "retry_count": attempt.number - 1, "fallback_reason": attempt.reason,
            "latency_ms": round((self.clock() - started) * 1000),
            "category": category.value if category is not None else "success",
            "input_tokens": usage.input_tokens if usage is not None else None,
            "output_tokens": usage.output_tokens if usage is not None else None,
            "thinking_tokens": usage.thinking_tokens if usage is not None else None,
        })

    async def _read(self, iterator, deadline, request_deadline):
        remaining = deadline - self.clock()
        if remaining <= 0:
            raise GatewayError(Failure.DEADLINE if self.clock() >= request_deadline else Failure.CONNECTION)
        try:
            async with asyncio.timeout(remaining):
                result = await anext(iterator)
        except TimeoutError:
            raise GatewayError(Failure.DEADLINE if self.clock() >= request_deadline else Failure.CONNECTION) from None
        if self.clock() >= deadline:
            raise GatewayError(Failure.DEADLINE if self.clock() >= request_deadline else Failure.CONNECTION)
        return result

    async def _backoff(self, deadline, retries, retry_after):
        with self.lock:
            cap = min(self.settings.backoff_max, self.settings.backoff_initial * 2 ** (retries - 1))
            delay = max(self.rng.uniform(0, cap), retry_after or 0)
        if self.clock() + delay >= deadline:
            raise GatewayError(Failure.DEADLINE)
        await asyncio.wait_for(self.sleep(delay), timeout=max(deadline - self.clock(), 0.000001))
        if self.clock() >= deadline:
            raise GatewayError(Failure.DEADLINE)

    async def _run(self, request, streaming, model_override=None):
        request_id = uuid4().hex
        started = self.clock()
        deadline = started + self.settings.deadline
        with self.lock:
            self._metrics["total"] += 1
        active = False
        success = False
        rate_limited = False
        try:
            models, tokens, output, temperature, validator = self._validate(request, streaming, model_override)
            self._enter()
            active = True
            sent = False
            count = 0
            previous = None
            credential = None
            for index, model in enumerate(models):
                retries = 0
                payload = payload_for(request, CATALOG[model], output, self.settings.thinking, temperature)
                while count < self.settings.max_attempts:
                    if self.clock() >= deadline:
                        raise GatewayError(Failure.DEADLINE)
                    reason = (previous.category.value if previous else "explicit_model" if model_override else
                              "priority" if model == self.settings.models[0] else "capability_or_policy")
                    attempt = self._reserve(model, tokens, count + 1, reason, request_id, request.feature, credential)
                    if attempt is None:
                        previous = GatewayError(Failure.UNAVAILABLE)
                        break
                    count += 1
                    credential = attempt.credential
                    attempt_started = self.clock()
                    attempt_deadline = min(deadline, attempt_started + self.settings.request_timeout)
                    usage, version = None, None
                    buffer, text_parts = "", []
                    size, done = 0, False
                    error = GatewayError(Failure.CANCELLED)  # Neutral circuit if the consumer ends the stream.
                    try:
                        iterator = self.transport.exchange(model, credential, payload, streaming=streaming,
                                                           timeout=attempt_deadline - attempt_started)
                        async with aclosing(iterator):
                            while True:
                                try:
                                    chunk = await self._read(iterator, attempt_deadline, deadline)
                                except StopAsyncIteration:
                                    break
                                version = chunk.model_version or version
                                if version and self._has_secret(version):
                                    version = None
                                usage = chunk.usage or usage
                                done = done or chunk.done
                                size += len(chunk.text)
                                if size > MAX_RESPONSE_CHARS:
                                    raise GatewayError(Failure.INVALID_RESPONSE)
                                if chunk_encoding_invalid(chunk.text):
                                    raise GatewayError(Failure.INVALID_RESPONSE)
                                if chunk.text:
                                    text_parts.append(chunk.text)
                                if streaming and validator is None:
                                    buffer += chunk.text
                                    if self._has_secret(buffer):
                                        raise GatewayError(Failure.SAFETY)
                                    end = len(buffer) - self._lookahead
                                    if end > 0:
                                        piece, buffer = buffer[:end], buffer[end:]
                                        sent = True
                                        yield StreamEvent(piece)
                        text = "".join(text_parts)
                        if self._has_secret(text):
                            raise GatewayError(Failure.SAFETY)
                        if not done:
                            raise GatewayError(Failure.TRANSIENT)
                        if not text.strip() or chunk_encoding_invalid(text):
                            raise GatewayError(Failure.INVALID_RESPONSE)
                        value = None
                        if validator is not None:
                            try:
                                value = _strict_json(text)
                                if not validator.is_valid(value):
                                    raise ValueError
                                encoded = json.dumps(value, ensure_ascii=False)
                                if self._has_secret(encoded):
                                    raise GatewayError(Failure.SAFETY)
                                if chunk_encoding_invalid(encoded):
                                    raise ValueError
                            except (ValueError, RecursionError):
                                raise GatewayError(Failure.INVALID_RESPONSE) from None
                        error = None
                    except GatewayError as failure:
                        error = GatewayError(failure.category, failure.retry_after)
                    except Exception:
                        error = GatewayError(Failure.INVALID_RESPONSE)
                    finally:
                        self._finish_attempt(attempt, request_id, request.feature, attempt_started, error, usage, version)
                    if error is None:
                        success = True
                        if streaming and (validator is not None or buffer):
                            yield StreamEvent(text if validator is not None else buffer)
                        yield StreamEvent(result=GenerationResult(text, value, model, usage, request_id, count, version))
                        return
                    if sent or error.category not in RETRYABLE:
                        raise error from None
                    previous = error
                    if count >= self.settings.max_attempts:
                        raise error from None
                    retries += 1
                    if error.category != Failure.UNAVAILABLE and retries <= self.settings.retries_per_model:
                        await self._backoff(deadline, retries, error.retry_after)
                        continue
                    # An explicit Retry-After also constrains a subsequent model attempt.
                    if error.retry_after is not None and index + 1 < len(models):
                        await self._backoff(deadline, retries, error.retry_after)
                    break
            raise previous or GatewayError(Failure.UNAVAILABLE)
        except TimeoutError:
            raise GatewayError(Failure.DEADLINE) from None
        except GatewayError as error:
            rate_limited = error.category == Failure.QUOTA
            raise
        finally:
            with self.lock:
                elapsed = round((self.clock() - started) * 1000)
                self._metrics["success" if success else "failed"] += 1
                self._metrics["active"] -= int(active)
                self._metrics["rate_limited"] += int(rate_limited)
                self._metrics["latency_total_ms"] += elapsed
                self._metrics["latency_max_ms"] = max(self._metrics["latency_max_ms"], elapsed)


def chunk_encoding_invalid(text):
    return any(0xD800 <= ord(char) <= 0xDFFF for char in text)
