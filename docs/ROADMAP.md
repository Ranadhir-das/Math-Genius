# Math Genius — Development Roadmap

## Phase 1 — Foundation & Architecture (Completed)
- Clean multi-module Gradle setup (`:app` + pure-JVM `:math-core`), `minSdk = 26`, `compileSdk = 36`, provisional application ID `com.mathgenius.app`.
- Modern educational Material 3 design system (Light, Dark, System themes, accessible typography, lightweight custom vector icons, reusable components).
- Navigation Compose graph, Room database (`solutions` table with exported schema v1), DataStore preferences, and Phase 2–4 architecture contracts.

---

## Phase 2 — Offline Mathematics Engine (Completed)
- **Milestone 2A (Pure-JVM Core Engine)**: Exact `BigInteger`-backed `Rational`, `SimplifiedRadical`, `ExactQuadraticRoot`, `ComplexDouble`, and `Polynomial` algebra; recursive-descent expression/equation parser; Arithmetic, Fractions, Percentages, Algebra, Linear Equations, Quadratic Equations, and Powers & Roots solvers.
- **Milestone 2B (Steps, Verification, UI & Offline Testing)**: Operation-driven `OfflineStepGenerator`, independent `OfflineAnswerVerifier`, structured `SolveStatus`, zero-dependency step JSON codec, live `SolverScreen`, interactive `SolutionDetailsScreen`, and Airplane Mode verification.

---

## Phase 3 — Offline Camera Scanning & Mathematical OCR (Completed / Current)
- **Camera & Gallery Capture**: CameraX `1.5.3` live preview with framing guide, shutter capture, flash control, permission-denied & camera-unavailable fallback states, and Android Photo Picker gallery import (zero storage permissions).
- **Low-RAM Image Preprocessing**: Bounded two-pass decoding (`maxEdgePx = 1600`), EXIF + manual 90° rotation, aspect-ratio-preserving interactive crop overlay (`Equation Strip` / `Full Image`), luminance/contrast/Laplacian blur validation, grayscale contrast stretch, mild denoise, and horizontal fraction-bar detection.
- **Bundled Offline OCR + Math Post-Processor**: Bundled Google ML Kit Text Recognition v2 (`16.0.1`, first-run offline with zero `INTERNET` permission) + pure-JVM `MathOcrPostProcessor` for element-boundary preservation, 2D superscripts/subscripts, stacked fractions, Unicode math symbols, multi-line selection, real confidence, and non-mutating visual ambiguity warnings (`1/l`, `0/O`, `x/×`, `V/√`).
- **Recognition Preview & Phase 2 Integration**: Dedicated `Review & Correct` screen reusing `MathExpressionBuffer`, passing confirmed expressions directly into the Phase 2 `OfflineMathematicsSolver` and saving `QuestionSource` (`TYPED`, `CAMERA_SCAN`, `GALLERY_IMPORT`) via non-destructive Room migration `MIGRATION_1_2` (schema v2).
- **Offline Verification**: Verified 100% offline in Android Airplane Mode (`aapt2` confirms zero `INTERNET` / `ACCESS_NETWORK_STATE` permissions; real bundled ML Kit instrumented tests + live Gallery & CameraX UI walkthroughs pass).

---

## Phase 4 — Optional Online AI Tutor, Expanded Topics & Handwriting Pack (Next, Awaiting Approval)
- Expand offline math topics (Geometry, Trigonometry, Calculus, Statistics, Probability, and interactive Formula Library).
- Optional on-device downloadable Vision-to-LaTeX OCR pack (behind `OfflineQuestionRecognizer`) for handwritten math, complex nested fractions, integrals, and matrices without bloating the base APK for 3GB RAM devices.
- Optional connectivity awareness (`ConnectivityMonitor`) and user-controlled online AI tutoring (`OnlineAIService`) strictly decoupled from `:math-core`.
- Multi-language localization packs beyond English and production `applicationId` + Play App Bundle (`.aab`) ABI split release signing.
