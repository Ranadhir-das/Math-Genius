# Math Genius — Architecture Guide (Phase 2)

## 1. Architectural Principles

Math Genius follows **MVVM + Clean Architecture** with a strict **offline-first** posture and low-memory discipline tailored for Android devices with **3GB–4GB RAM** (minimum Android 8.0 / API 26).

Key design invariants:
1. **UI-independent mathematics core (`:math-core`)**: All tokenization, AST parsing, exact arithmetic, symbolic polynomial algebra, linear/quadratic equation solving, step generation, independent answer verification, and step JSON serialization live inside a pure-JVM Kotlin Gradle module with zero Android or Compose dependencies.
2. **Offline engine isolation**: `:math-core` has zero dependency on network libraries, cloud SDKs, or `OnlineAIService`. The APK declares **zero `INTERNET` or `CAMERA` permissions**.
3. **Exact arithmetic first**: Uses `BigInteger`-backed exact `Rational` arithmetic, exact `SimplifiedRadical` surd reduction, and exact `Polynomial` algebra to avoid floating-point drift (e.g., `0.1 + 0.2 = 0.3` exactly) with explicit memory/recursion/exponent guardrails.
4. **Independent verification**: `OfflineAnswerVerifier` never marks an answer `VERIFIED` merely because the solver produced it; it independently re-evaluates raw ASTs, back-substitutes roots into original unsimplified equations, and tests algebraic equivalence across multiple sample points.

---

## 2. Module & Package Structure

```text
MathGenius/
├── math-core/                                 # Pure Kotlin/JVM module (zero Android imports)
│   └── src/main/kotlin/com/mathgenius/math/
│       ├── contract/
│       │   ├── MathematicsSolver.kt           # Offline solver contract
│       │   ├── QuestionParser.kt              # Parsing & classification contract
│       │   ├── StepGenerator.kt               # Pedagogical step breakdown contract
│       │   └── AnswerVerifier.kt              # Independent verification contract
│       ├── model/
│       │   ├── MathCategory.kt                # Canonical mathematics categories
│       │   ├── SolvingMode.kt                 # OFFLINE_ENGINE / ONLINE_AI / HYBRID
│       │   ├── MathInputModel.kt              # Cursor-aware MathExpressionInput & Buffer
│       │   └── MathEngineModels.kt            # SolveStatus, VerificationStatus, MathStep, SolveOutcome
│       └── engine/
│           ├── OfflineMathematicsSolver.kt    # Main Phase 2 solver orchestrator
│           ├── number/
│           │   ├── Rational.kt                # Exact BigInteger rational arithmetic + guardrails
│           │   ├── Radical.kt                 # Exact √ / ∛ simplification & integer root extraction
│           │   ├── ComplexNumber.kt           # ComplexDouble & ExactQuadraticRoot
│           │   └── Polynomial.kt              # Symbolic rational-coefficient polynomial algebra
│           ├── parser/
│           │   ├── MathAst.kt                 # AST nodes & ParsedCommand definitions
│           │   ├── MathTokenizer.kt           # Symbol normalization, mixed fractions, lexer
│           │   ├── MathExpressionParser.kt    # Recursive-descent precedence & implicit mult parser
│           │   └── OfflineQuestionParser.kt   # Natural phrase + AST classifier
│           ├── evaluator/
│           │   └── NumericEvaluator.kt        # Exact BODMAS/PEMDAS evaluator with step recording
│           ├── symbolic/
│           │   └── SymbolicAlgebraProcessor.kt# Simplification, expansion, factorization, substitution
│           ├── solver/
│           │   ├── FractionOperationSolver.kt # GCD simplification, conversions, equivalents
│           │   ├── PercentageSolver.kt        # %, increase/decrease, original value, conversions
│           │   └── EquationSolver.kt          # 1-var linear & quadratic equations + discriminant
│           ├── steps/
│           │   └── OfflineStepGenerator.kt    # Ordered operation-driven step normalization
│           ├── verification/
│           │   └── OfflineAnswerVerifier.kt   # Independent AST evaluator + substitution verifier
│           ├── formatter/
│           │   └── SolutionFormatter.kt       # Exact & alternate representation formatter
│           └── serialization/
│               └── MathStepsJsonCodec.kt      # Zero-dependency JSON codec for Room steps column
│
└── app/                                       # Android Jetpack Compose application
    ├── schemas/                               # Exported Room schema JSON (v1)
    └── src/main/java/com/mathgenius/app/
        ├── di/AppContainer.kt                 # Lazy manual DI wiring OfflineMathematicsSolver
        ├── domain/                            # Domain models, repositories, Phase 3/4 contracts
        ├── data/                              # Room DB + DataStore Preferences
        └── ui/
            ├── designsystem/                  # Material 3 light/dark theme, icons, components
            ├── navigation/                    # Navigation Compose graph
            ├── viewmodel/                     # Main, Home, Solver (Dispatchers.Default/IO), Details, History, Settings
            └── screens/                       # Home, Solver, Interactive SolutionDetails, History, Scanner, Formulas, Settings
```

---

## 3. Library & Dependency Decisions (Phase 2)

### Why a Custom Pure-Kotlin Engine Instead of Symja?
Symja (`matheclipse-core`) was evaluated against Math Genius's mobile constraints:
- **APK/Dependency Size**: Symja and its transitive graph (`hipparchus`, `guava`, `apfloat`, `jgrapht`, etc.) add **~20–35 MB** of bytecode/dependencies, severely impacting 3GB/4GB RAM devices.
- **License**: Symja is GPL-3.0 (copyleft), whereas Math Genius requires clean commercial/app-store compatibility.
- **Android Compatibility & Memory**: Desktop JVM CAS libraries allocate large startup heaps and can introduce ART/R8 friction.
- **Pedagogical Steps**: External CAS engines return simplified outputs rather than student-friendly operation-by-operation steps.

Implementing our exact engine natively inside `:math-core` kept third-party math dependencies at **zero**, added only **~160 KB** to the debug APK, kept `MathematicsSolver` replaceable behind its contract, and delivered deterministic exact arithmetic with real operation steps and independent verification.

---

## 4. Solver Execution Flow & Threading

1. User enters an expression via the cursor-aware Math Keypad or toggled Text Input mode on `SolverScreen`.
2. `SolverViewModel.onSolveClick()` performs fast structural pre-checks, then invokes `OfflineMathematicsSolver.solve(...)` on **`Dispatchers.Default`** (never blocking the main UI thread).
3. `OfflineMathematicsSolver` parses, classifies, solves, generates ordered `MathStep` items, and runs `OfflineAnswerVerifier`.
4. Successful results (`SUCCESS`, `NO_SOLUTION`, `INFINITE_SOLUTIONS`, `MULTIPLE_SOLUTIONS`) are serialized via `MathStepsJsonCodec` into Room's `solution_steps_json` column on **`Dispatchers.IO`** without altering Room schema v1.
5. `SolverScreen` displays the final answer, verification badge/check, and opens `SolutionDetailsScreen` for guided step-by-step walkthrough (`Previous`, `Next Step`, `Restart`, `Show All`).

---

## 5. Safety Guardrails (3GB/4GB RAM Phones)

- Max input length: `500` characters (`MathTokenizer.MAX_INPUT_LENGTH`).
- Max token count: `250` tokens (`MathTokenizer.MAX_TOKEN_COUNT`).
- Max parser recursion depth: `64` (`MathExpressionParser.MAX_RECURSION_DEPTH`).
- Rational safety caps: `|exponent| <= 500`, `BigInteger` bit length `<= 8192`.
- Polynomial safety caps: degree `<= 12`, exponent `<= 10`, max expanded terms `<= 128`.

---

## 6. Future Phase Contracts (Unchanged & Isolated)

- **Phase 3 (Offline OCR)**: `OfflineQuestionRecognizer` (`app/.../domain/contract/`) will scan images on-device and feed recognized text into `MathExpressionInput` before running `OfflineMathematicsSolver`.
- **Phase 4 (Optional Online AI)**: `OnlineAIService` and `ConnectivityMonitor` remain strictly outside `:math-core` and completely optional.
