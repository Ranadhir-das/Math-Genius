# Math Genius

**Your Intelligent Mathematics Companion.**

Math Genius is an **offline-first** Android mathematics-solving and learning application with interactive **Geometry Diagrams**, **Advanced Offline Mathematics**, **Camera Mathematical OCR**, an optional **Django REST AI Intelligence backend**, and **intelligent online/offline switching** — built with **Kotlin**, **Jetpack Compose**, **Material 3**, **MVVM + Clean Architecture**, **Room**, **Preferences DataStore**, **CameraX**, bundled on-device **Google ML Kit Text Recognition v2**, **Retrofit + OkHttp**, and **Python / Django REST Framework**, optimized for Android phones with **3GB–4GB RAM** running **Android 8.0 (API 26)+**.

> **Current Stage:** **Phase 6 — Geometry Diagrams & Advanced Mathematics** (Complete).
> Extends the pure-JVM `:math-core` offline engine with modular Geometry and Advanced Mathematics processors, native Jetpack Compose Canvas interactive geometry diagrams and inequality number lines, and a populated offline Formula Library — with zero new external dependencies, zero new Android permissions, and strict deterministic verification.

---

## Implemented Capabilities

### Phase 6 — Geometry Diagrams & Advanced Mathematics (Offline)
- **Dedicated Geometry Engine (`com.mathgenius.math.geometry.*`)**:
  - **Angles & Lines**: Complementary, supplementary, vertically opposite, angles on a straight line, angles around a point, and parallel-line transversal relationships (corresponding, alternate interior/exterior, co-interior).
  - **Triangles**: Interior angle sum, exterior angle theorem, classification (equilateral/isosceles/scalene; acute/right/obtuse), right-angled Pythagorean theorem (exact simplified radicals + decimal), base/height area, Heron's formula, SAS Law of Cosines, similar triangles (scale factor & missing sides), and congruence verification (`SSS`, `SAS`, `ASA`, `RHS`; explicitly rejecting insufficient `SSA`/`AAA`).
  - **Quadrilaterals & Polygons**: Square, rectangle, parallelogram, rhombus (diagonals), trapezium/trapezoid, polygon interior/exterior angle sums, and regular `n`-gon angles & area.
  - **Circles**: Radius, diameter, exact `π` circumference & area, arc length & sector area, chord length from center distance, and external tangent length.
  - **Coordinate Geometry**: Distance (exact radical), midpoint, slope (handling vertical undefined slope), straight-line equation (2 points or point-slope), and intersection of two lines (unique, parallel, coincident).
- **Interactive Geometry Diagrams & Number Lines (Compose Canvas)**:
  - Lightweight native `InteractiveGeometryDiagramCard` rendered directly from structured `GeometryDiagramData` with points, labeled segments, polygons, circles, sectors, angle arcs, 90° right-angle squares, coordinate grids/axes, **step-synchronized highlighting**, **unknown-quantity accenting**, pinch-to-zoom, pan, and Reset View.
  - Lightweight native `NumberLineCard` rendering inequality solution rays/segments with open (`○`) vs closed (`●`) endpoints and interval notation.
- **Modular Advanced Mathematics Processors (`com.mathgenius.math.engine.advanced.*`)**:
  - **Trigonometry**: Degree ↔ radian exact conversions, exact unit-circle standard values (`sin`, `cos`, `tan`), non-standard approximations, ambiguous-unit guard (`sin(30)` prompts for `°`/`rad`), Pythagorean trig identity & quadrant ratio recovery, basic trig equations on `[0°, 360°)`, and right-triangle trigonometry with diagrams.
  - **Systems of Equations**: 2-variable linear systems via Elimination, Substitution, or Matrix/Cramer's rule (unique, parallel/no solution, dependent/infinite solutions) with coordinate graph.
  - **Inequalities**: Single & compound linear inequalities with explicit negative-coefficient sign-reversal steps, interval notation, and number-line rendering.
  - **Logarithms & Exponential Equations**: Exact rational logs, change-of-base approximations, product/quotient properties, exponential & logarithmic equations with domain validation (`arg > 0`, `b > 0`, `b ≠ 1`).
  - **Matrices**: Exact rational addition, subtraction, scalar & matrix multiplication, determinants (`1×1`–`4×4`), `2×2` inverse (singular rejection), and `2×2` linear system solver (`A⁻¹b`).
  - **Sequences & Series**: Arithmetic & geometric nth term, finite series sums, and explicit AP/GP sequence detection.
  - **Statistics & Probability**: Mean, median, mode, range, explicitly labeled population (`n`) vs sample (`n − 1`) variance & standard deviation, classical probability, complements, independent events, exact `BigInteger` factorials (`n!`), permutations (`nPr`), and combinations (`nCr`).
- **Offline Formula Library & Topic Templates**: Filterable curated formula sheets (`FormulaLibraryScreen`), category worked examples (`CategoryOverviewScreen`), and one-tap `"Try"` launch into `SolverScreen`.
- **Deferred (Honest Boundaries)**: Symbolic Calculus (limits, derivatives, integrals), 3D solid geometry, degree `≥ 3` equations, `≥ 3×3` matrix inversion, and non-linear systems remain honestly marked unsupported/planned.

### Phase 5 — Intelligent Online/Offline Switching
- Reactive Android `ConnectivityManager` + `NetworkCallback` (`AndroidConnectivityMonitor`), `/api/v1/health/` TTL/cooldown `DefaultBackendReachabilityManager`, three Solving Modes (**Automatic**, **Offline Only**, **Online Preferred**) in `IntelligentMathOrchestrator`, live status indicators, and duplicate Room history protection.

### Phase 4 — Online AI Intelligence & Django REST Backend
- Provider-independent Django REST backend (`backend/`), Google Gemini (`store=False`) & OpenAI-compatible adapters, Mathematical Safety Firewall (`AiTutorRepository`), educational step explanations, text-only OCR interpretation, rate limits, secret redaction, and zero student question retention.

### Phase 3 — Offline Camera Scanning & Mathematical OCR
- CameraX live capture, Photo Picker gallery import, crop/rotate, low-RAM preprocessing, bundled offline ML Kit v2 + `:math-core` 2D post-processor, and Room v1 → v2 `input_source` tracking.

### Phase 2 — Core Offline Mathematics Engine
- Exact `Rational`/`SimplifiedRadical`/`Polynomial` core for Arithmetic, Fractions, Percentages, Algebra, Linear & Quadratic Equations, and Powers & Roots.

---

## Build & Run Instructions

### Android App
```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"

# Run all math-core + Android unit, geometry, advanced math, connectivity, Room, Retrofit & Compose UI tests
./gradlew :math-core:test :app:testDebugUnitTest

# Run Android Lint
./gradlew :app:lintDebug

# Build debug APK and AndroidTest APK
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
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
