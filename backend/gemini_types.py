"""Shared request and response types for the Gemini Developer API."""
from dataclasses import dataclass, field
from enum import Enum
from typing import Any


class Failure(str, Enum):
    CONFIG = "configuration"
    UNSUPPORTED = "unsupported"
    UNAVAILABLE = "unavailable"
    TRANSIENT = "transient"
    CONNECTION = "connection"
    DEADLINE = "deadline"
    CANCELLED = "cancelled"
    QUOTA = "quota"
    AUTH = "authorization"
    SAFETY = "safety"
    INVALID_REQUEST = "invalid_request"
    INVALID_RESPONSE = "invalid_response"
    OVERLOAD = "overload"


class GatewayError(Exception):
    def __init__(self, category: Failure, retry_after: float | None = None, *, local_window=False):
        super().__init__(category.value)
        self.category = category
        self.retry_after = retry_after
        self.local_window = local_window


@dataclass(frozen=True)
class Model:
    input_tokens: int = 1_048_576
    output_tokens: int = 65_536
    image: bool = True
    structured: bool = True
    streaming: bool = True
    free: bool = True
    unified: bool = False
    thinking: tuple[str, ...] = ("minimal", "low", "medium", "high")


# Reviewed Developer API endpoints. Unknown or retired IDs are skipped instead
# of assuming capabilities or eligibility from a name supplied in configuration.
CATALOG = {
    "gemini-4-hydrogen": Model(unified=True, thinking=("low", "medium", "high", "xhigh")),
    "gemini-3.8-flash": Model(thinking=("low", "medium", "high")),
    "gemini-3.6-flash": Model(),
    "gemini-3.5-flash-lite": Model(),
}
FEATURES = frozenset(("F07", "F11", "F16", "F19", "F20", "F21", "F-TL04", "F-TL06", "smoke"))


@dataclass(frozen=True)
class ImageInput:
    mime_type: str
    data: bytes = field(repr=False)


@dataclass(frozen=True)
class GenerationRequest:
    feature: str
    prompt: str = field(repr=False)
    instructions: str = field(default="", repr=False)
    schema: dict[str, Any] | None = field(default=None, repr=False)
    images: tuple[ImageInput, ...] = field(default=(), repr=False)
    max_output_tokens: int | None = None
    temperature: float | None = None


@dataclass(frozen=True)
class Usage:
    input_tokens: int = 0
    output_tokens: int = 0
    thinking_tokens: int = 0


@dataclass(frozen=True)
class Chunk:
    text: str = field(default="", repr=False)
    usage: Usage | None = None
    done: bool = False
    model_version: str | None = None


@dataclass(frozen=True)
class GenerationResult:
    text: str = field(repr=False)
    value: Any = field(repr=False)
    model: str
    usage: Usage | None
    request_id: str
    attempts: int
    model_version: str | None = None


@dataclass(frozen=True)
class StreamEvent:
    text: str = field(default="", repr=False)
    result: GenerationResult | None = None
