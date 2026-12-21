# Math Genius

**Your Intelligent Mathematics Companion.**

Math Genius is an **offline-first** Android mathematics-solving and learning application with an optional **Django REST AI Intelligence backend** and **intelligent online/offline switching**, built with **Kotlin**, **Jetpack Compose**, **Material 3**, **MVVM + Clean Architecture**, **Room**, **Preferences DataStore**, **CameraX**, bundled on-device **Google ML Kit Text Recognition v2**, **Retrofit + OkHttp**, and **Python / Django REST Framework**, optimized for Android phones with **3GB–4GB RAM** running **Android 8.0 (API 26)+**.

> **Current Stage:** **Phase 5 — Intelligent Online/Offline Switching** (Complete).
> Adds reactive Android `ConnectivityManager` monitoring, lightweight `/api/v1/health/` backend reachability caching, a three-mode orchestration layer (**Automatic**, **Offline Only**, **Online Preferred**), automatic fallback to `:math-core` on offline or backend failures, clear live status indicators, and duplicate-history protection — while preserving `:math-core` as the sole deterministic authority for supported calculations and independent answer verification.

---

## Implemented Capabilities

### Phase 5 — Intelligent Online/Offline Switching
- **Real Connectivity Monitoring (`AndroidConnectivityMonitor`)**: Reactive `ConnectivityManager.registerDefaultNetworkCallback` Flow requiring ONLY `ACCESS_NETWORK_STATE` (zero location/phone-state permissions), sharing one callback via `shareIn(WhileSubscribed(5_000L))`, cleanly unregistering in `awaitClose`, and distinguishing unmetered Wi-Fi, metered mobile data, unvalidated/captive portals, airplane mode, and connectivity loss.
- **Backend Reachability Management (`DefaultBackendReachabilityManager`)**: Separates OS network presence from real Math Genius backend readiness using `/api/v1/health/` (zero paid LLM calls), `30s` healthy TTL cache, `20s` failure cooldown (preventing health-check storms), single-flight `Mutex` deduplication, immediate URL-change and offline-to-online cache invalidation, and strictly zero network probes in **Offline Only** mode.
- **Three Solving Modes in Settings**:
  - **Automatic (Default)**: Fast deterministic local solving via `:math-core` for direct expressions; seamless cloud AI interpretation + local `:math-core` verification for natural-language/word problems when online; automatic fallback to local solving when offline or unreachable.
  - **Offline Only**: Never contacts the backend or `/api/v1/health/`; all supported calculations, camera OCR, and history stay 100% on-device.
  - **Online Preferred**: Attempts cloud AI interpretation first when reachable, then verifies locally via `:math-core`; automatically falls back to local solving on connection loss, timeout, HTTP 429, HTTP 5xx, malformed output, or unconfigured providers.
- **Clear Live Availability States & Safe UX**: Consistent status indicators across Home, Solver, Ask AI, Solution Details, and Settings (`Online — AI available`, `Offline — Local mathematics engine active`, `Connecting — Checking backend availability`, `AI unavailable — Local solving still available`, and `Unsupported offline question — Online assistance required`), double-tap guards, cancellation safety, preserved user inputs, and single-record Room history deduplication.

### Phase 4 — Online AI Intelligence & Django REST Backend
- Provider-independent Django REST backend (`backend/`) with `/api/v1/` endpoints (`health`, `understand-question`, `word-problem`, `explain-solution`, `interpret-ocr`), `AIProviderAdapter` (Google Gemini `google-genai` Interactions API with `store=False` + OpenAI-compatible drop-in), Mathematical Safety Firewall (`AiTutorRepository`), educational step explanations, text-only OCR interpretation, rate limits, 32 KiB payload cap, secret redaction, and zero student question retention.

### Phase 3 — Offline Camera Scanning & Mathematical OCR
- Live CameraX capture, zero-permission Android Photo Picker gallery import, interactive crop/rotate, low-RAM preprocessing, bundled offline ML Kit v2 + `:math-core` 2D math post-processor, and Room v1 → v2 `input_source` tracking (`Typed`, `Camera Scan`, `Gallery Import`).

### Phase 2 — Offline Mathematics Engine (Authoritative Local Solver)
- Exact offline solving and independent verification for Arithmetic, Fractions, Percentages, Algebra, Linear Equations, Quadratic Equations, and Powers & Roots with interactive step-by-step walkthroughs.

---

## Build & Run Instructions

### Android App
```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"

# Run all math-core + Android unit, connectivity, reachability, orchestrator, Room, Retrofit, safety & Compose UI tests
./gradlew :math-core:test :app:testDebugUnitTest

# Run Android Lint
./gradlew :app:lintDebug

# Build debug APK and AndroidTest APK
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest

# Run Android instrumented tests (Room SQLite, Offline ML Kit OCR, Real Android ConnectivityManager) on emulator/device
./gradlew :app:connectedDebugAndroidTest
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
