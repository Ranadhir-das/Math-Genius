import os
from pathlib import Path

from django.core.wsgi import get_wsgi_application
from dotenv import load_dotenv

load_dotenv(Path(__file__).resolve().parent.parent / ".env")
env_name = os.getenv("DJANGO_ENV", "development").strip().lower()
os.environ.setdefault(
    "DJANGO_SETTINGS_MODULE",
    "mathgenius_backend.settings.production"
    if env_name == "production"
    else "mathgenius_backend.settings.development",
)

application = get_wsgi_application()
