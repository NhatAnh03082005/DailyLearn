"""POST /v1/solve handler for the existing BaseHTTPRequestHandler host."""
import json
import math
from urllib.parse import urlsplit

from .solve_service import ProviderNotConfigured, SolveError


_ERRORS = {
    "INVALID_INPUT": (400, "Invalid solve request."),
    "UNAUTHENTICATED": (401, "A valid session is required."),
    "FORBIDDEN": (403, "Access denied."),
    "NOT_FOUND": (404, "Source unavailable."),
    "QUOTA_EXCEEDED": (429, "AI quota exceeded."),
    "UNAVAILABLE": (503, "Solve temporarily unavailable."),
}


def handle_solve_post(handler, service):
    """Return False for other routes. The shared host owns connection lifecycle."""
    path = urlsplit(handler.path).path
    if path not in ("/v1/solve", "/v1/solve/hint"):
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
        body = json.loads(raw.decode("utf-8"), object_pairs_hook=_unique_fields)
    except (ValueError, OSError, RecursionError):
        handler.close_connection = True
        status, result = _error("INVALID_INPUT")
    else:
        try:
            headers = handler.headers.get_all("Authorization", [])
            action = service.hint if path.endswith("/hint") else service.solve
            status, result = 200, action(headers[0] if len(headers) == 1 else None, body)
        except ProviderNotConfigured:
            status, result = _error("UNAVAILABLE", "Gemini is not configured. Check GEMINI_API_KEYS and project authorization.")
        except SolveError as failure:
            status, result = _error(failure.code)
            if status == 429 and isinstance(failure.retry_after, (int, float)) and math.isfinite(failure.retry_after):
                retry_after = max(0, math.ceil(failure.retry_after))
        except Exception:
            status, result = _error("UNAVAILABLE")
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
