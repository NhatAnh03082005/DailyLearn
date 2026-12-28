"""Persistent idempotency for C2. An uncertain quota reservation fails closed."""

from contextlib import closing, contextmanager
import json
from pathlib import Path
import sqlite3
from time import time
from uuid import uuid4

from .solve_service import SolveError


class QuizLedger:
    def __init__(self, database: Path, lease_seconds: int):
        self.database = database
        self.lease_seconds = lease_seconds
        database.parent.mkdir(parents=True, exist_ok=True)
        with self._write() as connection:
            connection.execute("""
                CREATE TABLE IF NOT EXISTS quiz_requests(
                    uid TEXT, workspace TEXT, request_id TEXT, digest TEXT NOT NULL,
                    admission TEXT NOT NULL DEFAULT 'NEW', lease TEXT, expires_at REAL, result TEXT,
                    PRIMARY KEY(uid, workspace, request_id)
                )
            """)

    @contextmanager
    def _write(self):
        with closing(sqlite3.connect(self.database, timeout=5)) as connection, connection:
            connection.execute("BEGIN IMMEDIATE")
            yield connection

    def claim(self, key, digest):
        lease = uuid4().hex
        with self._write() as connection:
            connection.execute(
                "INSERT INTO quiz_requests (uid, workspace, request_id, digest) VALUES (?, ?, ?, ?) "
                "ON CONFLICT (uid, workspace, request_id) DO NOTHING", (*key, digest),
            )
            stored, admission, expires, result = connection.execute(
                "SELECT digest, admission, expires_at, result FROM quiz_requests "
                "WHERE uid=? AND workspace=? AND request_id=?", key,
            ).fetchone()
            if stored != digest:
                raise SolveError("CONFLICT")
            if result is not None:
                return None, json.loads(result), True
            if admission == "ADMITTING" or (expires is not None and expires > time()):
                raise SolveError("UNAVAILABLE")
            connection.execute(
                "UPDATE quiz_requests SET lease=?, expires_at=? WHERE uid=? AND workspace=? AND request_id=?",
                (lease, time() + self.lease_seconds, *key),
            )
        return lease, None, admission == "ADMITTED"

    def _update(self, key, lease, updates, parameters=()):
        with self._write() as connection:
            cursor = connection.execute(
                f"UPDATE quiz_requests SET {updates} WHERE uid=? AND workspace=? AND request_id=? AND lease=?",
                (*parameters, *key, lease),
            )
            return cursor.rowcount == 1

    def admit(self, key, lease, reserve_request):
        if not self._update(key, lease, "admission='ADMITTING'"):
            raise SolveError("UNAVAILABLE")
        accepted = reserve_request(key[0], key[1])
        if accepted is False:
            self._update(key, lease, "admission='NEW'")
            raise SolveError("QUOTA_EXCEEDED")
        if accepted is not True or not self._update(key, lease, "admission='ADMITTED'"):
            raise SolveError("UNAVAILABLE")

    def save(self, key, lease, result):
        if not self._update(key, lease, "result=?", (json.dumps(result, ensure_ascii=False),)):
            raise SolveError("UNAVAILABLE")

    def release(self, key, lease):
        self._update(key, lease, "lease=NULL, expires_at=NULL")
