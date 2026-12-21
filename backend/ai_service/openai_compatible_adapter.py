"""Secondary provider adapter supporting OpenAI / OpenAI-compatible JSON Schema APIs.

Demonstrates true provider independence: switching `AI_PROVIDER=openai` requires zero
Android app changes.
"""

import json
import time
from typing import Any

from django.conf import settings
import httpx

from ai_service.base import (
    AIProviderAdapter,
    AIProviderRequest,
    AIProviderResponse,
    ProviderAuthError,
    ProviderMalformedOutputError,
    ProviderNotConfiguredError,
    ProviderRateLimitError,
    ProviderTimeoutError,
    ProviderUnavailableError,
)


class OpenAICompatibleProviderAdapter(AIProviderAdapter):
    """Calls any OpenAI-compatible `/chat/completions` endpoint with strict JSON schema."""

    provider_name = "openai"

    def __init__(
        self,
        api_key: str | None = None,
        model_name: str | None = None,
        base_url: str | None = None,
    ) -> None:
        self._api_key = (api_key if api_key is not None else getattr(settings, "OPENAI_API_KEY", "")).strip()
        self.model_name = (model_name or getattr(settings, "OPENAI_MODEL", "gpt-4o-mini")).strip()
        self._base_url = (
            base_url or getattr(settings, "OPENAI_BASE_URL", "https://api.openai.com/v1")
        ).rstrip("/")

    def is_configured(self) -> bool:
        return bool(self._api_key)

    def generate_structured(self, request: AIProviderRequest) -> AIProviderResponse:
        if not self.is_configured():
            raise ProviderNotConfiguredError(
                "OpenAI-compatible provider credentials are not configured on the backend."
            )

        payload = {
            "model": self.model_name,
            "temperature": 0.1,
            "max_tokens": request.max_output_tokens,
            "messages": [
                {"role": "system", "content": request.system_instruction},
                {"role": "user", "content": request.user_prompt},
            ],
            "response_format": {
                "type": "json_schema",
                "json_schema": {
                    "name": request.task_name,
                    "strict": True,
                    "schema": request.json_schema,
                },
            },
        }

        start = time.perf_counter()
        try:
            with httpx.Client(timeout=request.timeout_seconds) as client:
                response = client.post(
                    f"{self._base_url}/chat/completions",
                    headers={
                        "Authorization": f"Bearer {self._api_key}",
                        "Content-Type": "application/json",
                    },
                    json=payload,
                )
        except httpx.TimeoutException as exc:
            raise ProviderTimeoutError("The AI provider timed out while responding.") from exc
        except httpx.HTTPError as exc:
            raise ProviderUnavailableError("Unable to reach the AI provider right now.") from exc

        elapsed_ms = int((time.perf_counter() - start) * 1000)

        if response.status_code in (401, 403):
            raise ProviderAuthError("AI provider authentication failed on the backend.")
        if response.status_code == 429:
            raise ProviderRateLimitError("AI provider rate limit reached. Please retry shortly.")
        if response.status_code >= 500:
            raise ProviderUnavailableError(
                f"AI provider returned an upstream error (HTTP {response.status_code})."
            )
        if response.status_code != 200:
            raise ProviderUnavailableError(
                f"AI provider rejected the request (HTTP {response.status_code})."
            )

        try:
            body = response.json()
            content = body["choices"][0]["message"]["content"]
            parsed: Any = json.loads(content)
        except (ValueError, KeyError, IndexError, TypeError) as exc:
            raise ProviderMalformedOutputError(
                "AI provider returned malformed non-JSON output."
            ) from exc

        if not isinstance(parsed, dict):
            raise ProviderMalformedOutputError("AI provider JSON payload must be an object.")

        usage = body.get("usage") or {}
        return AIProviderResponse(
            data=parsed,
            provider_name=self.provider_name,
            model_name=self.model_name,
            input_tokens=int(usage.get("prompt_tokens", 0) or 0),
            output_tokens=int(usage.get("completion_tokens", 0) or 0),
            latency_ms=elapsed_ms,
        )
