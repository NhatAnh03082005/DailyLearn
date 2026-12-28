import asyncio
from collections import deque
from contextlib import aclosing
from dataclasses import replace
from http.client import HTTPConnection
from pathlib import Path
import json
import random
import tempfile
from types import SimpleNamespace
import unittest
from unittest.mock import patch

import httpx

from .gemini_config import ConfigurationError, Limits, backend_environment, parse_settings
from .gemini_cli import smoke_history
from .gemini_gateway import GeminiGateway
from .gemini_solve import GeminiSolveProvider
from .gemini_transport import GeminiTransport, http_failure
from .gemini_types import Chunk, Failure, GatewayError, GenerationRequest, ImageInput, Usage
from .solve_firebase import build_firebase_solve_service
from .solve_service import DocumentScope, ProviderNotConfigured, SolveService
from .test_solve import serve


MODELS = ("gemini-4-hydrogen", "gemini-3.8-flash", "gemini-3.6-flash", "gemini-3.5-flash-lite")
TOP, NEXT, THIRD, LAST = MODELS
KEYS = "synthetic_credential_A, synthetic_credential_B"
REQUEST = GenerationRequest("F20", "2+2?")
OK = Chunk("4", Usage(5, 1, 0), True, TOP)
SCHEMA = {"type": "object", "properties": {"answer": {"type": "integer"}}, "required": ["answer"]}


class Clock:
    def __init__(self):
        self.now = 0.0
        self.delays = []

    def __call__(self):
        return self.now

    async def sleep(self, delay):
        self.delays.append(delay)
        self.now += delay


class Scripted:
    def __init__(self, plan=()):
        self.plan = deque(plan)
        self.calls = []

    async def exchange(self, model, credential, payload, *, streaming, timeout):
        self.calls.append((model, credential.alias, credential.project, payload, streaming, timeout))
        action = self.plan.popleft() if self.plan else Chunk("4", Usage(5, 1), True, model)
        if callable(action):
            action = await action()
        for item in action if isinstance(action, list) else [action]:
            if isinstance(item, Exception):
                raise item
            yield item


class ConfigTest(unittest.TestCase):
    def test_google_auth_keys_need_only_the_csv_variable(self):
        keys = " ,AQ." + "a" * 128 + ",, AQ." + "b" * 128 + " ,"
        settings = parse_settings({"GEMINI_API_KEYS": keys})
        self.assertEqual(len(settings.credentials), 2)
        self.assertEqual(settings.project, "shared-unverified")
        for invalid in ("AQ.", "AQ.synthetic.invalid", "AQ.synthetic\r\nvalue"):
            with self.assertRaises(ConfigurationError):
                parse_settings({"GEMINI_API_KEYS": invalid})

    def test_acceptance_receipts_reject_provider_quota_and_incomplete_counts(self):
        with tempfile.TemporaryDirectory() as directory:
            smoke = Path(directory) / "smoke.log"
            f20 = Path(directory) / "f20.log"
            attempt = {"event": "gemini_attempt", "category": "success", "model_id": TOP}
            rows = [attempt, {"case": "algebra", "correct": True, "schema_valid": True},
                    {"upstream_attempts": 1}]
            f20.write_text("\n".join(map(json.dumps, [attempt, {"f20_upstream_attempts": 1}])), encoding="utf-8")
            smoke.write_text("\n".join(map(json.dumps, rows)), encoding="utf-8")
            self.assertEqual(smoke_history(smoke, f20), (2, {"algebra"}, {TOP}))
            rows[0] = dict(attempt, category="quota")
            smoke.write_text("\n".join(map(json.dumps, rows)), encoding="utf-8")
            with self.assertRaises(ConfigurationError):
                smoke_history(smoke, f20)
            smoke.write_text(json.dumps({"upstream_attempts": 1}), encoding="utf-8")
            with self.assertRaises(ConfigurationError):
                smoke_history(smoke, f20)
    def test_dynamic_credentials(self):
        for quantity in (1, 5, 10):
            data = " , ".join(f"synthetic_{i:03}" for i in range(quantity))
            settings = parse_settings({"GEMINI_API_KEYS": f", {data}, ,"})
            self.assertEqual(len(settings.credentials), quantity)
            self.assertEqual(settings.models, MODELS)
            self.assertEqual({key.project for key in settings.credentials}, {"shared-unverified"})
            self.assertNotIn("synthetic_", repr(settings))

    def test_duplicates_invalid_and_disable(self):
        for bad in ("synthetic_a, synthetic_a", "synthetic bad"):
            with self.assertRaises(ConfigurationError) as result:
                parse_settings({"GEMINI_API_KEYS": bad})
            self.assertNotIn(bad, str(result.exception))
        settings = parse_settings({"GEMINI_API_KEYS": KEYS, "GEMINI_DISABLED_CREDENTIALS": "key-1"})
        self.assertFalse(settings.credentials[0].enabled)
        with self.assertRaises(ConfigurationError):
            parse_settings({"GEMINI_API_KEYS": KEYS, "GEMINI_DISABLED_CREDENTIALS": "key-3"})
        with self.assertRaises(ConfigurationError):
            parse_settings({"AI_MODELS": f"{TOP},{TOP}"})

    def test_preserves_existing_file_and_environment(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / ".env"
            created = backend_environment(path, {})
            self.assertEqual(created["GEMINI_API_KEYS"], "")
            original = b"# comment\r\nPORT=8888\r\nGEMINI_API_KEYS='synthetic_secret'\r\nOTHER=keep"
            path.write_bytes(original)
            env = backend_environment(path, {"PORT": "9999"})
            self.assertEqual(env["PORT"], "9999")
            self.assertEqual(env["GEMINI_API_KEYS"], "synthetic_secret")
            self.assertEqual(env["AI_MODELS"], ",".join(MODELS))
            self.assertTrue(path.read_bytes().startswith(original))
            before = path.read_bytes()
            backend_environment(path, {})
            self.assertEqual(path.read_bytes(), before)

    def test_explicit_project_binding(self):
        env = {"GEMINI_API_KEYS": KEYS, "GEMINI_PROJECT_IDS": "school-a,school-b"}
        with self.assertRaises(ConfigurationError):
            parse_settings(env)
        settings = parse_settings(dict(env, AI_PROJECT_ID="school-a"))
        self.assertEqual(settings.project, "school-a")
        self.assertEqual(len(GeminiGateway(settings, Scripted(), live_authorized=True).credentials), 1)


class GatewayTest(unittest.IsolatedAsyncioTestCase):
    def setUp(self):
        self.clock = Clock()

    async def test_probe_is_bound_to_configured_model_and_shares_budget(self):
        gateway, provider = self.gateway(AI_MODELS=f"{TOP},{NEXT}", AI_APP_RPM="1")
        with self.assertRaises(GatewayError) as invalid:
            await gateway.generate(REQUEST, model=THIRD)
        self.assertEqual(invalid.exception.category, Failure.UNSUPPORTED)
        result = await gateway.generate(REQUEST, model=NEXT)
        self.assertEqual(result.model, NEXT)
        with self.assertRaises(GatewayError) as local:
            await gateway.generate(REQUEST)
        self.assertEqual(local.exception.category, Failure.QUOTA)
        self.assertTrue(local.exception.local_window)
        self.assertEqual([call[0] for call in provider.calls], [NEXT])

    async def test_local_admission_after_transient_dispatch_is_distinct_from_provider_quota(self):
        gateway, provider = self.gateway([GatewayError(Failure.TRANSIENT)], AI_APP_RPM="1")
        with self.assertRaises(GatewayError) as local:
            await gateway.generate(REQUEST)
        self.assertEqual(local.exception.category, Failure.QUOTA)
        self.assertTrue(local.exception.local_window)
        self.assertEqual(len(provider.calls), 1)

        gateway, provider = self.gateway([GatewayError(Failure.QUOTA, retry_after=2)])
        with self.assertRaises(GatewayError) as upstream:
            await gateway.generate(REQUEST)
        self.assertFalse(upstream.exception.local_window)
        self.assertEqual(upstream.exception.retry_after, 2)
        self.assertEqual(len(provider.calls), 1)

    def gateway(self, plan=(), **options):
        opts = dict(GEMINI_API_KEYS=KEYS, **options)
        transport = Scripted(plan)
        gateway = GeminiGateway(parse_settings(opts), transport, live_authorized=True, clock=self.clock,
                                sleep=self.clock.sleep, rng=random.Random(2))
        return gateway, transport

    async def error(self, category, operation):
        with self.assertRaises(GatewayError) as failure:
            await operation
        self.assertEqual(failure.exception.category, category)
        return failure.exception

    async def test_priority_round_robin_and_thinking(self):
        gateway, provider = self.gateway()
        outputs = [await gateway.generate(REQUEST) for _ in range(3)]
        self.assertEqual([item.model for item in outputs], [TOP] * 3)
        self.assertEqual([item[1] for item in provider.calls], ["key-1", "key-2", "key-1"])
        self.assertEqual(provider.calls[0][3]["generationConfig"]["thinkingConfig"], {"thinkingLevel": "MEDIUM"})
        self.assertEqual(outputs[0].usage.input_tokens, 5)
        self.assertEqual(gateway.metrics()["active"], 0)

    async def test_multiple_failures_and_circuit_independence(self):
        errors = [GatewayError(Failure.TRANSIENT), GatewayError(Failure.UNAVAILABLE)]
        gateway, provider = self.gateway(errors, AI_MAX_RETRIES_PER_MODEL="0", AI_CIRCUIT_FAILURE_THRESHOLD="1")
        self.assertEqual((await gateway.generate(REQUEST)).model, THIRD)
        self.assertEqual([item[0] for item in provider.calls], [TOP, NEXT, THIRD])
        self.assertEqual(gateway.model_circuits[TOP].state, "OPEN")
        self.assertEqual(gateway.model_circuits[NEXT].state, "OPEN")
        self.assertEqual(gateway.model_circuits[THIRD].state, "CLOSED")
        self.assertEqual(gateway.credential_circuits["key-1"].state, "CLOSED")
        self.clock.now += 60
        self.assertEqual((await gateway.generate(REQUEST)).model, TOP)
        self.assertEqual(gateway.model_circuits[TOP].state, "CLOSED")
        self.assertEqual(gateway.model_circuits[NEXT].state, "OPEN")

    async def test_failed_probe_reopens_and_disabled_recovery(self):
        gateway, _ = self.gateway([GatewayError(Failure.TRANSIENT)], AI_CIRCUIT_FAILURE_THRESHOLD="1")
        self.assertEqual((await gateway.generate(REQUEST)).model, NEXT)
        self.clock.now += 60
        gateway.transport.plan.append(GatewayError(Failure.TRANSIENT))
        self.assertEqual((await gateway.generate(REQUEST)).model, NEXT)
        self.assertEqual(gateway.model_circuits[TOP].state, "OPEN")
        no_recovery, _ = self.gateway([GatewayError(Failure.UNAVAILABLE)], AI_MODEL_AUTO_RECOVERY="false")
        await no_recovery.generate(REQUEST)
        self.clock.now += 100
        self.assertEqual((await no_recovery.generate(REQUEST)).model, NEXT)

    async def test_single_concurrent_half_open_probe(self):
        pending = asyncio.Event()
        entered = asyncio.Event()

        async def probe():
            entered.set()
            await pending.wait()
            return OK

        gateway, provider = self.gateway([GatewayError(Failure.UNAVAILABLE)], AI_APP_CONCURRENCY="10",
                                        AI_PROJECT_CONCURRENCY="4")
        await gateway.generate(REQUEST)
        self.clock.now += 61
        provider.plan.append(probe)
        task = asyncio.create_task(gateway.generate(REQUEST))
        await entered.wait()
        self.assertEqual(gateway.model_circuits[TOP].state, "HALF_OPEN")
        self.assertEqual((await gateway.generate(REQUEST)).model, NEXT)
        pending.set()
        self.assertEqual((await task).model, TOP)
        self.assertEqual(gateway.metrics()["active"], 0)

    async def test_shared_quota_counts_retries_and_enforces_project_limit(self):
        gateway, provider = self.gateway([GatewayError(Failure.TRANSIENT)], AI_PROJECT_RPM="2")
        self.assertEqual((await gateway.generate(REQUEST)).attempts, 2)
        await self.error(Failure.QUOTA, gateway.generate(REQUEST))
        self.assertEqual(len(provider.calls), 2)
        self.assertEqual(gateway.metrics()["rate_limited"], 1)
        self.clock.now += 61
        await gateway.generate(REQUEST)
        self.assertEqual([item[1] for item in provider.calls], ["key-1", "key-1", "key-2"])

    async def test_429_never_falls_back_and_blocks_other_keys(self):
        gateway, provider = self.gateway([GatewayError(Failure.QUOTA, 20)])
        self.assertEqual((await self.error(Failure.QUOTA, gateway.generate(REQUEST))).retry_after, 20)
        self.clock.now += 19
        self.assertEqual((await self.error(Failure.QUOTA, gateway.generate(REQUEST))).retry_after, 1)
        self.assertEqual(len(provider.calls), 1)
        self.clock.now += 1
        await gateway.generate(REQUEST)
        self.assertEqual([item[0] for item in provider.calls], [TOP, TOP])
        self.assertEqual(self.clock.delays, [])

    async def test_daily_quota_no_short_retry(self):
        gateway, provider = self.gateway([GatewayError(Failure.QUOTA)])
        await self.error(Failure.QUOTA, gateway.generate(REQUEST))
        self.clock.now += 60
        self.assertEqual((await self.error(Failure.QUOTA, gateway.generate(REQUEST))).retry_after, 86340)
        self.assertEqual(len(provider.calls), 1)

    async def test_tpm_and_rpd_apply_across_model_attempts_and_keys(self):
        gateway, transport = self.gateway(AI_APP_TPM="261")
        await gateway.generate(REQUEST)
        await self.error(Failure.QUOTA, gateway.generate(REQUEST))
        self.assertEqual(len(transport.calls), 1)
        self.clock.now += 61
        await gateway.generate(REQUEST)
        gateway, transport = self.gateway(AI_PROJECT_RPD="1")
        await gateway.generate(REQUEST)
        self.clock.now += 61
        await self.error(Failure.QUOTA, gateway.generate(REQUEST))
        self.assertEqual(len(transport.calls), 1)

    async def test_permanent_errors_never_rotate_or_fallback(self):
        for category in (Failure.AUTH, Failure.SAFETY, Failure.INVALID_REQUEST):
            gateway, provider = self.gateway([GatewayError(category)])
            await self.error(category, gateway.generate(REQUEST))
            if category == Failure.AUTH:
                await self.error(category, gateway.generate(REQUEST))
            self.assertEqual([(item[0], item[1]) for item in provider.calls], [(TOP, "key-1")])

    async def test_all_models_unavailable_and_fallback_disabled(self):
        gateway, provider = self.gateway([GatewayError(Failure.UNAVAILABLE)] * 4)
        await self.error(Failure.UNAVAILABLE, gateway.generate(REQUEST))
        await self.error(Failure.UNAVAILABLE, gateway.generate(REQUEST))
        self.assertEqual([item[0] for item in provider.calls], list(MODELS))
        gateway, provider = self.gateway([GatewayError(Failure.UNAVAILABLE)], AI_MODEL_FALLBACK_ENABLED="false")
        await self.error(Failure.UNAVAILABLE, gateway.generate(REQUEST))
        self.assertEqual(len(provider.calls), 1)

    async def test_global_budget_and_jitter(self):
        gateway, provider = self.gateway([GatewayError(Failure.TRANSIENT)] * 4, AI_MAX_TOTAL_ATTEMPTS="3",
                                        AI_MAX_RETRIES_PER_MODEL="4")
        await self.error(Failure.TRANSIENT, gateway.generate(REQUEST))
        self.assertEqual(len(provider.calls), 3)
        rng = random.Random(2)
        self.assertEqual(self.clock.delays, [rng.uniform(0, 1), rng.uniform(0, 2)])

    async def test_retry_after_and_deadline(self):
        gateway, provider = self.gateway([GatewayError(Failure.TRANSIENT, 4)], AI_TOTAL_DEADLINE_SECONDS="5")
        await gateway.generate(REQUEST)
        self.assertEqual(self.clock.delays, [4])
        gateway, provider = self.gateway([GatewayError(Failure.TRANSIENT, 10)], AI_TOTAL_DEADLINE_SECONDS="5")
        await self.error(Failure.DEADLINE, gateway.generate(REQUEST))
        self.assertEqual(len(provider.calls), 1)

    async def test_real_async_timeout_and_cancellation_release_admission(self):
        entered = asyncio.Event()

        async def hang():
            entered.set()
            await asyncio.Event().wait()

        transport = Scripted([hang])
        settings = parse_settings({"GEMINI_API_KEYS": KEYS, "AI_TOTAL_DEADLINE_SECONDS": "0.02",
                                   "AI_PROJECT_CONCURRENCY": "1"})
        gateway = GeminiGateway(settings, transport, live_authorized=True)
        await self.error(Failure.DEADLINE, gateway.generate(REQUEST))
        self.assertEqual(gateway.metrics()["active"], 0)
        entered.clear()
        transport.plan.append(hang)
        task = asyncio.create_task(gateway.generate(REQUEST))
        await entered.wait()
        await self.error(Failure.OVERLOAD, gateway.generate(REQUEST))
        with self.assertLogs("dailylearn.gemini", level="INFO") as logs:
            task.cancel()
            with self.assertRaises(asyncio.CancelledError):
                await task
        self.assertEqual([record.category for record in logs.records if record.msg == "gemini_attempt"], ["cancelled"])
        self.assertEqual(gateway.metrics()["active"], 0)
        await gateway.generate(REQUEST)

    async def test_project_connection_breaker_and_denial_of_unbound_keys(self):
        gateway, provider = self.gateway([GatewayError(Failure.CONNECTION)], AI_CIRCUIT_FAILURE_THRESHOLD="1",
                                        GEMINI_PROJECT_IDS="school-a,school-b", AI_PROJECT_ID="school-a")
        await self.error(Failure.CONNECTION, gateway.generate(REQUEST))
        await self.error(Failure.CONNECTION, gateway.generate(REQUEST))
        self.assertEqual(gateway.project_circuit.state, "OPEN")
        self.assertEqual(gateway.credential_circuits["key-1"].state, "OPEN")
        self.assertEqual(gateway.model_circuits[TOP].state, "CLOSED")
        self.clock.now += 60
        await gateway.generate(REQUEST)
        self.assertEqual({call[1] for call in provider.calls}, {"key-1"})

    async def test_concurrent_round_robin(self):
        gateway, provider = self.gateway(AI_APP_RPM="40", AI_PROJECT_RPM="40", AI_APP_RPD="40", AI_PROJECT_RPD="40")
        await asyncio.gather(*(gateway.generate(REQUEST) for _ in range(20)))
        self.assertEqual([call[1] for call in provider.calls], ["key-1", "key-2"] * 10)
        self.assertEqual(gateway.metrics()["success"], 20)

    async def test_model_capabilities_context_thinking_and_unknown(self):
        from .gemini_types import CATALOG

        gateway, provider = self.gateway(AI_MODELS=f"gemini-unverified,{TOP},{NEXT}", AI_THINKING_LEVEL="minimal")
        with patch.dict(CATALOG, {TOP: replace(CATALOG[TOP], image=False)}):
            await gateway.generate(replace(REQUEST, images=(ImageInput("image/png", b"test"),)))
        self.assertEqual(provider.calls[0][0], NEXT)
        self.assertNotIn("thinkingConfig", provider.calls[0][3]["generationConfig"])
        with patch.dict(CATALOG, {TOP: replace(CATALOG[TOP], input_tokens=10), NEXT: replace(CATALOG[NEXT], free=False)}):
            await self.error(Failure.UNSUPPORTED, gateway.generate(REQUEST))
        with patch.dict(CATALOG, {TOP: replace(CATALOG[TOP], structured=False), NEXT: replace(CATALOG[NEXT], structured=False)}):
            await self.error(Failure.UNSUPPORTED, gateway.generate(replace(REQUEST, schema=SCHEMA)))

    async def test_invalid_response_and_schema_stream(self):
        typed = replace(REQUEST, schema=SCHEMA)
        gateway, provider = self.gateway([
            Chunk('{"answer":"4"}', done=True),
            [Chunk('{"answer":'), Chunk("4}", done=True)],
            Chunk('{"answer":4,"answer":5}', done=True),
        ])
        await self.error(Failure.INVALID_RESPONSE, gateway.generate(typed))
        async with aclosing(gateway.stream(typed)) as events:
            collected = [event async for event in events]
        self.assertEqual([event.text for event in collected], ['{"answer":4}', ""])
        self.assertEqual(collected[-1].result.value, {"answer": 4})
        await self.error(Failure.INVALID_RESPONSE, gateway.generate(typed))

    async def test_stream_does_not_restart_after_partial_delivery(self):
        gateway, provider = self.gateway([[Chunk("first " * 10), GatewayError(Failure.CONNECTION)]])
        async with aclosing(gateway.stream(REQUEST)) as events:
            self.assertTrue((await anext(events)).text.startswith("first"))
            await self.error(Failure.CONNECTION, anext(events))
        self.assertEqual([(item[0], item[1]) for item in provider.calls], [(TOP, "key-1")])
        self.assertEqual(gateway.metrics()["active"], 0)

    async def test_stream_can_fallback_before_content_and_close_early(self):
        gateway, provider = self.gateway([GatewayError(Failure.UNAVAILABLE), [
            Chunk("fallback " * 10), Chunk("done", done=True),
        ]])
        async with aclosing(gateway.stream(REQUEST)) as events:
            self.assertTrue((await anext(events)).text.startswith("fallback"))
        self.assertEqual([call[0] for call in provider.calls], [TOP, NEXT])
        self.assertEqual(gateway.metrics()["active"], 0)

    async def test_secret_guard_raw_error_and_split_stream(self):
        secret = KEYS.split(",")[0]
        gateway, provider = self.gateway([RuntimeError(secret), [Chunk("begin " * 12 + secret[:9]), Chunk(secret[9:], done=True)]])
        with self.assertLogs("dailylearn.gemini", "INFO") as logs:
            error = await self.error(Failure.INVALID_RESPONSE, gateway.generate(REQUEST))
            self.assertNotIn(secret, str(error))
            async with aclosing(gateway.stream(REQUEST)) as events:
                first = await anext(events)
                await self.error(Failure.SAFETY, anext(events))
            self.assertNotIn(secret, first.text)
        self.assertNotIn(secret, " ".join(logs.output))

    async def test_free_project_guard_missing_credentials(self):
        gateway = GeminiGateway(parse_settings({"GEMINI_API_KEYS": KEYS}))
        await self.error(Failure.CONFIG, gateway.generate(REQUEST))
        gateway = GeminiGateway(parse_settings({}), Scripted(), live_authorized=True)
        await self.error(Failure.CONFIG, gateway.generate(REQUEST))


class TransportTest(unittest.IsolatedAsyncioTestCase):
    def test_http_classification(self):
        expected = {400: Failure.INVALID_REQUEST, 401: Failure.AUTH, 403: Failure.AUTH, 404: Failure.UNAVAILABLE,
                    429: Failure.QUOTA, 500: Failure.TRANSIENT, 503: Failure.TRANSIENT}
        for status, category in expected.items():
            failure = http_failure(status, {"retry-after": "7"}, b"private error body")
            self.assertEqual(failure.category, category)
            self.assertNotIn("private", str(failure))
        self.assertEqual(http_failure(429, {"retry-after": "7"}, b"").retry_after, 7)
        details = [{"@type": "type.googleapis.com/google.rpc.RetryInfo", "retryDelay": "3.5s"}]
        self.assertEqual(http_failure(429, {}, json.dumps({"error": {"details": details}})).retry_after, 3.5)
        details.append({"@type": "type.googleapis.com/google.rpc.QuotaFailure",
                        "violations": [{"quotaId": "GenerateRequestsPerDayPerProjectPerModel"}]})
        self.assertEqual(http_failure(429, {}, json.dumps({"error": {"details": details}})).retry_after, 86400)

    async def test_native_api_headers_sse_and_usage(self):
        def handler(request):
            self.assertNotIn("synthetic", str(request.url))
            self.assertEqual(request.headers.get("x-goog-api-key"), "synthetic_credential_A")
            self.assertIn(":streamGenerateContent?alt=sse", str(request.url))
            data = {
                "candidates": [{"content": {"parts": [{"thought": True, "text": "internal"}, {"text": "4"}]},
                                "finishReason": "STOP"}],
                "usageMetadata": {"promptTokenCount": 7, "candidatesTokenCount": 1},
                "modelVersion": TOP,
            }
            return httpx.Response(200, content=f"data: {json.dumps(data)}\r\n\r\n".encode())

        gateway = GeminiGateway(parse_settings({"GEMINI_API_KEYS": KEYS}),
                                GeminiTransport(httpx.MockTransport(handler)), live_authorized=True)
        async with aclosing(gateway.stream(REQUEST)) as events:
            collected = [event async for event in events]
        self.assertEqual(collected[0].text, "4")
        self.assertEqual(collected[-1].result.model_version, TOP)
        self.assertEqual(collected[-1].result.usage.input_tokens, 7)

    async def test_sse_quota_error_blocks_the_entire_gateway(self):
        calls = []

        def handler(request):
            calls.append(request.url)
            error = {"status": "RESOURCE_EXHAUSTED", "message": "private quota detail", "details": [
                {"@type": "type.googleapis.com/google.rpc.RetryInfo", "retryDelay": "9s"},
            ]}
            return httpx.Response(200, content=f"data: {json.dumps({'error': error})}\n\n".encode())

        gateway = GeminiGateway(parse_settings({"GEMINI_API_KEYS": KEYS}),
                                GeminiTransport(httpx.MockTransport(handler)), live_authorized=True,
                                clock=Clock())
        async with aclosing(gateway.stream(REQUEST)) as events:
            with self.assertRaises(GatewayError) as failure:
                await anext(events)
        self.assertEqual(failure.exception.category, Failure.QUOTA)
        self.assertEqual(failure.exception.retry_after, 9)
        self.assertNotIn("private", str(failure.exception))
        with self.assertRaises(GatewayError) as blocked:
            await gateway.generate(REQUEST, model=NEXT)
        self.assertEqual(blocked.exception.category, Failure.QUOTA)
        self.assertEqual(len(calls), 1)

    async def test_sse_transient_error_before_output_allows_fallback(self):
        calls = []

        def handler(request):
            model = request.url.path.split("/")[-1].split(":")[0]
            calls.append(model)
            if model == TOP:
                data = {"error": {"code": 503, "status": "UNAVAILABLE"}}
            else:
                data = {"candidates": [{"content": {"parts": [{"text": "4"}]}, "finishReason": "STOP"}]}
            return httpx.Response(200, content=f"data: {json.dumps(data)}\n\n".encode())

        settings = parse_settings({"GEMINI_API_KEYS": KEYS, "AI_MAX_RETRIES_PER_MODEL": "0"})
        gateway = GeminiGateway(settings, GeminiTransport(httpx.MockTransport(handler)), live_authorized=True)
        async with aclosing(gateway.stream(REQUEST)) as events:
            collected = [event async for event in events]
        self.assertEqual(collected[-1].result.model, NEXT)
        self.assertEqual(calls, [TOP, NEXT])

    async def test_provider_safety_block_is_terminal(self):
        calls = []
        def blocked(request):
            calls.append(request.url)
            return httpx.Response(200, json={"promptFeedback": {"blockReason": "SAFETY"}})
        gateway = GeminiGateway(parse_settings({"GEMINI_API_KEYS": KEYS}),
                                GeminiTransport(httpx.MockTransport(blocked)), live_authorized=True)
        with self.assertRaises(GatewayError) as failure:
            await gateway.generate(REQUEST)
        self.assertEqual(failure.exception.category, Failure.SAFETY)
        self.assertEqual(len(calls), 1)


class SolveIntegrationTest(unittest.TestCase):
    def setUp(self):
        self.firebase_app = SimpleNamespace(project_id="demo-dailylearn")
        self.firestore_client = SimpleNamespace(project="demo-dailylearn")

    def test_firebase_host_can_share_gateway_and_its_quota_with_other_features(self):
        fake = Scripted([Chunk('{"answer":"4","steps":["Add"],"sourceIds":[]}', done=True)])
        gateway = GeminiGateway(parse_settings({"GEMINI_API_KEYS": KEYS}), fake, live_authorized=True)
        with patch.dict("os.environ", {}, clear=True), patch("backend.solve_firebase.FirebaseSolveAccess") as auth:
            auth.return_value.verify_token.return_value = "student"
            auth.return_value.authorize.return_value = {}
            service = build_firebase_solve_service(
                self.firebase_app, self.firestore_client, search_scoped=lambda *_: [],
                reserve_request=lambda *_: True, gemini_gateway=gateway,
            )
        body = {"workspaceId": "math", "documentIds": [], "question": "2+2?"}
        self.assertEqual(service.solve("Bearer test", body)["answer"], "4")
        self.assertEqual(gateway.metrics()["attempts"], 1)

    def test_firebase_host_rejects_a_paid_gateway(self):
        gateway = GeminiGateway(parse_settings({"AI_FREE_TIER_ONLY": "false"}), Scripted())
        with patch.dict("os.environ", {}, clear=True):
            with self.assertRaisesRegex(ConfigurationError, "AI_FREE_TIER_ONLY=true"):
                build_firebase_solve_service(
                    self.firebase_app, self.firestore_client, search_scoped=lambda *_: [],
                    reserve_request=lambda *_: True, gemini_gateway=gateway,
                )

    def test_gemini_adapter_preserves_authorized_citation_and_app_admission(self):
        body = {"workspaceId": "math", "documentIds": ["pdf"], "question": "2 + 2?"}
        source = dict(documentId="pdf", documentVersion=1, pageNumber=2, chunkId="authorized", excerpt="Math facts")
        response = Chunk('{"steps":["Add"],"answer":"4","sourceIds":["authorized"]}', done=True)
        fake = Scripted([response])
        gateway = GeminiGateway(parse_settings({"GEMINI_API_KEYS": KEYS}), fake, live_authorized=True)
        admission = []
        service = SolveService(lambda _: "student", lambda *_: {"pdf": DocumentScope(1, 2)},
                               lambda *_: [source], lambda *args: admission.append(args), GeminiSolveProvider(gateway))
        result = service.solve("Bearer test", body)
        self.assertEqual(result, {"steps": ["Add"], "answer": "4", "citations": [source]})
        self.assertEqual(admission, [("student", "math")])
        payload = fake.calls[0][3]
        self.assertEqual(payload["generationConfig"]["responseMimeType"], "application/json")
        self.assertIn("authorized", payload["contents"][0]["parts"][0]["text"])

    def test_missing_credentials_fail_before_retrieval_or_quota(self):
        gateway = GeminiGateway(parse_settings({}), Scripted(), live_authorized=True)
        def unexpected(*_):
            self.fail("Not configured: provider request cannot consume quota or retrieve sources.")
        service = SolveService(lambda _: "student", lambda *_: {"pdf": DocumentScope(1, 2)},
                               unexpected, unexpected, GeminiSolveProvider(gateway))
        with self.assertRaises(ProviderNotConfigured):
            service.solve("Bearer test", {"workspaceId": "math", "documentIds": ["pdf"], "question": "2+2?"})

    def test_http_exposes_safe_configuration_error_and_retry_after(self):
        body = json.dumps({"workspaceId": "math", "documentIds": [], "question": "2+2?"})
        cases = (({}, Scripted(), 503, "UNAVAILABLE", None),
                 ({"GEMINI_API_KEYS": KEYS}, Scripted([GatewayError(Failure.QUOTA, 3.2)]),
                  429, "QUOTA_EXCEEDED", "4"))
        for env, provider, status, code, delay in cases:
            gateway = GeminiGateway(parse_settings(env), provider, live_authorized=True)
            service = SolveService(lambda _: "student", lambda *_: {}, lambda *_: [], lambda *_: None,
                                   GeminiSolveProvider(gateway))
            with serve(service) as port:
                connection = HTTPConnection("127.0.0.1", port, timeout=3)
                try:
                    connection.request("POST", "/v1/solve", body, {
                        "Authorization": "Bearer test", "Content-Type": "application/json",
                    })
                    response = connection.getresponse()
                    self.assertEqual(response.status, status)
                    self.assertEqual(response.getheader("Retry-After"), delay)
                    error = json.loads(response.read())["error"]
                    self.assertEqual(error["code"], code)
                    self.assertNotIn("synthetic", error["message"])
                    if status == 503:
                        self.assertIn("GEMINI_API_KEYS", error["message"])
                finally:
                    connection.close()
