"""Opt-in real provider and Firebase emulator acceptance for F-TL04."""

import argparse
from io import BytesIO
import json
import os
from pathlib import Path
import re
from time import perf_counter

from google.auth.credentials import AnonymousCredentials
from google.cloud import firestore, storage
import httpx
from pypdf import PdfReader, PdfWriter

from .document_flashcards import DRAFT_CONTRACT
from .smoke_document_search import sign_up


def events(response):
    name = None
    for line in response.iter_lines():
        if line.startswith("event: "):
            name = line[7:]
        elif line.startswith("data: ") and name:
            yield name, json.loads(line[6:])
            name = None


def run(port, flashcards_only=False, cancel_only=False, check_insufficient=False):
    project = os.environ.get("FIREBASE_PROJECT_ID")
    auth = os.environ.get("FIREBASE_AUTH_EMULATOR_HOST")
    database = os.environ.get("FIRESTORE_EMULATOR_HOST")
    files = os.environ.get("FIREBASE_STORAGE_EMULATOR_HOST")
    if project != "demo-dailylearn" or not all(
        host and re.fullmatch(r"127\.0\.0\.1:[0-9]{1,5}", host) for host in (auth, database, files)
    ):
        raise RuntimeError("Use matching loopback Firebase emulators.")
    os.environ["STORAGE_EMULATOR_HOST"] = f"http://{files}"
    credentials = AnonymousCredentials()
    firestore_client = firestore.Client(project=project, credentials=credentials)
    bucket = storage.Client(project=project, credentials=credentials).bucket(f"{project}.appspot.com")
    fixture = Path(__file__).resolve().parents[1] / "fixtures/seminar/derivatives.pdf"
    pages = PdfReader(fixture).pages
    writer = PdfWriter(clone_from=fixture)
    writer.add_blank_page(width=595, height=842)
    payload = BytesIO()
    writer.write(payload)
    with httpx.Client(timeout=120, trust_env=False) as http:
        uid, token = sign_up(http, auth)
        _, denied = sign_up(http, auth)
        workspace = firestore_client.document(f"users/{uid}/workspaces/derivatives")
        doc = workspace.collection("documents").document("lesson")
        blob = bucket.blob(f"{doc.path}/1/lesson.pdf")
        workspace.set({"name": "Calculus"})
        doc.set({"documentId": "lesson", "workspaceId": "derivatives", "documentVersion": 1,
                 "uploadStatus": "UPLOADED", "pageCount": len(writer.pages), "fileName": "lesson.pdf",
                 "storagePath": blob.name, "mimeType": "application/pdf"})
        blob.upload_from_string(payload.getvalue(), content_type="application/pdf")
        url = f"http://127.0.0.1:{port}/v1/documents/answer"
        headers = {"Authorization": f"Bearer {token}"}
        body = {"workspaceId": "derivatives", "documentVersions": {"lesson": 1},
                "kind": "qa", "question": "Theo tài liệu, đạo hàm của x^2 bằng bao nhiêu?",
                "language": "vi", "allowProviderProcessing": True}
        try:
            assert http.post(url, headers={"Authorization": f"Bearer {denied}"}, json=body).status_code == 403
            assert http.post(url, headers=headers, json={**body, "allowProviderProcessing": False}).status_code == 400
            if cancel_only:
                request = {**body, "kind": "summarize", "question": "Giải thích chi tiết từng phần của tài liệu."}
                with http.stream("POST", url, headers=headers, json=request) as response:
                    response.raise_for_status()
                    first, payload = next(events(response))
                    assert first == "delta" and payload["text"]
                print("PASS: real SSE client disconnected immediately after the first model delta.")
                return
            if flashcards_only:
                draft_body = {key: value for key, value in body.items() if key not in ("kind", "question")}
                draft_body["focus"] = "Quy tắc lũy thừa và định nghĩa đạo hàm"
                started = perf_counter()
                response = http.post(f"http://127.0.0.1:{port}/v1/documents/flashcard-drafts",
                                     headers=headers, json=draft_body)
                response.raise_for_status()
                batch = response.json()
                DRAFT_CONTRACT.validate(batch)
                assert len(batch["drafts"]) == 10
                for draft in batch["drafts"]:
                    assert draft["citations"]
                    for source in draft["citations"]:
                        assert source["documentId"] == "lesson" and source["documentVersion"] == 1
                        assert source["excerpt"] in " ".join(pages[source["pageNumber"] - 1].extract_text().split())
                    print(f"{draft['question']} -> {draft['answer']}")
                print(f"PASS: ten document flashcard drafts with authorized citations, "
                      f"{(perf_counter()-started)*1000:.0f} ms HTTP")
                return
            for request in (body, {**body, "kind": "summarize", "question": ""}):
                start = perf_counter()
                first_delta = None
                received = []
                with http.stream("POST", url, headers=headers, json=request) as response:
                    response.raise_for_status()
                    for name, value in events(response):
                        if name == "delta" and first_delta is None:
                            first_delta = perf_counter()
                        received.append((name, value))
                assert first_delta is not None and received[-1][0] == "done", [name for name, _ in received]
                assert all(name == "delta" for name, _ in received[:-1])
                answer = "".join(value["text"] for name, value in received[:-1])
                if request["kind"] == "qa":
                    assert "2x" in re.sub(r"\s+", "", answer)
                done = received[-1][1]
                assert done["citations"]
                for citation in done["citations"]:
                    assert citation["documentId"] == "lesson" and citation["documentVersion"] == 1
                    assert citation["excerpt"] in " ".join(pages[citation["pageNumber"] - 1].extract_text().split())
                assert done["coverage"][0]["indexedPages"] == [1, 2]
                assert done["coverage"][0]["pageCount"] == 3
                print(f"{request['kind']}: {round((first_delta-start)*1000)} ms first delta, "
                      f"{round((perf_counter()-start)*1000)} ms total, {len(received)-1} deltas, "
                      f"provided {done['providedPages']}, cited {done['citedPages']}")
                print(answer)
            if check_insufficient:
                request = {**body, "question": "Thủ đô của Argentina là gì?"}
                with http.stream("POST", url, headers=headers, json=request) as response:
                    response.raise_for_status()
                    refusal = list(events(response))
                assert refusal[-1][0] == "done" and refusal[-1][1]["citations"] == []
                text = "".join(value["text"] for name, value in refusal if name == "delta").strip()
                assert text == "Tài liệu không đủ thông tin để trả lời."
                print("PASS: out-of-document question returned the explicit insufficient-evidence answer.")
        finally:
            doc.delete()
            workspace.delete()
            blob.delete()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, default=8085)
    parser.add_argument("--confirm-free-project", action="store_true", required=True)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--flashcards-only", action="store_true")
    mode.add_argument("--cancel-only", action="store_true")
    mode.add_argument("--check-insufficient", action="store_true")
    args = parser.parse_args()
    run(args.port, args.flashcards_only, args.cancel_only, args.check_insufficient)
