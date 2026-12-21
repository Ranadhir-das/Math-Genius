# Math Genius

**Your Intelligent Mathematics Companion.**

Math Genius is an **offline-first** Android mathematics-solving and learning application covering **all 8 core mathematics topics** — Arithmetic, Fractions, Algebra, Geometry (with interactive Canvas diagrams), Trigonometry, **Symbolic Calculus**, Statistics, and Probability — plus **Camera Mathematical OCR**, an optional **Django REST AI Intelligence backend**, and **intelligent online/offline switching**. Built with **Kotlin**, **Jetpack Compose**, **Material 3**, **MVVM + Clean Architecture**, **Room**, **Preferences DataStore**, **CameraX**, bundled on-device **Google ML Kit Text Recognition v2**, **Retrofit + OkHttp**, and **Python / Django REST Framework**, optimized specifically for Android phones with **3GB–4GB RAM** running **Android 8.0 (API 26)+**.

> **Current Stage:** **Phase 7 — Calculus, Performance & Low-RAM Optimization** (Complete).
> Adds a pure-Kotlin offline Symbolic Calculus engine (`:math-core`) with zero external CAS dependencies, plus measured low-RAM OCR, Compose Canvas, Room history pagination, and R8/AAB release packaging optimizations.

---

## Implemented Capabilities

### Phase 7 — Pure-Kotlin Offline Calculus & Low-RAM Optimization
- **Dedicated Calculus Engine (`com.mathgenius.math.calculus.*`)**:
  - **Symbolic Differentiation**: Constants, variables, constant multiple, power rule (integer & rational, including `√x`/`∛x`), sum/difference, product rule, quotient rule, chain rule, exponentials (`e^u`, `a^u`), logarithms (`ln(u)`, `log(u)`), trig (`sin`, `cos`, `tan`, `sec`, `csc`, `cot`), and 1st/2nd derivatives (`d/dx(...)`, `d^2/dx^2(...)`, `differentiate(...)`, `diff(...)`).
  - **Indefinite & Definite Integration**: Constants, constant multiples, sums/differences, expanded polynomials, power rule (`n ≠ −1`), logarithmic forms (`1/x`, `1/(ax+b) → (1/a)·ln|ax+b|`), linear substitution `(ax+b)^n`, exponentials (`e^(ax+b)`, `a^x`), basic trig (`sin`, `cos`, `sec²`, `csc²`), indefinite `+ C`, and definite integrals (`integrate(f, a, b)`) with interior pole/discontinuity checks.
  - **Limits**: Direct substitution, exact `0/0` polynomial factor cancellation, `c/0` vertical asymptote sign analysis (`+∞`, `−∞`, DNE), one-sided limits (`x -> a+`, `x -> a-`), domain boundaries (`√x`, `ln(x)`, `|x|/x`), fundamental trig/exp/log limits (`sin(kx)/(mx)`, `tan(kx)/(mx)`, `(1−cos(kx))/(mx²)`, `(e^(kx)−1)/(mx)`, `ln(1+kx)/(mx)`), and polynomial/rational limits at `±∞`.
  - **Applications of Derivatives**: Tangent-line equations (`tangent_line`), critical points, local maxima/minima (Second Derivative Test + sign-change inflection fallback) & increasing/decreasing intervals for degree 1–3 polynomials (`extrema`, `critical_points`, `monotonicity`), instantaneous rate of change (`rate_of_change`), and average rate of change (`avg_rate_of_change`).
  - **Independent Verification**: Exact polynomial/structural checks (`VERIFIED`) vs. 4th-order Richardson finite-difference & 200-panel Composite Simpson numerical cross-checks (`APPROXIMATELY_VERIFIED`) — numerical checks are never presented as exact symbolic proofs.
  - **Honest Deferred Scope**: Multivariable partial derivatives (`∂/∂x`), non-elementary integrals (`e^(x²)`, `sin(x)/x`), oscillating limits (`sin(1/x)` at `0`), degree `≥ 4` critical-point solving, and arbitrary integration by parts/trig substitution return honest `UNSUPPORTED_OPERATION` responses.
- **Low-RAM & Performance Optimizations (3GB/4GB RAM Target)**:
  - **OCR Heap Reduction (~65–70% lower temporary peak)**: Streaming `openInputStream` EXIF + subsampled `decodeStream` URI loading (eliminating 10–15 MB raw byte array buffering) and compact 1-byte/pixel `ByteArray` preprocessing with in-place `pixels` reuse.
  - **Native OCR Lifecycle Trimming**: `MathGeniusApplication.onTrimMemory()` releases the idle ML Kit `TextRecognizer` native client when backgrounded or under memory pressure; `DisposableEffect` recycles scanner preview bitmaps on rotation/exit; `ScannerViewModel` cancels stale recognition jobs.
  - **Compose Canvas & UI**: Cached `Paint`, `Path`, `PathEffect`, and memoized derived lists eliminate per-frame allocations during geometry pinch-zoom/pan and list recompositions.
  - **Paginated Solution History**: Room SQL `LIMIT` windowing (`30` rows/page with `"Load more"`) avoids loading large histories into RAM at once — with **0 Room schema changes**.
  - **Release Build & AAB Splits**: R8 minification (`isMinifyEnabled = true`, `isShrinkResources = true`) cuts DEX size by **85.0%** (`16.01 MB → 2.40 MB`) and AAB ABI splits cut Play Store single-ABI download size to **`~7.96 MB`** (`arm64-v8a`) / **`~7.11 MB`** (`armeabi-v7a`).

### Phases 1–6 (All Preserved & Regression-Tested)
- **Phase 6**: Pure-JVM Geometry Engine (angles, triangles, polygons, circles, coordinates) + Interactive Compose Canvas Diagrams + Trigonometry, 2-Var Systems, Inequalities + Number Line, Logs/Exponentials, Exact Matrices (`1×1`–`4×4`, `2×2` inverse), AP/GP Sequences & Series, Statistics & Probability, and Offline Formula Library.
- **Phase 5**: Reactive `ConnectivityManager` monitoring, `/api/v1/health/` TTL/cooldown reachability, three Solving Modes (**Automatic**, **Offline Only**, **Online Preferred**), automatic local fallback, and Room history deduplication.
- **Phase 4**: Independent Django REST AI backend (`backend/`) with provider abstraction, Mathematical Safety Firewall, educational explanations, and zero student question retention.
- **Phase 3**: Offline CameraX capture, Photo Picker gallery import, crop/rotate, bundled ML Kit v2 + `:math-core` 2D math post-processor, and Room v1 → v2 `input_source` tracking.
- **Phase 2 & 1**: Exact `Rational`/`SimplifiedRadical`/`Polynomial` core, MVVM + Clean Architecture, Material 3 Light/Dark themes, DataStore preferences, and Room persistence.

---

## Build & Run Instructions

### Android App (Min SDK 26 / Android 8.0+, Compile/Target SDK 36)
```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"

# Run all 86 math-core + Android unit, calculus, geometry, connectivity, Room pagination & Compose UI tests
./gradlew :math-core:test :app:testDebugUnitTest

# Run Android Lint (Debug + Release Vital)
./gradlew :app:lintDebug :app:lintVitalRelease

# Build Debug APK, AndroidTest APK, Minified Release APK, and Split Release AAB
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:assembleRelease :app:bundleRelease
```

### Django REST Backend (`backend/`)
```bash
cd backend
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
cp .env.example .env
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
