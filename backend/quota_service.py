"""Atomic per-(uid, workspace_id) quota reservation and entitlement store (F24 / shared backend)."""
from contextlib import closing
from datetime import datetime, timezone
from pathlib import Path
import sqlite3
from threading import Lock


def _utc_now() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%S.%f")[:-3] + "Z"


class QuotaStore:
    def __init__(
        self,
        database: Path,
        *,
        default_ai_requests: int = 8,
        default_storage_bytes: int = 16_384,
    ):
        self.database = Path(database)
        self.default_ai_requests = max(0, int(default_ai_requests))
        self.default_storage_bytes = max(0, int(default_storage_bytes))
        self.lock = Lock()
        self.database.parent.mkdir(parents=True, exist_ok=True)
        with closing(self._connect()) as connection:
            connection.execute("BEGIN IMMEDIATE")
            try:
                connection.execute(
                    """
                    CREATE TABLE IF NOT EXISTS workspace_quotas (
                        uid TEXT NOT NULL,
                        workspace_id TEXT NOT NULL,
                        plan TEXT NOT NULL,
                        ai_requests_remaining INTEGER NOT NULL,
                        storage_bytes_used INTEGER NOT NULL,
                        updated_at TEXT NOT NULL,
                        PRIMARY KEY (uid, workspace_id)
                    )
                    """
                )
                connection.execute(
                    """
                    CREATE TABLE IF NOT EXISTS quota_entitlement_history (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        uid TEXT NOT NULL,
                        workspace_id TEXT NOT NULL,
                        action TEXT NOT NULL,
                        plan TEXT NOT NULL,
                        delta_ai_requests INTEGER NOT NULL,
                        occurred_at TEXT NOT NULL
                    )
                    """
                )
                connection.execute("COMMIT")
            except Exception:
                connection.execute("ROLLBACK")
                raise

    def _connect(self):
        return sqlite3.connect(self.database, isolation_level=None, timeout=10)

    def _ensure_row(self, connection, uid: str, workspace_id: str, now: str):
        cursor = connection.execute(
            """
            INSERT OR IGNORE INTO workspace_quotas (
                uid, workspace_id, plan, ai_requests_remaining, storage_bytes_used, updated_at
            ) VALUES (?, ?, 'FREE', ?, ?, ?)
            """,
            (uid, workspace_id, self.default_ai_requests, self.default_storage_bytes, now),
        )
        if cursor.rowcount == 1:
            connection.execute(
                """
                INSERT INTO quota_entitlement_history (
                    uid, workspace_id, action, plan, delta_ai_requests, occurred_at
                ) VALUES (?, ?, 'PLAN_INITIALIZED', 'FREE', ?, ?)
                """,
                (uid, workspace_id, self.default_ai_requests, now),
            )

    def reserve_request(self, uid: str, workspace_id: str) -> bool:
        """Atomically decrements ai_requests_remaining by 1. Compatible with SolveService.reserve_request."""
        if not isinstance(uid, str) or not uid.strip() or not isinstance(workspace_id, str) or not workspace_id.strip():
            raise ValueError("uid and workspace_id are required.")
        now = _utc_now()
        with self.lock:
            with closing(self._connect()) as connection:
                connection.execute("BEGIN IMMEDIATE")
                try:
                    self._ensure_row(connection, uid, workspace_id, now)
                    cursor = connection.execute(
                        """
                        UPDATE workspace_quotas
                        SET ai_requests_remaining = ai_requests_remaining - 1, updated_at = ?
                        WHERE uid = ? AND workspace_id = ? AND ai_requests_remaining > 0
                        """,
                        (now, uid, workspace_id),
                    )
                    reserved = cursor.rowcount == 1
                    connection.execute("COMMIT")
                    return reserved
                except Exception:
                    connection.execute("ROLLBACK")
                    raise

    def get_quota(self, uid: str, workspace_id: str) -> dict:
        if not isinstance(uid, str) or not uid.strip() or not isinstance(workspace_id, str) or not workspace_id.strip():
            raise ValueError("uid and workspace_id are required.")
        now = _utc_now()
        with self.lock:
            with closing(self._connect()) as connection:
                connection.execute("BEGIN IMMEDIATE")
                try:
                    self._ensure_row(connection, uid, workspace_id, now)
                    row = connection.execute(
                        """
                        SELECT plan, ai_requests_remaining, storage_bytes_used
                        FROM workspace_quotas
                        WHERE uid = ? AND workspace_id = ?
                        """,
                        (uid, workspace_id),
                    ).fetchone()
                    connection.execute("COMMIT")
                except Exception:
                    connection.execute("ROLLBACK")
                    raise
        plan, remaining, storage_bytes = row
        return {
            "workspaceId": workspace_id,
            "plan": plan,
            "aiRequestsRemaining": remaining,
            "storageBytesUsed": storage_bytes,
        }

    def simulate_upgrade(
        self,
        uid: str,
        workspace_id: str,
        *,
        plan: str = "PREMIUM",
        bonus_requests: int = 50,
    ) -> dict:
        if bonus_requests <= 0 or plan not in ("FREE", "PREMIUM"):
            raise ValueError("Invalid simulated upgrade parameters.")
        now = _utc_now()
        with self.lock:
            with closing(self._connect()) as connection:
                connection.execute("BEGIN IMMEDIATE")
                try:
                    self._ensure_row(connection, uid, workspace_id, now)
                    connection.execute(
                        """
                        UPDATE workspace_quotas
                        SET plan = ?, ai_requests_remaining = ai_requests_remaining + ?, updated_at = ?
                        WHERE uid = ? AND workspace_id = ?
                        """,
                        (plan, bonus_requests, now, uid, workspace_id),
                    )
                    connection.execute(
                        """
                        INSERT INTO quota_entitlement_history (
                            uid, workspace_id, action, plan, delta_ai_requests, occurred_at
                        ) VALUES (?, ?, 'SIMULATED_UPGRADE', ?, ?, ?)
                        """,
                        (uid, workspace_id, plan, bonus_requests, now),
                    )
                    row = connection.execute(
                        """
                        SELECT plan, ai_requests_remaining, storage_bytes_used
                        FROM workspace_quotas
                        WHERE uid = ? AND workspace_id = ?
                        """,
                        (uid, workspace_id),
                    ).fetchone()
                    connection.execute("COMMIT")
                except Exception:
                    connection.execute("ROLLBACK")
                    raise
        current_plan, remaining, storage_bytes = row
        return {
            "workspaceId": workspace_id,
            "plan": current_plan,
            "aiRequestsRemaining": remaining,
            "storageBytesUsed": storage_bytes,
        }

    def history(self, uid: str, workspace_id: str) -> list[dict]:
        with self.lock:
            with closing(self._connect()) as connection:
                rows = connection.execute(
                    """
                    SELECT action, plan, delta_ai_requests, occurred_at
                    FROM quota_entitlement_history
                    WHERE uid = ? AND workspace_id = ?
                    ORDER BY id DESC
                    LIMIT 50
                    """,
                    (uid, workspace_id),
                ).fetchall()
        return [
            {
                "action": action,
                "plan": plan,
                "deltaAiRequests": delta,
                "occurredAt": occurred_at,
            }
            for action, plan, delta, occurred_at in rows
        ]
