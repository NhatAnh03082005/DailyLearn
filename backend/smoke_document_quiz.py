"""Opt-in live C2a acceptance with a public local fixture and Firebase emulators."""

import argparse
import os
from pathlib import Path
import re
from time import perf_counter
from uuid import uuid4

from google.auth.credentials import AnonymousCredentials
from google.cloud import firestore, storage
import httpx
from pypdf import PdfReader

from .quiz_service import RESPONSE
from .smoke_document_search import sign_up


def run(port):
    project = os.environ.get("FIREBASE_PROJECT_ID")
    auth = os.environ.get("FIREBASE_AUTH_EMULATOR_HOST")
    database = os.environ.get("FIRESTORE_EMULATOR_HOST")
    files = os.environ.get("FIREBASE_STORAGE_EMULATOR_HOST")
    if project != "demo-dailylearn" or not all(
        host and re.fullmatch(r"127\.0\.0\.1:[0-9]{1,5}", host) for host in (auth, database, files)
    ):
        raise RuntimeError("Use all three loopback emulators for the demo-dailylearn project.")
    os.environ["STORAGE_EMULATOR_HOST"] = f"http://{files}"
    creds = AnonymousCredentials()
    store = firestore.Client(project=project, credentials=creds)
    bucket = storage.Client(project=project, credentials=creds).bucket(f"{project}.appspot.com")
    fixture = Path(__file__).resolve().parents[1] / "fixtures/seminar/derivatives.pdf"
    pages = PdfReader(fixture).pages

    with httpx.Client(timeout=120, trust_env=False) as http:
        uid, token = sign_up(http, auth)
        _, denied = sign_up(http, auth)
        workspace_id = "demo-quiz"
        workspace = store.document(f"users/{uid}/workspaces/{workspace_id}")
        document = workspace.collection("documents").document("derivatives")
        blob = bucket.blob(f"{document.path}/1/derivatives.pdf")
        workspace.set({"name": "Calculus"})
        document.set({"documentId": "derivatives", "workspaceId": workspace_id, "documentVersion": 1,
                      "uploadStatus": "UPLOADED", "pageCount": len(pages), "fileName": "derivatives.pdf",
                      "storagePath": blob.name, "mimeType": "application/pdf"})
        blob.upload_from_string(fixture.read_bytes(), content_type="application/pdf")
        body = {"requestId": str(uuid4()), "workspaceId": workspace_id, "sourceType": "DOCUMENT",
                "documentId": "derivatives", "documentVersion": 1, "questionCount": 1, "language": "vi"}

        def generate(fields, access_token=token):
            headers = {"Authorization": f"Bearer {access_token}"} if access_token else {}
            return http.post(f"http://127.0.0.1:{port}/v1/quizzes", headers=headers, json=fields)

        try:
            assert generate(body, None).status_code == 401
            assert generate(body, denied).status_code == 403
            assert generate({**body, "documentVersion": 2}).status_code == 409
            assert generate({**body, "questionCount": 0}).status_code == 400
            assert generate({**body, "questionCount": 11}).status_code == 400
            started = perf_counter()
            response = generate(body)
            response.raise_for_status()
            elapsed = round((perf_counter() - started) * 1000)
            result = response.json()
            RESPONSE.validate(result)
            question, = result["questions"]
            assert len(question["options"]) == 4
            assert question["sources"]
            for citation in question["sources"]:
                assert citation["documentId"] == "derivatives" and citation["documentVersion"] == 1
                assert citation["excerpt"] in " ".join(pages[citation["pageNumber"] - 1].extract_text().split())
            assert generate(body).json() == result
            assert generate({**body, "language": "en"}).status_code == 409
            document.update({"deletedAtMillis": 1})
            assert generate(body).status_code == 404
            print(f"PASS real Gemini quiz and C2a shape, citation and replay checks ({elapsed} ms)")
            print(f"Question: {question['prompt']}")
            print(f"Answer: {next(option['text'] for option in question['options'] if option['optionId'] == question['correctOptionId'])}")
            print(f"Explanation: {question['explanation']}")
        finally:
            document.delete()
            workspace.delete()
            blob.delete()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, default=8084)
    parser.add_argument("--confirm-free-project", action="store_true", required=True)
    run(parser.parse_args().port)
