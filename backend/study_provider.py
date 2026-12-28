"""Route approved study tasks without bypassing authorization, quota or safety failures."""

from contextlib import aclosing
from dataclasses import dataclass, field
from math import isfinite

from .gemini_config import ConfigurationError, backend_environment, parse_settings
from .gemini_gateway import GeminiGateway
from .gemini_types import Failure, GatewayError, StreamEvent
from .groq_provider import GroqProvider


GEMINI_ONLY = {"vision", "quiz"}
STUDY_OPERATIONS = GEMINI_ONLY | {"qa", "summarize", "flashcards", "solve"}
FALLBACK_CAUSES = {Failure.CONFIG, Failure.UNAVAILABLE, Failure.TRANSIENT, Failure.CONNECTION, Failure.DEADLINE}


@dataclass(frozen=True)
class GroqSettings:
    key: str = field(repr=False)
    confirmed: bool
    fast_model: str
    reasoning_model: str
    fallback: bool
    timeout: float
    retries: int

    @classmethod
    def parse(cls, env):
        def numeric(name, default, cast, lower, upper):
            try:
                value = cast(env.get(name, default))
                if not isfinite(value) or not lower <= value <= upper:
                    raise ValueError
                return value
            except ValueError:
                raise ConfigurationError(f"Invalid {name}.") from None

        def flag(name):
            value = env.get(name, "false").strip().lower()
            if value not in ("true", "false"):
                raise ConfigurationError(f"Invalid {name}.")
            return value == "true"

        fast = env.get("GROQ_FAST_MODEL", "openai/gpt-oss-20b")
        reasoning = env.get("GROQ_REASONING_MODEL", "openai/gpt-oss-120b")
        if {fast, reasoning} - {"openai/gpt-oss-20b", "openai/gpt-oss-120b"}:
            raise ConfigurationError("Use reviewed GPT-OSS models in Groq configuration.")
        key = env.get("GROQ_API_KEY", "").strip()
        if len(key) > 512 or any(char.isspace() for char in key):
            raise ConfigurationError("Invalid GROQ_API_KEY.")
        return cls(key, flag("GROQ_FREE_PROJECT_CONFIRMED"), fast, reasoning, flag("STUDY_GEMINI_FALLBACK"),
                   numeric("GROQ_TIMEOUT_SECONDS", 30, float, 1, 120),
                   numeric("GROQ_MAX_RETRIES", 1, int, 0, 2))


def provider_plan(operation, has_images, fallback, fast_model, reasoning_model):
    if operation not in STUDY_OPERATIONS:
        raise GatewayError(Failure.INVALID_REQUEST)
    if has_images or operation in GEMINI_ONLY:
        return (("gemini", None),)
    primary = ("groq", reasoning_model if operation == "solve" else fast_model)
    return (primary, ("gemini", None)) if fallback else (primary,)


class StudyProviderRouter:
    def __init__(self, groq, gemini, *, fast_model, reasoning_model, fallback=False):
        self.groq = groq
        self.gemini = gemini
        self.fast_model = fast_model
        self.reasoning_model = reasoning_model
        self.fallback = fallback

    def _plan(self, operation, request):
        return provider_plan(operation, bool(request.images), self.fallback, self.fast_model, self.reasoning_model)

    def configured_for(self, operation):
        return any(
            self.groq.configured if provider == "groq" else self.gemini.configured
            for provider, _ in provider_plan(operation, False, self.fallback, self.fast_model, self.reasoning_model)
        )

    async def generate(self, operation, request):
        async with aclosing(self._events(operation, request, False)) as events:
            async for event in events:
                if event.result is not None:
                    return event.result
        raise GatewayError(Failure.INVALID_RESPONSE)

    async def stream(self, operation, request):
        async with aclosing(self._events(operation, request, True)) as events:
            async for event in events:
                yield event

    async def _events(self, operation, request, streaming):
        for provider, model in self._plan(operation, request):
            emitted = False
            try:
                if provider == "groq":
                    if not streaming:
                        yield StreamEvent(result=await self.groq.generate(request, model))
                        return
                    call = self.groq.stream(request, model)
                elif streaming:
                    call = self.gemini.stream(request)
                else:
                    yield StreamEvent(result=await self.gemini.generate(request))
                    return
                async with aclosing(call) as events:
                    async for event in events:
                        emitted = emitted or bool(event.text)
                        yield event
                return
            except GatewayError as error:
                if emitted or provider != "groq" or error.category not in FALLBACK_CAUSES:
                    raise
                failure = error
        raise failure


def create_study_router():
    env = backend_environment()
    groq = GroqSettings.parse(env)
    gemini = parse_settings(env)
    if not gemini.free_only:
        raise ConfigurationError("Study AI requires AI_FREE_TIER_ONLY=true.")
    return StudyProviderRouter(
        GroqProvider(groq.key, free_confirmed=groq.confirmed, timeout=groq.timeout, retries=groq.retries),
        GeminiGateway(gemini, live_authorized=(env.get("DAILYLEARN_GEMINI_FREE_PROJECT_CONFIRMED") == "1")),
        fast_model=groq.fast_model, reasoning_model=groq.reasoning_model, fallback=groq.fallback,
    )
