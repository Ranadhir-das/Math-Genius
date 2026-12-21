package com.mathgenius.app.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mathgenius.app.domain.model.AppAvailabilitySnapshot
import com.mathgenius.app.domain.model.SolutionRecord
import com.mathgenius.app.domain.orchestrator.IntelligentMathOrchestrator
import com.mathgenius.app.domain.orchestrator.OrchestratedSolverOutcome
import com.mathgenius.app.domain.repository.PreferencesRepository
import com.mathgenius.app.domain.repository.SolutionRepository
import com.mathgenius.math.contract.MathematicsSolver
import com.mathgenius.math.engine.serialization.MathStepsJsonCodec
import com.mathgenius.math.engine.serialization.StoredSolutionPayload
import com.mathgenius.math.model.InputValidationResult
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathExpressionBuffer
import com.mathgenius.math.model.MathExpressionInput
import com.mathgenius.math.model.MathInputToken
import com.mathgenius.math.model.MathProblemRequest
import com.mathgenius.math.model.QuestionSource
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolveStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
sealed interface SolverFeedback {
    data object None : SolverFeedback
    data object Solving : SolverFeedback
    data class SolvedResult(
        val outcome: SolveOutcome.Solved,
        val savedSolutionId: Long?,
        val fallbackNotice: String? = null,
        val aiExplanation: String? = null
    ) : SolverFeedback
    data class StructuredError(
        val status: SolveStatus,
        val title: String,
        val message: String,
        val suggestion: String? = null,
        val requiresOnlineAssistance: Boolean = false
    ) : SolverFeedback
}

@Immutable
data class SolverUiState(
    val expressionInput: MathExpressionInput = MathExpressionInput(),
    val selectedCategory: MathCategory? = null,
    val feedback: SolverFeedback = SolverFeedback.None,
    val useSystemKeyboard: Boolean = false,
    val hapticFeedbackEnabled: Boolean = true,
    val compactKeypadLayout: Boolean = false,
    val availability: AppAvailabilitySnapshot = AppAvailabilitySnapshot()
)

/**
 * Coordinates the cursor-aware [MathExpressionInput] model, dispatches solving via
 * [IntelligentMathOrchestrator] (or directly via [MathematicsSolver] when offline/standalone),
 * protects against rapid double-taps, and persists deduplicated solutions into Room.
 */
class SolverViewModel(
    preferencesRepository: PreferencesRepository,
    private val solutionRepository: SolutionRepository,
    private val mathematicsSolver: MathematicsSolver,
    initialCategory: MathCategory? = null,
    initialExpression: String? = null,
    private val orchestrator: IntelligentMathOrchestrator? = null,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    private data class LocalSolverState(
        val expressionInput: MathExpressionInput = MathExpressionInput(),
        val selectedCategory: MathCategory? = null,
        val feedback: SolverFeedback = SolverFeedback.None,
        val useSystemKeyboard: Boolean = false
    )

    private val localState = MutableStateFlow(
        LocalSolverState(
            expressionInput = if (!initialExpression.isNullOrBlank()) {
                MathExpressionInput(
                    rawText = initialExpression,
                    selectionStart = initialExpression.length,
                    selectionEnd = initialExpression.length
                )
            } else {
                MathExpressionInput()
            },
            selectedCategory = initialCategory,
            useSystemKeyboard = !initialExpression.isNullOrBlank() &&
                initialExpression.any { it.isLetter() && it.lowercaseChar() != 'x' }
        )
    )
    private var activeSolveJob: Job? = null

    private val availabilityFlow = orchestrator?.availability
        ?: flowOf(AppAvailabilitySnapshot())

    val uiState: StateFlow<SolverUiState> = combine(
        localState,
        preferencesRepository.userPreferences,
        availabilityFlow
    ) { local, prefs, availability ->
        SolverUiState(
            expressionInput = local.expressionInput,
            selectedCategory = local.selectedCategory,
            feedback = local.feedback,
            useSystemKeyboard = local.useSystemKeyboard,
            hapticFeedbackEnabled = prefs.hapticFeedbackEnabled,
            compactKeypadLayout = prefs.compactKeypadLayout,
            availability = availability
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SolverUiState(selectedCategory = initialCategory)
    )

    fun onTokenClick(token: MathInputToken) {
        localState.update { state ->
            state.copy(
                expressionInput = MathExpressionBuffer.insert(state.expressionInput, token),
                feedback = SolverFeedback.None
            )
        }
    }

    fun onExternalValueChange(text: String, selectionStart: Int, selectionEnd: Int) {
        localState.update { state ->
            val synced = MathExpressionBuffer.syncFromExternalEdit(
                text = text,
                selectionStart = selectionStart,
                selectionEnd = selectionEnd
            )
            val textChanged = synced.rawText != state.expressionInput.rawText
            state.copy(
                expressionInput = synced,
                feedback = if (textChanged) SolverFeedback.None else state.feedback
            )
        }
    }

    fun onBackspace() {
        localState.update { state ->
            state.copy(
                expressionInput = MathExpressionBuffer.backspace(state.expressionInput),
                feedback = SolverFeedback.None
            )
        }
    }

    fun onClear() {
        activeSolveJob?.cancel()
        localState.update { state ->
            state.copy(
                expressionInput = MathExpressionBuffer.clear(),
                feedback = SolverFeedback.None
            )
        }
    }

    fun onMoveCursorLeft() {
        localState.update { state ->
            state.copy(
                expressionInput = MathExpressionBuffer.moveCursorLeft(state.expressionInput)
            )
        }
    }

    fun onMoveCursorRight() {
        localState.update { state ->
            state.copy(
                expressionInput = MathExpressionBuffer.moveCursorRight(state.expressionInput)
            )
        }
    }

    fun onToggleKeyboardMode() {
        localState.update { state ->
            state.copy(useSystemKeyboard = !state.useSystemKeyboard)
        }
    }

    fun onSelectCategory(category: MathCategory?) {
        localState.update { state ->
            state.copy(selectedCategory = category)
        }
    }

    fun onApplyTemplate(expression: String) {
        val trimmed = expression.trim()
        localState.update { state ->
            state.copy(
                expressionInput = MathExpressionInput(
                    rawText = trimmed,
                    selectionStart = trimmed.length,
                    selectionEnd = trimmed.length
                ),
                feedback = SolverFeedback.None,
                useSystemKeyboard = trimmed.any { it.isLetter() && it.lowercaseChar() != 'x' }
            )
        }
    }

    fun onDismissFeedback() {
        localState.update { it.copy(feedback = SolverFeedback.None) }
    }

    fun onSolveClick() {
        val current = localState.value
        if (current.feedback is SolverFeedback.Solving) return

        val validation = MathExpressionBuffer.validateForSubmission(current.expressionInput)
        when (validation) {
            is InputValidationResult.Empty -> {
                localState.update {
                    it.copy(
                        feedback = SolverFeedback.StructuredError(
                            status = SolveStatus.INVALID_INPUT,
                            title = "Empty Expression",
                            message = validation.message
                        )
                    )
                }
                return
            }
            is InputValidationResult.UnbalancedParentheses -> {
                localState.update {
                    it.copy(
                        feedback = SolverFeedback.StructuredError(
                            status = SolveStatus.INVALID_INPUT,
                            title = "Unbalanced Parentheses",
                            message = validation.message,
                            suggestion = "Check that every '(' has a matching ')'."
                        )
                    )
                }
                return
            }
            InputValidationResult.Valid -> Unit
        }

        val rawInput = current.expressionInput.rawText.trim()
        val canonical = current.expressionInput.canonicalExpression
        val hint = current.selectedCategory

        localState.update { it.copy(feedback = SolverFeedback.Solving) }

        activeSolveJob?.cancel()
        activeSolveJob = viewModelScope.launch {
            try {
                val activeOrchestrator = orchestrator
                if (activeOrchestrator != null) {
                    when (
                        val result = activeOrchestrator.solveFromSolver(
                            rawInput = rawInput,
                            canonicalExpression = canonical,
                            categoryHint = hint
                        )
                    ) {
                        is OrchestratedSolverOutcome.SolvedLocally -> {
                            localState.update {
                                it.copy(
                                    feedback = SolverFeedback.SolvedResult(
                                        outcome = result.solved,
                                        savedSolutionId = result.savedSolutionId,
                                        fallbackNotice = result.fallbackNotice
                                    )
                                )
                            }
                        }

                        is OrchestratedSolverOutcome.SolvedHybrid -> {
                            localState.update {
                                it.copy(
                                    feedback = SolverFeedback.SolvedResult(
                                        outcome = result.solved,
                                        savedSolutionId = result.savedSolutionId,
                                        aiExplanation = result.aiExplanation
                                    )
                                )
                            }
                        }

                        is OrchestratedSolverOutcome.UnsupportedOfflineRequiresOnline -> {
                            localState.update {
                                it.copy(
                                    feedback = SolverFeedback.StructuredError(
                                        status = result.status,
                                        title = result.title,
                                        message = result.message,
                                        suggestion = result.suggestion,
                                        requiresOnlineAssistance = true
                                    )
                                )
                            }
                        }

                        is OrchestratedSolverOutcome.LocalFailure -> {
                            localState.update {
                                it.copy(
                                    feedback = SolverFeedback.StructuredError(
                                        status = result.status,
                                        title = result.title,
                                        message = result.message,
                                        suggestion = result.suggestion
                                    )
                                )
                            }
                        }
                    }
                } else {
                    solveDirectlyOffline(rawInput, canonical, hint)
                }
            } catch (_: CancellationException) {
                localState.update { state ->
                    if (state.feedback is SolverFeedback.Solving) {
                        state.copy(feedback = SolverFeedback.None)
                    } else {
                        state
                    }
                }
            }
        }
    }

    private suspend fun solveDirectlyOffline(
        rawInput: String,
        canonical: String,
        hint: MathCategory?
    ) {
        val outcome = withContext(computeDispatcher) {
            mathematicsSolver.solve(
                MathProblemRequest(
                    rawInput = rawInput,
                    normalizedExpression = canonical,
                    categoryHint = hint
                )
            )
        }

        when (outcome) {
            is SolveOutcome.Solved -> {
                val savedId = persistSolution(rawInput = rawInput, outcome = outcome)
                localState.update {
                    it.copy(
                        feedback = SolverFeedback.SolvedResult(
                            outcome = outcome,
                            savedSolutionId = savedId
                        )
                    )
                }
            }

            is SolveOutcome.Failure -> {
                localState.update {
                    it.copy(
                        feedback = SolverFeedback.StructuredError(
                            status = outcome.status,
                            title = outcome.title,
                            message = outcome.reason,
                            suggestion = outcome.suggestion
                        )
                    )
                }
            }

            is SolveOutcome.EngineUnavailable -> {
                localState.update {
                    it.copy(
                        feedback = SolverFeedback.StructuredError(
                            status = SolveStatus.UNSUPPORTED_OPERATION,
                            title = outcome.phaseLabel,
                            message = outcome.message
                        )
                    )
                }
            }
        }
    }

    private suspend fun persistSolution(
        rawInput: String,
        outcome: SolveOutcome.Solved
    ): Long? = withContext(ioDispatcher) {
        try {
            val encodedPayload = MathStepsJsonCodec.encode(
                StoredSolutionPayload.fromSolved(outcome)
            )
            solutionRepository.saveSolution(
                SolutionRecord(
                    originalQuestion = rawInput,
                    normalizedExpression = outcome.normalizedExpression,
                    finalAnswer = outcome.finalAnswer,
                    solutionStepsJson = encodedPayload,
                    mathematicsCategory = outcome.category,
                    solvingMode = outcome.solvingMode,
                    createdAt = System.currentTimeMillis(),
                    isBookmarked = false,
                    inputSource = QuestionSource.TYPED
                )
            )
        } catch (_: Exception) {
            null
        }
    }
}
