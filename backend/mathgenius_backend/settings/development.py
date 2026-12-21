"""Development settings for local testing and Android emulator (10.0.2.2) access."""

from .base import *  # noqa: F401,F403

DEBUG = True
ALLOWED_HOSTS = list(
    dict.fromkeys([*ALLOWED_HOSTS, "localhost", "127.0.0.1", "10.0.2.2", "testserver"])  # noqa: F405
)
