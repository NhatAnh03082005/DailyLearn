"""Server-owned community data for authenticated DailyLearn users."""

from contextlib import contextmanager
from dataclasses import dataclass
import json
from pathlib import Path
import re
import sqlite3
import time
from uuid import uuid4

from .solve_service import SolveError


@dataclass(frozen=True)
class CommunityActor:
    uid: str
    can_moderate: bool = False


_PRIVATE_LOCATION = re.compile(
    r"gs://|file://|https?://(?:[a-z0-9-]+\.)?(?:firebasestorage|storage)\.googleapis\.com/"
    r"|users[/\\][^/\\\s]+[/\\]workspaces[/\\][^/\\\s]+", re.IGNORECASE,
)


def public_text(value):
    text = value.strip()
    if not text or _PRIVATE_LOCATION.search(text):
        raise SolveError("INVALID_INPUT")
    return text


class CommunityStore:
    terms_version = 1

    def __init__(self, path, report_threshold, chat_owner=None):
        if report_threshold < 1:
            raise ValueError("The report threshold must be positive.")
        self.path = Path(path)
        self.path.parent.mkdir(parents=True, exist_ok=True)
        self.report_threshold = report_threshold
        # The trusted chat service checks active membership and the exact target.
        self.chat_owner = chat_owner
        with self._transaction() as db:
            db.executescript("""
                CREATE TABLE IF NOT EXISTS terms (
                    uid TEXT PRIMARY KEY, version INTEGER NOT NULL, accepted_at INTEGER NOT NULL
                );
                CREATE TABLE IF NOT EXISTS blocks (
                    actor TEXT NOT NULL, target TEXT NOT NULL, PRIMARY KEY(actor, target)
                );
                CREATE TABLE IF NOT EXISTS items (
                    id TEXT PRIMARY KEY, kind TEXT NOT NULL, owner TEXT NOT NULL,
                    parent TEXT NOT NULL, request TEXT NOT NULL, payload TEXT NOT NULL,
                    created INTEGER NOT NULL, status TEXT NOT NULL DEFAULT 'VISIBLE',
                    UNIQUE(kind, owner, request)
                );
                CREATE INDEX IF NOT EXISTS community_feed ON items(kind, parent, status, created, id);
                CREATE TABLE IF NOT EXISTS reactions (
                    actor TEXT NOT NULL, kind TEXT NOT NULL, target TEXT NOT NULL,
                    created INTEGER NOT NULL, PRIMARY KEY(actor, kind, target)
                );
                CREATE INDEX IF NOT EXISTS community_reactions ON reactions(kind, target);
                CREATE TABLE IF NOT EXISTS bookmarks (
                    actor TEXT NOT NULL, target TEXT NOT NULL, created INTEGER NOT NULL,
                    PRIMARY KEY(actor, target)
                );
                CREATE INDEX IF NOT EXISTS community_bookmarks ON bookmarks(actor, created);
                CREATE TABLE IF NOT EXISTS reports (
                    id TEXT PRIMARY KEY, reporter TEXT NOT NULL, kind TEXT NOT NULL,
                    conversation TEXT NOT NULL, target TEXT NOT NULL, details TEXT,
                    reviewed INTEGER NOT NULL DEFAULT 0,
                    UNIQUE(reporter, kind, conversation, target)
                );
                CREATE INDEX IF NOT EXISTS community_reports ON reports(kind, conversation, target);
                CREATE TABLE IF NOT EXISTS moderation_decisions (
                    id INTEGER PRIMARY KEY, moderator TEXT NOT NULL, kind TEXT NOT NULL,
                    conversation TEXT NOT NULL, target TEXT NOT NULL, previous_status TEXT NOT NULL,
                    status TEXT NOT NULL, decided_at INTEGER NOT NULL
                );
                CREATE TABLE IF NOT EXISTS chat_moderation (
                    kind TEXT NOT NULL, conversation TEXT NOT NULL, target TEXT NOT NULL,
                    status TEXT NOT NULL, PRIMARY KEY(kind, conversation, target)
                );
            """)

    @contextmanager
    def _transaction(self, write=False):
        db = sqlite3.connect(self.path)
        db.row_factory = sqlite3.Row
        try:
            db.execute("BEGIN IMMEDIATE" if write else "BEGIN")
            yield db
            db.commit()
        except sqlite3.OperationalError:
            db.rollback()
            raise SolveError("UNAVAILABLE") from None
        finally:
            db.close()

    def terms(self, actor, version=None):
        with self._transaction(write=version is not None) as db:
            if version is not None:
                if version != self.terms_version:
                    raise SolveError("CONFLICT")
                db.execute("""
                    INSERT INTO terms VALUES (?, ?, ?)
                    ON CONFLICT(uid) DO UPDATE SET version = excluded.version, accepted_at = excluded.accepted_at
                    WHERE terms.version <> excluded.version
                """, (actor.uid, version, time.time_ns() // 1_000_000))
            row = db.execute("SELECT version, accepted_at FROM terms WHERE uid = ?", (actor.uid,)).fetchone()
            result = {"userId": actor.uid, "currentVersion": self.terms_version}
            if row:
                result.update(acceptedVersion=row["version"], acceptedAtMillis=row["accepted_at"])
            return result

    def blocked(self, actor, other):
        with self._transaction() as db:
            return self._blocked(db, actor.uid, other)

    @staticmethod
    def _blocked(db, actor, other):
        return db.execute("""
            SELECT 1 FROM blocks WHERE (actor = ? AND target = ?) OR (actor = ? AND target = ?)
        """, (actor, other, other, actor)).fetchone() is not None

    def block(self, actor, target, enabled):
        if actor.uid == target:
            raise SolveError("INVALID_INPUT")
        with self._transaction(write=True) as db:
            if enabled:
                db.execute("INSERT OR IGNORE INTO blocks VALUES (?, ?)", (actor.uid, target))
            else:
                db.execute("DELETE FROM blocks WHERE actor = ? AND target = ?", (actor.uid, target))
        return {"blocked": enabled}

    def blocks(self, actor):
        with self._transaction() as db:
            rows = db.execute("SELECT target FROM blocks WHERE actor = ? ORDER BY target", (actor.uid,))
            return {"items": [row["target"] for row in rows]}

    @staticmethod
    def _item(db, kind, item_id):
        row = db.execute("SELECT * FROM items WHERE kind = ? AND id = ?", (kind, item_id)).fetchone()
        if not row:
            raise SolveError("NOT_FOUND")
        return row

    def _visible(self, db, actor, kind, item_id):
        row = self._item(db, kind, item_id)
        if self._blocked(db, actor.uid, row["owner"]) or row["status"] != "VISIBLE":
            raise SolveError("NOT_FOUND")
        if kind == "COMMENT":
            self._visible(db, actor, "POST", row["parent"])
        return row

    @staticmethod
    def _public(row, db=None, actor=None):
        payload = json.loads(row["payload"])
        if row["kind"] == "DECK":
            return {"schemaVersion": 1, "sharedDeckId": row["id"], "snapshotVersion": 1, **payload}
        if row["kind"] == "POST" and payload["type"] != "QUESTION":
            payload.pop("resolved", None)
        result = {"id": row["id"], "authorId": row["owner"], "publishedAtMillis": row["created"], **payload}
        if db is not None and row["kind"] in ("POST", "COMMENT"):
            result["likeCount"] = db.execute(
                "SELECT COUNT(*) FROM reactions WHERE kind = ? AND target = ?",
                (row["kind"], row["id"]),
            ).fetchone()[0]
            result["likedByViewer"] = db.execute(
                "SELECT 1 FROM reactions WHERE actor = ? AND kind = ? AND target = ?",
                (actor.uid, row["kind"], row["id"]),
            ).fetchone() is not None
            result["savedByViewer"] = db.execute(
                "SELECT 1 FROM bookmarks WHERE actor = ? AND target = ?",
                (actor.uid, row["id"]),
            ).fetchone() is not None
        return result

    def publish(self, actor, kind, request_id, payload, parent=""):
        encoded = json.dumps(payload, ensure_ascii=False, sort_keys=True)
        with self._transaction(write=True) as db:
            accepted = db.execute("SELECT version FROM terms WHERE uid = ?", (actor.uid,)).fetchone()
            if not accepted or accepted["version"] != self.terms_version:
                raise SolveError("FORBIDDEN")
            if kind == "COMMENT":
                self._visible(db, actor, "POST", parent)
            previous = db.execute("SELECT * FROM items WHERE kind = ? AND owner = ? AND request = ?",
                                  (kind, actor.uid, request_id)).fetchone()
            if previous:
                previous_payload = json.loads(previous["payload"])
                if kind == "POST":
                    previous_payload.pop("resolved", None)
                if previous_payload != payload or previous["parent"] != parent:
                    raise SolveError("CONFLICT")
                return self._public(previous, db, actor)
            item_id = str(uuid4())
            db.execute("""
                INSERT INTO items(id, kind, owner, parent, request, payload, created) VALUES (?, ?, ?, ?, ?, ?, ?)
            """, (item_id, kind, actor.uid, parent, request_id, encoded, time.time_ns() // 1_000_000))
            return self._public(self._item(db, kind, item_id), db, actor)

    def update_post(self, actor, post_id, payload):
        with self._transaction(write=True) as db:
            accepted = db.execute("SELECT version FROM terms WHERE uid = ?", (actor.uid,)).fetchone()
            if not accepted or accepted["version"] != self.terms_version:
                raise SolveError("FORBIDDEN")
            row = self._item(db, "POST", post_id)
            if row["owner"] != actor.uid:
                raise SolveError("FORBIDDEN")
            if row["status"] != "VISIBLE":
                raise SolveError("NOT_FOUND")
            existing_payload = json.loads(row["payload"])
            if payload["type"] == existing_payload["type"] == "QUESTION" and "resolved" in existing_payload:
                payload = {**payload, "resolved": existing_payload["resolved"]}
            encoded = json.dumps(payload, ensure_ascii=False, sort_keys=True)
            db.execute("UPDATE items SET payload = ? WHERE kind = 'POST' AND id = ?",
                       (encoded, post_id))
            return self._public(self._item(db, "POST", post_id), db, actor)

    def set_resolved(self, actor, post_id, resolved):
        with self._transaction(write=True) as db:
            row = self._item(db, "POST", post_id)
            if row["owner"] != actor.uid:
                raise SolveError("FORBIDDEN")
            if row["status"] != "VISIBLE":
                raise SolveError("NOT_FOUND")
            payload = json.loads(row["payload"])
            if payload["type"] != "QUESTION":
                raise SolveError("INVALID_INPUT")
            payload["resolved"] = resolved
            db.execute("UPDATE items SET payload = ? WHERE kind = 'POST' AND id = ?",
                       (json.dumps(payload, ensure_ascii=False, sort_keys=True), post_id))
            return {"resolved": resolved, "id": post_id}

    def delete_post(self, actor, post_id):
        with self._transaction(write=True) as db:
            row = self._item(db, "POST", post_id)
            if row["owner"] != actor.uid:
                raise SolveError("FORBIDDEN")
            if row["status"] != "VISIBLE":
                raise SolveError("NOT_FOUND")
            db.execute("UPDATE items SET status = 'REMOVED' WHERE kind = 'POST' AND id = ?",
                       (post_id,))
            return {"deleted": True, "id": post_id}

    def list_items(self, actor, kind, parent="", before=None):
        with self._transaction() as db:
            if kind == "COMMENT":
                self._visible(db, actor, "POST", parent)
            created, item_id = (2**63 - 1, "") if before is None else before
            rows = db.execute("""
                SELECT item.* FROM items AS item
                WHERE item.kind = ? AND item.parent = ? AND item.status = 'VISIBLE'
                AND (item.created, item.id) < (?, ?)
                AND NOT EXISTS (
                    SELECT 1 FROM blocks WHERE (actor = ? AND target = item.owner)
                    OR (actor = item.owner AND target = ?)
                )
                ORDER BY item.created DESC, item.id DESC LIMIT 31
            """, (kind, parent, created, item_id, actor.uid, actor.uid)).fetchall()
            items = [self._public(row, db, actor) for row in rows[:30]]
            if kind == "DECK":
                for item in items:
                    item["cardCount"] = len(item.pop("cards"))
            cursor = f"{rows[29]['created']}.{rows[29]['id']}" if len(rows) > 30 else None
            return {"items": items, "nextCursor": cursor}

    def read_item(self, actor, kind, item_id):
        with self._transaction() as db:
            return self._public(self._visible(db, actor, kind, item_id), db, actor)

    def toggle_like(self, actor, target, enabled=None):
        with self._transaction(write=True) as db:
            self._visible(db, actor, "POST", target)
            existing = db.execute(
                "SELECT 1 FROM reactions WHERE actor = ? AND kind = 'POST' AND target = ?",
                (actor.uid, target),
            ).fetchone() is not None
            desired = (not existing) if enabled is None else enabled
            if desired and not existing:
                db.execute(
                    "INSERT INTO reactions(actor, kind, target, created) VALUES (?, 'POST', ?, ?)",
                    (actor.uid, target, time.time_ns() // 1_000_000),
                )
            elif not desired and existing:
                db.execute(
                    "DELETE FROM reactions WHERE actor = ? AND kind = 'POST' AND target = ?",
                    (actor.uid, target),
                )
            count = db.execute(
                "SELECT COUNT(*) FROM reactions WHERE kind = 'POST' AND target = ?",
                (target,),
            ).fetchone()[0]
            return {"liked": desired, "likeCount": count}

    def toggle_save(self, actor, target, enabled):
        with self._transaction(write=True) as db:
            if enabled:
                self._visible(db, actor, "POST", target)
                db.execute(
                    "INSERT INTO bookmarks(actor, target, created) VALUES (?, ?, ?) "
                    "ON CONFLICT(actor, target) DO NOTHING",
                    (actor.uid, target, time.time_ns() // 1_000_000),
                )
            else:
                db.execute(
                    "DELETE FROM bookmarks WHERE actor = ? AND target = ?",
                    (actor.uid, target),
                )
            return {"saved": enabled}

    def list_owned(self, actor, before=None):
        with self._transaction() as db:
            created, item_id = (2**63 - 1, "") if before is None else before
            rows = db.execute("""
                SELECT item.* FROM items AS item
                WHERE item.kind = 'POST' AND item.owner = ? AND item.status = 'VISIBLE'
                AND (item.created, item.id) < (?, ?)
                ORDER BY item.created DESC, item.id DESC LIMIT 31
            """, (actor.uid, created, item_id)).fetchall()
            items = [self._public(row, db, actor) for row in rows[:30]]
            cursor = f"{rows[29]['created']}.{rows[29]['id']}" if len(rows) > 30 else None
            return {"items": items, "nextCursor": cursor}

    def list_saved(self, actor, before=None, include_unavailable=False):
        with self._transaction() as db:
            created, item_id = (2**63 - 1, "") if before is None else before
            rows = db.execute("""
                SELECT item.* FROM items AS item
                JOIN bookmarks AS saved ON saved.target = item.id AND saved.actor = ?
                WHERE item.kind = 'POST' AND (item.status = 'VISIBLE' OR ?)
                AND (item.created, item.id) < (?, ?)
                AND NOT EXISTS (
                    SELECT 1 FROM blocks WHERE (actor = ? AND target = item.owner)
                    OR (actor = item.owner AND target = ?)
                )
                ORDER BY item.created DESC, item.id DESC LIMIT 31
            """, (actor.uid, include_unavailable, created, item_id, actor.uid, actor.uid)).fetchall()
            items = [
                self._public(row, db, actor) if row["status"] == "VISIBLE"
                else {"id": row["id"], "unavailable": True}
                for row in rows[:30]
            ]
            cursor = f"{rows[29]['created']}.{rows[29]['id']}" if len(rows) > 30 else None
            return {"items": items, "nextCursor": cursor}

    def moderation_status(self, actor, kind, target, conversation=""):
        owner = self._require_chat_owner(actor, kind, conversation, target) if conversation else None
        with self._transaction() as db:
            status, row = self._target(db, kind, target, conversation)
            if row:
                owner = row["owner"]
                if row["kind"] == "COMMENT":
                    parent = self._item(db, "POST", row["parent"])
                    if self._blocked(db, actor.uid, parent["owner"]):
                        raise SolveError("NOT_FOUND")
                    if parent["status"] != "VISIBLE":
                        status = parent["status"]
            if self._blocked(db, actor.uid, owner):
                raise SolveError("NOT_FOUND")
            return {"moderationStatus": status}

    def _require_chat_owner(self, actor, kind, conversation, target):
        owner = self.chat_owner(actor.uid, kind, conversation, target) if self.chat_owner else None
        if not owner:
            raise SolveError("FORBIDDEN")
        return owner

    def _target(self, db, kind, target, conversation):
        if conversation:
            row = db.execute("SELECT status FROM chat_moderation WHERE kind = ? AND conversation = ? AND target = ?",
                             (kind, conversation, target)).fetchone()
            return (row["status"] if row else "VISIBLE"), None
        row = self._item(db, kind, target)
        return row["status"], row

    @staticmethod
    def _set_status(db, kind, target, conversation, status):
        if conversation:
            db.execute("""
                INSERT INTO chat_moderation VALUES (?, ?, ?, ?)
                ON CONFLICT(kind, conversation, target) DO UPDATE SET status = excluded.status
            """, (kind, conversation, target, status))
        else:
            db.execute("UPDATE items SET status = ? WHERE id = ? AND kind = ?", (status, target, kind))

    def report(self, actor, kind, target, conversation="", details=None):
        owner = self._require_chat_owner(actor, kind, conversation, target) if conversation else None
        with self._transaction(write=True) as db:
            status, row = self._target(db, kind, target, conversation)
            if row:
                owner = row["owner"]
                if row["kind"] == "COMMENT":
                    parent = self._item(db, "POST", row["parent"])
                    if self._blocked(db, actor.uid, parent["owner"]):
                        raise SolveError("NOT_FOUND")
            if owner == actor.uid:
                raise SolveError("FORBIDDEN")
            previous = db.execute("""
                SELECT id FROM reports WHERE reporter = ? AND kind = ? AND conversation = ? AND target = ?
            """, (actor.uid, kind, conversation, target)).fetchone()
            if previous:
                return {"reportId": previous["id"], "alreadyReported": True, "moderationStatus": status}
            if status == "REMOVED" or self._blocked(db, actor.uid, owner):
                raise SolveError("NOT_FOUND")
            report_id = str(uuid4())
            db.execute("INSERT INTO reports(id, reporter, kind, conversation, target, details) VALUES (?, ?, ?, ?, ?, ?)",
                       (report_id, actor.uid, kind, conversation, target, details))
            count = db.execute("SELECT COUNT(*) FROM reports WHERE kind = ? AND conversation = ? AND target = ? AND reviewed = 0",
                               (kind, conversation, target)).fetchone()[0]
            if status == "VISIBLE" and count >= self.report_threshold:
                status = "PENDING_REVIEW"
                self._set_status(db, kind, target, conversation, status)
            return {"reportId": report_id, "alreadyReported": False, "moderationStatus": status}

    def review_queue(self, actor):
        if not actor.can_moderate:
            raise SolveError("FORBIDDEN")
        with self._transaction() as db:
            rows = db.execute("""
                SELECT kind, id AS target, parent, '' AS conversation, payload FROM items WHERE status = 'PENDING_REVIEW'
                UNION ALL
                SELECT kind, target, '' AS parent, conversation, NULL AS payload
                FROM chat_moderation WHERE status = 'PENDING_REVIEW'
                ORDER BY kind, target LIMIT 30
            """)
            return {"items": [
                {"contentType": r["kind"], "contentId": r["target"], "conversationId": r["conversation"] or None,
                 "body": json.loads(r["payload"])["body"] if r["payload"] is not None else None}
                for r in rows
            ]}

    def resolve(self, actor, kind, target, conversation, status):
        if not actor.can_moderate:
            raise SolveError("FORBIDDEN")
        with self._transaction(write=True) as db:
            current, _ = self._target(db, kind, target, conversation)
            if current == status:
                return {"moderationStatus": status}
            if current not in ("PENDING_REVIEW", "REMOVED"):
                raise SolveError("CONFLICT")
            self._set_status(db, kind, target, conversation, status)
            db.execute("""
                INSERT INTO moderation_decisions(moderator, kind, conversation, target, previous_status, status, decided_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
            """, (actor.uid, kind, conversation, target, current, status, time.time_ns() // 1_000_000))
            if status == "VISIBLE":
                db.execute("UPDATE reports SET reviewed = 1 WHERE kind = ? AND conversation = ? AND target = ?",
                           (kind, conversation, target))
            return {"moderationStatus": status}
