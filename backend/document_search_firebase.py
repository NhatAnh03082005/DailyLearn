"""Build private, bounded, process-local indices for authorized Storage generations."""

from collections import OrderedDict
from threading import Lock

from google.api_core.exceptions import GoogleAPICallError, NotFound, PreconditionFailed
from google.cloud import firestore
import numpy as np
from pypdf.errors import PyPdfError

from .document_index import DocumentIndex, MAX_PDF_BYTES, reciprocal_rank_fusion
from .solve_service import SolveError, valid_id


class FirebaseDocumentIndex:
    def __init__(self, firestore, bucket, encoder_factory, cache_size=6):
        self.firestore = firestore
        self.bucket = bucket
        self.encoder_factory = encoder_factory
        self.encoder = None
        self.cache_size = cache_size
        self.indices = OrderedDict()
        self.lock = Lock()

    def search(self, uid, workspace, scope, query):
        indices = [self._index(uid, workspace, document_id, bounds) for document_id, bounds in scope.items()]
        keywords, semantics = [], []
        if any(index.passages for index in indices):
            vector = np.ascontiguousarray(self.encoder.encode(["query: " + query]), dtype=np.float32)
            for index in indices:
                lexical, dense = index.rank(query, vector, limit=16)
                keywords.extend(lexical)
                semantics.extend(dense)
        passages = reciprocal_rank_fusion(keywords, semantics, limit=10)
        return [passage.citation() for passage in passages], [index.coverage.as_dict() for index in indices]

    def prepare_index(self, uid, workspace, document_id, bounds):
        document = self.firestore.document(f"users/{uid}/workspaces/{workspace}/documents/{document_id}")
        self._set_index_status(document, bounds, "INDEXING")
        try:
            index = self._index(uid, workspace, document_id, bounds)
        except Exception:
            # Preserve the original failure when the version was deleted, replaced, or went offline.
            try:
                self._set_index_status(document, bounds, "FAILED")
            except SolveError:
                pass
            raise
        state = "READY" if index.passages else "FAILED"
        self._set_index_status(document, bounds, state)
        return {"indexStatus": state, "coverage": index.coverage.as_dict()}

    def _set_index_status(self, document, bounds, state):
        @firestore.transactional
        def update(transaction):
            metadata = document.get(transaction=transaction, timeout=5, retry=None).to_dict() or {}
            if (metadata.get("documentVersion") != bounds.version or metadata.get("pageCount") != bounds.page_count
                    or metadata.get("uploadStatus") != "UPLOADED" or metadata.get("deletedAtMillis") is not None
                    or metadata.get("mimeType") != "application/pdf"):
                raise SolveError("NOT_FOUND")
            transaction.update(document, {"indexStatus": state})

        try:
            update(self.firestore.transaction(max_attempts=3))
        except GoogleAPICallError:
            raise SolveError("UNAVAILABLE") from None

    def _index(self, uid, workspace, document_id, bounds):
        document = self.firestore.document(f"users/{uid}/workspaces/{workspace}/documents/{document_id}")
        owner_document = (uid, workspace, document_id)
        try:
            snapshot = document.get(timeout=5, retry=None)
            metadata = snapshot.to_dict() or {}
            filename = metadata.get("fileName")
            path = f"{document.path}/{bounds.version}/{filename}"
            if (not valid_id(filename) or metadata.get("storagePath") != path
                    or metadata.get("documentVersion") != bounds.version
                    or metadata.get("uploadStatus") != "UPLOADED" or metadata.get("deletedAtMillis") is not None
                    or metadata.get("mimeType") != "application/pdf"):
                raise SolveError("NOT_FOUND")
            blob = self.bucket.blob(path)
            blob.reload(timeout=5, retry=None)
            if blob.size is None or not 0 < blob.size <= MAX_PDF_BYTES or blob.generation is None:
                raise SolveError("NOT_FOUND")
            version = document.collection("versions").document(str(bounds.version)).get(timeout=5, retry=None)
            version_data = version.to_dict() or {}
            reviewed_pages = self._reviewed_pages(version_data, path, bounds)
            cache_key = (bounds.version, bounds.page_count, path, blob.generation, version.update_time)
            with self.lock:
                cached = self.indices.pop(owner_document, None)
                if cached is not None and cached[0] == cache_key:
                    index = cached[1]
                else:
                    contents = blob.download_as_bytes(
                        start=0, end=blob.size - 1, if_generation_match=blob.generation, timeout=8, retry=None,
                    )
                    if self.encoder is None:
                        self.encoder = self.encoder_factory()
                    index = DocumentIndex(contents, document_id, bounds.version, bounds.page_count, self.encoder,
                                          reviewed_pages=reviewed_pages)
                self.indices[owner_document] = (cache_key, index)
                if len(self.indices) > self.cache_size:
                    self.indices.popitem(last=False)
                return index
        except (NotFound, PreconditionFailed, PyPdfError, ValueError):
            raise SolveError("NOT_FOUND") from None
        except GoogleAPICallError:
            raise SolveError("UNAVAILABLE") from None

    @staticmethod
    def _reviewed_pages(version, path, bounds):
        if (version.get("version") != bounds.version or version.get("storagePath") != path
                or version.get("pageCount") != bounds.page_count or version.get("mimeType") != "application/pdf"):
            return ()
        pages = version.get("ocrPages")
        if (not isinstance(pages, list) or len(pages) != bounds.page_count
                or not all(isinstance(text, str) for text in pages)):
            return ()
        return tuple(pages)
