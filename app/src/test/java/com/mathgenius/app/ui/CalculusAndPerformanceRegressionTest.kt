package com.mathgenius.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mathgenius.app.data.local.AppDatabase
import com.mathgenius.app.data.ocr.ImagePreprocessor
import com.mathgenius.app.data.ocr.MlKitOfflineQuestionRecognizer
import com.mathgenius.app.data.repository.LocalSolutionRepository
import com.mathgenius.app.domain.model.SolutionRecord
import com.mathgenius.app.ui.designsystem.theme.MathGeniusTheme
import com.mathgenius.app.ui.screens.formulas.FormulaLibraryScreen
import com.mathgenius.app.ui.viewmodel.HistoryViewModel
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.SolvingMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class CalculusAndPerformanceRegressionTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun formulaLibraryShowsActiveCalculusFilterAndLaunchesCalculusExample() {
        var selectedCategory: MathCategory? = null
        var selectedSample: String? = null

        composeRule.setContent {
            MathGeniusTheme {
                FormulaLibraryScreen(
                    onCategoryClick = { selectedCategory = it },
                    onTryFormulaInSolver = { cat, sample ->
                        selectedCategory = cat
                        selectedSample = sample
                    }
                )
            }
        }

        composeRule.onAllNodesWithText("Calculus").onFirst().performClick()
        composeRule.onNodeWithText("Power Rule (Differentiation)").assertIsDisplayed()
        composeRule.onNodeWithText("Power Rule (Differentiation)").performClick()

        assertEquals(MathCategory.CALCULUS, selectedCategory)
        assertEquals("d/dx(5x^2 + 3x - 7)", selectedSample)
    }

    @Test
    fun historyViewModelPaginatesLargeSolutionHistoryViaRoomLimit() = runTest {
        val repo = LocalSolutionRepository(db.solutionDao())
        // Seed 75 solutions to simulate a large student history
        for (i in 1..75) {
            repo.saveSolution(
                SolutionRecord(
                    originalQuestion = "d/dx(x^$i)",
                    normalizedExpression = "d/dx(x^$i)",
                    finalAnswer = "${i}x^${i - 1}",
                    solutionStepsJson = """{"steps":[]}""",
                    mathematicsCategory = MathCategory.CALCULUS,
                    solvingMode = SolvingMode.OFFLINE_ENGINE,
                    createdAt = 1_700_000_000_000L + i * 1_000L,
                    isBookmarked = i % 5 == 0
                )
            )
        }

        val viewModel = HistoryViewModel(repo)
        val collector = launch(testDispatcher) { viewModel.uiState.collect {} }

        val firstPage = viewModel.uiState.first { !it.isLoading && it.solutions.isNotEmpty() }
        assertEquals(75, firstPage.totalCount)
        assertEquals(15, firstPage.bookmarkedCount)
        assertEquals(HistoryViewModel.PAGE_SIZE, firstPage.solutions.size)
        assertTrue(firstPage.hasMore)

        // Load second page (30 -> 60)
        viewModel.onLoadMore()
        val secondPage = viewModel.uiState.first { it.solutions.size == HistoryViewModel.PAGE_SIZE * 2 }
        assertEquals(60, secondPage.solutions.size)
        assertTrue(secondPage.hasMore)

        // Load third page (60 -> 75, no more rows)
        viewModel.onLoadMore()
        val finalPage = viewModel.uiState.first { it.solutions.size == 75 }
        assertEquals(75, finalPage.solutions.size)
        assertFalse(finalPage.hasMore)

        collector.cancel()
    }

    @Test
    fun lowRamOcrPreprocessingAndRecognizerResourceReleaseRunRepeatedlyWithoutFailure() {
        val recognizer = MlKitOfflineQuestionRecognizer()
        // Calling releaseResources() before initialization and repeatedly must be safe & idempotent
        recognizer.releaseResources()
        recognizer.releaseResources()

        val w = 800
        val h = 500
        val pixels = IntArray(w * h) { Color.rgb(235, 235, 230) }
        val ink = Color.rgb(30, 30, 35)
        for (y in 248 until 252) {
            val row = y * w
            for (x in 180 until 620) pixels[row + x] = ink
        }
        val startMs = System.currentTimeMillis()
        repeat(5) {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.setPixels(pixels, 0, w, 0, 0, w, h)
            try {
                val result = ImagePreprocessor.preprocessForOcr(bmp)
                try {
                    assertEquals(w, result.enhancedBitmap.width)
                    assertEquals(h, result.enhancedBitmap.height)
                    assertTrue(
                        "Expected fraction bar detection on compact ByteArray pipeline",
                        result.horizontalBars.isNotEmpty()
                    )
                } finally {
                    result.enhancedBitmap.recycle()
                }
            } finally {
                bmp.recycle()
            }
        }
        val elapsedMs = System.currentTimeMillis() - startMs
        assertTrue("5 repeated 800x500 OCR preprocess cycles took ${elapsedMs}ms", elapsedMs < 5000L)
    }
}
