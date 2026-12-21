# Math Genius

**Your Intelligent Mathematics Companion.**

Math Genius is an **offline-first** Android mathematics-solving and learning application with an optional **Django REST AI Intelligence backend**, built with **Kotlin**, **Jetpack Compose**, **Material 3**, **MVVM + Clean Architecture**, **Room**, **Preferences DataStore**, **CameraX**, bundled on-device **Google ML Kit Text Recognition v2**, **Retrofit + OkHttp**, and **Python / Django REST Framework**, optimized for Android phones with **3GB–4GB RAM** running **Android 8.0 (API 26)+**.

> **Current Stage:** **Phase 4 — Online AI Intelligence & Backend Integration** (Complete).
> Adds a provider-independent Django REST backend (`backend/`) and Android `OnlineAIService` integration for natural-language math understanding, word-problem formulation, educational step explanations, hints, and text-only OCR interpretation—while keeping `:math-core` as the sole deterministic authority for supported calculations and independent answer verification.

---

## Implemented Capabilities

### Phase 4 — Online AI Intelligence & Django REST Backend
- **Provider-Independent Django REST Backend (`backend/`)**: Versioned `/api/v1/` API (`health`, `understand-question`, `word-problem`, `explain-solution`, `interpret-ocr`) with swappable provider adapters (primary: Google Gemini `gemini-4-hydrogen` / `gemini-3.5-flash-lite` via official `google-genai` Interactions API with `store=False`; secondary: OpenAI-compatible adapter).
- **Natural-Language & Word-Problem Pipeline**: Extracts known values, unknown variables, and validated mathematical expressions; hands supported expressions directly to `:math-core`'s offline solver and independent `OfflineAnswerVerifier` (never letting an LLM forge a green `Verified` status).
- **Educational AI Tutor**: One-tap explanations inside Solution Details (`Explain This Step`, `Simpler Language`, `Why This Formula?`, `Another Example`, `Give Hint`, and `Explain My Mistake` with student attempt input).
- **Text-Only OCR Interpretation**: Explicit `Ask AI to Interpret OCR Text` option in the Scanner Review screen sends **only extracted OCR text** (never raw camera photos) and proposes user-confirmed corrections without silent overwrite.
- **Security, Privacy & Cost Controls**: Zero API keys on Android, zero mandatory accounts, strict HTTPS in release (`network_security_config.xml`), per-IP rate limiting, 32 KiB body limit, secret log redaction, and anonymous token/cost metrics (`UsageMetric`) storing zero student question text.

### Phase 3 — Offline Camera Scanning & Mathematical OCR
- Live CameraX capture, zero-permission Android Photo Picker gallery import, interactive crop/rotate, low-RAM preprocessing, bundled offline ML Kit v2 + `:math-core` 2D math post-processor, and Room v1 → v2 `input_source` tracking (`Typed`, `Camera Scan`, `Gallery Import`).

### Phase 2 — Offline Mathematics Engine (Authoritative Local Solver)
- Exact offline solving and independent verification for Arithmetic, Fractions, Percentages, Algebra, Linear Equations, Quadratic Equations, and Powers & Roots with interactive step-by-step walkthroughs.

---

## Build & Run Instructions

### Android App
```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"

# Run all math-core + Android unit, Room, Retrofit/MockWebServer, safety & Compose UI tests
./gradlew :math-core:test :app:testDebugUnitTest

# Run Android Lint
./gradlew :app:lintDebug

# Build debug APK (defaults to http://10.0.2.2:8000/ for local Django emulator testing)
./gradlew :app:assembleDebug
```

### Django REST Backend (`backend/`)
```bash
cd backend
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
cp .env.example .env
# Set GEMINI_API_KEY in backend/.env locally (never commit .env)
python manage.py migrate
python manage.py test
python manage.py runserver 0.0.0.0:8000
```

---

## Documentation
- [Architecture Guide](docs/ARCHITECTURE.md)
- [Development Roadmap](docs/ROADMAP.md)
- [Testing & Verification](docs/TESTING.md)
- [Backend Deployment Guide](docs/DEPLOYMENT.md)
- [Backend README](backend/README.md)
