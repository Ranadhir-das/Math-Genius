package com.mathgenius.app.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.mathgenius.app.di.AppContainer
import com.mathgenius.app.ui.designsystem.theme.MathGeniusThemeTokens
import com.mathgenius.app.ui.screens.ai.AskAiScreen
import com.mathgenius.app.ui.screens.category.CategoryOverviewScreen
import com.mathgenius.app.ui.screens.details.SolutionDetailsScreen
import com.mathgenius.app.ui.screens.formulas.FormulaLibraryScreen
import com.mathgenius.app.ui.screens.history.HistoryScreen
import com.mathgenius.app.ui.screens.home.HomeScreen
import com.mathgenius.app.ui.screens.scanner.ScannerScreen
import com.mathgenius.app.ui.screens.settings.SettingsScreen
import com.mathgenius.app.ui.screens.solver.SolverScreen
import com.mathgenius.app.ui.viewmodel.AiAssistantViewModel
import com.mathgenius.app.ui.viewmodel.HistoryViewModel
import com.mathgenius.app.ui.viewmodel.HomeViewModel
import com.mathgenius.app.ui.viewmodel.MathGeniusViewModelFactories
import com.mathgenius.app.ui.viewmodel.ScannerViewModel
import com.mathgenius.app.ui.viewmodel.SettingsViewModel
import com.mathgenius.app.ui.viewmodel.SolutionDetailsViewModel
import com.mathgenius.app.ui.viewmodel.SolverViewModel
import com.mathgenius.math.model.MathCategory

@Composable
fun MathGeniusApp(
    container: AppContainer,
    navController: NavHostController = rememberNavController()
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = TopLevelDestination.entries.any { destination ->
        currentRoute == destination.route ||
            currentRoute == destination.baseRoute ||
            currentRoute?.startsWith("${destination.baseRoute}?") == true
    }

    val navigateToTopLevel: (String) -> Unit = { targetRoute ->
        navController.navigate(targetRoute) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                MathGeniusBottomBar(
                    currentRoute = currentRoute,
                    currentHierarchyRoutes = navBackStackEntry?.destination?.hierarchy
                        ?.mapNotNull { it.route }
                        ?.toSet()
                        .orEmpty(),
                    onNavigate = { destination -> navigateToTopLevel(destination.route) }
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = MathGeniusRoutes.HOME,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            composable(route = MathGeniusRoutes.HOME) {
                val homeViewModel: HomeViewModel = viewModel(
                    factory = MathGeniusViewModelFactories.homeFactory(container)
                )
                val uiState by homeViewModel.uiState.collectAsStateWithLifecycle()

                HomeScreen(
                    uiState = uiState,
                    onScanQuestionClick = {
                        navController.navigate(MathGeniusRoutes.SCANNER) {
                            launchSingleTop = true
                        }
                    },
                    onTypeQuestionClick = {
                        navigateToTopLevel(MathGeniusRoutes.SOLVER_BASE)
                    },
                    onAskAiClick = {
                        navController.navigate(MathGeniusRoutes.ASK_AI) {
                            launchSingleTop = true
                        }
                    },
                    onCategoryClick = { category ->
                        navController.navigate(MathGeniusRoutes.categoryOverviewRoute(category)) {
                            launchSingleTop = true
                        }
                    },
                    onHistoryClick = {
                        navigateToTopLevel(MathGeniusRoutes.HISTORY)
                    },
                    onFormulaLibraryClick = {
                        navigateToTopLevel(MathGeniusRoutes.FORMULA_LIBRARY)
                    },
                    onSettingsClick = {
                        navController.navigate(MathGeniusRoutes.SETTINGS) {
                            launchSingleTop = true
                        }
                    },
                    onSolutionClick = { id ->
                        navController.navigate(MathGeniusRoutes.solutionDetailsRoute(id)) {
                            launchSingleTop = true
                        }
                    },
                    onToggleBookmark = homeViewModel::onToggleBookmark
                )
            }

            composable(
                route = MathGeniusRoutes.SOLVER,
                arguments = listOf(
                    navArgument(MathGeniusRoutes.SOLVER_ARG_CATEGORY) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument(MathGeniusRoutes.SOLVER_ARG_EXPRESSION) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) { backStackEntry ->
                val categoryArg = backStackEntry.arguments?.getString(MathGeniusRoutes.SOLVER_ARG_CATEGORY)
                val exprArg = backStackEntry.arguments?.getString(MathGeniusRoutes.SOLVER_ARG_EXPRESSION)
                val initialCategory = categoryArg?.let { MathCategory.fromStorageKey(it) }
                val solverViewModel: SolverViewModel = viewModel(
                    factory = MathGeniusViewModelFactories.solverFactory(
                        container = container,
                        initialCategory = initialCategory,
                        initialExpression = exprArg
                    )
                )
                val uiState by solverViewModel.uiState.collectAsStateWithLifecycle()

                SolverScreen(
                    uiState = uiState,
                    onTokenClick = solverViewModel::onTokenClick,
                    onExternalValueChange = solverViewModel::onExternalValueChange,
                    onBackspace = solverViewModel::onBackspace,
                    onClear = solverViewModel::onClear,
                    onMoveCursorLeft = solverViewModel::onMoveCursorLeft,
                    onMoveCursorRight = solverViewModel::onMoveCursorRight,
                    onToggleKeyboardMode = solverViewModel::onToggleKeyboardMode,
                    onSelectCategory = solverViewModel::onSelectCategory,
                    onSolveClick = solverViewModel::onSolveClick,
                    onDismissFeedback = solverViewModel::onDismissFeedback,
                    onOpenSolutionDetails = { solutionId ->
                        navController.navigate(MathGeniusRoutes.solutionDetailsRoute(solutionId)) {
                            launchSingleTop = true
                        }
                    },
                    onOpenAskAi = {
                        navController.navigate(MathGeniusRoutes.ASK_AI) {
                            launchSingleTop = true
                        }
                    },
                    onApplyTemplate = solverViewModel::onApplyTemplate
                )
            }

            composable(route = MathGeniusRoutes.ASK_AI) {
                val aiViewModel: AiAssistantViewModel = viewModel(
                    factory = MathGeniusViewModelFactories.aiAssistantFactory(container)
                )
                val uiState by aiViewModel.uiState.collectAsStateWithLifecycle()

                AskAiScreen(
                    uiState = uiState,
                    onModeSelected = aiViewModel::onModeSelected,
                    onQuestionTextChanged = aiViewModel::onQuestionTextChanged,
                    onUseSamplePrompt = aiViewModel::onUseSamplePrompt,
                    onSubmitQuestion = aiViewModel::onSubmitQuestion,
                    onRequestHint = aiViewModel::onRequestHint,
                    onCancelRequest = aiViewModel::onCancelRequest,
                    onEditableExpressionChanged = aiViewModel::onEditableExpressionChanged,
                    onVerifyConfirmedExpressionLocally = aiViewModel::onVerifyConfirmedExpressionLocally,
                    onOpenSolutionDetails = { solutionId ->
                        navController.navigate(MathGeniusRoutes.solutionDetailsRoute(solutionId)) {
                            launchSingleTop = true
                        }
                    },
                    onOpenOfflineSolver = {
                        navController.popBackStack()
                        navigateToTopLevel(MathGeniusRoutes.SOLVER_BASE)
                    },
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(route = MathGeniusRoutes.SCANNER) {
                val scannerViewModel: ScannerViewModel = viewModel(
                    factory = MathGeniusViewModelFactories.scannerFactory(container)
                )
                val uiState by scannerViewModel.uiState.collectAsStateWithLifecycle()

                ScannerScreen(
                    uiState = uiState,
                    onPermissionResult = scannerViewModel::onPermissionResult,
                    onCameraAvailabilityChanged = scannerViewModel::onCameraAvailabilityChanged,
                    onToggleFlash = scannerViewModel::onToggleFlash,
                    onCaptureStarted = scannerViewModel::onCaptureStarted,
                    onImageAcquired = scannerViewModel::onImageAcquired,
                    onCaptureError = scannerViewModel::onCaptureError,
                    onUpdateCropRect = scannerViewModel::onUpdateCropRect,
                    onRotateClockwise = scannerViewModel::onRotateClockwise,
                    onRotateAndReRecognize = scannerViewModel::onRotateAndReRecognize,
                    onReturnToCrop = scannerViewModel::onReturnToCrop,
                    onRetake = scannerViewModel::onRetake,
                    onRunRecognition = scannerViewModel::onRunRecognition,
                    onSelectCandidateLine = scannerViewModel::onSelectCandidateLine,
                    onApplySuggestion = scannerViewModel::onApplySuggestion,
                    onRequestAiOcrInterpretation = scannerViewModel::onRequestAiOcrInterpretation,
                    onCancelAiOcrInterpretation = scannerViewModel::onCancelAiOcrInterpretation,
                    onDismissAiOcrState = scannerViewModel::onDismissAiOcrState,
                    onApplyAiProposedExpression = scannerViewModel::onApplyAiProposedExpression,
                    onTokenClick = scannerViewModel::onTokenClick,
                    onExpressionValueChange = scannerViewModel::onExpressionValueChange,
                    onBackspace = scannerViewModel::onBackspace,
                    onClearExpression = scannerViewModel::onClearExpression,
                    onMoveCursorLeft = scannerViewModel::onMoveCursorLeft,
                    onMoveCursorRight = scannerViewModel::onMoveCursorRight,
                    onToggleKeyboardMode = scannerViewModel::onToggleKeyboardMode,
                    onConfirmAndSolve = scannerViewModel::onConfirmAndSolve,
                    onDismissSolveFeedback = scannerViewModel::onDismissSolveFeedback,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenSolver = {
                        navController.popBackStack()
                        navigateToTopLevel(MathGeniusRoutes.SOLVER_BASE)
                    },
                    onOpenSolutionDetails = { solutionId ->
                        navController.navigate(MathGeniusRoutes.solutionDetailsRoute(solutionId)) {
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(route = MathGeniusRoutes.HISTORY) {
                val historyViewModel: HistoryViewModel = viewModel(
                    factory = MathGeniusViewModelFactories.historyFactory(container)
                )
                val uiState by historyViewModel.uiState.collectAsStateWithLifecycle()

                HistoryScreen(
                    uiState = uiState,
                    onSelectFilter = historyViewModel::onSelectFilter,
                    onSolutionClick = { id ->
                        navController.navigate(MathGeniusRoutes.solutionDetailsRoute(id)) {
                            launchSingleTop = true
                        }
                    },
                    onToggleBookmark = historyViewModel::onToggleBookmark,
                    onDeleteSolution = historyViewModel::onDeleteSolution,
                    onOpenSolver = { navigateToTopLevel(MathGeniusRoutes.SOLVER_BASE) },
                    onLoadMore = historyViewModel::onLoadMore
                )
            }

            composable(route = MathGeniusRoutes.FORMULA_LIBRARY) {
                FormulaLibraryScreen(
                    onCategoryClick = { category ->
                        navController.navigate(MathGeniusRoutes.categoryOverviewRoute(category)) {
                            launchSingleTop = true
                        }
                    },
                    onTryFormulaInSolver = { category, sampleExpr ->
                        navController.navigate(MathGeniusRoutes.solverRoute(category, sampleExpr)) {
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(route = MathGeniusRoutes.SETTINGS) {
                val settingsViewModel: SettingsViewModel = viewModel(
                    factory = MathGeniusViewModelFactories.settingsFactory(container)
                )
                val uiState by settingsViewModel.uiState.collectAsStateWithLifecycle()

                SettingsScreen(
                    uiState = uiState,
                    onNavigateBack = { navController.popBackStack() },
                    onThemeSelected = settingsViewModel::onThemeSelected,
                    onLanguageSelected = settingsViewModel::onLanguageSelected,
                    onHapticFeedbackChanged = settingsViewModel::onHapticFeedbackChanged,
                    onCompactKeypadChanged = settingsViewModel::onCompactKeypadChanged,
                    onShowCategoryDescriptionsChanged = settingsViewModel::onShowCategoryDescriptionsChanged,
                    onSolvingModeSelected = settingsViewModel::onSolvingModeSelected,
                    onSaveAiBackendUrl = settingsViewModel::onSaveAiBackendUrl,
                    onTestBackendConnection = settingsViewModel::onTestBackendConnection
                )
            }

            composable(
                route = MathGeniusRoutes.SOLUTION_DETAILS,
                arguments = listOf(
                    navArgument(MathGeniusRoutes.SOLUTION_DETAILS_ARG_ID) {
                        type = NavType.LongType
                    }
                )
            ) { backStackEntry ->
                val solutionId = backStackEntry.arguments?.getLong(
                    MathGeniusRoutes.SOLUTION_DETAILS_ARG_ID
                ) ?: -1L
                val detailsViewModel: SolutionDetailsViewModel = viewModel(
                    factory = MathGeniusViewModelFactories.solutionDetailsFactory(
                        container = container,
                        solutionId = solutionId
                    )
                )
                val uiState by detailsViewModel.uiState.collectAsStateWithLifecycle()

                SolutionDetailsScreen(
                    uiState = uiState,
                    onNavigateBack = { navController.popBackStack() },
                    onToggleBookmark = detailsViewModel::onToggleBookmark,
                    onDelete = {
                        detailsViewModel.onDelete(onDeleted = { navController.popBackStack() })
                    },
                    onNextStep = detailsViewModel::onNextStep,
                    onPreviousStep = detailsViewModel::onPreviousStep,
                    onRestartSteps = detailsViewModel::onRestartSteps,
                    onSelectStep = detailsViewModel::onSelectStep,
                    onToggleShowAllSteps = detailsViewModel::onToggleShowAllSteps,
                    onRequestAiExplanation = detailsViewModel::onRequestAiExplanation,
                    onToggleMistakeInput = detailsViewModel::onToggleMistakeInput,
                    onStudentAttemptChanged = detailsViewModel::onStudentAttemptChanged,
                    onCancelAiExplanation = detailsViewModel::onCancelAiExplanation,
                    onDismissAiExplanation = detailsViewModel::onDismissAiExplanation
                )
            }

            composable(
                route = MathGeniusRoutes.CATEGORY_OVERVIEW,
                arguments = listOf(
                    navArgument(MathGeniusRoutes.CATEGORY_OVERVIEW_ARG_KEY) {
                        type = NavType.StringType
                    }
                )
            ) { backStackEntry ->
                val categoryKey = backStackEntry.arguments?.getString(
                    MathGeniusRoutes.CATEGORY_OVERVIEW_ARG_KEY
                )
                val category = MathCategory.fromStorageKey(categoryKey)
                val isSupported = category in container.mathematicsSolver.supportedCategories

                CategoryOverviewScreen(
                    category = category,
                    isOfflineEngineSupported = isSupported,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenSolverForCategory = { selected ->
                        navController.navigate(MathGeniusRoutes.solverRoute(selected)) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                        }
                    },
                    onTryExampleInSolver = { selected, sampleExpr ->
                        navController.navigate(MathGeniusRoutes.solverRoute(selected, sampleExpr)) {
                            launchSingleTop = true
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun MathGeniusBottomBar(
    currentRoute: String?,
    currentHierarchyRoutes: Set<String>,
    onNavigate: (TopLevelDestination) -> Unit
) {
    val extended = MathGeniusThemeTokens.colors
    NavigationBar(
        containerColor = extended.cardSurface,
        tonalElevation = 2.dp
    ) {
        TopLevelDestination.entries.forEach { destination ->
            val selected = currentRoute == destination.route ||
                currentRoute == destination.baseRoute ||
                currentRoute?.startsWith("${destination.baseRoute}?") == true ||
                currentHierarchyRoutes.contains(destination.route)

            NavigationBarItem(
                selected = selected,
                onClick = { if (!selected) onNavigate(destination) },
                icon = {
                    Icon(
                        imageVector = destination.icon,
                        contentDescription = destination.label
                    )
                },
                label = {
                    Text(
                        text = destination.label,
                        style = MaterialTheme.typography.labelMedium
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}
