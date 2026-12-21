package com.mathgenius.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mathgenius.app.data.network.BackendReachabilityManager
import com.mathgenius.app.data.network.DefaultBackendReachabilityManager
import com.mathgenius.app.di.AppContainer
import com.mathgenius.app.domain.contract.ConnectivityMonitor
import com.mathgenius.app.domain.contract.ConnectivityStatus
import com.mathgenius.app.domain.contract.OfflineQuestionRecognizer
import com.mathgenius.app.domain.contract.OnlineAIService
import com.mathgenius.app.domain.contract.RecognitionImageInput
import com.mathgenius.app.domain.contract.RecognitionOutcome
import com.mathgenius.app.domain.model.AppLanguage
import com.mathgenius.app.domain.model.SolutionRecord
import com.mathgenius.app.domain.model.SolvingModePreference
import com.mathgenius.app.domain.model.ThemePreference
import com.mathgenius.app.domain.model.UserPreferences
import com.mathgenius.app.domain.orchestrator.IntelligentMathOrchestrator
import com.mathgenius.app.domain.repository.AiTutorRepository
import com.mathgenius.app.domain.repository.PreferencesRepository
import com.mathgenius.app.domain.repository.SolutionRepository
import com.mathgenius.app.ui.designsystem.theme.MathGeniusTheme
import com.mathgenius.app.ui.navigation.MathGeniusApp
import com.mathgenius.math.contract.MathematicsSolver
import com.mathgenius.math.engine.OfflineMathematicsSolver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class MathGeniusNavigationAndUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun offlineSolverEndToEndStepsHistoryNavigationAndThemeSwitchingWork() {
        val fakeContainer = InMemoryTestContainer()

        composeRule.setContent {
            val prefs by fakeContainer.preferencesRepository.userPreferences
                .collectAsStateWithLifecycle(initialValue = UserPreferences())
            MathGeniusTheme(themePreference = prefs.themePreference) {
                MathGeniusApp(container = fakeContainer)
            }
        }

        // 1. Verify Home screen identity and primary actions
        composeRule.onNodeWithText("Math Genius").assertIsDisplayed()
        composeRule.onNodeWithText("Your Intelligent Mathematics Companion.").assertIsDisplayed()
        composeRule.onNodeWithText("Scan Question").assertIsDisplayed()
        composeRule.onNodeWithText("Type Question").assertIsDisplayed()

        // 2. Navigate to Scanner (permission fallback offers Gallery + Camera + Typed options) and return
        composeRule.onNodeWithText("Scan Question").performClick()
        composeRule.onNodeWithText("Import Photo from Gallery").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Navigate back").performClick()
        composeRule.onNodeWithText("Welcome back, learner").assertIsDisplayed()

        // 3. Navigate to Algebra Category overview and return
        composeRule.onNodeWithText("Algebra").performClick()
        composeRule.onNodeWithText("Offline Engine Active").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Navigate back").performClick()

        // 4. Navigate to Solver, enter 3x+7=22 via Math Keypad, solve offline!
        composeRule.onNodeWithText("Type Question").performClick()
        composeRule.onNodeWithText("Math Solver").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Three").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Variable x").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Plus").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Seven").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Equals").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Two").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Two").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Solve expression").performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("x = 5").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("x = 5").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Verified").performScrollTo().assertIsDisplayed()

        // 5. Open Step-by-Step Solution Details viewer and navigate steps
        composeRule.onNodeWithText("View Step-by-Step Solution", substring = true)
            .performScrollTo()
            .performClick()

        composeRule.onNodeWithText("Solution Details").assertIsDisplayed()
        composeRule.onNodeWithText("Step 1 of", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Next Step").performScrollTo().performClick()
        composeRule.onNodeWithText("Step 2 of", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Previous").performScrollTo().performClick()
        composeRule.onNodeWithText("Step 1 of", substring = true).performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Navigate back").performClick()

        // 6. Verify saved solution appears in History tab
        composeRule.onAllNodesWithText("History").onFirst().performClick()
        composeRule.onNodeWithText("Solution History").assertIsDisplayed()
        composeRule.onNodeWithText("3x+7=22").assertIsDisplayed()

        // 7. Navigate to Formulas tab
        composeRule.onAllNodesWithText("Formulas").onFirst().performClick()
        composeRule.onNodeWithText("Formula Library").assertIsDisplayed()

        // 8. Return Home -> Open Settings -> Switch Theme to Dark and Light
        composeRule.onAllNodesWithText("Home").onFirst().performClick()
        composeRule.onNodeWithContentDescription("Open Settings").performClick()
        composeRule.onNodeWithText("Settings").assertIsDisplayed()

        composeRule.onNodeWithText("Dark").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ThemePreference.DARK, fakeContainer.currentTheme())

        composeRule.onNodeWithText("Light").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ThemePreference.LIGHT, fakeContainer.currentTheme())
    }

    private class InMemoryTestContainer : AppContainer {
        private val solutionsFlow = MutableStateFlow<List<SolutionRecord>>(emptyList())
        private val prefsFlow = MutableStateFlow(UserPreferences())

        fun currentTheme(): ThemePreference = prefsFlow.value.themePreference

        override val solutionRepository: SolutionRepository = object : SolutionRepository {
            override fun observeAllSolutions(): Flow<List<SolutionRecord>> = solutionsFlow
            override fun observeRecentSolutions(limit: Int): Flow<List<SolutionRecord>> =
                solutionsFlow.map { it.take(limit) }
            override fun observeBookmarkedSolutions(): Flow<List<SolutionRecord>> =
                solutionsFlow.map { list -> list.filter { it.isBookmarked } }
            override fun observeSolutionById(id: Long): Flow<SolutionRecord?> =
                solutionsFlow.map { list -> list.firstOrNull { it.id == id } }
            override suspend fun getSolutionById(id: Long): SolutionRecord? =
                solutionsFlow.value.firstOrNull { it.id == id }
            override suspend fun saveSolution(record: SolutionRecord): Long {
                val id = (solutionsFlow.value.maxOfOrNull { it.id } ?: 0L) + 1L
                solutionsFlow.value = listOf(record.copy(id = id)) + solutionsFlow.value
                return id
            }
            override suspend fun deleteSolution(id: Long): Boolean {
                val before = solutionsFlow.value.size
                solutionsFlow.value = solutionsFlow.value.filterNot { it.id == id }
                return solutionsFlow.value.size < before
            }
            override suspend fun setBookmarked(id: Long, isBookmarked: Boolean): Boolean {
                var found = false
                solutionsFlow.value = solutionsFlow.value.map {
                    if (it.id == id) {
                        found = true
                        it.copy(isBookmarked = isBookmarked)
                    } else {
                        it
                    }
                }
                return found
            }
        }

        override val preferencesRepository: PreferencesRepository = object : PreferencesRepository {
            override val userPreferences: Flow<UserPreferences> = prefsFlow
            override suspend fun setThemePreference(preference: ThemePreference) {
                prefsFlow.value = prefsFlow.value.copy(themePreference = preference)
            }
            override suspend fun setLanguage(language: AppLanguage) {
                prefsFlow.value = prefsFlow.value.copy(language = language)
            }
            override suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
                prefsFlow.value = prefsFlow.value.copy(hapticFeedbackEnabled = enabled)
            }
            override suspend fun setCompactKeypadLayout(enabled: Boolean) {
                prefsFlow.value = prefsFlow.value.copy(compactKeypadLayout = enabled)
            }
            override suspend fun setShowCategoryDescriptions(show: Boolean) {
                prefsFlow.value = prefsFlow.value.copy(showCategoryDescriptions = show)
            }
            override suspend fun setSolvingModePreference(mode: SolvingModePreference) {
                prefsFlow.value = prefsFlow.value.copy(solvingModePreference = mode)
            }
        }

        override val mathematicsSolver: MathematicsSolver = OfflineMathematicsSolver()
        override val offlineQuestionRecognizer: OfflineQuestionRecognizer = object : OfflineQuestionRecognizer {
            override suspend fun isModelReady(): Boolean = true
            override suspend fun recognize(input: RecognitionImageInput): RecognitionOutcome =
                RecognitionOutcome.NoMathDetected("Test stub")
        }
        override val onlineAIService: OnlineAIService? = null
        override val aiTutorRepository: AiTutorRepository by lazy {
            AiTutorRepository(
                onlineAiService = onlineAIService,
                mathematicsSolver = mathematicsSolver,
                solutionRepository = solutionRepository
            )
        }
        override val connectivityMonitor: ConnectivityMonitor = object : ConnectivityMonitor {
            override val connectivityStatus: Flow<ConnectivityStatus> = MutableStateFlow(ConnectivityStatus.OFFLINE)
            override suspend fun currentStatus(): ConnectivityStatus = ConnectivityStatus.OFFLINE
        }
        override val backendReachabilityManager: BackendReachabilityManager by lazy {
            DefaultBackendReachabilityManager(
                connectivityMonitor = connectivityMonitor,
                preferencesRepository = preferencesRepository,
                onlineAiService = onlineAIService,
                effectiveBaseUrlProvider = { it }
            )
        }
        override val intelligentMathOrchestrator: IntelligentMathOrchestrator by lazy {
            IntelligentMathOrchestrator(
                preferencesRepository = preferencesRepository,
                connectivityMonitor = connectivityMonitor,
                reachabilityManager = backendReachabilityManager,
                mathematicsSolver = mathematicsSolver,
                aiTutorRepository = aiTutorRepository,
                solutionRepository = solutionRepository
            )
        }
    }
}
