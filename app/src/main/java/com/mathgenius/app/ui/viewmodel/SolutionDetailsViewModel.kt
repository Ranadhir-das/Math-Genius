package com.mathgenius.app.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mathgenius.app.domain.contract.AiExplanationType
import com.mathgenius.app.domain.contract.EducationalExplanationResult
import com.mathgenius.app.domain.contract.ExplainSolutionRequest
import com.mathgenius.app.domain.contract.OnlineAiResult
import com.mathgenius.app.domain.model.AppAvailabilitySnapshot
import com.mathgenius.app.domain.model.SolutionRecord
import com.mathgenius.app.domain.orchestrator.IntelligentMathOrchestrator
import com.mathgenius.app.domain.repository.AiTutorRepository
import com.mathgenius.app.domain.repository.SolutionRepository
import com.mathgenius.math.engine.serialization.MathStepsJsonCodec
import com.mathgenius.math.geometry.GeometryDiagramData
import com.mathgenius.math.geometry.NumberLineData
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.VerificationResult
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

@Immutable
sealed interface AiExplanationPanelState {
    data object Idle : AiExplanationPanelState
    data class Loading(val requestType: AiExplanationType) : AiExplanationPanelState
    data class Success(val result: EducationalExplanationResult) : AiExplanationPanelState
    data class Error(val message: String) : AiExplanationPanelState
}

@Immutable
data class SolutionDetailsUiState(
    val isLoading: Boolean = true,
    val solution: SolutionRecord? = null,
    val solveStatus: SolveStatus = SolveStatus.SUCCESS,
    val alternateForms: List<String> = emptyList(),
    val verification: VerificationResult? = null,
    val steps: List<MathStep> = emptyList(),
    val geometryDiagram: GeometryDiagramData? = null,
    val numberLine: NumberLineData? = null,
    val givenSummary: List<String> = emptyList(),
    val unknownSummary: String? = null,
    val currentStepIndex: Int = 0,
    val showAllSteps: Boolean = false,
    val aiExplanationState: AiExplanationPanelState = AiExplanationPanelState.Idle,
    val studentAttemptInput: String = "",
    val showMistakeInput: Boolean = false,
    val availability: AppAvailabilitySnapshot = AppAvailabilitySnapshot()
) {
    val activeStep: MathStep?
        get() = steps.getOrNull(currentStepIndex.coerceIn(0, (steps.size - 1).coerceAtLeast(0)))

    val canGoPrevious: Boolean get() = currentStepIndex > 0
    val canGoNext: Boolean get() = currentStepIndex < steps.lastIndex
}

class SolutionDetailsViewModel(
    private val solutionId: Long,
    private val solutionRepository: SolutionRepository,
    private val aiTutorRepository: AiTutorRepository? = null,
    private val orchestrator: IntelligentMathOrchestrator? = null
) : ViewModel() {

    private data class StepNavigationState(
        val currentStepIndex: Int = 0,
        val showAllSteps: Boolean = false,
        val aiExplanationState: AiExplanationPanelState = AiExplanationPanelState.Idle,
        val studentAttemptInput: String = "",
        val showMistakeInput: Boolean = false
    )

    private val navState = MutableStateFlow(StepNavigationState())
    private var aiJob: Job? = null
    private val availabilityFlow = orchestrator?.availability
        ?: flowOf(AppAvailabilitySnapshot())

    val uiState: StateFlow<SolutionDetailsUiState> = combine(
        solutionRepository.observeSolutionById(solutionId),
        navState,
        availabilityFlow
    ) { record, stepNav, availability ->
        if (record == null) {
            SolutionDetailsUiState(isLoading = false, solution = null, availability = availability)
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
                geometryDiagram = decoded.geometryDiagram,
                numberLine = decoded.numberLine,
                givenSummary = decoded.givenSummary,
                unknownSummary = decoded.unknownSummary,
                currentStepIndex = clampedIndex,
                showAllSteps = stepNav.showAllSteps,
                aiExplanationState = stepNav.aiExplanationState,
                studentAttemptInput = stepNav.studentAttemptInput,
                showMistakeInput = stepNav.showMistakeInput,
                availability = availability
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

    fun onToggleMistakeInput() {
        navState.update { it.copy(showMistakeInput = !it.showMistakeInput) }
    }

    fun onStudentAttemptChanged(text: String) {
        navState.update { it.copy(studentAttemptInput = text) }
    }

    fun onRequestAiExplanation(requestType: AiExplanationType) {
        val current = uiState.value
        if (current.aiExplanationState is AiExplanationPanelState.Loading) return
        val record = current.solution ?: return
        val repo = aiTutorRepository
        val activeOrchestrator = orchestrator
        if (repo == null && activeOrchestrator == null) {
            navState.update {
                it.copy(
                    aiExplanationState = AiExplanationPanelState.Error(
                        "Online AI explanations are not configured. Offline step-by-step details remain available above."
                    )
                )
            }
            return
        }

        if (requestType == AiExplanationType.EXPLAIN_MISTAKE && current.studentAttemptInput.isBlank()) {
            navState.update {
                it.copy(
                    showMistakeInput = true,
                    aiExplanationState = AiExplanationPanelState.Error(
                        "Enter what you tried first so AI can pinpoint the mistake."
                    )
                )
            }
            return
        }

        aiJob?.cancel()
        navState.update { it.copy(aiExplanationState = AiExplanationPanelState.Loading(requestType)) }

        aiJob = viewModelScope.launch {
            try {
                val request = ExplainSolutionRequest(
                    question = record.originalQuestion,
                    normalizedExpression = record.normalizedExpression,
                    finalAnswer = record.finalAnswer,
                    verificationStatus = current.verification?.status ?: VerificationStatus.UNABLE_TO_VERIFY,
                    steps = current.steps,
                    requestType = requestType,
                    targetStepNumber = if (requestType == AiExplanationType.EXPLAIN_STEP) {
                        current.activeStep?.stepNumber
                    } else {
                        null
                    },
                    studentAttempt = if (requestType == AiExplanationType.EXPLAIN_MISTAKE) {
                        current.studentAttemptInput.trim()
                    } else {
                        null
                    }
                )
                val res = activeOrchestrator?.requestAiExplanation(request)
                    ?: repo!!.requestExplanation(request)
                val panelState = when (res) {
                    is OnlineAiResult.Success -> AiExplanationPanelState.Success(res.data)
                    is OnlineAiResult.NotConfigured -> AiExplanationPanelState.Error(res.message)
                    is OnlineAiResult.NetworkError -> AiExplanationPanelState.Error(res.message)
                    is OnlineAiResult.Timeout -> AiExplanationPanelState.Error(res.message)
                    is OnlineAiResult.RateLimited -> AiExplanationPanelState.Error(res.message)
                    is OnlineAiResult.ServerError -> AiExplanationPanelState.Error(res.message)
                    is OnlineAiResult.InvalidResponse -> AiExplanationPanelState.Error(res.message)
                    is OnlineAiResult.Cancelled -> AiExplanationPanelState.Idle
                }
                navState.update { it.copy(aiExplanationState = panelState) }
            } catch (_: CancellationException) {
                navState.update { it.copy(aiExplanationState = AiExplanationPanelState.Idle) }
            }
        }
    }

    fun onCancelAiExplanation() {
        aiJob?.cancel()
        aiJob = null
        navState.update { it.copy(aiExplanationState = AiExplanationPanelState.Idle) }
    }

    fun onDismissAiExplanation() {
        navState.update { it.copy(aiExplanationState = AiExplanationPanelState.Idle) }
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
