# Math Genius — Architecture Guide (Phase 5)

## 1. Architectural Principles

Math Genius follows **MVVM + Clean Architecture** on Android coupled with a decoupled, provider-independent **Django REST Framework** backend (`backend/`) and an **intelligent online/offline switching layer**:

1. **Deterministic Calculation Authority (`:math-core`)**: An LLM interprets natural-language questions, translates word problems, and generates educational explanations — it **never replaces** `:math-core`. All supported calculations and independent answer verification remain exclusively on-device inside `OfflineMathematicsSolver` + `OfflineAnswerVerifier`.
2. **Mathematical Safety Firewall (`AiTutorRepository` + `IntelligentMathOrchestrator`)**: Every candidate expression returned by the AI backend is validated on the server (`core/validators.py`) AND executed through `:math-core` locally on Android. Unsupported or malformed LLM expressions are explicitly surfaced as `UNABLE_TO_VERIFY` / `NOT_VERIFIED` ("AI Explanation Only") — green `VERIFIED` is never rendered from an LLM response alone.
3. **Network State ≠ Backend Readiness**: Device connectivity (`AndroidConnectivityMonitor`) is strictly separated from Math Genius backend reachability (`DefaultBackendReachabilityManager`). Wi-Fi/mobile data alone never assumes the Django server or its LLM provider key is available.
4. **Backend-Only Secrets & Privacy**: All LLM credentials (`GEMINI_API_KEY` / `OPENAI_API_KEY`) live strictly in backend environment variables. Android contains zero provider keys, uses zero mandatory accounts, sends zero requests in **Offline Only** mode, sends only extracted text (never raw camera photos) to `/api/v1/ai/interpret-ocr/`, and enforces HTTPS-only transport in release builds via `network_security_config.xml`.

---

## 2. Repository Layout

```text
MathGenius/
├── math-core/                     # Pure Kotlin/JVM module (zero Android/network imports)
│   └── src/main/kotlin/com/mathgenius/math/
│       ├── contract/              # MathematicsSolver, QuestionParser, StepGenerator, AnswerVerifier
│       ├── model/                 # MathCategory, SolvingMode, QuestionSource, MathInputModel, MathEngineModels
│       ├── ocr/                   # OcrModels, MathOcrPostProcessor (2D layout & ambiguity analysis)
│       └── engine/                # Exact Rational/Radical/Polynomial, parser, solvers, steps, verifier, JSON codec
│
├── app/                           # Android Jetpack Compose application (minSdk 26, compileSdk 36)
│   ├── schemas/                   # Exported Room schemas (1.json, 2.json — unchanged in Phase 5)
│   └── src/
│       ├── debug/res/xml/network_security_config.xml  # Cleartext allowed ONLY for 10.0.2.2/localhost
│       └── main/
│           ├── res/xml/network_security_config.xml    # Strict HTTPS-only in release
│           └── java/com/mathgenius/app/
│               ├── di/AppContainer.kt                 # Lazy DI wiring offline engine, OCR, connectivity, reachability & orchestrator
│               ├── domain/
│               │   ├── contract/                      # OnlineAIService, OfflineQuestionRecognizer, ConnectivityMonitor
│               │   ├── model/                         # SolutionRecord, UserPreferences (+ SolvingModePreference), AppAvailabilityStatus
│               │   ├── orchestrator/                  # IntelligentMathOrchestrator (3-mode routing, fallback & history deduplication)
│               │   └── repository/                    # SolutionRepository, PreferencesRepository, AiTutorRepository
│               ├── data/
│               │   ├── local/                         # Room AppDatabase v2 + MIGRATION_1_2
│               │   ├── network/                       # AndroidConnectivityMonitor, DefaultBackendReachabilityManager
│               │   ├── ocr/                           # ImagePreprocessor, MlKitOfflineQuestionRecognizer
│               │   ├── preferences/                   # DataStorePreferencesRepository (+ solving_mode_preference)
│               │   └── remote/                        # MathGeniusAiApi, AiApiDtos, RetrofitOnlineAiService
│               └── ui/
│                   ├── designsystem/components/       # Shared M3 components + live AppAvailabilityBadge
│                   ├── screens/home/                  # Dashboard with compact live availability badge
│                   ├── screens/solver/                # Orchestrated local/hybrid solving + fallback & unsupported notices
│                   ├── screens/ai/AskAiScreen.kt      # Natural-language, word problems, offline local fallback & honest notices
│                   ├── screens/details/               # Deterministic steps + mode/connectivity-gated AI Tutor Explanations
│                   ├── screens/scanner/               # Offline CameraX + Crop + Review (+ mode-gated text-only AI OCR assist)
│                   └── screens/settings/              # Theme, Solving Mode selector (Automatic / Offline Only / Online Preferred), Backend URL
│
└── backend/                       # Independent Python / Django REST Framework service
    ├── manage.py
    ├── requirements.txt
    ├── .env.example
    ├── mathgenius_backend/        # Base, development & hardened HTTPS production settings
    ├── core/                      # RequestID & 32 KiB size middleware, DRF throttling, secret log filter, expression validator, anonymous UsageMetric
    ├── ai_service/                # AIProviderAdapter ABC, GeminiProviderAdapter, OpenAICompatibleProviderAdapter, JSON schemas, cost estimator
    ├── question_parser/           # QuestionUnderstandingService, WordProblemService, OcrInterpretationService
    ├── solution_explainer/        # SolutionExplainerService (6 educational tutoring modes)
    └── api/                       # Versioned `/api/v1/` endpoints, serializers & automated test suite
```

---

## 3. Connectivity & Backend Reachability Architecture (Phase 5)

### A. `AndroidConnectivityMonitor`
- Uses `ConnectivityManager.registerDefaultNetworkCallback` (API 26+) inside a cold `callbackFlow`, exposed through `.distinctUntilChanged().shareIn(scope, SharingStarted.WhileSubscribed(5_000L), replay = 1)`.
- Unregisters the `NetworkCallback` automatically in `awaitClose` once no UI collectors remain (zero leaked callbacks, zero background services, zero polling loops).
- Requires **ONLY** `android.permission.ACCESS_NETWORK_STATE` — zero location or phone-state permissions.
- Conservative classification (`classifyCapabilities`): requires BOTH `NET_CAPABILITY_INTERNET` and `NET_CAPABILITY_VALIDATED` so airplane mode, dead Wi-Fi routers, and unauthenticated captive portals immediately report `ConnectivityStatus.OFFLINE` rather than issuing doomed cloud requests.
- On `onLost`, re-queries `cm.activeNetwork` so Wi-Fi → mobile data handover transitions cleanly to `ONLINE_METERED` without flashing false `OFFLINE` states.

### B. `DefaultBackendReachabilityManager`
- Calls only the unthrottled `GET /api/v1/health/` endpoint — **zero paid AI calls**.
- **Caching & Storm Prevention**:
  - Healthy cache TTL: `30,000 ms` (`Reachable` / `AiProviderUnconfigured`).
  - Failure cooldown: `20,000 ms` (or server `Retry-After` clamped to `5s–120s` on HTTP 429).
  - Single-flight `Mutex`: concurrent callers awaiting reachability share one `/api/v1/health/` check instead of issuing duplicate requests.
- **Event-Driven Invalidation (No Polling)**: Passively combines `ConnectivityMonitor.connectivityStatus` and `PreferencesRepository.userPreferences`, probing only on meaningful transitions (startup when online, offline → online recovery, leaving `OFFLINE_ONLY`, or changing `aiBackendBaseUrl`).
- **Runtime Failure Feedback**: Whenever any AI endpoint fails mid-request (`NetworkError`, `Timeout`, `RateLimited`, HTTP `5xx`, `InvalidResponse`, `NotConfigured`), `reportRuntimeFailure(...)` immediately puts the backend into cooldown so subsequent user actions fall back locally without hanging.
- **Strict Offline Only Guarantee**: When `SolvingModePreference.OFFLINE_ONLY` is active, both passive observation and explicit `refreshHealth(force = true)` return `BackendReachabilityState.OfflineOnlyMode` with **0 network requests**.

### C. User-Facing Availability States (`AppAvailabilitySnapshot`)

| `AvailabilityPhase` | Banner Copy | Trigger Condition |
| --- | --- | --- |
| `ONLINE_AI_AVAILABLE` | `Online — AI available` | Mode ≠ Offline Only, device validated online, `/api/v1/health/` returned `ok` & `aiConfigured = true` |
| `OFFLINE_LOCAL_ACTIVE` | `Offline — Local mathematics engine active` | `Offline Only` mode selected OR device offline / airplane mode / unvalidated network |
| `CONNECTING` | `Connecting — Checking backend availability` | Device online and `/api/v1/health/` probe in flight |
| `AI_UNAVAILABLE_LOCAL_READY` | `AI unavailable — Local solving still available` | Device online, but backend URL empty, backend unreachable/timed out/5xx/429, or server `aiConfigured = false` |
| *(Unsupported Question State)* | `Unsupported offline question — Online assistance required` | Question outside `:math-core` offline scope while offline, unreachable, or in Offline Only mode |

---

## 4. Intelligent Solving Modes & Fallback Matrix (`IntelligentMathOrchestrator`)

| Solving Mode | Solver Screen (Direct Math) | Solver Screen (Prose / Unsupported) | Ask AI Screen (Natural Language / Word Problems) | AI Explanations & Text-Only OCR Assist |
| --- | --- | --- | --- | --- |
| **Automatic** *(Default)* | Instant local `:math-core` solve & verification (0 network calls) | Escalates to cloud AI when reachable → verifies locally via `:math-core`; otherwise shows honest *Online assistance required* | Uses cloud AI + local `:math-core` verification when reachable; automatically solves supported expressions locally on offline/backend failure | Enabled when backend reachable; clear offline/unavailable guidance otherwise |
| **Offline Only** | Local `:math-core` solve (0 network calls) | Never contacts backend; shows *Offline Only* guidance | Never contacts backend; solves supported math locally or shows *Offline Only* notice | Strictly blocked (0 network calls) with clear notice |
| **Online Preferred** | Calls cloud AI first when reachable → verifies via `:math-core` (if LLM garbles expression, falls back directly to `:math-core` on original input!); falls back locally on offline/timeout/429/5xx/malformed/unconfigured | Same cloud-first + local fallback pipeline | Cloud AI first when reachable → local verification; automatic local fallback for supported expressions on any failure | Enabled when backend reachable; clear fallback notice otherwise |

### Duplicate History & Input Safety
- `saveUniqueSolution` guards Room persistence with a `Mutex` and a `2,000 ms` signature window (`originalQuestion | normalizedExpression | finalAnswer`), ensuring rapid button taps or online-to-offline fallback paths write **at most one** `SolutionEntity` row.
- `SolverViewModel` rejects duplicate concurrent solves while `isSolving` is active and preserves the student's `MathExpressionBuffer` input across online/offline transitions and errors.
- Camera OCR (`ScannerViewModel` + `MlKitOfflineQuestionRecognizer`) remains 100% offline and never uploads images; only optional user-triggered `Ask AI to Interpret OCR Text` sends text, and only when mode + reachability allow.

---

## 5. Android Networking, Permissions & APK Impact

- **Dependencies Added in Phase 5**: **None** (0 new third-party libraries; built purely on Android platform `ConnectivityManager`, Kotlin Coroutines/Flow, and existing Phase 1–4 stack).
- **Debug APK Size**: `60,309,548` bytes (`57.52 MB`) vs. Phase 4 baseline `60,303,080` bytes (`57.51 MB`) — **`+6,468 bytes` (`+6.3 KB`)**.
- **Manifest Permissions (`aapt2 dump permissions`)**:
  - `android.permission.CAMERA` (Phase 3 — requested at runtime only on entering Scanner)
  - `android.permission.INTERNET` (Phase 4 — optional Django backend only)
  - `android.permission.ACCESS_NETWORK_STATE` (Phase 5 — `ConnectivityManager.registerDefaultNetworkCallback`; zero location, storage, or background service permissions)
  - `com.mathgenius.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (AndroidX Core standard internal receiver permission)

---

## 6. Known Limitations

- **Offline Topic Scope**: Offline solving covers Arithmetic, Fractions, Percentages, Algebra, Linear Equations, Quadratic Equations, and Powers & Roots (Phase 2). Geometry proofs, Trigonometry, Calculus, Statistics, and Probability remain deferred to Phase 6+.
- **Local Backend Configuration**: Debug builds default to `http://10.0.2.2:8000/` for Android Emulator testing; release builds require an explicit HTTPS backend URL in Settings and a deployed Django server with a configured provider API key to enable online AI features.
- **Physical Device Verification**: Phase 5 was verified on JVM unit tests, Robolectric Compose UI tests, Django backend tests, and the `Pixel_4_API_30` Android emulator (including Airplane Mode); no physical Android handset was connected during this build cycle.
