"""Tests for all 4 AI REST endpoints: valid payloads, invalid inputs, errors, and validation."""

from django.core.cache import cache
from django.test import TestCase
from rest_framework.test import APIClient

from ai_service.base import (
    AIProviderAdapter,
    AIProviderRequest,
    AIProviderResponse,
    ProviderMalformedOutputError,
    ProviderNotConfiguredError,
    ProviderTimeoutError,
    ProviderUnavailableError,
)
from ai_service.registry import set_provider_override


class _MockAdapter(AIProviderAdapter):
    provider_name = "gemini"
    model_name = "gemini-4-hydrogen"

    def __init__(self, payload=None, exc: Exception | None = None):
        self._payload = payload
        self._exc = exc
        self.last_request: AIProviderRequest | None = None

    def is_configured(self) -> bool:
        return True

    def generate_structured(self, request: AIProviderRequest) -> AIProviderResponse:
        self.last_request = request
        if self._exc:
            raise self._exc
        return AIProviderResponse(
            data=self._payload,
            provider_name=self.provider_name,
            model_name=self.model_name,
            input_tokens=220,
            output_tokens=140,
            latency_ms=412,
        )


class EndpointsAndValidationTests(TestCase):
    def setUp(self) -> None:
        cache.clear()
        self.client = APIClient()

    def tearDown(self) -> None:
        set_provider_override(None)

    def test_understand_question_valid_supported_percentage(self) -> None:
        set_provider_override(
            _MockAdapter(
                payload={
                    "recognized_question": "What is 20 percent of 500?",
                    "mathematical_intent": "percentage_calculation",
                    "structured_expression": "20% of 500",
                    "variables": [],
                    "given_values": [
                        {"name": "percentage", "value": "20%"},
                        {"name": "base_value", "value": "500"},
                    ],
                    "required_output": "Numeric percentage amount",
                    "ambiguities": [],
                    "proposed_solution_strategy": "Convert 20% to 0.20 and multiply by 500.",
                    "explanation": "Finding 20% of 500 means taking twenty hundredths of 500.",
                    "confidence": 0.96,
                    "requires_human_confirmation": False,
                }
            )
        )
        res = self.client.post(
            "/api/v1/ai/understand-question/",
            {"question": "What is 20 percent of 500?"},
            format="json",
        )
        self.assertEqual(res.status_code, 200)
        body = res.json()
        self.assertEqual(body["structured_expression"], "20% of 500")
        self.assertTrue(body["local_verification_possible"])
        self.assertFalse(body["requires_human_confirmation"])
        self.assertEqual(body["provider_tag"], "gemini:gemini-4-hydrogen")
        self.assertEqual(body["estimated_cost_usd"], "0.001380")

    def test_word_problem_shopkeeper_price_increase(self) -> None:
        set_provider_override(
            _MockAdapter(
                payload={
                    "recognized_question": "A shopkeeper increases the price of an item by 15%. Its original price was 200. What is the new price?",
                    "mathematical_intent": "percentage_increase",
                    "given_values": [
                        {"name": "original_price", "value": "200"},
                        {"name": "increase_rate", "value": "15%"},
                    ],
                    "unknown_variables": ["new_price"],
                    "formulated_expression": "15% increase of 200",
                    "step_plan": [
                        "Find 15% of the original price 200.",
                        "Add the increase to 200 to obtain the new price.",
                    ],
                    "explanation": "A 15% increase adds 15% of 200 onto the starting price of 200.",
                    "ambiguities": [],
                    "confidence": 0.94,
                    "requires_human_confirmation": False,
                }
            )
        )
        res = self.client.post(
            "/api/v1/ai/word-problem/",
            {
                "problem_text": "A shopkeeper increases the price of an item by 15%. Its original price was 200. What is the new price?"
            },
            format="json",
        )
        self.assertEqual(res.status_code, 200)
        body = res.json()
        self.assertEqual(body["formulated_expression"], "15% increase of 200")
        self.assertTrue(body["local_verification_possible"])
        self.assertEqual(len(body["given_values"]), 2)

    def test_word_problem_unsupported_operation_marks_local_verification_false(self) -> None:
        set_provider_override(
            _MockAdapter(
                payload={
                    "recognized_question": "Find the derivative of sin(x) + x^3.",
                    "mathematical_intent": "calculus_derivative",
                    "given_values": [],
                    "unknown_variables": ["x"],
                    "formulated_expression": "derivative(sin(x) + x^3)",
                    "step_plan": ["Apply derivative rules term-by-term."],
                    "explanation": "This calculus question is outside the offline arithmetic/algebra solver.",
                    "ambiguities": [],
                    "confidence": 0.91,
                    "requires_human_confirmation": False,
                }
            )
        )
        res = self.client.post(
            "/api/v1/ai/word-problem/",
            {"problem_text": "Find the derivative of sin(x) + x^3 with respect to x."},
            format="json",
        )
        self.assertEqual(res.status_code, 200)
        body = res.json()
        self.assertFalse(body["local_verification_possible"])
        self.assertTrue(body["requires_human_confirmation"])
        self.assertIsNotNone(body["unsupported_reason"])

    def test_explain_solution_preserves_deterministic_authority_and_hint_mode(self) -> None:
        adapter = _MockAdapter(
            payload={
                "title": "Why subtract 7 from both sides?",
                "explanation": "Subtracting 7 from both sides removes the +7 next to 3x while keeping the equation balanced.",
                "key_takeaway": "Perform the same inverse operation on both sides to isolate the variable.",
                "follow_up_hint": "Next, divide both sides by 3.",
                "worked_example": None,
            }
        )
        set_provider_override(adapter)

        res = self.client.post(
            "/api/v1/ai/explain-solution/",
            {
                "question": "3x + 7 = 22",
                "normalized_expression": "3*x+7=22",
                "final_answer": "x = 5",
                "verification_status": "VERIFIED",
                "steps": [
                    {
                        "step_number": 2,
                        "title": "Isolate variable term",
                        "expression": "3x = 22 - 7",
                        "explanation": "Subtract 7 from both sides.",
                    }
                ],
                "request_type": "EXPLAIN_STEP",
                "target_step_number": 2,
            },
            format="json",
        )
        self.assertEqual(res.status_code, 200)
        body = res.json()
        self.assertTrue(body["deterministic_authority_preserved"])
        self.assertIn("independently verified", body["verification_disclaimer"].lower())

        # EXPLAIN_MISTAKE without student_attempt fails validation cleanly
        bad = self.client.post(
            "/api/v1/ai/explain-solution/",
            {
                "question": "3x + 7 = 22",
                "request_type": "EXPLAIN_MISTAKE",
            },
            format="json",
        )
        self.assertEqual(bad.status_code, 400)
        self.assertEqual(bad.json()["error_code"], "INVALID_REQUEST")

    def test_interpret_ocr_requires_human_confirmation_and_rejects_image_uploads(self) -> None:
        set_provider_override(
            _MockAdapter(
                payload={
                    "interpreted_question": "Solve x^2 - 5x + 6 = 0",
                    "mathematical_intent": "quadratic_equation",
                    "proposed_expression": "x^2 - 5x + 6 = 0",
                    "alternatives": ["x*2 - 5x + 6 = 0"],
                    "detected_ambiguities": ["OCR read superscript '²' as inline '2'."],
                    "explanation": "The 'x2' at the start of a trinomial with -5x + 6 is likely x^2.",
                    "confidence": 0.87,
                }
            )
        )
        res = self.client.post(
            "/api/v1/ai/interpret-ocr/",
            {
                "recognized_text": "x2 - 5x + 6 = 0",
                "ocr_warnings": ["LOW_CONFIDENCE"],
            },
            format="json",
        )
        self.assertEqual(res.status_code, 200)
        body = res.json()
        self.assertTrue(body["requires_human_confirmation"])
        self.assertEqual(body["proposed_expression"], "x^2 - 5x + 6 = 0")
        self.assertTrue(body["local_verification_possible"])

        # Reject inline base64 images to enforce text-only OCR policy
        img_res = self.client.post(
            "/api/v1/ai/interpret-ocr/",
            {"recognized_text": "data:image/png;base64,iVBORw0KGgo="},
            format="json",
        )
        self.assertEqual(img_res.status_code, 400)

    def test_provider_timeout_failure_malformed_and_not_configured_errors(self) -> None:
        cases = [
            (ProviderTimeoutError("timed out"), 504, "AI_PROVIDER_TIMEOUT"),
            (ProviderUnavailableError("upstream down"), 502, "AI_PROVIDER_UNAVAILABLE"),
            (ProviderMalformedOutputError("bad json"), 502, "AI_MALFORMED_OUTPUT"),
            (ProviderNotConfiguredError("no key"), 503, "AI_PROVIDER_NOT_CONFIGURED"),
        ]
        for exc, expected_status, expected_code in cases:
            set_provider_override(_MockAdapter(exc=exc))
            res = self.client.post(
                "/api/v1/ai/understand-question/",
                {"question": "What is 10% of 80?"},
                format="json",
            )
            self.assertEqual(res.status_code, expected_status)
            self.assertEqual(res.json()["error_code"], expected_code)

    def test_malformed_model_output_missing_required_keys_returns_502(self) -> None:
        set_provider_override(_MockAdapter(payload={"recognized_question": "partial only"}))
        res = self.client.post(
            "/api/v1/ai/understand-question/",
            {"question": "What is 10% of 80?"},
            format="json",
        )
        self.assertEqual(res.status_code, 502)
        self.assertEqual(res.json()["error_code"], "AI_MALFORMED_OUTPUT")

    def test_invalid_request_empty_question_returns_400(self) -> None:
        res = self.client.post(
            "/api/v1/ai/understand-question/",
            {"question": "   "},
            format="json",
        )
        self.assertEqual(res.status_code, 400)
        self.assertEqual(res.json()["error_code"], "INVALID_REQUEST")
