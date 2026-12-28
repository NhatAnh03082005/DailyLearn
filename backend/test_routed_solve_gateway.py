"""The synchronous F20 host must own and clean up its async provider loop."""

import asyncio
import unittest

from .gemini_config import parse_settings
from .gemini_gateway import GeminiGateway
from .gemini_types import Failure, GatewayError, GenerationRequest
from .routed_solve_gateway import RoutedSolveGateway
from .study_provider import GroqProvider, StudyProviderRouter


class RoutedSolveGatewayTest(unittest.TestCase):
    def test_missing_configuration_fails_closed_and_releases_the_loop(self):
        groq = GroqProvider("", free_confirmed=False)
        router = StudyProviderRouter(groq, GeminiGateway(parse_settings({})), fast_model="openai/gpt-oss-20b",
                                     reasoning_model="openai/gpt-oss-120b", fallback=False)
        gateway = RoutedSolveGateway(router)
        with gateway:
            self.assertFalse(gateway.configured)
            with self.assertRaises(GatewayError) as error:
                asyncio.run(gateway.generate(GenerationRequest(feature="F20", prompt="A study question")))
            self.assertEqual(error.exception.category, Failure.CONFIG)
        self.assertTrue(groq.client.is_closed)
        self.assertTrue(gateway.loop.is_closed())
