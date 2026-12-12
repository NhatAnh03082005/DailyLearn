"""Local test double for the F07 Android integration test."""

import json
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer


class Handler(BaseHTTPRequestHandler):
    def do_POST(self):
        request = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        passages = json.loads(request["messages"][1]["content"])
        rule = next(item for item in passages if "d/dx(x^n)" in item["text"])
        summary = {"segments": [{"text": "The power rule differentiates a power.",
                                 "sourceIds": [rule["sourceId"]]}]}
        body = json.dumps({"choices": [{"finish_reason": "stop", "message": {
            "content": json.dumps(summary),
        }}]}).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)


if __name__ == "__main__":
    with ThreadingHTTPServer(("127.0.0.1", 18082), Handler) as server:
        print("Test model is listening on http://127.0.0.1:18082", flush=True)
        server.serve_forever()
