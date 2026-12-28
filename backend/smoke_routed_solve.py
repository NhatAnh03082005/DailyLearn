"""Check a running Free Tier F20 host with synthetic Firebase Emulator users."""

import argparse
import os
from time import perf_counter

from google.auth.credentials import AnonymousCredentials
from google.cloud import firestore
import httpx

from .smoke_document_search import sign_up


def verify(port, auth_port, firestore_port):
    project = "demo-dailylearn"
    auth = f"127.0.0.1:{auth_port}"
    os.environ["FIRESTORE_EMULATOR_HOST"] = f"127.0.0.1:{firestore_port}"
    db = firestore.Client(project=project, credentials=AnonymousCredentials())
    with httpx.Client(timeout=45, trust_env=False) as http:
        uid, token = sign_up(http, auth)
        _, stranger = sign_up(http, auth)
        workspace_id = "groq-solve"
        workspace = db.document(f"users/{uid}/workspaces/{workspace_id}")
        workspace.set({"name": "Synthetic calculus"})
        body = {"workspaceId": workspace_id, "documentIds": [], "question": "Tính đạo hàm của x^4 theo x."}

        def call(access, *, payload=body, suffix="", expected=200):
            start = perf_counter()
            headers = {"Authorization": f"Bearer {access}"} if access else {}
            response = http.post(f"http://127.0.0.1:{port}/v1/solve{suffix}", headers=headers, json=payload)
            assert response.status_code == expected, f"Expected HTTP {expected}, received {response.status_code}"
            print(f"POST /v1/solve{suffix} HTTP {expected} in {round((perf_counter() - start) * 1000)} ms")
            return response.json()

        try:
            assert call(None, expected=401)["error"]["code"] == "UNAUTHENTICATED"
            assert call(stranger, expected=403)["error"]["code"] == "FORBIDDEN"
            assert call(token, payload={**body, "question": ""}, expected=400)["error"]["code"] == "INVALID_INPUT"
            hint = call(token, suffix="/hint")
            assert set(hint) == {"hint"} and hint["hint"].strip()
            answer = call(token)
            final = answer["answer"].casefold().translate(str.maketrans({" ": "", "{": "", "}": "", "³": "^3"}))
            assert "4x^3" in final and answer["steps"] and answer["citations"] == []
            print("PASS: structured answer 4x^3, nonempty steps, hint and no fabricated citations")
        finally:
            workspace.delete()
            db.close()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, default=8088)
    parser.add_argument("--auth-port", type=int, default=19099)
    parser.add_argument("--firestore-port", type=int, default=18080)
    parser.add_argument("--confirm-free-project", action="store_true", required=True)
    options = parser.parse_args()
    verify(options.port, options.auth_port, options.firestore_port)
