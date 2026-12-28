"""Validate private search over HTTP with real Firebase emulators and real E5 inference."""

from io import BytesIO
import argparse
import os
from pathlib import Path
import re
from time import perf_counter
from uuid import uuid4

from google.auth.credentials import AnonymousCredentials
from google.cloud import firestore, storage
import httpx
from pypdf import PdfReader, PdfWriter


def run(port=8083, check_index=False):
    project = os.environ.get("FIREBASE_PROJECT_ID")
    auth = os.environ.get("FIREBASE_AUTH_EMULATOR_HOST")
    database = os.environ.get("FIRESTORE_EMULATOR_HOST")
    files = os.environ.get("FIREBASE_STORAGE_EMULATOR_HOST")
    if project != "demo-dailylearn" or not all(
        host and re.fullmatch(r"127\.0\.0\.1:[0-9]{1,5}", host) for host in (auth, database, files)
    ):
        raise RuntimeError("This acceptance test requires the three loopback demo-dailylearn emulators.")
    os.environ["STORAGE_EMULATOR_HOST"] = f"http://{files}"
    credentials = AnonymousCredentials()
    store = firestore.Client(project=project, credentials=credentials)
    bucket = storage.Client(project=project, credentials=credentials).bucket(f"{project}.appspot.com")
    with httpx.Client(timeout=120, trust_env=False) as http:
        owner_id, owner_token = sign_up(http, auth)
        other_id, other_token = sign_up(http, auth)
        workspace = store.document(f"users/{owner_id}/workspaces/calculus")
        other_workspace = store.document(f"users/{other_id}/workspaces/calculus")
        document = workspace.collection("documents").document("derivatives")
        workspace.set({"name": "Calculus"})
        other_workspace.set({"name": "Calculus"})
        fixture = Path(__file__).resolve().parents[1] / "fixtures/seminar/derivatives.pdf"
        reader = PdfReader(fixture)
        writer = PdfWriter(clone_from=reader)
        writer.add_blank_page(width=595, height=842)
        partial_pdf = BytesIO()
        writer.write(partial_pdf)
        pages = len(writer.pages)
        blobs = []

        def upload(version, pdf):
            blob = bucket.blob(f"{document.path}/{version}/derivatives.pdf")
            blob.upload_from_string(pdf, content_type="application/pdf")
            blobs.append(blob)
            document.set({"documentId": "derivatives", "workspaceId": "calculus", "documentVersion": version,
                          "indexStatus": "PENDING", "uploadStatus": "UPLOADED", "pageCount": pages,
                          "fileName": "derivatives.pdf", "storagePath": blob.name, "mimeType": "application/pdf"})

        def search(query, token=owner_token, version=1):
            headers = {"Authorization": f"Bearer {token}"} if token else {}
            return http.post(f"http://127.0.0.1:{port}/v1/documents/search", headers=headers,
                             json={"workspaceId": "calculus", "documentVersions": {"derivatives": version},
                                   "query": query})

        def index(token=owner_token, version=1):
            headers = {"Authorization": f"Bearer {token}"} if token else {}
            return http.post(f"http://127.0.0.1:{port}/v1/documents/index", headers=headers, json={
                "workspaceId": "calculus", "documentId": "derivatives", "documentVersion": version,
            })

        try:
            upload(1, partial_pdf.getvalue())
            if check_index:
                assert index(None).status_code == 401
                assert index(other_token).status_code == 403
                assert index(version=True).status_code == 400
                assert index(version=7).status_code == 404
                assert document.get().to_dict()["indexStatus"] == "PENDING"
                started = perf_counter()
                prepared = index()
                prepared.raise_for_status()
                result = prepared.json()
                assert result["indexStatus"] == "READY"
                assert result["coverage"]["indexedPages"] == [1, 2]
                assert document.get().to_dict()["indexStatus"] == "READY"
                print(f"PASS: indexed PDF and persisted READY in {(perf_counter() - started) * 1000:.0f} ms")
                assert index().json() == result
            assert search("đạo hàm", token=None).status_code == 401
            assert search("đạo hàm", token=other_token).status_code == 403
            assert search("đạo hàm", version=7).status_code == 404
            assert search(" ").status_code == 400
            assert search("đạo hàm", version=True).status_code == 400
            for query in ("quy tắc đạo hàm lũy thừa", "differentiate a power of x", "x^n"):
                started = perf_counter()
                response = search(query)
                response.raise_for_status()
                assert response.headers["cache-control"] == "no-store"
                result = response.json()
                coverage, = result["coverage"]
                assert coverage == {"documentId": "derivatives", "documentVersion": 1, "pageCount": pages,
                                    "indexedPages": list(range(1, pages)), "partiallyIndexedPages": []}
                hits = result["hits"]
                assert hits and hits[0]["pageNumber"] == 2, (query, [hit["pageNumber"] for hit in hits])
                for hit in hits:
                    assert hit["documentId"] == "derivatives" and hit["documentVersion"] == 1
                    assert 1 <= hit["pageNumber"] < pages
                    assert hit["excerpt"] in " ".join(reader.pages[hit["pageNumber"] - 1].extract_text().split())
                print(f"PASS {query!r}: {len(hits)} grounded hits, first page {hits[0]['pageNumber']}, "
                      f"{(perf_counter() - started) * 1000:.0f} ms", flush=True)
            upload(2, partial_pdf.getvalue())
            assert search("đạo hàm", version=1).status_code == 404
            version_two = search("đạo hàm", version=2)
            version_two.raise_for_status()
            assert all(hit["documentVersion"] == 2 for hit in version_two.json()["hits"])
            if check_index:
                blank_writer = PdfWriter()
                for _ in range(pages):
                    blank_writer.add_blank_page(width=595, height=842)
                blank = BytesIO()
                blank_writer.write(blank)
                upload(3, blank.getvalue())
                result = index(version=3).json()
                assert result["indexStatus"] == document.get().to_dict()["indexStatus"] == "FAILED"
                assert result["coverage"]["indexedPages"] == []
                assert index(version=2).status_code == 404
            document.update({"deletedAtMillis": 1})
            assert search("đạo hàm", version=2).status_code == 404
            if check_index:
                assert index(version=3).status_code == 404
            print("PASS: real Firebase identity, isolation, validation, partial coverage, version update and deletion.")
        finally:
            document.delete()
            workspace.delete()
            other_workspace.delete()
            for blob in blobs:
                blob.delete()


def sign_up(http, emulator):
    identity = uuid4().hex
    response = http.post(f"http://{emulator}/identitytoolkit.googleapis.com/v1/accounts:signUp?key=demo",
                         json={"email": f"{identity}@example.invalid", "password": identity,
                               "returnSecureToken": True})
    response.raise_for_status()
    user = response.json()
    return user["localId"], user["idToken"]


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, default=8083)
    parser.add_argument("--check-index", action="store_true")
    options = parser.parse_args()
    run(options.port, options.check_index)
