"""FastAPI transport for private document search."""

import json
import math
from typing import Literal

from fastapi import Depends, FastAPI, Request
from fastapi.responses import JSONResponse
from fastapi.security import HTTPBearer
from pydantic import BaseModel, ConfigDict, Field
from starlette.concurrency import run_in_threadpool
from starlette.requests import ClientDisconnect

from .document_search_service import DocumentSearchRequest
from .solve_service import SolveError


class SearchBody(BaseModel):
    model_config = ConfigDict(extra="forbid", strict=True)
    workspaceId: str
    documentVersions: dict[str, int] = Field(min_length=1, max_length=20)
    query: str = Field(min_length=1, max_length=4_000)


class Citation(BaseModel):
    documentId: str
    documentVersion: int
    pageNumber: int
    chunkId: str
    excerpt: str


class DocumentCoverage(BaseModel):
    documentId: str
    documentVersion: int
    pageCount: int
    indexedPages: list[int]
    partiallyIndexedPages: list[int]


class SearchResult(BaseModel):
    hits: list[Citation]
    coverage: list[DocumentCoverage]


class IndexBody(BaseModel):
    model_config = ConfigDict(extra="forbid", strict=True)
    workspaceId: str
    documentId: str
    documentVersion: int = Field(ge=1)


class IndexResult(BaseModel):
    indexStatus: Literal["READY", "FAILED"]
    coverage: DocumentCoverage


ERRORS = {
    "INVALID_INPUT": (400, "Invalid document search request."),
    "UNAUTHENTICATED": (401, "A valid session is required."),
    "FORBIDDEN": (403, "Access denied."),
    "NOT_FOUND": (404, "Source unavailable."),
    "CONFLICT": (409, "The request conflicts with the current resource."),
    "QUOTA_EXCEEDED": (429, "AI quota exceeded."),
    "UNAVAILABLE": (503, "Document search temporarily unavailable."),
}


def unique_fields(pairs):
    fields = dict(pairs)
    if len(fields) != len(pairs):
        raise ValueError("Duplicate JSON field.")
    return fields


async def document_request(request, service, model, *, max_bytes=32_768):
    authorization = request.headers.getlist("authorization")
    uid = await run_in_threadpool(service.authenticate, authorization[0] if len(authorization) == 1 else None)
    if request.headers.get("content-type", "").split(";", 1)[0].strip().lower() != "application/json":
        raise SolveError("INVALID_INPUT")
    try:
        raw = bytearray()
        async for chunk in request.stream():
            if len(raw) + len(chunk) > max_bytes:
                raise ValueError("Request is too large.")
            raw.extend(chunk)
        return uid, model.model_validate(json.loads(raw.decode("utf-8"), object_pairs_hook=unique_fields))
    except (ValueError, RecursionError, ClientDisconnect):
        raise SolveError("INVALID_INPUT") from None


def create_document_app(service, *, lifespan=None):
    app = FastAPI(title="DailyLearn Documents", lifespan=lifespan)

    @app.exception_handler(SolveError)
    def handle_error(_request, error):
        status, message = ERRORS.get(error.code, ERRORS["UNAVAILABLE"])
        headers = {"Cache-Control": "no-store"}
        if status == 429 and isinstance(error.retry_after, (int, float)) and math.isfinite(error.retry_after):
            headers["Retry-After"] = str(max(0, math.ceil(error.retry_after)))
        return JSONResponse({"error": {"code": error.code if error.code in ERRORS else "UNAVAILABLE",
                                       "message": message}},
                            status_code=status, headers=headers)

    @app.post("/v1/documents/search", response_model=SearchResult, dependencies=[Depends(HTTPBearer(auto_error=False))],
              openapi_extra={
        "requestBody": {"required": True, "content": {"application/json": {"schema": SearchBody.model_json_schema()}}},
    })
    async def search(request: Request):
        uid, body = await document_request(request, service, SearchBody)
        try:
            result = await run_in_threadpool(
                service.search, uid, DocumentSearchRequest(body.workspaceId, body.documentVersions, body.query),
            )
            return JSONResponse(SearchResult.model_validate(result).model_dump(), headers={"Cache-Control": "no-store"})
        except SolveError:
            raise
        except Exception:
            raise SolveError("UNAVAILABLE") from None

    @app.post("/v1/documents/index", response_model=IndexResult, dependencies=[Depends(HTTPBearer(auto_error=False))],
              openapi_extra={
        "requestBody": {"required": True, "content": {"application/json": {"schema": IndexBody.model_json_schema()}}},
    })
    async def index(request: Request):
        uid, body = await document_request(request, service, IndexBody)
        try:
            result = await run_in_threadpool(service.prepare_index, uid, body.workspaceId,
                                             body.documentId, body.documentVersion)
            return JSONResponse(IndexResult.model_validate(result).model_dump(), headers={"Cache-Control": "no-store"})
        except SolveError:
            raise
        except Exception:
            raise SolveError("UNAVAILABLE") from None

    return app
