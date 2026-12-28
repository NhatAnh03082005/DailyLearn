"""Opt-in Free Tier checks through the real Groq adapter using synthetic prompts."""

import argparse
import asyncio
from contextlib import aclosing
import json
from pathlib import Path
from time import perf_counter

from .gemini_config import ENV_FILE, backend_environment
from .gemini_types import GatewayError, GenerationRequest
from .groq_provider import GroqProvider
from .study_provider import GroqSettings, StudyProviderRouter


ANSWER = {
    "type": "object", "additionalProperties": False, "required": ["answer", "explanation"],
    "properties": {"answer": {"type": "integer"}, "explanation": {"type": "string", "minLength": 10}},
}


async def probe(router, operation, prompt, expected, *, structured=False, stream=False, cancel=False):
    request = GenerationRequest(
        "smoke", prompt, "Answer concisely and explain in Vietnamese.",
        schema=ANSWER if structured else None, max_output_tokens=1024,
    )
    started = perf_counter()
    first = result = None
    report = {"operation": operation, "structured": structured, "stream": stream, "cancel": cancel}
    try:
        if stream:
            async with aclosing(router.stream(operation, request)) as events:
                async for event in events:
                    if event.text and first is None:
                        first = perf_counter()
                        if cancel:
                            break
                    if event.result is not None:
                        result = event.result
        else:
            result = await router.generate(operation, request)
    except GatewayError as error:
        report.update(failure=error.category.value, retry_after=error.retry_after)
    elapsed = perf_counter() - started
    report.update(total_ms=round(elapsed * 1000), ttft_ms=round((first - started) * 1000) if first else None)
    if cancel:
        report["passed"] = first is not None and result is None
    elif result:
        usage = result.usage
        passed = result.value["answer"] == expected if structured else expected.casefold() in result.text.casefold()
        report.update(
            passed=passed, model=result.model, attempts=result.attempts,
            input_tokens=usage.input_tokens if usage else None, output_tokens=usage.output_tokens if usage else None,
            reasoning_tokens=usage.thinking_tokens if usage else None,
            output_tokens_per_second=round(usage.output_tokens / elapsed, 2) if usage else None,
            answer=result.value,
        )
    else:
        report["passed"] = False
    print(json.dumps(report, ensure_ascii=True), flush=True)
    return report


async def run(config):
    if not config.key or not config.confirmed:
        raise SystemExit("GROQ_API_KEY and GROQ_FREE_PROJECT_CONFIRMED=true are required.")
    groq = GroqProvider(config.key, free_confirmed=True, timeout=config.timeout, retries=config.retries)
    router = StudyProviderRouter(groq, None, fast_model=config.fast_model, reasoning_model=config.reasoning_model)
    try:
        cases = (
            ("qa", "Tính 17 + 25. Giải thích cách cộng.", 42, {"structured": True}),
            ("solve", "Giải 7x - 5 = 51. Trả x và giải thích.", 8, {"structured": True}),
            ("qa", "Vì sao lá cây màu xanh? Nhắc đến diệp lục.", "diệp lục", {"stream": True}),
            ("solve", "Tính đạo hàm của 3x^2 + 2x. Viết đáp án dạng 6x + 2 và giải thích.",
             "6x + 2", {"stream": True}),
            ("qa", "Giải thích 50 phép cộng, mỗi phép trên một dòng.", "", {"stream": True, "cancel": True}),
            ("qa", "Tính 2 + 2 và giải thích.", "4", {"stream": True}),
        )
        passed = True
        for operation, prompt, expected, options in cases:
            result = await probe(router, operation, prompt, expected, **options)
            if result.get("failure") in {"authorization", "quota"}:
                return False
            passed = passed and result["passed"]
        groq.timeout = 0.02
        deadline = await probe(router, "qa", "Tính 3 + 1.", "4", stream=True)
        return passed and deadline.get("failure") == "deadline"
    finally:
        await groq.close()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--confirm-free-project", action="store_true", required=True)
    parser.add_argument("--env-file", type=Path, default=ENV_FILE)
    settings = GroqSettings.parse(backend_environment(parser.parse_args().env_file))
    raise SystemExit(0 if asyncio.run(run(settings)) else 1)
