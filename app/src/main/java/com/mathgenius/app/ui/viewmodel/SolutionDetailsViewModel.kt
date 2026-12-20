package com.mathgenius.app.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mathgenius.app.domain.model.SolutionRecord
import com.mathgenius.app.domain.repository.SolutionRepository
import com.mathgenius.math.engine.serialization.MathStepsJsonCodec
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.VerificationResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class SolutionDetailsUiState(
    val isLoading: Boolean = true,
    val solution: SolutionRecord? = null,
    val solveStatus: SolveStatus = SolveStatus.SUCCESS,
    val alternateForms: List<String> = emptyList(),
    val verification: VerificationResult? = null,
    val steps: List<MathStep> = emptyList(),
    val currentStepIndex: Int = 0,
    val showAllSteps: Boolean = false
) {
    val activeStep: MathStep?
        get() = steps.getOrNull(currentStepIndex.coerceIn(0, (steps.size - 1).coerceAtLeast(0)))

    val canGoPrevious: Boolean get() = currentStepIndex > 0
    val canGoNext: Boolean get() = currentStepIndex < steps.lastIndex
}

class SolutionDetailsViewModel(
    private val solutionId: Long,
    private val solutionRepository: SolutionRepository
) : ViewModel() {

    private data class StepNavigationState(
        val currentStepIndex: Int = 0,
        val showAllSteps: Boolean = false
    )

    private val navState = MutableStateFlow(StepNavigationState())

    val uiState: StateFlow<SolutionDetailsUiState> = combine(
        solutionRepository.observeSolutionById(solutionId),
        navState
    ) { record, stepNav ->
        if (record == null) {
            SolutionDetailsUiState(isLoading = false, solution = null)
        } else {
            val decoded = MathStepsJsonCodec.decode(record.solutionStepsJson)
            val clampedIndex = if (decoded.steps.isEmpty()) {
                0
            } else {
                stepNav.currentStepIndex.coerceIn(0, decoded.steps.lastIndex)
            }
            SolutionDetailsUiState(
                isLoading = false,
                solution = record,
                solveStatus = decoded.status,
                alternateForms = decoded.alternateForms,
                verification = decoded.verification,
                steps = decoded.steps,
                currentStepIndex = clampedIndex,
                showAllSteps = stepNav.showAllSteps
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SolutionDetailsUiState(isLoading = true)
    )

    fun onNextStep() {
        val lastIdx = uiState.value.steps.lastIndex
        if (lastIdx < 0) return
        navState.update { state ->
            state.copy(currentStepIndex = (state.currentStepIndex + 1).coerceAtMost(lastIdx))
        }
    }

    fun onPreviousStep() {
        navState.update { state ->
            state.copy(currentStepIndex = (state.currentStepIndex - 1).coerceAtLeast(0))
        }
    }

    fun onRestartSteps() {
        navState.update { it.copy(currentStepIndex = 0, showAllSteps = false) }
    }

    fun onSelectStep(index: Int) {
        val lastIdx = uiState.value.steps.lastIndex
        if (lastIdx < 0) return
        navState.update { it.copy(currentStepIndex = index.coerceIn(0, lastIdx)) }
    }

    fun onToggleShowAllSteps() {
        navState.update { it.copy(showAllSteps = !it.showAllSteps) }
    }

    fun onToggleBookmark() {
        val current = uiState.value.solution ?: return
        viewModelScope.launch {
            solutionRepository.setBookmarked(current.id, !current.isBookmarked)
        }
    }

    fun onDelete(onDeleted: () -> Unit) {
        viewModelScope.launch {
            solutionRepository.deleteSolution(solutionId)
            onDeleted()
        }
    }
}
