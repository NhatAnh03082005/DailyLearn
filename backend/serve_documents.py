"""Run the authorized private document API locally using the existing Firebase data."""

from contextlib import AsyncExitStack, asynccontextmanager
import logging
import os
from pathlib import Path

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


def create_app():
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
    service = DocumentSearchService(access, repository)

    @asynccontextmanager
    async def lifespan(app):
        async with AsyncExitStack() as cleanups:
            if ocr_worker is not None:
                await cleanups.enter_async_context(ocr_worker.lifespan(app))
            if router is not None:
                cleanups.push_async_callback(router.groq.close)
            yield

    ocr_worker, router = None, None
    app = create_document_app(service, lifespan=lifespan)
    if os.environ.get("DAILYLEARN_ENABLE_ADVANCED_OCR") == "1":
        from .advanced_ocr_http import OcrWorker, register_ocr

        ocr_worker = OcrWorker(deadline_seconds=float(os.environ.get("DAILYLEARN_OCR_DEADLINE_SECONDS", "120")))
        register_ocr(app, service.authenticate, ocr_worker)
    study_enabled = os.environ.get("DAILYLEARN_ENABLE_STUDY_AI") == "1"
    quiz_enabled = os.environ.get("DAILYLEARN_ENABLE_QUIZ_DRAFT") == "1"
    if study_enabled or quiz_enabled:
        from .quota_service import QuotaStore
        from .study_provider import create_study_router

        router = create_study_router()
        directory = Path(os.environ.get("DAILYLEARN_DOCUMENT_DATA_DIR", Path(__file__).parent / ".seminar-data"))
        reserve = QuotaStore(directory / "uploads.sqlite3").reserve_request

    if study_enabled:
        from .study_rag_http import register_study_rag
        from .study_rag_service import StudyRagService

        register_study_rag(app, service.authenticate, StudyRagService(service, router, reserve))
    if quiz_enabled:
        from .quiz_http import register_quiz
        from .quiz_ledger import QuizLedger
        from .quiz_service import QuizService

        quiz = QuizService(access, repository, router.gemini,
                           QuizLedger(directory / "quiz-requests.sqlite3", lease_seconds=300), reserve)
        register_quiz(app, service.authenticate, quiz)
    if os.environ.get("DAILYLEARN_ENABLE_COMMUNITY") == "1":
        from .community_http import CommunityAccess, register_community
        from .community_store import CommunityStore

        directory = Path(os.environ.get("DAILYLEARN_DOCUMENT_DATA_DIR", Path(__file__).parent / ".seminar-data"))
        threshold = os.environ.get("DAILYLEARN_COMMUNITY_REPORT_THRESHOLD", "3" if emulated else "")
        if not threshold:
            raise RuntimeError("Set the agreed DAILYLEARN_COMMUNITY_REPORT_THRESHOLD before enabling Community.")
        register_community(app, CommunityAccess(access.verified_claims),
                           CommunityStore(directory / "community.sqlite3", int(threshold)))
    return app


if __name__ == "__main__":
    # Parser diagnostics may include fragments of the uploaded document.
    pdf_logger = logging.getLogger("pypdf")
    pdf_logger.addHandler(logging.NullHandler())
    pdf_logger.propagate = False
    uvicorn.run(create_app(), host="127.0.0.1", port=8083, access_log=False, limit_concurrency=8)
