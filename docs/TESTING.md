# Math Genius — Testing Strategy & Verification (Phase 2)

## Automated Test Suites

1. **Pure-JVM Offline Mathematics Engine (`:math-core:test`)**
   - `ArithmeticAndPowersSolverTest`: BODMAS/PEMDAS (`2+3*4=14`, `(2+3)*4=20`, `10/2+5=10`, `-5+8=3`), nested parentheses, exact decimal precision (`0.1+0.2=0.3`), large integers, integer/negative/zero/fractional powers, square & cube roots, radical simplification (`sqrt(72)=6√2`, `sqrt(50)+sqrt(18)=8√2`, `cbrt(54)=3∛2`, `sqrt(-9)=3i`).
   - `FractionsAndPercentagesSolverTest`: exact fraction `+`/`-`/`×`/`÷`, `"1/2 divided by 1/4 = 2"`, mixed fractions (`1 1/2 + 2 1/4 = 15/4`), GCD simplification (`12/18 = 2/3`), decimal↔fraction conversions, equivalent fractions, percentages (`20% of 150 = 30`, `10% increase of 200 = 220`, decrease, reverse original-value recovery, conversions).
   - `AlgebraAndEquationsSolverTest`: like-term simplification, rational coefficients, expansion (`2(x+3)`, `(x+2)(x+3)`), factorization (quadratics, difference of squares, GCF), substitution, monomial exponent rules (`x^2*x^3`, `(x^2)^3`, `(6x^3)/(2x)`), linear equations (`2x+5=15`, `3x+7=22`, parentheses, fractional/decimal coefficients, `2x+4=2x+4` infinite solutions, `2x+4=2x+5` no solution), quadratic equations (`x²-5x+6=0`, `x²-4x+4=0` repeated root, `x²+1=0` complex roots, `x²-2x-1=0` completing the square, non-monic quadratics).
   - `ParserEdgeCasesAndVerificationTest`: empty/malformed expressions, division by zero, missing parentheses, unsupported operations (`sin`, `log`, `x^3=1`, `x+y=5`, `!`, inequalities), recursion/exponent/length safety limits, negative verification tests confirming `OfflineAnswerVerifier` rejects wrong answers as `NOT_VERIFIED`, and `MathStepsJsonCodec` round-trip serialization.
   - `MathExpressionBufferTest` & `MathCategoryAndModeTest`: Phase 1 cursor-aware editor & category taxonomy regression coverage.

2. **Android JVM Unit, Room, DataStore, ViewModel & Compose UI Tests (`:app:testDebugUnitTest`)**
   - `SolutionDaoTest` & `LocalSolutionRepositoryTest`: real Room in-memory SQLite CRUD, ordering, bookmarking, deletion, and clean empty initial state.
   - `DataStorePreferencesRepositoryTest`: theme & UI preference persistence.
   - `SolverViewModelTest`: real offline solving off main thread, Room auto-save, structured `INVALID_INPUT` and `UNSUPPORTED_OPERATION` error handling.
   - `SolutionDetailsViewModelTest`: interactive step walkthrough (`Next`, `Previous`, `Restart`, `Show All`) and verification decoding.
   - `MathGeniusNavigationAndUiTest`: full end-to-end Compose flow (Home → Scanner → Algebra Overview → Solver `3x+7=22` → `x = 5` Verified → Step-by-Step Solution Details walkthrough → History persistence check → Formulas → Settings Dark/Light theme switching).

3. **Android Instrumented Room Test (`:app:connectedDebugAndroidTest`)**
   - `AppDatabaseInstrumentedTest`: executes on Android SQLite runtime (`Pixel_4_API_30`).

---

## Commands

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"

# Pure-JVM offline mathematics engine tests
./gradlew :math-core:test

# Android unit, Room, DataStore, ViewModel, and Compose Navigation tests
./gradlew :app:testDebugUnitTest

# Android Lint static analysis
./gradlew :app:lintDebug

# Build debug APK
./gradlew :app:assembleDebug

# Run instrumented test on running emulator / device
./gradlew :app:connectedDebugAndroidTest
```
