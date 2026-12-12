"""Backend-only JSON completion adapter using the F07 model configuration."""
import json
import os
from urllib.parse import urlsplit
from urllib.request import HTTPRedirectHandler, Request, build_opener


class ModelUnavailable(Exception):
    pass


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


class JsonModelProvider:
    def __init__(self, base_url, model, api_key, *, open_request=None):
        parsed = urlsplit(base_url)
        local = parsed.hostname in ("127.0.0.1", "localhost", "::1")
        if (not parsed.hostname or parsed.username or parsed.password or parsed.query
                or parsed.fragment or (parsed.scheme != "https" and not (local and parsed.scheme == "http"))):
            raise ValueError("Invalid AI_BASE_URL.")
        self.endpoint = base_url.rstrip("/") + "/chat/completions"
        self.model = model
        self.api_key = api_key
        self.open_request = open_request or build_opener(NoRedirect()).open

    @classmethod
    def from_environment(cls):
        names = ("AI_BASE_URL", "AI_MODEL", "AI_API_KEY")
        config = [os.getenv(key, "").strip() for key in names]
        if not any(config):
            return None
        missing = [name for name, value in zip(names, config) if not value]
        if missing:
            raise ValueError("Missing model configuration: " + ", ".join(missing))
        return cls(*config)

    def complete_json(self, instructions, data):
        payload = {
            "model": self.model,
            "response_format": {"type": "json_object"},
            "messages": [
                {"role": "system", "content": instructions},
                {"role": "user", "content": json.dumps(data, ensure_ascii=False)},
            ],
        }
        request = Request(self.endpoint, json.dumps(payload).encode(), method="POST", headers={
            "Content-Type": "application/json", "Authorization": f"Bearer {self.api_key}",
        })
        try:
            with self.open_request(request, timeout=45) as response:
                raw = response.read(256_001)
            if len(raw) > 256_000:
                raise ValueError("Response is too large.")
            choice = json.loads(raw)["choices"][0]
            if choice["finish_reason"] != "stop" or choice["message"].get("refusal"):
                raise ValueError("Incomplete response.")
            result = json.loads(choice["message"]["content"])
            if not isinstance(result, dict):
                raise ValueError("Expected a JSON object.")
            return result
        except (OSError, ValueError, KeyError, IndexError, TypeError, AttributeError, RecursionError):
            raise ModelUnavailable("Model request failed.") from None
