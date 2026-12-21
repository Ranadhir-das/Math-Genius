package com.mathgenius.app.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mathgenius.app.domain.contract.ImageQualityReport
import com.mathgenius.app.domain.contract.InterpretOcrRequest
import com.mathgenius.app.domain.contract.NormalizedCropRect
import com.mathgenius.app.domain.contract.OcrInterpretationResult
import com.mathgenius.app.domain.contract.OfflineQuestionRecognizer
import com.mathgenius.app.domain.contract.OnlineAiResult
import com.mathgenius.app.domain.contract.RecognitionImageInput
import com.mathgenius.app.domain.contract.RecognitionOutcome
import com.mathgenius.app.domain.contract.RecognizedQuestion
import com.mathgenius.app.domain.model.AppAvailabilitySnapshot
import com.mathgenius.app.domain.model.SolutionRecord
import com.mathgenius.app.domain.orchestrator.IntelligentMathOrchestrator
import com.mathgenius.app.domain.repository.AiTutorRepository
import com.mathgenius.app.domain.repository.PreferencesRepository
import com.mathgenius.app.domain.repository.SolutionRepository
import com.mathgenius.math.contract.MathematicsSolver
import com.mathgenius.math.engine.serialization.MathStepsJsonCodec
import com.mathgenius.math.engine.serialization.StoredSolutionPayload
import com.mathgenius.math.model.InputValidationResult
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

enum class CameraPermissionState {
    NOT_REQUESTED,
    GRANTED,
    DENIED
}

@Immutable
sealed interface ScannerStage {
    data object Capture : ScannerStage
    data object CropAndAdjust : ScannerStage
    data object Recognizing : ScannerStage
    data object ReviewAndCorrect : ScannerStage
    data class RecognitionError(
        val title: String,
        val message: String,
        val qualityReport: ImageQualityReport? = null
    ) : ScannerStage
}

@Immutable
data class CapturedImageData(
    val jpegBytes: ByteArray,
    val widthPx: Int,
    val heightPx: Int,
    val source: QuestionSource,
    val rotationDegrees: Int = 0,
    val cropRect: NormalizedCropRect = NormalizedCropRect.EQUATION_STRIP
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CapturedImageData) return false
        return jpegBytes.contentEquals(other.jpegBytes) &&
            widthPx == other.widthPx &&
            heightPx == other.heightPx &&
            source == other.source &&
            rotationDegrees == other.rotationDegrees &&
            cropRect == other.cropRect
    }

    override fun hashCode(): Int {
        var result = jpegBytes.contentHashCode()
        result = 31 * result + widthPx
        result = 31 * result + heightPx
        result = 31 * result + source.hashCode()
        result = 31 * result + rotationDegrees
        result = 31 * result + cropRect.hashCode()
        return result
    }
}

@Immutable
sealed interface OcrAiAssistState {
    data object Idle : OcrAiAssistState
    data object Loading : OcrAiAssistState
    data class Proposed(val result: OcrInterpretationResult) : OcrAiAssistState
    data class Error(val message: String) : OcrAiAssistState
}

@Immutable
data class ScannerUiState(
    val stage: ScannerStage = ScannerStage.Capture,
    val permissionState: CameraPermissionState = CameraPermissionState.NOT_REQUESTED,
    val isCameraAvailable: Boolean = true,
    val isFlashEnabled: Boolean = false,
    val hasFlashUnit: Boolean = false,
    val isCapturing: Boolean = false,
    val capturedImage: CapturedImageData? = null,
    val recognizedQuestion: RecognizedQuestion? = null,
    val editableExpression: MathExpressionInput = MathExpressionInput(),
    val useSystemKeyboard: Boolean = false,
    val solveFeedback: SolverFeedback = SolverFeedback.None,
    val ocrAiState: OcrAiAssistState = OcrAiAssistState.Idle,
    val hapticFeedbackEnabled: Boolean = true,
    val captureErrorMessage: String? = null,
    val availability: AppAvailabilitySnapshot = AppAvailabilitySnapshot()
)

/**
 * Coordinates the complete Phase 3 offline scanning workflow:
 * Camera / Gallery → Crop & Rotate → Preprocessing & Offline OCR →
 * User Review & Correction → Phase 2 [MathematicsSolver] → Room History.
 *
 * Never solves silently when OCR confidence is low or ambiguous, and delegates all
 * mathematical solving exclusively to the existing Phase 2 [MathematicsSolver].
 */
class ScannerViewModel(
    preferencesRepository: PreferencesRepository,
    private val recognizer: OfflineQuestionRecognizer,
    private val mathematicsSolver: MathematicsSolver,
    private val solutionRepository: SolutionRepository,
    private val aiTutorRepository: AiTutorRepository? = null,
    private val orchestrator: IntelligentMathOrchestrator? = null,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    private val localState = MutableStateFlow(ScannerUiState())
    private var ocrAiJob: Job? = null
    private var recognizeJob: Job? = null
    private val availabilityFlow = orchestrator?.availability
        ?: flowOf(AppAvailabilitySnapshot())

    val uiState: StateFlow<ScannerUiState> = combine(
        localState,
        preferencesRepository.userPreferences,
        availabilityFlow
    ) { state, prefs, availability ->
        state.copy(
            hapticFeedbackEnabled = prefs.hapticFeedbackEnabled,
            availability = availability
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ScannerUiState()
    )

    fun onPermissionResult(granted: Boolean) {
        localState.update {
            it.copy(
                permissionState = if (granted) {
                    CameraPermissionState.GRANTED
                } else {
                    CameraPermissionState.DENIED
                }
            )
        }
    }

    fun onCameraAvailabilityChanged(available: Boolean, hasFlash: Boolean) {
        localState.update {
            it.copy(
                isCameraAvailable = available,
                hasFlashUnit = hasFlash,
                isFlashEnabled = if (hasFlash) it.isFlashEnabled else false
            )
        }
    }

    fun onToggleFlash() {
        localState.update { state ->
            if (!state.hasFlashUnit) state else state.copy(isFlashEnabled = !state.isFlashEnabled)
        }
    }

    fun onCaptureStarted() {
        localState.update { it.copy(isCapturing = true, captureErrorMessage = null) }
    }

    fun onCaptureError(message: String) {
        localState.update { it.copy(isCapturing = false, captureErrorMessage = message) }
    }

    fun onImageAcquired(
        jpegBytes: ByteArray,
        widthPx: Int,
        heightPx: Int,
        source: QuestionSource,
        defaultFullCrop: Boolean = false
    ) {
        if (jpegBytes.isEmpty()) {
            onCaptureError("Could not read image data. Please try again.")
            return
        }
        val initialCrop = if (defaultFullCrop) NormalizedCropRect.FULL else NormalizedCropRect.EQUATION_STRIP
        localState.update {
            it.copy(
                stage = ScannerStage.CropAndAdjust,
                isCapturing = false,
                captureErrorMessage = null,
                capturedImage = CapturedImageData(
                    jpegBytes = jpegBytes,
                    widthPx = widthPx,
                    heightPx = heightPx,
                    source = source,
                    rotationDegrees = 0,
                    cropRect = initialCrop
                ),
                recognizedQuestion = null,
                editableExpression = MathExpressionInput(),
                solveFeedback = SolverFeedback.None,
                ocrAiState = OcrAiAssistState.Idle
            )
        }
    }

    fun onUpdateCropRect(rect: NormalizedCropRect) {
        localState.update { state ->
            val current = state.capturedImage ?: return@update state
            state.copy(capturedImage = current.copy(cropRect = rect.sanitized()))
        }
    }

    fun onRotateClockwise() {
        localState.update { state ->
            val current = state.capturedImage ?: return@update state
            val nextRot = (current.rotationDegrees + 90) % 360
            state.copy(capturedImage = current.copy(rotationDegrees = nextRot))
        }
    }

    fun onRotateAndReRecognize() {
        onRotateClockwise()
        onRunRecognition()
    }

    fun onReturnToCrop() {
        localState.update { state ->
            if (state.capturedImage == null) {
                state.copy(stage = ScannerStage.Capture)
            } else {
                state.copy(
                    stage = ScannerStage.CropAndAdjust,
                    solveFeedback = SolverFeedback.None
                )
            }
        }
    }

    fun onRetake() {
        recognizeJob?.cancel()
        ocrAiJob?.cancel()
        localState.update {
            it.copy(
                stage = ScannerStage.Capture,
                isCapturing = false,
                capturedImage = null,
                recognizedQuestion = null,
                editableExpression = MathExpressionInput(),
                solveFeedback = SolverFeedback.None,
                ocrAiState = OcrAiAssistState.Idle,
                captureErrorMessage = null
            )
        }
    }

    override fun onCleared() {
        recognizeJob?.cancel()
        ocrAiJob?.cancel()
        localState.update { it.copy(capturedImage = null) }
        super.onCleared()
    }

    fun onRunRecognition() {
        val image = localState.value.capturedImage ?: return
        recognizeJob?.cancel()
        localState.update {
            it.copy(
                stage = ScannerStage.Recognizing,
                solveFeedback = SolverFeedback.None
            )
        }

        recognizeJob = viewModelScope.launch {
            val outcome = withContext(computeDispatcher) {
                recognizer.recognize(
                    RecognitionImageInput(
                        imageBytes = image.jpegBytes,
                        widthPx = image.widthPx,
                        heightPx = image.heightPx,
                        rotationDegrees = image.rotationDegrees,
                        cropRect = image.cropRect
                    )
                )
            }

            when (outcome) {
                is RecognitionOutcome.Recognized -> {
                    val candidate = outcome.question.normalizedCandidate
                    localState.update {
                        it.copy(
                            stage = ScannerStage.ReviewAndCorrect,
                            recognizedQuestion = outcome.question,
                            editableExpression = MathExpressionInput(
                                rawText = candidate,
                                selectionStart = candidate.length,
                                selectionEnd = candidate.length
                            ),
                            solveFeedback = SolverFeedback.None
                        )
                    }
                }

                is RecognitionOutcome.NoMathDetected -> {
                    localState.update {
                        it.copy(
                            stage = ScannerStage.RecognitionError(
                                title = "No Math Detected",
                                message = outcome.reason,
                                qualityReport = outcome.qualityReport
                            )
                        )
                    }
                }

                is RecognitionOutcome.NotAvailable -> {
                    localState.update {
                        it.copy(
                            stage = ScannerStage.RecognitionError(
                                title = "Offline OCR Unavailable",
                                message = outcome.message
                            )
                        )
                    }
                }

                is RecognitionOutcome.Error -> {
                    localState.update {
                        it.copy(
                            stage = ScannerStage.RecognitionError(
                                title = "Recognition Failed",
                                message = outcome.reason
                            )
                        )
                    }
                }
            }
        }
    }

    fun onSelectCandidateLine(lineText: String) {
        val trimmed = lineText.trim()
        localState.update {
            it.copy(
                editableExpression = MathExpressionInput(
                    rawText = trimmed,
                    selectionStart = trimmed.length,
                    selectionEnd = trimmed.length
                ),
                solveFeedback = SolverFeedback.None
            )
        }
    }

    fun onApplySuggestion(suggestedExpression: String) {
        onSelectCandidateLine(suggestedExpression)
    }

    fun onTokenClick(token: MathInputToken) {
        localState.update { state ->
            state.copy(
                editableExpression = MathExpressionBuffer.insert(state.editableExpression, token),
                solveFeedback = SolverFeedback.None
            )
        }
    }

    fun onExpressionValueChange(text: String, selectionStart: Int, selectionEnd: Int) {
        localState.update { state ->
            val synced = MathExpressionBuffer.syncFromExternalEdit(text, selectionStart, selectionEnd)
            val textChanged = synced.rawText != state.editableExpression.rawText
            state.copy(
                editableExpression = synced,
                solveFeedback = if (textChanged) SolverFeedback.None else state.solveFeedback
            )
        }
    }

    fun onBackspace() {
        localState.update { state ->
            state.copy(
                editableExpression = MathExpressionBuffer.backspace(state.editableExpression),
                solveFeedback = SolverFeedback.None
            )
        }
    }

    fun onClearExpression() {
        localState.update { state ->
            state.copy(
                editableExpression = MathExpressionBuffer.clear(),
                solveFeedback = SolverFeedback.None
            )
        }
    }

    fun onMoveCursorLeft() {
        localState.update { state ->
            state.copy(editableExpression = MathExpressionBuffer.moveCursorLeft(state.editableExpression))
        }
    }

    fun onMoveCursorRight() {
        localState.update { state ->
            state.copy(editableExpression = MathExpressionBuffer.moveCursorRight(state.editableExpression))
        }
    }

    fun onToggleKeyboardMode() {
        localState.update { it.copy(useSystemKeyboard = !it.useSystemKeyboard) }
    }

    fun onDismissSolveFeedback() {
        localState.update { it.copy(solveFeedback = SolverFeedback.None) }
    }

    /**
     * Phase 4: Requests text-only AI interpretation of ambiguous OCR output.
     * Privacy rule: sends ONLY recognized text & warning descriptions — NEVER uploads camera images.
     * Safety rule: proposes corrections for explicit user confirmation — NEVER silently overwrites.
     */
    fun onRequestAiOcrInterpretation() {
        val current = localState.value
        if (current.ocrAiState is OcrAiAssistState.Loading) return
        val recognized = current.recognizedQuestion ?: return
        val repo = aiTutorRepository
        val activeOrchestrator = orchestrator
        if (repo == null && activeOrchestrator == null) {
            localState.update {
                it.copy(
                    ocrAiState = OcrAiAssistState.Error(
                        "Online AI backend is not configured. You can edit the expression manually above."
                    )
                )
            }
            return
        }
        val textToInterpret = current.editableExpression.rawText.ifBlank { recognized.extractedText }.trim()
        if (textToInterpret.isEmpty()) return

        ocrAiJob?.cancel()
        localState.update { it.copy(ocrAiState = OcrAiAssistState.Loading) }

        ocrAiJob = viewModelScope.launch {
            try {
                val request = InterpretOcrRequest(
                    recognizedText = textToInterpret,
                    candidateLines = recognized.ocrResult.candidateLines,
                    ocrWarnings = recognized.ocrResult.warnings.map { it.message }
                )
                val res = activeOrchestrator?.requestAiOcrInterpretation(request)
                    ?: repo!!.interpretOcrText(request)
                val next = when (res) {
                    is OnlineAiResult.Success -> OcrAiAssistState.Proposed(res.data)
                    is OnlineAiResult.NotConfigured -> OcrAiAssistState.Error(res.message)
                    is OnlineAiResult.NetworkError -> OcrAiAssistState.Error(res.message)
                    is OnlineAiResult.Timeout -> OcrAiAssistState.Error(res.message)
                    is OnlineAiResult.RateLimited -> OcrAiAssistState.Error(res.message)
                    is OnlineAiResult.ServerError -> OcrAiAssistState.Error(res.message)
                    is OnlineAiResult.InvalidResponse -> OcrAiAssistState.Error(res.message)
                    is OnlineAiResult.Cancelled -> OcrAiAssistState.Idle
                }
                localState.update { it.copy(ocrAiState = next) }
            } catch (_: CancellationException) {
                localState.update { it.copy(ocrAiState = OcrAiAssistState.Idle) }
            }
        }
    }

    fun onCancelAiOcrInterpretation() {
        ocrAiJob?.cancel()
        ocrAiJob = null
        localState.update { it.copy(ocrAiState = OcrAiAssistState.Idle) }
    }

    fun onDismissAiOcrState() {
        localState.update { it.copy(ocrAiState = OcrAiAssistState.Idle) }
    }

    fun onApplyAiProposedExpression(expression: String) {
        val trimmed = expression.trim()
        if (trimmed.isEmpty()) return
        localState.update { state ->
            state.copy(
                editableExpression = MathExpressionBuffer.syncFromExternalEdit(
                    text = trimmed,
                    selectionStart = trimmed.length,
                    selectionEnd = trimmed.length
                ),
                solveFeedback = SolverFeedback.None,
                ocrAiState = OcrAiAssistState.Idle
            )
        }
    }

    /**
     * Sends the user-reviewed expression into the EXISTING Phase 2 [MathematicsSolver]
     * and saves successful solutions to Room tagged with [QuestionSource.CAMERA_SCAN]
     * or [QuestionSource.GALLERY_IMPORT].
     */
    fun onConfirmAndSolve() {
        val current = localState.value
        val validation = MathExpressionBuffer.validateForSubmission(current.editableExpression)
        when (validation) {
            is InputValidationResult.Empty -> {
                localState.update {
                    it.copy(
                        solveFeedback = SolverFeedback.StructuredError(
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
                        solveFeedback = SolverFeedback.StructuredError(
                            status = SolveStatus.INVALID_INPUT,
                            title = "Unbalanced Parentheses",
                            message = validation.message,
                            suggestion = "Fix missing or extra parentheses in the editor above."
                        )
                    )
                }
                return
            }
            InputValidationResult.Valid -> Unit
        }

        val rawInput = current.editableExpression.rawText.trim()
        val canonical = current.editableExpression.canonicalExpression
        val source = current.capturedImage?.source ?: QuestionSource.CAMERA_SCAN

        localState.update { it.copy(solveFeedback = SolverFeedback.Solving) }

        viewModelScope.launch {
            val outcome = withContext(computeDispatcher) {
                mathematicsSolver.solve(
                    MathProblemRequest(
                        rawInput = rawInput,
                        normalizedExpression = canonical
                    )
                )
            }

            when (outcome) {
                is SolveOutcome.Solved -> {
                    val savedId = withContext(ioDispatcher) {
                        try {
                            val encoded = MathStepsJsonCodec.encode(
                                StoredSolutionPayload.fromSolved(outcome)
                            )
                            solutionRepository.saveSolution(
                                SolutionRecord(
                                    originalQuestion = rawInput,
                                    normalizedExpression = outcome.normalizedExpression,
                                    finalAnswer = outcome.finalAnswer,
                                    solutionStepsJson = encoded,
                                    mathematicsCategory = outcome.category,
                                    solvingMode = outcome.solvingMode,
                                    createdAt = System.currentTimeMillis(),
                                    isBookmarked = false,
                                    inputSource = source
                                )
                            )
                        } catch (_: Exception) {
                            null
                        }
                    }
                    localState.update {
                        it.copy(
                            solveFeedback = SolverFeedback.SolvedResult(
                                outcome = outcome,
                                savedSolutionId = savedId
                            )
                        )
                    }
                }

                is SolveOutcome.Failure -> {
                    localState.update {
                        it.copy(
                            solveFeedback = SolverFeedback.StructuredError(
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
                            solveFeedback = SolverFeedback.StructuredError(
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
}
