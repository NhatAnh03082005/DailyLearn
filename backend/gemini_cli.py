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
from .gemini_types import CATALOG, Failure, GatewayError, GenerationRequest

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


def smoke_history(smoke_log, f20_log):
    def read(path):
        rows = [json.loads(line) for line in Path(path).read_text(encoding="utf-8-sig").splitlines()
                if line.startswith("{")]
        if any(not isinstance(row, dict) for row in rows):
            raise ValueError
        return rows

    try:
        rows, f20_rows = read(smoke_log), read(f20_log)
        smoke_total, = [row["upstream_attempts"] for row in rows if "upstream_attempts" in row]
        f20_total, = [row["f20_upstream_attempts"] for row in f20_rows if "f20_upstream_attempts" in row]
        attempts = [row for row in rows + f20_rows if row.get("event") == "gemini_attempt"]
        total = smoke_total + f20_total
        if (type(smoke_total) is not int or type(f20_total) is not int or not 1 <= smoke_total <= 8 or
                not 1 <= f20_total <= 2 or len(attempts) != total or total >= 10 or
                any(row["category"] in ("quota", "authorization", "safety") for row in attempts) or
                any(row.get("status") in (401, 403, 429) for row in f20_rows)):
            raise ValueError
        completed = {row["case"] for row in rows if row.get("correct") and row.get("schema_valid")}
        covered = {row["model_id"] for row in attempts if row["category"] == "success"}
    except (OSError, ValueError, TypeError, KeyError):
        raise ConfigurationError("Completed smoke and F20 receipts do not permit more upstream attempts.") from None
    return total, completed, covered


async def smoke(settings, authorized, *, sleep=asyncio.sleep, history=None):
    # Keep two of the ten acceptance attempts for the separate F20 HTTP proof.
    prior, completed, attempted_models = history or (0, set(), set())
    budget = min(10 - prior if history else 8, settings.app_limits.rpd - prior, settings.project_limits.rpd - prior)
    if budget < 1:
        raise ConfigurationError("No acceptance quota remains.")
    limits = replace(settings.app_limits, rpd=budget)
    gateway = GeminiGateway(replace(settings, app_limits=limits,
                                    max_attempts=min(1 if history else 2, settings.max_attempts), retries_per_model=0),
                            live_authorized=authorized)
    if not gateway.configured:
        raise ConfigurationError("Set GEMINI_API_KEYS and confirm that the project has no billing.")
    schema = {"type": "object", "properties": {
        "answer": {"type": "integer"}, "explanation": {"type": "string"},
    }, "required": ["answer", "explanation"], "additionalProperties": False}
    cases = (
        ("arithmetic", "What is 17 times 6?", 102),
        ("algebra", "Solve 4x - 3 = 17.", 5),
        ("logic", "All four red cards are removed. Two blue cards remain. How many cards remain?", 2),
        ("vietnamese", "Đạo hàm của 3x^3 tại x=2 bằng bao nhiêu?", 36),
        ("structured", "How many prime numbers are strictly below eleven?", 4),
    )
    async def evaluate(case, pinned_model=None):
        name, question, expected = case
        started = monotonic()
        request = GenerationRequest(
            "smoke", question, schema=schema,
            instructions="Give the answer and a short explanation in the question's language.",
        )
        before = gateway.metrics()["attempts"]
        try:
            try:
                result = await gateway.generate(request, model=pinned_model)
            except GatewayError as error:
                # Wait once for local rolling-minute admission. A provider 429
                # spent an attempt and must terminate the run.
                if (not error.local_window or error.retry_after is None or not 0 < error.retry_after <= 60 or
                        gateway.metrics()["attempts"] >= limits.rpd):
                    raise
                await sleep(error.retry_after + 0.1)
                result = await gateway.generate(request, model=pinned_model)
        except GatewayError as error:
            print(json.dumps({"case": name, "requested_model": pinned_model, "error": error.category.value,
                              "local_window": error.local_window, "attempts": gateway.metrics()["attempts"] - before}))
            return False, error.category in (Failure.CONFIG, Failure.AUTH, Failure.QUOTA, Failure.SAFETY)
        attempted_models.add(result.model)
        correct = result.value["answer"] == expected
        explanation = result.value["explanation"].strip()
        print(json.dumps({"case": name, "correct": correct, "schema_valid": True,
                          "explanation": explanation, "model": result.model, "model_version": result.model_version,
                          "request_id": result.request_id, "latency_ms": round((monotonic() - started) * 1000),
                          "attempts": result.attempts, "usage": vars(result.usage) if result.usage else None},
                         ensure_ascii=True))
        return correct and bool(explanation), False

    passed = True
    stopped = False
    for case in cases:
        if case[0] in completed:
            continue
        correct, stopped = await evaluate(case)
        passed = passed and correct
        if stopped:
            break
    if not stopped:
        for model in settings.models:
            if model not in CATALOG or model in attempted_models or gateway.metrics()["attempts"] >= limits.rpd:
                continue
            correct, stopped = await evaluate(("model_probe", "How many sides does a triangle have?", 3), model)
            passed = passed and correct
            if stopped:
                break
    print(json.dumps({"upstream_attempts": gateway.metrics()["attempts"],
                      "acceptance_attempts_including_receipts": prior + gateway.metrics()["attempts"]}))
    return 0 if passed else 1


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    subcommands = parser.add_subparsers(dest="command", required=True)
    subcommands.add_parser("check", help="Prepare and validate .env without upstream calls.")
    test = subcommands.add_parser("smoke", help="Evaluate five synthetic prompts on an unbilled project.")
    test.add_argument("--resume-from", nargs=2, metavar=("SMOKE_LOG", "F20_LOG"),
                      help="Resume once from completed acceptance receipts after the quota window.")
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
            history = smoke_history(*args.resume_from) if args.resume_from else None
            return asyncio.run(smoke(settings, args.confirm_free_project, history=history))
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
