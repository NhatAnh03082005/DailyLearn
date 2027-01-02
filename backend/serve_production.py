"""Serve the document, study and solver APIs on one port behind an HTTPS proxy such as Cloud Run."""

from contextlib import asynccontextmanager
import logging
import os
from pathlib import Path

from fastapi import Request
from starlette.concurrency import run_in_threadpool
from starlette.requests import ClientDisconnect
from starlette.responses import JSONResponse

from .solve_http import MAX_BODY_BYTES, SOLVE_PATHS, solve_response


def register_solve(app, service):
    async def solve(request: Request):
        raw = bytearray()
        try:
            async for chunk in request.stream():
                raw.extend(chunk)
                if len(raw) > MAX_BODY_BYTES:
                    raw = bytearray()
                    break
        except ClientDisconnect:
            raw = bytearray()
        content_type = request.headers.get("content-type", "").split(";", 1)[0].strip().lower()
        status, result, retry_after = await run_in_threadpool(
            solve_response, service, request.url.path, request.headers.getlist("authorization"), content_type, bytes(raw))
        headers = {"Cache-Control": "no-store"}
        if retry_after is not None:
            headers["Retry-After"] = str(retry_after)
        return JSONResponse(result, status_code=status, headers=headers)

    for path in SOLVE_PATHS:
        app.add_api_route(path, solve, methods=["POST"], include_in_schema=False)


def create_production_app():
    if any(os.environ.get(name) for name in (
        "FIREBASE_AUTH_EMULATOR_HOST", "FIRESTORE_EMULATOR_HOST", "FIREBASE_STORAGE_EMULATOR_HOST")):
        raise RuntimeError("The production server must not use Firebase emulators.")
    if os.environ.get("FIREBASE_PROJECT_ID", "").startswith("demo-"):
        raise RuntimeError("Set FIREBASE_PROJECT_ID to the real Firebase project.")

    import firebase_admin
    from firebase_admin import firestore, storage

    from .embeddings import MultilingualEncoder
    from .quota_service import QuotaStore
    from .routed_solve_gateway import RoutedSolveGateway
    from .serve_documents import create_app
    from .solve_firebase import build_firebase_solve_service
    from .solve_pdf import FirebasePdfSearch
    from .study_provider import create_study_router

    app = create_app()
    admin_app = firebase_admin.get_app()
    client = firestore.client(admin_app)
    directory = Path(os.environ["DAILYLEARN_DOCUMENT_DATA_DIR"])
    gateway = RoutedSolveGateway(create_study_router())
    register_solve(app, build_firebase_solve_service(
        admin_app, client, search_scoped=FirebasePdfSearch(client, storage.bucket(app=admin_app), MultilingualEncoder),
        reserve_request=QuotaStore(directory / "uploads.sqlite3").reserve_request, gemini_gateway=gateway,
        require_index=False,
    ))

    @app.get("/health", include_in_schema=False)
    def health():
        return {"status": "ok"}

    documents_lifespan = app.router.lifespan_context

    @asynccontextmanager
    async def lifespan(active_app):
        with gateway:
            async with documents_lifespan(active_app) as state:
                yield state

    app.router.lifespan_context = lifespan
    return app


if __name__ == "__main__":
    import uvicorn

    # Parser diagnostics may include fragments of the uploaded document.
    pdf_logger = logging.getLogger("pypdf")
    pdf_logger.addHandler(logging.NullHandler())
    pdf_logger.propagate = False
    uvicorn.run(create_production_app(), host="0.0.0.0", port=int(os.environ.get("PORT", "8080")),
                access_log=False, limit_concurrency=16)
