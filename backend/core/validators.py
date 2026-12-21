"""Validation of model-generated mathematical expressions before Android handoff.

The backend NEVER trusts an LLM's arithmetic blindly; this module inspects
AI-proposed expressions for syntactic safety and checks whether the existing
Phase 2 `:math-core` offline engine can deterministically solve and verify them.
"""

from dataclasses import dataclass
import re

MAX_EXPRESSION_LENGTH = 500

# Characters allowed inside expressions handed to Phase 2 math-core
ALLOWED_EXPRESSION_CHARS = re.compile(
    r"^[0-9a-zA-Z\s+\-*/^=().%,_×÷−√∛²³¹⁰]+$"
)

# Operations explicitly outside Phase 2's deterministic offline scope
UNSUPPORTED_TOKENS_PATTERN = re.compile(
    r"\b(sin|cos|tan|cot|sec|csc|asin|acos|atan|sinh|cosh|tanh|log|ln|exp|lim|integral|derivative|det|matrix|vector|sum|prod|mod|abs|floor|ceil)\b",
    re.IGNORECASE,
)

INEQUALITY_PATTERN = re.compile(r"[<>≤≥≠!]")
MULTIPLE_EQUALS_PATTERN = re.compile(r"=.*=")
DEGREE_THREE_OR_MORE_PATTERN = re.compile(r"[a-zA-Z]\s*\^\s*([3-9]|\d{2,})")
SUPPORTED_WORDS = {"of", "increase", "decrease", "by", "divided", "sqrt", "cbrt", "percent", "original", "value"}


@dataclass(frozen=True)
class ExpressionValidationReport:
    is_structurally_valid: bool
    normalized_expression: str
    local_verification_possible: bool
    unsupported_reason: str | None = None
    validation_warning: str | None = None


def validate_candidate_expression(raw_expression: str | None) -> ExpressionValidationReport:
    """Validates an LLM-proposed mathematical expression for safety and Phase 2 compatibility."""
    if not raw_expression or not raw_expression.strip():
        return ExpressionValidationReport(
            is_structurally_valid=False,
            normalized_expression="",
            local_verification_possible=False,
            unsupported_reason="No mathematical expression could be extracted from the question.",
            validation_warning="No valid expression was produced.",
        )

    expr = " ".join(raw_expression.strip().split())
    if len(expr) > MAX_EXPRESSION_LENGTH:
        return ExpressionValidationReport(
            is_structurally_valid=False,
            normalized_expression="",
            local_verification_possible=False,
            unsupported_reason="Generated expression exceeds maximum safe length.",
            validation_warning="Expression rejected because it exceeded 500 characters.",
        )

    # Normalize safe typographic variants
    expr = expr.replace("−", "-").replace("–", "-").replace("—", "-")

    if INEQUALITY_PATTERN.search(expr):
        return ExpressionValidationReport(
            is_structurally_valid=True,
            normalized_expression=expr,
            local_verification_possible=False,
            unsupported_reason="Inequalities and factorials are outside Phase 2 deterministic verification.",
        )

    if UNSUPPORTED_TOKENS_PATTERN.search(expr):
        match = UNSUPPORTED_TOKENS_PATTERN.search(expr)
        token = match.group(1) if match else "advanced function"
        return ExpressionValidationReport(
            is_structurally_valid=True,
            normalized_expression=expr,
            local_verification_possible=False,
            unsupported_reason=f"Operation '{token}' is not supported by the Phase 2 offline solver.",
        )

    if not ALLOWED_EXPRESSION_CHARS.match(expr):
        return ExpressionValidationReport(
            is_structurally_valid=False,
            normalized_expression="",
            local_verification_possible=False,
            unsupported_reason="Generated expression contains unsafe or unsupported notation.",
            validation_warning="Model output contained unexpected symbols and was blocked.",
        )

    # Check balanced parentheses
    depth = 0
    for ch in expr:
        if ch == "(":
            depth += 1
        elif ch == ")":
            depth -= 1
            if depth < 0:
                return ExpressionValidationReport(
                    is_structurally_valid=False,
                    normalized_expression=expr,
                    local_verification_possible=False,
                    unsupported_reason="Generated expression has unbalanced parentheses.",
                    validation_warning="Unbalanced parentheses detected in model output.",
                )
    if depth != 0:
        return ExpressionValidationReport(
            is_structurally_valid=False,
            normalized_expression=expr,
            local_verification_possible=False,
            unsupported_reason="Generated expression has unclosed parentheses.",
            validation_warning="Unbalanced parentheses detected in model output.",
        )

    if MULTIPLE_EQUALS_PATTERN.search(expr):
        return ExpressionValidationReport(
            is_structurally_valid=True,
            normalized_expression=expr,
            local_verification_possible=False,
            unsupported_reason="Chained equations or multi-equation systems are outside Phase 2 offline scope.",
        )

    if DEGREE_THREE_OR_MORE_PATTERN.search(expr):
        return ExpressionValidationReport(
            is_structurally_valid=True,
            normalized_expression=expr,
            local_verification_possible=False,
            unsupported_reason="Polynomial equations of degree 3 or higher are not solved deterministically in Phase 2.",
        )

    # Check number of distinct variables (excluding supported keywords like sqrt, cbrt, of)
    words = re.findall(r"[a-zA-Z]+", expr)
    variables: set[str] = set()
    for word in words:
        lower = word.lower()
        if lower in SUPPORTED_WORDS:
            continue
        if len(word) == 1:
            variables.add(lower)
        else:
            # Multi-letter unknown identifiers (e.g., 'xy' or prose words) -> verify carefully
            if len(word) <= 3 and word.isalpha():
                for ch in lower:
                    variables.add(ch)
            else:
                return ExpressionValidationReport(
                    is_structurally_valid=False,
                    normalized_expression=expr,
                    local_verification_possible=False,
                    unsupported_reason=f"Unrecognized identifier '{word}' cannot be evaluated deterministically.",
                    validation_warning="Expression contains non-mathematical text.",
                )

    if len(variables) > 1:
        return ExpressionValidationReport(
            is_structurally_valid=True,
            normalized_expression=expr,
            local_verification_possible=False,
            unsupported_reason="Multi-variable expressions/systems are outside Phase 2 single-variable offline scope.",
        )

    return ExpressionValidationReport(
        is_structurally_valid=True,
        normalized_expression=expr,
        local_verification_possible=True,
    )
