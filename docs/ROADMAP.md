# Math Genius — Development Roadmap

## Phase 1 — Foundation & Architecture (Completed)
- Multi-module Gradle foundation (`:app` + pure-JVM `:math-core`), Material 3 design system, Navigation Compose, Room v1, DataStore preferences, and architecture contracts.

## Phase 2 — Offline Mathematics Engine (Completed)
- Exact `Rational`/`Radical`/`Polynomial` core, recursive-descent expression/equation parser, Arithmetic, Fractions, Percentages, Algebra, Linear & Quadratic Equations, Powers & Roots, operation-driven steps, independent `OfflineAnswerVerifier`, interactive step viewer, and Airplane Mode verification.

## Phase 3 — Offline Camera Scanning & Mathematical OCR (Completed)
- CameraX live capture, zero-permission Photo Picker gallery import, interactive crop/rotate, low-RAM preprocessing, bundled offline ML Kit v2 + `:math-core` 2D spatial post-processor, Recognition Preview & Correction, Room migration v1 → v2 (`input_source`), and Airplane Mode verification.

## Phase 4 — Online AI Intelligence & Backend Integration (Completed)
- Independent Python / Django REST Framework backend (`backend/`) with versioned `/api/v1/` API (`health`, `understand-question`, `word-problem`, `explain-solution`, `interpret-ocr`).
- Provider-independent `AIProviderAdapter` layer (primary: Google Gemini `google-genai` Interactions API with `store=False` & strict JSON Schema; secondary: OpenAI-compatible adapter).
- Privacy, security, and cost controls: server-only secrets, secret log redaction, 32 KiB payload cap, per-IP burst/sustained rate limiting, anonymous `UsageMetric` cost tracking (zero student question storage), and HTTPS-hardened production settings.
- Android `RetrofitOnlineAiService`, `AiTutorRepository` Mathematical Safety Firewall, `AskAiScreen`, AI Tutor Explanations panel in `SolutionDetailsScreen`, text-only OCR interpretation in `RecognitionReviewContent`, and optional Backend URL / Health Check in `SettingsScreen`.

## Phase 5 — Intelligent Online/Offline Switching (Completed / Current)
- Real Android `ConnectivityManager` + `NetworkCallback` reactive monitoring (`AndroidConnectivityMonitor`, `ACCESS_NETWORK_STATE` only, zero location permissions, safe `awaitClose` unregistration).
- Lightweight `/api/v1/health/` backend reachability manager (`DefaultBackendReachabilityManager`) with `30s` healthy TTL cache, `20s` failure cooldown, single-flight deduplication, URL-change & recovery invalidation, and zero paid AI calls.
- Three configurable **Solving Modes** in Settings (**Automatic** default, **Offline Only**, **Online Preferred**) backed by `IntelligentMathOrchestrator`.
- Automatic fallback to `:math-core` across offline states, unreachable backends, timeouts, HTTP 429, HTTP 5xx, malformed responses, and unconfigured providers without duplicating Room history entries or weakening independent local verification.
- Consistent live availability indicators across Home, Solver, Ask AI, Solution Details, and Settings.

## Phase 6 — Geometry Diagrams & Advanced Offline Mathematics (Next, Awaiting Approval)
- Expand offline topics (Geometry with interactive diagrams, Trigonometry, Calculus, Statistics, Probability, and populated Formula Library content).
- Optional downloadable on-device Vision-to-LaTeX OCR pack behind `OfflineQuestionRecognizer` for handwriting and complex 2D notation.
- Multi-language localization packs beyond English and production Play App Bundle (`.aab`) release signing.
