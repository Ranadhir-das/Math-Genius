"""Privacy-safe anonymous usage and estimated-cost recording."""

from decimal import Decimal
import logging

from core.models import UsageMetric

logger = logging.getLogger(__name__)


def record_usage_metric(
    *,
    request_id: str,
    endpoint: str,
    provider: str,
    model_name: str,
    status_code: int,
    error_code: str = "",
    input_tokens: int = 0,
    output_tokens: int = 0,
    latency_ms: int = 0,
    estimated_cost_usd: Decimal = Decimal("0.000000"),
) -> None:
    """Persists ONLY anonymous counts/latency/cost — NEVER student question text or PII."""
    try:
        UsageMetric.objects.create(
            request_id=request_id[:64],
            endpoint=endpoint[:64],
            provider=provider[:32],
            model_name=model_name[:64],
            status_code=status_code,
            error_code=error_code[:64],
            input_tokens=max(0, int(input_tokens)),
            output_tokens=max(0, int(output_tokens)),
            latency_ms=max(0, int(latency_ms)),
            estimated_cost_usd=estimated_cost_usd,
        )
    except Exception:
        logger.warning("Failed to record anonymous usage metric for request_id=%s", request_id)
