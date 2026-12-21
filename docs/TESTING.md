# Math Genius — Testing Strategy & Verification (Phase 7)

## Automated Test Suites (103 JVM/Backend Automated Tests + 4 Android Instrumented Tests)

### 1. Pure-JVM Mathematics Engine (`:math-core:test` — 43 tests, 0 failures)
- **Phase 7 Calculus Suite (`CalculusEngineTest` — 5 comprehensive test suites)**:
  - **Differentiation**: Constants, variable, power rule, polynomial sums/multiples (`d/dx(5x^2 + 3x - 7) = 10x + 3`, `VERIFIED`), product rule (`d/dx(x*sin(x)) = sin(x) + x*cos(x)`), quotient rule, chain rule (`sin(3x^2)`, `e^(2x)`), trig (`sin`, `tan`), log (`ln(x) = 1/x`), general exponential (`2^x`), `sqrt(x)`, 2nd derivative (`d^2/dx^2(x^4) = 12x^2`), alternate notations (`differentiate(...)`, `diff(t^3, t)`), plus negative verification confirming wrong polynomial and trig derivatives return `NOT_VERIFIED`.
  - **Integration**: Indefinite power/constant/sum (`integrate(x^2) = x^3/3 + C`, `integrate(3x^2 + 2x) = x^3 + x^2 + C`), trig (`cos(x) → sin(x) + C`, `sin(x) → -cos(x) + C`), log (`1/x → ln|x| + C`, `VERIFIED`; `1/(2x+3)`), exponential (`e^(3x)`), Unicode `∫(x^2) dx`, definite integrals (`integrate(2x, 0, 3) = 9`, `integrate(x^2, 0, 2) = 8/3`, `integrate(sin(x), 0, pi) = 2`), interior singularity rejection (`integrate(1/x, -1, 1)` → `INVALID_INPUT`), and non-elementary rejection (`integrate(e^(x^2))`, `integrate(sin(x)/x)` → `UNSUPPORTED_OPERATION`).
  - **Limits**: Direct substitution, exact `0/0` polynomial factoring (`(x^2 - 1)/(x - 1)` at `1` → `2`, `(x^3 - 8)/(x - 2)` at `2` → `12`), one-sided & vertical asymptotes (`1/x` at `0+`/`0-`/`0`, `1/x^2` at `0`), domain boundaries (`sqrt(x)` at `0+`/`0-`, `ln(x)` at `0+`, `|x|/x` at `0+`/`0-`/`0`), fundamental trig/exp/log limits (`sin(x)/x`, `sin(3x)/(2x)`, `tan(2x)/x`, `(1-cos(x))/x^2`, `(1-cos(x))/x`, `(e^x-1)/x`, `ln(1+x)/x`), limits at `±∞`, and oscillating rejection (`limit(sin(1/x), x -> 0)` → `UNSUPPORTED_OPERATION`).
  - **Applications**: Tangent line (`tangent_line(x^2 + 2x, 3)` → `y = 8x - 9`, `VERIFIED`), critical points / local extrema / increasing & decreasing intervals (`extrema(x^3 - 3x^2 - 9x + 5)` → max at `x = -1`, min at `x = 3`, `VERIFIED`), inflection fallback (`critical_points(x^3)`), instantaneous & average rates of change (`rate_of_change`, `avg_rate_of_change`, rejecting zero-width interval `a == b`), and degree `> 3` rejection.
  - **Safety & Throughput**: Partial derivative rejection (`∂/∂x`, `partial(...)`), multi-variable `AMBIGUOUS_INPUT`, missing limit target `INVALID_INPUT`, deep nesting (`60` parens) without stack overflow, oversized input (`> 500` chars), and 50 mixed calculus solves completing well under `2000 ms`.
- **Phase 2–6 Regression (38 tests)**: `GeometryEngineTest` (4), `AdvancedMathSolversTest` (5), `AlgebraAndEquationsSolverTest` (3), `ArithmeticAndPowersSolverTest` (3), `FractionsAndPercentagesSolverTest` (3), `ParserEdgeCasesAndVerificationTest` (5), `MathCategoryAndModeTest` (2), `MathExpressionBufferTest` (7), `MathOcrPostProcessorTest` (6).

### 2. Android JVM Unit, Low-RAM, Pagination, Switching & Compose UI (`:app:testDebugUnitTest` — 43 tests, 0 failures)
- **Phase 7 Additions (`CalculusAndPerformanceRegressionTest` — 3 tests)**:
  - Verifies `FormulaLibraryScreen` renders the active `Calculus` filter chip, filters to Calculus entries, and launches `d/dx(5x^2 + 3x - 7)` cleanly.
  - Seeds **75** solutions into real in-memory Room `AppDatabase` and verifies `HistoryViewModel` paginates via SQL `LIMIT` (`30 → 60 → 75`, `hasMore` toggles cleanly, exact total & bookmarked counts).
  - Runs 5 repeated `800×500` `ImagePreprocessor.preprocessForOcr` cycles on the compact `ByteArray` pipeline with bitmap recycling and verifies `MlKitOfflineQuestionRecognizer.releaseResources()` idempotency.
- **Phase 1–6 Regression (40 tests)**: All Geometry/Canvas, Connectivity, Reachability, Orchestrator, Switching UI, Retrofit `MockWebServer`, Mathematical Safety Firewall, Room v1→v2 Migration, DAO, DataStore, Scanner/OCR, Solver, Solution Details, and Navigation Compose tests pass with 0 failures.

### 3. Django REST Backend Regression Suite (`backend/` — 17 tests, 0 failures)
- `test_health_and_security.py` (4), `test_endpoints_and_validation.py` (8), `test_provider_adapters.py` (3), `test_privacy_and_rate_limits.py` (2).

### 4. Android Instrumented Suite (`:app:assembleDebugAndroidTest` — 4 tests compiled cleanly)
- `AppDatabaseInstrumentedTest` (1), `AndroidConnectivityMonitorInstrumentedTest` (1), `MlKitOfflineMathOcrInstrumentedTest` (2).

---

## Static Analysis, Release Build & Security Audit
- **Android Lint (`:app:lintDebug` & `:app:lintVitalRelease`)**: **0 errors**, **0 non-dependency code warnings** (32 dependency/targetSdk version advisories only).
- **Release R8 & AAB Verification**: `:app:minifyReleaseWithR8`, `:app:assembleRelease` (`43.80 MB` universal, `2.40 MB` DEX), and `:app:bundleRelease` (`24.54 MB` split bundle; `~7.96 MB` `arm64-v8a` / `~7.11 MB` `armeabi-v7a` compressed single-ABI Play delivery) all succeed cleanly.
- **Permissions (`aapt2 dump permissions`)**: Unchanged from Phase 5/6 (`CAMERA`, `INTERNET`, `ACCESS_NETWORK_STATE`, and AndroidX `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`).
- **Room Schemas**: `git diff app/schemas/` = **0 lines** (full v1 → v2 migration preservation).
- **Secret Scan**: Clean (`NO_SECRETS_FOUND`).

---

## Physical Android Device Testing Status & Manual Checklist

No physical Android device or emulator was attached via ADB during Phase 7 verification (`adb devices -l` empty). When a 3GB/4GB RAM Android phone (Android 8.0+ / API 26+) is connected via USB debugging, run the following remaining manual checks:

```bash
# 1. Install Debug APK and run instrumented tests
adb install -r app/build/outputs/apk/debug/app-debug.apk
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew :app:connectedDebugAndroidTest

# 2. Measure cold launch time and inspect memory PSS
adb shell am force-stop com.mathgenius.app
adb shell am start -W com.mathgenius.app/.MainActivity
adb shell dumpsys meminfo com.mathgenius.app
```

Manual on-device checklist:
1. Cold launch & repeated launches (check `TotalTime` and Home scroll smoothness).
2. Enable Airplane Mode → solve Calculus (`d/dx(x*sin(x))`, `integrate(2x, 0, 3)`, `limit((x^2-1)/(x-1), x -> 1)`, `extrema(x^3-3x^2-9x+5)`), Geometry (`pythagoras a=3, b=4`), and verify interactive step walkthrough & pinch-zoom/pan gestures.
3. Live CameraX scan + Gallery import of a printed equation; rotate 90° repeatedly and verify responsive UI and stable PSS memory (`dumpsys meminfo`), then press Home (`onTrimMemory`) and re-check native RSS reduction.
4. Toggle Wi-Fi/Offline Only/Online Preferred in Settings and verify live status indicator + fallback behavior.
5. Verify Room History persistence & `"Load more solutions"` pagination across app restarts.
