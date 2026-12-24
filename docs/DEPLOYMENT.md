# Math Genius — Backend Deployment & Security Guide (Phase 4)

This guide covers preparing the `backend/` Django REST service for staging or production deployment without exposing secrets or spending funds prematurely.

---

## 1. Environment Variables

Copy `backend/.env.example` for local development only (`.env` is gitignored). In production, inject variables through your hosting platform's secret manager (e.g., Google Cloud Secret Manager, Render, Railway, Fly.io, AWS Secrets Manager):

| Variable | Required in Prod | Description |
| --- | --- | --- |
| `DJANGO_ENV` | Yes (`production`) | Selects `mathgenius_backend.settings.production` |
| `DJANGO_DEBUG` | Yes (`false`) | Disables debug stack traces |
| `DJANGO_SECRET_KEY` | Yes | 50+ char random Django secret (production settings refuse default/placeholder keys) |
| `DJANGO_ALLOWED_HOSTS` | Yes | Explicit comma-separated production hostnames (never `*`) |
| `CORS_ALLOWED_ORIGINS` | Optional | Explicit HTTPS origins if web clients call the API |
| `DATABASE_URL` | Yes | PostgreSQL connection URL (e.g., `postgres://user:pass@host:5432/mathgenius`) |
| `AI_PROVIDER` | Yes | `gemini` (default) or `openai` |
| `GEMINI_API_KEY` | When `AI_PROVIDER=gemini` | Server-only Gemini API key (never shipped to Android) |
| `GEMINI_MODEL` | Optional | Defaults to `gemini-4-hydrogen` (`gemini-3.5-flash-lite` for lower per-request cost) |
| `GEMINI_STORE_INTERACTIONS` | Optional (`false`) | Keeps `store=False` so Google does not retain student interactions |
| `OPENAI_API_KEY` | When `AI_PROVIDER=openai` | Server-only OpenAI-compatible API key |
| `AI_REQUEST_TIMEOUT_SECONDS` | Optional (`20`) | Upstream LLM timeout cap |
| `AI_MAX_REQUEST_BODY_BYTES` | Optional (`32768`) | Rejects payloads > 32 KiB with HTTP `413` |
| `AI_RATE_LIMIT_BURST` | Optional (`15/min`) | Per-IP burst throttle |
| `AI_RATE_LIMIT_SUSTAINED` | Optional (`120/hour`) | Per-IP hourly throttle |

---

## 2. Database Migrations & Security Verification

```bash
cd backend
python manage.py migrate --noinput
DJANGO_ENV=production python manage.py check --deploy
```

The production settings module (`mathgenius_backend/settings/production.py`) enforces:
- `SECURE_SSL_REDIRECT = True` + `SECURE_PROXY_SSL_HEADER = ("HTTP_X_FORWARDED_PROTO", "https")`
- HSTS (`SECURE_HSTS_SECONDS = 31536000`, `includeSubDomains`, `preload`)
- `SESSION_COOKIE_SECURE = True`, `CSRF_COOKIE_SECURE = True`, `X_FRAME_OPTIONS = "DENY"`, `SECURE_REFERRER_POLICY = "no-referrer"`
- `SecretRedactionFilter` on root logging so provider keys are scrubbed even if an upstream exception string includes headers.

---

## 3. WSGI Server Command (Gunicorn)

```bash
gunicorn mathgenius_backend.wsgi:application \
  --bind 0.0.0.0:${PORT:-8000} \
  --workers 2 \
  --threads 4 \
  --timeout 30
```

Monitor service readiness with unthrottled `GET /api/v1/health/`.

---

## 4. Deploying on Render.com (HTTPS Ready for Real Phones)

The repository includes a root [render.yaml](../render.yaml) Blueprint and automatic `RENDER_EXTERNAL_HOSTNAME` support in `backend/mathgenius_backend/settings/production.py`:

1. Create a new **Web Service** (or **Blueprint**) on Render connected to `Ranadhir-das/Math-Genius` (`main` branch).
2. Settings (auto-populated if using Blueprint):
   - **Root Directory:** `backend`
   - **Build Command:** `pip install -r requirements.txt && python manage.py migrate --noinput`
   - **Start Command:** `gunicorn mathgenius_backend.wsgi:application --bind 0.0.0.0:$PORT --workers 2 --threads 4 --timeout 30`
   - **Health Check Path:** `/api/v1/health/`
3. Set Environment Variables in the Render Dashboard:
   - `DJANGO_ENV=production`
   - `DJANGO_DEBUG=false`
   - `DJANGO_SECRET_KEY` (auto-generated strong random string)
   - `AI_PROVIDER=gemini` (or `openai`)
   - `GEMINI_API_KEY=<your key>` (or `OPENAI_API_KEY=<your key>`)
   - `GEMINI_STORE_INTERACTIONS=false`
4. Verify `https://<your-service>.onrender.com/api/v1/health/` returns `{"status":"ok", "ai_configured": true}`.
5. On your Android phone, open **Math Genius → Settings → AI Backend URL**, enter `https://<your-service>.onrender.com/`, tap **Save**, then **Test Connection** (HTTPS works directly over Wi-Fi or mobile data with zero USB or cleartext setup).

---

## 5. Connecting Android Release Builds

- Release builds enforce HTTPS-only traffic via `app/src/main/res/xml/network_security_config.xml` (`cleartextTrafficPermitted="false"`) and `RetrofitOnlineAiService(enforceHttps = !BuildConfig.DEBUG)`.
- Pass the production HTTPS endpoint at build time without committing secrets:
  ```bash
  ./gradlew :app:bundleRelease -PMATH_GENIUS_AI_BASE_URL=https://api.yourdomain.com/
  ```
- Note: Do not deploy to a public server or attach billed provider API keys until explicitly approved.
