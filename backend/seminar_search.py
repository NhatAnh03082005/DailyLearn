"""Search the public seminar PDF through the Day 1 search contract."""

import json
import logging
import os
import re
import unicodedata
from dataclasses import dataclass
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

from pypdf import PdfReader

from embeddings import MultilingualEncoder

FIXTURES = Path(__file__).resolve().parents[1] / "fixtures" / "seminar"
# Tuned on the seminar PDF's exact queries, paraphrases, and unrelated queries.
MIN_SEMANTIC_SCORE = 0.46
PAGE_LABEL = re.compile(r"(?:trang|page)\s+\d+\s*/\s*\d+", re.IGNORECASE)


def normalize(text: str) -> str:
    return " ".join(re.findall(r"[^\W_]+", unicodedata.normalize("NFKC", text).casefold()))


@dataclass(frozen=True)
class Passage:
    page: int
    line: int
    excerpt: str
    normalized: str


class SeminarIndex:
    def __init__(self, fixture_dir: Path, encoder: MultilingualEncoder):
        metadata = json.loads((fixture_dir / "day-one.json").read_text(encoding="utf-8"))["document"]
        self.document_id = metadata["documentId"]
        self.workspace_id = metadata["workspaceId"]
        self.version = metadata["documentVersion"]

        pdf = PdfReader(fixture_dir / metadata["fileName"])
        if len(pdf.pages) != metadata["pageCount"]:
            raise ValueError("The sample PDF page count does not match the fixture metadata.")

        self.passages = []
        for page_number, page in enumerate(pdf.pages, start=1):
            for line_number, line in enumerate(page.extract_text().splitlines(), start=1):
                excerpt = line.strip()
                normalized = normalize(excerpt)
                if normalized and not PAGE_LABEL.fullmatch(excerpt):
                    self.passages.append(Passage(page_number, line_number, excerpt, normalized))
        if not self.passages:
            raise ValueError("The sample PDF has no searchable text.")

        self.encoder = encoder
        self.embeddings = encoder.encode([passage.excerpt for passage in self.passages])

    def search(self, query: str) -> list[dict]:
        normalized_query = normalize(query)
        if not normalized_query:
            return []

        (query_vector,) = self.encoder.encode([unicodedata.normalize("NFKC", query).strip()])
        similarities = self.embeddings @ query_vector
        phrase = f" {normalized_query} "
        best_by_page = {}
        for passage, similarity in zip(self.passages, similarities):
            exact = phrase in f" {passage.normalized} "
            if not exact and similarity < MIN_SEMANTIC_SCORE:
                continue
            # Prefer the contextual line when a phrase appears in both a heading and its explanation.
            score = (exact, len(passage.excerpt) if exact else 0, similarity)
            best = best_by_page.get(passage.page)
            if best is None or score > best[0]:
                best_by_page[passage.page] = (score, passage)

        ranked = sorted(best_by_page.values(), key=lambda result: result[0], reverse=True)
        return [
            {
                "documentId": self.document_id,
                "documentVersion": self.version,
                "pageNumber": passage.page,
                "chunkId": f"{self.document_id}-v{self.version}-p{passage.page}-l{passage.line}",
                "excerpt": passage.excerpt,
            }
            for _, passage in ranked[:5]
        ]


def search_handler(index: SeminarIndex) -> type[BaseHTTPRequestHandler]:
    class SearchHandler(BaseHTTPRequestHandler):
        def setup(self):
            super().setup()
            self.connection.settimeout(5)

        def do_POST(self):
            if self.path != "/v1/search":
                self.respond(404, {"error": {"code": "NOT_FOUND", "message": "Unknown endpoint."}})
                return

            try:
                size = int(self.headers.get("Content-Length", ""))
                if not 0 < size <= 16_384:
                    raise ValueError("Invalid request size.")
                request = json.loads(self.rfile.read(size).decode("utf-8"))
            except (ValueError, OSError, RecursionError):
                self.invalid_input()
                return

            if not isinstance(request, dict):
                self.invalid_input()
                return
            workspace = request.get("workspaceId")
            documents = request.get("documentIds")
            query = request.get("query")
            if (
                not isinstance(workspace, str) or not workspace.strip()
                or not isinstance(documents, list) or not documents
                or not all(isinstance(document, str) and document.strip() for document in documents)
                or not isinstance(query, str) or not query.strip()
            ):
                self.invalid_input()
                return

            if workspace != index.workspace_id or any(doc != index.document_id for doc in documents):
                self.respond(403, {"error": {"code": "FORBIDDEN", "message": "Outside the seminar data scope."}})
                return

            try:
                query.encode("utf-8")
            except UnicodeEncodeError:
                self.invalid_input()
                return

            try:
                citations = index.search(query)
            except Exception:
                logging.exception("Seminar search failed")
                self.respond(503, {"error": {"code": "UNAVAILABLE", "message": "Search is unavailable."}})
                return

            self.respond(200, citations)

        def invalid_input(self):
            self.respond(400, {"error": {"code": "INVALID_INPUT", "message": "Invalid search request."}})

        def respond(self, status: int, payload):
            body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
            self.send_response(status)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)

    return SearchHandler


if __name__ == "__main__":
    print("Loading the semantic search model and indexing the sample PDF.", flush=True)
    index = SeminarIndex(FIXTURES, MultilingualEncoder())
    port = int(os.environ.get("PORT", "8081"))
    with ThreadingHTTPServer(("127.0.0.1", port), search_handler(index)) as server:
        print(f"Indexed {len(index.passages)} passages. Search is listening on http://127.0.0.1:{server.server_port}", flush=True)
        server.serve_forever()
