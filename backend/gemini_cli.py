"""Configure, run the team's backend entry point, or run a bounded Gemini smoke."""
import argparse
import asyncio
from dataclasses import replace
import json
import logging
import os
from pathlib import Path
import runpy
import sys
from time import monotonic

if not __package__:
    sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
    __package__ = "backend"

from .gemini_config import ConfigurationError, ENV_FILE, backend_environment, parse_settings
from .gemini_gateway import GeminiGateway
from .gemini_types import CATALOG, GatewayError, GenerationRequest

_FIELDS = ("request_id", "feature", "model_id", "model_version", "credential_id", "attempt", "retry_count",
           "fallback_reason", "latency_ms", "category", "input_tokens", "output_tokens", "thinking_tokens",
           "circuit", "state_from", "state_to")


class SafeLog(logging.Formatter):
    def format(self, record):
        return json.dumps({"event": record.msg, **{key: record.__dict__.get(key) for key in _FIELDS
                                                    if key in record.__dict__}})


def configure_logging():
    logger = logging.getLogger("dailylearn.gemini")
    handler = logging.StreamHandler()
    handler.setFormatter(SafeLog())
    logger.addHandler(handler)
    logger.setLevel(logging.INFO)
    logger.propagate = False
    # The gateway emits allow-listed events. HTTP recorders can reveal request details.
    logging.getLogger("httpx").setLevel(logging.WARNING)
    logging.getLogger("httpcore").setLevel(logging.WARNING)


async def smoke(settings, authorized):
    # Two attempts per example, at most ten upstream attempts overall.
    gateway = GeminiGateway(replace(settings, max_attempts=min(2, settings.max_attempts), retries_per_model=0),
                            live_authorized=authorized)
    if not gateway.configured:
        raise ConfigurationError("Set GEMINI_API_KEYS and confirm that the project has no billing.")
    schema = {"type": "object", "properties": {"answer": {"type": "integer"}},
              "required": ["answer"], "additionalProperties": False}
    cases = (
        ("arithmetic", "What is 17 times 6?", 102),
        ("algebra", "Solve 4x - 3 = 17.", 5),
        ("logic", "All four red cards are removed. Two blue cards remain. How many cards remain?", 2),
        ("vietnamese", "Đạo hàm của 3x^3 tại x=2 bằng bao nhiêu?", 36),
        ("structured", "How many prime numbers are strictly below eleven?", 4),
    )
    passed = True
    for name, question, expected in cases:
        started = monotonic()
        try:
            result = await gateway.generate(GenerationRequest("smoke", question, schema=schema))
        except GatewayError as error:
            print(json.dumps({"case": name, "error": error.category.value}))
            passed = False
            if error.category.value in ("configuration", "authorization", "quota", "deadline", "unavailable"):
                break
            continue
        correct = result.value["answer"] == expected
        print(json.dumps({"case": name, "correct": correct, "schema_valid": True, "model": result.model,
                          "request_id": result.request_id, "latency_ms": round((monotonic() - started) * 1000),
                          "attempts": result.attempts, "usage": vars(result.usage) if result.usage else None}))
        passed = passed and correct
    print(json.dumps({"upstream_attempts": gateway.metrics()["attempts"]}))
    return 0 if passed else 1


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    subcommands = parser.add_subparsers(dest="command", required=True)
    subcommands.add_parser("check", help="Prepare and validate .env without upstream calls.")
    test = subcommands.add_parser("smoke", help="Evaluate five synthetic prompts on an unbilled project.")
    start = subcommands.add_parser("run", help="Start the team's shared Python backend script.")
    for command in (test, start):
        command.add_argument("--confirm-free-project", action="store_true",
                             help="Confirm the API keys belong to the selected unbilled Gemini project.")
    start.add_argument("script")
    start.add_argument("arguments", nargs=argparse.REMAINDER)
    args = parser.parse_args(argv)
    try:
        env = backend_environment()
        settings = parse_settings(env)
        if not settings.free_only:
            raise ConfigurationError("This entry point requires AI_FREE_TIER_ONLY=true.")
        if args.command == "check":
            print(json.dumps({
                "configuration": str(ENV_FILE), "enabled_credentials": sum(
                    item.enabled and item.project == settings.project for item in settings.credentials
                ),
                "ordered_models": [
                    {"id": model, "eligible": model in CATALOG and CATALOG[model].free} for model in settings.models
                    if model in CATALOG
                ],
                "unverified_model_count": sum(model not in CATALOG for model in settings.models),
                "free_tier_only": True,
            }))
            return 0
        configure_logging()
        if args.command == "smoke":
            return asyncio.run(smoke(settings, args.confirm_free_project))
        script = Path(args.script).resolve()
        if not script.is_file():
            raise ConfigurationError("The shared backend entry point is missing. Integrate the host before starting it.")
        for key in ("PORT", "FIREBASE_PROJECT_ID", "FIREBASE_AUTH_EMULATOR_HOST",
                    "FIRESTORE_EMULATOR_HOST", "FIREBASE_STORAGE_EMULATOR_HOST"):
            if env.get(key):
                os.environ.setdefault(key, env[key])
        os.environ["DAILYLEARN_GEMINI_FREE_PROJECT_CONFIRMED"] = "1" if args.confirm_free_project else "0"
        sys.path.insert(0, str(script.parent))
        sys.argv = [str(script), *args.arguments]
        runpy.run_path(str(script), run_name="__main__")
        return 0
    except ConfigurationError as error:
        print(str(error), file=sys.stderr)
        return 2


if __name__ == "__main__":
    raise SystemExit(main())
