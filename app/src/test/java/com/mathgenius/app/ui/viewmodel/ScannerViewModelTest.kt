package com.mathgenius.app.ui.viewmodel

import com.mathgenius.app.domain.contract.NormalizedCropRect
import com.mathgenius.app.domain.contract.OfflineQuestionRecognizer
import com.mathgenius.app.domain.contract.RecognitionImageInput
import com.mathgenius.app.domain.contract.RecognitionOutcome
import com.mathgenius.app.domain.contract.RecognizedQuestion
import com.mathgenius.app.domain.model.AppLanguage
import com.mathgenius.app.domain.model.SolutionRecord
import com.mathgenius.app.domain.model.ThemePreference
import com.mathgenius.app.domain.model.UserPreferences
import com.mathgenius.app.domain.repository.PreferencesRepository
import com.mathgenius.app.domain.repository.SolutionRepository
import com.mathgenius.math.engine.OfflineMathematicsSolver
import com.mathgenius.math.model.QuestionSource
import com.mathgenius.math.model.VerificationStatus
import com.mathgenius.math.ocr.MathOcrPostProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScannerViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val postProcessor = MathOcrPostProcessor()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun permissionDeniedGalleryImportCorrectionAndPhase2SolvingSaveSourceCorrectly() = runTest {
        val repo = InMemorySolutionRepo()
        val recognizer = StubRecognizer {
            // Simulate an ambiguous OCR reading ("3x + 7 = 22" with 'l' misread -> "3x + 7 = 22" after edit)
            val ocr = postProcessor.normalizePlainText("3x + 7 = 22")
            RecognitionOutcome.Recognized(
                RecognizedQuestion(
                    extractedText = "3x + 7 = 22",
                    normalizedCandidate = ocr.reconstructedExpression,
                    confidence = 0.89f,
                    ocrResult = ocr,
                    processingTimeMs = 45L
                )
            )
        }
        val vm = ScannerViewModel(
            preferencesRepository = FakePrefsRepo(),
            recognizer = recognizer,
            mathematicsSolver = OfflineMathematicsSolver(),
            solutionRepository = repo,
            computeDispatcher = testDispatcher,
            ioDispatcher = testDispatcher
        )
        val job = launch(testDispatcher) { vm.uiState.collect() }

        // 1. Permission denied state
        vm.onPermissionResult(false)
        assertEquals(CameraPermissionState.DENIED, vm.uiState.value.permissionState)
        assertEquals(ScannerStage.Capture, vm.uiState.value.stage)

        // 2. Gallery import works even when camera permission is denied
        vm.onImageAcquired(
            jpegBytes = byteArrayOf(1, 2, 3, 4),
            widthPx = 640,
            heightPx = 360,
            source = QuestionSource.GALLERY_IMPORT,
            defaultFullCrop = true
        )
        assertEquals(ScannerStage.CropAndAdjust, vm.uiState.value.stage)
        assertEquals(NormalizedCropRect.FULL, vm.uiState.value.capturedImage?.cropRect)

        // 3. Rotate and recognize
        vm.onRotateClockwise()
        assertEquals(90, vm.uiState.value.capturedImage?.rotationDegrees)
        vm.onRunRecognition()
        assertEquals(ScannerStage.ReviewAndCorrect, vm.uiState.value.stage)
        assertEquals("3x + 7 = 22", vm.uiState.value.editableExpression.rawText)

        // 4. Confirm and solve via existing Phase 2 engine -> persisted with GALLERY_IMPORT source
        vm.onConfirmAndSolve()
        val solved = vm.uiState.value.solveFeedback as SolverFeedback.SolvedResult
        assertEquals("x = 5", solved.outcome.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, solved.outcome.verification.status)
        assertNotNull(solved.savedSolutionId)
        assertEquals(1, repo.records.value.size)
        assertEquals(QuestionSource.GALLERY_IMPORT, repo.records.value.first().inputSource)

        job.cancel()
    }

    @Test
    fun ambiguousOcrRequiresCorrectionAndDoesNotSilentlySolve() = runTest {
        val repo = InMemorySolutionRepo()
        val recognizer = StubRecognizer {
            val ocr = postProcessor.normalizePlainText("l2 + 8")
            RecognitionOutcome.Recognized(
                RecognizedQuestion(
                    extractedText = "l2 + 8",
                    normalizedCandidate = ocr.reconstructedExpression,
                    confidence = 0.68f,
                    ocrResult = ocr,
                    processingTimeMs = 30L
                )
            )
        }
        val vm = ScannerViewModel(
            preferencesRepository = FakePrefsRepo(),
            recognizer = recognizer,
            mathematicsSolver = OfflineMathematicsSolver(),
            solutionRepository = repo,
            computeDispatcher = testDispatcher,
            ioDispatcher = testDispatcher
        )
        val job = launch(testDispatcher) { vm.uiState.collect() }

        vm.onImageAcquired(byteArrayOf(5, 6), 300, 150, QuestionSource.CAMERA_SCAN)
        vm.onRunRecognition()

        // Stays on ReviewAndCorrect; never auto-solves or saves to Room
        assertEquals(ScannerStage.ReviewAndCorrect, vm.uiState.value.stage)
        assertEquals(SolverFeedback.None, vm.uiState.value.solveFeedback)
        assertTrue(vm.uiState.value.recognizedQuestion!!.ocrResult.requiresUserReview)
        assertTrue(repo.records.value.isEmpty())

        // User applies ambiguity suggestion ("12 + 8") and confirms solve
        val suggestion = vm.uiState.value.recognizedQuestion!!.ocrResult.warnings
            .firstNotNullOf { it.suggestedReplacement }
        assertEquals("12 + 8", suggestion)
        vm.onApplySuggestion(suggestion)
        vm.onConfirmAndSolve()

        val solved = vm.uiState.value.solveFeedback as SolverFeedback.SolvedResult
        assertEquals("20", solved.outcome.finalAnswer)
        assertEquals(QuestionSource.CAMERA_SCAN, repo.records.value.first().inputSource)

        job.cancel()
    }

    @Test
    fun unreadableImageTransitionsToRecognitionErrorSafely() = runTest {
        val repo = InMemorySolutionRepo()
        val recognizer = StubRecognizer {
            RecognitionOutcome.NoMathDetected("Image is blank or too low contrast.")
        }
        val vm = ScannerViewModel(
            preferencesRepository = FakePrefsRepo(),
            recognizer = recognizer,
            mathematicsSolver = OfflineMathematicsSolver(),
            solutionRepository = repo,
            computeDispatcher = testDispatcher,
            ioDispatcher = testDispatcher
        )
        val job = launch(testDispatcher) { vm.uiState.collect() }

        vm.onImageAcquired(byteArrayOf(9, 9), 200, 100, QuestionSource.CAMERA_SCAN)
        vm.onRunRecognition()

        assertTrue(vm.uiState.value.stage is ScannerStage.RecognitionError)
        assertTrue(repo.records.value.isEmpty())
        job.cancel()
    }

    private class StubRecognizer(
        private val block: suspend (RecognitionImageInput) -> RecognitionOutcome
    ) : OfflineQuestionRecognizer {
        override suspend fun isModelReady(): Boolean = true
        override suspend fun recognize(input: RecognitionImageInput): RecognitionOutcome = block(input)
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

    private class FakePrefsRepo : PreferencesRepository {
        private val state = MutableStateFlow(UserPreferences())
        override val userPreferences: Flow<UserPreferences> = state
        override suspend fun setThemePreference(preference: ThemePreference) {}
        override suspend fun setLanguage(language: AppLanguage) {}
        override suspend fun setHapticFeedbackEnabled(enabled: Boolean) {}
        override suspend fun setCompactKeypadLayout(enabled: Boolean) {}
        override suspend fun setShowCategoryDescriptions(show: Boolean) {}
    }
}
