import json
import unittest
from types import SimpleNamespace
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from tempfile import TemporaryDirectory
from threading import Thread
from urllib.error import HTTPError
from urllib.request import Request, urlopen

from embeddings import MultilingualEncoder
from seminar_search import FIXTURES, SeminarIndex, search_handler
from summary_service import SummaryModel, SummaryService, SummaryUnavailable
from backend.gemini_summary import GeminiSummaryModel
from backend.gemini_types import Failure, GatewayError


class FakeModelHandler(BaseHTTPRequestHandler):
    def do_POST(self):
        request = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        if self.path == "/redirect/chat/completions":
            self.send_response(307)
            self.send_header("Location", f"http://127.0.0.1:{self.server.server_port}/captured")
            self.end_headers()
            return
        if self.path == "/captured":
            self.server.redirect_received = True
            self.send_response(500)
            self.end_headers()
            return
        passages = json.loads(request["messages"][1]["content"])
        self.server.request_body = request
        self.server.authorization = self.headers.get("Authorization")
        rule = next(passage for passage in passages if "d/dx(x^n)" in passage["text"])
        result = {"segments": [{"text": "The power rule differentiates a power.",
                                "sourceIds": [rule["sourceId"]]}]}
        content = json.dumps({"choices": [{"finish_reason": "stop", "message": {"content": json.dumps(result)}}]}).encode()
        self.send_response(200)
        self.send_header("Content-Length", str(len(content)))
        self.end_headers()
        self.wfile.write(content)

    def log_message(self, *args):
        pass


class SummaryTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.directory = TemporaryDirectory()
        cls.addClassCleanup(cls.directory.cleanup)
        cls.index = SeminarIndex(FIXTURES, MultilingualEncoder(), Path(cls.directory.name) / "uploads.db")
        cls.provider = ThreadingHTTPServer(("127.0.0.1", 0), FakeModelHandler)
        cls.provider_thread = Thread(target=cls.provider.serve_forever, daemon=True)
        cls.provider_thread.start()
        cls.model = SummaryModel(f"http://127.0.0.1:{cls.provider.server_port}/v1", "test-model", "test-key")
        cls.api = ThreadingHTTPServer(("127.0.0.1", 0), search_handler(cls.index, SummaryService(cls.index, cls.model)))
        cls.api_thread = Thread(target=cls.api.serve_forever, daemon=True)
        cls.api_thread.start()

    @classmethod
    def tearDownClass(cls):
        for server, thread in ((cls.api, cls.api_thread), (cls.provider, cls.provider_thread)):
            server.shutdown()
            thread.join()
            server.server_close()

    def post(self, **updates):
        payload = {
            "workspaceId": "demo-math", "documentId": "calculus-derivatives",
            "documentVersion": 1, "length": "short", "language": "en",
        }
        payload.update(updates)
        request = Request(f"http://127.0.0.1:{self.api.server_port}/v1/summary",
                          json.dumps(payload).encode(), {"Content-Type": "application/json"})
        try:
            response = urlopen(request, timeout=10)
        except HTTPError as error:
            response = error
        with response:
            return response.status, json.load(response)

    def test_summary_uses_actual_pdf_sources(self):
        status, result = self.post()
        self.assertEqual(200, status)
        self.assertEqual("test-model", self.provider.request_body["model"])
        self.assertEqual("Bearer test-key", self.provider.authorization)
        citation = result["segments"][0]["citations"][0]
        self.assertEqual(("calculus-derivatives", 1, 2), (
            citation["documentId"], citation["documentVersion"], citation["pageNumber"],
        ))
        self.assertIn("lũy thừa", citation["excerpt"])

    def test_invalid_scope_and_settings(self):
        self.assertEqual(403, self.post(workspaceId="other")[0])
        self.assertEqual(403, self.post(documentId="missing")[0])
        self.assertEqual(400, self.post(documentVersion=2)[0])
        self.assertEqual(400, self.post(language="other")[0])

    def test_invalid_model_citation_and_unconfigured_model_fail(self):
        class BadModel:
            def generate(self, passages, length, language):
                return [{"text": "invented", "sourceIds": ["unknown"]}]

        with self.assertRaises(SummaryUnavailable):
            SummaryService(self.index, BadModel()).generate("demo-math", "calculus-derivatives", 1, "short", "en")
        with self.assertRaises(SummaryUnavailable):
            SummaryService(self.index, None).generate("demo-math", "calculus-derivatives", 1, "short", "en")

    def test_changed_source_is_rejected_after_model_returns(self):
        index = self.index
        original = index.documents["calculus-derivatives"]

        class ChangingModel:
            def generate(self, passages, length, language):
                with index.lock:
                    index.documents["calculus-derivatives"] = object()
                return [{"text": "A summary", "sourceIds": [passages[0]["sourceId"]]}]

        try:
            with self.assertRaises(SummaryUnavailable):
                SummaryService(index, ChangingModel()).generate("demo-math", "calculus-derivatives", 1, "short", "en")
        finally:
            with index.lock:
                index.documents["calculus-derivatives"] = original

    def test_model_credentials_are_not_forwarded_through_redirect(self):
        self.provider.redirect_received = False
        model = SummaryModel(f"http://127.0.0.1:{self.provider.server_port}/redirect", "test-model", "test-key")
        with self.assertRaises(SummaryUnavailable):
            model.generate([{"sourceId": "source", "text": "text"}], "short", "en")
        self.assertFalse(self.provider.redirect_received)

    def test_gemini_adapter_uses_indexed_sources_and_checks_references(self):
        class Gateway:
            async def generate(self, request):
                self.request = request
                source = json.loads(request.prompt)[0]
                return SimpleNamespace(value={"segments": [{"text": "A cited summary", "sourceIds": [source["sourceId"]]}]})

        gateway = Gateway()
        result = SummaryService(self.index, GeminiSummaryModel(gateway)).generate(
            "demo-math", "calculus-derivatives", 1, "short", "vi"
        )
        self.assertEqual("F07", gateway.request.feature)
        self.assertIn("Vietnamese", gateway.request.instructions)
        self.assertIsNotNone(gateway.request.schema)
        self.assertEqual("calculus-derivatives", result["segments"][0]["citations"][0]["documentId"])

        class InventedSource:
            async def generate(self, request):
                return SimpleNamespace(value={"segments": [{"text": "Unsupported", "sourceIds": ["invented"]}]})

        with self.assertRaises(SummaryUnavailable):
            SummaryService(self.index, GeminiSummaryModel(InventedSource())).generate(
                "demo-math", "calculus-derivatives", 1, "short", "en"
            )

    def test_gemini_gateway_failure_is_unavailable(self):
        class FailedGateway:
            async def generate(self, request):
                raise GatewayError(Failure.QUOTA)

        with self.assertRaises(SummaryUnavailable):
            SummaryService(self.index, GeminiSummaryModel(FailedGateway())).generate(
                "demo-math", "calculus-derivatives", 1, "short", "en"
            )
