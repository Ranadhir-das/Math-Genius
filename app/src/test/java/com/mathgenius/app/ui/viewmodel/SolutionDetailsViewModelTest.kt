package com.mathgenius.app.ui.viewmodel

import com.mathgenius.app.domain.model.SolutionRecord
import com.mathgenius.app.domain.repository.SolutionRepository
import com.mathgenius.math.engine.serialization.MathStepsJsonCodec
import com.mathgenius.math.engine.serialization.StoredSolutionPayload
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.SolvingMode
import com.mathgenius.math.model.VerificationResult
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SolutionDetailsViewModelTest {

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
    fun stepNavigationNextPreviousRestartAndToggleAllStepsWork() = runTest {
        val steps = listOf(
            MathStep(1, "Original equation", "Start", null, "3x + 7 = 22"),
            MathStep(2, "Subtract 7", "Subtract 7 from both sides", "3x + 7 = 22", "3x = 15"),
            MathStep(3, "Divide by 3", "Divide both sides by 3", "3x = 15", "x = 5")
        )
        val encoded = MathStepsJsonCodec.encode(
            StoredSolutionPayload(
                status = SolveStatus.SUCCESS,
                verification = VerificationResult(
                    status = VerificationStatus.VERIFIED,
                    method = "Exact Equation Back-Substitution",
                    checkExpression = "At x = 5: 22 = 22 ✓",
                    details = "Verified"
                ),
                steps = steps
            )
        )
        val record = SolutionRecord(
            id = 42L,
            originalQuestion = "3x+7=22",
            normalizedExpression = "3x+7=22",
            finalAnswer = "x = 5",
            solutionStepsJson = encoded,
            mathematicsCategory = MathCategory.ALGEBRA,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            createdAt = 1_000L,
            isBookmarked = false
        )
        val repo = SingleRecordRepository(record)
        val vm = SolutionDetailsViewModel(solutionId = 42L, solutionRepository = repo)
        val collector = launch(testDispatcher) { vm.uiState.collect() }

        assertEquals(0, vm.uiState.value.currentStepIndex)
        assertFalse(vm.uiState.value.canGoPrevious)
        assertTrue(vm.uiState.value.canGoNext)
        assertEquals(VerificationStatus.VERIFIED, vm.uiState.value.verification?.status)

        vm.onNextStep()
        assertEquals(1, vm.uiState.value.currentStepIndex)
        assertTrue(vm.uiState.value.canGoPrevious)

        vm.onNextStep()
        assertEquals(2, vm.uiState.value.currentStepIndex)
        assertFalse(vm.uiState.value.canGoNext)

        vm.onPreviousStep()
        assertEquals(1, vm.uiState.value.currentStepIndex)

        vm.onToggleShowAllSteps()
        assertTrue(vm.uiState.value.showAllSteps)

        vm.onRestartSteps()
        assertEquals(0, vm.uiState.value.currentStepIndex)
        assertFalse(vm.uiState.value.showAllSteps)

        collector.cancel()
    }

    private class SingleRecordRepository(initial: SolutionRecord) : SolutionRepository {
        private val flow = MutableStateFlow(listOf(initial))
        override fun observeAllSolutions(): Flow<List<SolutionRecord>> = flow
        override fun observeRecentSolutions(limit: Int): Flow<List<SolutionRecord>> = flow
        override fun observeBookmarkedSolutions(): Flow<List<SolutionRecord>> = flow
        override fun observeSolutionById(id: Long): Flow<SolutionRecord?> =
            flow.map { list -> list.firstOrNull { it.id == id } }
        override suspend fun getSolutionById(id: Long): SolutionRecord? = flow.value.firstOrNull { it.id == id }
        override suspend fun saveSolution(record: SolutionRecord): Long = record.id
        override suspend fun deleteSolution(id: Long): Boolean = true
        override suspend fun setBookmarked(id: Long, isBookmarked: Boolean): Boolean = true
    }
}

