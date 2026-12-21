package com.mathgenius.app.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mathgenius.app.domain.contract.AiExplanationType
import com.mathgenius.app.domain.contract.EducationalExplanationResult
import com.mathgenius.app.domain.contract.ExplainSolutionRequest
import com.mathgenius.app.domain.contract.OnlineAiResult
import com.mathgenius.app.domain.repository.AiTutorRepository
import com.mathgenius.app.domain.repository.LocalVerificationOutcome
import com.mathgenius.app.domain.repository.VerifiedQuestionUnderstanding
import com.mathgenius.app.domain.repository.VerifiedWordProblem
import com.mathgenius.math.model.VerificationStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    val resultState: AiAssistantResultState = AiAssistantResultState.Idle
)

/**
 * Coordinates natural-language math understanding, word-problem formulation, hints,
 * request cancellation, and authoritative local `:math-core` verification.
 */
class AiAssistantViewModel(
    private val aiTutorRepository: AiTutorRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AiAssistantUiState())
    val uiState: StateFlow<AiAssistantUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null

    fun onModeSelected(mode: AiQuestionMode) {
        _uiState.update { it.copy(mode = mode) }
    }

    fun onQuestionTextChanged(text: String) {
        _uiState.update { it.copy(questionText = text) }
    }

    fun onUseSamplePrompt(sample: String, mode: AiQuestionMode) {
        _uiState.update { it.copy(mode = mode, questionText = sample, resultState = AiAssistantResultState.Idle) }
    }

    fun onCancelRequest() {
        activeJob?.cancel()
        activeJob = null
        _uiState.update { state ->
            if (state.resultState is AiAssistantResultState.Loading) {
                state.copy(resultState = AiAssistantResultState.Idle)
            } else {
                state
            }
        }
    }

    fun onDismissResult() {
        _uiState.update { it.copy(resultState = AiAssistantResultState.Idle) }
    }

    fun onSubmitQuestion() {
        val current = _uiState.value
        val trimmed = current.questionText.trim()
        if (trimmed.length < 2) {
            _uiState.update {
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
        _uiState.update { it.copy(resultState = AiAssistantResultState.Loading(loadingMsg)) }

        activeJob = viewModelScope.launch {
            try {
                when (current.mode) {
                    AiQuestionMode.NATURAL_QUESTION -> {
                        when (val res = aiTutorRepository.understandAndVerifyQuestion(trimmed)) {
                            is OnlineAiResult.Success -> {
                                val expr = res.data.aiUnderstanding.structuredExpression.orEmpty()
                                _uiState.update {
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
                                _uiState.update {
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
            } catch (_: CancellationException) {
                _uiState.update { state ->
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
        val trimmed = _uiState.value.questionText.trim()
        if (trimmed.length < 2) {
            _uiState.update {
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
        _uiState.update {
            it.copy(resultState = AiAssistantResultState.Loading("Preparing a hint without spoiling the answer..."))
        }

        activeJob = viewModelScope.launch {
            try {
                val res = aiTutorRepository.requestExplanation(
                    ExplainSolutionRequest(
                        question = trimmed,
                        normalizedExpression = trimmed,
                        finalAnswer = "",
                        verificationStatus = VerificationStatus.UNABLE_TO_VERIFY,
                        steps = emptyList(),
                        requestType = AiExplanationType.GIVE_HINT
                    )
                )
                when (res) {
                    is OnlineAiResult.Success -> {
                        _uiState.update { it.copy(resultState = AiAssistantResultState.HintReady(res.data)) }
                    }
                    else -> applyErrorResult(res)
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(resultState = AiAssistantResultState.Idle) }
            }
        }
    }

    fun onEditableExpressionChanged(updated: String) {
        _uiState.update { state ->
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

    /**
     * Runs the user-confirmed or edited expression through `:math-core` locally
     * (never trusting an LLM's arithmetic).
     */
    fun onVerifyConfirmedExpressionLocally() {
        val current = _uiState.value
        val expression = when (val r = current.resultState) {
            is AiAssistantResultState.QuestionUnderstood -> r.editableExpression
            is AiAssistantResultState.WordProblemInterpreted -> r.editableExpression
            else -> return
        }
        viewModelScope.launch {
            val localOutcome = aiTutorRepository.verifyConfirmedExpressionLocally(
                originalQuestion = current.questionText,
                confirmedExpression = expression,
                saveToHistory = true
            )
            _uiState.update { state ->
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
        _uiState.update { it.copy(resultState = errorState) }
    }
}
