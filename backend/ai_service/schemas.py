"""Strict JSON schemas and structural validators for Math Genius AI endpoints."""

from typing import Any

from ai_service.base import ProviderMalformedOutputError

UNDERSTAND_QUESTION_SCHEMA: dict[str, Any] = {
    "type": "object",
    "properties": {
        "recognized_question": {"type": "string"},
        "mathematical_intent": {"type": "string"},
        "structured_expression": {"type": ["string", "null"]},
        "variables": {"type": "array", "items": {"type": "string"}},
        "given_values": {
            "type": "array",
            "items": {
                "type": "object",
                "properties": {
                    "name": {"type": "string"},
                    "value": {"type": "string"},
                },
                "required": ["name", "value"],
                "additionalProperties": False,
            },
        },
        "required_output": {"type": "string"},
        "ambiguities": {"type": "array", "items": {"type": "string"}},
        "proposed_solution_strategy": {"type": "string"},
        "explanation": {"type": "string"},
        "confidence": {"type": "number", "minimum": 0.0, "maximum": 1.0},
        "requires_human_confirmation": {"type": "boolean"},
    },
    "required": [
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
    "additionalProperties": False,
}

WORD_PROBLEM_SCHEMA: dict[str, Any] = {
    "type": "object",
    "properties": {
        "recognized_question": {"type": "string"},
        "mathematical_intent": {"type": "string"},
        "given_values": {
            "type": "array",
            "items": {
                "type": "object",
                "properties": {
                    "name": {"type": "string"},
                    "value": {"type": "string"},
                },
                "required": ["name", "value"],
                "additionalProperties": False,
            },
        },
        "unknown_variables": {"type": "array", "items": {"type": "string"}},
        "formulated_expression": {"type": ["string", "null"]},
        "step_plan": {"type": "array", "items": {"type": "string"}},
        "explanation": {"type": "string"},
        "ambiguities": {"type": "array", "items": {"type": "string"}},
        "confidence": {"type": "number", "minimum": 0.0, "maximum": 1.0},
        "requires_human_confirmation": {"type": "boolean"},
    },
    "required": [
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
    "additionalProperties": False,
}

EXPLAIN_SOLUTION_SCHEMA: dict[str, Any] = {
    "type": "object",
    "properties": {
        "title": {"type": "string"},
        "explanation": {"type": "string"},
        "key_takeaway": {"type": "string"},
        "follow_up_hint": {"type": ["string", "null"]},
        "worked_example": {"type": ["string", "null"]},
    },
    "required": ["title", "explanation", "key_takeaway", "follow_up_hint", "worked_example"],
    "additionalProperties": False,
}

INTERPRET_OCR_SCHEMA: dict[str, Any] = {
    "type": "object",
    "properties": {
        "interpreted_question": {"type": "string"},
        "mathematical_intent": {"type": "string"},
        "proposed_expression": {"type": ["string", "null"]},
        "alternatives": {"type": "array", "items": {"type": "string"}},
        "detected_ambiguities": {"type": "array", "items": {"type": "string"}},
        "explanation": {"type": "string"},
        "confidence": {"type": "number", "minimum": 0.0, "maximum": 1.0},
    },
    "required": [
        "interpreted_question",
        "mathematical_intent",
        "proposed_expression",
        "alternatives",
        "detected_ambiguities",
        "explanation",
        "confidence",
    ],
    "additionalProperties": False,
}


def validate_required_fields(data: Any, required_keys: list[str]) -> dict[str, Any]:
    """Ensures provider output is a dict with every required field present."""
    if not isinstance(data, dict):
        raise ProviderMalformedOutputError("AI provider did not return a valid JSON object.")
    missing = [k for k in required_keys if k not in data]
    if missing:
        raise ProviderMalformedOutputError(
            f"AI provider response omitted required fields: {', '.join(missing)}."
        )
    return data


def clamp_confidence(raw: Any) -> float | None:
    """Safely normalizes provider confidence into [0.0, 1.0] or None."""
    if raw is None or isinstance(raw, bool):
        return None
    try:
        val = float(raw)
    except (TypeError, ValueError):
        return None
    if val != val:  # NaN
        return None
    return max(0.0, min(1.0, round(val, 4)))


def sanitize_string_list(raw: Any, max_items: int = 12, max_len: int = 300) -> list[str]:
    if not isinstance(raw, list):
        return []
    result: list[str] = []
    for item in raw[:max_items]:
        if isinstance(item, str) and item.strip():
            result.append(item.strip()[:max_len])
    return result


def sanitize_given_values(raw: Any, max_items: int = 12) -> list[dict[str, str]]:
    if not isinstance(raw, list):
        return []
    result: list[dict[str, str]] = []
    for item in raw[:max_items]:
        if isinstance(item, dict):
            name = str(item.get("name", "")).strip()[:80]
            value = str(item.get("value", "")).strip()[:120]
            if name and value:
                result.append({"name": name, "value": value})
    return result
