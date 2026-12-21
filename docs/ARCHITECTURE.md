# Math Genius — Architecture Guide (Phase 7)

## 1. Architectural Principles

Math Genius follows **MVVM + Clean Architecture** on Android coupled with a pure-JVM deterministic `:math-core` engine (0 external CAS dependencies), a reactive Phase 5 online/offline switching layer, and an optional provider-independent **Django REST Framework** backend (`backend/`):

1. **Pure-JVM Deterministic Engine (`:math-core`)**: Covers all **8 core categories** offline (`Arithmetic`, `Fractions`, `Algebra`, `Geometry`, `Trigonometry`, `Calculus`, `Statistics`, `Probability`) using exact `Rational`, `SimplifiedRadical`, `CalcPolynomial`, and `BigInteger` arithmetic wherever exact representations exist.
2. **Modular Calculus Package (`com.mathgenius.math.calculus.*`)**:
   - `CalcExpr.kt`: Bounded symbolic AST (`MAX_INPUT_LENGTH = 500`, `MAX_TOKENS = 240`, `MAX_RECURSION_DEPTH = 48`, `MAX_AST_NODES = 256`, `MAX_POLY_DEGREE = 12`), recursive-descent `CalcParser`, exact univariate `CalcPolynomial` (with synthetic division), domain-checked `CalcEvaluator`, fixed-point `CalcSimplifier`, and `CalcFormatter`.
   - `DifferentiationSolver.kt`: Rule-driven 1st & 2nd derivative engine with independent exact polynomial verification (`VERIFIED`) and 4th-order Richardson finite-difference cross-checks (`APPROXIMATELY_VERIFIED`).
   - `IntegrationSolver.kt`: Indefinite (`+ C`) and definite (`FTC`) integration with interior singularity detection and independent derivative + 200-panel Composite Simpson verification.
   - `LimitSolver.kt`: Direct substitution, exact `0/0` polynomial factor cancellation, `c/0` vertical asymptote sign analysis, one-sided domain boundary checks, fundamental trig/exp/log limits at `0`, and rational/polynomial limits at `±∞`.
   - `CalculusApplicationsSolver.kt`: Tangent-line equations, critical points + local maxima/minima + increasing/decreasing intervals for degree 1–3 polynomials, and instantaneous/average rates of change.
   - `CalculusEngine.kt`: Clean top-level router invoked by `OfflineMathematicsSolver` without disturbing Phase 2–6 expression parsing.
3. **Zero Room Schema Migration**: Existing Room v1 → v2 schemas (`1.json`, `2.json`) remain untouched. Solution steps, verification payloads, geometry diagrams, and number lines persist inside `solution_steps_json`, while large histories use SQL `LIMIT` pagination (`30` rows/page) in `SolutionDao` & `HistoryViewModel`.
4. **Honest Verification & Online/Offline Firewall**: Numerical checks (Richardson differences, Simpson quadrature, shrinking-delta checks) are never mislabeled as exact symbolic proofs, and unsupported operations (partial derivatives, non-elementary integrals, oscillating limits) return `UNSUPPORTED_OPERATION` rather than fabricated answers.

---

## 2. Repository Layout (Phase 7 Additions Highlighted)

```text
MathGenius/
├── math-core/                     # Pure Kotlin/JVM module (0 Android/network/3P CAS deps)
│   └── src/main/kotlin/com/mathgenius/math/
│       ├── calculus/              # [Phase 7] CalcExpr, DifferentiationSolver, IntegrationSolver,
│       │                          #   LimitSolver, CalculusApplicationsSolver, CalculusEngine
│       ├── geometry/              # [Phase 6] GeometryEngine, 5 topic solvers, GeometryModels
│       ├── engine/
│       │   ├── OfflineMathematicsSolver.kt  # Unified router across all 8 offline categories
│       │   ├── advanced/          # [Phase 6] 7 advanced math topic processors
│       │   ├── number/            # Rational, SimplifiedRadical, Polynomial, ComplexNumber
│       │   ├── parser/            # MathTokenizer, MathExpressionParser, OfflineQuestionParser
│       │   ├── evaluator/ solver/ symbolic/ steps/ verification/ serialization/
│       ├── ocr/                   # OcrModels, MathOcrPostProcessor
│       └── contract/ model/
│
├── app/                           # Android Jetpack Compose app (minSdk 26, targetSdk 36)
│   ├── proguard-rules.pro         # [Phase 7] Production R8 rules (Room, Retrofit, Kotlinx, ML Kit)
│   ├── schemas/                   # Room v1 & v2 schemas (unchanged in Phase 7)
│   └── src/main/java/com/mathgenius/app/
│       ├── MathGeniusApplication.kt  # [Phase 7] Lazy container + onTrimMemory ML Kit release
│       ├── data/
│       │   ├── local/             # Room v2 + paged/count SQL queries in SolutionDao
│       │   ├── ocr/               # [Phase 7] Streaming URI decode + ByteArray low-RAM preprocessor
│       │   ├── network/ preferences/ remote/ repository/
│       └── ui/
│           ├── designsystem/components/  # [Phase 7] Zero-alloc cached Canvas Paint/Path/PathEffect
│           ├── screens/           # Formulas (+12 Calculus entries), History (Load More), Home, Solver, Details, Scanner
│           └── viewmodel/         # Paginated HistoryViewModel (PAGE_SIZE=30), job-cancelling ScannerViewModel
│
└── backend/                       # Independent Python / Django REST Framework service (Phase 4)
```

---

## 3. Low-RAM & Performance Architecture (3GB / 4GB RAM Target)

| Area | Optimization Implemented in Phase 7 | Measured / Concrete Impact |
| --- | --- | --- |
| **Gallery/Camera URI Loading** | Replaced `openInputStream(uri).readBytes()` with 3-pass streaming `ExifInterface(stream)` + `inJustDecodeBounds` + `inSampleSize` `decodeStream` | Eliminates buffering entire 10–15 MB raw photos in Java heap |
| **OCR Preprocessing Buffers** | Replaced 4–5 simultaneous `IntArray(w*h)` copies with compact 1-byte/pixel `ByteArray(w*h)` + 256-byte LUT stretch + in-place `pixels` reuse | Reduces peak temporary heap at `1600×1200` from `~30.7–38.4 MB` to `~11.5 MB` (**~65–70% reduction**) |
| **Native ML Kit Lifecycle** | Added `OfflineQuestionRecognizer.releaseResources()`, thread-safe nullable `TextRecognizer`, and `MathGeniusApplication.onTrimMemory()` hook | Releases `~11 MB` native OCR pipeline when UI hides or RAM is low; recreates lazily on next scan |
| **Scanner Preview Bitmaps** | Added `DisposableEffect` bitmap recycling in `ImageCropAdjustContent` & `RecognitionReviewContent` + `recognizeJob` cancellation in `ScannerViewModel` | Eliminates retaining stale 4–5 MB preview bitmaps across rotations and prevents overlapping OCR pipelines |
| **Compose Canvas & Screens** | Cached `Paint`, `Typeface`, `Path`, `PathEffect` in `GeometryDiagramCanvas` & `NumberLineCanvas`; memoized lists/brushes in `HomeScreen`, `FormulaLibraryScreen`, `SolverScreen`, `CategoryOverviewScreen` | Zero per-frame Paint/Path allocations during 60fps geometry pinch-zoom & pan |
| **Large Solution Histories** | Added SQL `LIMIT` paged queries (`PAGE_SIZE = 30`) & count observers to `SolutionDao` + `HistoryViewModel` (`hasMore`, `onLoadMore`) | Prevents loading hundreds/thousands of full `solution_steps_json` blobs into memory on History open |
| **Startup** | `MathGeniusApplication` instantiates only `DefaultAppContainer` (`by lazy` DB, solver, OCR, Retrofit, connectivity) | Zero eager DB, OCR, or network work during `Application.onCreate()` |

---

## 4. APK, Release R8 & Android App Bundle Measurements

Supported Android versions: **Android 8.0 (API 26)** through **Android 16 (API 36)** (`compileSdk = 36`, `targetSdk = 36`).

| Build Artifact | Measured Size | DEX | Native `.so` | Assets | Resources | Notes |
| --- | --- | --- | --- | --- | --- | --- |
| **Phase 6 Debug APK** (baseline) | `60,796,883 B` (`57.98 MB`) | `15.91 MB` | `39.35 MB` (4 ABIs) | `1.22 MB` | `0.94 MB` | Unminified debug universal APK |
| **Phase 7 Debug APK** (+Calculus) | `60,701,873 B` (`57.89 MB`) | `16.01 MB` | `39.35 MB` (4 ABIs) | `1.22 MB` | `0.94 MB` | **`-92.8 KB` (`-0.16%`)** vs. Phase 6 via metadata exclusions offsetting `+107 KB` calculus DEX |
| **Phase 7 Release APK** (R8 + shrink) | `45,924,895 B` (`43.80 MB`) | **`2.40 MB`** (`-85.0%`) | `39.35 MB` (4 ABIs) | `1.22 MB` | **`0.52 MB`** (`-45.2%`) | Universal 4-ABI R8-minified APK |
| **Phase 7 Release AAB** (Split Bundle) | `25,735,957 B` (`24.54 MB`) | `2.40 MB` | `16.30 MB` (4 ABIs zip-compressed) | `1.00 MB` | `0.28 MB` | Includes `4.34 MB` server-only `proguard.map` |
| **Est. Play Delivery (`arm64-v8a`)** | **`~7.96 MB`** compressed | `2.40 MB` | `4.23 MB` | `1.00 MB` | `0.28 MB` | Single-ABI compressed download via AAB split (`14.83 MB` unpacked APK equiv.) |
| **Est. Play Delivery (`armeabi-v7a`)** | **`~7.11 MB`** compressed | `2.40 MB` | `3.37 MB` | `1.00 MB` | `0.28 MB` | 32-bit low-RAM phone download (`10.73 MB` unpacked APK equiv.) |

- **New External Dependencies in Phase 7:** **0**
- **Permissions (`aapt2 dump permissions`):** **0 new permissions** (`CAMERA`, `INTERNET`, `ACCESS_NETWORK_STATE` unchanged).

---

## 5. Known Limitations & Deferred Topics

- **Deferred Calculus Topics**: Multivariable partial derivatives (`∂/∂x`), integration by parts/trig substitution/partial fractions, non-elementary integrals (`e^(x²)`, `sin(x)/x`), general L'Hôpital / Taylor-series limits for arbitrary indeterminate forms, oscillating limits (`sin(1/x)`), implicit differentiation, differential equations, and degree `≥ 4` critical-point solving.
- **Deferred Non-Calculus Topics**: 3D solid geometry, degree `≥ 3` algebraic equations, `≥ 3`-variable linear systems, `3×3`/`4×4` matrix inversion & eigenvalues, and probability distributions.
- **Physical Device Gap**: No physical Android handset was connected via ADB during Phase 7 verification; cold-start milliseconds, live camera/ML Kit PSS RSS profiling on a physical 3GB/4GB phone, and release APK runtime smoke checks remain manual verification steps (documented in [TESTING.md](TESTING.md)).
