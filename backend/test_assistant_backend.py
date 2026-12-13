from concurrent.futures import ThreadPoolExecutor
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
from pathlib import Path
from tempfile import TemporaryDirectory
from threading import Thread
import unittest
from urllib.error import HTTPError
from urllib.request import Request, urlopen

from .chat_http import handle_chat_post
from .chat_service import ChatDocumentScope, ChatError, ChatHistoryStore, ChatService
from .learning_events_service import LearningEventStore
from .quota_service import QuotaStore
from .solve_service import DocumentScope, SolveService


class _FakeModel:
    def complete_json(self, _instructions, _data):
        return {"answer": "2x", "steps": ["Power rule."], "sourceIds": []}


class _FakeChatStreamModel:
    def __init__(self, deltas, *, fail_after=None):
        self.deltas = deltas
        self.fail_after = fail_after
        self.calls = []

    def check_configuration(self):
        return None

    def stream_answer(self, *, prompt: str, instructions: str):
        self.calls.append((prompt, instructions))
        for index, delta in enumerate(self.deltas):
            yield delta
            if self.fail_after is not None and index + 1 >= self.fail_after:
                raise ChatError("UNAVAILABLE")


class AssistantBackendTest(unittest.TestCase):
    def test_atomic_quota_store_allows_only_one_of_two_concurrent_requests(self):
        with TemporaryDirectory() as directory:
            store = QuotaStore(Path(directory) / "quota.sqlite3", default_ai_requests=1)
            with ThreadPoolExecutor(max_workers=2) as pool:
                outcomes = list(
                    pool.map(lambda _: store.reserve_request("student-1", "demo-math"), range(2))
                )
            self.assertEqual(outcomes.count(True), 1)
            self.assertEqual(outcomes.count(False), 1)
            self.assertEqual(store.get_quota("student-1", "demo-math")["aiRequestsRemaining"], 0)
            # Independent user/workspace scope keeps its own quota.
            self.assertTrue(store.reserve_request("student-2", "demo-math"))
            upgraded = store.simulate_upgrade("student-1", "demo-math", bonus_requests=10)
            self.assertEqual(upgraded["plan"], "PREMIUM")
            self.assertEqual(upgraded["aiRequestsRemaining"], 10)
            self.assertEqual(len(store.history("student-1", "demo-math")), 2)

    def test_quota_store_integrates_with_solve_service(self):
        from .solve_service import SolveError

        with TemporaryDirectory() as directory:
            store = QuotaStore(Path(directory) / "solve-quota.sqlite3", default_ai_requests=1)

            def admit(uid, workspace_id):
                if not store.reserve_request(uid, workspace_id):
                    raise SolveError("QUOTA_EXCEEDED")

            service = SolveService(
                verify_token=lambda token: "u1" if token == "tok" else "",
                authorize=lambda _uid, _ws, ids: {doc: DocumentScope(1, 2) for doc in ids},
                retrieve=lambda _uid, _req, _scope: [],
                admit=admit,
                provider=_FakeModel(),
            )
            first = service.solve("Bearer tok", {"workspaceId": "ws", "documentIds": [], "question": "2+2"})
            self.assertEqual(first["answer"], "2x")
            with self.assertRaises(SolveError) as second_err:
                service.solve("Bearer tok", {"workspaceId": "ws", "documentIds": [], "question": "2+2"})
            self.assertEqual(second_err.exception.code, "QUOTA_EXCEEDED")

    def test_learning_event_store_deduplicates_and_isolates_scope(self):
        with TemporaryDirectory() as directory:
            store = LearningEventStore(Path(directory) / "events.sqlite3")
            event = {
                "eventId": "f18-attempt-1",
                "workspaceId": "demo-math",
                "featureId": "F18",
                "occurredAt": "2026-12-13T09:00:00Z",
                "topic": "Đạo hàm",
            }
            created_first, _ = store.record_event("student-1", event)
            created_dup, _ = store.record_event("student-1", event)
            self.assertTrue(created_first)
            self.assertFalse(created_dup)
            store.record_event(
                "student-1",
                {
                    "eventId": "f13-card-1",
                    "workspaceId": "demo-math",
                    "featureId": "F13",
                    "occurredAt": "2026-12-13T10:00:00Z",
                    "topic": "Quy tắc lũy thừa",
                },
            )
            summary = store.summarize("student-1", "demo-math")
            self.assertEqual(summary["quizzesSubmitted"], 1)
            self.assertEqual(summary["flashcardsReviewed"], 1)
            self.assertEqual(summary["totalEvents"], 2)
            self.assertEqual(store.list_events("student-2", "demo-math"), [])
            self.assertEqual(store.list_events("student-1", "other-ws"), [])

    def test_chat_http_sse_streaming_scope_quota_and_midstream_error(self):
        with TemporaryDirectory() as directory:
            db = Path(directory) / "chat.sqlite3"
            quota = QuotaStore(db, default_ai_requests=2)
            history = ChatHistoryStore(db)
            model = _FakeChatStreamModel(["Đạo hàm ", "là tốc độ thay đổi."])
            citation = {
                "documentId": "calculus-derivatives",
                "documentVersion": 1,
                "pageNumber": 1,
                "chunkId": "c1",
                "excerpt": "Đạo hàm đo tốc độ thay đổi tức thời.",
            }
            service = ChatService(
                verify_token=lambda auth: "student-1" if auth == "Bearer ok" else "",
                authorize=lambda _uid, ws, ids: (
                    {"calculus-derivatives": ChatDocumentScope(1, 2)}
                    if ws == "demo-math" and ids == ("calculus-derivatives",)
                    else {}
                ),
                retrieve=lambda _uid, _req, _scope: [citation],
                admit=quota.reserve_request,
                stream_model=model,
                history_store=history,
            )

            class Handler(BaseHTTPRequestHandler):
                def log_message(self, *_args):
                    return

                def do_POST(self):
                    if not handle_chat_post(self, service):
                        self.send_response(404)
                        self.end_headers()

            server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
            thread = Thread(target=server.serve_forever, daemon=True)
            thread.start()
            self.addCleanup(lambda: (server.shutdown(), server.server_close()))
            url = f"http://127.0.0.1:{server.server_port}/v1/chat"

            # Unauthenticated request returns 401 JSON before streaming.
            req_unauth = Request(
                url,
                data=json.dumps({
                    "workspaceId": "demo-math",
                    "documentIds": ["calculus-derivatives"],
                    "message": "Hello",
                }).encode("utf-8"),
                headers={"Content-Type": "application/json"},
                method="POST",
            )
            with self.assertRaises(HTTPError) as unauth_err:
                urlopen(req_unauth, timeout=5)
            self.assertEqual(unauth_err.exception.code, 401)

            # Turn 1 streams SSE deltas + completed with conversationId & citation.
            req_ok = Request(
                url,
                data=json.dumps({
                    "workspaceId": "demo-math",
                    "documentIds": ["calculus-derivatives"],
                    "message": "Đạo hàm cho biết điều gì?",
                    "assistantInstructions": "Explain clearly",
                }).encode("utf-8"),
                headers={"Content-Type": "application/json", "Authorization": "Bearer ok"},
                method="POST",
            )
            with urlopen(req_ok, timeout=5) as resp:
                self.assertEqual(resp.status, 200)
                sse_text = resp.read().decode("utf-8")
            self.assertIn("event: text_delta", sse_text)
            self.assertIn("event: completed", sse_text)
            self.assertIn('"pageNumber": 1', sse_text)
            completed_line = [
                line[len("data: "):]
                for line in sse_text.splitlines()
                if line.startswith("data: ") and "conversationId" in line
            ][0]
            conv_id = json.loads(completed_line)["conversationId"]
            self.assertEqual(len(history.recent_turns("student-1", "demo-math", conv_id)), 1)

            # Mid-stream failure emits SSE error event.
            model.fail_after = 1
            req_mid_err = Request(
                url,
                data=json.dumps({
                    "workspaceId": "demo-math",
                    "documentIds": ["calculus-derivatives"],
                    "message": "Follow up",
                    "conversationId": conv_id,
                }).encode("utf-8"),
                headers={"Content-Type": "application/json", "Authorization": "Bearer ok"},
                method="POST",
            )
            with urlopen(req_mid_err, timeout=5) as resp2:
                sse_err = resp2.read().decode("utf-8")
            self.assertIn("event: text_delta", sse_err)
            self.assertIn("event: error", sse_err)
            self.assertIn("UNAVAILABLE", sse_err)

            # Quota is now exhausted (2 requests consumed).
            with self.assertRaises(HTTPError) as quota_err:
                urlopen(req_ok, timeout=5)
            self.assertEqual(quota_err.exception.code, 429)


if __name__ == "__main__":
    unittest.main()
