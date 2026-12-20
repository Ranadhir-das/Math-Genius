package com.mathgenius.app.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mathgenius.app.domain.model.SolutionRecord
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
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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
        val savedSolutionId: Long?
    ) : SolverFeedback
    data class StructuredError(
        val status: SolveStatus,
        val title: String,
        val message: String,
        val suggestion: String? = null
    ) : SolverFeedback
}

@Immutable
data class SolverUiState(
    val expressionInput: MathExpressionInput = MathExpressionInput(),
    val selectedCategory: MathCategory? = null,
    val feedback: SolverFeedback = SolverFeedback.None,
    val useSystemKeyboard: Boolean = false,
    val hapticFeedbackEnabled: Boolean = true,
    val compactKeypadLayout: Boolean = false
)

/**
 * Coordinates the cursor-aware [MathExpressionInput] model, dispatches offline solving
 * off the main thread on [computeDispatcher], and persists successful solutions into
 * Room via [solutionRepository].
 */
class SolverViewModel(
    preferencesRepository: PreferencesRepository,
    private val solutionRepository: SolutionRepository,
    private val mathematicsSolver: MathematicsSolver,
    initialCategory: MathCategory? = null,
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
        LocalSolverState(selectedCategory = initialCategory)
    )

    val uiState: StateFlow<SolverUiState> = combine(
        localState,
        preferencesRepository.userPreferences
    ) { local, prefs ->
        SolverUiState(
            expressionInput = local.expressionInput,
            selectedCategory = local.selectedCategory,
            feedback = local.feedback,
            useSystemKeyboard = local.useSystemKeyboard,
            hapticFeedbackEnabled = prefs.hapticFeedbackEnabled,
            compactKeypadLayout = prefs.compactKeypadLayout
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

    fun onDismissFeedback() {
        localState.update { it.copy(feedback = SolverFeedback.None) }
    }

    fun onSolveClick() {
        val current = localState.value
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

        viewModelScope.launch {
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
    }

    private suspend fun persistSolution(
        rawInput: String,
        outcome: SolveOutcome.Solved
    ): Long? = withContext(ioDispatcher) {
        try {
            val encodedPayload = MathStepsJsonCodec.encode(
                StoredSolutionPayload(
                    status = outcome.status,
                    alternateForms = outcome.alternateForms,
                    verification = outcome.verification,
                    steps = outcome.steps
                )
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
