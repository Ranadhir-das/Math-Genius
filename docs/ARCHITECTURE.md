# Math Genius — Architecture Guide (Phase 3)

## 1. Architectural Principles

Math Genius follows **MVVM + Clean Architecture** with a strict **offline-first** posture and low-memory discipline tailored for Android devices with **3GB–4GB RAM** (minimum Android 8.0 / API 26).

Key design invariants:
1. **Single Mathematics Engine (`:math-core`)**: All tokenization, AST parsing, exact arithmetic, symbolic polynomial algebra, linear/quadratic equation solving, step generation, independent answer verification, step JSON serialization, and 2D OCR mathematical post-processing live inside a pure-JVM Kotlin Gradle module with zero Android or Compose dependencies.
2. **Strict OCR-vs-Solver Separation**: Camera/Gallery OCR only recognizes, reconstructs, and validates mathematical expressions for human review. Every confirmed expression passes exclusively through the Phase 2 `OfflineMathematicsSolver` + `OfflineAnswerVerifier`.
3. **Zero Internet Permissions**: Transitive `INTERNET` and `ACCESS_NETWORK_STATE` permissions from ML Kit telemetry dependencies are explicitly stripped via `tools:node="remove"` in `AndroidManifest.xml` and verified with `aapt2 dump permissions`. Only `android.permission.CAMERA` is declared (requested lazily on Scanner entry); gallery import uses Android's `PickVisualMedia` photo picker with zero storage permissions.
4. **Honest Uncertainty & Verification**: Neither OCR confidence nor solver verification is ever fabricated. Visual ambiguities (`1/l`, `0/O`, `x/×`, `V/√`) and low-confidence readings (`< 75%`) trigger warnings and one-tap suggestions instead of silently mutating the student's question.

---

## 2. Module & Package Structure

```text
MathGenius/
├── math-core/                                 # Pure Kotlin/JVM module (zero Android imports)
│   └── src/main/kotlin/com/mathgenius/math/
│       ├── contract/                          # MathematicsSolver, QuestionParser, StepGenerator, AnswerVerifier
│       ├── model/
│       │   ├── MathCategory.kt
│       │   ├── SolvingMode.kt
│       │   ├── QuestionSource.kt              # TYPED, CAMERA_SCAN, GALLERY_IMPORT
│       │   ├── MathInputModel.kt              # Cursor-aware MathExpressionInput & Buffer
│       │   └── MathEngineModels.kt            # SolveStatus, VerificationStatus, MathStep, SolveOutcome
│       ├── ocr/
│       │   ├── OcrModels.kt                   # OcrBox, OcrSymbol, OcrElement, OcrLine, HorizontalBarHint, MathOcrResult
│       │   └── MathOcrPostProcessor.kt        # 2D superscript/subscript/stacked-fraction reconstructor & ambiguity analyzer
│       └── engine/                            # Phase 2 parser, exact Rational/Radical/Polynomial, solvers, steps, verifier, JSON codec
│
└── app/                                       # Android Jetpack Compose application
    ├── schemas/                               # Exported Room schemas (1.json and 2.json)
    └── src/main/java/com/mathgenius/app/
        ├── di/AppContainer.kt                 # Lazy manual DI wiring OfflineMathematicsSolver & MlKitOfflineQuestionRecognizer
        ├── domain/
        │   ├── contract/                      # OfflineQuestionRecognizer (+ NormalizedCropRect, ImageQualityReport), OnlineAIService, ConnectivityMonitor
        │   ├── model/                         # SolutionRecord (with inputSource), UserPreferences
        │   └── repository/                    # SolutionRepository, PreferencesRepository
        ├── data/
        │   ├── local/                         # AppDatabase (v2 + MIGRATION_1_2), SolutionEntity (input_source), SolutionDao
        │   ├── ocr/
        │   │   ├── ImagePreprocessor.kt       # Bounded decode, EXIF/manual rotate, crop, quality checks, contrast/denoise, fraction-bar detection
        │   │   └── MlKitOfflineQuestionRecognizer.kt # Bundled ML Kit v2 adapter on Dispatchers.Default with deterministic bitmap recycling
        │   ├── preferences/                   # DataStorePreferencesRepository
        │   └── repository/                    # LocalSolutionRepository
        └── ui/
            ├── designsystem/                  # Material 3 light/dark theme, custom icons (Flash, Gallery, Rotate, Crop), components
            ├── navigation/                    # Navigation Compose graph
            ├── viewmodel/                     # Main, Home, Solver, Scanner (state machine), Details, History, Settings
            └── screens/
                ├── scanner/
                │   ├── ScannerScreen.kt       # Lazy CAMERA permission + stage router
                │   ├── CameraCaptureContent.kt# CameraX PreviewView, reticle, shutter, flash, gallery picker, fallback states
                │   ├── ImageCropAdjustContent.kt # Aspect-ratio-preserving draggable crop viewport, presets, rotate 90°
                │   └── RecognitionReviewContent.kt # Cropped preview, confidence/warnings, MathExpressionBuffer editor, Phase 2 solve card
                └── ...                        # Home, Solver, SolutionDetails, History, FormulaLibrary, Settings
```

---

## 3. OCR Technology Evaluation & Dependency Decisions (Phase 3)

| Candidate | Offline First-Run | APK / Model Footprint | Runtime RAM | License | Decision |
| --- | --- | --- | --- | --- | --- |
| **Google ML Kit Text Recognition v2 (Bundled Latin `16.0.1`) + Custom `:math-core` 2D Math Post-Processor** | **Yes** (bundled, zero download) | `+1.22 MB` model + `6.5–11.2 MB` per ABI (`~9.7–13.8 MB` single-ABI AAB; `+43.5 MB` universal 4-ABI debug APK) | **Low** (`+37 MB` PSS post-OCR; `119–134 MB` total PSS) | Google ML Kit Terms of Service (free for commercial apps, on-device only) | **Selected for Phase 3** |
| **Google ML Kit Unbundled (`play-services-mlkit-text-recognition`)** | No (requires Play Services download on first run) | Tiny APK (`~200 KB`) | Low | Google Play Services ToS | Rejected for Phase 3 — breaks first-run airplane-mode guarantee |
| **Tesseract4Android (`tess-two` / `tesseract4android`)** | Yes | `~20–30 MB+` (`eng.traineddata` + Leptonica/Tesseract native libs) | Moderate–High | Apache 2.0 | Rejected — weaker real-world camera text detection & symbol boxes |
| **On-Device Vision-to-LaTeX ONNX Models (Pix2Tex / RapidLaTeXOCR / Texify)** | Yes if bundled | `+50–120 MB` quantized weights + ONNX Runtime | **High** (`250–600 MB` runtime heap) | MIT / Apache / GPL | Deferred — unsuitable as mandatory default on 3GB RAM phones; planned as an optional downloadable pack behind `OfflineQuestionRecognizer` |

### Camera & Image Dependencies Added
- **CameraX `1.5.3`** (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view`) — Apache 2.0
- **AndroidX ExifInterface `1.4.2`** — Apache 2.0
- **ML Kit Bundled Text Recognition `16.0.1`** — Google ML Kit Terms of Service

---

## 4. End-to-End Scanning & OCR Pipeline

```text
CameraX Capture / Android Photo Picker
  │ (JPEG bytes + EXIF rotation via ImagePreprocessor.loadBoundedJpegBytesFromUri, maxEdge=1600px)
  ▼
ImageCropAdjustContent (Draggable crop box, Equation Strip / Full Image, Rotate 90°, Retake)
  │ (Dispatchers.Default)
  ▼
ImagePreprocessor.preprocessForOcr
  ├─ Quality validation (min size 24px, mean luminance, contrast stdDev, Laplacian blur variance)
  ├─ Grayscale luminance + 2%–98% histogram contrast stretch
  ├─ Edge-preserving 3×3 mild denoise
  └─ Horizontal fraction-bar pixel detector -> List<HorizontalBarHint>
  ▼
MlKitOfflineQuestionRecognizer (Bundled TextRecognition Latin v2; recycles all bitmaps in finally)
  ▼
MathOcrPostProcessor (:math-core, pure JVM)
  ├─ Element-boundary-preserving symbol assembly + 2D superscript/subscript reconstruction
  ├─ Stacked fraction reconstruction (text bar or HorizontalBarHint)
  ├─ Safe Unicode math normalization (−, ×, ÷, ½..¾, ², √, ∛)
  ├─ Visual ambiguity analysis (1/l, 0/O, x/×, V/√) with optional suggestions (zero silent mutation)
  ├─ Real average symbol confidence + Phase 2 parser dry-run check
  ▼
RecognitionReviewContent (Cropped preview, warnings, quick-fix chips, MathExpressionBuffer editor)
  │ (User confirms or edits -> Continue to Solve)
  ▼
Phase 2 OfflineMathematicsSolver + OfflineAnswerVerifier -> Room History (CAMERA_SCAN / GALLERY_IMPORT) -> SolutionDetailsScreen
```

---

## 5. Local Database Schema Migration (`v1 → v2`)

`AppDatabase` upgraded non-destructively from `version = 1` to `version = 2` via `MIGRATION_1_2`:
```sql
ALTER TABLE solutions ADD COLUMN input_source TEXT NOT NULL DEFAULT 'typed'
```
- Existing Phase 1/2 rows automatically inherit `'typed'` (`QuestionSource.TYPED`).
- Both `app/schemas/com.mathgenius.app.data.local.AppDatabase/1.json` and `2.json` are committed and verified by `AppDatabaseMigrationTest`.

---

## 6. Memory, Startup & APK Size Discipline (3GB/4GB RAM Phones)

- **Lazy ML Kit & CameraX initialization**: `MlKitOfflineQuestionRecognizer` is constructed lazily (`by lazy`) only when the user enters the Scanner workflow — **zero startup penalty** on Home launch (`TotalTime: 1,923 ms` cold start, `81.4 MB` idle PSS on `Pixel_4_API_30`).
- **Deterministic bitmap recycling**: Two-pass `inSampleSize` decoding caps images at `1600px` longest edge; intermediate decoded, cropped, and enhanced bitmaps are recycled inside `try/finally`.
- **Single-ABI Production Delivery**: While the universal 4-ABI debug APK is `56.92 MB` (`59,685,837` bytes vs Phase 2's `13.23 MB`), `39.36 MB` of that is ML Kit native libraries duplicated across 4 ABIs (`arm64-v8a` `10.61 MB`, `armeabi-v7a` `6.51 MB`, `x86` `11.08 MB`, `x86_64` `11.16 MB`). Production Android App Bundle (`.aab`) delivery ships only one ABI per phone (`~9.7–13.8 MB` net device increase).

---

## 7. Future Phase Contracts (Unchanged & Isolated)

- **Phase 4 (Optional Online AI & Expanded Math)**: `OnlineAIService` and `ConnectivityMonitor` remain strictly outside `:math-core` and completely optional. An optional downloadable Vision-to-LaTeX pack can plug directly behind `OfflineQuestionRecognizer` without changing UI or solver layers.
