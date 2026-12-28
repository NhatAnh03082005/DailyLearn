"""HTTP and SSE transport for the authenticated F-TL04 document API."""

from contextlib import aclosing
import json
from typing import Literal

from fastapi import Depends, Request
from fastapi.responses import StreamingResponse
from fastapi.security import HTTPBearer
from pydantic import BaseModel, ConfigDict, Field
from starlette.concurrency import run_in_threadpool
from starlette.requests import ClientDisconnect

from .document_search_http import unique_fields
from .document_search_service import DocumentSearchRequest
from .solve_service import SolveError
from .study_rag_service import StudyAnswer


class StudyAnswerBody(BaseModel):
    model_config = ConfigDict(extra="forbid", strict=True)
    workspaceId: str
    documentVersions: dict[str, int] = Field(min_length=1, max_length=20)
    kind: Literal["qa", "summarize"]
    language: Literal["vi", "en"]
    question: str = Field(default="", max_length=4_000)
    allowProviderProcessing: Literal[True]


def register_study_rag(app, authenticate, service):
    @app.post("/v1/documents/answer", dependencies=[Depends(HTTPBearer(auto_error=False))],
              response_class=StreamingResponse, openapi_extra={
                  "requestBody": {"required": True, "content": {
                      "application/json": {"schema": StudyAnswerBody.model_json_schema()},
                  }},
              })
    async def answer(request: Request):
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
            body = StudyAnswerBody.model_validate(json.loads(raw.decode(), object_pairs_hook=unique_fields))
            if body.kind == "qa" and not body.question.strip():
                raise ValueError("A question is required.")
        except (ValueError, RecursionError, ClientDisconnect):
            raise SolveError("INVALID_INPUT") from None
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
