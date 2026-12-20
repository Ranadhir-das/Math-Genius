# Math Genius

**Your Intelligent Mathematics Companion.**

Math Genius is an **offline-first** Android mathematics-solving and learning application built with **Kotlin**, **Jetpack Compose**, **Material 3**, **MVVM + Clean Architecture**, **Room**, **Preferences DataStore**, **CameraX**, and bundled on-device **Google ML Kit Text Recognition v2**, optimized for Android phones with **3GB–4GB RAM** running **Android 8.0 (API 26)+**.

> **Current Stage:** **Phase 3 — Camera Scanning & Offline Mathematical OCR** (Complete).
> Scan printed math questions with the live camera or import existing photos from the gallery, crop and rotate, review and correct recognized notation with ambiguity warnings, and solve offline through the Phase 2 engine with verified step-by-step explanations and Room history—requiring **zero `INTERNET` permissions**, **zero cloud OCR**, **zero cloud AI**, and **zero bundled LLMs**.

---

## Implemented Capabilities

### Phase 3 — Offline Camera Scanning & Mathematical OCR
- **Live CameraX Capture**: Framing guide, shutter capture, hardware-gated flash toggle, camera-unavailable and permission-denied fallback states. Runtime `CAMERA` permission is requested only when entering the Scanner.
- **Gallery Photo Import**: Android Photo Picker (`PickVisualMedia`) with **zero storage permissions**, usable even when camera permission is denied.
- **Crop, Rotate & Low-RAM Preprocessing**: Bounded two-pass image decoding (`maxEdgePx = 1600`), EXIF + manual 90° rotation, aspect-ratio-preserving draggable crop frame (`Equation Strip` / `Full Image` presets), quality validation (size, luminance, contrast, Laplacian blur), grayscale + 2–98% histogram contrast enhancement, edge-preserving 3×3 denoise, and horizontal fraction-bar detection.
- **Bundled Offline OCR + 2D Math Post-Processor**: `com.google.mlkit:text-recognition:16.0.1` (offline from first launch, zero model download) combined with pure-JVM `:math-core` `MathOcrPostProcessor` for element-boundary preservation, superscript/subscript geometry, stacked fractions, safe Unicode normalization, multi-line selection, real non-fabricated confidence, and non-mutating visual ambiguity warnings (`1/l`, `0/O`, `x/×`, `V/√`) with one-tap suggestions.
- **Recognition Preview & Correction**: Side-by-side cropped thumbnail, confidence/latency indicators, ambiguity quick-fix chips, multi-line selector, cursor-aware `MathExpressionBuffer` editor + math symbol bar, `Recrop`/`Rotate`/`Retake`, and direct handoff to Phase 2 solving.
- **Source Tracking (Room v1 → v2)**: Non-destructive migration `MIGRATION_1_2` adds `input_source` (`Typed`, `Camera Scan`, `Gallery Import`) across History and Solution Details.

### Phase 2 — Offline Mathematics Engine (Single Solving Engine)
- **Arithmetic**: `+`, `−`, `×`, `÷`, exact decimals (`0.1 + 0.2 = 0.3`), negative numbers, BODMAS/PEMDAS, nested parentheses.
- **Fractions**: Exact rational arithmetic (`1/2 + 1/3 = 5/6`), fraction division, mixed fractions, GCD simplification, decimal ↔ fraction conversion, equivalent fractions.
- **Percentages**: `20% of 150`, percentage increase/decrease, original-value recovery, fraction & decimal conversion.
- **Algebra**: Like-term simplification, bracket expansion, factorization, algebraic substitution, rational coefficients, monomial exponent rules.
- **Linear & Quadratic Equations**: Single-variable linear equations (including no-solution and infinite-solution cases) and quadratics (discriminant, factorization, completing the square, quadratic formula, distinct/repeated/complex roots).
- **Powers & Roots**: Integer/negative/zero exponents, square roots, cube roots, radical simplification (`√72 = 6√2`, `∛54 = 3∛2`).
- **Interactive Step-by-Step Viewer**: Step through solutions with **Previous**, **Next Step**, **Restart**, **Show All**, formulas, and independent **Verification Status**.

---

## Known Limitations & Boundaries (Phase 3)

- **Handwriting & Complex 2D LaTeX**: Bundled ML Kit Latin OCR is optimized for clean printed text; messy handwriting, isolated single-digit stacked fractions (e.g., lone `3` over `4`), detached tiny superscripts, matrices, limits, and integrals may require quick manual edits in the Recognition Preview screen.
- **Not Implemented Yet (Phase 4+)**: Trigonometry, logarithms, calculus, geometry, statistics, probability, inequalities, multi-variable systems, cloud OCR, optional online AI tutoring, and backend services.

---

## Build & Run Instructions

### Prerequisites
- **Android Studio** `2025.2+` (supporting AGP `8.13.1`)
- **JDK 17 or JDK 21** (on macOS with system JDK 24+, set `JAVA_HOME` to Android Studio's bundled JBR 21)
- **Android SDK** with platform **API 36** installed

### CLI Commands
```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"

# Run all math engine, OCR post-processor, Room migration, preprocessor, ViewModel, and Compose UI tests
./gradlew :math-core:test :app:testDebugUnitTest

# Run Android Lint
./gradlew :app:lintDebug

# Generate debug APK (universal 4-ABI debug build)
./gradlew :app:assembleDebug

# Run real offline ML Kit OCR & Room instrumented tests on device/emulator
./gradlew :app:connectedDebugAndroidTest
```

Debug APK output:
```text
app/build/outputs/apk/debug/app-debug.apk
```

---

## Documentation
- [Architecture Guide](docs/ARCHITECTURE.md)
- [Development Roadmap](docs/ROADMAP.md)
- [Testing & Verification](docs/TESTING.md)
