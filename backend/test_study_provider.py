"""Pure routing, error, and citation policies."""

import unittest

from .gemini_types import Failure, GatewayError
from .groq_provider import guard_chunk, retry_seconds, status_failure
from .study_provider import FALLBACK_CAUSES, provider_plan
from .study_rag_service import CitationMarkers, INSUFFICIENT_EVIDENCE


class StudyProviderTest(unittest.TestCase):
    def test_provider_plan_by_capability(self):
        self.assertEqual(provider_plan("qa", False, False, "fast", "reason"), (("groq", "fast"),))
        self.assertEqual(provider_plan("solve", False, True, "fast", "reason"),
                         (("groq", "reason"), ("gemini", None)))
        self.assertEqual(provider_plan("qa", True, True, "fast", "reason"), (("gemini", None),))
        self.assertEqual(provider_plan("quiz", False, False, "fast", "reason"), (("gemini", None),))

    def test_auth_quota_and_safety_are_terminal(self):
        self.assertEqual(status_failure(429), Failure.QUOTA)
        self.assertEqual(status_failure(401), Failure.AUTH)
        self.assertEqual(status_failure(503), Failure.TRANSIENT)
        self.assertTrue({Failure.QUOTA, Failure.AUTH, Failure.SAFETY}.isdisjoint(FALLBACK_CAUSES))
        self.assertEqual(retry_seconds("2.5"), 2.5)
        self.assertIsNone(retry_seconds("NaN"))

    def test_partial_credential_is_withheld_and_detected_across_chunks(self):
        safe, pending = guard_chunk("Response test-key", "test-key-1234")
        self.assertEqual((safe, pending), ("Response ", "test-key"))
        with self.assertRaises(GatewayError):
            guard_chunk(pending + "-1234", "test-key-1234")

    def test_only_server_citations_are_used_across_stream_chunks(self):
        source = {"pageNumber": 2}
        markers = CitationMarkers({"S1": source})
        self.assertEqual(markers.feed("See [S"), "See ")
        self.assertEqual(markers.feed("1], not [S99]."), "[S1], not .")
        self.assertEqual(markers.used, {"S1": source})
        self.assertEqual(markers.feed(" [x]"), " [x]")

    def test_grouped_citations_keep_only_authorized_labels(self):
        first, second = {"pageNumber": 1}, {"pageNumber": 2}
        markers = CitationMarkers({"S1": first, "S2": second})
        self.assertEqual(markers.feed("Summary [S1, "), "Summary ")
        self.assertEqual(markers.feed("S2; S99]."), "[S1][S2].")
        self.assertEqual(markers.used, {"S1": first, "S2": second})

    def test_answer_without_grounding_can_only_finish_as_explicit_insufficient_evidence(self):
        markers = CitationMarkers({"S1": {"pageNumber": 2}})
        self.assertFalse(markers.verified_result("qa", "en", "The derivative is 2x."))
        self.assertTrue(markers.verified_result("qa", "en", INSUFFICIENT_EVIDENCE["en"]))
        self.assertFalse(markers.verified_result("summarize", "en", INSUFFICIENT_EVIDENCE["en"]))
        markers.feed("The derivative is 2x. [S99]")
        self.assertFalse(markers.verified_result("qa", "en", "The derivative is 2x."))
        markers.feed("[S1]")
        self.assertTrue(markers.verified_result("qa", "en", "The derivative is 2x. [S1]"))
