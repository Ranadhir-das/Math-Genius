package com.mathgenius.app.data.network

import com.mathgenius.app.domain.contract.AiBackendHealth
import com.mathgenius.app.domain.contract.ConnectivityMonitor
import com.mathgenius.app.domain.contract.ConnectivityStatus
import com.mathgenius.app.domain.contract.EducationalExplanationResult
import com.mathgenius.app.domain.contract.ExplainSolutionRequest
import com.mathgenius.app.domain.contract.InterpretOcrRequest
import com.mathgenius.app.domain.contract.OcrInterpretationResult
import com.mathgenius.app.domain.contract.OnlineAIService
import com.mathgenius.app.domain.contract.OnlineAiResult
import com.mathgenius.app.domain.contract.QuestionUnderstandingResult
import com.mathgenius.app.domain.contract.UnderstandQuestionRequest
import com.mathgenius.app.domain.contract.WordProblemInterpretationResult
import com.mathgenius.app.domain.contract.WordProblemRequest
import com.mathgenius.app.domain.model.AppLanguage
import com.mathgenius.app.domain.model.AvailabilityPhase
import com.mathgenius.app.domain.model.BackendReachabilityState
import com.mathgenius.app.domain.model.SolvingModePreference
import com.mathgenius.app.domain.model.ThemePreference
import com.mathgenius.app.domain.model.UserPreferences
import com.mathgenius.app.domain.repository.PreferencesRepository
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BackendReachabilityManagerTest {

    @Test
    fun internetAvailableWithUnreachableBackendReportsAiUnavailableAndCachesCooldown() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val connectivity = FakeConnectivity(ConnectivityStatus.ONLINE_UNMETERED)
        val prefs = FakePrefs(UserPreferences(aiBackendBaseUrl = "https://api.example.com/"))
        val healthCalls = AtomicInteger(0)
        var now = 1_000L

        val service = FakeHealthService {
            healthCalls.incrementAndGet()
            OnlineAiResult.NetworkError("Connection refused")
        }

        val managerScope = CoroutineScope(SupervisorJob() + dispatcher)
        try {
            val manager = DefaultBackendReachabilityManager(
                connectivityMonitor = connectivity,
                preferencesRepository = prefs,
                onlineAiService = service,
                effectiveBaseUrlProvider = { it },
                healthyCacheTtlMs = 30_000L,
                failureCooldownMs = 20_000L,
                clockMs = { now },
                dispatcher = dispatcher,
                scope = managerScope
            )
            advanceUntilIdle()

            // Initial passive check already probed once and cached failure cooldown
            assertEquals(1, healthCalls.get())
            val state1 = manager.ensureReachable()
            assertTrue(state1 is BackendReachabilityState.Unreachable)
            assertEquals(AvailabilityPhase.AI_UNAVAILABLE_LOCAL_READY, manager.availability.first().phase)
            assertEquals(1, healthCalls.get())

            // Second call inside failure cooldown MUST NOT hammer the backend
            now += 5_000L
            val state2 = manager.ensureReachable()
            assertTrue(state2 is BackendReachabilityState.Unreachable)
            assertEquals(1, healthCalls.get())

            // After cooldown expires -> probes once again
            now += 25_000L
            manager.ensureReachable()
            assertEquals(2, healthCalls.get())
        } finally {
            managerScope.cancel()
        }
    }

    @Test
    fun recoversWhenBackendBecomesAvailableAfterOfflineAndDeduplicatesConcurrentProbes() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val connectivity = FakeConnectivity(ConnectivityStatus.OFFLINE)
        val prefs = FakePrefs(UserPreferences(aiBackendBaseUrl = "https://api.example.com/"))
        val healthCalls = AtomicInteger(0)
        var now = 10_000L

        val okHealth = AiBackendHealth(
            status = "ok",
            service = "math-genius-ai-backend",
            version = "0.5.0-phase5",
            apiVersion = "v1",
            aiProvider = "gemini",
            aiModel = "gemini-4-hydrogen",
            aiConfigured = true
        )
        val service = FakeHealthService {
            healthCalls.incrementAndGet()
            delay(50)
            OnlineAiResult.Success(okHealth)
        }

        val managerScope = CoroutineScope(SupervisorJob() + dispatcher)
        try {
            val manager = DefaultBackendReachabilityManager(
                connectivityMonitor = connectivity,
                preferencesRepository = prefs,
                onlineAiService = service,
                effectiveBaseUrlProvider = { it },
                clockMs = { now },
                dispatcher = dispatcher,
                scope = managerScope
            )
            advanceUntilIdle()

            // While offline -> zero health calls
            assertEquals(0, healthCalls.get())
            assertEquals(AvailabilityPhase.OFFLINE_LOCAL_ACTIVE, manager.availability.first().phase)

            // Device regains Wi-Fi -> automatically checks backend once and becomes ONLINE_AI_AVAILABLE
            connectivity.set(ConnectivityStatus.ONLINE_UNMETERED)
            advanceUntilIdle()
            assertEquals(1, healthCalls.get())
            assertEquals(AvailabilityPhase.ONLINE_AI_AVAILABLE, manager.availability.first().phase)

            // Wi-Fi -> Mobile data transition preserves reachable state without triggering redundant health storm
            connectivity.set(ConnectivityStatus.ONLINE_METERED)
            advanceUntilIdle()
            assertEquals(1, healthCalls.get())
            assertEquals(AvailabilityPhase.ONLINE_AI_AVAILABLE, manager.availability.first().phase)

            // URL change invalidates cache immediately and triggers single probe
            now += 1_000L
            prefs.setAiBackendBaseUrl("https://staging.example.com/")
            advanceUntilIdle()
            assertEquals(2, healthCalls.get())

            // 5 concurrent calls after TTL expiry share single-flight mutex (only 1 extra call!)
            now += 40_000L
            val results = (1..5).map { async { manager.ensureReachable(forceRefresh = false) } }.awaitAll()
            assertTrue(results.all { it is BackendReachabilityState.Reachable })
            assertEquals(3, healthCalls.get())
        } finally {
            managerScope.cancel()
        }
    }

    @Test
    fun offlineOnlyModeNeverMakesHealthCallsAndUnconfiguredProviderShowsAiUnavailable() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val connectivity = FakeConnectivity(ConnectivityStatus.ONLINE_UNMETERED)
        val prefs = FakePrefs(
            UserPreferences(
                aiBackendBaseUrl = "https://api.example.com/",
                solvingModePreference = SolvingModePreference.OFFLINE_ONLY
            )
        )
        val healthCalls = AtomicInteger(0)
        val service = FakeHealthService {
            healthCalls.incrementAndGet()
            OnlineAiResult.Success(
                AiBackendHealth("ok", "svc", "0.5", "v1", "gemini", "gemini-4-hydrogen", aiConfigured = false)
            )
        }

        val managerScope = CoroutineScope(SupervisorJob() + dispatcher)
        try {
            val manager = DefaultBackendReachabilityManager(
                connectivityMonitor = connectivity,
                preferencesRepository = prefs,
                onlineAiService = service,
                effectiveBaseUrlProvider = { it },
                dispatcher = dispatcher,
                scope = managerScope
            )
            advanceUntilIdle()

            // Offline Only never calls /api/v1/health/ even when forced!
            assertEquals(BackendReachabilityState.OfflineOnlyMode, manager.refreshHealth(force = true))
            assertEquals(0, healthCalls.get())
            assertEquals(AvailabilityPhase.OFFLINE_LOCAL_ACTIVE, manager.availability.first().phase)

            // Switch to Automatic -> probes health -> sees aiConfigured=false -> AI_UNAVAILABLE_LOCAL_READY
            prefs.setSolvingModePreference(SolvingModePreference.AUTOMATIC)
            advanceUntilIdle()
            assertEquals(1, healthCalls.get())
            assertTrue(manager.reachabilityState.value is BackendReachabilityState.AiProviderUnconfigured)
            assertEquals(AvailabilityPhase.AI_UNAVAILABLE_LOCAL_READY, manager.availability.first().phase)
        } finally {
            managerScope.cancel()
        }
    }

    private class FakeConnectivity(initial: ConnectivityStatus) : ConnectivityMonitor {
        private val flow = MutableStateFlow(initial)
        override val connectivityStatus: Flow<ConnectivityStatus> = flow
        override suspend fun currentStatus(): ConnectivityStatus = flow.value
        fun set(status: ConnectivityStatus) { flow.value = status }
    }

    private class FakePrefs(initial: UserPreferences) : PreferencesRepository {
        private val flow = MutableStateFlow(initial)
        override val userPreferences: Flow<UserPreferences> = flow
        override suspend fun setThemePreference(preference: ThemePreference) {}
        override suspend fun setLanguage(language: AppLanguage) {}
        override suspend fun setHapticFeedbackEnabled(enabled: Boolean) {}
        override suspend fun setCompactKeypadLayout(enabled: Boolean) {}
        override suspend fun setShowCategoryDescriptions(show: Boolean) {}
        override suspend fun setAiBackendBaseUrl(url: String) {
            flow.value = flow.value.copy(aiBackendBaseUrl = url)
        }
        override suspend fun setSolvingModePreference(mode: SolvingModePreference) {
            flow.value = flow.value.copy(solvingModePreference = mode)
        }
    }

    private class FakeHealthService(
        private val onHealth: suspend () -> OnlineAiResult<AiBackendHealth>
    ) : OnlineAIService {
        override suspend fun isAvailable(): Boolean = onHealth() is OnlineAiResult.Success
        override suspend fun checkHealth(): OnlineAiResult<AiBackendHealth> = onHealth()
        override suspend fun understandQuestion(request: UnderstandQuestionRequest): OnlineAiResult<QuestionUnderstandingResult> =
            OnlineAiResult.NotConfigured("unused")
        override suspend fun interpretWordProblem(request: WordProblemRequest): OnlineAiResult<WordProblemInterpretationResult> =
            OnlineAiResult.NotConfigured("unused")
        override suspend fun explainSolution(request: ExplainSolutionRequest): OnlineAiResult<EducationalExplanationResult> =
            OnlineAiResult.NotConfigured("unused")
        override suspend fun interpretOcr(request: InterpretOcrRequest): OnlineAiResult<OcrInterpretationResult> =
            OnlineAiResult.NotConfigured("unused")
    }
}
