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

from embeddings import MODEL_REVISION, MultilingualEncoder
from summary_service import SummaryInputError, SummaryModel, SummaryService, SummaryUnavailable

try:
    from .chat_http import handle_chat_post
    from .chat_service import ChatDocumentScope, ChatHistoryStore, ChatService, GeminiChatAdapter
    from .learning_events_service import LearningEventStore
    from .quota_service import QuotaStore
except ImportError:
    from chat_http import handle_chat_post
    from chat_service import ChatDocumentScope, ChatHistoryStore, ChatService, GeminiChatAdapter
    from learning_events_service import LearningEventStore
    from quota_service import QuotaStore

FIXTURES = Path(__file__).resolve().parents[1] / "fixtures" / "seminar"
# Tuned on the seminar PDF's exact queries, paraphrases, and unrelated queries.
MIN_SEMANTIC_SCORE = 0.46
PAGE_LABEL = re.compile(r"(?:trang|page)\s+\d+\s*/\s*\d+", re.IGNORECASE)
MAX_PDF_BYTES = 10 * 1024 * 1024
MAX_PDF_PAGES = 100
UPLOAD_ID = re.compile(r"upload-[0-9a-f]{64}")
# Change the extraction revision when passage boundaries or normalization change.
INDEX_REVISION = f"pdf-lines-v1:{MODEL_REVISION}"

class VersionConflict(Exception):
    pass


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
            connection.execute("BEGIN IMMEDIATE")
            try:
                connection.execute(
                    "CREATE TABLE IF NOT EXISTS uploads (id TEXT PRIMARY KEY, name TEXT NOT NULL, pdf BLOB NOT NULL)"
                )
                columns = {row[1] for row in connection.execute("PRAGMA table_info(uploads)")}
                if "current_version" not in columns:
                    connection.execute("ALTER TABLE uploads ADD COLUMN current_version INTEGER NOT NULL DEFAULT 1")
                connection.execute("CREATE TABLE IF NOT EXISTS removed_indexes (id TEXT PRIMARY KEY)")
                connection.execute("""
                    CREATE TABLE IF NOT EXISTS upload_versions (
                        id TEXT NOT NULL, version INTEGER NOT NULL, name TEXT NOT NULL, pdf BLOB NOT NULL,
                        indexed INTEGER NOT NULL, index_revision TEXT, PRIMARY KEY (id, version)
                    )
                """)
                version_columns = {row[1] for row in connection.execute("PRAGMA table_info(upload_versions)")}
                if "index_revision" not in version_columns:
                    connection.execute("ALTER TABLE upload_versions ADD COLUMN index_revision TEXT")
                connection.execute("""
                    INSERT OR IGNORE INTO upload_versions (id, version, name, pdf, indexed)
                    SELECT uploads.id, 1, uploads.name, uploads.pdf,
                        CASE WHEN removed_indexes.id IS NULL THEN 1 ELSE 0 END
                    FROM uploads LEFT JOIN removed_indexes ON uploads.id = removed_indexes.id
                    WHERE uploads.current_version = 1
                """)
                connection.execute("COMMIT")
            except Exception:
                connection.execute("ROLLBACK")
                raise
            for document_id, version, name, contents, indexed, revision in connection.execute("""
                SELECT uploads.id, upload_versions.version, upload_versions.name, upload_versions.pdf,
                    upload_versions.indexed, upload_versions.index_revision
                FROM uploads JOIN upload_versions
                ON uploads.id = upload_versions.id AND uploads.current_version = upload_versions.version
                ORDER BY uploads.rowid
            """):
                metadata = self.upload_metadata(document_id, name, version)
                if indexed == 0:
                    self.documents[document_id] = self.unindexed_document(metadata, contents)
                elif indexed == 2:
                    self.documents[document_id] = self.unindexed_document(metadata, contents, "FAILED")
                elif revision != INDEX_REVISION:
                    self.documents[document_id] = self.unindexed_document(metadata, contents, "STALE")
                else:
                    try:
                        self.documents[document_id] = IndexedDocument(metadata, contents, encoder)
                    except Exception:
                        logging.exception("Could not restore an uploaded document index")
                        connection.execute("UPDATE upload_versions SET indexed = 2 WHERE id = ? AND version = ?",
                                           (document_id, version))
                        self.documents[document_id] = self.unindexed_document(metadata, contents, "FAILED")

    def connect(self):
        return sqlite3.connect(self.database, isolation_level=None)

    def upload_metadata(self, document_id: str, file_name: str, version: int = 1) -> dict:
        return {
            "documentId": document_id,
            "workspaceId": self.workspace_id,
            "documentVersion": version,
            "fileName": file_name,
            "mimeType": "application/pdf",
            "storagePath": f"seminar/{self.workspace_id}/{document_id}/{version}",
            "uploadStatus": "UPLOADED",
            "indexStatus": "READY",
        }

    def unindexed_document(self, metadata: dict, contents: bytes, status: str = "PENDING"):
        document = object.__new__(IndexedDocument)
        page_count = metadata.get("pageCount")
        if page_count is None:
            try:
                page_count = len(PdfReader(BytesIO(contents)).pages)
            except (ValueError, OSError, PyPdfError, RecursionError):
                page_count = 0
        document.metadata = {**metadata, "pageCount": page_count, "indexStatus": status}
        document.passages = []
        document.embeddings = None
        return document

    def remove_index(self, document_id: str, version: int | None = None) -> dict:
        with self.lock:
            document = self.documents.get(document_id)
            if document is None or not UPLOAD_ID.fullmatch(document_id):
                raise KeyError(document_id)
            if version is not None and document.metadata["documentVersion"] != version:
                raise VersionConflict(document_id)
            with closing(self.connect()) as connection:
                row = connection.execute("SELECT pdf FROM uploads WHERE id = ?", (document_id,)).fetchone()
                if row is None:
                    raise KeyError(document_id)
                replacement = self.unindexed_document(document.metadata, row[0])
                connection.execute("UPDATE upload_versions SET indexed = 0 WHERE id = ? AND version = ?",
                                   (document_id, document.metadata["documentVersion"]))
            self.documents[document_id] = replacement
            return replacement.metadata

    def reindex(self, document_id: str, version: int | None = None) -> dict:
        with self.lock:
            document = self.documents.get(document_id)
            if document is None or not UPLOAD_ID.fullmatch(document_id):
                raise KeyError(document_id)
            if version is not None and document.metadata["documentVersion"] != version:
                raise VersionConflict(document_id)
            if document.metadata["indexStatus"] == "INDEXING":
                raise VersionConflict(document_id)
            with closing(self.connect()) as connection:
                row = connection.execute("SELECT pdf FROM uploads WHERE id = ?", (document_id,)).fetchone()
                if row is None:
                    raise KeyError(document_id)
            contents = row[0]
            working = self.unindexed_document(document.metadata, contents, "INDEXING")
            self.documents[document_id] = working
        try:
            replacement = IndexedDocument({**document.metadata, "indexStatus": "READY"}, contents, self.encoder)
        except Exception:
            with self.lock:
                if self.documents.get(document_id) is working:
                    try:
                        with closing(self.connect()) as connection:
                            connection.execute("UPDATE upload_versions SET indexed = 2 WHERE id = ? AND version = ?",
                                               (document_id, document.metadata["documentVersion"]))
                    finally:
                        self.documents[document_id] = self.unindexed_document(document.metadata, contents, "FAILED")
            raise
        with self.lock:
            if self.documents.get(document_id) is not working:
                raise VersionConflict(document_id)
            try:
                with closing(self.connect()) as connection:
                    connection.execute("""
                        UPDATE upload_versions SET indexed = 1, index_revision = ? WHERE id = ? AND version = ?
                    """, (INDEX_REVISION, document_id, document.metadata["documentVersion"]))
            except Exception:
                self.documents[document_id] = self.unindexed_document(document.metadata, contents, "FAILED")
                raise
            self.documents[document_id] = replacement
            return replacement.metadata

    def upload(self, file_name: str, contents: bytes) -> dict:
        with self.lock:
            with closing(self.connect()) as connection:
                for attempt in range(10_000):
                    source = contents if attempt == 0 else f"duplicate:{attempt}:".encode() + contents
                    document_id = f"upload-{sha256(source).hexdigest()}"
                    existing = self.documents.get(document_id)
                    if existing is None:
                        break
                    row = connection.execute("SELECT pdf FROM uploads WHERE id = ?", (document_id,)).fetchone()
                    if row is not None and row[0] == contents:
                        return existing.metadata
                else:
                    raise VersionConflict("Too many documents with the same original content.")
                document = IndexedDocument(self.upload_metadata(document_id, file_name), contents, self.encoder)
                connection.execute("BEGIN IMMEDIATE")
                try:
                    connection.execute("INSERT INTO uploads (id, name, pdf, current_version) VALUES (?, ?, ?, 1)",
                                       (document_id, file_name, contents))
                    connection.execute("""
                        INSERT INTO upload_versions (id, version, name, pdf, indexed, index_revision)
                        VALUES (?, 1, ?, ?, 1, ?)
                    """, (document_id, file_name, contents, INDEX_REVISION))
                    connection.execute("COMMIT")
                except Exception:
                    connection.execute("ROLLBACK")
                    raise
            self.documents[document_id] = document
            return document.metadata

    def replace(self, document_id: str, expected_version: int, file_name: str, contents: bytes) -> dict:
        with self.lock:
            current = self.documents.get(document_id)
            if current is None or not UPLOAD_ID.fullmatch(document_id):
                raise KeyError(document_id)
            with closing(self.connect()) as connection:
                row = connection.execute("SELECT current_version, pdf FROM uploads WHERE id = ?", (document_id,)).fetchone()
                if row is None:
                    raise KeyError(document_id)
                current_version, current_pdf = row
                if current_pdf == contents and expected_version in (current_version, current_version - 1):
                    return current.metadata
                if expected_version != current_version:
                    raise VersionConflict(document_id)
                next_version = current_version + 1
                replacement = IndexedDocument(self.upload_metadata(document_id, file_name, next_version), contents, self.encoder)
                connection.execute("BEGIN IMMEDIATE")
                try:
                    connection.execute("""
                        INSERT INTO upload_versions (id, version, name, pdf, indexed, index_revision)
                        VALUES (?, ?, ?, ?, 1, ?)
                    """, (document_id, next_version, file_name, contents, INDEX_REVISION))
                    connection.execute("UPDATE uploads SET name = ?, pdf = ?, current_version = ? WHERE id = ?",
                                       (file_name, contents, next_version, document_id))
                    connection.execute("COMMIT")
                except Exception:
                    connection.execute("ROLLBACK")
                    raise
            self.documents[document_id] = replacement
            return replacement.metadata

    def uploads(self) -> list[dict]:
        with self.lock:
            return [
                document.metadata for key, document in self.documents.items() if UPLOAD_ID.fullmatch(key)
            ]

    def uploaded_pdf(self, document_id: str, version: int = 1) -> bytes | None:
        with closing(self.connect()) as connection:
            row = connection.execute("SELECT pdf FROM upload_versions WHERE id = ? AND version = ?", (document_id, version)).fetchone()
        return row[0] if row else None

    def version_metadata(self, document_id: str, version: int) -> dict | None:
        with self.lock:
            current = self.documents.get(document_id)
            if current is None or not UPLOAD_ID.fullmatch(document_id):
                return None
            with closing(self.connect()) as connection:
                row = connection.execute(
                    "SELECT name, pdf FROM upload_versions WHERE id = ? AND version = ?",
                    (document_id, version),
                ).fetchone()
            if row is None:
                return None
            if current.metadata["documentVersion"] == version:
                return current.metadata
            name, contents = row
            return self.unindexed_document(self.upload_metadata(document_id, name, version), contents).metadata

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


def search_handler(
    index: SeminarIndex,
    summary_service=None,
    *,
    chat_service=None,
    quota_store: QuotaStore | None = None,
    event_store: LearningEventStore | None = None,
) -> type[BaseHTTPRequestHandler]:
    class SearchHandler(BaseHTTPRequestHandler):
        def setup(self):
            super().setup()
            self.connection.settimeout(5)

        def do_POST(self):
            url = urlsplit(self.path)
            if url.path == "/v1/chat":
                if chat_service is None:
                    self.respond(503, {"error": {"code": "UNAVAILABLE", "message": "Chat service is unavailable."}})
                else:
                    handle_chat_post(self, chat_service)
                return
            if url.path == "/v1/learning-events" and event_store is not None:
                self.record_learning_event()
                return
            match = re.fullmatch(r"/v1/documents/(upload-[0-9a-f]{64})/versions/([1-9][0-9]{0,8})/index", url.path)
            if match:
                self.update_index(match[1], int(match[2]), parse_qs(url.query), remove=False)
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
            match = re.fullmatch(r"/v1/documents/(upload-[0-9a-f]{64})/versions/([1-9][0-9]{0,8})/index", url.path)
            if match:
                self.update_index(match[1], int(match[2]), parse_qs(url.query), remove=True)
            else:
                self.respond(404, {"error": {"code": "NOT_FOUND", "message": "Index not found."}})

        def update_index(self, document_id, version, params, *, remove):
            if not self.check_workspace(params):
                return
            try:
                metadata = index.remove_index(document_id, version) if remove else index.reindex(document_id, version)
            except VersionConflict:
                self.conflict()
                return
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
            if url.path == "/v1/quota" and quota_store is not None:
                self.respond(200, quota_store.get_quota("demo-student", index.workspace_id))
                return
            if url.path == "/v1/learning-events" and event_store is not None:
                if params.get("summary") == ["true"]:
                    self.respond(200, event_store.summarize("demo-student", index.workspace_id))
                else:
                    self.respond(200, event_store.list_events("demo-student", index.workspace_id))
                return
            if url.path == "/v1/documents":
                self.respond(200, index.uploads())
                return
            metadata_match = re.fullmatch(r"/v1/documents/(upload-[0-9a-f]{64})/versions/([1-9][0-9]{0,8})", url.path)
            if metadata_match:
                metadata = index.version_metadata(metadata_match[1], int(metadata_match[2]))
                if metadata is None:
                    self.respond(404, {"error": {"code": "NOT_FOUND", "message": "PDF version not found."}})
                else:
                    self.respond(200, metadata)
                return
            match = re.fullmatch(r"/v1/documents/(upload-[0-9a-f]{64})/versions/([1-9][0-9]{0,8})/pdf", url.path)
            pdf = index.uploaded_pdf(match[1], int(match[2])) if match else None
            if pdf is None:
                self.respond(404, {"error": {"code": "NOT_FOUND", "message": "PDF version not found."}})
            else:
                self.write_response(200, "application/pdf", pdf)

        def do_PUT(self):
            url = urlsplit(self.path)
            match = re.fullmatch(r"/v1/documents/(upload-[0-9a-f]{64})/versions/([1-9][0-9]{0,8})", url.path)
            if not match:
                self.respond(404, {"error": {"code": "NOT_FOUND", "message": "Document not found."}})
                return
            self.upload(parse_qs(url.query), document_id=match[1], expected_version=int(match[2]))

        def upload(self, params, document_id=None, expected_version=None):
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
                if document_id is None:
                    metadata = index.upload(names[0].strip(), contents)
                else:
                    metadata = index.replace(document_id, expected_version, names[0].strip(), contents)
            except VersionConflict:
                self.conflict()
                return
            except KeyError:
                self.respond(404, {"error": {"code": "NOT_FOUND", "message": "Document not found."}})
                return
            except (ValueError, OSError, PyPdfError, RecursionError):
                self.invalid_input()
                return
            except Exception:
                logging.exception("PDF indexing failed")
                self.respond(503, {"error": {"code": "UNAVAILABLE", "message": "PDF indexing failed."}})
                return
            self.respond(200, metadata)

        def record_learning_event(self):
            try:
                size = int(self.headers.get("Content-Length", ""))
                if not 0 < size <= 16_384:
                    raise ValueError("Invalid request size.")
                body = json.loads(self.rfile.read(size).decode("utf-8"))
                if not isinstance(body, dict) or body.get("workspaceId") != index.workspace_id:
                    self.forbidden()
                    return
                created, stored = event_store.record_event("demo-student", body)
            except (ValueError, OSError, RecursionError):
                self.invalid_input()
                return
            self.respond(201 if created else 200, stored)

        def check_workspace(self, params) -> bool:
            if params.get("workspaceId") == [index.workspace_id]:
                return True
            self.forbidden()
            return False

        def forbidden(self):
            self.respond(403, {"error": {"code": "FORBIDDEN", "message": "Outside the seminar data scope."}})

        def conflict(self):
            self.respond(409, {"error": {"code": "CONFLICT", "message": "Document version changed. Refresh and retry."}})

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


def build_seminar_gateway(*, live_authorized: bool = False):
    import sys

    repo_root = str(Path(__file__).resolve().parents[1])
    if repo_root not in sys.path:
        sys.path.insert(0, repo_root)
    from backend.gemini_config import backend_environment, parse_settings
    from backend.gemini_gateway import GeminiGateway

    settings = parse_settings(backend_environment())
    return GeminiGateway(settings, live_authorized=live_authorized)


def build_seminar_chat_service(index: SeminarIndex, quota_store: QuotaStore, database: Path, *, gateway):
    adapter = GeminiChatAdapter(gateway) if gateway.configured else None

    def verify_token(_auth):
        return "demo-student"

    def authorize(_uid, workspace_id, document_ids):
        if workspace_id != index.workspace_id:
            return {}
        with index.lock:
            scope = {}
            for doc_id in document_ids:
                doc = index.documents.get(doc_id)
                if doc is not None and doc.embeddings is not None:
                    scope[doc_id] = ChatDocumentScope(doc.metadata["documentVersion"], doc.metadata["pageCount"])
            return scope

    def retrieve(_uid, request, _scope):
        return index.search(request.message, list(request.document_ids))

    return ChatService(
        verify_token=verify_token,
        authorize=authorize,
        retrieve=retrieve,
        admit=quota_store.reserve_request,
        stream_model=adapter,
        history_store=ChatHistoryStore(database),
    )


if __name__ == "__main__":
    print("Loading the semantic search model and indexing the sample PDF.", flush=True)
    database = Path(os.environ.get("SEMINAR_DATABASE", Path(__file__).resolve().parent / ".seminar-data" / "uploads.sqlite3"))
    index = SeminarIndex(FIXTURES, MultilingualEncoder(), database)
    quota_store = QuotaStore(database)
    event_store = LearningEventStore(database)
    live_authorized = os.environ.get("DAILYLEARN_GEMINI_FREE_PROJECT_CONFIRMED") == "1"
    gateway = build_seminar_gateway(live_authorized=live_authorized)
    from backend.gemini_summary import GeminiSummaryModel

    # Keep the explicitly configured local test model available for deterministic tests.
    summary_model = SummaryModel.from_environment() or GeminiSummaryModel(gateway)
    summary_service = SummaryService(index, summary_model)
    chat_service = build_seminar_chat_service(index, quota_store, database, gateway=gateway)
    port = int(os.environ.get("PORT", "8081"))
    handler = search_handler(
        index,
        summary_service,
        chat_service=chat_service,
        quota_store=quota_store,
        event_store=event_store,
    )
    with ThreadingHTTPServer(("127.0.0.1", port), handler) as server:
        print(f"Search is listening on http://127.0.0.1:{server.server_port}", flush=True)
        server.serve_forever()
