"""Services for natural-language understanding, word problems, and OCR text interpretation."""

from decimal import Decimal
from typing import Any

from django.conf import settings

from ai_service.base import AIProviderAdapter, AIProviderRequest
from ai_service.registry import estimate_cost_usd, get_ai_provider
from ai_service.schemas import (
    INTERPRET_OCR_SCHEMA,
    UNDERSTAND_QUESTION_SCHEMA,
    WORD_PROBLEM_SCHEMA,
    clamp_confidence,
    sanitize_given_values,
    sanitize_string_list,
    validate_required_fields,
)
from core.validators import validate_candidate_expression
from question_parser.prompts import (
    INTERPRET_OCR_SYSTEM_PROMPT,
    UNDERSTAND_QUESTION_SYSTEM_PROMPT,
    WORD_PROBLEM_SYSTEM_PROMPT,
)


def _provider_tag(provider: str, model: str) -> str:
    return f"{provider}:{model}" if model else provider


class QuestionUnderstandingService:
    """Translates natural-language math questions into structured, validated representations."""

    def __init__(self, provider: AIProviderAdapter | None = None) -> None:
        self._provider = provider

    def understand(
        self,
        *,
        request_id: str,
        question: str,
        language_code: str = "en",
        category_hint: str | None = None,
    ) -> tuple[dict[str, Any], dict[str, Any]]:
        provider = self._provider or get_ai_provider()
        timeout = float(getattr(settings, "AI_REQUEST_TIMEOUT_SECONDS", 20.0))

        hint_line = f"\nTopic hint: {category_hint}" if category_hint else ""
        prompt = (
            f"Language: {language_code}{hint_line}\n"
            f"Student question:\n{question.strip()}"
        )

        ai_resp = provider.generate_structured(
            AIProviderRequest(
                task_name="understand_math_question",
                system_instruction=UNDERSTAND_QUESTION_SYSTEM_PROMPT,
                user_prompt=prompt,
                json_schema=UNDERSTAND_QUESTION_SCHEMA,
                timeout_seconds=timeout,
            )
        )

        data = validate_required_fields(
            ai_resp.data,
            [
                "recognized_question",
                "mathematical_intent",
                "structured_expression",
                "variables",
                "given_values",
                "required_output",
                "ambiguities",
                "proposed_solution_strategy",
                "explanation",
                "confidence",
                "requires_human_confirmation",
            ],
        )

        raw_expr = data.get("structured_expression")
        expr_report = validate_candidate_expression(raw_expr if isinstance(raw_expr, str) else None)
        ambiguities = sanitize_string_list(data.get("ambiguities"))
        if expr_report.validation_warning and expr_report.validation_warning not in ambiguities:
            ambiguities.append(expr_report.validation_warning)

        confidence = clamp_confidence(data.get("confidence"))
        requires_confirmation = bool(data.get("requires_human_confirmation", False))
        if (
            ambiguities
            or not expr_report.local_verification_possible
            or (confidence is not None and confidence < 0.75)
        ):
            requires_confirmation = True

        cost = estimate_cost_usd(ai_resp.model_name, ai_resp.input_tokens, ai_resp.output_tokens)

        payload = {
            "request_id": request_id,
            "recognized_question": str(data["recognized_question"]).strip() or question.strip(),
            "mathematical_intent": str(data["mathematical_intent"]).strip(),
            "structured_expression": expr_report.normalized_expression if expr_report.is_structurally_valid else None,
            "variables": sanitize_string_list(data.get("variables"), max_items=8, max_len=24),
            "given_values": sanitize_given_values(data.get("given_values")),
            "required_output": str(data["required_output"]).strip(),
            "ambiguities": ambiguities,
            "proposed_solution_strategy": str(data["proposed_solution_strategy"]).strip(),
            "explanation": str(data["explanation"]).strip(),
            "confidence": confidence,
            "requires_human_confirmation": requires_confirmation,
            "local_verification_possible": expr_report.local_verification_possible,
            "unsupported_reason": expr_report.unsupported_reason,
            "provider_tag": _provider_tag(ai_resp.provider_name, ai_resp.model_name),
            "latency_ms": ai_resp.latency_ms,
            "estimated_cost_usd": f"{cost:.6f}",
        }
        telemetry = {
            "provider": ai_resp.provider_name,
            "model_name": ai_resp.model_name,
            "input_tokens": ai_resp.input_tokens,
            "output_tokens": ai_resp.output_tokens,
            "latency_ms": ai_resp.latency_ms,
            "estimated_cost_usd": cost,
        }
        return payload, telemetry


class WordProblemService:
    """Interprets word problems into known values, unknowns, and validated math expressions."""

    def __init__(self, provider: AIProviderAdapter | None = None) -> None:
        self._provider = provider

    def interpret(
        self,
        *,
        request_id: str,
        problem_text: str,
        language_code: str = "en",
    ) -> tuple[dict[str, Any], dict[str, Any]]:
        provider = self._provider or get_ai_provider()
        timeout = float(getattr(settings, "AI_REQUEST_TIMEOUT_SECONDS", 20.0))

        prompt = f"Language: {language_code}\nWord problem:\n{problem_text.strip()}"
        ai_resp = provider.generate_structured(
            AIProviderRequest(
                task_name="interpret_word_problem",
                system_instruction=WORD_PROBLEM_SYSTEM_PROMPT,
                user_prompt=prompt,
                json_schema=WORD_PROBLEM_SCHEMA,
                timeout_seconds=timeout,
            )
        )

        data = validate_required_fields(
            ai_resp.data,
            [
                "recognized_question",
                "mathematical_intent",
                "given_values",
                "unknown_variables",
                "formulated_expression",
                "step_plan",
                "explanation",
                "ambiguities",
                "confidence",
                "requires_human_confirmation",
            ],
        )

        raw_expr = data.get("formulated_expression")
        expr_report = validate_candidate_expression(raw_expr if isinstance(raw_expr, str) else None)
        ambiguities = sanitize_string_list(data.get("ambiguities"))
        if expr_report.validation_warning and expr_report.validation_warning not in ambiguities:
            ambiguities.append(expr_report.validation_warning)

        confidence = clamp_confidence(data.get("confidence"))
        requires_confirmation = bool(data.get("requires_human_confirmation", False))
        if (
            ambiguities
            or not expr_report.local_verification_possible
            or (confidence is not None and confidence < 0.75)
        ):
            requires_confirmation = True

        cost = estimate_cost_usd(ai_resp.model_name, ai_resp.input_tokens, ai_resp.output_tokens)
        validated_expr = expr_report.normalized_expression if expr_report.is_structurally_valid else None

        payload = {
            "request_id": request_id,
            "recognized_question": str(data["recognized_question"]).strip() or problem_text.strip(),
            "mathematical_intent": str(data["mathematical_intent"]).strip(),
            "given_values": sanitize_given_values(data.get("given_values")),
            "unknown_variables": sanitize_string_list(data.get("unknown_variables"), max_items=8, max_len=24),
            "formulated_expression": validated_expr,
            "structured_expression": validated_expr,
            "step_plan": sanitize_string_list(data.get("step_plan"), max_items=8, max_len=260),
            "explanation": str(data["explanation"]).strip(),
            "ambiguities": ambiguities,
            "confidence": confidence,
            "requires_human_confirmation": requires_confirmation,
            "local_verification_possible": expr_report.local_verification_possible,
            "unsupported_reason": expr_report.unsupported_reason,
            "provider_tag": _provider_tag(ai_resp.provider_name, ai_resp.model_name),
            "latency_ms": ai_resp.latency_ms,
            "estimated_cost_usd": f"{cost:.6f}",
        }
        telemetry = {
            "provider": ai_resp.provider_name,
            "model_name": ai_resp.model_name,
            "input_tokens": ai_resp.input_tokens,
            "output_tokens": ai_resp.output_tokens,
            "latency_ms": ai_resp.latency_ms,
            "estimated_cost_usd": cost,
        }
        return payload, telemetry


class OcrInterpretationService:
    """Interprets extracted Phase 3 OCR text without accepting raw camera images."""

    def __init__(self, provider: AIProviderAdapter | None = None) -> None:
        self._provider = provider

    def interpret_ocr(
        self,
        *,
        request_id: str,
        recognized_text: str,
        candidate_lines: list[str] | None = None,
        ocr_warnings: list[str] | None = None,
        language_code: str = "en",
    ) -> tuple[dict[str, Any], dict[str, Any]]:
        provider = self._provider or get_ai_provider()
        timeout = float(getattr(settings, "AI_REQUEST_TIMEOUT_SECONDS", 20.0))

        lines_block = "\n".join(f"- {line}" for line in (candidate_lines or [])[:10]) or "(none)"
        warn_block = "\n".join(f"- {w}" for w in (ocr_warnings or [])[:10]) or "(none)"
        prompt = (
            f"Language: {language_code}\n"
            f"Recognized OCR text:\n{recognized_text.strip()}\n\n"
            f"Candidate lines:\n{lines_block}\n\n"
            f"On-device OCR warnings:\n{warn_block}"
        )

        ai_resp = provider.generate_structured(
            AIProviderRequest(
                task_name="interpret_ocr_math",
                system_instruction=INTERPRET_OCR_SYSTEM_PROMPT,
                user_prompt=prompt,
                json_schema=INTERPRET_OCR_SCHEMA,
                timeout_seconds=timeout,
            )
        )

        data = validate_required_fields(
            ai_resp.data,
            [
                "interpreted_question",
                "mathematical_intent",
                "proposed_expression",
                "alternatives",
                "detected_ambiguities",
                "explanation",
                "confidence",
            ],
        )

        raw_expr = data.get("proposed_expression")
        expr_report = validate_candidate_expression(raw_expr if isinstance(raw_expr, str) else None)
        ambiguities = sanitize_string_list(data.get("detected_ambiguities"))
        if expr_report.validation_warning and expr_report.validation_warning not in ambiguities:
            ambiguities.append(expr_report.validation_warning)

        # Validate alternatives too so unsafe strings are never proposed
        raw_alts = sanitize_string_list(data.get("alternatives"), max_items=5, max_len=200)
        safe_alts: list[str] = []
        for alt in raw_alts:
            alt_report = validate_candidate_expression(alt)
            if alt_report.is_structurally_valid and alt_report.normalized_expression:
                if alt_report.normalized_expression != expr_report.normalized_expression:
                    safe_alts.append(alt_report.normalized_expression)

        cost: Decimal = estimate_cost_usd(
            ai_resp.model_name, ai_resp.input_tokens, ai_resp.output_tokens
        )

        # Safety rule: OCR-assisted interpretations ALWAYS require explicit user confirmation
        payload = {
            "request_id": request_id,
            "original_ocr_text": recognized_text.strip(),
            "interpreted_question": str(data["interpreted_question"]).strip() or recognized_text.strip(),
            "mathematical_intent": str(data["mathematical_intent"]).strip(),
            "proposed_expression": expr_report.normalized_expression if expr_report.is_structurally_valid else None,
            "alternatives": safe_alts,
            "detected_ambiguities": ambiguities,
            "explanation": str(data["explanation"]).strip(),
            "confidence": clamp_confidence(data.get("confidence")),
            "requires_human_confirmation": True,
            "local_verification_possible": expr_report.local_verification_possible,
            "unsupported_reason": expr_report.unsupported_reason,
            "provider_tag": _provider_tag(ai_resp.provider_name, ai_resp.model_name),
            "latency_ms": ai_resp.latency_ms,
            "estimated_cost_usd": f"{cost:.6f}",
        }
        telemetry = {
            "provider": ai_resp.provider_name,
            "model_name": ai_resp.model_name,
            "input_tokens": ai_resp.input_tokens,
            "output_tokens": ai_resp.output_tokens,
            "latency_ms": ai_resp.latency_ms,
            "estimated_cost_usd": cost,
        }
        return payload, telemetry
