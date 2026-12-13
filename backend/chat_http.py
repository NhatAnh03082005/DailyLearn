"""POST /v1/chat SSE handler for the shared BaseHTTPRequestHandler host."""
import json
import math
from urllib.parse import urlsplit

try:
    from .chat_service import ChatError
except ImportError:
    from chat_service import ChatError

_ERRORS = {
    "INVALID_INPUT": (400, "Invalid chat request."),
    "UNAUTHENTICATED": (401, "A valid session is required."),
    "FORBIDDEN": (403, "Access denied."),
    "NOT_FOUND": (404, "Source unavailable."),
    "QUOTA_EXCEEDED": (429, "AI quota exceeded."),
    "UNAVAILABLE": (503, "Chat temporarily unavailable."),
}


def handle_chat_post(handler, service) -> bool:
    """Handles POST /v1/chat and returns True, or False for other routes."""
    if urlsplit(handler.path).path != "/v1/chat":
        return False

    retry_after = None
    try:
        lengths = handler.headers.get_all("Content-Length", [])
        if handler.headers.get("Transfer-Encoding") or len(lengths) != 1:
            raise ValueError
        length = int(lengths[0])
        if not 1 <= length <= 32_768 or handler.headers.get_content_type() != "application/json":
            raise ValueError
        raw = handler.rfile.read(length)
        if len(raw) != length:
            raise ValueError
        body = json.loads(raw.decode("utf-8"))
    except (ValueError, OSError, RecursionError):
        handler.close_connection = True
        status, payload = _error_response("INVALID_INPUT")
        _write_json(handler, status, payload, retry_after=None)
        return True

    try:
        headers = handler.headers.get_all("Authorization", [])
        auth = headers[0] if len(headers) == 1 else None
        event_stream = service.prepare(auth, body)
    except ChatError as failure:
        status, payload = _error_response(failure.code)
        if status == 429 and isinstance(failure.retry_after, (int, float)) and math.isfinite(failure.retry_after):
            retry_after = max(0, math.ceil(failure.retry_after))
        _write_json(handler, status, payload, retry_after=retry_after)
        return True
    except Exception:
        status, payload = _error_response("UNAVAILABLE")
        _write_json(handler, status, payload, retry_after=None)
        return True

    handler.send_response(200)
    handler.send_header("Content-Type", "text/event-stream; charset=utf-8")
    handler.send_header("Cache-Control", "no-store")
    handler.end_headers()
    try:
        for event_name, data in event_stream():
            frame = f"event: {event_name}\ndata: {json.dumps(data, ensure_ascii=False)}\n\n".encode("utf-8")
            handler.wfile.write(frame)
            handler.wfile.flush()
    except (BrokenPipeError, ConnectionResetError, OSError):
        handler.close_connection = True
    return True


def _error_response(code: str, public_message: str | None = None):
    if code not in _ERRORS:
        code = "UNAVAILABLE"
    status, default_msg = _ERRORS[code]
    return status, {"error": {"code": code, "message": public_message or default_msg}}


def _write_json(handler, status: int, result: dict, *, retry_after: int | None):
    payload = json.dumps(result, ensure_ascii=False).encode("utf-8")
    handler.send_response(status)
    handler.send_header("Content-Type", "application/json; charset=utf-8")
    handler.send_header("Content-Length", str(len(payload)))
    handler.send_header("Cache-Control", "no-store")
    if retry_after is not None:
        handler.send_header("Retry-After", str(retry_after))
    handler.end_headers()
    try:
        handler.wfile.write(payload)
    except (BrokenPipeError, ConnectionResetError, OSError):
        handler.close_connection = True
