"""Regression coverage for the authenticated, shared community API."""

from contextlib import closing
import concurrent.futures
import sqlite3
import tempfile
import unittest
from pathlib import Path
from uuid import uuid4

from fastapi.testclient import TestClient
from jsonschema import validate
import json

from .community_http import CommunityAccess, register_community
from .community_store import CommunityStore
from .document_search_http import create_document_app
from .solve_service import SolveError


class CommunityTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory(prefix="dailylearn-community-")
        self.addCleanup(directory.cleanup)
        self.path = Path(directory.name) / "community.sqlite3"
        self.store = CommunityStore(self.path, 3, self.chat_owner)
        self.client = self.make_client(self.store)
        self.addCleanup(self.client.close)

    def make_client(self, store):
        app = create_document_app(None)
        register_community(app, CommunityAccess(self.claims), store)
        return TestClient(app)

    @staticmethod
    def claims(token):
        if token not in {"owner", "reader", "third", "fourth", "fifth", "staff", "guest"}:
            raise SolveError("UNAUTHENTICATED")
        return {"uid": token, "firebase": {"sign_in_provider": "anonymous" if token == "guest" else "password"},
                "communityModerator": token == "staff"}

    @staticmethod
    def chat_owner(uid, kind, conversation, target):
        if uid in {"reader", "third", "fourth", "owner"} and (kind, conversation, target) == (
                "CHAT_MESSAGE", "thread-a", "msg-a"):
            return "owner"
        return None

    def request(self, method, path, uid=None, payload=None, status=200):
        headers = {"Authorization": f"Bearer {uid}"} if uid else {}
        result = self.client.request(method, f"/v1/community/{path}", headers=headers, json=payload)
        self.assertEqual(result.status_code, status, result.text)
        self.assertEqual(result.headers["Cache-Control"], "no-store")
        return result.json()

    def accept(self, uid):
        return self.request("POST", "terms", uid, {"version": 1})

    def post(self, request_id="post-one", body="Giải thích quy tắc lũy thừa", uid="owner", kind="SOLUTION"):
        return self.request("POST", "posts", uid,
                            {"requestId": request_id, "type": kind, "body": body, "subject": "Toán"})

    def report(self, uid, content_id, kind="POST", **other):
        return self.request("POST", "reports", uid, {"contentType": kind, "contentId": content_id, **other})

    def test_authentication_and_terms(self):
        for uid in (None, "forged", "guest"):
            self.request("GET", "posts", uid, status=401)
        self.assertFalse(self.request("GET", "session", "reader")["canModerate"])
        self.assertTrue(self.request("GET", "session", "staff")["canModerate"])
        status = self.request("GET", "terms", "owner")
        self.assertNotIn("acceptedVersion", status)
        schema = Path(__file__).parents[1] / "contracts/schemas/terms-status.schema.json"
        terms_schema = json.loads(schema.read_text(encoding="utf-8"))
        validate(status, terms_schema)
        self.request("POST", "terms", "owner", {"version": 2}, status=409)
        self.request("POST", "posts", "owner", {"requestId": "f1", "type": "QUESTION", "body": "Q"}, status=403)
        accepted = self.accept("owner")
        validate(accepted, terms_schema)
        self.assertEqual(accepted, self.accept("owner"))
        self.assertNotIn("acceptedVersion", self.request("GET", "terms", "reader"))

    def test_confirmed_content_projected_and_shared_across_users_and_restarts(self):
        self.accept("owner")
        self.assertEqual(self.request("GET", "posts", "reader")["items"], [])
        post = self.post()
        self.assertEqual(post, self.post())
        self.assertNotIn("requestId", post)
        self.assertNotIn("draftId", post)
        self.assertEqual(post["authorId"], "owner")
        self.assertEqual(self.request("GET", "posts", "reader")["items"], [post])
        self.request("POST", "posts", "owner",
                     {"requestId": "post-one", "type": "SOLUTION", "body": "Changed"}, status=409)
        self.request("POST", "posts", "owner",
                     {"requestId": "new", "type": "QUESTION", "body": "gs://private/notes.pdf"}, status=400)
        self.request("POST", "posts", "owner",
                     {"requestId": "new", "type": "QUESTION", "body": "Text", "authorId": "reader"}, status=400)
        self.request("POST", "posts", "owner",
                     {"requestId": "new", "type": "QUESTION", "body": "users/a/workspaces/b/file"}, status=400)
        with self.make_client(CommunityStore(self.path, 3)) as restarted:
            response = restarted.get("/v1/community/posts", headers={"Authorization": "Bearer reader"})
            self.assertEqual(response.json()["items"], [post])

    def test_page_cursor_has_no_gap_or_overlap(self):
        self.accept("owner")
        for number in range(32):
            self.post(f"post-{number}")
        page = self.request("GET", "posts", "reader")
        self.assertEqual(len(page["items"]), 30)
        last = self.request("GET", f"posts?before={page['nextCursor']}", "reader")
        self.assertEqual(len(last["items"]), 2)
        self.assertIsNone(last["nextCursor"])
        self.assertEqual(len({row["id"] for row in page["items"] + last["items"]}), 32)
        self.request("GET", "posts?before=invalid", "reader", status=400)

    def test_snapshot_only_public_fields_and_immutable(self):
        self.accept("owner")
        card = {"question": "Đạo hàm của x²?", "answer": "2x"}
        deck = {"requestId": "deck-share", "title": "Giải tích", "topic": "Toán", "cards": [card]}
        for bad in ({**deck, "cards": []}, {**deck, "cards": [{**card, "answer": " "}]}):
            self.request("POST", "decks", "owner", bad, status=400)
        for field, value in {"sourceDeckId": "local-id", "email": "private@example.invalid",
                             "authorDisplayName": "Private name"}.items():
            with self.subTest(private_field=field):
                self.request("POST", "decks", "owner", {**deck, field: value}, status=400)
        for field, value in {"citations": [], "notes": "Private note", "dueAtMillis": 10,
                             "cardId": "local-card-id"}.items():
            with self.subTest(private_field=field):
                self.request("POST", "decks", "owner", {**deck, "cards": [{**card, field: value}]}, status=400)
        self.assertEqual(self.request("GET", "decks", "reader")["items"], [])
        public = self.request("POST", "decks", "owner", deck)
        schema = Path(__file__).parents[1] / "contracts/schemas/shared-deck-snapshot.schema.json"
        validate(public, json.loads(schema.read_text(encoding="utf-8")))
        self.assertEqual(public, self.request("POST", "decks", "owner", deck))
        self.assertEqual(public, self.request("GET", f"decks/{public['sharedDeckId']}", "reader"))
        preview = self.request("GET", "decks", "reader")["items"][0]
        self.assertEqual(preview, {
            "schemaVersion": 1, "sharedDeckId": public["sharedDeckId"], "snapshotVersion": 1,
            "title": deck["title"], "topic": deck["topic"], "cardCount": 1,
        })
        self.assertEqual(set(public), {"schemaVersion", "sharedDeckId", "snapshotVersion", "title", "topic", "cards"})
        self.assertEqual(public["cards"], [card])
        self.request("POST", "decks", "owner", {**deck, "title": "Changed"}, status=409)
        with self.make_client(CommunityStore(self.path, 3)) as restarted:
            received = restarted.get(f"/v1/community/decks/{public['sharedDeckId']}",
                                     headers={"Authorization": "Bearer reader"})
            self.assertEqual(received.status_code, 200)
            self.assertEqual(received.json(), public)

    def test_like_is_idempotent_and_visible_to_each_reader(self):
        self.accept("owner")
        self.accept("reader")
        post = self.post()
        self.assertEqual(self.request("GET", "posts", "reader")["items"][0]["likeCount"], 0)
        first = self.request("POST", f"posts/{post['id']}/like", "reader", {"liked": True})
        self.assertEqual(first, {"liked": True, "likeCount": 1})
        self.assertEqual(self.request("POST", f"posts/{post['id']}/like", "reader", {"liked": True}), first)
        self.assertTrue(self.request("GET", f"posts/{post['id']}", "reader")["likedByViewer"])
        self.assertEqual(self.request("GET", f"posts/{post['id']}", "owner")["likeCount"], 1)
        second = self.request("POST", f"posts/{post['id']}/like", "reader", {"liked": False})
        self.assertEqual(second, {"liked": False, "likeCount": 0})
        self.assertFalse(self.request("GET", f"posts/{post['id']}", "reader")["likedByViewer"])

    def test_owner_can_edit_post_and_other_accounts_cannot(self):
        self.accept("owner")
        self.accept("reader")
        post = self.post(body="Nội dung ban đầu")
        edited = {"type": "QUESTION", "body": "Nội dung đã sửa", "title": "Câu hỏi mới", "subject": "Đại số"}
        updated = self.request("PUT", f"posts/{post['id']}", "owner", edited)
        self.assertEqual(updated["id"], post["id"])
        self.assertEqual(updated["body"], edited["body"])
        self.assertEqual(updated["title"], edited["title"])
        self.assertEqual(self.request("GET", f"posts/{post['id']}", "reader")["body"], edited["body"])
        self.request("PUT", f"posts/{post['id']}", "reader", edited, status=403)
        self.request("PUT", f"posts/{post['id']}", "owner",
                     {**edited, "body": "gs://private/source.pdf"}, status=400)

    def test_owner_can_mark_question_resolved_and_state_survives_edit(self):
        self.accept("owner")
        self.accept("reader")
        post = self.post(request_id="resolved-post", body="Cần lời giải", kind="QUESTION")
        comments = f"posts/{post['id']}/comments"
        comment = {"requestId": "answer-one", "body": "Áp dụng quy tắc lũy thừa."}
        self.request("POST", comments, "reader", {**comment, "body": " \n "}, status=400)
        sent = self.request("POST", comments, "reader", comment)
        self.assertEqual(self.request("POST", comments, "reader", comment), sent)
        self.assertEqual(self.request("GET", comments, "owner")["items"], [sent])
        self.request("POST", f"posts/{post['id']}/resolved", "reader", {"resolved": True}, status=403)
        self.assertEqual(
            self.request("POST", f"posts/{post['id']}/resolved", "owner", {"resolved": True}),
            {"resolved": True, "id": post["id"]},
        )
        self.assertTrue(self.request("GET", f"posts/{post['id']}", "reader")["resolved"])
        self.assertTrue(self.request("GET", "posts/mine", "owner")["items"][0]["resolved"])
        self.assertEqual(self.post(request_id="resolved-post", body="Cần lời giải", kind="QUESTION")["id"], post["id"])
        self.assertEqual(len(self.request("GET", "posts", "reader")["items"]), 1)
        self.request("PUT", f"posts/{post['id']}", "owner",
                     {"type": "QUESTION", "body": "Cần lời giải cập nhật"})
        self.assertTrue(self.request("GET", f"posts/{post['id']}", "reader")["resolved"])
        with self.make_client(CommunityStore(self.path, 3)) as restarted:
            path = f"/v1/community/posts/{post['id']}"
            self.assertTrue(restarted.get(path, headers={"Authorization": "Bearer reader"}).json()["resolved"])
        self.assertEqual(
            self.request("POST", f"posts/{post['id']}/resolved", "owner", {"resolved": False}),
            {"resolved": False, "id": post["id"]},
        )
        self.assertFalse(self.request("GET", f"posts/{post['id']}", "reader")["resolved"])

    def test_solution_cannot_be_marked_resolved_and_type_change_clears_state(self):
        self.accept("owner")
        post = self.post(kind="QUESTION")
        path = f"posts/{post['id']}"
        self.request("POST", f"{path}/resolved", "owner", {"resolved": True})
        updated = self.request("PUT", path, "owner", {"type": "SOLUTION", "body": "Đây là lời giải"})
        self.assertNotIn("resolved", updated)
        self.request("POST", f"{path}/resolved", "owner", {"resolved": True}, status=400)
        updated = self.request("PUT", path, "owner", {"type": "QUESTION", "body": "Đây là câu hỏi"})
        self.assertFalse(updated.get("resolved", False))

    def test_legacy_solution_resolution_is_hidden_and_publish_retry_reuses_post(self):
        self.accept("owner")
        post_id = self.post()["id"]
        with closing(sqlite3.connect(self.path)) as db, db:
            row = db.execute("SELECT payload FROM items WHERE id = ?", (post_id,)).fetchone()
            payload = {**json.loads(row[0]), "resolved": True}
            db.execute("UPDATE items SET payload = ? WHERE id = ?", (json.dumps(payload), post_id))

        self.assertNotIn("resolved", self.request("GET", "posts/mine", "owner")["items"][0])
        self.assertNotIn("resolved", self.request("GET", f"posts/{post_id}", "reader"))
        self.assertEqual(self.post()["id"], post_id)

    def test_owner_can_delete_post_and_deleted_content_disappears(self):
        self.accept("owner")
        self.accept("reader")
        post = self.post(body="Bài sẽ xóa")
        self.request("DELETE", f"posts/{post['id']}", "reader", status=403)
        self.assertEqual(self.request("DELETE", f"posts/{post['id']}", "owner"),
                         {"deleted": True, "id": post["id"]})
        self.request("GET", f"posts/{post['id']}", "owner", status=404)
        self.assertEqual(self.request("GET", "posts", "reader")["items"], [])
        self.request("DELETE", f"posts/{post['id']}", "owner", status=404)

    def test_saved_posts_are_idempotent_private_and_removable(self):
        self.accept("owner")
        self.accept("reader")
        post = self.post()
        self.assertEqual(self.request("GET", "posts/saved", "reader")["items"], [])
        self.assertEqual(self.request("POST", f"posts/{post['id']}/save", "reader", {"saved": True}),
                         {"saved": True})
        self.assertEqual(self.request("POST", f"posts/{post['id']}/save", "reader", {"saved": True}),
                         {"saved": True})
        self.assertEqual(self.request("GET", "posts/saved", "reader")["items"][0]["id"], post["id"])
        self.assertEqual(self.request("GET", "posts/mine", "owner")["items"][0]["id"], post["id"])
        self.assertEqual(self.request("GET", "posts/mine", "reader")["items"], [])
        self.assertEqual(self.request("POST", f"posts/{post['id']}/save", "reader", {"saved": False}),
                         {"saved": False})
        self.assertEqual(self.request("GET", "posts/saved", "reader")["items"], [])

    def test_removed_bookmark_is_private_and_contains_no_post_content(self):
        self.accept("owner")
        post = self.post(body="Nội dung đã gỡ")
        path = f"posts/{post['id']}"
        saved_path = "posts/saved?includeUnavailable=true"
        self.request("POST", f"{path}/save", "reader", {"saved": True})
        self.request("DELETE", path, "owner")

        self.request("GET", path, "reader", status=404)
        self.request("POST", f"{path}/save", "reader", {"saved": True}, status=404)
        self.assertEqual(self.request("GET", "posts", "reader")["items"], [])
        self.assertEqual(self.request("GET", "posts/saved", "reader")["items"], [])
        placeholder = {"id": post["id"], "unavailable": True}
        self.assertEqual(self.request("GET", saved_path, "reader")["items"], [placeholder])
        self.assertEqual(self.request("GET", saved_path, "third")["items"], [])
        self.request("POST", f"{path}/save", "third", {"saved": False})
        self.assertEqual(self.request("GET", saved_path, "reader")["items"], [placeholder])

        self.request("POST", "blocks", "owner", {"userId": "reader", "blocked": True})
        self.assertEqual(self.request("GET", saved_path, "reader")["items"], [])
        self.request("POST", "blocks", "owner", {"userId": "reader", "blocked": False})
        with self.make_client(CommunityStore(self.path, 3)) as restarted:
            saved = restarted.get(f"/v1/community/{saved_path}", headers={"Authorization": "Bearer reader"})
            self.assertEqual(saved.json()["items"], [placeholder])
        for _ in range(2):
            self.assertEqual(self.request("POST", f"{path}/save", "reader", {"saved": False}), {"saved": False})
        self.assertEqual(self.request("GET", saved_path, "reader")["items"], [])

    def test_block_both_directions_and_unblock(self):
        self.accept("owner")
        self.accept("reader")
        one = self.post()
        two = self.post(uid="reader")
        path = f"posts/{one['id']}/comments"
        data = {"requestId": "comment-one", "body": "Cảm ơn bạn"}
        comment = self.request("POST", path, "reader", data)
        self.assertEqual(self.request("POST", path, "reader", data), comment)
        self.request("POST", "blocks", "reader", {"userId": "owner", "blocked": True})
        self.assertEqual(self.request("GET", "blocks", "reader")["items"], ["owner"])
        self.assertEqual(self.request("GET", "blocks", "owner")["items"], [])
        self.assertEqual(self.request("GET", "posts", "owner")["items"], [one])
        self.assertEqual(self.request("GET", "posts", "reader")["items"], [two])
        self.assertEqual(self.request("GET", path, "owner")["items"], [])
        self.request("GET", path, "reader", status=404)
        self.request("POST", path, "reader", data, status=404)
        self.request("POST", "blocks", "reader", {"userId": "owner", "blocked": False})
        self.assertEqual(self.request("GET", path, "owner")["items"], [comment])

    def test_three_distinct_reports_moderator_role_and_restore(self):
        self.accept("owner")
        post_id = self.post()["id"]
        first = self.report("reader", post_id)
        duplicate = self.report("reader", post_id)
        self.assertEqual(first["reportId"], duplicate["reportId"])
        self.assertTrue(duplicate["alreadyReported"])
        self.assertEqual(self.report("third", post_id)["moderationStatus"], "VISIBLE")
        self.assertEqual(self.report("fourth", post_id)["moderationStatus"], "PENDING_REVIEW")
        self.assertEqual(self.request("GET", "posts", "reader")["items"], [])
        target = {"contentType": "POST", "contentId": post_id}
        self.request("GET", "moderation", "owner", status=403)
        self.request("POST", "moderation", "reader", {**target, "moderationStatus": "VISIBLE"}, status=403)
        queue = self.request("GET", "moderation", "staff")["items"]
        self.assertEqual(queue[0]["contentId"], post_id)
        self.assertNotIn("reporter", queue[0])
        self.request("POST", "moderation", "staff", {**target, "moderationStatus": "REMOVED"})
        self.assertEqual(self.report("reader", post_id)["moderationStatus"], "REMOVED")
        self.request("POST", "moderation", "staff", {**target, "moderationStatus": "VISIBLE"})
        self.assertEqual(self.report("reader", post_id)["reportId"], first["reportId"])
        self.assertEqual(self.report("fifth", post_id)["moderationStatus"], "VISIBLE")
        self.assertEqual(self.request("GET", "posts", "reader")["items"][0]["id"], post_id)
        with closing(sqlite3.connect(self.path)) as db:
            decisions = db.execute("""
                SELECT moderator, previous_status, status FROM moderation_decisions WHERE target = ? ORDER BY id
            """, (post_id,)).fetchall()
        self.assertEqual(decisions, [("staff", "PENDING_REVIEW", "REMOVED"), ("staff", "REMOVED", "VISIBLE")])

    def test_comment_moderation_does_not_remove_its_post(self):
        self.accept("owner")
        self.accept("reader")
        post_id = self.post()["id"]
        path = f"posts/{post_id}/comments"
        comment = self.request("POST", path, "reader", {"requestId": "comment-one", "body": "A comment"})
        for reporter in ("owner", "third", "fourth"):
            result = self.report(reporter, comment["id"], "COMMENT")
        self.assertEqual(result["moderationStatus"], "PENDING_REVIEW")
        self.assertEqual(self.request("GET", path, "fifth")["items"], [])
        self.assertEqual(self.request("GET", "posts", "fifth")["items"][0]["id"], post_id)

    def test_chat_report_requires_authorized_membership_and_exact_conversation(self):
        data = {"contentType": "CHAT_MESSAGE", "contentId": "msg-a"}
        self.request("POST", "reports", "reader", data, status=400)
        self.request("POST", "reports", "fifth", {**data, "conversationId": "thread-a"}, status=403)
        self.request("POST", "reports", "reader", {**data, "conversationId": "thread-b"}, status=403)
        for user in ("reader", "third", "fourth"):
            result = self.report(user, "msg-a", "CHAT_MESSAGE", conversationId="thread-a")
        self.assertEqual(result["moderationStatus"], "PENDING_REVIEW")
        self.assertEqual(self.request("POST", "status", "reader",
                                      {**data, "conversationId": "thread-a"})["moderationStatus"], "PENDING_REVIEW")
        with self.make_client(CommunityStore(self.path, 3)) as unconnected:
            response = unconnected.post("/v1/community/reports", headers={"Authorization": "Bearer reader"},
                                        json={**data, "conversationId": "thread-a"})
            self.assertEqual(response.status_code, 403)

    def test_concurrent_retry_publishes_only_one_post(self):
        self.accept("owner")
        key = str(uuid4())
        with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
            results = list(pool.map(lambda _: self.post(request_id=key), range(8)))
        self.assertEqual(len({row["id"] for row in results}), 1)
        self.assertEqual(len(self.request("GET", "posts", "reader")["items"]), 1)


if __name__ == "__main__":
    unittest.main()
