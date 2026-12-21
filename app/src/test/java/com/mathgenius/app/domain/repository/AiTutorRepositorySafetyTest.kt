package com.mathgenius.app.domain.repository

import com.mathgenius.app.domain.contract.AiBackendHealth
import com.mathgenius.app.domain.contract.AiGivenValue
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
import com.mathgenius.app.domain.model.SolutionRecord
import com.mathgenius.math.engine.OfflineMathematicsSolver
import com.mathgenius.math.model.MathProblemRequest
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolvingMode
import com.mathgenius.math.model.VerificationStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Mathematical safety firewall tests verifying that:
 * 1. Supported LLM-formulated expressions are ALWAYS calculated and verified locally by `:math-core`.
 * 2. Wrong LLM arithmetic/prose NEVER overrides `:math-core`'s deterministic answer.
 * 3. Malformed, division-by-zero, or unsupported LLM expressions NEVER receive `VERIFIED`.
 * 4. Offline solving continues working independently when the AI backend is offline/unreachable.
 */
class AiTutorRepositorySafetyTest {

    private val offlineSolver = OfflineMathematicsSolver()

    @Test
    fun wordProblemFormulatedByAiIsCalculatedAndVerifiedLocallyByMathCore() = runTest {
        val repo = InMemoryRepo()
        val aiService = StubAiService(
            wordProblemResult = OnlineAiResult.Success(
                WordProblemInterpretationResult(
                    requestId = "req_shop",
                    recognizedQuestion = "A shopkeeper increases the price of an item by 15%. Original price 200.",
                    mathematicalIntent = "percentage_increase",
                    givenValues = listOf(AiGivenValue("original", "200"), AiGivenValue("rate", "15%")),
                    unknownVariables = listOf("new_price"),
                    formulatedExpression = "15% increase of 200",
                    stepPlan = listOf("Compute 15% of 200", "Add to 200"),
                    // Intentionally wrong prose number ("245") to prove math-core authority!
                    explanation = "Increase 200 by 15% (an LLM might erroneously guess 245).",
                    ambiguities = emptyList(),
                    confidence = 0.94f,
                    requiresHumanConfirmation = false,
                    localVerificationPossible = true,
                    unsupportedReason = null,
                    providerTag = "gemini:gemini-4-hydrogen",
                    latencyMs = 250,
                    estimatedCostUsd = "0.001200"
                )
            )
        )

        val coordinator = AiTutorRepository(
            onlineAiService = aiService,
            mathematicsSolver = offlineSolver,
            solutionRepository = repo,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined
        )

        val result = coordinator.interpretAndVerifyWordProblem(
            "A shopkeeper increases the price of an item by 15%. Its original price was 200. What is the new price?"
        ) as OnlineAiResult.Success

        val local = result.data.localVerification as LocalVerificationOutcome.DeterministicSolved
        // Deterministic math-core produces exact 230 and VERIFIED — NOT the LLM's wrong 245!
        assertEquals("230", local.solved.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, local.solved.verification.status)
        assertEquals(1, repo.saved.value.size)
        assertEquals(SolvingMode.HYBRID, repo.saved.value.first().solvingMode)
        assertEquals("230", repo.saved.value.first().finalAnswer)
    }

    @Test
    fun intentionallyIncorrectMalformedAndUnsupportedLlmExpressionsNeverReceiveVerified() = runTest {
        val repo = InMemoryRepo()

        // Case A: LLM emits broken syntax ("2x ++ = ??") claiming localVerificationPossible=true
        val brokenAi = StubAiService(
            understandResult = OnlineAiResult.Success(
                QuestionUnderstandingResult(
                    requestId = "req_bad",
                    recognizedQuestion = "Bad parse",
                    mathematicalIntent = "algebra",
                    structuredExpression = "2x ++ = ??",
                    variables = listOf("x"),
                    givenValues = emptyList(),
                    requiredOutput = "x",
                    ambiguities = emptyList(),
                    proposedSolutionStrategy = "Solve",
                    explanation = "Bad LLM formula",
                    confidence = 0.99f,
                    requiresHumanConfirmation = false,
                    localVerificationPossible = true,
                    unsupportedReason = null,
                    providerTag = "mock",
                    latencyMs = 50,
                    estimatedCostUsd = "0.000100"
                )
            )
        )
        val brokenCoord = AiTutorRepository(
            onlineAiService = brokenAi,
            mathematicsSolver = offlineSolver,
            solutionRepository = repo,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined
        )
        val brokenRes = brokenCoord.understandAndVerifyQuestion("Solve something") as OnlineAiResult.Success
        val brokenLocal = brokenRes.data.localVerification as LocalVerificationOutcome.NotLocallyVerified
        assertNotEquals(VerificationStatus.VERIFIED, brokenLocal.verification.status)
        assertTrue(repo.saved.value.isEmpty())

        // Case B: LLM emits division by zero ("10 / (5 - 5)")
        val divZeroLocal = brokenCoord.verifyConfirmedExpressionLocally(
            originalQuestion = "Divide 10 by 5 minus 5",
            confirmedExpression = "10 / (5 - 5)"
        ) as LocalVerificationOutcome.NotLocallyVerified
        assertNotEquals(VerificationStatus.VERIFIED, divZeroLocal.verification.status)

        // Case C: LLM emits unsupported calculus ("derivative(sin(x))")
        val calcAi = StubAiService(
            understandResult = OnlineAiResult.Success(
                QuestionUnderstandingResult(
                    requestId = "req_calc",
                    recognizedQuestion = "Derivative of sin(x)",
                    mathematicalIntent = "calculus",
                    structuredExpression = "derivative(sin(x))",
                    variables = listOf("x"),
                    givenValues = emptyList(),
                    requiredOutput = "cos(x)",
                    ambiguities = emptyList(),
                    proposedSolutionStrategy = "Differentiate sin(x)",
                    explanation = "The derivative of sin(x) is cos(x).",
                    confidence = 0.95f,
                    requiresHumanConfirmation = true,
                    localVerificationPossible = false,
                    unsupportedReason = "Calculus is outside Phase 2 deterministic verification.",
                    providerTag = "mock",
                    latencyMs = 80,
                    estimatedCostUsd = "0.000200"
                )
            )
        )
        val calcCoord = AiTutorRepository(
            onlineAiService = calcAi,
            mathematicsSolver = offlineSolver,
            solutionRepository = repo,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined
        )
        val calcRes = calcCoord.understandAndVerifyQuestion("Derivative of sin(x)") as OnlineAiResult.Success
        val calcLocal = calcRes.data.localVerification as LocalVerificationOutcome.NotLocallyVerified
        assertEquals(VerificationStatus.UNABLE_TO_VERIFY, calcLocal.verification.status)
    }

    @Test
    fun offlineSolverContinuesIndependentlyWhenBackendIsUnreachable() = runTest {
        val failingAi = StubAiService(
            understandResult = OnlineAiResult.NetworkError("Offline / Airplane Mode")
        )
        val coordinator = AiTutorRepository(
            onlineAiService = failingAi,
            mathematicsSolver = offlineSolver,
            solutionRepository = InMemoryRepo(),
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined
        )

        // Online AI fails gracefully with NetworkError...
        assertTrue(coordinator.understandAndVerifyQuestion("What is 20% of 500?") is OnlineAiResult.NetworkError)

        // ...while Phase 2 offline solver continues solving & verifying 100% independently!
        val solved = offlineSolver.solve(MathProblemRequest("20% of 500")) as SolveOutcome.Solved
        assertEquals("100", solved.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, solved.verification.status)
    }

    private class StubAiService(
        private val understandResult: OnlineAiResult<QuestionUnderstandingResult> =
            OnlineAiResult.NotConfigured("stub"),
        private val wordProblemResult: OnlineAiResult<WordProblemInterpretationResult> =
            OnlineAiResult.NotConfigured("stub")
    ) : OnlineAIService {
        override suspend fun isAvailable(): Boolean = true
        override suspend fun checkHealth(): OnlineAiResult<AiBackendHealth> =
            OnlineAiResult.NotConfigured("stub")
        override suspend fun understandQuestion(request: UnderstandQuestionRequest) = understandResult
        override suspend fun interpretWordProblem(request: WordProblemRequest) = wordProblemResult
        override suspend fun explainSolution(request: ExplainSolutionRequest): OnlineAiResult<EducationalExplanationResult> =
            OnlineAiResult.NotConfigured("stub")
        override suspend fun interpretOcr(request: InterpretOcrRequest): OnlineAiResult<OcrInterpretationResult> =
            OnlineAiResult.NotConfigured("stub")
    }

    private class InMemoryRepo : SolutionRepository {
        val saved = MutableStateFlow<List<SolutionRecord>>(emptyList())
        override fun observeAllSolutions(): Flow<List<SolutionRecord>> = saved
        override fun observeRecentSolutions(limit: Int): Flow<List<SolutionRecord>> = saved.map { it.take(limit) }
        override fun observeBookmarkedSolutions(): Flow<List<SolutionRecord>> = saved.map { l -> l.filter { it.isBookmarked } }
        override fun observeSolutionById(id: Long): Flow<SolutionRecord?> = saved.map { l -> l.firstOrNull { it.id == id } }
        override suspend fun getSolutionById(id: Long): SolutionRecord? = saved.value.firstOrNull { it.id == id }
        override suspend fun saveSolution(record: SolutionRecord): Long {
            val id = (saved.value.maxOfOrNull { it.id } ?: 0L) + 1L
            saved.value = listOf(record.copy(id = id)) + saved.value
            return id
        }
        override suspend fun deleteSolution(id: Long): Boolean = true
        override suspend fun setBookmarked(id: Long, isBookmarked: Boolean): Boolean = true
    }
}
