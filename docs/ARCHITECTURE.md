# Math Genius — Architecture Guide (Phase 4)

## 1. Architectural Principles

Math Genius follows **MVVM + Clean Architecture** on Android coupled with a decoupled, provider-independent **Django REST Framework** backend (`backend/`):

1. **Deterministic Calculation Authority (`:math-core`)**: An LLM interprets natural-language questions, translates word problems, and generates educational explanations — it **never replaces** `:math-core`. All supported calculations and independent answer verification remain exclusively on-device inside `OfflineMathematicsSolver` + `OfflineAnswerVerifier`.
2. **Mathematical Safety Firewall (`AiTutorRepository`)**: Every candidate expression returned by the AI backend is validated on the server (`core/validators.py`) AND passed through `:math-core` locally on Android. Unsupported or malformed LLM expressions are explicitly surfaced as `UNABLE_TO_VERIFY` / `NOT_VERIFIED` ("AI Explanation Only") — green `VERIFIED` is never rendered from an LLM response alone.
3. **Backend-Only Secrets & Privacy**: All LLM credentials (`GEMINI_API_KEY` / `OPENAI_API_KEY`) live strictly in backend environment variables. Android contains zero provider keys, uses zero mandatory accounts, sends only text (never raw camera photos) to `/api/v1/ai/interpret-ocr/`, and enforces HTTPS-only transport in release builds via `network_security_config.xml`.
4. **Offline Independence**: All Phase 2 offline solving and Phase 3 bundled ML Kit OCR continue operating cleanly without internet or backend availability. Phase 4 makes online AI explicitly accessible without claiming Phase 5 automatic mode switching.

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
│   ├── schemas/                   # Exported Room schemas (1.json, 2.json)
│   └── src/
│       ├── debug/res/xml/network_security_config.xml  # Cleartext allowed ONLY for 10.0.2.2/localhost
│       └── main/
│           ├── res/xml/network_security_config.xml    # Strict HTTPS-only in release
│           └── java/com/mathgenius/app/
│               ├── di/AppContainer.kt                 # Lazy DI wiring offline engine, OCR, Retrofit AI & AiTutorRepository
│               ├── domain/
│               │   ├── contract/                      # OnlineAIService, OfflineQuestionRecognizer, ConnectivityMonitor
│               │   ├── model/                         # SolutionRecord, UserPreferences (+ aiBackendBaseUrl)
│               │   └── repository/                    # SolutionRepository, PreferencesRepository, AiTutorRepository
│               ├── data/
│               │   ├── local/                         # Room AppDatabase v2 + MIGRATION_1_2
│               │   ├── ocr/                           # ImagePreprocessor, MlKitOfflineQuestionRecognizer
│               │   ├── preferences/                   # DataStorePreferencesRepository
│               │   └── remote/                        # MathGeniusAiApi, AiApiDtos, RetrofitOnlineAiService
│               └── ui/
│                   ├── screens/ai/AskAiScreen.kt      # Natural-language, word problems, hints & local verification
│                   ├── screens/details/               # Deterministic steps + optional AI Tutor Explanations panel
│                   ├── screens/scanner/               # CameraX + Crop + Review (+ text-only AI OCR interpretation)
│                   └── screens/settings/              # Theme, UI prefs + optional AI backend URL & health test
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

## 3. AI Provider Selection & Multi-Provider Abstraction

| Provider | Model | Structured JSON | Privacy / Retention | Approx. Cost / 1M Tokens (In / Out) | Role in Phase 4 |
| --- | --- | --- | --- | --- | --- |
| **Google Gemini (`google-genai` >= 3.8.0)** | `gemini-4-hydrogen` (default) / `gemini-3.5-flash-lite` (budget) | Native strict JSON Schema via Interactions API (`response_format`) | Explicit `store=False` per call; paid tier zero training | `$1.50 / $7.50` (`hydrogen`); `$0.30 / $2.50` (`3.5-flash-lite`) | **Primary Selected Adapter** (`GeminiProviderAdapter`) |
| **OpenAI-Compatible (`httpx`)** | `gpt-4o-mini` (configurable via `OPENAI_MODEL` / `OPENAI_BASE_URL`) | Strict `json_schema` mode | Zero training on API tier | `$0.15 / $0.60` (`gpt-4o-mini`) | **Secondary Drop-in Adapter** (`OpenAICompatibleProviderAdapter`) |
| **Anthropic Claude** | Claude Haiku / Sonnet | Tool-use / JSON mode | Zero training on API tier | `$0.10–$3.00 / $0.50–$15.00` | Plugs behind `AIProviderAdapter` or OpenAI-compatible gateway without Android changes |

Switching providers requires only changing `AI_PROVIDER` and server environment keys — **zero Android app updates**.

---

## 4. End-to-End Hybrid Data Flow

```text
Android (Ask AI / Solution Details / Scanner OCR Review)
  │ HTTPS JSON (text only; zero API keys; zero camera images)
  ▼
Django REST API (/api/v1/ai/*)
  ├─ RequestIDMiddleware + RequestSizeLimitMiddleware (32 KiB)
  ├─ Anon Rate Throttling (15/min burst, 120/hr sustained)
  ├─ Strict DRF Serializer Validation
  ├─ AIProviderAdapter -> Gemini Interactions API (store=False, strict JSON Schema)
  ├─ Expression Safety & Phase-2 Scope Validator (core/validators.py)
  └─ Anonymous UsageMetric (tokens/latency/cost only — ZERO question text stored)
  │
  ▼ Structured JSON Response
Android AiTutorRepository (Mathematical Safety Firewall)
  ├─ Supported expression -> Phase 2 OfflineMathematicsSolver + OfflineAnswerVerifier
  │    └─ Displays authoritative deterministic answer + real VerificationStatus -> Room (SolvingMode.HYBRID)
  └─ Unsupported / invalid expression -> Displays "AI Explanation Only — Unable to Verify / Not Verified"
```

---

## 5. Android Networking & APK Impact

- Dependencies added: `retrofit:2.11.0`, `converter-kotlinx-serialization:2.11.0`, `okhttp:4.12.0`, `kotlinx-serialization-json:1.8.1`.
- Debug APK size delta vs. Phase 3: **`+529.0 KB`** (`59,685,837` bytes → `60,227,529` bytes / `57.44 MB`).
- Manifest permissions: `CAMERA` (Phase 3) and `INTERNET` (Phase 4 optional backend only). `network_security_config.xml` blocks cleartext HTTP in release builds while allowing `10.0.2.2`/`localhost` only in `debug`.
