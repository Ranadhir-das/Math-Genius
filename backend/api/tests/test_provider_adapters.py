"""Unit tests for Gemini and OpenAI-compatible provider adapters with mocked SDK/HTTP."""

from types import SimpleNamespace
from unittest.mock import MagicMock, patch

from django.test import TestCase, override_settings
import httpx

from ai_service.base import (
    AIProviderRequest,
    ProviderMalformedOutputError,
    ProviderNotConfiguredError,
    ProviderTimeoutError,
)
from ai_service.gemini_adapter import GeminiProviderAdapter
from ai_service.openai_compatible_adapter import OpenAICompatibleProviderAdapter
from ai_service.registry import estimate_cost_usd, get_ai_provider, set_provider_override
from ai_service.schemas import EXPLAIN_SOLUTION_SCHEMA


class ProviderAdapterTests(TestCase):
    def tearDown(self) -> None:
        set_provider_override(None)

    def _sample_request(self) -> AIProviderRequest:
        return AIProviderRequest(
            task_name="explain_math_solution",
            system_instruction="Be concise.",
            user_prompt="Explain 2+2=4",
            json_schema=EXPLAIN_SOLUTION_SCHEMA,
            timeout_seconds=10.0,
        )

    def test_gemini_adapter_requires_key_and_passes_store_false_with_schema(self) -> None:
        unconfigured = GeminiProviderAdapter(api_key="")
        self.assertFalse(unconfigured.is_configured())
        with self.assertRaises(ProviderNotConfiguredError):
            unconfigured.generate_structured(self._sample_request())

        mock_interaction = SimpleNamespace(
            output_text='{"title":"Sum","explanation":"Add 2 and 2.","key_takeaway":"Addition combines counts.","follow_up_hint":null,"worked_example":null}',
            usage=SimpleNamespace(total_input_tokens=100, total_output_tokens=50),
        )
        mock_client = MagicMock()
        mock_client.interactions.create.return_value = mock_interaction

        with patch("google.genai.Client", return_value=mock_client):
            adapter = GeminiProviderAdapter(
                api_key="AIzaSyFakeUnitTestKeyNotReal123456",
                model_name="gemini-4-hydrogen",
                store_interactions=False,
            )
            resp = adapter.generate_structured(self._sample_request())

        self.assertEqual(resp.provider_name, "gemini")
        self.assertEqual(resp.input_tokens, 100)
        self.assertEqual(resp.output_tokens, 50)
        self.assertEqual(resp.data["title"], "Sum")
        call_kwargs = mock_client.interactions.create.call_args.kwargs
        self.assertFalse(call_kwargs["store"])
        self.assertEqual(call_kwargs["response_format"]["mime_type"], "application/json")

    def test_gemini_adapter_handles_malformed_json_and_timeout(self) -> None:
        mock_client = MagicMock()
        mock_client.interactions.create.return_value = SimpleNamespace(output_text="not-json", usage=None)
        with patch("google.genai.Client", return_value=mock_client):
            adapter = GeminiProviderAdapter(api_key="AIzaSyFakeUnitTestKeyNotReal123456")
            with self.assertRaises(ProviderMalformedOutputError):
                adapter.generate_structured(self._sample_request())

        mock_client.interactions.create.side_effect = TimeoutError("deadline exceeded")
        with patch("google.genai.Client", return_value=mock_client):
            adapter = GeminiProviderAdapter(api_key="AIzaSyFakeUnitTestKeyNotReal123456")
            with self.assertRaises(ProviderTimeoutError):
                adapter.generate_structured(self._sample_request())

    def test_openai_compatible_adapter_works_and_switches_via_settings(self) -> None:
        fake_response = MagicMock()
        fake_response.status_code = 200
        fake_response.json.return_value = {
            "choices": [
                {
                    "message": {
                        "content": '{"title":"T","explanation":"E","key_takeaway":"K","follow_up_hint":null,"worked_example":null}'
                    }
                }
            ],
            "usage": {"prompt_tokens": 80, "completion_tokens": 40},
        }
        mock_http_client = MagicMock()
        mock_http_client.__enter__.return_value.post.return_value = fake_response

        with patch("httpx.Client", return_value=mock_http_client):
            adapter = OpenAICompatibleProviderAdapter(
                api_key="sk-fake-test-key-123456",
                model_name="gpt-4o-mini",
            )
            resp = adapter.generate_structured(self._sample_request())
        self.assertEqual(resp.provider_name, "openai")
        self.assertEqual(resp.input_tokens, 80)

        # Timeout test
        mock_http_client.__enter__.return_value.post.side_effect = httpx.TimeoutException("timeout")
        with patch("httpx.Client", return_value=mock_http_client):
            with self.assertRaises(ProviderTimeoutError):
                adapter.generate_structured(self._sample_request())

        with override_settings(AI_PROVIDER="openai", OPENAI_API_KEY="sk-fake-test-key-123456"):
            resolved = get_ai_provider()
            self.assertIsInstance(resolved, OpenAICompatibleProviderAdapter)

        self.assertGreater(float(estimate_cost_usd("gemini-4-hydrogen", 300, 200)), 0.0)
