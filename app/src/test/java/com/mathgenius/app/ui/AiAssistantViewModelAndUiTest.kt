package com.mathgenius.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mathgenius.app.domain.contract.AiBackendHealth
import com.mathgenius.app.domain.contract.AiExplanationType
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
import com.mathgenius.app.domain.repository.AiTutorRepository
import com.mathgenius.app.domain.repository.SolutionRepository
import com.mathgenius.app.ui.designsystem.theme.MathGeniusTheme
import com.mathgenius.app.ui.screens.ai.AskAiScreen
import com.mathgenius.app.ui.screens.details.SolutionDetailsScreen
import com.mathgenius.app.ui.viewmodel.AiAssistantResultState
import com.mathgenius.app.ui.viewmodel.AiAssistantViewModel
import com.mathgenius.app.ui.viewmodel.AiExplanationPanelState
import com.mathgenius.app.ui.viewmodel.AiQuestionMode
import com.mathgenius.app.ui.viewmodel.SolutionDetailsUiState
import com.mathgenius.math.engine.OfflineMathematicsSolver
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.QuestionSource
import com.mathgenius.math.model.SolvingMode
import com.mathgenius.math.model.VerificationResult
import com.mathgenius.math.model.VerificationStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class AiAssistantViewModelAndUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun askAiScreenDisplaysLocallyVerifiedWordProblemAnswerAndHandlesErrors() {
        val repo = InMemorySolutionRepo()
        val fakeAi = FakeOnlineAiService()
        val coordinator = AiTutorRepository(
            onlineAiService = fakeAi,
            mathematicsSolver = OfflineMathematicsSolver(),
            solutionRepository = repo,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined
        )
        val viewModel = AiAssistantViewModel(coordinator)

        composeRule.setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            MathGeniusTheme {
                AskAiScreen(
                    uiState = state,
                    onModeSelected = viewModel::onModeSelected,
                    onQuestionTextChanged = viewModel::onQuestionTextChanged,
                    onUseSamplePrompt = viewModel::onUseSamplePrompt,
                    onSubmitQuestion = viewModel::onSubmitQuestion,
                    onRequestHint = viewModel::onRequestHint,
                    onCancelRequest = viewModel::onCancelRequest,
                    onEditableExpressionChanged = viewModel::onEditableExpressionChanged,
                    onVerifyConfirmedExpressionLocally = viewModel::onVerifyConfirmedExpressionLocally,
                    onOpenSolutionDetails = {},
                    onOpenOfflineSolver = {},
                    onNavigateBack = {}
                )
            }
        }

        // 1. Tap sample chip and submit word problem
        composeRule.onNodeWithText("Shopkeeper 15% increase").performScrollTo().performClick()
        composeRule.onNodeWithText("Solve Word Problem").performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("230").fetchSemanticsNodes().isNotEmpty()
        }

        // Deterministic answer 230 + green Verified + Computed Locally displayed!
        composeRule.onNodeWithText("230").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Verified").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Computed Locally").performScrollTo().assertIsDisplayed()

        // 2. Request a hint without revealing the answer
        composeRule.onNodeWithText("Give Hint").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Hint Only — Answer Withheld").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Hint Only — Answer Withheld").performScrollTo().assertIsDisplayed()

        // 3. Simulate timeout -> graceful error banner with Retry & Solve Offline Instead
        fakeAi.forceTimeout = true
        viewModel.onModeSelected(AiQuestionMode.NATURAL_QUESTION)
        composeRule.onNodeWithText("Understand Question").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Request Timed Out").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Solve Offline Instead").performScrollTo().assertIsDisplayed()
        assertTrue(viewModel.uiState.value.resultState is AiAssistantResultState.Error)
    }

    @Test
    fun solutionDetailsScreenDisplaysAiEducationalExplanationWithoutOverridingVerifiedAnswer() {
        val sampleSolution = SolutionRecord(
            id = 1L,
            originalQuestion = "3x + 7 = 22",
            normalizedExpression = "3*x+7=22",
            finalAnswer = "x = 5",
            solutionStepsJson = "[]",
            mathematicsCategory = MathCategory.ALGEBRA,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            inputSource = QuestionSource.TYPED,
            createdAt = 1_700_000_000_000L
        )
        val explanation = EducationalExplanationResult(
            requestId = "req_exp",
            requestType = AiExplanationType.EXPLAIN_STEP,
            title = "Why we subtract 7 from both sides",
            explanation = "Subtracting 7 cancels +7 on the left while keeping the equation balanced.",
            keyTakeaway = "Use inverse operations on both sides.",
            followUpHint = "Then divide both sides by 3.",
            workedExample = null,
            verificationDisclaimer = "Educational explanation generated by AI. The numerical answer remains independently verified by Math Genius's offline engine.",
            deterministicAuthorityPreserved = true,
            providerTag = "gemini:gemini-4-hydrogen",
            latencyMs = 220,
            estimatedCostUsd = "0.000800"
        )

        composeRule.setContent {
            MathGeniusTheme {
                SolutionDetailsScreen(
                    uiState = SolutionDetailsUiState(
                        isLoading = false,
                        solution = sampleSolution,
                        verification = VerificationResult(
                            status = VerificationStatus.VERIFIED,
                            method = "Exact Equation Back-Substitution",
                            details = "At x = 5: 22 = 22 ✓"
                        ),
                        steps = listOf(
                            MathStep(
                                stepNumber = 1,
                                title = "Subtract 7",
                                explanation = "Subtract 7 from both sides.",
                                expressionAfter = "3x = 15"
                            )
                        ),
                        aiExplanationState = AiExplanationPanelState.Success(explanation)
                    ),
                    onNavigateBack = {},
                    onToggleBookmark = {},
                    onDelete = {},
                    onNextStep = {},
                    onPreviousStep = {},
                    onRestartSteps = {},
                    onSelectStep = {},
                    onToggleShowAllSteps = {}
                )
            }
        }

        composeRule.onNodeWithText("x = 5").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Verified").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("AI Tutor Explanations").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Why we subtract 7 from both sides").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Key takeaway: Use inverse operations on both sides.").performScrollTo().assertIsDisplayed()
    }

    private class FakeOnlineAiService : OnlineAIService {
        var forceTimeout: Boolean = false

        override suspend fun isAvailable(): Boolean = !forceTimeout
        override suspend fun checkHealth(): OnlineAiResult<AiBackendHealth> = OnlineAiResult.NotConfigured("fake")

        override suspend fun understandQuestion(request: UnderstandQuestionRequest): OnlineAiResult<QuestionUnderstandingResult> {
            if (forceTimeout) return OnlineAiResult.Timeout("The AI backend timed out.")
            return OnlineAiResult.Success(
                QuestionUnderstandingResult(
                    requestId = "req_u",
                    recognizedQuestion = request.question,
                    mathematicalIntent = "percentage",
                    structuredExpression = "20% of 500",
                    variables = emptyList(),
                    givenValues = listOf(AiGivenValue("rate", "20%")),
                    requiredOutput = "100",
                    ambiguities = emptyList(),
                    proposedSolutionStrategy = "Multiply 0.20 by 500.",
                    explanation = "20% equals one fifth.",
                    confidence = 0.95f,
                    requiresHumanConfirmation = false,
                    localVerificationPossible = true,
                    unsupportedReason = null,
                    providerTag = "gemini:gemini-4-hydrogen",
                    latencyMs = 150,
                    estimatedCostUsd = "0.001000"
                )
            )
        }

        override suspend fun interpretWordProblem(request: WordProblemRequest): OnlineAiResult<WordProblemInterpretationResult> {
            if (forceTimeout) return OnlineAiResult.Timeout("The AI backend timed out.")
            return OnlineAiResult.Success(
                WordProblemInterpretationResult(
                    requestId = "req_wp",
                    recognizedQuestion = request.problemText,
                    mathematicalIntent = "percentage_increase",
                    givenValues = listOf(AiGivenValue("original_price", "200"), AiGivenValue("increase", "15%")),
                    unknownVariables = listOf("new_price"),
                    formulatedExpression = "15% increase of 200",
                    stepPlan = listOf("Find 15% of 200", "Add to 200"),
                    explanation = "Add 15% of 200 to the original price.",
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

        override suspend fun explainSolution(request: ExplainSolutionRequest): OnlineAiResult<EducationalExplanationResult> {
            if (forceTimeout) return OnlineAiResult.Timeout("The AI backend timed out.")
            return OnlineAiResult.Success(
                EducationalExplanationResult(
                    requestId = "req_hint",
                    requestType = request.requestType,
                    title = "Start by finding 15% of 200",
                    explanation = "Convert 15% into 0.15 and multiply it by the original price before adding.",
                    keyTakeaway = "Percent increase adds a fraction of the starting value.",
                    followUpHint = "What is 10% of 200 plus half of that?",
                    workedExample = null,
                    verificationDisclaimer = "Educational hint generated by AI only.",
                    deterministicAuthorityPreserved = true,
                    providerTag = "gemini:gemini-4-hydrogen",
                    latencyMs = 120,
                    estimatedCostUsd = "0.000500"
                )
            )
        }

        override suspend fun interpretOcr(request: InterpretOcrRequest): OnlineAiResult<OcrInterpretationResult> =
            OnlineAiResult.NotConfigured("fake")
    }

    private class InMemorySolutionRepo : SolutionRepository {
        private val flow = MutableStateFlow<List<SolutionRecord>>(emptyList())
        override fun observeAllSolutions(): Flow<List<SolutionRecord>> = flow
        override fun observeRecentSolutions(limit: Int): Flow<List<SolutionRecord>> = flow.map { it.take(limit) }
        override fun observeBookmarkedSolutions(): Flow<List<SolutionRecord>> = flow.map { l -> l.filter { it.isBookmarked } }
        override fun observeSolutionById(id: Long): Flow<SolutionRecord?> = flow.map { l -> l.firstOrNull { it.id == id } }
        override suspend fun getSolutionById(id: Long): SolutionRecord? = flow.value.firstOrNull { it.id == id }
        override suspend fun saveSolution(record: SolutionRecord): Long {
            val id = (flow.value.maxOfOrNull { it.id } ?: 0L) + 1L
            flow.value = listOf(record.copy(id = id)) + flow.value
            return id
        }
        override suspend fun deleteSolution(id: Long): Boolean = true
        override suspend fun setBookmarked(id: Long, isBookmarked: Boolean): Boolean = true
    }
}
