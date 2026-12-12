"""Bridge the shared async gateway to the existing synchronous F20 service."""
import asyncio
from dataclasses import dataclass

from .gemini_config import ConfigurationError, backend_environment, parse_settings
from .gemini_gateway import GeminiGateway
from .gemini_types import Failure, GatewayError, GenerationRequest
from .model_provider import ModelUnavailable
from .solve_service import ProviderNotConfigured, SolveError

SOLUTION_SCHEMA = {
    "type": "object",
    "additionalProperties": False,
    "properties": {
        "answer": {"type": "string"},
        "steps": {"type": "array", "items": {"type": "string"}, "minItems": 1, "maxItems": 30},
        "sourceIds": {"type": "array", "items": {"type": "string"}, "maxItems": 12},
    },
    "required": ["answer", "steps", "sourceIds"],
}


@dataclass(frozen=True)
class GeminiSolveProvider:
    gateway: GeminiGateway

    def check_configuration(self):
        if not self.gateway.configured:
            raise ProviderNotConfigured()

    def complete_json(self, instructions, data):
        import json

        request = GenerationRequest(
            feature="F20", instructions=instructions, prompt=json.dumps(data, ensure_ascii=False),
            schema=SOLUTION_SCHEMA,
        )
        try:
            return asyncio.run(self.gateway.generate(request)).value
        except GatewayError as failure:
            if failure.category == Failure.CONFIG:
                raise ProviderNotConfigured() from None
            if failure.category == Failure.QUOTA:
                raise SolveError("QUOTA_EXCEEDED", retry_after=failure.retry_after) from None
            if failure.category == Failure.SAFETY:
                raise SolveError("FORBIDDEN") from None
            raise ModelUnavailable("Model request failed.") from None


def build_gemini_provider(*, live_authorized=False):
    settings = parse_settings(backend_environment())
    if not settings.free_only:
        raise ConfigurationError("F20 requires AI_FREE_TIER_ONLY=true.")
    return GeminiSolveProvider(GeminiGateway(settings, live_authorized=live_authorized))
