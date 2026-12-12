import unittest
import json
from http.server import ThreadingHTTPServer
from io import BytesIO
from pathlib import Path
from tempfile import TemporaryDirectory
from threading import Thread
from urllib.error import HTTPError
from urllib.request import Request, urlopen

from pypdf import PdfWriter
from pypdf.generic import DecodedStreamObject, DictionaryObject, NameObject

from embeddings import MultilingualEncoder
from seminar_search import FIXTURES, SeminarIndex, search_handler


class SemanticSearchTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        directory = TemporaryDirectory()
        cls.addClassCleanup(directory.cleanup)
        cls.database = Path(directory.name) / "uploads.sqlite3"
        cls.encoder = MultilingualEncoder()
        cls.index = SeminarIndex(FIXTURES, cls.encoder, cls.database)
        cls.sample_ids = ["calculus-derivatives"]

    def test_exact_and_paraphrased_power_rule_cite_the_same_pdf_line(self):
        excerpt = "Quy tắc lũy thừa: d/dx(x^n) = n*x^(n-1)."
        expected = {
            "documentId": "calculus-derivatives",
            "documentVersion": 1,
            "pageNumber": 2,
            "chunkId": "calculus-derivatives-v1-p2-l3",
            "excerpt": excerpt,
        }
        queries = (
            "quy tắc lũy thừa",
            "Cách lấy đạo hàm của biểu thức có số mũ?",
            "power rule for differentiation",
        )
        for query in queries:
            with self.subTest(query=query):
                self.assertEqual(self.index.search(query, self.sample_ids)[0], expected)

    def test_paraphrased_tangent_query_cites_the_source_term(self):
        query = "Tìm độ dốc đường cong tại một điểm"
        citation = self.index.search(query, self.sample_ids)[0]
        self.assertEqual(citation["pageNumber"], 1)
        self.assertIn("hệ số góc của tiếp tuyến", citation["excerpt"])

    def test_unrelated_and_punctuation_only_queries_are_empty(self):
        for query in ("sinh học phân tử", "phản ứng quang hợp của cây", "weather forecast", "?!"):
            with self.subTest(query=query):
                self.assertEqual(self.index.search(query, self.sample_ids), [])

    def test_uploaded_pdf_becomes_searchable_and_retains_its_source_after_restart(self):
        writer = PdfWriter()
        writer.add_blank_page(width=612, height=792)
        page = writer.add_blank_page(width=612, height=792)
        font = DictionaryObject({
            NameObject("/Type"): NameObject("/Font"),
            NameObject("/Subtype"): NameObject("/Type1"),
            NameObject("/BaseFont"): NameObject("/Helvetica"),
        })
        page[NameObject("/Resources")] = DictionaryObject({
            NameObject("/Font"): DictionaryObject({NameObject("/F1"): font}),
        })
        stream = DecodedStreamObject()
        excerpt = "A solar eclipse occurs when the Moon passes between Earth and the Sun."
        stream.set_data(f"BT /F1 16 Tf 30 730 Td ({excerpt}) Tj ET".encode())
        page[NameObject("/Contents")] = stream
        output = BytesIO()
        writer.write(output)
        contents = output.getvalue()

        upload = self.index.upload("astronomy.pdf", contents)
        document_id = upload["documentId"]
        self.assertEqual(upload["indexStatus"], "READY")
        self.assertEqual(upload["pageCount"], 2)
        self.assertEqual(self.index.upload("retry.pdf", contents), upload)
        self.assertEqual(self.index.uploads(), [upload])

        restarted = SeminarIndex(FIXTURES, self.encoder, self.database)
        self.assertEqual(restarted.uploads(), [upload])
        self.assertEqual(restarted.uploaded_pdf(document_id), contents)
        query = "Why does the Moon block sunlight during the day?"
        citation = restarted.search(query, self.sample_ids + [document_id])[0]
        self.assertEqual((citation["documentId"], citation["documentVersion"], citation["pageNumber"]),
                         (document_id, 1, 2))
        self.assertEqual(citation["excerpt"], excerpt)
        self.assertEqual(restarted.remove_index(document_id)["indexStatus"], "PENDING")
        self.assertEqual(restarted.search(query, [document_id]), [])
        self.assertEqual(restarted.uploaded_pdf(document_id), contents)
        removed = SeminarIndex(FIXTURES, self.encoder, self.database)
        self.assertEqual(removed.search(query, [document_id]), [])
        self.assertEqual(removed.uploads()[0]["indexStatus"], "PENDING")
        self.assertEqual(removed.reindex(document_id)["indexStatus"], "READY")
        self.assertEqual(removed.search(query, [document_id])[0]["excerpt"], excerpt)
        self.assertEqual(SeminarIndex(FIXTURES, self.encoder, self.database).uploads()[0]["indexStatus"], "READY")

        server = ThreadingHTTPServer(("127.0.0.1", 0), search_handler(removed))
        thread = Thread(target=server.serve_forever, daemon=True)
        thread.start()
        path = f"http://127.0.0.1:{server.server_port}/v1/documents/{document_id}/versions/1/index"
        try:
            for method, status in (("DELETE", "PENDING"), ("POST", "READY")):
                request = Request(path + "?workspaceId=demo-math", method=method)
                with urlopen(request, timeout=10) as response:
                    self.assertEqual(json.load(response)["indexStatus"], status)
            with self.assertRaises(HTTPError) as forbidden:
                urlopen(Request(path + "?workspaceId=other", method="DELETE"), timeout=10)
            self.assertEqual(forbidden.exception.code, 403)
            self.assertEqual(removed.search(query, [document_id])[0]["excerpt"], excerpt)
        finally:
            server.shutdown()
            thread.join()
            server.server_close()
