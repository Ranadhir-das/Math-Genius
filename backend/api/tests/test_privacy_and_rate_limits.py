"""Tests proving rate limiting enforcement and zero retention of student question text."""

from unittest.mock import patch

from django.core.cache import cache
from django.test import TestCase
from rest_framework.test import APIClient

from ai_service.base import AIProviderAdapter, AIProviderRequest, AIProviderResponse
from ai_service.registry import set_provider_override
from core.models import UsageMetric
from core.throttling import AIBurstRateThrottle


class _DummyOkAdapter(AIProviderAdapter):
    provider_name = "gemini"
    model_name = "gemini-3.5-flash-lite"

    def is_configured(self) -> bool:
        return True

    def generate_structured(self, request: AIProviderRequest) -> AIProviderResponse:
        return AIProviderResponse(
            data={
                "recognized_question": "What is 10% of 50?",
                "mathematical_intent": "percentage",
                "structured_expression": "10% of 50",
                "variables": [],
                "given_values": [{"name": "rate", "value": "10%"}],
                "required_output": "Numeric result",
                "ambiguities": [],
                "proposed_solution_strategy": "Multiply 0.10 by 50.",
                "explanation": "10% means one tenth.",
                "confidence": 0.95,
                "requires_human_confirmation": False,
            },
            provider_name=self.provider_name,
            model_name=self.model_name,
            input_tokens=120,
            output_tokens=90,
            latency_ms=210,
        )


class PrivacyAndRateLimitTests(TestCase):
    def setUp(self) -> None:
        cache.clear()
        self.client = APIClient()
        set_provider_override(_DummyOkAdapter())

    def tearDown(self) -> None:
        set_provider_override(None)
        cache.clear()

    def test_no_student_question_or_pii_persisted_in_database(self) -> None:
        unique_secret_phrase = "PrivateStudentNameAliceUniqueMarker987654"
        res = self.client.post(
            "/api/v1/ai/understand-question/",
            {"question": f"{unique_secret_phrase}: What is 10% of 50?"},
            format="json",
        )
        self.assertEqual(res.status_code, 200)
        self.assertEqual(UsageMetric.objects.count(), 1)
        metric = UsageMetric.objects.first()
        assert metric is not None
        self.assertEqual(metric.endpoint, "understand-question")
        self.assertEqual(metric.status_code, 200)
        self.assertEqual(metric.input_tokens, 120)
        self.assertEqual(metric.output_tokens, 90)
        # Verify the UsageMetric schema has no question/prompt/ip fields and stores zero student text
        all_field_values = " ".join(
            str(getattr(metric, f.name)) for f in UsageMetric._meta.fields
        )
        self.assertNotIn(unique_secret_phrase, all_field_values)
        self.assertNotIn("10% of 50", all_field_values)

    def test_burst_rate_limiting_returns_429_rate_limited(self) -> None:
        with patch.object(AIBurstRateThrottle, "get_rate", return_value="2/min"):
            r1 = self.client.post("/api/v1/ai/understand-question/", {"question": "What is 1+1?"}, format="json")
            r2 = self.client.post("/api/v1/ai/understand-question/", {"question": "What is 2+2?"}, format="json")
            r3 = self.client.post("/api/v1/ai/understand-question/", {"question": "What is 3+3?"}, format="json")
            self.assertEqual(r1.status_code, 200)
            self.assertEqual(r2.status_code, 200)
            self.assertEqual(r3.status_code, 429)
            self.assertEqual(r3.json()["error_code"], "RATE_LIMITED")
            # Health endpoint remains unthrottled for uptime monitoring
            h = self.client.get("/api/v1/health/")
            self.assertEqual(h.status_code, 200)
