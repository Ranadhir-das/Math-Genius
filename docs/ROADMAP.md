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

## Phase 6 — Geometry Diagrams & Advanced Mathematics (Completed / Current)
- Dedicated pure-JVM `:math-core` Geometry engine (Angles & Lines, Triangles + Pythagoras/Heron/Law of Cosines/Similarity/Congruence, Quadrilaterals & Polygons, Circles + Arc/Sector/Chord/Tangent, Coordinate Geometry + Line Intersection).
- Native Jetpack Compose Canvas `InteractiveGeometryDiagramCard` (zoom, pan, Reset View, step-synchronized highlights, unknown markers, coordinate grid) and `NumberLineCard` (inequalities).
- Modular offline Advanced Mathematics processors: Trigonometry, 2-Variable Linear Systems, Linear & Compound Inequalities, Logarithms & Exponential Equations, Exact Matrices (`1×1`–`4×4`, `2×2` inverse), Arithmetic/Geometric Sequences & Series, and Statistics & Probability.
- Populated offline `FormulaLibraryScreen`, category quick-examples, and Solver topic templates.

## Phase 7 — Symbolic Calculus, 3D Geometry & Production Release Readiness (Next, Awaiting Approval)
- Symbolic Calculus engine (limits, differentiation rules, definite/indefinite integration) and 3D solid geometry/volumes.
- Expanded 3×3 systems/inverses, probability distributions, and interactive graphing.
- Optional downloadable on-device Vision-to-LaTeX OCR pack behind `OfflineQuestionRecognizer` for complex handwriting.
- Multi-language localization packs beyond English and signed Play App Bundle (`.aab`) release pipeline.
