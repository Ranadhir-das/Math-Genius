"""Structured, safe DRF exception handling that never leaks secrets or internals."""

import logging
import uuid

from rest_framework import status
from rest_framework.exceptions import Throttled, ValidationError
from rest_framework.response import Response
from rest_framework.views import exception_handler

from core.logging_filters import redact_secrets

logger = logging.getLogger(__name__)


def safe_exception_handler(exc, context):
    """Converts DRF and unexpected exceptions into consistent JSON error payloads."""
    request = context.get("request")
    request_id = getattr(request, "request_id", f"req_{uuid.uuid4().hex[:16]}")

    response = exception_handler(exc, context)
    if response is not None:
        if isinstance(exc, Throttled):
            wait_seconds = int(exc.wait) if exc.wait is not None else None
            return Response(
                {
                    "request_id": request_id,
                    "error_code": "RATE_LIMITED",
                    "message": "Too many AI requests. Please wait a moment or continue solving offline.",
                    "retry_after_seconds": wait_seconds,
                },
                status=status.HTTP_429_TOO_MANY_REQUESTS,
            )
        if isinstance(exc, ValidationError):
            return Response(
                {
                    "request_id": request_id,
                    "error_code": "INVALID_REQUEST",
                    "message": "One or more request fields failed validation.",
                    "details": response.data,
                },
                status=status.HTTP_400_BAD_REQUEST,
            )
        detail = response.data.get("detail", "Request could not be processed.") if isinstance(response.data, dict) else "Request could not be processed."
        return Response(
            {
                "request_id": request_id,
                "error_code": f"HTTP_{response.status_code}",
                "message": redact_secrets(str(detail)),
            },
            status=response.status_code,
        )

    logger.error("Unhandled backend error request_id=%s err=%s", request_id, redact_secrets(repr(exc)))
    return Response(
        {
            "request_id": request_id,
            "error_code": "INTERNAL_ERROR",
            "message": "An unexpected server error occurred. You can continue solving supported math offline.",
        },
        status=status.HTTP_500_INTERNAL_SERVER_ERROR,
    )
