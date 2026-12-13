"""Idempotent F23 learning event store with (uid, eventId) deduplication."""
from contextlib import closing
from pathlib import Path
import re
import sqlite3
from threading import Lock

_VALID_FEATURES = frozenset(("F09", "F13", "F18", "F20", "F21"))
_VALID_ID = re.compile(r"[^/\x00-\x1f\x7f]{1,128}\Z")


def _valid_text(value, max_len: int) -> bool:
    return (
        isinstance(value, str)
        and bool(value.strip())
        and len(value) <= max_len
        and not any(0xD800 <= ord(ch) <= 0xDFFF for ch in value)
    )


class LearningEventStore:
    def __init__(self, database: Path):
        self.database = Path(database)
        self.lock = Lock()
        self.database.parent.mkdir(parents=True, exist_ok=True)
        with closing(self._connect()) as connection:
            connection.execute("BEGIN IMMEDIATE")
            try:
                connection.execute(
                    """
                    CREATE TABLE IF NOT EXISTS learning_events (
                        uid TEXT NOT NULL,
                        event_id TEXT NOT NULL,
                        workspace_id TEXT NOT NULL,
                        feature_id TEXT NOT NULL,
                        occurred_at TEXT NOT NULL,
                        topic TEXT NOT NULL,
                        PRIMARY KEY (uid, event_id)
                    )
                    """
                )
                connection.execute(
                    """
                    CREATE INDEX IF NOT EXISTS idx_learning_events_scope
                    ON learning_events (uid, workspace_id, occurred_at DESC)
                    """
                )
                connection.execute("COMMIT")
            except Exception:
                connection.execute("ROLLBACK")
                raise

    def _connect(self):
        return sqlite3.connect(self.database, isolation_level=None, timeout=10)

    def record_event(self, uid: str, payload: dict) -> tuple[bool, dict]:
        if not _valid_text(uid, 128) or not _VALID_ID.fullmatch(uid):
            raise ValueError("Invalid uid.")
        if not isinstance(payload, dict):
            raise ValueError("Invalid event payload.")

        event_id = payload.get("eventId")
        workspace_id = payload.get("workspaceId")
        feature_id = payload.get("featureId")
        occurred_at = payload.get("occurredAt")
        topic = payload.get("topic")

        if (
            not _valid_text(event_id, 128)
            or not _VALID_ID.fullmatch(event_id)
            or not _valid_text(workspace_id, 128)
            or not _VALID_ID.fullmatch(workspace_id)
            or feature_id not in _VALID_FEATURES
            or not _valid_text(occurred_at, 64)
            or not _valid_text(topic, 256)
        ):
            raise ValueError("Invalid learning event fields.")

        normalized = {
            "eventId": event_id.strip(),
            "workspaceId": workspace_id.strip(),
            "featureId": feature_id,
            "occurredAt": occurred_at.strip(),
            "topic": topic.strip(),
        }

        with self.lock:
            with closing(self._connect()) as connection:
                connection.execute("BEGIN IMMEDIATE")
                try:
                    cursor = connection.execute(
                        """
                        INSERT OR IGNORE INTO learning_events (
                            uid, event_id, workspace_id, feature_id, occurred_at, topic
                        ) VALUES (?, ?, ?, ?, ?, ?)
                        """,
                        (
                            uid,
                            normalized["eventId"],
                            normalized["workspaceId"],
                            normalized["featureId"],
                            normalized["occurredAt"],
                            normalized["topic"],
                        ),
                    )
                    created = cursor.rowcount == 1
                    connection.execute("COMMIT")
                    return created, normalized
                except Exception:
                    connection.execute("ROLLBACK")
                    raise

    def list_events(self, uid: str, workspace_id: str) -> list[dict]:
        with self.lock:
            with closing(self._connect()) as connection:
                rows = connection.execute(
                    """
                    SELECT event_id, workspace_id, feature_id, occurred_at, topic
                    FROM learning_events
                    WHERE uid = ? AND workspace_id = ?
                    ORDER BY occurred_at DESC, event_id DESC
                    """,
                    (uid, workspace_id),
                ).fetchall()
        return [
            {
                "eventId": event_id,
                "workspaceId": ws,
                "featureId": feature_id,
                "occurredAt": occurred_at,
                "topic": topic,
            }
            for event_id, ws, feature_id, occurred_at, topic in rows
        ]

    def summarize(self, uid: str, workspace_id: str) -> dict:
        events = self.list_events(uid, workspace_id)
        counts = {"F09": 0, "F13": 0, "F18": 0, "F20": 0, "F21": 0}
        for event in events:
            feature = event["featureId"]
            if feature in counts:
                counts[feature] += 1
        return {
            "workspaceId": workspace_id,
            "flashcardsReviewed": counts["F13"],
            "quizzesSubmitted": counts["F18"],
            "tasksCompleted": counts["F09"],
            "problemsSolved": counts["F20"],
            "tutorChats": counts["F21"],
            "totalEvents": len(events),
        }
