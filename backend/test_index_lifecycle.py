import sqlite3
import unittest
import json
from concurrent.futures import ThreadPoolExecutor
from contextlib import closing
from pathlib import Path
from tempfile import TemporaryDirectory
from threading import Event
from threading import Thread
from http.server import ThreadingHTTPServer
from urllib.error import HTTPError
from urllib.request import Request, urlopen

from embeddings import MultilingualEncoder
from seminar_search import FIXTURES, SeminarIndex, VersionConflict, search_handler


class ControlledEncoder:
    def __init__(self, delegate):
        self.delegate = delegate
        self.fail = False
        self.block = False
        self.started = Event()
        self.release = Event()

    def encode(self, texts):
        if self.block and len(texts) > 1:
            self.started.set()
            if not self.release.wait(10):
                raise TimeoutError("Test indexing was not released.")
        if self.fail and len(texts) > 1:
            raise RuntimeError("Simulated embedding failure.")
        return self.delegate.encode(texts)


class IndexLifecycleTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.encoder = MultilingualEncoder()

    def test_failed_index_is_persisted_and_retry_recovers(self):
        with TemporaryDirectory() as directory:
            path = Path(directory) / "uploads.db"
            encoder = ControlledEncoder(self.encoder)
            index = SeminarIndex(FIXTURES, encoder, path)
            metadata = index.upload("copy.pdf", (FIXTURES / "derivatives.pdf").read_bytes())
            document_id = metadata["documentId"]
            encoder.fail = True
            with self.assertRaises(RuntimeError):
                index.reindex(document_id, 1)
            self.assertEqual("FAILED", index.uploads()[0]["indexStatus"])
            encoder.fail = False
            self.assertEqual([], index.search("quy tắc lũy thừa", [document_id]))
            reopened = SeminarIndex(FIXTURES, encoder, path)
            self.assertEqual("FAILED", reopened.uploads()[0]["indexStatus"])
            self.assertEqual("READY", reopened.reindex(document_id, 1)["indexStatus"])
            self.assertEqual(2, reopened.search("quy tắc lũy thừa", [document_id])[0]["pageNumber"])
            self.assertEqual("READY", SeminarIndex(FIXTURES, encoder, path).uploads()[0]["indexStatus"])

    def test_removal_during_indexing_does_not_restore_stale_result(self):
        with TemporaryDirectory() as directory:
            path = Path(directory) / "uploads.db"
            encoder = ControlledEncoder(self.encoder)
            index = SeminarIndex(FIXTURES, encoder, path)
            document_id = index.upload("copy.pdf", (FIXTURES / "derivatives.pdf").read_bytes())["documentId"]
            encoder.block = True
            with ThreadPoolExecutor(max_workers=1) as executor:
                future = executor.submit(index.reindex, document_id, 1)
                try:
                    self.assertTrue(encoder.started.wait(10))
                    self.assertEqual("INDEXING", index.uploads()[0]["indexStatus"])
                    self.assertEqual([], index.search("quy tắc lũy thừa", [document_id]))
                    with self.assertRaises(VersionConflict):
                        index.reindex(document_id, 1)
                    self.assertEqual("PENDING", index.remove_index(document_id, 1)["indexStatus"])
                finally:
                    encoder.release.set()
                with self.assertRaises(VersionConflict):
                    future.result(timeout=10)
            self.assertEqual("PENDING", index.uploads()[0]["indexStatus"])
            self.assertEqual([], index.search("quy tắc lũy thừa", [document_id]))
            self.assertEqual("PENDING", SeminarIndex(FIXTURES, self.encoder, path).uploads()[0]["indexStatus"])

    def test_outdated_index_preserves_the_pdf_and_can_be_rebuilt(self):
        with TemporaryDirectory() as directory:
            path = Path(directory) / "uploads.db"
            contents = (FIXTURES / "derivatives.pdf").read_bytes()
            index = SeminarIndex(FIXTURES, self.encoder, path)
            document_id = index.upload("copy.pdf", contents)["documentId"]
            with closing(sqlite3.connect(path)) as connection:
                connection.execute("UPDATE upload_versions SET index_revision = ? WHERE id = ?", ("old", document_id))
                connection.commit()

            reopened = SeminarIndex(FIXTURES, self.encoder, path)
            self.assertEqual("STALE", reopened.uploads()[0]["indexStatus"])
            self.assertEqual([], reopened.search("quy tắc lũy thừa", [document_id]))
            self.assertEqual(contents, reopened.uploaded_pdf(document_id, 1))
            self.assertEqual("READY", reopened.reindex(document_id, 1)["indexStatus"])
            current = SeminarIndex(FIXTURES, self.encoder, path)
            self.assertEqual("READY", current.uploads()[0]["indexStatus"])
            self.assertEqual(2, current.search("quy tắc lũy thừa", [document_id])[0]["pageNumber"])

    def test_bad_stored_pdf_does_not_prevent_other_documents_loading(self):
        with TemporaryDirectory() as directory:
            path = Path(directory) / "uploads.db"
            index = SeminarIndex(FIXTURES, self.encoder, path)
            document_id = index.upload("copy.pdf", (FIXTURES / "derivatives.pdf").read_bytes())["documentId"]
            with closing(sqlite3.connect(path)) as connection:
                connection.execute("UPDATE upload_versions SET pdf = ? WHERE id = ?", (b"not a PDF", document_id))
                connection.commit()
            reopened = SeminarIndex(FIXTURES, self.encoder, path)
            self.assertEqual("FAILED", reopened.uploads()[0]["indexStatus"])
            self.assertEqual([], reopened.search("quy tắc lũy thừa", [document_id]))
            self.assertEqual(2, reopened.search("quy tắc lũy thừa", ["calculus-derivatives"])[0]["pageNumber"])

    def test_http_failure_exposes_failed_status_and_retry(self):
        with TemporaryDirectory() as directory:
            encoder = ControlledEncoder(self.encoder)
            index = SeminarIndex(FIXTURES, encoder, Path(directory) / "uploads.db")
            document_id = index.upload("copy.pdf", (FIXTURES / "derivatives.pdf").read_bytes())["documentId"]
            server = ThreadingHTTPServer(("127.0.0.1", 0), search_handler(index))
            thread = Thread(target=server.serve_forever, daemon=True)
            thread.start()
            base = f"http://127.0.0.1:{server.server_port}"
            endpoint = f"{base}/v1/documents/{document_id}/versions/1/index?workspaceId=demo-math"
            try:
                encoder.fail = True
                with self.assertRaises(HTTPError) as failure:
                    urlopen(Request(endpoint, method="POST"), timeout=10)
                self.assertEqual(503, failure.exception.code)
                with urlopen(base + "/v1/documents?workspaceId=demo-math", timeout=10) as response:
                    self.assertEqual("FAILED", json.load(response)[0]["indexStatus"])
                encoder.fail = False
                with urlopen(Request(endpoint, method="POST"), timeout=10) as response:
                    self.assertEqual("READY", json.load(response)["indexStatus"])
            finally:
                server.shutdown()
                thread.join()
                server.server_close()
