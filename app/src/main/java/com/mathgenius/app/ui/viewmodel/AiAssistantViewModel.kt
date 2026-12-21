package com.mathgenius.app.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mathgenius.app.domain.contract.AiExplanationType
import com.mathgenius.app.domain.contract.EducationalExplanationResult
import com.mathgenius.app.domain.contract.ExplainSolutionRequest
import com.mathgenius.app.domain.contract.OnlineAiResult
import com.mathgenius.app.domain.model.AppAvailabilitySnapshot
import com.mathgenius.app.domain.orchestrator.AskAiOrchestratedOutcome
import com.mathgenius.app.domain.orchestrator.IntelligentMathOrchestrator
import com.mathgenius.app.domain.repository.AiTutorRepository
import com.mathgenius.app.domain.repository.VerifiedQuestionUnderstanding
import com.mathgenius.app.domain.repository.VerifiedWordProblem
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.VerificationStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AiQuestionMode(val label: String) {
    NATURAL_QUESTION("Natural Question"),
    WORD_PROBLEM("Word Problem")
}

@Immutable
sealed interface AiAssistantResultState {
    data object Idle : AiAssistantResultState
    data class Loading(val statusMessage: String) : AiAssistantResultState
    data class QuestionUnderstood(
        val verified: VerifiedQuestionUnderstanding,
        val editableExpression: String
    ) : AiAssistantResultState
    data class WordProblemInterpreted(
        val verified: VerifiedWordProblem,
        val editableExpression: String
    ) : AiAssistantResultState
    data class SolvedLocallyFallback(
        val solved: SolveOutcome.Solved,
        val savedSolutionId: Long?,
        val fallbackNotice: String
    ) : AiAssistantResultState
    data class UnsupportedOffline(
        val title: String,
        val message: String,
        val canRetryOnline: Boolean
    ) : AiAssistantResultState
    data class HintReady(
        val hint: EducationalExplanationResult
    ) : AiAssistantResultState
    data class Error(
        val title: String,
        val message: String,
        val canRetry: Boolean = true
    ) : AiAssistantResultState
}

@Immutable
data class AiAssistantUiState(
    val mode: AiQuestionMode = AiQuestionMode.NATURAL_QUESTION,
    val questionText: String = "",
    val resultState: AiAssistantResultState = AiAssistantResultState.Idle,
    val availability: AppAvailabilitySnapshot = AppAvailabilitySnapshot()
)

/**
 * Coordinates natural-language math understanding, word-problem formulation, hints,
 * request cancellation, live online/offline availability, and automatic local `:math-core` fallback.
 */
class AiAssistantViewModel(
    private val aiTutorRepository: AiTutorRepository,
    private val orchestrator: IntelligentMathOrchestrator? = null
) : ViewModel() {

    private data class LocalState(
        val mode: AiQuestionMode = AiQuestionMode.NATURAL_QUESTION,
        val questionText: String = "",
        val resultState: AiAssistantResultState = AiAssistantResultState.Idle
    )

    private val localState = MutableStateFlow(LocalState())
    private val availabilityFlow = orchestrator?.availability
        ?: flowOf(AppAvailabilitySnapshot())

    val uiState: StateFlow<AiAssistantUiState> = combine(
        localState,
        availabilityFlow
    ) { local, availability ->
        AiAssistantUiState(
            mode = local.mode,
            questionText = local.questionText,
            resultState = local.resultState,
            availability = availability
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AiAssistantUiState()
    )

    private var activeJob: Job? = null

    fun onModeSelected(mode: AiQuestionMode) {
        localState.update { it.copy(mode = mode) }
    }

    fun onQuestionTextChanged(text: String) {
        localState.update { it.copy(questionText = text) }
    }

    fun onUseSamplePrompt(sample: String, mode: AiQuestionMode) {
        localState.update { it.copy(mode = mode, questionText = sample, resultState = AiAssistantResultState.Idle) }
    }

    fun onCancelRequest() {
        activeJob?.cancel()
        activeJob = null
        localState.update { state ->
            if (state.resultState is AiAssistantResultState.Loading) {
                state.copy(resultState = AiAssistantResultState.Idle)
            } else {
                state
            }
        }
    }

    fun onDismissResult() {
        localState.update { it.copy(resultState = AiAssistantResultState.Idle) }
    }

    fun onSubmitQuestion() {
        val current = localState.value
        if (current.resultState is AiAssistantResultState.Loading) return

        val trimmed = current.questionText.trim()
        if (trimmed.length < 2) {
            localState.update {
                it.copy(
                    resultState = AiAssistantResultState.Error(
                        title = "Enter a Question",
                        message = "Type a math question or word problem before asking AI.",
                        canRetry = false
                    )
                )
            }
            return
        }

        activeJob?.cancel()
        val loadingMsg = when (current.mode) {
            AiQuestionMode.NATURAL_QUESTION -> "Understanding question & verifying locally..."
            AiQuestionMode.WORD_PROBLEM -> "Extracting values, building equation & verifying locally..."
        }
        localState.update { it.copy(resultState = AiAssistantResultState.Loading(loadingMsg)) }

        activeJob = viewModelScope.launch {
            try {
                val activeOrchestrator = orchestrator
                if (activeOrchestrator != null) {
                    val outcome = activeOrchestrator.processAskAiQuestion(
                        questionText = trimmed,
                        isWordProblem = current.mode == AiQuestionMode.WORD_PROBLEM
                    )
                    applyOrchestratedOutcome(outcome)
                } else {
                    submitDirectlyViaRepository(trimmed, current.mode)
                }
            } catch (_: CancellationException) {
                localState.update { state ->
                    if (state.resultState is AiAssistantResultState.Loading) {
                        state.copy(resultState = AiAssistantResultState.Idle)
                    } else {
                        state
                    }
                }
            }
        }
    }

    fun onRequestHint() {
        if (localState.value.resultState is AiAssistantResultState.Loading) return
        val trimmed = localState.value.questionText.trim()
        if (trimmed.length < 2) {
            localState.update {
                it.copy(
                    resultState = AiAssistantResultState.Error(
                        title = "Enter a Question",
                        message = "Type your math problem first so AI can give you a helpful hint.",
                        canRetry = false
                    )
                )
            }
            return
        }

        activeJob?.cancel()
        localState.update {
            it.copy(resultState = AiAssistantResultState.Loading("Preparing a hint without spoiling the answer..."))
        }

        activeJob = viewModelScope.launch {
            try {
                val req = ExplainSolutionRequest(
                    question = trimmed,
                    normalizedExpression = trimmed,
                    finalAnswer = "",
                    verificationStatus = VerificationStatus.UNABLE_TO_VERIFY,
                    steps = emptyList(),
                    requestType = AiExplanationType.GIVE_HINT
                )
                val res = orchestrator?.requestAiExplanation(req)
                    ?: aiTutorRepository.requestExplanation(req)
                when (res) {
                    is OnlineAiResult.Success -> {
                        localState.update { it.copy(resultState = AiAssistantResultState.HintReady(res.data)) }
                    }
                    else -> applyErrorResult(res)
                }
            } catch (_: CancellationException) {
                localState.update { it.copy(resultState = AiAssistantResultState.Idle) }
            }
        }
    }

    fun onEditableExpressionChanged(updated: String) {
        localState.update { state ->
            when (val r = state.resultState) {
                is AiAssistantResultState.QuestionUnderstood -> state.copy(
                    resultState = r.copy(editableExpression = updated)
                )
                is AiAssistantResultState.WordProblemInterpreted -> state.copy(
                    resultState = r.copy(editableExpression = updated)
                )
                else -> state
            }
        }
    }

    fun onVerifyConfirmedExpressionLocally() {
        val current = localState.value
        val expression = when (val r = current.resultState) {
            is AiAssistantResultState.QuestionUnderstood -> r.editableExpression
            is AiAssistantResultState.WordProblemInterpreted -> r.editableExpression
            else -> return
        }
        viewModelScope.launch {
            val localOutcome = orchestrator?.verifyConfirmedExpressionLocally(
                originalQuestion = current.questionText,
                confirmedExpression = expression
            ) ?: aiTutorRepository.verifyConfirmedExpressionLocally(
                originalQuestion = current.questionText,
                confirmedExpression = expression,
                saveToHistory = true
            )
            localState.update { state ->
                when (val r = state.resultState) {
                    is AiAssistantResultState.QuestionUnderstood -> state.copy(
                        resultState = r.copy(
                            verified = r.verified.copy(localVerification = localOutcome)
                        )
                    )
                    is AiAssistantResultState.WordProblemInterpreted -> state.copy(
                        resultState = r.copy(
                            verified = r.verified.copy(localVerification = localOutcome)
                        )
                    )
                    else -> state
                }
            }
        }
    }

    private fun applyOrchestratedOutcome(outcome: AskAiOrchestratedOutcome) {
        val next = when (outcome) {
            is AskAiOrchestratedOutcome.QuestionUnderstood -> AiAssistantResultState.QuestionUnderstood(
                verified = outcome.verified,
                editableExpression = outcome.verified.aiUnderstanding.structuredExpression.orEmpty()
            )
            is AskAiOrchestratedOutcome.WordProblemInterpreted -> AiAssistantResultState.WordProblemInterpreted(
                verified = outcome.verified,
                editableExpression = outcome.verified.aiInterpretation.formulatedExpression.orEmpty()
            )
            is AskAiOrchestratedOutcome.SolvedLocallyFallback -> AiAssistantResultState.SolvedLocallyFallback(
                solved = outcome.solved,
                savedSolutionId = outcome.savedSolutionId,
                fallbackNotice = outcome.fallbackNotice
            )
            is AskAiOrchestratedOutcome.UnsupportedOfflineRequiresOnline -> AiAssistantResultState.UnsupportedOffline(
                title = outcome.title,
                message = outcome.message,
                canRetryOnline = outcome.canRetryOnline
            )
            is AskAiOrchestratedOutcome.OnlineError -> AiAssistantResultState.Error(
                title = outcome.title,
                message = outcome.message,
                canRetry = outcome.canRetry
            )
        }
        localState.update { it.copy(resultState = next) }
    }

    private suspend fun submitDirectlyViaRepository(trimmed: String, mode: AiQuestionMode) {
        when (mode) {
            AiQuestionMode.NATURAL_QUESTION -> {
                when (val res = aiTutorRepository.understandAndVerifyQuestion(trimmed)) {
                    is OnlineAiResult.Success -> {
                        val expr = res.data.aiUnderstanding.structuredExpression.orEmpty()
                        localState.update {
                            it.copy(
                                resultState = AiAssistantResultState.QuestionUnderstood(
                                    verified = res.data,
                                    editableExpression = expr
                                )
                            )
                        }
                    }
                    else -> applyErrorResult(res)
                }
            }
            AiQuestionMode.WORD_PROBLEM -> {
                when (val res = aiTutorRepository.interpretAndVerifyWordProblem(trimmed)) {
                    is OnlineAiResult.Success -> {
                        val expr = res.data.aiInterpretation.formulatedExpression.orEmpty()
                        localState.update {
                            it.copy(
                                resultState = AiAssistantResultState.WordProblemInterpreted(
                                    verified = res.data,
                                    editableExpression = expr
                                )
                            )
                        }
                    }
                    else -> applyErrorResult(res)
                }
            }
        }
    }

    private fun applyErrorResult(result: OnlineAiResult<*>) {
        val errorState = when (result) {
            is OnlineAiResult.NotConfigured -> AiAssistantResultState.Error(
                title = "AI Backend Not Configured",
                message = result.message,
                canRetry = false
            )
            is OnlineAiResult.Timeout -> AiAssistantResultState.Error(
                title = "Request Timed Out",
                message = result.message
            )
            is OnlineAiResult.RateLimited -> AiAssistantResultState.Error(
                title = "Rate Limit Reached",
                message = result.message
            )
            is OnlineAiResult.NetworkError -> AiAssistantResultState.Error(
                title = "Backend Unreachable",
                message = result.message
            )
            is OnlineAiResult.ServerError -> AiAssistantResultState.Error(
                title = "Backend Error (${result.errorCode})",
                message = result.message
            )
            is OnlineAiResult.InvalidResponse -> AiAssistantResultState.Error(
                title = "Unexpected AI Response",
                message = result.message
            )
            is OnlineAiResult.Cancelled -> AiAssistantResultState.Idle
            is OnlineAiResult.Success -> return
        }
        localState.update { it.copy(resultState = errorState) }
    }
}
