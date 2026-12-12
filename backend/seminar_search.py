"""Upload and search PDFs within the local seminar workspace."""

import json
import logging
import os
import re
import sqlite3
import unicodedata
from contextlib import closing
from dataclasses import dataclass
from hashlib import sha256
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from io import BytesIO
from pathlib import Path
from threading import Lock
from urllib.parse import parse_qs, urlsplit

import numpy as np
from pypdf import PdfReader
from pypdf.errors import PyPdfError

from embeddings import MultilingualEncoder
from summary_service import SummaryInputError, SummaryModel, SummaryService, SummaryUnavailable

FIXTURES = Path(__file__).resolve().parents[1] / "fixtures" / "seminar"
# Tuned on the seminar PDF's exact queries, paraphrases, and unrelated queries.
MIN_SEMANTIC_SCORE = 0.46
PAGE_LABEL = re.compile(r"(?:trang|page)\s+\d+\s*/\s*\d+", re.IGNORECASE)
MAX_PDF_BYTES = 10 * 1024 * 1024
MAX_PDF_PAGES = 100
UPLOAD_ID = re.compile(r"upload-[0-9a-f]{64}")


def normalize(text: str) -> str:
    return " ".join(re.findall(r"[^\W_]+", unicodedata.normalize("NFKC", text).casefold()))


@dataclass(frozen=True)
class Passage:
    page: int
    line: int
    excerpt: str
    normalized: str


class IndexedDocument:
    def __init__(self, metadata: dict, contents: bytes, encoder: MultilingualEncoder):
        pdf = PdfReader(BytesIO(contents))
        page_count = len(pdf.pages)
        if not 0 < page_count <= MAX_PDF_PAGES:
            raise ValueError("PDF page count is outside the supported range.")

        self.passages = []
        for page_number, page in enumerate(pdf.pages, start=1):
            for line_number, line in enumerate(page.extract_text().splitlines(), start=1):
                excerpt = line.strip()
                normalized = normalize(excerpt)
                if normalized and not PAGE_LABEL.fullmatch(excerpt):
                    self.passages.append(Passage(page_number, line_number, excerpt, normalized))
        if not self.passages:
            raise ValueError("PDF has no searchable text.")

        self.metadata = {**metadata, "pageCount": page_count}
        excerpts = [passage.excerpt for passage in self.passages]
        self.embeddings = np.concatenate([
            encoder.encode(excerpts[start:start + 32]) for start in range(0, len(excerpts), 32)
        ])

    def rank(self, phrase, query_vector):
        similarities = self.embeddings @ query_vector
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

        document_id = self.metadata["documentId"]
        version = self.metadata["documentVersion"]
        for score, passage in best_by_page.values():
            yield score, {
                "documentId": document_id,
                "documentVersion": version,
                "pageNumber": passage.page,
                "chunkId": f"{document_id}-v{version}-p{passage.page}-l{passage.line}",
                "excerpt": passage.excerpt,
            }


class SeminarIndex:
    def __init__(self, fixture_dir: Path, encoder: MultilingualEncoder, database: Path):
        self.encoder = encoder
        self.database = database
        self.lock = Lock()
        fixture = json.loads((fixture_dir / "day-one.json").read_text(encoding="utf-8"))["document"]
        self.workspace_id = fixture["workspaceId"]
        sample = IndexedDocument(fixture, (fixture_dir / fixture["fileName"]).read_bytes(), encoder)
        if sample.metadata["pageCount"] != fixture["pageCount"]:
            raise ValueError("The sample PDF page count does not match the fixture metadata.")
        self.documents = {fixture["documentId"]: sample}

        database.parent.mkdir(parents=True, exist_ok=True)
        with closing(self.connect()) as connection:
            connection.execute(
                "CREATE TABLE IF NOT EXISTS uploads (id TEXT PRIMARY KEY, name TEXT NOT NULL, pdf BLOB NOT NULL)"
            )
            connection.execute("CREATE TABLE IF NOT EXISTS removed_indexes (id TEXT PRIMARY KEY)")
            removed = {row[0] for row in connection.execute("SELECT id FROM removed_indexes")}
            for document_id, name, contents in connection.execute("SELECT id, name, pdf FROM uploads ORDER BY rowid"):
                metadata = self.upload_metadata(document_id, name)
                if document_id in removed:
                    self.documents[document_id] = self.unindexed_document(metadata, contents)
                else:
                    self.documents[document_id] = IndexedDocument(metadata, contents, encoder)

    def connect(self):
        return sqlite3.connect(self.database, isolation_level=None)

    def upload_metadata(self, document_id: str, file_name: str) -> dict:
        return {
            "documentId": document_id,
            "workspaceId": self.workspace_id,
            "documentVersion": 1,
            "fileName": file_name,
            "mimeType": "application/pdf",
            "storagePath": f"seminar/{self.workspace_id}/{document_id}/1",
            "uploadStatus": "UPLOADED",
            "indexStatus": "READY",
        }

    def unindexed_document(self, metadata: dict, contents: bytes):
        document = object.__new__(IndexedDocument)
        document.metadata = {**metadata, "pageCount": len(PdfReader(BytesIO(contents)).pages), "indexStatus": "PENDING"}
        document.passages = []
        document.embeddings = None
        return document

    def remove_index(self, document_id: str) -> dict:
        with self.lock:
            document = self.documents.get(document_id)
            if document is None or not UPLOAD_ID.fullmatch(document_id):
                raise KeyError(document_id)
            with closing(self.connect()) as connection:
                row = connection.execute("SELECT pdf FROM uploads WHERE id = ?", (document_id,)).fetchone()
                if row is None:
                    raise KeyError(document_id)
                replacement = self.unindexed_document(document.metadata, row[0])
                connection.execute("INSERT OR IGNORE INTO removed_indexes VALUES (?)", (document_id,))
            self.documents[document_id] = replacement
            return replacement.metadata

    def reindex(self, document_id: str) -> dict:
        with self.lock:
            document = self.documents.get(document_id)
            if document is None or not UPLOAD_ID.fullmatch(document_id):
                raise KeyError(document_id)
            with closing(self.connect()) as connection:
                row = connection.execute("SELECT pdf FROM uploads WHERE id = ?", (document_id,)).fetchone()
                if row is None:
                    raise KeyError(document_id)
                replacement = IndexedDocument({**document.metadata, "indexStatus": "READY"}, row[0], self.encoder)
                connection.execute("DELETE FROM removed_indexes WHERE id = ?", (document_id,))
            self.documents[document_id] = replacement
            return replacement.metadata

    def upload(self, file_name: str, contents: bytes) -> dict:
        document_id = f"upload-{sha256(contents).hexdigest()}"
        with self.lock:
            existing = self.documents.get(document_id)
        if existing is not None:
            return existing.metadata

        document = IndexedDocument(self.upload_metadata(document_id, file_name), contents, self.encoder)
        with self.lock:
            if document_id not in self.documents:
                with closing(self.connect()) as connection:
                    connection.execute("INSERT INTO uploads VALUES (?, ?, ?)", (document_id, file_name, contents))
                self.documents[document_id] = document
            return self.documents[document_id].metadata

    def uploads(self) -> list[dict]:
        with self.lock:
            return [
                document.metadata for key, document in self.documents.items() if UPLOAD_ID.fullmatch(key)
            ]

    def uploaded_pdf(self, document_id: str) -> bytes | None:
        with closing(self.connect()) as connection:
            row = connection.execute("SELECT pdf FROM uploads WHERE id = ?", (document_id,)).fetchone()
        return row[0] if row else None

    def search(self, query: str, document_ids: list[str]) -> list[dict]:
        with self.lock:
            documents = [self.documents[document_id] for document_id in dict.fromkeys(document_ids)]
        normalized_query = normalize(query)
        if not normalized_query:
            return []
        (query_vector,) = self.encoder.encode([unicodedata.normalize("NFKC", query).strip()])
        with self.lock:
            # Re-read under the lock so an index removed during query encoding cannot leak stale citations.
            documents = [self.documents[document_id] for document_id in dict.fromkeys(document_ids)]
            hits = [hit for document in documents if document.embeddings is not None
                    for hit in document.rank(f" {normalized_query} ", query_vector)]
            hits.sort(key=lambda hit: hit[0], reverse=True)
            return [citation for _, citation in hits[:5]]


def search_handler(index: SeminarIndex, summary_service=None) -> type[BaseHTTPRequestHandler]:
    class SearchHandler(BaseHTTPRequestHandler):
        def setup(self):
            super().setup()
            self.connection.settimeout(5)

        def do_POST(self):
            url = urlsplit(self.path)
            match = re.fullmatch(r"/v1/documents/(upload-[0-9a-f]{64})/versions/1/index", url.path)
            if match:
                self.update_index(match[1], parse_qs(url.query), remove=False)
                return
            if url.path == "/v1/documents":
                self.upload(parse_qs(url.query))
                return
            if url.path == "/v1/summary":
                self.summarize()
                return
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

            if workspace != index.workspace_id:
                self.forbidden()
                return

            try:
                query.encode("utf-8")
            except UnicodeEncodeError:
                self.invalid_input()
                return

            try:
                citations = index.search(query, documents)
            except KeyError:
                self.forbidden()
                return
            except Exception:
                logging.exception("Seminar search failed")
                self.respond(503, {"error": {"code": "UNAVAILABLE", "message": "Search is unavailable."}})
                return

            self.respond(200, citations)

        def summarize(self):
            try:
                size = int(self.headers.get("Content-Length", ""))
                if not 0 < size <= 16_384:
                    raise ValueError("Invalid request size.")
                body = json.loads(self.rfile.read(size).decode("utf-8"))
                if not isinstance(body, dict):
                    raise ValueError("Invalid request.")
                workspace = body.get("workspaceId")
                document_id = body.get("documentId")
                if not isinstance(workspace, str) or not workspace.strip() or not isinstance(document_id, str) or not document_id.strip():
                    raise ValueError("Missing source.")
                if summary_service is None:
                    raise SummaryUnavailable("Model is not configured.")
                summary = summary_service.generate(
                    workspace, document_id, body.get("documentVersion"),
                    body.get("length"), body.get("language"),
                )
            except PermissionError:
                self.forbidden()
                return
            except (ValueError, OSError, RecursionError, SummaryInputError):
                self.invalid_input()
                return
            except SummaryUnavailable:
                self.respond(503, {"error": {"code": "UNAVAILABLE", "message": "Summary service is unavailable."}})
                return
            except Exception:
                logging.exception("Summary request failed")
                self.respond(503, {"error": {"code": "UNAVAILABLE", "message": "Summary service is unavailable."}})
                return
            self.respond(200, summary)

        def do_DELETE(self):
            url = urlsplit(self.path)
            match = re.fullmatch(r"/v1/documents/(upload-[0-9a-f]{64})/versions/1/index", url.path)
            if match:
                self.update_index(match[1], parse_qs(url.query), remove=True)
            else:
                self.respond(404, {"error": {"code": "NOT_FOUND", "message": "Index not found."}})

        def update_index(self, document_id, params, *, remove):
            if not self.check_workspace(params):
                return
            try:
                metadata = index.remove_index(document_id) if remove else index.reindex(document_id)
            except KeyError:
                self.respond(404, {"error": {"code": "NOT_FOUND", "message": "Index not found."}})
                return
            except Exception:
                logging.exception("Index update failed")
                self.respond(503, {"error": {"code": "UNAVAILABLE", "message": "Index update failed."}})
                return
            self.respond(200, metadata)

        def do_GET(self):
            url = urlsplit(self.path)
            params = parse_qs(url.query)
            if not self.check_workspace(params):
                return
            if url.path == "/v1/documents":
                self.respond(200, index.uploads())
                return
            match = re.fullmatch(r"/v1/documents/(upload-[0-9a-f]{64})/versions/1/pdf", url.path)
            pdf = index.uploaded_pdf(match[1]) if match else None
            if pdf is None:
                self.respond(404, {"error": {"code": "NOT_FOUND", "message": "PDF version not found."}})
            else:
                self.write_response(200, "application/pdf", pdf)

        def upload(self, params):
            if not self.check_workspace(params):
                return
            names = params.get("fileName", [])
            try:
                size = int(self.headers.get("Content-Length", ""))
                if self.headers.get_content_type() != "application/pdf" or not 0 < size <= MAX_PDF_BYTES:
                    raise ValueError("Unsupported upload type or size.")
                if len(names) != 1 or not names[0].strip() or len(names[0]) > 255 or not names[0].isprintable() or any(char in names[0] for char in "/\\"):
                    raise ValueError("Invalid file name.")
                contents = self.rfile.read(size)
                if len(contents) != size or not contents.startswith(b"%PDF-"):
                    raise ValueError("Invalid PDF.")
                metadata = index.upload(names[0].strip(), contents)
            except (ValueError, OSError, PyPdfError, RecursionError):
                self.invalid_input()
                return
            except Exception:
                logging.exception("PDF indexing failed")
                self.respond(503, {"error": {"code": "UNAVAILABLE", "message": "PDF indexing failed."}})
                return
            self.respond(200, metadata)

        def check_workspace(self, params) -> bool:
            if params.get("workspaceId") == [index.workspace_id]:
                return True
            self.forbidden()
            return False

        def forbidden(self):
            self.respond(403, {"error": {"code": "FORBIDDEN", "message": "Outside the seminar data scope."}})

        def invalid_input(self):
            self.respond(400, {"error": {"code": "INVALID_INPUT", "message": "Invalid search request."}})

        def respond(self, status: int, payload):
            body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
            self.write_response(status, "application/json; charset=utf-8", body)

        def write_response(self, status: int, content_type: str, body: bytes):
            self.send_response(status)
            self.send_header("Content-Type", content_type)
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)

    return SearchHandler


if __name__ == "__main__":
    print("Loading the semantic search model and indexing the sample PDF.", flush=True)
    database = Path(os.environ.get("SEMINAR_DATABASE", Path(__file__).resolve().parent / ".seminar-data" / "uploads.sqlite3"))
    index = SeminarIndex(FIXTURES, MultilingualEncoder(), database)
    summary_service = SummaryService(index, SummaryModel.from_environment())
    port = int(os.environ.get("PORT", "8081"))
    with ThreadingHTTPServer(("127.0.0.1", port), search_handler(index, summary_service)) as server:
        print(f"Search is listening on http://127.0.0.1:{server.server_port}", flush=True)
        server.serve_forever()
