package com.mathgenius.app.ui.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.mathgenius.app.domain.model.ThemePreference
import com.mathgenius.app.ui.designsystem.theme.MathGeniusTheme
import com.mathgenius.app.ui.screens.home.HomeScreen
import com.mathgenius.app.ui.screens.solver.SolverScreen
import com.mathgenius.app.ui.viewmodel.HomeUiState
import com.mathgenius.app.ui.viewmodel.SolverUiState
import com.mathgenius.math.model.MathExpressionInput

@Preview(name = "Home Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun HomeScreenLightPreview() {
    MathGeniusTheme(themePreference = ThemePreference.LIGHT) {
        HomeScreen(
            uiState = HomeUiState(isLoading = false),
            onScanQuestionClick = {},
            onTypeQuestionClick = {},
            onAskAiClick = {},
            onCategoryClick = {},
            onHistoryClick = {},
            onFormulaLibraryClick = {},
            onSettingsClick = {},
            onSolutionClick = {},
            onToggleBookmark = { _, _ -> }
        )
    }
}

@Preview(name = "Home Dark", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun HomeScreenDarkPreview() {
    MathGeniusTheme(themePreference = ThemePreference.DARK) {
        HomeScreen(
            uiState = HomeUiState(isLoading = false),
            onScanQuestionClick = {},
            onTypeQuestionClick = {},
            onAskAiClick = {},
            onCategoryClick = {},
            onHistoryClick = {},
            onFormulaLibraryClick = {},
            onSettingsClick = {},
            onSolutionClick = {},
            onToggleBookmark = { _, _ -> }
        )
    }
}

@Preview(name = "Solver Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SolverScreenLightPreview() {
    MathGeniusTheme(themePreference = ThemePreference.LIGHT) {
        SolverScreen(
            uiState = SolverUiState(
                expressionInput = MathExpressionInput("√(144)+3^2", 10, 10)
            ),
            onTokenClick = {},
            onExternalValueChange = { _, _, _ -> },
            onBackspace = {},
            onClear = {},
            onMoveCursorLeft = {},
            onMoveCursorRight = {},
            onToggleKeyboardMode = {},
            onSelectCategory = {},
            onSolveClick = {},
            onDismissFeedback = {},
            onOpenSolutionDetails = {}
        )
    }
}
