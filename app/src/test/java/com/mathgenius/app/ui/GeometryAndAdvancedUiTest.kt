package com.mathgenius.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.mathgenius.app.data.network.DefaultBackendReachabilityManager
import com.mathgenius.app.domain.contract.ConnectivityMonitor
import com.mathgenius.app.domain.contract.ConnectivityStatus
import com.mathgenius.app.domain.model.AppLanguage
import com.mathgenius.app.domain.model.SolutionRecord
import com.mathgenius.app.domain.model.SolvingModePreference
import com.mathgenius.app.domain.model.ThemePreference
import com.mathgenius.app.domain.model.UserPreferences
import com.mathgenius.app.domain.orchestrator.IntelligentMathOrchestrator
import com.mathgenius.app.domain.orchestrator.OrchestratedSolverOutcome
import com.mathgenius.app.domain.repository.AiTutorRepository
import com.mathgenius.app.domain.repository.PreferencesRepository
import com.mathgenius.app.domain.repository.SolutionRepository
import com.mathgenius.app.ui.designsystem.components.InteractiveGeometryDiagramCard
import com.mathgenius.app.ui.designsystem.components.NumberLineCard
import com.mathgenius.app.ui.designsystem.theme.MathGeniusTheme
import com.mathgenius.app.ui.screens.formulas.FormulaLibraryScreen
import com.mathgenius.math.engine.OfflineMathematicsSolver
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathProblemRequest
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.VerificationStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class GeometryAndAdvancedUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun interactiveGeometryDiagramAndNumberLineRenderCleanlyFromSolvedOutcomes() {
        val solver = OfflineMathematicsSolver()
        val geoSolved = runBlocking { solver.solve(MathProblemRequest("pythagoras a=3, b=4")) as SolveOutcome.Solved }
        val ineqSolved = runBlocking { solver.solve(MathProblemRequest("-3x + 5 <= 14")) as SolveOutcome.Solved }

        val diagram = requireNotNull(geoSolved.geometryDiagram)
        val numberLine = requireNotNull(ineqSolved.numberLine)

        composeRule.setContent {
            MathGeniusTheme {
                androidx.compose.foundation.layout.Column {
                    InteractiveGeometryDiagramCard(
                        diagram = diagram,
                        activeStepNumber = 2
                    )
                    NumberLineCard(numberLine = numberLine)
                }
            }
        }

        composeRule.onNodeWithTag("geometry_diagram_card").assertIsDisplayed()
        composeRule.onNodeWithText("Right Triangle (Pythagorean Theorem)").assertIsDisplayed()
        composeRule.onNodeWithText("Given: Leg a = 3").assertIsDisplayed()
        composeRule.onNodeWithText("Find: Hypotenuse c = 5").assertIsDisplayed()
        composeRule.onNodeWithText("Step 2 focus").assertIsDisplayed()

        composeRule.onNodeWithTag("number_line_card").assertIsDisplayed()
        composeRule.onNodeWithText("[-3, ∞)").assertIsDisplayed()
    }

    @Test
    fun formulaLibraryFiltersByCategoryAndLaunchesExample() {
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

        composeRule.onNodeWithText("Formula Library").assertIsDisplayed()
        composeRule.onNodeWithText("Offline Ready").assertIsDisplayed()

        // Filter to Geometry via the category FilterChip and tap Pythagorean Theorem
        composeRule.onAllNodesWithText("Geometry").onFirst().performClick()
        composeRule.onNodeWithText("Pythagorean Theorem").performClick()

        assertEquals(MathCategory.GEOMETRY, selectedCategory)
        assertEquals("pythagoras a=3, b=4", selectedSample)
    }

    @Test
    fun orchestratorSolvesGeometryAndAdvancedTopicsOfflineAndFlagsCalculusHonestly() = runTest {
        val prefs = FakePrefs(UserPreferences(solvingModePreference = SolvingModePreference.OFFLINE_ONLY))
        val connectivity = object : ConnectivityMonitor {
            private val s = MutableStateFlow(ConnectivityStatus.OFFLINE)
            override val connectivityStatus: Flow<ConnectivityStatus> = s
            override suspend fun currentStatus(): ConnectivityStatus = ConnectivityStatus.OFFLINE
        }
        val repo = InMemoryRepo()
        val solver = OfflineMathematicsSolver()
        val reach = DefaultBackendReachabilityManager(
            connectivityMonitor = connectivity,
            preferencesRepository = prefs,
            onlineAiService = null,
            effectiveBaseUrlProvider = { "" },
            scope = backgroundScope
        )
        val orchestrator = IntelligentMathOrchestrator(
            preferencesRepository = prefs,
            connectivityMonitor = connectivity,
            reachabilityManager = reach,
            mathematicsSolver = solver,
            aiTutorRepository = AiTutorRepository(null, solver, repo, Dispatchers.Unconfined, Dispatchers.Unconfined),
            solutionRepository = repo,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined
        )

        // Geometry solved completely offline & saved with diagram JSON
        val geo = orchestrator.solveFromSolver("pythagoras a=3, b=4", "pythagoras a=3, b=4", MathCategory.GEOMETRY)
        assertTrue(geo is OrchestratedSolverOutcome.SolvedLocally)
        val geoLocal = geo as OrchestratedSolverOutcome.SolvedLocally
        assertEquals("c = 5", geoLocal.solved.finalAnswer)
        assertEquals(VerificationStatus.VERIFIED, geoLocal.solved.verification.status)
        assertNotNull(geoLocal.solved.geometryDiagram)
        assertEquals(1, repo.saved.value.size)
        assertTrue(repo.saved.value.first().solutionStepsJson.contains("\"geometryDiagram\""))

        // Trigonometry solved offline
        val trig = orchestrator.solveFromSolver("sin(30°)", "sin(30°)", MathCategory.TRIGONOMETRY)
        assertTrue(trig is OrchestratedSolverOutcome.SolvedLocally)
        assertEquals("1/2", (trig as OrchestratedSolverOutcome.SolvedLocally).solved.finalAnswer)

        // Phase 7 Calculus solves supported expressions completely offline
        val calc = orchestrator.solveFromSolver("derivative(x^2)", "derivative(x^2)", MathCategory.CALCULUS)
        assertTrue(calc is OrchestratedSolverOutcome.SolvedLocally)
        assertEquals("2x", (calc as OrchestratedSolverOutcome.SolvedLocally).solved.finalAnswer)

        // Non-elementary calculus remains honestly flagged as requiring online assistance
        val unsupportedCalc = orchestrator.solveFromSolver("integrate(e^(x^2))", "integrate(e^(x^2))", MathCategory.CALCULUS)
        assertTrue(unsupportedCalc is OrchestratedSolverOutcome.UnsupportedOfflineRequiresOnline)
    }

    private class FakePrefs(initial: UserPreferences) : PreferencesRepository {
        private val flow = MutableStateFlow(initial)
        override val userPreferences: Flow<UserPreferences> = flow
        override suspend fun setThemePreference(preference: ThemePreference) {}
        override suspend fun setLanguage(language: AppLanguage) {}
        override suspend fun setHapticFeedbackEnabled(enabled: Boolean) {}
        override suspend fun setCompactKeypadLayout(enabled: Boolean) {}
        override suspend fun setShowCategoryDescriptions(show: Boolean) {}
        override suspend fun setSolvingModePreference(mode: SolvingModePreference) {
            flow.value = flow.value.copy(solvingModePreference = mode)
        }
    }

    private class InMemoryRepo : SolutionRepository {
        val saved = MutableStateFlow<List<SolutionRecord>>(emptyList())
        override fun observeAllSolutions(): Flow<List<SolutionRecord>> = saved
        override fun observeRecentSolutions(limit: Int): Flow<List<SolutionRecord>> = saved.map { it.take(limit) }
        override fun observeBookmarkedSolutions(): Flow<List<SolutionRecord>> = saved.map { l -> l.filter { it.isBookmarked } }
        override fun observeSolutionById(id: Long): Flow<SolutionRecord?> = saved.map { l -> l.firstOrNull { it.id == id } }
        override suspend fun getSolutionById(id: Long): SolutionRecord? = saved.value.firstOrNull { it.id == id }
        override suspend fun saveSolution(record: SolutionRecord): Long {
            val id = (saved.value.maxOfOrNull { it.id } ?: 0L) + 1L
            saved.value = listOf(record.copy(id = id)) + saved.value
            return id
        }
        override suspend fun deleteSolution(id: Long): Boolean = true
        override suspend fun setBookmarked(id: Long, isBookmarked: Boolean): Boolean = true
    }
}
