"""Page-bound PDF passages indexed with local E5, FAISS, and SQLite FTS5."""

from dataclasses import dataclass
from hashlib import sha256
from io import BytesIO
import re
import sqlite3
from threading import Lock

import faiss
import numpy as np
from pypdf import PdfReader

from .embeddings import MultilingualEncoder

MAX_PDF_BYTES = 10 * 1024 * 1024
MAX_PDF_PAGES = 100
MAX_CHUNKS_PER_PAGE = 16
CHUNK_LENGTH = 900
CHUNK_OVERLAP = 120
E5_REPO = "Xenova/multilingual-e5-small"
E5_REVISION = "761b726dd34fb83930e26aab4e9ac3899aa1fa78"


def create_document_encoder():
    return MultilingualEncoder(repo=E5_REPO, revision=E5_REVISION, max_tokens=512)


@dataclass(frozen=True)
class Passage:
    document_id: str
    version: int
    page: int
    chunk_id: str
    text: str

    def citation(self):
        return {"documentId": self.document_id, "documentVersion": self.version,
                "pageNumber": self.page, "chunkId": self.chunk_id, "excerpt": self.text}


@dataclass(frozen=True)
class Coverage:
    document_id: str
    version: int
    page_count: int
    complete_pages: tuple[int, ...]
    partial_pages: tuple[int, ...]

    def as_dict(self):
        return {"documentId": self.document_id, "documentVersion": self.version,
                "pageCount": self.page_count, "indexedPages": self.complete_pages,
                "partiallyIndexedPages": self.partial_pages}


def extract_passages(contents, document_id, version, page_count, reviewed_pages=()):
    if (not 0 < len(contents) <= MAX_PDF_BYTES or b"%PDF-" not in contents[:1024]
            or not 1 <= page_count <= MAX_PDF_PAGES):
        raise ValueError("PDF header or import limits are invalid.")
    reader = PdfReader(BytesIO(contents))
    if reader.is_encrypted or len(reader.pages) != page_count:
        raise ValueError("PDF encryption or page count does not match metadata.")
    identity = sha256(document_id.encode("utf-8")).hexdigest()
    passages, complete, partial = [], [], []
    for page_number, page in enumerate(reader.pages, 1):
        page_text = " ".join((page.extract_text() or "").split())
        if not page_text and page_number <= len(reviewed_pages):
            page_text = " ".join(reviewed_pages[page_number - 1].split())
        start = 0
        for number in range(1, MAX_CHUNKS_PER_PAGE + 1):
            if start >= len(page_text):
                break
            end = min(start + CHUNK_LENGTH, len(page_text))
            if end < len(page_text):
                boundary = page_text.rfind(" ", start + CHUNK_LENGTH // 2, end)
                if boundary != -1:
                    end = boundary
            chunk_id = f"{identity}-v{version}-p{page_number}-c{number}"
            passages.append(Passage(document_id, version, page_number, chunk_id, page_text[start:end].strip()))
            start = end if end == len(page_text) else end - CHUNK_OVERLAP
        if page_text:
            (complete if start == len(page_text) else partial).append(page_number)
    return passages, Coverage(document_id, version, page_count, tuple(complete), tuple(partial))


class DocumentIndex:
    def __init__(self, contents, document_id, version, page_count, encoder, reviewed_pages=()):
        self.passages, self.coverage = extract_passages(contents, document_id, version, page_count, reviewed_pages)
        self.vector_index = None
        self.sql_lock = Lock()
        self.keywords = sqlite3.connect(":memory:", check_same_thread=False)
        try:
            self.keywords.execute("CREATE VIRTUAL TABLE passages USING fts5(text, tokenize='unicode61 remove_diacritics 2')")
            self.keywords.executemany("INSERT INTO passages(rowid, text) VALUES (?, ?)",
                                      enumerate((passage.text for passage in self.passages), start=1))
            if self.passages:
                self.vector_index = self._build_vector_index(encoder)
        except BaseException:
            self.keywords.close()
            raise

    def _build_vector_index(self, encoder):
        index = None
        for offset in range(0, len(self.passages), 16):
            texts = ["passage: " + passage.text for passage in self.passages[offset:offset + 16]]
            vectors = np.ascontiguousarray(encoder.encode(texts), dtype=np.float32)
            if index is None:
                index = faiss.IndexFlatIP(vectors.shape[1])
            index.add(vectors)
        return index

    def rank(self, query, vector, limit):
        terms = list(dict.fromkeys(re.findall(r"[^\W_]+", query)))[:24]
        keywords = []
        if terms:
            expression = " OR ".join(f'"{term}"' for term in terms)
            with self.sql_lock:
                rows = self.keywords.execute(
                    "SELECT rowid, bm25(passages) AS score FROM passages WHERE passages MATCH ? "
                    "ORDER BY score, rowid LIMIT ?", (expression, limit),
                ).fetchall()
            keywords = [(score, self.passages[row_id - 1]) for row_id, score in rows]
        if self.vector_index is None:
            return keywords, []
        scores, indices = self.vector_index.search(vector, min(limit, len(self.passages)))
        semantic = [(-float(score), self.passages[index]) for score, index in zip(scores[0], indices[0])]
        return keywords, semantic


def reciprocal_rank_fusion(keyword_hits, semantic_hits, limit):
    scores = {}
    for hits in (keyword_hits, semantic_hits):
        ordered = sorted(hits, key=lambda hit: (hit[0], hit[1].chunk_id))
        for rank, (_, passage) in enumerate(ordered, 1):
            scores[passage] = scores.get(passage, 0) + 1 / (60 + rank)
    return sorted(scores, key=lambda passage: (-scores[passage], passage.page, passage.chunk_id))[:limit]
