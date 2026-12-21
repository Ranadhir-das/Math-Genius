# Math Genius — Testing Strategy & Verification (Phase 5)

## Automated Test Suites (87 Automated Tests Total — 100% Passing)

### 1. Android Phase 5 Connectivity, Reachability, Orchestration & Switching UI (`:app:testDebugUnitTest` — 12 new Phase 5 tests)
- `AndroidConnectivityMonitorTest` (2 tests): verifies pure `NetworkCapabilitiesSnapshot` classification (unmetered Wi-Fi, metered cellular, airplane mode / null network, unvalidated captive portal, missing `INTERNET` capability) and Robolectric `ConnectivityManager` transitions (Wi-Fi → mobile data → airplane mode connectivity loss → recovery + clean callback unregistration).
- `BackendReachabilityManagerTest` (3 tests): verifies internet-available-but-backend-unreachable (`AI_UNAVAILABLE_LOCAL_READY`) with failure cooldown caching (zero repeated hammering), offline → Wi-Fi recovery + Wi-Fi → mobile transition without redundant probes + URL-change invalidation + 5-way concurrent single-flight probe deduplication, and `Offline Only` making zero `/api/v1/health/` calls even when forced plus `aiConfigured = false` handling.
- `IntelligentMathOrchestratorTest` (5 tests):
  - `Offline Only` mode never calls `OnlineAIService` across Solver, Ask AI, Explanations, or OCR interpretation while solving supported questions locally.
  - `Automatic` mode solves direct math locally with 0 AI calls and escalates word problems to cloud AI + local `:math-core` verification when online.
  - `Online Preferred` attempts cloud AI first and falls back cleanly to `:math-core` across all 6 failure types (`Timeout`, HTTP `429 RateLimited`, HTTP `500 ServerError`, `InvalidResponse`, `NotConfigured`, `NetworkError`), writing exactly 1 Room history record per solve and marking the backend degraded.
  - `Online Preferred` hybrid happy path + rapid repeated tap deduplication (no duplicate Room rows within the `2s` window).
  - Offline unsupported question (`sin(x) + cos(x) = 1`) returns honest `UnsupportedOfflineRequiresOnline` with 0 Room saves, plus clean coroutine `CancellationException` handling for mid-flight AI requests.
- `SettingsAndSwitchingUiTest` (2 tests): Robolectric Jetpack Compose UI tests verifying Solving Mode radio switching (`Automatic` / `Offline Only` / `Online Preferred`) persisted in DataStore, live status banners (`Online — AI available` → `Offline — Local mathematics engine active`), and `AskAiScreen` local fallback (`20% of 500` → `100`, `Verified`) + honest `Unsupported offline question — Online assistance required` banner.

### 2. Android Phase 1–4 Regression Suite (`:app:testDebugUnitTest` — 25 regression tests, 37 `:app` tests total)
- **Phase 4 (7 tests)**: `RetrofitOnlineAiServiceTest` (2, real OkHttp `MockWebServer`), `AiTutorRepositorySafetyTest` (3 — Mathematical Safety Firewall), `AiAssistantViewModelAndUiTest` (2).
- **Phase 1–3 (18 tests)**: `AppDatabaseMigrationTest`, `SolutionDaoTest` (3), `LocalSolutionRepositoryTest`, `DataStorePreferencesRepositoryTest`, `ImagePreprocessorTest` (3), `ScannerViewModelTest` (3), `RecognitionReviewUiTest`, `SolverViewModelTest` (3), `SolutionDetailsViewModelTest`, `MathGeniusNavigationAndUiTest`.

### 3. Pure-JVM Mathematics Engine & OCR Post-Processor (`:math-core:test` — 29 tests)
- All 23 Phase 2 deterministic solver, parser, step, and verification tests + 6 Phase 3 `MathOcrPostProcessorTest` tests pass without regression.

### 4. Django REST Backend Regression Suite (`backend/` — 17 tests)
- `test_health_and_security.py` (4), `test_endpoints_and_validation.py` (8), `test_provider_adapters.py` (3), `test_privacy_and_rate_limits.py` (2) — all deterministic with mocked AI adapters (zero paid API calls).

### 5. Android Instrumented Suite (`:app:connectedDebugAndroidTest` — 4 tests on `Pixel_4_API_30` Emulator)
- `AndroidConnectivityMonitorInstrumentedTest` (1): exercises real Android `ConnectivityManager.registerDefaultNetworkCallback` with `ACCESS_NETWORK_STATE`, immediate status emission, clean callback unregistration, and Airplane Mode offline reporting.
- `AppDatabaseInstrumentedTest` (1): Room v2 SQLite insert/bookmark/delete on Android.
- `MlKitOfflineMathOcrInstrumentedTest` (2): Bundled offline ML Kit v2 OCR recognition on Android.

---

## Static Analysis, Permissions & Security Checks
- **Android Lint (`:app:lintDebug`)**: **0 errors**, **0 non-dependency code warnings** (only standard dependency/targetSdk newer-version advisories).
- **Permissions (`aapt2 dump permissions`)**: Strictly `CAMERA`, `INTERNET`, `ACCESS_NETWORK_STATE`, and AndroidX `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` — zero location, storage, or background permissions.
- **Secret Scan**: Zero provider API keys, private keys, or credentials in Android source, resources, or Git diff.
- **Physical Device Status**: No physical Android handset was connected via ADB during Phase 5 verification; Android runtime validation was executed on the `Pixel_4_API_30` emulator.

---

## Commands

```bash
# 1. Backend tests
cd backend && .venv/bin/python manage.py test --verbosity=2

# 2. Android JVM tests, Lint, and Debug / AndroidTest APKs
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew :math-core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest

# 3. Android instrumented tests (requires emulator or connected device)
./gradlew :app:connectedDebugAndroidTest
```
