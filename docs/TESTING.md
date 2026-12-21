# Math Genius — Testing Strategy & Verification (Phase 6)

## Automated Test Suites (95 JVM/Backend Automated Tests + 4 Android Instrumented Tests)

### 1. Pure-JVM Mathematics Engine (`:math-core:test` — 38 tests, 0 failures)
- **Phase 6 Geometry Suite (`GeometryEngineTest` — 4 test suites)**:
  - Angles & lines (complementary, supplementary, vertical, straight line, around point, parallel corresponding & co-interior + invalid domain rejections).
  - Triangles (missing angle, exterior angle, Pythagoras exact/leg/radical, base/height area, Heron's formula, SAS Law of Cosines, similar triangles, congruence `SSS` + honest rejection of triangle-inequality violations and insufficient `SSA`/`AAA`).
  - Quadrilaterals, polygons, circles & coordinate geometry (square, rectangle, parallelogram + invalid side<height, rhombus, trapezium, regular polygon + invalid `n=2`, circle, arc/sector + invalid angle, chord + `d≥r` rejection, external tangent + `d≤r` rejection, distance, midpoint, vertical undefined slope, line equation, unique & parallel line intersections).
  - `MathStepsJsonCodec` round-trip verification for `GeometryDiagramData`, `givenSummary`, and `unknownSummary`.
- **Phase 6 Advanced Mathematics Suite (`AdvancedMathSolversTest` — 5 test suites)**:
  - Trigonometry (deg↔rad, exact unit-circle values, `tan(90°)` undefined, bare `sin(30)` `AMBIGUOUS_INPUT` guard, approximate `sin(25°)`, Pythagorean identity & Q2 ratio recovery, trig equations `sin(x)=1/2` & `sin(x)=2` no-solution, right-triangle trig with diagram).
  - Linear systems (elimination, substitution, matrix methods, parallel no-solution, dependent infinite solutions, non-linear rejection).
  - Inequalities (positive division, negative-coefficient sign-flip step, compound & negative-flip compound inequalities, degenerate all-reals/contradiction, `NumberLineData` JSON round-trip).
  - Logarithms & exponential equations (exact rational logs, change-of-base approx, product/quotient properties, exponential & log equations, `2^x = -4` no-solution, domain errors `log(0)`, `log(-5)`, `log_1(10)`, `log(-2, 8)`).
  - Matrices, sequences/series, statistics & probability (matrix add/sub/scalar/mul, 3×3 det, 2×2 inverse + singular rejection, `matrix_solve`, dimension mismatch; `ap_nth`/`ap_sum`/`gp_nth`/`gp_sum`, `r=1`, sequence auto-detect + non-AP/GP rejection; mean, median, mode, population vs sample variance/stddev + `n=1` sample rejection, classical probability, complement, independent events, `5!`, `0!`, `nPr`, `nCr`, invalid probability/combinatorics bounds).
- **Phase 2 & 3 Regression (29 tests)**: `AlgebraAndEquationsSolverTest` (3), `ArithmeticAndPowersSolverTest` (3), `FractionsAndPercentagesSolverTest` (3), `ParserEdgeCasesAndVerificationTest` (5), `MathCategoryAndModeTest` (2), `MathExpressionBufferTest` (7), `MathOcrPostProcessorTest` (6).

### 2. Android JVM Unit, Networking, Switching & Compose UI (`:app:testDebugUnitTest` — 40 tests, 0 failures)
- **Phase 6 Additions (`GeometryAndAdvancedUiTest` — 3 tests)**:
  - Renders native Compose `InteractiveGeometryDiagramCard` (`pythagoras a=3, b=4`, active step highlight, Given/Find chips) and `NumberLineCard` (`[-3, ∞)`) via Robolectric Compose testing.
  - Verifies `FormulaLibraryScreen` offline badge, category filtering (`Geometry`), and worked-example launch callback.
  - Verifies `IntelligentMathOrchestrator` solves Phase 6 Geometry & Trigonometry completely offline in `OFFLINE_ONLY` mode (persisting diagram JSON to Room) while honestly flagging deferred Calculus (`derivative(x^2)`) as `UnsupportedOfflineRequiresOnline`.
- **Phase 1–5 Regression (37 tests)**: All connectivity, reachability, orchestrator, switching UI, Retrofit `MockWebServer`, Mathematical Safety Firewall, Room v1→v2 migration, DAO, DataStore, Scanner/OCR, Solver, Solution Details, and Navigation Compose tests pass without regression.

### 3. Django REST Backend Regression Suite (`backend/` — 17 tests, 0 failures)
- `test_health_and_security.py` (4), `test_endpoints_and_validation.py` (8), `test_provider_adapters.py` (3), `test_privacy_and_rate_limits.py` (2).

### 4. Android Instrumented Suite (`:app:assembleDebugAndroidTest` — 4 tests compiled cleanly)
- `AppDatabaseInstrumentedTest` (1), `AndroidConnectivityMonitorInstrumentedTest` (1), `MlKitOfflineMathOcrInstrumentedTest` (2) — verified compile-clean for Phase 6 (`app-debug-androidTest.apk`).

---

## Static Analysis, Permissions & Security Audit
- **Android Lint (`:app:lintDebug`)**: **0 errors**, **0 non-dependency code warnings** (32 dependency/targetSdk version advisories only).
- **Permissions (`aapt2 dump permissions`)**: Unchanged from Phase 5 — `CAMERA`, `INTERNET`, `ACCESS_NETWORK_STATE`, and AndroidX `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`.
- **Room Schemas**: `git diff app/schemas/` shows **0 changes** (full v1 → v2 migration preservation).
- **Secret Scan**: Zero provider keys or credentials in source, resources, or docs.
- **Physical Device Status**: No physical Android handset was connected via ADB during Phase 6 verification.

---

## Commands

```bash
# 1. Backend regression tests
cd backend && .venv/bin/python manage.py test --verbosity=1

# 2. Android & math-core tests, Lint, and Debug / AndroidTest APKs
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew :math-core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest
```
