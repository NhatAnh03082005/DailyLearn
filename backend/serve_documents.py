"""Run the authorized private document API locally using the existing Firebase data."""

import logging
import os

import firebase_admin
from firebase_admin import storage
from google.auth.credentials import AnonymousCredentials
from google.cloud import firestore, storage as cloud_storage
import uvicorn

from .document_index import create_document_encoder
from .document_search_firebase import FirebaseDocumentIndex
from .document_search_http import create_document_app
from .document_search_service import DocumentSearchService
from .solve_firebase import FirebaseSolveAccess


def create_document_service():
    project = os.environ.get("FIREBASE_PROJECT_ID")
    auth_host = os.environ.get("FIREBASE_AUTH_EMULATOR_HOST")
    firestore_host = os.environ.get("FIRESTORE_EMULATOR_HOST")
    storage_host = os.environ.get("FIREBASE_STORAGE_EMULATOR_HOST")
    emulated = bool(auth_host or firestore_host or storage_host)
    if not project or (emulated and not (
        project.startswith("demo-") and auth_host and firestore_host and storage_host and "://" not in storage_host
    )):
        raise RuntimeError("Use matching Firebase Auth, Firestore and Storage settings.")
    bucket_name = os.environ.get("FIREBASE_STORAGE_BUCKET")
    if not bucket_name and not emulated:
        raise RuntimeError("Set FIREBASE_STORAGE_BUCKET to the application's existing bucket.")

    options = {"projectId": project, "httpTimeout": 10, "storageBucket": bucket_name or f"{project}.appspot.com"}
    admin_app = firebase_admin.initialize_app(options=options)
    if emulated:
        os.environ["STORAGE_EMULATOR_HOST"] = f"http://{storage_host}"
        client = firestore.Client(project=project, credentials=AnonymousCredentials())
        bucket = cloud_storage.Client(project=project, credentials=AnonymousCredentials()).bucket(options["storageBucket"])
    else:
        from firebase_admin import firestore as admin_firestore

        client = admin_firestore.client(admin_app)
        bucket = storage.bucket(app=admin_app)
    access = FirebaseSolveAccess(admin_app, client, require_index=False)
    repository = FirebaseDocumentIndex(client, bucket, create_document_encoder)
    return DocumentSearchService(access, repository)


def create_app():
    service = create_document_service()
    app = create_document_app(service)
    if os.environ.get("DAILYLEARN_ENABLE_QUIZ_DRAFT") == "1":
        from pathlib import Path

        from .gemini_config import backend_environment, parse_settings
        from .gemini_gateway import GeminiGateway
        from .quiz_http import register_quiz
        from .quiz_ledger import QuizLedger
        from .quiz_service import QuizService
        from .quota_service import QuotaStore

        directory = Path(os.environ.get("DAILYLEARN_DOCUMENT_DATA_DIR", Path(__file__).parent / ".seminar-data"))
        settings = parse_settings(backend_environment())
        if not settings.free_only:
            raise RuntimeError("Quiz generation requires AI_FREE_TIER_ONLY=true.")
        gateway = GeminiGateway(settings, live_authorized=(
            os.environ.get("DAILYLEARN_GEMINI_FREE_PROJECT_CONFIRMED") == "1"
        ))
        quiz = QuizService(service.access, service.repository, gateway,
                           QuizLedger(directory / "quiz-requests.sqlite3", lease_seconds=300),
                           QuotaStore(directory / "uploads.sqlite3").reserve_request)
        register_quiz(app, service.authenticate, quiz)
    return app


if __name__ == "__main__":
    # Parser diagnostics may include fragments of the uploaded document.
    pdf_logger = logging.getLogger("pypdf")
    pdf_logger.addHandler(logging.NullHandler())
    pdf_logger.propagate = False
    uvicorn.run(create_app(), host="127.0.0.1", port=8083, access_log=False, limit_concurrency=8)
