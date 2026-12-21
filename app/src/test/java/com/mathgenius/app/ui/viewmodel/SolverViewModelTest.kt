package com.mathgenius.app.ui.viewmodel

import com.mathgenius.app.domain.model.AppLanguage
import com.mathgenius.app.domain.model.SolutionRecord
import com.mathgenius.app.domain.model.ThemePreference
import com.mathgenius.app.domain.model.UserPreferences
import com.mathgenius.app.domain.repository.PreferencesRepository
import com.mathgenius.app.domain.repository.SolutionRepository
import com.mathgenius.math.engine.OfflineMathematicsSolver
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathInputToken
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.VerificationStatus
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
class SolverViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun solveOnBlankAndUnbalancedInputReturnsStructuredInvalidError() = runTest {
        val repo = InMemorySolutionRepository()
        val viewModel = SolverViewModel(
            preferencesRepository = FakePreferencesRepository(),
            solutionRepository = repo,
            mathematicsSolver = OfflineMathematicsSolver(),
            computeDispatcher = testDispatcher,
            ioDispatcher = testDispatcher
        )
        val collector = launch(testDispatcher) { viewModel.uiState.collect() }

        viewModel.onSolveClick()
        val emptyFeedback = viewModel.uiState.value.feedback
        assertTrue(emptyFeedback is SolverFeedback.StructuredError)
        assertEquals(SolveStatus.INVALID_INPUT, (emptyFeedback as SolverFeedback.StructuredError).status)

        viewModel.onTokenClick(MathInputToken.SQUARE_ROOT)
        viewModel.onTokenClick(MathInputToken.DIGIT_9)
        viewModel.onSolveClick()
        val unbalanced = viewModel.uiState.value.feedback
        assertTrue(unbalanced is SolverFeedback.StructuredError)
        assertEquals(SolveStatus.INVALID_INPUT, (unbalanced as SolverFeedback.StructuredError).status)

        // Invalid inputs are never saved to history
        assertTrue(repo.items.value.isEmpty())
        collector.cancel()
    }

    @Test
    fun solveOnValidExpressionComputesVerifiedAnswerAndSavesToRepository() = runTest {
        val repo = InMemorySolutionRepository()
        val viewModel = SolverViewModel(
            preferencesRepository = FakePreferencesRepository(),
            solutionRepository = repo,
            mathematicsSolver = OfflineMathematicsSolver(),
            initialCategory = MathCategory.ARITHMETIC,
            computeDispatcher = testDispatcher,
            ioDispatcher = testDispatcher
        )
        val collector = launch(testDispatcher) { viewModel.uiState.collect() }

        // Enter √(16)+2^3 = 4 + 8 = 12
        viewModel.onTokenClick(MathInputToken.SQUARE_ROOT)
        viewModel.onTokenClick(MathInputToken.DIGIT_1)
        viewModel.onTokenClick(MathInputToken.DIGIT_6)
        viewModel.onTokenClick(MathInputToken.RIGHT_PAREN)
        viewModel.onTokenClick(MathInputToken.ADD)
        viewModel.onTokenClick(MathInputToken.DIGIT_2)
        viewModel.onTokenClick(MathInputToken.POWER)
        viewModel.onTokenClick(MathInputToken.DIGIT_3)
        viewModel.onSolveClick()

        val feedback = viewModel.uiState.value.feedback
        assertTrue("Expected SolvedResult, got $feedback", feedback is SolverFeedback.SolvedResult)
        val solved = feedback as SolverFeedback.SolvedResult
        assertEquals("12", solved.outcome.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, solved.outcome.verification.status)
        assertNotNull(solved.savedSolutionId)
        assertEquals(1, repo.items.value.size)
        assertEquals("12", repo.items.value.first().finalAnswer)

        viewModel.onClear()
        assertTrue(viewModel.uiState.value.expressionInput.isEmpty)
        assertEquals(SolverFeedback.None, viewModel.uiState.value.feedback)

        collector.cancel()
    }

    @Test
    fun solveOnEquationAndUnsupportedInputHandlesBothCleanly() = runTest {
        val repo = InMemorySolutionRepository()
        val viewModel = SolverViewModel(
            preferencesRepository = FakePreferencesRepository(),
            solutionRepository = repo,
            mathematicsSolver = OfflineMathematicsSolver(),
            computeDispatcher = testDispatcher,
            ioDispatcher = testDispatcher
        )
        val collector = launch(testDispatcher) { viewModel.uiState.collect() }

        viewModel.onExternalValueChange("3x+7=22", 7, 7)
        viewModel.onSolveClick()
        val solved = viewModel.uiState.value.feedback as SolverFeedback.SolvedResult
        assertEquals("x = 5", solved.outcome.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, solved.outcome.verification.status)

        viewModel.onExternalValueChange("d/dx(x^3)", 9, 9)
        viewModel.onSolveClick()
        val calcSolved = viewModel.uiState.value.feedback as SolverFeedback.SolvedResult
        assertEquals("3x^2", calcSolved.outcome.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, calcSolved.outcome.verification.status)

        viewModel.onExternalValueChange("integrate(e^(x^2))", 18, 18)
        viewModel.onSolveClick()
        val unsupported = viewModel.uiState.value.feedback as SolverFeedback.StructuredError
        assertEquals(SolveStatus.UNSUPPORTED_OPERATION, unsupported.status)

        collector.cancel()
    }

    private class InMemorySolutionRepository : SolutionRepository {
        val items = MutableStateFlow<List<SolutionRecord>>(emptyList())
        override fun observeAllSolutions(): Flow<List<SolutionRecord>> = items
        override fun observeRecentSolutions(limit: Int): Flow<List<SolutionRecord>> = items.map { it.take(limit) }
        override fun observeBookmarkedSolutions(): Flow<List<SolutionRecord>> =
            items.map { l -> l.filter { it.isBookmarked } }
        override fun observeSolutionById(id: Long): Flow<SolutionRecord?> =
            items.map { l -> l.firstOrNull { it.id == id } }
        override suspend fun getSolutionById(id: Long): SolutionRecord? = items.value.firstOrNull { it.id == id }
        override suspend fun saveSolution(record: SolutionRecord): Long {
            val id = (items.value.maxOfOrNull { it.id } ?: 0L) + 1L
            items.value = listOf(record.copy(id = id)) + items.value
            return id
        }
        override suspend fun deleteSolution(id: Long): Boolean {
            val before = items.value.size
            items.value = items.value.filterNot { it.id == id }
            return items.value.size < before
        }
        override suspend fun setBookmarked(id: Long, isBookmarked: Boolean): Boolean {
            items.value = items.value.map { if (it.id == id) it.copy(isBookmarked = isBookmarked) else it }
            return true
        }
    }

    private class FakePreferencesRepository : PreferencesRepository {
        private val state = MutableStateFlow(UserPreferences())
        override val userPreferences: Flow<UserPreferences> = state
        override suspend fun setThemePreference(preference: ThemePreference) {
            state.value = state.value.copy(themePreference = preference)
        }
        override suspend fun setLanguage(language: AppLanguage) {
            state.value = state.value.copy(language = language)
        }
        override suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
            state.value = state.value.copy(hapticFeedbackEnabled = enabled)
        }
        override suspend fun setCompactKeypadLayout(enabled: Boolean) {
            state.value = state.value.copy(compactKeypadLayout = enabled)
        }
        override suspend fun setShowCategoryDescriptions(show: Boolean) {
            state.value = state.value.copy(showCategoryDescriptions = show)
        }
    }
}
