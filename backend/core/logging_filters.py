"""Logging filter that strips provider secrets or credentials from log output."""

import logging
import re

SECRET_PATTERNS = [
    re.compile(r"AIza[0-9A-Za-z\-_]{20,}"),
    re.compile(r"sk-[A-Za-z0-9\-_]{16,}"),
    re.compile(r"Bearer\s+[A-Za-z0-9\-_.=]{12,}", re.IGNORECASE),
    re.compile(r"(api[_-]?key|x-goog-api-key|authorization)\s*[:=]\s*['\"]?[^\s'\",}]+", re.IGNORECASE),
]


def redact_secrets(text: str) -> str:
    """Scrubs known API key and bearer token patterns from any string."""
    cleaned = text
    for pattern in SECRET_PATTERNS:
        cleaned = pattern.sub("[REDACTED]", cleaned)
    return cleaned


class SecretRedactionFilter(logging.Filter):
    """Prevents accidental leakage of provider credentials in Django logs."""

    def filter(self, record: logging.LogRecord) -> bool:
        try:
            rendered = record.getMessage()
            record.msg = redact_secrets(rendered)
            record.args = None
        except Exception:
            if isinstance(record.msg, str):
                record.msg = redact_secrets(record.msg)
        return True
