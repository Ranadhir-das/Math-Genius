# Math Genius — Testing Strategy & Verification (Phase 4)

## Automated Test Suites (74 Automated Tests Total)

### 1. Django REST Backend (`backend/` — 17 tests)
Executed with `python manage.py test --verbosity=2` using mocked AI provider adapters (zero external network calls or API keys required):
- `test_health_and_security.py` (4 tests): `/api/v1/health/` readiness & zero secret exposure, HTTP `413 PAYLOAD_TOO_LARGE` body limit enforcement, `SecretRedactionFilter` API key/Bearer scrubbing, and `core/validators.py` expression safety + Phase 2 scope classification.
- `test_endpoints_and_validation.py` (8 tests): `/api/v1/ai/understand-question/`, `/api/v1/ai/word-problem/` (supported percentage increase + unsupported calculus), `/api/v1/ai/explain-solution/` (deterministic authority preservation + `EXPLAIN_MISTAKE` attempt validation), `/api/v1/ai/interpret-ocr/` (mandatory `requires_human_confirmation=true` + rejection of inline `data:image/` uploads), provider timeout (`504`), provider failure (`502`), unconfigured key (`503`), malformed JSON/missing keys (`502`), and blank request validation (`400`).
- `test_provider_adapters.py` (3 tests): `GeminiProviderAdapter` (`store=False`, JSON schema `response_format`, malformed output, timeout, missing key), `OpenAICompatibleProviderAdapter` (HTTP 200, timeout, `AI_PROVIDER=openai` switching), and USD cost estimation.
- `test_privacy_and_rate_limits.py` (2 tests): Confirms `UsageMetric` stores zero student question text or PII, and `AIBurstRateThrottle` returns HTTP `429 RATE_LIMITED` while keeping `/api/v1/health/` unthrottled.
- Production security audit: `DJANGO_ENV=production ... python manage.py check --deploy` reports **0 issues / 0 warnings**.

### 2. Pure-JVM Mathematics Engine & OCR Post-Processor (`:math-core:test` — 29 tests)
- All 23 Phase 2 deterministic solver, parser, step, and verification regression tests + 6 Phase 3 `MathOcrPostProcessorTest` tests pass without regression.

### 3. Android JVM Unit, Networking, Mathematical Safety & Compose UI (`:app:testDebugUnitTest` — 25 tests)
- **Phase 4 Additions (7 tests)**:
  - `RetrofitOnlineAiServiceTest` (2 tests, real OkHttp `MockWebServer`): JSON serialization/deserialization across all 5 `/api/v1/` endpoints, text-only OCR request assertion, release HTTPS-only guard, empty URL `NotConfigured`, HTTP `429`/`503`, malformed JSON `InvalidResponse`, socket `Timeout`, and coroutine `CancellationException` handling.
  - `AiTutorRepositorySafetyTest` (3 tests — **Mathematical Safety Firewall**): proves AI-formulated word problem (`15% increase of 200`) computes exact `230` (`VERIFIED`) locally even when LLM prose states a wrong number (`245`); proves malformed (`2x ++ = ??`), division-by-zero (`10/(5-5)`), and unsupported calculus (`derivative(sin(x))`) LLM expressions NEVER receive `VERIFIED`; proves offline solving continues independently when backend is unreachable.
  - `AiAssistantViewModelAndUiTest` (2 tests): end-to-end Compose UI test of `AskAiScreen` (word problem → local `230` + `Verified` + `Computed Locally`, `Give Hint` withholding answer, timeout error fallback) and `SolutionDetailsScreen` (AI Tutor Explanations displayed without altering verified `x = 5`).
- **Phase 1–3 Regression (18 tests)**: `AppDatabaseMigrationTest`, `SolutionDaoTest`, `LocalSolutionRepositoryTest`, `DataStorePreferencesRepositoryTest`, `ImagePreprocessorTest`, `ScannerViewModelTest`, `RecognitionReviewUiTest`, `SolverViewModelTest`, `SolutionDetailsViewModelTest`, `MathGeniusNavigationAndUiTest`.

### 4. Android Instrumented Real Offline ML Kit & Room Suite (`:app:connectedDebugAndroidTest` — 3 tests)
- `AppDatabaseInstrumentedTest` (1) and `MlKitOfflineMathOcrInstrumentedTest` (2) verified in Airplane Mode on `Pixel_4_API_30` (compile-verified cleanly in Phase 4 via `:app:assembleDebugAndroidTest`).

---

## Commands

```bash
# 1. Backend tests & production deploy security check
cd backend && .venv/bin/python manage.py test --verbosity=2
cd backend && DJANGO_ENV=production DJANGO_SECRET_KEY="$(python3 -c 'import secrets; print(secrets.token_urlsafe(48))')" DJANGO_ALLOWED_HOSTS="api.example.com" .venv/bin/python manage.py check --deploy

# 2. Android unit, safety, Retrofit & Compose UI tests + Lint + APKs
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew :math-core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest
```
