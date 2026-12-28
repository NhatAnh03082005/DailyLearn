"""HTTP and SSE transport for the authenticated F-TL04 document API."""

from contextlib import aclosing
import json
from typing import Literal

from fastapi import Depends, Request
from fastapi.responses import JSONResponse, StreamingResponse
from fastapi.security import HTTPBearer
from pydantic import BaseModel, ConfigDict, Field
from starlette.concurrency import run_in_threadpool
from starlette.requests import ClientDisconnect

from .document_search_http import unique_fields
from .document_search_service import DocumentSearchRequest
from .document_flashcards import DRAFT_CONTRACT, DocumentFlashcards
from .solve_service import SolveError
from .study_rag_service import StudyAnswer


class DocumentStudyBody(BaseModel):
    model_config = ConfigDict(extra="forbid", strict=True)
    workspaceId: str
    documentVersions: dict[str, int] = Field(min_length=1, max_length=20)
    language: Literal["vi", "en"]
    allowProviderProcessing: Literal[True]


class StudyAnswerBody(DocumentStudyBody):
    kind: Literal["qa", "summarize"]
    question: str = Field(default="", max_length=4_000)


class FlashcardBody(DocumentStudyBody):
    focus: str = Field(default="", max_length=4_000)


async def document_body(request, authenticate, model):
    authorization = request.headers.getlist("authorization")
    uid = await run_in_threadpool(authenticate, authorization[0] if len(authorization) == 1 else None)
    if request.headers.get("content-type", "").split(";", 1)[0].strip().lower() != "application/json":
        raise SolveError("INVALID_INPUT")
    try:
        raw = bytearray()
        async for chunk in request.stream():
            if len(raw) + len(chunk) > 32_768:
                raise ValueError("Request is too large.")
            raw.extend(chunk)
        return uid, model.model_validate(json.loads(raw.decode(), object_pairs_hook=unique_fields))
    except (ValueError, RecursionError, ClientDisconnect):
        raise SolveError("INVALID_INPUT") from None


def register_study_rag(app, authenticate, service):
    @app.post("/v1/documents/answer", dependencies=[Depends(HTTPBearer(auto_error=False))],
              response_class=StreamingResponse, openapi_extra={
                  "requestBody": {"required": True, "content": {
                      "application/json": {"schema": StudyAnswerBody.model_json_schema()},
                  }},
              })
    async def answer(request: Request):
        uid, body = await document_body(request, authenticate, StudyAnswerBody)
        if body.kind == "qa" and not body.question.strip():
            raise SolveError("INVALID_INPUT")
        query = body.question.strip() or "key concepts definitions and examples"
        query_request = StudyAnswer(DocumentSearchRequest(body.workspaceId, body.documentVersions, query),
                                    body.kind, body.language)
        try:
            sources, coverage, scope = await service.prepare(uid, query_request)
        except SolveError:
            raise
        except Exception:
            raise SolveError("UNAVAILABLE") from None

        async def events():
            async with aclosing(service.stream(uid, query_request, sources, coverage, scope)) as stream:
                async for name, payload in stream:
                    yield f"event: {name}\ndata: {json.dumps(payload, ensure_ascii=False)}\n\n"

        return StreamingResponse(events(), media_type="text/event-stream",
                                 headers={"Cache-Control": "no-store", "X-Accel-Buffering": "no"})

    flashcards = DocumentFlashcards(service)

    @app.post("/v1/documents/flashcard-drafts", dependencies=[Depends(HTTPBearer(auto_error=False))], openapi_extra={
        "requestBody": {"required": True, "content": {"application/json": {"schema": FlashcardBody.model_json_schema()}}},
        "responses": {"200": {"description": "Draft batch for review", "content": {
            "application/json": {"schema": DRAFT_CONTRACT.schema},
        }}},
    })
    async def drafts(request: Request):
        uid, body = await document_body(request, authenticate, FlashcardBody)
        query = body.focus.strip() or "key concepts definitions and examples"
        generation = StudyAnswer(DocumentSearchRequest(body.workspaceId, body.documentVersions, query),
                                 "flashcards", body.language)
        try:
            result = await flashcards.generate(uid, generation)
        except SolveError:
            raise
        except Exception:
            raise SolveError("UNAVAILABLE") from None
        return JSONResponse(result, headers={"Cache-Control": "no-store"})
