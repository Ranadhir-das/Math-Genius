"""Tests for health endpoint, request size limits, secret redaction, and production safety."""

import logging

from django.core.cache import cache
from django.test import TestCase, override_settings
from rest_framework.test import APIClient

from ai_service.base import AIProviderAdapter, AIProviderRequest, AIProviderResponse
from ai_service.registry import set_provider_override
from core.logging_filters import SecretRedactionFilter, redact_secrets
from core.validators import validate_candidate_expression


class _StaticAdapter(AIProviderAdapter):
    provider_name = "gemini"
    model_name = "gemini-4-hydrogen"

    def __init__(self, configured: bool = True):
        self._configured = configured

    def is_configured(self) -> bool:
        return self._configured

    def generate_structured(self, request: AIProviderRequest) -> AIProviderResponse:
        return AIProviderResponse(data={}, provider_name=self.provider_name, model_name=self.model_name)


class HealthAndSecurityTests(TestCase):
    def setUp(self) -> None:
        cache.clear()
        self.client = APIClient()

    def tearDown(self) -> None:
        set_provider_override(None)

    def test_health_endpoint_reports_unconfigured_and_never_exposes_secrets(self) -> None:
        set_provider_override(_StaticAdapter(configured=False))
        res = self.client.get("/api/v1/health/")
        self.assertEqual(res.status_code, 200)
        body = res.json()
        self.assertEqual(body["status"], "ok")
        self.assertEqual(body["api_version"], "v1")
        self.assertEqual(body["ai_provider"], "gemini")
        self.assertFalse(body["ai_configured"])
        self.assertIn("X-Request-ID", res)
        serialized = str(body).lower()
        self.assertNotIn("secret", serialized)
        self.assertNotIn("api_key", serialized)

    @override_settings(AI_MAX_REQUEST_BODY_BYTES=256)
    def test_oversized_request_body_rejected_with_413(self) -> None:
        oversized = {"question": "A" * 500}
        res = self.client.post("/api/v1/ai/understand-question/", oversized, format="json")
        self.assertEqual(res.status_code, 413)
        body = res.json()
        self.assertEqual(body["error_code"], "PAYLOAD_TOO_LARGE")
        self.assertIn("request_id", body)

    def test_secret_redaction_filter_scrubs_provider_keys(self) -> None:
        fake_gemini = "AIzaSyTestFakeKey1234567890abcdef"
        fake_openai = "sk-proj-TestFakeKey1234567890abcdef"
        msg = f"Failed with key={fake_gemini} Authorization: Bearer {fake_openai}"
        redacted = redact_secrets(msg)
        self.assertNotIn(fake_gemini, redacted)
        self.assertNotIn(fake_openai, redacted)
        self.assertIn("[REDACTED]", redacted)

        record = logging.LogRecord(
            name="test",
            level=logging.ERROR,
            pathname=__file__,
            lineno=1,
            msg="Header x-goog-api-key=%s",
            args=(fake_gemini,),
            exc_info=None,
        )
        self.assertTrue(SecretRedactionFilter().filter(record))
        self.assertNotIn(fake_gemini, record.getMessage())

    def test_expression_validator_distinguishes_supported_vs_unsupported_and_unsafe(self) -> None:
        ok = validate_candidate_expression("15% increase of 200")
        self.assertTrue(ok.is_structurally_valid)
        self.assertTrue(ok.local_verification_possible)

        linear = validate_candidate_expression("3x + 7 = 22")
        self.assertTrue(linear.is_structurally_valid)
        self.assertTrue(linear.local_verification_possible)

        trig = validate_candidate_expression("sin(x) = 0.5")
        self.assertTrue(trig.is_structurally_valid)
        self.assertFalse(trig.local_verification_possible)
        self.assertIsNotNone(trig.unsupported_reason)

        multivar = validate_candidate_expression("x + y = 10")
        self.assertTrue(multivar.is_structurally_valid)
        self.assertFalse(multivar.local_verification_possible)

        unbalanced = validate_candidate_expression("(2 + 3 * 4")
        self.assertFalse(unbalanced.is_structurally_valid)
        self.assertFalse(unbalanced.local_verification_possible)

        unsafe = validate_candidate_expression("__import__('os').system('rm')")
        self.assertFalse(unsafe.is_structurally_valid)
        self.assertFalse(unsafe.local_verification_possible)
