import unittest

from embeddings import MultilingualEncoder
from seminar_search import FIXTURES, SeminarIndex


class SemanticSearchTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.index = SeminarIndex(FIXTURES, MultilingualEncoder())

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
                self.assertEqual(self.index.search(query)[0], expected)

    def test_paraphrased_tangent_query_cites_the_source_term(self):
        query = "Tìm độ dốc đường cong tại một điểm"
        citation = self.index.search(query)[0]
        self.assertEqual(citation["pageNumber"], 1)
        self.assertIn("hệ số góc của tiếp tuyến", citation["excerpt"])

    def test_unrelated_and_punctuation_only_queries_are_empty(self):
        for query in ("sinh học phân tử", "phản ứng quang hợp của cây", "weather forecast", "?!"):
            with self.subTest(query=query):
                self.assertEqual(self.index.search(query), [])
