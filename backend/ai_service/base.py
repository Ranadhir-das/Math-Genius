"""Provider-independent AI adapter contracts and typed error hierarchy."""

from abc import ABC, abstractmethod
from dataclasses import dataclass, field
from typing import Any


class AIProviderError(Exception):
    """Base exception for all AI provider failures."""

    error_code: str = "AI_PROVIDER_ERROR"
    http_status: int = 502

    def __init__(self, message: str, error_code: str | None = None, http_status: int | None = None):
        super().__init__(message)
        if error_code:
            self.error_code = error_code
        if http_status:
            self.http_status = http_status


class ProviderNotConfiguredError(AIProviderError):
    error_code = "AI_PROVIDER_NOT_CONFIGURED"
    http_status = 503


class ProviderTimeoutError(AIProviderError):
    error_code = "AI_PROVIDER_TIMEOUT"
    http_status = 504


class ProviderRateLimitError(AIProviderError):
    error_code = "AI_PROVIDER_RATE_LIMITED"
    http_status = 429


class ProviderAuthError(AIProviderError):
    error_code = "AI_PROVIDER_AUTH_ERROR"
    http_status = 502


class ProviderMalformedOutputError(AIProviderError):
    error_code = "AI_MALFORMED_OUTPUT"
    http_status = 502


class ProviderUnavailableError(AIProviderError):
    error_code = "AI_PROVIDER_UNAVAILABLE"
    http_status = 502


@dataclass(frozen=True)
class AIProviderRequest:
    task_name: str
    system_instruction: str
    user_prompt: str
    json_schema: dict[str, Any]
    timeout_seconds: float = 20.0
    max_output_tokens: int = 1024


@dataclass(frozen=True)
class AIProviderResponse:
    data: dict[str, Any]
    provider_name: str
    model_name: str
    input_tokens: int = 0
    output_tokens: int = 0
    latency_ms: int = 0
    raw_metadata: dict[str, Any] = field(default_factory=dict)


class AIProviderAdapter(ABC):
    """Abstract adapter isolating Math Genius from any single LLM vendor."""

    provider_name: str
    model_name: str

    @abstractmethod
    def is_configured(self) -> bool:
        """Returns True iff server-side credentials for this provider are present."""

    @abstractmethod
    def generate_structured(self, request: AIProviderRequest) -> AIProviderResponse:
        """Calls the LLM provider and returns a strictly parsed JSON object."""
