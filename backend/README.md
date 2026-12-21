# Math Genius — Django REST AI Backend (Phase 4)

Provider-independent Django REST Framework service providing natural-language math interpretation, word-problem formulation, educational step explanations, and OCR text interpretation for the Math Genius Android application.

**Deterministic Calculation Rule**: This backend interprets and explains; Math Genius's on-device `:math-core` offline engine remains the sole authority for supported calculations and independent answer verification.

---

## Local Development Setup

```bash
cd backend
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt

cp .env.example .env
# Edit backend/.env locally and set GEMINI_API_KEY (never commit .env!)

python manage.py migrate
python manage.py runserver 0.0.0.0:8000
```

Android emulator reaches this local server at `http://10.0.2.2:8000/`.

## Automated Tests (Zero External Network Calls)

```bash
cd backend
source .venv/bin/activate
python manage.py test
```

## Versioned Endpoints (`/api/v1/`)

| Method | Path | Purpose |
| --- | --- | --- |
| `GET` | `/api/v1/health/` | Readiness, active provider/model, and configuration status (zero secrets) |
| `POST` | `/api/v1/ai/understand-question/` | Natural-language question → validated mathematical expression & intent |
| `POST` | `/api/v1/ai/word-problem/` | Word problem → given values, unknowns, formulated expression & step plan |
| `POST` | `/api/v1/ai/explain-solution/` | Educational tutoring (`EXPLAIN_STEP`, `SIMPLER_LANGUAGE`, `WHY_FORMULA`, `ANOTHER_EXAMPLE`, `EXPLAIN_MISTAKE`, `GIVE_HINT`) |
| `POST` | `/api/v1/ai/interpret-ocr/` | Text-only OCR ambiguity interpretation (never uploads camera images) |

## Production Deployment Checklist

1. Set `DJANGO_ENV=production` and `DJANGO_DEBUG=false`.
2. Provision a unique `DJANGO_SECRET_KEY` and `GEMINI_API_KEY` (or `OPENAI_API_KEY` with `AI_PROVIDER=openai`) via your platform's secret manager (Cloud Run Secret Manager, Railway, Render, Fly.io, AWS Secrets Manager).
3. Configure `DATABASE_URL` (PostgreSQL recommended in production) and run `python manage.py migrate --noinput`.
4. Set explicit `DJANGO_ALLOWED_HOSTS` and `CORS_ALLOWED_ORIGINS` (HTTPS origins only; `production.py` enforces `SECURE_SSL_REDIRECT`, HSTS, and secure headers).
5. Run with Gunicorn behind TLS termination:
   ```bash
   gunicorn mathgenius_backend.wsgi:application \
     --bind 0.0.0.0:${PORT:-8000} \
     --workers 2 \
     --timeout 30
   ```
6. Configure Android release builds with `-PMATH_GENIUS_AI_BASE_URL=https://api.yourdomain.com/`.
