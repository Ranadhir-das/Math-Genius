package com.mathgenius.app.domain.orchestrator

import com.mathgenius.app.data.network.DefaultBackendReachabilityManager
import com.mathgenius.app.domain.contract.AiBackendHealth
import com.mathgenius.app.domain.contract.AiExplanationType
import com.mathgenius.app.domain.contract.AiGivenValue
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
import com.mathgenius.app.domain.model.BackendReachabilityState
import com.mathgenius.app.domain.model.SolutionRecord
import com.mathgenius.app.domain.model.SolvingModePreference
import com.mathgenius.app.domain.model.ThemePreference
import com.mathgenius.app.domain.model.UserPreferences
import com.mathgenius.app.domain.repository.AiTutorRepository
import com.mathgenius.app.domain.repository.LocalVerificationOutcome
import com.mathgenius.app.domain.repository.PreferencesRepository
import com.mathgenius.app.domain.repository.SolutionRepository
import com.mathgenius.math.engine.OfflineMathematicsSolver
import com.mathgenius.math.model.SolvingMode
import com.mathgenius.math.model.VerificationStatus
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IntelligentMathOrchestratorTest {

    private val okHealth = AiBackendHealth(
        status = "ok",
        service = "math-genius-ai-backend",
        version = "0.5.0-phase5",
        apiVersion = "v1",
        aiProvider = "gemini",
        aiModel = "gemini-4-hydrogen",
        aiConfigured = true
    )

    @Test
    fun offlineOnlyModeNeverCallsBackendAcrossAnyFeatureAndSolvesLocally() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val env = TestEnv(
            initialConnectivity = ConnectivityStatus.ONLINE_UNMETERED,
            initialMode = SolvingModePreference.OFFLINE_ONLY,
            dispatcher = dispatcher,
            bgScope = backgroundScope
        )
        advanceUntilIdle()

        // 1. Solver solves locally with 0 backend calls
        val solverRes = env.orchestrator.solveFromSolver("3x + 7 = 22", "3x + 7 = 22", null)
        assertTrue(solverRes is OrchestratedSolverOutcome.SolvedLocally)
        assertEquals("x = 5", (solverRes as OrchestratedSolverOutcome.SolvedLocally).solved.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, solverRes.solved.verification.status)

        // 2. Ask AI with supported expression solves locally with 0 backend calls
        val askSupported = env.orchestrator.processAskAiQuestion("20% of 500", isWordProblem = false)
        assertTrue(askSupported is AskAiOrchestratedOutcome.SolvedLocallyFallback)
        assertEquals("100", (askSupported as AskAiOrchestratedOutcome.SolvedLocallyFallback).solved.finalAnswer)

        // 3. Ask AI with unsupported word problem reports Offline Only without calling backend
        val askUnsupported = env.orchestrator.processAskAiQuestion(
            "A train travels 60 km/h and leaves at noon...",
            isWordProblem = true
        )
        assertTrue(askUnsupported is AskAiOrchestratedOutcome.UnsupportedOfflineRequiresOnline)

        // 4. Explanations & OCR AI are blocked with clear offline-only message
        val exp = env.orchestrator.requestAiExplanation(
            ExplainSolutionRequest("3x+7=22", "3x+7=22", "x=5", VerificationStatus.VERIFIED, emptyList(), AiExplanationType.EXPLAIN_STEP)
        )
        assertTrue(exp is OnlineAiResult.NotConfigured)
        val ocr = env.orchestrator.requestAiOcrInterpretation(InterpretOcrRequest("x2 - 5x + 6 = 0"))
        assertTrue(ocr is OnlineAiResult.NotConfigured)

        // Strict guarantee: ZERO calls to OnlineAIService!
        assertEquals(0, env.aiService.totalCalls.get())
    }

    @Test
    fun automaticModeSolvesDirectMathLocallyAndEscalatesWordProblemsWhenOnline() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val env = TestEnv(
            initialConnectivity = ConnectivityStatus.ONLINE_UNMETERED,
            initialMode = SolvingModePreference.AUTOMATIC,
            dispatcher = dispatcher,
            bgScope = backgroundScope
        )
        advanceUntilIdle()

        // Direct expression on Solver -> instant local solve, zero AI understand calls!
        val direct = env.orchestrator.solveFromSolver("2 + 3 * 4", "2+3*4", null)
        assertTrue(direct is OrchestratedSolverOutcome.SolvedLocally)
        assertEquals("14", (direct as OrchestratedSolverOutcome.SolvedLocally).solved.finalAnswer)
        assertEquals(0, env.aiService.understandCalls.get())

        // Word problem on Ask AI -> uses cloud AI to formulate + local math-core to verify!
        val wp = env.orchestrator.processAskAiQuestion(
            "A shopkeeper increases the price of an item by 15%. Original price 200.",
            isWordProblem = true
        ) as AskAiOrchestratedOutcome.WordProblemInterpreted
        val local = wp.verified.localVerification as LocalVerificationOutcome.DeterministicSolved
        assertEquals("230", local.solved.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, local.solved.verification.status)
        assertEquals(1, env.aiService.wordProblemCalls.get())
    }

    @Test
    fun onlinePreferredAttemptsCloudFirstAndFallsBackLocallyAcrossAllFailureTypesWithoutDuplicateHistory() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val failureCases = listOf(
            OnlineAiResult.Timeout("Gateway timeout"),
            OnlineAiResult.RateLimited("HTTP 429 rate limit", retryAfterSeconds = 30),
            OnlineAiResult.ServerError("INTERNAL_ERROR", "HTTP 500 upstream error", 500),
            OnlineAiResult.InvalidResponse("Malformed model output"),
            OnlineAiResult.NotConfigured("Provider key missing"),
            OnlineAiResult.NetworkError("Connection dropped mid-request")
        )

        for ((idx, failure) in failureCases.withIndex()) {
            val env = TestEnv(
                initialConnectivity = ConnectivityStatus.ONLINE_UNMETERED,
                initialMode = SolvingModePreference.ONLINE_PREFERRED,
                dispatcher = dispatcher,
                bgScope = backgroundScope
            )
            env.aiService.understandHandler = { failure }
            advanceUntilIdle()

            // Backend was healthy initially, then fails mid-request -> automatic local fallback!
            val outcome = env.orchestrator.solveFromSolver("3x + 7 = 22", "3x + 7 = 22", null)
            assertTrue("Failure case #$idx ($failure) should fall back locally", outcome is OrchestratedSolverOutcome.SolvedLocally)
            val solved = outcome as OrchestratedSolverOutcome.SolvedLocally
            assertEquals("x = 5", solved.solved.finalAnswer)
            assertEquals(VerificationStatus.VERIFIED, solved.solved.verification.status)
            assertNotNull(solved.fallbackNotice)

            // Exactly ONE Room history record saved (no duplicates!)
            assertEquals(1, env.solutionRepo.records.value.size)
            assertEquals(SolvingMode.OFFLINE_ENGINE, env.solutionRepo.records.value.first().solvingMode)

            // Reachability manager recorded the runtime failure so backend is marked degraded
            assertTrue(env.reachability.reachabilityState.value is BackendReachabilityState.Unreachable)
        }
    }

    @Test
    fun onlinePreferredUsesCloudFirstWhenHealthyAndDeduplicatesRapidRepeatedSolves() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val env = TestEnv(
            initialConnectivity = ConnectivityStatus.ONLINE_UNMETERED,
            initialMode = SolvingModePreference.ONLINE_PREFERRED,
            dispatcher = dispatcher,
            bgScope = backgroundScope
        )
        advanceUntilIdle()

        val first = env.orchestrator.solveFromSolver("What is 20% of 500?", "What is 20% of 500?", null)
        assertTrue(first is OrchestratedSolverOutcome.SolvedHybrid)
        assertEquals("100", (first as OrchestratedSolverOutcome.SolvedHybrid).solved.finalAnswer)
        assertEquals(1, env.aiService.understandCalls.get())
        assertEquals(1, env.solutionRepo.records.value.size)

        // Immediate duplicate tap within 2s dedup window does NOT create a duplicate Room row
        val second = env.orchestrator.solveFromSolver("What is 20% of 500?", "What is 20% of 500?", null)
        assertTrue(second is OrchestratedSolverOutcome.SolvedHybrid)
        assertEquals(1, env.solutionRepo.records.value.size)
    }

    @Test
    fun unsupportedOfflineQuestionReturnsHonestNoticeAndCancellationDoesNotCorruptState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val env = TestEnv(
            initialConnectivity = ConnectivityStatus.OFFLINE,
            initialMode = SolvingModePreference.AUTOMATIC,
            dispatcher = dispatcher,
            bgScope = backgroundScope
        )
        advanceUntilIdle()

        // Offline unsupported calculus -> honest Online Assistance Required, zero Room saves
        val unsup = env.orchestrator.solveFromSolver("sin(x) + cos(x) = 1", "sin(x)+cos(x)=1", null)
        assertTrue(unsup is OrchestratedSolverOutcome.UnsupportedOfflineRequiresOnline)
        assertTrue(env.solutionRepo.records.value.isEmpty())

        // Come online & cancel an in-flight AI request cleanly
        env.connectivity.set(ConnectivityStatus.ONLINE_UNMETERED)
        env.aiService.wordProblemHandler = {
            delay(5_000)
            OnlineAiResult.NotConfigured("should cancel first")
        }
        advanceUntilIdle()

        val job = async {
            env.orchestrator.processAskAiQuestion("A car travels at 50 km/h...", isWordProblem = true)
        }
        testScheduler.advanceTimeBy(100)
        job.cancel()
        var cancelled = false
        try {
            job.await()
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
        assertTrue(env.solutionRepo.records.value.isEmpty())
    }

    private inner class TestEnv(
        initialConnectivity: ConnectivityStatus,
        initialMode: SolvingModePreference,
        dispatcher: kotlinx.coroutines.CoroutineDispatcher,
        bgScope: CoroutineScope
    ) {
        val connectivity = FakeConnectivity(initialConnectivity)
        val prefs = FakePrefs(
            UserPreferences(
                aiBackendBaseUrl = "https://api.example.com/",
                solvingModePreference = initialMode
            )
        )
        val solutionRepo = InMemorySolutionRepo()
        val aiService = ControllableAiService(okHealth)
        val solver = OfflineMathematicsSolver()
        val aiTutorRepo = AiTutorRepository(
            onlineAiService = aiService,
            mathematicsSolver = solver,
            solutionRepository = solutionRepo,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined
        )
        val reachability = DefaultBackendReachabilityManager(
            connectivityMonitor = connectivity,
            preferencesRepository = prefs,
            onlineAiService = aiService,
            effectiveBaseUrlProvider = { it },
            clockMs = { 10_000L },
            dispatcher = dispatcher,
            scope = bgScope
        )
        val orchestrator = IntelligentMathOrchestrator(
            preferencesRepository = prefs,
            connectivityMonitor = connectivity,
            reachabilityManager = reachability,
            mathematicsSolver = solver,
            aiTutorRepository = aiTutorRepo,
            solutionRepository = solutionRepo,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            clockMs = { 10_000L }
        )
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

    private class InMemorySolutionRepo : SolutionRepository {
        val records = MutableStateFlow<List<SolutionRecord>>(emptyList())
        override fun observeAllSolutions(): Flow<List<SolutionRecord>> = records
        override fun observeRecentSolutions(limit: Int): Flow<List<SolutionRecord>> = records.map { it.take(limit) }
        override fun observeBookmarkedSolutions(): Flow<List<SolutionRecord>> = records.map { l -> l.filter { it.isBookmarked } }
        override fun observeSolutionById(id: Long): Flow<SolutionRecord?> = records.map { l -> l.firstOrNull { it.id == id } }
        override suspend fun getSolutionById(id: Long): SolutionRecord? = records.value.firstOrNull { it.id == id }
        override suspend fun saveSolution(record: SolutionRecord): Long {
            val id = (records.value.maxOfOrNull { it.id } ?: 0L) + 1L
            records.value = listOf(record.copy(id = id)) + records.value
            return id
        }
        override suspend fun deleteSolution(id: Long): Boolean = true
        override suspend fun setBookmarked(id: Long, isBookmarked: Boolean): Boolean = true
    }

    private class ControllableAiService(
        private val health: AiBackendHealth
    ) : OnlineAIService {
        val totalCalls = AtomicInteger(0)
        val understandCalls = AtomicInteger(0)
        val wordProblemCalls = AtomicInteger(0)

        var understandHandler: suspend (UnderstandQuestionRequest) -> OnlineAiResult<QuestionUnderstandingResult> = { req ->
            OnlineAiResult.Success(
                QuestionUnderstandingResult(
                    requestId = "req_u",
                    recognizedQuestion = req.question,
                    mathematicalIntent = "percentage",
                    structuredExpression = "20% of 500",
                    variables = emptyList(),
                    givenValues = listOf(AiGivenValue("rate", "20%")),
                    requiredOutput = "100",
                    ambiguities = emptyList(),
                    proposedSolutionStrategy = "Multiply 0.20 by 500.",
                    explanation = "20% of 500 is 100.",
                    confidence = 0.95f,
                    requiresHumanConfirmation = false,
                    localVerificationPossible = true,
                    unsupportedReason = null,
                    providerTag = "gemini:gemini-4-hydrogen",
                    latencyMs = 180,
                    estimatedCostUsd = "0.001000"
                )
            )
        }

        var wordProblemHandler: suspend (WordProblemRequest) -> OnlineAiResult<WordProblemInterpretationResult> = { req ->
            OnlineAiResult.Success(
                WordProblemInterpretationResult(
                    requestId = "req_wp",
                    recognizedQuestion = req.problemText,
                    mathematicalIntent = "percentage_increase",
                    givenValues = listOf(AiGivenValue("original", "200"), AiGivenValue("rate", "15%")),
                    unknownVariables = listOf("new_price"),
                    formulatedExpression = "15% increase of 200",
                    stepPlan = listOf("Compute 15% of 200", "Add to 200"),
                    explanation = "A 15% increase on 200 adds 30.",
                    ambiguities = emptyList(),
                    confidence = 0.94f,
                    requiresHumanConfirmation = false,
                    localVerificationPossible = true,
                    unsupportedReason = null,
                    providerTag = "gemini:gemini-4-hydrogen",
                    latencyMs = 200,
                    estimatedCostUsd = "0.001200"
                )
            )
        }

        override suspend fun isAvailable(): Boolean = checkHealth() is OnlineAiResult.Success
        override suspend fun checkHealth(): OnlineAiResult<AiBackendHealth> {
            totalCalls.incrementAndGet()
            return OnlineAiResult.Success(health)
        }
        override suspend fun understandQuestion(request: UnderstandQuestionRequest): OnlineAiResult<QuestionUnderstandingResult> {
            totalCalls.incrementAndGet()
            understandCalls.incrementAndGet()
            return understandHandler(request)
        }
        override suspend fun interpretWordProblem(request: WordProblemRequest): OnlineAiResult<WordProblemInterpretationResult> {
            totalCalls.incrementAndGet()
            wordProblemCalls.incrementAndGet()
            return wordProblemHandler(request)
        }
        override suspend fun explainSolution(request: ExplainSolutionRequest): OnlineAiResult<EducationalExplanationResult> {
            totalCalls.incrementAndGet()
            return OnlineAiResult.NotConfigured("unused")
        }
        override suspend fun interpretOcr(request: InterpretOcrRequest): OnlineAiResult<OcrInterpretationResult> {
            totalCalls.incrementAndGet()
            return OnlineAiResult.NotConfigured("unused")
        }
    }
}
