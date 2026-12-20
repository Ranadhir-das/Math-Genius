# Math Genius

**Your Intelligent Mathematics Companion.**

Math Genius is an **offline-first** Android mathematics-solving and learning application built with **Kotlin**, **Jetpack Compose**, **Material 3**, **MVVM + Clean Architecture**, **Room**, and **Preferences DataStore**, optimized for Android phones with **3GB–4GB RAM** running **Android 8.0 (API 26)+**.

> **Current Stage:** **Phase 2 — Offline Mathematics Engine** (Complete).
> Solves Arithmetic, Fractions, Percentages, Algebra, Linear Equations, Quadratic Equations, and Powers & Roots completely offline with real step-by-step explanations, independent answer verification, and local Room history—requiring **zero internet permissions**, **zero cloud AI**, and **zero bundled LLMs**.

---

## Implemented Capabilities (Phase 2)

- **Arithmetic**: `+`, `−`, `×`, `÷`, exact decimals (`0.1 + 0.2 = 0.3`), negative numbers, BODMAS/PEMDAS order of operations, nested parentheses.
- **Fractions**: Exact rational arithmetic (`1/2 + 1/3 = 5/6`), fraction division (`1/2 divided by 1/4 = 2`), mixed fractions (`1 1/2 + 2 1/4`), GCD simplification, decimal ↔ fraction conversion, equivalent fractions.
- **Percentages**: `20% of 150`, percentage increase/decrease (`10% increase of 200`), reverse original-value recovery, fraction & decimal conversion.
- **Algebra**: Like-term simplification, bracket expansion (`2(x+3)`, `(x+2)(x+3)`), GCF / difference-of-squares / quadratic factorization, algebraic substitution, rational coefficients, monomial exponent rules.
- **Linear Equations**: Single-variable equations with parentheses, variables on both sides, fractional & decimal coefficients, no-solution contradictions, and infinite-solution identities.
- **Quadratic Equations**: Standard form, discriminant analysis, factorization method, completing the square (for clean monic forms), quadratic formula, two distinct real roots, repeated real roots, and complex conjugate roots.
- **Powers & Roots**: Integer/negative/zero exponents, square roots, cube roots, radical simplification (`√72 = 6√2`, `∛54 = 3∛2`).
- **Interactive Step-by-Step Viewer**: Step through solutions with **Previous**, **Next Step**, **Restart**, **Show All**, formulas, and independent **Verification Status** (`Verified`, `Approximately Verified`, `Not Verified`, `Unable to Verify`).

---

## Unsupported Scope (Honest Phase 2 Boundaries)

Not implemented yet (returns structured `UNSUPPORTED_OPERATION` status):
- Trigonometry (`sin`, `cos`, `tan`, inverse trig)
- Logarithms & exponentials (`log`, `ln`, `exp`)
- Calculus (limits, derivatives, integrals)
- Geometry, Statistics, Probability, Factorials (`!`), Matrices
- Inequalities (`<`, `>`, `≤`, `≥`), systems / multi-variable equations (`x + y = 5`), degree ≥ 3 equations
- Camera OCR (Phase 3) and optional Online AI tutoring (Phase 4)

---

## Build & Run Instructions

### Prerequisites
- **Android Studio** `2025.2+` (supporting AGP `8.13.1`)
- **JDK 17 or JDK 21** (on macOS with system JDK 24+, set `JAVA_HOME` to Android Studio's bundled JBR 21)
- **Android SDK** with platform **API 36** installed

### CLI Commands
```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"

# Run all math engine, Room, DataStore, ViewModel, and Compose UI tests
./gradlew :math-core:test :app:testDebugUnitTest

# Run Android Lint
./gradlew :app:lintDebug

# Generate debug APK
./gradlew :app:assembleDebug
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
