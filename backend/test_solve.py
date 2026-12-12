"""Contract tests. Tokens, retrieval, quota and model are test doubles."""
from contextlib import contextmanager
from concurrent.futures import ThreadPoolExecutor
from http.client import HTTPConnection
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from io import BytesIO
import json
from threading import Thread
from threading import Lock
from types import SimpleNamespace
import unittest
from unittest.mock import Mock, patch

from .model_provider import JsonModelProvider, ModelUnavailable
from .solve_http import handle_solve_post
from .solve_firebase import build_firebase_solve_service
from .solve_service import DocumentScope, SolveError, SolveService


SOURCE = dict(documentId="pdf", documentVersion=1, pageNumber=2, chunkId="chunk", excerpt="Power rule")


@contextmanager
def serve(service):
    class Handler(BaseHTTPRequestHandler):
        def do_POST(self):
            if not handle_solve_post(self, service):
                self.send_error(404)

        def log_message(self, *_):
            pass

    with ThreadingHTTPServer(("127.0.0.1", 0), Handler) as server:
        thread = Thread(target=server.serve_forever)
        thread.start()
        try:
            yield server.server_port
        finally:
            server.shutdown()
            thread.join()


class SolveTest(unittest.TestCase):
    def setUp(self):
        self.firebase_app = SimpleNamespace(project_id="demo-dailylearn")
        self.firestore_client = SimpleNamespace(project="demo-dailylearn")
        def authorize(uid, workspace, docs):
            if uid != "student" or workspace != "math" or set(docs) - {"pdf"}:
                raise SolveError("FORBIDDEN")
            return {doc: DocumentScope(1, 2) for doc in docs}

        self.provider = Mock()
        self.provider.complete_json.return_value = dict(answer="2x", steps=["Use the power rule."], sourceIds=[])
        self.retrieve = Mock(return_value=[SOURCE])
        self.admit = Mock()
        self.service = SolveService(lambda token: "student" if token == "test" else None,
                                    authorize, self.retrieve, self.admit, self.provider)
        self.body = dict(workspaceId="math", documentIds=[], question="Derivative of x²?")

    def test_no_source_and_novel_prompt_is_passed_to_model(self):
        result = self.service.solve("Bearer test", self.body)
        self.assertEqual(result["citations"], [])
        self.assertEqual(result["steps"], ["Use the power rule."])
        self.retrieve.assert_not_called()
        self.provider.complete_json.assert_called_once()
        self.assertEqual(self.provider.complete_json.call_args.args[1]["question"], self.body["question"])

    def test_citation_is_rebuilt_from_authorized_passage(self):
        self.provider.complete_json.return_value["sourceIds"] = ["chunk"]
        self.assertEqual(self.service.solve("Bearer test", dict(self.body, documentIds=["pdf"]))["citations"], [SOURCE])
        self.admit.assert_called_once_with("student", "math")

    def test_stale_or_out_of_bounds_source_stops_model(self):
        for source in [dict(SOURCE, documentVersion=2), dict(SOURCE, pageNumber=3)]:
            self.retrieve.return_value = [source]
            with self.assertRaisesRegex(SolveError, "NOT_FOUND"):
                self.service.solve("Bearer test", dict(self.body, documentIds=["pdf"]))
        self.provider.complete_json.assert_not_called()

    def test_invalid_model_source_fails(self):
        self.provider.complete_json.return_value["sourceIds"] = ["invented"]
        with self.assertRaisesRegex(SolveError, "UNAVAILABLE"):
            self.service.solve("Bearer test", dict(self.body, documentIds=["pdf"]))

    def test_conflicting_chunk_ids_and_replaced_source_stop_before_model(self):
        source = dict(self.body, documentIds=["pdf"])
        self.retrieve.return_value = [SOURCE, dict(SOURCE, excerpt="Different content")]
        with self.assertRaisesRegex(SolveError, "NOT_FOUND"):
            self.service.solve("Bearer test", source)
        self.retrieve.return_value = [SOURCE]
        self.service.authorize = Mock(side_effect=[{"pdf": DocumentScope(1, 2)}, {"pdf": DocumentScope(2, 2)}])
        with self.assertRaisesRegex(SolveError, "NOT_FOUND"):
            self.service.solve("Bearer test", source)
        self.provider.complete_json.assert_not_called()

    def test_http_distinguishes_bad_body_from_dependency_failure(self):
        with serve(self.service) as port:
            def ask(raw):
                with_connection = HTTPConnection("127.0.0.1", port, timeout=3)
                try:
                    with_connection.request("POST", "/v1/solve", raw, {
                        "Content-Type": "application/json", "Authorization": "Bearer test",
                    })
                    reply = with_connection.getresponse()
                    return reply.status, json.loads(reply.read())["error"]["code"]
                finally:
                    with_connection.close()

            self.assertEqual(ask('{"workspaceId":"math","documentIds":[],"question":"x","question":"y"}'),
                             (400, "INVALID_INPUT"))
            self.assertEqual(ask('{"workspaceId":"math","documentIds":[],"question":"\\ud800"}'),
                             (400, "INVALID_INPUT"))
            self.admit.side_effect = OSError("backend not available")
            self.assertEqual(ask(json.dumps(self.body)), (503, "UNAVAILABLE"))

    def test_composition_only_dispatches_one_of_two_concurrent_requests(self):
        # Atomic quota is a test double. Production storage remains owned by the quota service.
        lock = Lock()
        remaining = 1

        def reserve(uid, workspace):
            nonlocal remaining
            self.assertEqual((uid, workspace), ("student", "math"))
            with lock:
                if remaining == 0:
                    return False
                remaining -= 1
                return True

        with patch("backend.solve_firebase.FirebaseSolveAccess") as auth, \
                patch("backend.solve_firebase.build_gemini_provider", return_value=self.provider):
            auth.return_value.verify_token.return_value = "student"
            auth.return_value.authorize.return_value = {}
            service = build_firebase_solve_service(
                self.firebase_app, self.firestore_client, search_scoped=self.retrieve, reserve_request=reserve,
            )

        def solve(_):
            try:
                return service.solve("Bearer test", self.body)["answer"]
            except SolveError as error:
                return error.code

        with ThreadPoolExecutor(max_workers=2) as pool:
            self.assertCountEqual(pool.map(solve, range(2)), ["2x", "QUOTA_EXCEEDED"])
        self.provider.complete_json.assert_called_once()

    def test_composition_passes_only_authorized_versions_to_index(self):
        self.provider.complete_json.return_value["sourceIds"] = ["chunk"]
        with patch.dict("os.environ", {}, clear=True), patch("backend.solve_firebase.FirebaseSolveAccess") as auth, \
                patch("backend.solve_firebase.build_gemini_provider", return_value=self.provider):
            auth.return_value.verify_token.return_value = "student"
            auth.return_value.authorize.return_value = {"pdf": DocumentScope(1, 2)}
            service = build_firebase_solve_service(
                self.firebase_app, self.firestore_client, search_scoped=self.retrieve, reserve_request=lambda *_: True,
            )
        service.solve("Bearer test", dict(self.body, documentIds=["pdf"]))
        self.retrieve.assert_called_once_with("student", "math", self.body["question"], {"pdf": 1})

    def test_composition_blocks_mixed_emulator_configuration(self):
        with patch.dict("os.environ", {"FIREBASE_AUTH_EMULATOR_HOST": "127.0.0.1:9099"}, clear=True):
            with self.assertRaisesRegex(ValueError, "emulators together"):
                build_firebase_solve_service(
                    self.firebase_app, self.firestore_client, search_scoped=self.retrieve, reserve_request=self.admit,
                )

    def test_composition_rejects_mixed_firebase_projects(self):
        other_firestore = SimpleNamespace(project="demo-other")
        with patch.dict("os.environ", {}, clear=True):
            with self.assertRaisesRegex(ValueError, "same project"):
                build_firebase_solve_service(
                    self.firebase_app, other_firestore, search_scoped=self.retrieve, reserve_request=self.admit,
                )

    def test_quota_denial_precedes_model(self):
        self.admit.side_effect = SolveError("QUOTA_EXCEEDED")
        with self.assertRaisesRegex(SolveError, "QUOTA_EXCEEDED"):
            self.service.solve("Bearer test", self.body)
        self.provider.complete_json.assert_not_called()

    def test_http_contract(self):
        cases = [
            (None, self.body, 401, "UNAUTHENTICATED"),
            ("Bearer expired", self.body, 401, "UNAUTHENTICATED"),
            ("Bearer test", dict(self.body, question=" "), 400, "INVALID_INPUT"),
            ("Bearer test", dict(self.body, userId="other"), 400, "INVALID_INPUT"),
            ("Bearer test", dict(self.body, workspaceId="private"), 403, "FORBIDDEN"),
            ("Bearer test", dict(self.body, documentIds=["private"]), 403, "FORBIDDEN"),
            ("Bearer test", self.body, 200, None),
        ]
        with serve(self.service) as port:
            for token, body, status, error in cases:
                with self.subTest(status=status, error=error):
                    connection = HTTPConnection("127.0.0.1", port, timeout=3)
                    try:
                        headers = {"Content-Type": "application/json"}
                        if token:
                            headers["Authorization"] = token
                        connection.request("POST", "/v1/solve", json.dumps(body), headers)
                        response = connection.getresponse()
                        self.assertEqual(response.status, status)
                        payload = json.loads(response.read())
                        self.assertEqual(payload["error"]["code"] if error else payload["answer"], error or "2x")
                    finally:
                        connection.close()


class ProviderTest(unittest.TestCase):
    def test_environment_reports_missing_variable_names_without_values(self):
        with patch.dict("os.environ", {"AI_API_KEY": "private-test-key"}, clear=True):
            with self.assertRaisesRegex(ValueError, "^Missing model configuration: AI_BASE_URL, AI_MODEL$"):
                JsonModelProvider.from_environment()
        with patch.dict("os.environ", {}, clear=True):
            self.assertIsNone(JsonModelProvider.from_environment())

    def test_provider_parses_response_and_uses_timeout(self):
        envelope = {"choices": [{"finish_reason": "stop", "message": {"content": '{"answer":"4"}'}}]}
        transport = Mock(return_value=BytesIO(json.dumps(envelope).encode()))
        provider = JsonModelProvider("https://example.invalid/v1", "test", "test-key", open_request=transport)
        self.assertEqual(provider.complete_json("Solve", {"question": "2+2"}), {"answer": "4"})
        self.assertEqual(transport.call_args.kwargs["timeout"], 45)
        self.assertEqual(transport.call_args.args[0].full_url, "https://example.invalid/v1/chat/completions")

    def test_timeout_and_invalid_json_fail(self):
        for transport in [Mock(side_effect=TimeoutError), Mock(return_value=BytesIO(b"not json"))]:
            provider = JsonModelProvider("https://example.invalid/v1", "test", "test-key", open_request=transport)
            with self.assertRaises(ModelUnavailable):
                provider.complete_json("Solve", {})
