"""Authenticated, cancellable Advanced OCR over SSE."""

from contextlib import asynccontextmanager
import json
import multiprocessing
from time import monotonic

import anyio
from fastapi import Depends, Request
from fastapi.responses import StreamingResponse
from fastapi.security import HTTPBearer
from starlette.concurrency import run_in_threadpool

from .advanced_ocr import IMAGE_TYPES, MAX_IMAGE_BYTES, PIPELINES, run_ocr_job
from .solve_service import SolveError


class OcrWorker:
    def __init__(self, deadline_seconds):
        self.deadline_seconds = deadline_seconds
        self.lock = anyio.Lock()
        self.process = self.pipe = None

    def _reset(self):
        if self.pipe is not None:
            self.pipe.close()
        if self.process is not None:
            if self.process.is_alive():
                self.process.terminate()
                self.process.join(timeout=2)
                if self.process.is_alive():
                    self.process.kill()
            self.process.join()
            self.process.close()
        self.process = self.pipe = None

    def _send(self, job):
        if self.process is None or not self.process.is_alive():
            self._reset()
            ctx = multiprocessing.get_context("spawn")
            self.pipe, child = ctx.Pipe()
            process = ctx.Process(target=run_ocr_job, args=(child,), daemon=True)
            try:
                process.start()
                self.process = process
            finally:
                child.close()
        self.pipe.send(job)

    async def events(self, job):
        if self.lock.locked():
            yield sse("error", {"code": "UNAVAILABLE"})
            return
        async with self.lock:
            received = False
            try:
                yield sse("processing", {"pipeline": job[0]})
                deadline = monotonic() + self.deadline_seconds
                await anyio.to_thread.run_sync(self._send, job)
                heartbeat = monotonic() + 1
                while monotonic() < deadline:
                    if self.pipe.poll(0):
                        code, result = await anyio.to_thread.run_sync(self.pipe.recv)
                        received = True
                        yield sse("result", result) if code == "OK" else sse("error", {"code": code})
                        return
                    if monotonic() >= heartbeat:
                        yield ": working\n\n"
                        heartbeat = monotonic() + 1
                    await anyio.sleep(0.1)
                yield sse("error", {"code": "UNAVAILABLE"})
            except (EOFError, OSError, ValueError):
                yield sse("error", {"code": "UNAVAILABLE"})
            finally:
                if not received:
                    with anyio.CancelScope(shield=True):
                        await anyio.to_thread.run_sync(self._reset)

    @asynccontextmanager
    async def lifespan(self, _app):
        try:
            yield
        finally:
            await anyio.to_thread.run_sync(self._reset)


def sse(event, payload):
    return f"event: {event}\ndata: {json.dumps(payload, ensure_ascii=False, allow_nan=False)}\n\n"


def register_ocr(app, authenticate, worker):
    @app.post("/v1/ocr/advanced", dependencies=[Depends(HTTPBearer(auto_error=False))], response_class=StreamingResponse)
    async def recognize(request: Request, pipeline: str = "text", language: str = "vi"):
        authorization = request.headers.getlist("authorization")
        await run_in_threadpool(authenticate, authorization[0] if len(authorization) == 1 else None)
        media_type = request.headers.get("content-type", "").split(";", 1)[0].strip().lower()
        if pipeline not in PIPELINES or language not in ("vi", "en") or media_type not in IMAGE_TYPES:
            raise SolveError("INVALID_INPUT")
        raw = bytearray()
        async for chunk in request.stream():
            if len(raw) + len(chunk) > MAX_IMAGE_BYTES:
                raise SolveError("INVALID_INPUT")
            raw.extend(chunk)
        if not raw:
            raise SolveError("INVALID_INPUT")
        return StreamingResponse(worker.events((pipeline, language, media_type, bytes(raw))),
                                 media_type="text/event-stream",
                                 headers={"Cache-Control": "no-store", "X-Accel-Buffering": "no"})
