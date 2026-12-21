package com.mathgenius.app.ui.navigation

import androidx.compose.ui.graphics.vector.ImageVector
import com.mathgenius.app.ui.designsystem.icons.MathGeniusIcons
import com.mathgenius.math.model.MathCategory

/**
 * Canonical Navigation Compose route definitions for Math Genius Phase 1.
 */
object MathGeniusRoutes {
    const val HOME = "home"
    const val SOLVER_BASE = "solver"
    const val SOLVER_ARG_CATEGORY = "category"
    const val SOLVER = "$SOLVER_BASE?$SOLVER_ARG_CATEGORY={$SOLVER_ARG_CATEGORY}"
    const val SCANNER = "scanner"
    const val ASK_AI = "ask_ai"
    const val HISTORY = "history"
    const val FORMULA_LIBRARY = "formula_library"
    const val SETTINGS = "settings"

    const val SOLUTION_DETAILS_ARG_ID = "solutionId"
    const val SOLUTION_DETAILS = "solution_details/{$SOLUTION_DETAILS_ARG_ID}"

    const val CATEGORY_OVERVIEW_ARG_KEY = "categoryKey"
    const val CATEGORY_OVERVIEW = "category_overview/{$CATEGORY_OVERVIEW_ARG_KEY}"

    fun solverRoute(category: MathCategory? = null): String {
        return if (category != null) {
            "$SOLVER_BASE?$SOLVER_ARG_CATEGORY=${category.storageKey}"
        } else {
            SOLVER_BASE
        }
    }

    fun solutionDetailsRoute(solutionId: Long): String = "solution_details/$solutionId"

    fun categoryOverviewRoute(category: MathCategory): String =
        "category_overview/${category.storageKey}"
}

enum class TopLevelDestination(
    val route: String,
    val baseRoute: String,
    val label: String,
    val icon: ImageVector
) {
    HOME(
        route = MathGeniusRoutes.HOME,
        baseRoute = MathGeniusRoutes.HOME,
        label = "Home",
        icon = MathGeniusIcons.Home
    ),
    SOLVER(
        route = MathGeniusRoutes.SOLVER_BASE,
        baseRoute = MathGeniusRoutes.SOLVER_BASE,
        label = "Solver",
        icon = MathGeniusIcons.Solver
    ),
    HISTORY(
        route = MathGeniusRoutes.HISTORY,
        baseRoute = MathGeniusRoutes.HISTORY,
        label = "History",
        icon = MathGeniusIcons.History
    ),
    FORMULAS(
        route = MathGeniusRoutes.FORMULA_LIBRARY,
        baseRoute = MathGeniusRoutes.FORMULA_LIBRARY,
        label = "Formulas",
        icon = MathGeniusIcons.Formulas
    )
}
