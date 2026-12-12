"""Contract tests. Tokens, retrieval, quota and model are test doubles."""
from contextlib import contextmanager
from http.client import HTTPConnection
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from io import BytesIO
import json
from threading import Thread
import unittest
from unittest.mock import Mock

from .model_provider import JsonModelProvider, ModelUnavailable
from .solve_http import handle_solve_post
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
