"""Acceptance rules for quiz output and durable request identity."""

from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

from .quiz_ledger import QuizLedger
from .quiz_service import REQUEST, build_quiz
from .solve_service import SolveError


class QuizTests(unittest.TestCase):
    def test_generated_option_and_citation_are_linked_to_authorized_data(self):
        source = {"documentId": "derivatives", "documentVersion": 2, "pageNumber": 1,
                  "chunkId": "rule", "excerpt": "d/dx(x^2) = 2x."}
        body = {"sourceType": "DOCUMENT", "requestId": "request", "questionCount": 1}
        item = {"prompt": "What is the derivative of x²?", "options": ["2x", "x", "x²", "2"], "correctIndex": 0,
                "explanation": "Apply the power rule.", "sourceIds": ["rule"]}
        result = build_quiz(body, {"questions": [item]}, {"rule": source})
        question, = result["questions"]
        self.assertEqual(question["correctOptionId"], question["options"][0]["optionId"])
        self.assertEqual(question["sources"], [source])
        for change in ({"correctIndex": 4}, {"options": ["2x", " 2X", "x²", "2"]}, {"options": ["2x", "x"]},
                       {"sourceIds": ["invented"]},
                       {"sourceIds": []}, {"explanation": "  "}):
            with self.assertRaises(SolveError):
                build_quiz(body, {"questions": [{**item, **change}]}, {"rule": source})

    def test_request_count_boundaries(self):
        body = {"requestId": "request", "workspaceId": "workspace", "sourceType": "TOPIC",
                "topic": "Calculus", "language": "en"}
        for count in (1, 10):
            self.assertTrue(REQUEST.is_valid({**body, "questionCount": count}))
        for count in (0, 11):
            self.assertFalse(REQUEST.is_valid({**body, "questionCount": count}))

    def test_idempotency_reopens_existing_result_and_prevents_duplicate_admission(self):
        with TemporaryDirectory() as directory:
            file = Path(directory) / "quiz.sqlite3"
            ledger = QuizLedger(file, 30)
            key = ("owner", "workspace", "request")
            lease, cached, admitted = ledger.claim(key, "digest")
            self.assertIsNone(cached)
            self.assertFalse(admitted)
            with ThreadPoolExecutor() as pool, self.assertRaisesRegex(SolveError, "UNAVAILABLE"):
                pool.submit(ledger.claim, key, "digest").result()
            reservations = []

            def reserve(uid, workspace):
                reservations.append((uid, workspace))
                return True

            ledger.admit(key, lease, reserve)
            ledger.release(key, lease)
            reopened = QuizLedger(file, 30)
            lease, _, admitted = reopened.claim(key, "digest")
            self.assertTrue(admitted)
            reopened.save(key, lease, {"quizId": "fixed"})
            reopened.release(key, lease)
            self.assertEqual(reopened.claim(key, "digest"), (None, {"quizId": "fixed"}, True))
            self.assertEqual(reservations, [("owner", "workspace")])
            with self.assertRaisesRegex(SolveError, "CONFLICT"):
                reopened.claim(key, "modified")
            self.assertFalse(reopened.claim(("another", "workspace", "request"), "digest")[2])
