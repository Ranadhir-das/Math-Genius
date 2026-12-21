"""Privacy-preserving aggregate usage and provider-cost tracking models.

By design, Math Genius NEVER persists raw student questions, student attempts,
OCR text, IP addresses, or personally identifiable information in this database.
"""

from django.db import models


class UsageMetric(models.Model):
    """Stores strictly anonymous aggregate request telemetry for cost control."""

    created_at = models.DateTimeField(auto_now_add=True, db_index=True)
    request_id = models.CharField(max_length=64, db_index=True)
    endpoint = models.CharField(max_length=64, db_index=True)
    provider = models.CharField(max_length=32)
    model_name = models.CharField(max_length=64, blank=True, default="")
    status_code = models.PositiveSmallIntegerField()
    error_code = models.CharField(max_length=64, blank=True, default="")
    input_tokens = models.PositiveIntegerField(default=0)
    output_tokens = models.PositiveIntegerField(default=0)
    latency_ms = models.PositiveIntegerField(default=0)
    estimated_cost_usd = models.DecimalField(max_digits=10, decimal_places=6, default=0)

    class Meta:
        ordering = ["-created_at"]
        verbose_name = "AI Usage Metric"
        verbose_name_plural = "AI Usage Metrics"

    def __str__(self) -> str:
        return f"{self.endpoint} ({self.provider}/{self.model_name}) status={self.status_code}"
