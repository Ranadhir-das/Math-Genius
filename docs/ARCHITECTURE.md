# Math Genius — Architecture Guide (Phase 6)

## 1. Architectural Principles

Math Genius follows **MVVM + Clean Architecture** on Android coupled with a pure-JVM deterministic `:math-core` module, a reactive Phase 5 online/offline switching layer, and an optional provider-independent **Django REST Framework** backend (`backend/`):

1. **Pure-JVM Deterministic Engine (`:math-core`)**: All Phase 2 core mathematics and Phase 6 Geometry & Advanced Mathematics processors run 100% offline in pure Kotlin/JVM with **zero Android, Compose, network, or external CAS dependencies**. Exact `Rational`, `SimplifiedRadical`, and `BigInteger` arithmetic is used wherever exact representations exist; approximations are explicitly prefixed with `≈` and verified with `APPROXIMATELY_VERIFIED` rather than falsely claiming exact equivalence.
2. **Modular Topic Separation**: Every geometry domain and advanced topic lives in its own independently testable processor emitting structured `MathStep` explanations, optional `GeometryDiagramData` / `NumberLineData`, and genuine independent verification results.
3. **Structured Diagram & Persistence Design (Zero Schema Migration)**: Geometry diagrams and inequality number lines are produced as pure-Kotlin data models inside `:math-core`, serialized into Room's existing `solution_steps_json` column via zero-dependency `MathStepsJsonCodec`, and rendered natively on Android via Jetpack Compose `Canvas` (`InteractiveGeometryDiagramCard`, `NumberLineCard`). Existing Room v1 → v2 schemas (`1.json`, `2.json`) remain untouched and 100% backward compatible.
4. **Online/Offline & Mathematical Safety Firewall**: Supported Phase 2 & Phase 6 topics solve completely offline across `Automatic`, `Offline Only`, and `Online Preferred` modes. Unsupported topics (e.g., Calculus derivatives/integrals/limits, complex multi-term trig equations, degree ≥ 3 polynomials) return honest `UNSUPPORTED_OPERATION` / `Online assistance required` notices and never display a fabricated green `VERIFIED` state.

---

## 2. Repository Layout (Phase 6 Additions Highlighted)

```text
MathGenius/
├── math-core/                     # Pure Kotlin/JVM module (zero Android/network/3P CAS deps)
│   └── src/main/kotlin/com/mathgenius/math/
│       ├── contract/              # MathematicsSolver, QuestionParser, StepGenerator, AnswerVerifier
│       ├── model/                 # MathCategory, MathEngineModels (+ geometryDiagram, numberLine), MathInputModel
│       ├── geometry/              # [Phase 6] GeometryModels, GeometryFormatting, GeometryEngine,
│       │                          #   AnglesAndLinesSolver, TriangleGeometrySolver, PolygonGeometrySolver,
│       │                          #   CircleGeometrySolver, CoordinateGeometrySolver
│       ├── ocr/                   # OcrModels, MathOcrPostProcessor
│       └── engine/
│           ├── OfflineMathematicsSolver.kt  # Unified router across Phase 2 + Phase 6 processors
│           ├── advanced/          # [Phase 6] TrigonometrySolver, LinearSystemSolver, InequalitySolver,
│           │                      #   LogExpSolver, MatrixSolver, SequenceSeriesSolver, StatisticsProbabilitySolver
│           ├── number/            # Rational, SimplifiedRadical, Polynomial, ComplexNumber
│           ├── parser/            # MathTokenizer, MathExpressionParser, MathAst, OfflineQuestionParser
│           ├── evaluator/         # NumericEvaluator
│           ├── solver/            # EquationSolver, FractionOperationSolver, PercentageSolver
│           ├── symbolic/          # SymbolicAlgebraProcessor
│           ├── steps/             # OfflineStepGenerator
│           ├── verification/      # OfflineAnswerVerifier & IndependentAstEvaluator
│           └── serialization/     # MathStepsJsonCodec (encodes steps, verification, diagrams & number lines)
│
├── app/                           # Android Jetpack Compose application (minSdk 26, compileSdk 36)
│   ├── schemas/                   # Exported Room schemas (1.json, 2.json — unchanged in Phase 6)
│   └── src/main/java/com/mathgenius/app/
│       ├── di/AppContainer.kt
│       ├── domain/
│       │   ├── contract/          # OnlineAIService, OfflineQuestionRecognizer, ConnectivityMonitor
│       │   ├── model/             # SolutionRecord, UserPreferences, AppAvailabilityStatus
│       │   ├── orchestrator/      # IntelligentMathOrchestrator (Phase 5 + Phase 6 offline-first routing)
│       │   └── repository/        # SolutionRepository, PreferencesRepository, AiTutorRepository
│       ├── data/
│       │   ├── local/             # Room AppDatabase v2 + MIGRATION_1_2
│       │   ├── network/           # AndroidConnectivityMonitor, DefaultBackendReachabilityManager
│       │   ├── ocr/               # ImagePreprocessor, MlKitOfflineQuestionRecognizer
│       │   ├── preferences/       # DataStorePreferencesRepository
│       │   └── remote/            # MathGeniusAiApi, RetrofitOnlineAiService
│       └── ui/
│           ├── designsystem/components/
│           │   ├── GeometryDiagramCanvas.kt  # [Phase 6] Interactive Compose Canvas geometry renderer
│           │   ├── NumberLineCanvas.kt       # [Phase 6] Compose Canvas inequality number line
│           │   └── MathGeniusComponents.kt   # Shared M3 components + AppAvailabilityBadge
│           ├── screens/formulas/  # [Phase 6] Populated offline FormulaCatalog & FormulaLibraryScreen
│           ├── screens/category/  # CategoryOverviewScreen with active status & quick examples
│           ├── screens/solver/    # SolverScreen with topic templates + live diagram/number-line preview
│           ├── screens/details/   # SolutionDetailsScreen with step-synced interactive geometry diagrams
│           ├── screens/ai/        # AskAiScreen
│           ├── screens/scanner/   # Offline CameraX + ML Kit OCR Review
│           └── screens/settings/  # Theme, Solving Mode selector & Backend configuration
│
└── backend/                       # Independent Python / Django REST Framework service (Phase 4)
```

---

## 3. Geometry Diagram Architecture (Phase 6)

1. **Structured Math-Core Output**: Each geometry solver computes exact mathematical coordinates (`Point2D`) and emits a `GeometryDiagramData` model containing `points`, `segments`, `polygons`, `circles`, `angleArcs`, `sectors`, optional `coordinateGrid`, `givens`, and `unknownLabel`. Every drawable primitive carries `isUnknown` and `highlightStepIds: Set<Int>`.
2. **Persistence**: `MathStepsJsonCodec` encodes `GeometryDiagramData` and `NumberLineData` directly inside Room's `solution_steps_json` text column so reopened History items retain full interactive diagrams offline.
3. **Native Compose Canvas Rendering**: `InteractiveGeometryDiagramCard` computes an aspect-preserving bounding box, renders grid/axes, translucent polygons/sectors, circles, dashed altitudes/transversals, 90° right-angle squares, angle arcs, and pill-backed dimension labels. As the student steps through `SolutionDetailsScreen`, passing `activeStepNumber` dynamically highlights the exact geometric elements referenced by that step. Pinch-to-zoom (`0.75×`–`2.75×`), drag pan, and `Reset View` operate smoothly without external graphics libraries.

---

## 4. Verification Strategy Across Phase 6 Topics

| Domain | Independent Verification Method | Status Semantics |
| --- | --- | --- |
| **Angles & Lines / Triangles** | Exact sum checks (`90°`, `180°`, `360°`), Pythagorean back-substitution (`a² + b² = c²`), Heron vs `½bc·sin(A)`, Law of Sines cross-check, constant similarity ratio check | `VERIFIED` (exact rational/integer) or `APPROXIMATELY_VERIFIED` (irrational/trig) |
| **Polygons & Circles** | Exact reverse dimension identities (`2A/C = r`, `A_sector = ½rL`, `(c/2)² + d² = r²`, `t² + r² = D²`, interior + exterior = `180°`) | `VERIFIED` / `APPROXIMATELY_VERIFIED` |
| **Coordinate Geometry** | Distance squared check, vector bisection (`M − A = B − M`), dual-point / dual-line exact substitution | `VERIFIED` / `APPROXIMATELY_VERIFIED` |
| **Trigonometry** | Exact unit-circle + `sin²θ + cos²θ = 1` check; trig equation back-substitution into original equation; bare-angle ambiguity guard (`AMBIGUOUS_INPUT`) | `VERIFIED` (special exact angles) / `APPROXIMATELY_VERIFIED` (non-standard) |
| **2-Var Linear Systems** | Independent `IndependentAstEvaluator` back-substitution into **both** original unsimplified AST equations | `VERIFIED` |
| **Inequalities** | 3-point sample check (boundary inclusivity + strictly interior true + strictly exterior false) directly in original AST | `VERIFIED` |
| **Logs & Exponentials** | Exact power identity `b^y = x` (or residual `< 10⁻⁹` for irrational logs) + strict domain check (`arg > 0`, `b > 0`, `b ≠ 1`) | `VERIFIED` (exact rational) / `APPROXIMATELY_VERIFIED` (irrational) |
| **Matrices** | Exact `A · A⁻¹ = I₂`, `A · X = B`, `det(Aᵀ) = det(A)`, `det(AB) = det(A)·det(B)`, reverse add/sub checks | `VERIFIED` |
| **Sequences & Series** | Direct iterative term-by-term recurrence/summation check (exact `Rational`) | `VERIFIED` |
| **Statistics & Probability** | Zero-deviation identity `∑(x − μ) = 0`, computational variance identity `∑x² − nμ²`, order-statistic balance, `P(A)+P(A')=1`, combinatorial `C(n,r)·r! = P(n,r)` | `VERIFIED` / `APPROXIMATELY_VERIFIED` (irrational `σ`/`s`) |

---

## 5. Online/Offline Switching & Performance Impact

- **Offline-First Guarantee**: All 7 implemented categories (`Arithmetic`, `Fractions`, `Algebra`, `Geometry`, `Trigonometry`, `Statistics`, `Probability`) work 100% offline in Airplane Mode and in `Offline Only` mode.
- **Bounds for 3GB/4GB RAM Phones**: Input length ≤ 500 chars, parser depth ≤ 64, matrices ≤ `4×4`, datasets ≤ 200 items, factorials ≤ `100!`, combinatorics `n ≤ 200`, GP exponent `n ≤ 100`, polygon `n ≤ 1000` (plotted vertices capped at 24).
- **Dependencies & Permissions**: **0** new third-party dependencies, **0** new Android permissions (`CAMERA`, `INTERNET`, `ACCESS_NETWORK_STATE` unchanged from Phase 5).
- **Debug APK Size**: `60,796,883` bytes (`57.98 MB`) vs. Phase 5 `60,309,548` bytes (`57.52 MB`) — **`+487,335 bytes` (`+475.9 KB` / `+0.81%`)**.

---

## 6. Known Limitations & Deferred Topics

- **Deferred to Future Phases**:
  - **Calculus**: Symbolic limits, differentiation, and integration remain honestly marked unsupported offline.
  - **Advanced Geometry**: 3D solid geometry/volumes, formal Euclidean multi-step geometric proofs, arbitrary non-cyclic/concave polygon decomposition, and circle inscribed-angle / intersecting-chord-secant proofs.
  - **Advanced Algebra & Linear Algebra**: Polynomial equations of degree `≥ 3`, `≥ 3`-variable linear systems, non-linear systems, `3×3` / `4×4` matrix inversion & eigenvalues, rational/polynomial inequalities, and infinite series convergence.
  - **Advanced Trigonometry & Probability**: Multi-term trig equations (`sin(x) + cos(x) = 1`), double/half-angle symbolic simplification, conditional probability (`Bayes`), and probability distributions (binomial/normal).
  - **Physical Device Verification**: Phase 6 was verified via JVM unit tests, Robolectric Compose UI tests, Django backend regression tests, and Android APK/AndroidTest compilation; no physical Android device was attached via ADB during this build cycle.
