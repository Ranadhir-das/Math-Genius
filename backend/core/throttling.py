"""Anonymous per-client IP rate limiting for abuse and provider cost control."""

from rest_framework.throttling import AnonRateThrottle


class AIBurstRateThrottle(AnonRateThrottle):
    scope = "ai_burst"


class AISustainedRateThrottle(AnonRateThrottle):
    scope = "ai_sustained"
