# Math Genius — Testing Strategy & Verification (Phase 3)

## Automated Test Suites

1. **Pure-JVM Offline Mathematics Engine & OCR Post-Processor (`:math-core:test` — 29 tests)**
   - **Phase 2 Regression (23 tests)**:
     - `ArithmeticAndPowersSolverTest`: BODMAS/PEMDAS, nested parentheses, exact decimals, large integers, integer/negative/zero powers, square/cube roots, radical simplification.
     - `FractionsAndPercentagesSolverTest`: exact fraction arithmetic, mixed fractions, GCD simplification, decimal↔fraction conversions, percentages, increase/decrease, reverse original value.
     - `AlgebraAndEquationsSolverTest`: simplification, expansion, factorization, substitution, monomial exponent rules, linear equations (unique, no solution, infinite solutions), quadratic equations (distinct real, repeated, complex, completing the square).
     - `ParserEdgeCasesAndVerificationTest`: malformed inputs, division by zero, unsupported operations, safety guardrails, negative verifier checks, `MathStepsJsonCodec` round-trip.
     - `MathExpressionBufferTest` & `MathCategoryAndModeTest`.
   - **Phase 3 OCR Post-Processing (6 tests — `MathOcrPostProcessorTest`)**:
     - Safe Unicode math normalization (`−`, `×`, `÷`, `²`, `½`, `¾`, `√`, `∛`).
     - 2D bounding-box superscript (`x^2`) and subscript (`x_1`) reconstruction.
     - Stacked fraction reconstruction using both binary horizontal-bar hints (`(x + 2)/4`) and text dash separators (`15/5 → 3`).
     - Non-mutating visual ambiguity warnings with suggestions (`1/l`, `0/O`, `x/×`, `V/√`).
     - Multi-line candidate extraction, low-confidence threshold enforcement, empty input safety.
     - Element-boundary preservation (multi-digit tokens like `15` are never split across narrow glyphs).

2. **Android JVM Unit, Room Migration, Preprocessor, ViewModel & Compose UI Tests (`:app:testDebugUnitTest` — 18 tests)**
   - **Phase 3 Additions (8 tests)**:
     - `ImagePreprocessorTest` (3 tests): bounded two-pass decode + 90° rotation + crop geometry; quality validation flags (`TOO_SMALL`, `LOW_CONTRAST`, `TOO_DARK`); grayscale contrast stretch + horizontal fraction-bar pixel detector.
     - `AppDatabaseMigrationTest` (1 test): creates real SQLite v1 schema, inserts legacy Phase 2 row, runs `MIGRATION_1_2`, confirms legacy row defaults to `input_source = 'typed'` and new `CAMERA_SCAN` / `GALLERY_IMPORT` rows persist cleanly.
     - `ScannerViewModelTest` (3 tests): permission-denied fallback + gallery import + rotate + OCR + Phase 2 solve tagged `GALLERY_IMPORT`; ambiguous OCR held for user review without silent solve + suggestion apply tagged `CAMERA_SCAN`; unreadable/blank image transitions safely to `RecognitionError`.
     - `RecognitionReviewUiTest` (1 test): Compose UI test verifying ambiguity warning chip (`Apply suggestion: 12 + 8`), button state, edit application, and live Phase 2 verified solve (`20`, `Verified`).
   - **Phase 2 Regression (10 tests)**:
     - `SolutionDaoTest` (3), `LocalSolutionRepositoryTest` (1), `DataStorePreferencesRepositoryTest` (1), `SolverViewModelTest` (3), `SolutionDetailsViewModelTest` (1), `MathGeniusNavigationAndUiTest` (1, updated to verify Scanner permission-denied fallback + gallery option).

3. **Android Instrumented Real Offline ML Kit & Room Suite (`:app:connectedDebugAndroidTest` / `am instrument` in Airplane Mode — 3 tests)**
   - `AppDatabaseInstrumentedTest`: Android SQLite runtime verification.
   - `MlKitOfflineMathOcrInstrumentedTest`:
     - Runs **10 real rendered equation JPEGs** through bundled offline ML Kit v2 + `ImagePreprocessor` + `MathOcrPostProcessor` + Phase 2 `OfflineMathematicsSolver` with Airplane Mode enabled (`10/10` recognized, `9/10` solved automatically without manual edits, including stacked `(12 + 8) / (4 + 0) → 5`).
     - Probes boundary cases (`probe_detached_superscript_x2`, `probe_isolated_stacked_3_over_4`) to document honest limits without hardcoding.
     - Verifies blank unreadable image returns `NoMathDetected` cleanly and runs **5× repeated `2400×1200` scans** verifying bounded Java heap stability (`8.3 MB → 27.8 MB`).

---

## Commands

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"

# Pure-JVM math engine & OCR post-processor tests
./gradlew :math-core:test

# Android JVM unit, Room migration, preprocessor, ViewModel, and Compose UI tests
./gradlew :app:testDebugUnitTest

# Android Lint static analysis
./gradlew :app:lintDebug

# Build debug & androidTest APKs
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest

# Verify APK permissions (confirm zero INTERNET / ACCESS_NETWORK_STATE)
~/Library/Android/sdk/build-tools/36.0.0/aapt2 dump permissions app/build/outputs/apk/debug/app-debug.apk

# Run instrumented tests on emulator/device (also runnable inside Airplane Mode via am instrument)
./gradlew :app:connectedDebugAndroidTest
```
