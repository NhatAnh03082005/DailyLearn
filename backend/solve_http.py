"""POST /v1/solve handler for the existing BaseHTTPRequestHandler host."""
import json
import math
from urllib.parse import urlsplit

from .solve_service import ProviderNotConfigured, SolveError


SOLVE_PATHS = ("/v1/solve", "/v1/solve/hint")
MAX_BODY_BYTES = 32_768

_ERRORS = {
    "INVALID_INPUT": (400, "Invalid solve request."),
    "UNAUTHENTICATED": (401, "A valid session is required."),
    "FORBIDDEN": (403, "Access denied."),
    "NOT_FOUND": (404, "Source unavailable."),
    "QUOTA_EXCEEDED": (429, "AI quota exceeded."),
    "UNAVAILABLE": (503, "Solve temporarily unavailable."),
}


def solve_response(service, path, authorizations, content_type, raw):
    """Return (status, body, retry_after) for one request, independent of the HTTP server."""
    try:
        if not 1 <= len(raw) <= MAX_BODY_BYTES or content_type != "application/json":
            raise ValueError
        body = json.loads(raw.decode("utf-8"), object_pairs_hook=_unique_fields)
    except (ValueError, RecursionError):
        return *_error("INVALID_INPUT"), None
    try:
        action = service.hint if path.endswith("/hint") else service.solve
        return 200, action(authorizations[0] if len(authorizations) == 1 else None, body), None
    except ProviderNotConfigured:
        return *_error("UNAVAILABLE", "Gemini is not configured. Check GEMINI_API_KEYS and project authorization."), None
    except SolveError as failure:
        status, result = _error(failure.code)
        retry_after = None
        if status == 429 and isinstance(failure.retry_after, (int, float)) and math.isfinite(failure.retry_after):
            retry_after = max(0, math.ceil(failure.retry_after))
        return status, result, retry_after
    except Exception:
        return *_error("UNAVAILABLE"), None


def handle_solve_post(handler, service):
    """Return False for other routes. The shared host owns connection lifecycle."""
    path = urlsplit(handler.path).path
    if path not in SOLVE_PATHS:
        return False
    try:
        lengths = handler.headers.get_all("Content-Length", [])
        if handler.headers.get("Transfer-Encoding") or len(lengths) != 1:
            raise ValueError
        length = int(lengths[0])
        if not 1 <= length <= MAX_BODY_BYTES or handler.headers.get_content_type() != "application/json":
            raise ValueError
        raw = handler.rfile.read(length)
        if len(raw) != length:
            raise ValueError
    except (ValueError, OSError):
        handler.close_connection = True
        raw = b""
    status, result, retry_after = solve_response(
        service, path, handler.headers.get_all("Authorization", []), handler.headers.get_content_type(), raw)
    if status == 400:
        handler.close_connection = True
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
    except (BrokenPipeError, ConnectionResetError):
        handler.close_connection = True
    return True


def _unique_fields(pairs):
    fields = dict(pairs)
    if len(fields) != len(pairs):
        raise ValueError("Duplicate JSON field.")
    return fields


def _error(code, public_message=None):
    if code not in _ERRORS:
        code = "UNAVAILABLE"
    status, message = _ERRORS[code]
    return status, {"error": {"code": code, "message": public_message or message}}
