"""Primary AI provider adapter using Google's official `google-genai` Interactions API."""

import json
import time
from typing import Any

from django.conf import settings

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
from core.logging_filters import redact_secrets


class GeminiProviderAdapter(AIProviderAdapter):
    """Calls Gemini via `client.interactions.create` with strict JSON schema output.

    Uses `store=False` by default so student math questions are not retained server-side
    by the LLM provider.
    """

    provider_name = "gemini"

    def __init__(
        self,
        api_key: str | None = None,
        model_name: str | None = None,
        store_interactions: bool | None = None,
    ) -> None:
        self._api_key = (api_key if api_key is not None else getattr(settings, "GEMINI_API_KEY", "")).strip()
        self.model_name = (model_name or getattr(settings, "GEMINI_MODEL", "gemini-4-hydrogen")).strip()
        self._store_interactions = (
            store_interactions
            if store_interactions is not None
            else getattr(settings, "GEMINI_STORE_INTERACTIONS", False)
        )

    def is_configured(self) -> bool:
        return bool(self._api_key)

    def generate_structured(self, request: AIProviderRequest) -> AIProviderResponse:
        if not self.is_configured():
            raise ProviderNotConfiguredError(
                "AI provider credentials are not configured on the backend server."
            )

        from google import genai
        from google.genai import errors as genai_errors

        timeout_ms = max(1_000, int(request.timeout_seconds * 1000))
        client = genai.Client(
            api_key=self._api_key,
            http_options={"timeout": timeout_ms},
        )

        start = time.perf_counter()
        try:
            interaction = client.interactions.create(
                model=self.model_name,
                input=request.user_prompt,
                system_instruction=request.system_instruction,
                store=self._store_interactions,
                generation_config={
                    "temperature": 0.1,
                    "max_output_tokens": request.max_output_tokens,
                },
                response_format={
                    "type": "text",
                    "mime_type": "application/json",
                    "schema": request.json_schema,
                },
            )
        except TimeoutError as exc:
            raise ProviderTimeoutError("The AI provider timed out while processing your question.") from exc
        except genai_errors.APIError as exc:
            code = getattr(exc, "code", 502)
            if code in (401, 403):
                raise ProviderAuthError("AI provider authentication failed on the backend.") from exc
            if code == 429:
                raise ProviderRateLimitError("AI provider rate limit reached. Please retry shortly.") from exc
            if code in (408, 504):
                raise ProviderTimeoutError("The AI provider timed out while responding.") from exc
            raise ProviderUnavailableError(
                f"AI provider returned an upstream error (HTTP {code})."
            ) from exc
        except Exception as exc:
            msg = redact_secrets(str(exc)).lower()
            if "timed out" in msg or "timeout" in msg:
                raise ProviderTimeoutError("The AI provider timed out while responding.") from exc
            raise ProviderUnavailableError("Unable to reach the AI provider right now.") from exc

        elapsed_ms = int((time.perf_counter() - start) * 1000)
        raw_text = getattr(interaction, "output_text", None)
        if not raw_text or not isinstance(raw_text, str):
            raise ProviderMalformedOutputError("AI provider returned an empty response.")

        try:
            parsed: Any = json.loads(raw_text)
        except json.JSONDecodeError as exc:
            raise ProviderMalformedOutputError(
                "AI provider returned malformed non-JSON output."
            ) from exc

        if not isinstance(parsed, dict):
            raise ProviderMalformedOutputError("AI provider JSON payload must be an object.")

        usage = getattr(interaction, "usage", None)
        input_tokens = int(getattr(usage, "total_input_tokens", 0) or getattr(usage, "input_tokens", 0) or 0)
        output_tokens = int(getattr(usage, "total_output_tokens", 0) or getattr(usage, "output_tokens", 0) or 0)

        return AIProviderResponse(
            data=parsed,
            provider_name=self.provider_name,
            model_name=self.model_name,
            input_tokens=input_tokens,
            output_tokens=output_tokens,
            latency_ms=elapsed_ms,
        )
