import json
import sqlite3
import unittest
from contextlib import closing
from concurrent.futures import ThreadPoolExecutor
from http.server import ThreadingHTTPServer
from io import BytesIO
from pathlib import Path
from tempfile import TemporaryDirectory
from threading import Thread
from urllib.error import HTTPError
from urllib.request import Request, urlopen

from pypdf import PdfWriter
from pypdf.errors import PdfReadError
from pypdf.generic import DecodedStreamObject, DictionaryObject, NameObject

from embeddings import MultilingualEncoder
from seminar_search import FIXTURES, SeminarIndex, VersionConflict, search_handler


def make_pdf(text):
    writer = PdfWriter()
    page = writer.add_blank_page(width=612, height=792)
    page[NameObject("/Resources")] = DictionaryObject({
        NameObject("/Font"): DictionaryObject({NameObject("/F1"): DictionaryObject({
            NameObject("/Type"): NameObject("/Font"), NameObject("/Subtype"): NameObject("/Type1"),
            NameObject("/BaseFont"): NameObject("/Helvetica"),
        })}),
    })
    stream = DecodedStreamObject()
    stream.set_data(f"BT /F1 16 Tf 30 730 Td ({text}) Tj ET".encode())
    page[NameObject("/Contents")] = stream
    output = BytesIO()
    writer.write(output)
    return output.getvalue()


class DocumentVersionsTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.encoder = MultilingualEncoder()

    def test_replacement_is_atomic_retryable_and_preserves_old_pdf(self):
        with TemporaryDirectory() as directory:
            path = Path(directory) / "uploads.db"
            index = SeminarIndex(FIXTURES, self.encoder, path)
            original = make_pdf("Catamaran sailing techniques.")
            second = make_pdf("Ultraviolet spectroscopy measures absorption.")
            competing = make_pdf("Volcanic eruption produces ash.")
            old = index.upload("original.pdf", original)
            document_id = old["documentId"]

            def replace(contents):
                try:
                    return index.replace(document_id, 1, "updated.pdf", contents)
                except VersionConflict:
                    return None

            with ThreadPoolExecutor(max_workers=2) as pool:
                outcomes = list(pool.map(replace, (second, competing)))
            self.assertEqual(1, sum(result is not None for result in outcomes))
            winner = second if outcomes[0] is not None else competing
            result = next(result for result in outcomes if result is not None)
            self.assertEqual((document_id, 2), (result["documentId"], result["documentVersion"]))
            self.assertEqual(result, index.replace(document_id, 1, "updated.pdf", winner))
            self.assertEqual(result, index.replace(document_id, 2, "updated.pdf", winner))
            self.assertEqual(original, index.uploaded_pdf(document_id, 1))
            self.assertEqual(winner, index.uploaded_pdf(document_id, 2))
            with self.assertRaises(VersionConflict):
                index.remove_index(document_id, 1)
            with self.assertRaises(VersionConflict):
                index.replace(document_id, 1, "stale.pdf", original)
            with self.assertRaises(PdfReadError):
                index.replace(document_id, 2, "broken.pdf", b"not a pdf")
            self.assertEqual(result, index.uploads()[0])

            reopened = SeminarIndex(FIXTURES, self.encoder, path)
            self.assertEqual(result, reopened.uploads()[0])
            self.assertEqual(original, reopened.uploaded_pdf(document_id, 1))
            self.assertEqual(winner, reopened.uploaded_pdf(document_id, 2))
            query = "Ultraviolet spectroscopy" if winner == second else "Volcanic eruption"
            self.assertEqual(2, reopened.search(query, [document_id])[0]["documentVersion"])
            copied = reopened.upload("original-again.pdf", original)
            self.assertNotEqual(document_id, copied["documentId"])
            self.assertEqual(original, reopened.uploaded_pdf(copied["documentId"], 1))
            self.assertEqual(copied, reopened.upload("original-again.pdf", original))
            reopened.replace(copied["documentId"], 1, "changed.pdf", competing)
            third_copy = reopened.upload("original-third-time.pdf", original)
            self.assertNotIn(third_copy["documentId"], (document_id, copied["documentId"]))
            self.assertEqual(original, reopened.uploaded_pdf(third_copy["documentId"], 1))

    def test_legacy_upload_and_removed_index_migrate(self):
        with TemporaryDirectory() as directory:
            path = Path(directory) / "uploads.db"
            contents = make_pdf("Previously uploaded material.")
            document_id = "upload-" + "a" * 64
            with closing(sqlite3.connect(path)) as connection:
                connection.execute("CREATE TABLE uploads (id TEXT PRIMARY KEY, name TEXT NOT NULL, pdf BLOB NOT NULL)")
                connection.execute("CREATE TABLE removed_indexes (id TEXT PRIMARY KEY)")
                connection.execute("INSERT INTO uploads VALUES (?, ?, ?)", (document_id, "legacy.pdf", contents))
                connection.execute("INSERT INTO removed_indexes VALUES (?)", (document_id,))
                connection.commit()
            migrated = SeminarIndex(FIXTURES, self.encoder, path)
            self.assertEqual("PENDING", migrated.uploads()[0]["indexStatus"])
            self.assertEqual([], migrated.search("Previously uploaded material", [document_id]))
            self.assertEqual(contents, migrated.uploaded_pdf(document_id, 1))
            self.assertEqual("READY", migrated.reindex(document_id, 1)["indexStatus"])
            self.assertEqual(1, migrated.search("Previously uploaded material", [document_id])[0]["documentVersion"])

    def test_http_version_conflicts_and_versioned_downloads(self):
        with TemporaryDirectory() as directory:
            index = SeminarIndex(FIXTURES, self.encoder, Path(directory) / "uploads.db")
            original = make_pdf("Original page content.")
            updated = make_pdf("Updated page content.")
            document_id = index.upload("original.pdf", original)["documentId"]
            server = ThreadingHTTPServer(("127.0.0.1", 0), search_handler(index))
            thread = Thread(target=server.serve_forever, daemon=True)
            thread.start()
            base = f"http://127.0.0.1:{server.server_port}/v1/documents/{document_id}/versions"
            try:
                request = Request(base + "/1?workspaceId=demo-math&fileName=updated.pdf",
                                  updated, {"Content-Type": "application/pdf"}, method="PUT")
                with urlopen(request, timeout=20) as response:
                    self.assertEqual(2, json.load(response)["documentVersion"])
                with urlopen(base + "/1/pdf?workspaceId=demo-math", timeout=10) as response:
                    self.assertEqual(original, response.read())
                with urlopen(base + "/1?workspaceId=demo-math", timeout=10) as response:
                    previous = json.load(response)
                    self.assertEqual((1, "original.pdf", "PENDING"),
                                     (previous["documentVersion"], previous["fileName"], previous["indexStatus"]))
                with urlopen(base + "/2?workspaceId=demo-math", timeout=10) as response:
                    self.assertEqual(2, json.load(response)["documentVersion"])
                with self.assertRaises(HTTPError) as conflict:
                    urlopen(Request(base + "/1/index?workspaceId=demo-math", method="DELETE"), timeout=10)
                self.assertEqual(409, conflict.exception.code)
                self.assertEqual("CONFLICT", json.load(conflict.exception)["error"]["code"])
                with self.assertRaises(HTTPError) as denied:
                    urlopen(Request(base + "/2?workspaceId=other&fileName=wrong.pdf", original,
                                    {"Content-Type": "application/pdf"}, method="PUT"), timeout=10)
                self.assertEqual(403, denied.exception.code)
            finally:
                server.shutdown()
                thread.join()
                server.server_close()
