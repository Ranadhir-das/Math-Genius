# Math Genius — Development Roadmap

## Phase 1 — Foundation & Architecture (Completed)
- Multi-module Gradle foundation (`:app` + pure-JVM `:math-core`), Material 3 design system, Navigation Compose, Room v1, DataStore preferences, and architecture contracts.

## Phase 2 — Offline Mathematics Engine (Completed)
- Exact `Rational`/`SimplifiedRadical`/`Polynomial` core, recursive-descent parser, Arithmetic, Fractions, Percentages, Algebra, Linear & Quadratic Equations, Powers & Roots, operation-driven steps, independent `OfflineAnswerVerifier`, interactive step viewer, and Airplane Mode verification.

## Phase 3 — Offline Camera Scanning & Mathematical OCR (Completed)
- CameraX live capture, zero-permission Photo Picker gallery import, interactive crop/rotate, low-RAM preprocessing, bundled offline ML Kit v2 + `:math-core` 2D spatial post-processor, Recognition Preview & Correction, Room migration v1 → v2 (`input_source`), and Airplane Mode verification.

## Phase 4 — Online AI Intelligence & Backend Integration (Completed)
- Independent Python / Django REST Framework backend (`backend/`) with versioned `/api/v1/` API, `AIProviderAdapter` (Google Gemini `store=False` + OpenAI-compatible adapter), privacy/rate/cost controls, Android `RetrofitOnlineAiService`, `AiTutorRepository` Mathematical Safety Firewall, `AskAiScreen`, AI Tutor Explanations, and text-only OCR interpretation.

## Phase 5 — Intelligent Online/Offline Switching (Completed)
- Real Android `ConnectivityManager` + `NetworkCallback` reactive monitoring (`AndroidConnectivityMonitor`), `/api/v1/health/` TTL/cooldown `DefaultBackendReachabilityManager`, three Solving Modes (**Automatic**, **Offline Only**, **Online Preferred**) in `IntelligentMathOrchestrator`, automatic fallback, live status badges, and duplicate Room history protection.

## Phase 6 — Geometry Diagrams & Advanced Mathematics (Completed)
- Dedicated pure-JVM `:math-core` Geometry engine (Angles & Lines, Triangles, Polygons, Circles, Coordinate Geometry) + Native Compose Canvas `InteractiveGeometryDiagramCard` and `NumberLineCard`.
- Modular offline Advanced Mathematics processors: Trigonometry, 2-Variable Linear Systems, Linear & Compound Inequalities, Logarithms & Exponential Equations, Exact Matrices (`1×1`–`4×4`, `2×2` inverse), AP/GP Sequences & Series, and Statistics & Probability.
- Populated offline `FormulaLibraryScreen`, category quick-examples, and Solver topic templates.

## Phase 7 — Calculus, Performance & Low-RAM Optimization (Completed / Current)
- Pure-Kotlin `:math-core` Symbolic Calculus engine covering Differentiation (power, product, quotient, chain, trig, exp, log, 2nd derivative), Indefinite (`+ C`) & Definite Integration (with singularity detection & derivative/Simpson verification), Limits (direct, `0/0` factoring, one-sided, vertical asymptotes, trig/exp/log at `0`, `±∞`), and Derivative Applications (tangent lines, degree ≤ 3 critical points/extrema/monotonicity, instantaneous & average rates of change).
- Active Calculus UI integration across Home, Category Overview, Formula Library (12 Calculus formulas), and Solver templates.
- Low-RAM & performance optimization across OCR preprocessing (streaming URI decode + compact `ByteArray` buffers), `onTrimMemory` native ML Kit release, preview bitmap recycling, zero-allocation Compose Canvas rendering, SQL `LIMIT` 30-row history pagination, and verified R8 Release APK + Split-ABI Release AAB packaging.

## Phase 8 — Advanced Symbolic Extensions, Physical-Device Profiling & Production Release (Next, Awaiting Approval)
- Physical 3GB/4GB Android handset profiling (cold-start timing, CameraX/ML Kit PSS RSS measurements, signed release APK/AAB verification).
- Extended symbolic capabilities (integration by parts / u-substitution, 3D solid geometry, `3×3` systems & inverses, interactive 2D function graphing).
- Multi-language localization packs beyond English and Play Store production signing/release pipeline.
