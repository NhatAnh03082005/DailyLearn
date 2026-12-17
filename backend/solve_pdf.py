"""Retrieve passages from a selected private PDF version for the F20 host."""
from threading import Lock

from .solve_service import SolveError, valid_id


class FirebasePdfSearch:
    def __init__(self, firestore, bucket, encoder_factory):
        self.firestore = firestore
        self.bucket = bucket
        self.encoder_factory = encoder_factory
        self.encoder = None
        self.lock = Lock()

    def __call__(self, uid, workspace, question, versions):
        from backend.seminar_search import IndexedDocument, MAX_PDF_BYTES, MAX_PDF_PAGES, normalize
        from google.api_core.exceptions import NotFound, PreconditionFailed
        from pypdf.errors import PyPdfError

        if len(versions) != 1:
            raise SolveError("INVALID_INPUT")
        document_id, version = next(iter(versions.items()))
        document = self.firestore.document(f"users/{uid}/workspaces/{workspace}/documents/{document_id}")
        metadata = document.get(timeout=5, retry=None).to_dict() or {}
        filename = metadata.get("fileName")
        path = f"{document.path}/{version}/{filename}"
        if (not valid_id(filename) or metadata.get("storagePath") != path
                or metadata.get("uploadStatus") != "UPLOADED" or metadata.get("documentVersion") != version
                or metadata.get("deletedAtMillis") is not None or metadata.get("mimeType") != "application/pdf"
                or type(metadata.get("pageCount")) is not int or not 1 <= metadata["pageCount"] <= MAX_PDF_PAGES):
            raise SolveError("NOT_FOUND")
        blob = self.bucket.blob(path)
        try:
            blob.reload(timeout=5, retry=None)
            if blob.size is None or not 0 < blob.size <= MAX_PDF_BYTES or blob.generation is None:
                raise SolveError("NOT_FOUND")
            contents = blob.download_as_bytes(start=0, end=blob.size - 1, if_generation_match=blob.generation,
                                              timeout=8, retry=None)
            with self.lock:
                if self.encoder is None:
                    self.encoder = self.encoder_factory()
            index = IndexedDocument(metadata, contents, self.encoder)
        except (NotFound, PreconditionFailed, PyPdfError, ValueError):
            raise SolveError("NOT_FOUND") from None
        query = normalize(question)
        if not query:
            return []
        (vector,) = self.encoder.encode([question])
        hits = sorted(index.rank(f" {query} ", vector), key=lambda hit: hit[0], reverse=True)
        return [dict(citation, excerpt=citation["excerpt"][:2000]) for _, citation in hits[:5]]
