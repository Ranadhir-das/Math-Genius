# Math Genius — Development Roadmap

## Phase 1 — Foundation & Architecture (Completed)
- Clean multi-module Gradle setup (`:app` + pure-JVM `:math-core`), `minSdk = 26`, `compileSdk = 36`, provisional application ID `com.mathgenius.app`.
- Modern educational Material 3 design system (Light, Dark, System themes, accessible typography, lightweight custom vector icons, reusable components).
- Navigation Compose graph, Room database (`solutions` table with exported schema), DataStore preferences, and Phase 2–4 architecture contracts.

---

## Phase 2 — Offline Mathematics Engine (Completed / Current)
- **Milestone 2A (Pure-JVM Core Engine)**:
  - Exact `BigInteger`-backed `Rational`, `SimplifiedRadical`, `ExactQuadraticRoot`, `ComplexDouble`, and `Polynomial` algebra with memory/depth safety guardrails.
  - Recursive-descent expression & equation parser (`MathTokenizer`, `MathExpressionParser`, `OfflineQuestionParser`) supporting BODMAS/PEMDAS, nested parentheses, implicit multiplication, mixed fractions, and natural percentage/fraction/algebra phrases.
  - Implemented offline topic solvers:
    - **Arithmetic** (all operations, negatives, exact decimals, nested parentheses, simplification)
    - **Fractions** (simplification with GCD, `+`/`-`/`×`/`÷`, mixed fractions, decimal ↔ fraction conversion, equivalent fractions)
    - **Percentages** (`P% of V`, increase, decrease, original value recovery, fraction & decimal conversion)
    - **Algebra** (like-term simplification, expansion, GCF / difference-of-squares / quadratic factorization, exact substitution, rational coefficients, monomial exponent rules)
    - **Linear Equations** (1-variable, parentheses, variables on both sides, fractional & decimal coefficients, no solution, infinitely many solutions)
    - **Quadratic Equations** (standard form, discriminant, factorization, completing the square for clean monic cases, quadratic formula, two real roots, repeated root, complex roots)
    - **Powers & Roots** (integer & negative exponents, exponent rules, square roots, cube roots, radical simplification)
- **Milestone 2B (Steps, Verification, UI & Offline Testing)**:
  - Real operation-driven step generation (`OfflineStepGenerator`).
  - Independent answer verification (`OfflineAnswerVerifier`) with `VERIFIED`, `APPROXIMATELY_VERIFIED`, `NOT_VERIFIED`, and `UNABLE_TO_VERIFY`.
  - Structured result statuses (`SolveStatus`) and zero-dependency step JSON serialization (`MathStepsJsonCodec`).
  - Live `SolverScreen` integration with Algebra keypad row, Text Input toggle, verification display, structured error handling, and automatic Room history saving.
  - Interactive `SolutionDetailsScreen` step-by-step walkthrough (`Previous`, `Next Step`, `Restart`, `Show All`, verification card).
  - Verified completely offline in Android Airplane Mode with zero `INTERNET` permission.

---

## Phase 3 — Offline Camera OCR & Handwriting Input (Next, Awaiting Approval)
- Introduce `CAMERA` permission strictly scoped to the scanner workflow.
- Implement `OfflineQuestionRecognizer` with a compact on-device OCR model tuned for 3GB–4GB RAM phones.
- Replace `ScannerScreen` placeholder with live CameraX preview, crop-box guidance, and direct handoff into the cursor-aware Solver editor.

---

## Phase 4 — Optional Online AI Tutor, Expanded Topics & Localization
- Expand offline topics (Geometry, Trigonometry, Calculus, Statistics, Probability, and Formula Library reference content).
- Introduce optional connectivity awareness (`ConnectivityMonitor`) and user-controlled online AI tutoring (`OnlineAIService`) strictly decoupled from `:math-core`.
- Add multi-language localization packs beyond English and finalize production `applicationId` and signing configuration.
