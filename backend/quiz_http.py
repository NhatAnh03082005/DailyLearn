"""HTTP transport for the C2 draft quiz contract."""

import json

from fastapi import Depends, Request
from fastapi.responses import JSONResponse
from fastapi.security import HTTPBearer
from starlette.concurrency import run_in_threadpool
from starlette.requests import ClientDisconnect

from .document_search_http import unique_fields
from .quiz_service import REQUEST, RESPONSE
from .solve_service import SolveError


def register_quiz(app, authenticate, service):
    @app.post("/v1/quizzes", dependencies=[Depends(HTTPBearer(auto_error=False))], openapi_extra={
        "requestBody": {"required": True, "content": {"application/json": {"schema": REQUEST.schema}}},
        "responses": {"200": {"description": "Generated quiz", "content": {
            "application/json": {"schema": RESPONSE.schema},
        }}},
    })
    async def generate(request: Request):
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
            body = json.loads(raw.decode("utf-8"), object_pairs_hook=unique_fields)
        except (ValueError, RecursionError, ClientDisconnect):
            raise SolveError("INVALID_INPUT") from None
        try:
            result = await service.generate(uid, body)
        except SolveError:
            raise
        except Exception:
            raise SolveError("UNAVAILABLE") from None
        return JSONResponse(result, headers={"Cache-Control": "no-store"})
