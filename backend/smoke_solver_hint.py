"""Validate a live hint followed by the existing live solution on synthetic input."""

import argparse
import os
import re
from time import perf_counter

from google.auth.credentials import AnonymousCredentials
from google.cloud import firestore
import httpx

from .smoke_document_search import sign_up


def run(port):
    project = os.environ.get("FIREBASE_PROJECT_ID")
    auth = os.environ.get("FIREBASE_AUTH_EMULATOR_HOST")
    database = os.environ.get("FIRESTORE_EMULATOR_HOST")
    if project != "demo-dailylearn" or not all(
        host and re.fullmatch(r"127\.0\.0\.1:[0-9]{1,5}", host) for host in (auth, database)
    ):
        raise RuntimeError("Use the loopback demo-dailylearn Firebase emulators.")

    client = firestore.Client(project=project, credentials=AnonymousCredentials())
    with httpx.Client(timeout=120, trust_env=False) as http:
        uid, token = sign_up(http, auth)
        _, denied = sign_up(http, auth)
        workspace = client.document(f"users/{uid}/workspaces/calculus")
        workspace.set({"name": "Calculus"})
        url = f"http://127.0.0.1:{port}/v1/solve"
        body = {"workspaceId": "calculus", "documentIds": [], "question": "Tính đạo hàm của x^4 theo x."}

        def send(path, request, bearer):
            headers = {"Authorization": f"Bearer {bearer}"} if bearer else {}
            return http.post(url + path, headers=headers, json=request)

        try:
            assert send("/hint", body, None).status_code == 401
            assert send("/hint", body, denied).status_code == 403
            assert send("/hint", {**body, "question": ""}, token).status_code == 400
            started = perf_counter()
            hint = send("/hint", body, token)
            hint.raise_for_status()
            hint_data = hint.json()
            assert set(hint_data) == {"hint"} and hint_data["hint"].strip()
            assert not re.search(r"4\s*\*?\s*x\s*\^\s*(?:\{\s*)?3", hint_data["hint"], re.I)
            assert "4x³" not in hint_data["hint"].replace(" ", "")
            print(f"Hint ({(perf_counter()-started)*1000:.0f} ms): {hint_data['hint']}")
            started = perf_counter()
            solve = send("", body, token)
            solve.raise_for_status()
            result = solve.json()
            assert set(result) == {"answer", "steps", "citations"} and result["steps"] and result["citations"] == []
            assert re.search(r"4\s*\*?\s*x\s*\^\s*(?:\{\s*)?3", result["answer"], re.I) or "4x³" in result["answer"]
            print(f"Solution ({(perf_counter()-started)*1000:.0f} ms): {result['answer']}")
        finally:
            workspace.delete()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, default=8086)
    parser.add_argument("--confirm-free-project", action="store_true", required=True)
    run(parser.parse_args().port)
