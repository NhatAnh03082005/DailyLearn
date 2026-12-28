"""Verify reviewed PaddleOCR page text makes a raster PDF retrievable."""

import argparse
from io import BytesIO
import os
from pathlib import Path
import re

from google.auth.credentials import AnonymousCredentials
from google.cloud import firestore, storage
import httpx
from PIL import Image
from pypdf import PdfReader

from .smoke_advanced_ocr import events, fixture
from .smoke_document_search import sign_up


def run(port, font):
    project = os.environ.get("FIREBASE_PROJECT_ID")
    auth = os.environ.get("FIREBASE_AUTH_EMULATOR_HOST")
    database = os.environ.get("FIRESTORE_EMULATOR_HOST")
    files = os.environ.get("FIREBASE_STORAGE_EMULATOR_HOST")
    if project != "demo-dailylearn" or not all(
        host and re.fullmatch(r"127\.0\.0\.1:[0-9]{1,5}", host) for host in (auth, database, files)
    ):
        raise RuntimeError("Use the three loopback demo-dailylearn emulators.")
    os.environ["STORAGE_EMULATOR_HOST"] = f"http://{files}"
    creds = AnonymousCredentials()
    client = firestore.Client(project=project, credentials=creds)
    bucket = storage.Client(project=project, credentials=creds).bucket(f"{project}.appspot.com")
    url = f"http://127.0.0.1:{port}/v1"
    expected = "The derivative measures instantaneous change."
    png, mime = fixture(font, [expected])
    raster = BytesIO()
    with Image.open(BytesIO(png)) as image:
        image.save(raster, format="PDF")
    assert not PdfReader(BytesIO(raster.getvalue())).pages[0].extract_text().strip()
    with httpx.Client(timeout=120, trust_env=False) as http:
        uid, token = sign_up(http, auth)
        headers = {"Authorization": f"Bearer {token}"}
        with http.stream("POST", f"{url}/ocr/advanced?language=en",
                         headers={**headers, "Content-Type": mime}, content=png) as response:
            response.raise_for_status()
            event, data = list(events(response))[-1]
        assert event == "result" and data["text"].strip() == expected

        workspace = client.document(f"users/{uid}/workspaces/calculus")
        document = workspace.collection("documents").document("scan")
        version = document.collection("versions").document("1")
        blob = bucket.blob(f"{document.path}/1/scan.pdf")
        workspace.set({"name": "Calculus"})
        blob.upload_from_string(raster.getvalue(), content_type="application/pdf")
        source = {"mimeType": "application/pdf", "storagePath": blob.name, "pageCount": 1}
        document.set({**source, "workspaceId": "calculus", "documentId": "scan", "documentVersion": 1,
                      "uploadStatus": "UPLOADED", "fileName": "scan.pdf"})
        version.set({**source, "version": 1, "ocrPages": [data["text"]]})

        def search():
            response = http.post(f"{url}/documents/search", headers=headers, json={
                "workspaceId": "calculus", "documentVersions": {"scan": 1}, "query": "instantaneous change",
            })
            response.raise_for_status()
            return response.json()

        try:
            result = search()
            hit, = result["hits"]
            assert hit["excerpt"] == expected and hit["pageNumber"] == 1 and hit["documentVersion"] == 1
            assert result["coverage"][0]["indexedPages"] == [1]
            version.update({"ocrPages": []})
            no_ocr = search()
            assert not no_ocr["hits"] and no_ocr["coverage"][0]["indexedPages"] == []
            print(f"PASS: real PaddleOCR ({data['processingMillis']} ms), raster PDF retrieval and OCR cache invalidation.")
        finally:
            version.delete()
            document.delete()
            workspace.delete()
            blob.delete()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, default=8083)
    parser.add_argument("--font", type=Path, required=True)
    args = parser.parse_args()
    run(args.port, args.font)
