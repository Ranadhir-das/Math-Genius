"""Provider factory and per-request cost estimator."""

from decimal import Decimal

from django.conf import settings

from ai_service.base import AIProviderAdapter, ProviderNotConfiguredError
from ai_service.gemini_adapter import GeminiProviderAdapter
from ai_service.openai_compatible_adapter import OpenAICompatibleProviderAdapter

# Approximate USD rates per 1,000,000 tokens (input, output) for cost visibility
MODEL_PRICING_PER_MILLION: dict[str, tuple[Decimal, Decimal]] = {
    "gemini-4-hydrogen": (Decimal("1.50"), Decimal("7.50")),
    "gemini-3.5-flash-lite": (Decimal("0.30"), Decimal("2.50")),
    "gemini-3.1-flash-lite": (Decimal("0.25"), Decimal("1.50")),
    "gemini-4-neon": (Decimal("2.50"), Decimal("12.00")),
    "gpt-4o-mini": (Decimal("0.15"), Decimal("0.60")),
}

_PROVIDER_OVERRIDE: AIProviderAdapter | None = None


def set_provider_override(adapter: AIProviderAdapter | None) -> None:
    """Test helper allowing clean dependency injection without mutating settings."""
    global _PROVIDER_OVERRIDE
    _PROVIDER_OVERRIDE = adapter


def get_ai_provider() -> AIProviderAdapter:
    """Returns the configured AI provider adapter based on `AI_PROVIDER`."""
    if _PROVIDER_OVERRIDE is not None:
        return _PROVIDER_OVERRIDE

    provider_key = getattr(settings, "AI_PROVIDER", "gemini").strip().lower()
    if provider_key == "gemini":
        return GeminiProviderAdapter()
    if provider_key in {"openai", "openai_compatible"}:
        return OpenAICompatibleProviderAdapter()
    raise ProviderNotConfiguredError(f"Unsupported AI_PROVIDER '{provider_key}'.")


def estimate_cost_usd(model_name: str, input_tokens: int, output_tokens: int) -> Decimal:
    """Estimates USD request cost from provider token counts."""
    rates = MODEL_PRICING_PER_MILLION.get(model_name.strip().lower())
    if not rates:
        return Decimal("0.000000")
    in_rate, out_rate = rates
    million = Decimal("1000000")
    cost = (Decimal(max(0, input_tokens)) * in_rate + Decimal(max(0, output_tokens)) * out_rate) / million
    return cost.quantize(Decimal("0.000001"))
