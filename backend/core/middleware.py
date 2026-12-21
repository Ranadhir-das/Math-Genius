"""Security and tracing middleware: Request IDs and strict request body limits."""

import uuid

from django.conf import settings
from django.http import JsonResponse


class RequestIDMiddleware:
    """Attaches a safe request_id to every request and echoes X-Request-ID."""

    def __init__(self, get_response):
        self.get_response = get_response

    def __call__(self, request):
        incoming = request.META.get("HTTP_X_REQUEST_ID", "").strip()
        if incoming and len(incoming) <= 64 and incoming.replace("-", "").replace("_", "").isalnum():
            request_id = incoming
        else:
            request_id = f"req_{uuid.uuid4().hex[:16]}"
        request.request_id = request_id
        response = self.get_response(request)
        response["X-Request-ID"] = request_id
        return response


class RequestSizeLimitMiddleware:
    """Rejects oversized payloads early with HTTP 413 before parsing JSON or calling LLMs."""

    def __init__(self, get_response):
        self.get_response = get_response

    def __call__(self, request):
        max_bytes = getattr(settings, "AI_MAX_REQUEST_BODY_BYTES", 32768)
        content_length = request.META.get("CONTENT_LENGTH")
        if content_length:
            try:
                if int(content_length) > max_bytes:
                    return self._too_large_response(request, max_bytes)
            except (ValueError, TypeError):
                pass
        if request.method in {"POST", "PUT", "PATCH"} and len(request.body) > max_bytes:
            return self._too_large_response(request, max_bytes)
        return self.get_response(request)

    @staticmethod
    def _too_large_response(request, max_bytes: int) -> JsonResponse:
        request_id = getattr(request, "request_id", f"req_{uuid.uuid4().hex[:16]}")
        return JsonResponse(
            {
                "request_id": request_id,
                "error_code": "PAYLOAD_TOO_LARGE",
                "message": (
                    f"Request body exceeds the {max_bytes}-byte limit. "
                    "Math Genius AI endpoints accept concise text only, not raw image uploads."
                ),
            },
            status=413,
        )
