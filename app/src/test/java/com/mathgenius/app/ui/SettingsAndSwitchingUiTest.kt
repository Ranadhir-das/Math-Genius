package com.mathgenius.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mathgenius.app.domain.model.AppAvailabilitySnapshot
import com.mathgenius.app.domain.model.AppLanguage
import com.mathgenius.app.domain.model.AvailabilityPhase
import com.mathgenius.app.domain.model.SolvingModePreference
import com.mathgenius.app.domain.model.ThemePreference
import com.mathgenius.app.domain.model.UserPreferences
import com.mathgenius.app.domain.repository.PreferencesRepository
import com.mathgenius.app.ui.designsystem.theme.MathGeniusTheme
import com.mathgenius.app.ui.screens.ai.AskAiScreen
import com.mathgenius.app.ui.screens.settings.SettingsScreen
import com.mathgenius.app.ui.viewmodel.AiAssistantResultState
import com.mathgenius.app.ui.viewmodel.AiAssistantUiState
import com.mathgenius.app.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class SettingsAndSwitchingUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun settingsScreenSwitchesBetweenAutomaticOfflineOnlyAndOnlinePreferred() {
        val prefsRepo = FakePrefsRepo()
        val viewModel = SettingsViewModel(preferencesRepository = prefsRepo)

        composeRule.setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            MathGeniusTheme {
                SettingsScreen(
                    uiState = state,
                    onNavigateBack = {},
                    onThemeSelected = viewModel::onThemeSelected,
                    onLanguageSelected = viewModel::onLanguageSelected,
                    onHapticFeedbackChanged = viewModel::onHapticFeedbackChanged,
                    onCompactKeypadChanged = viewModel::onCompactKeypadChanged,
                    onShowCategoryDescriptionsChanged = viewModel::onShowCategoryDescriptionsChanged,
                    onSolvingModeSelected = viewModel::onSolvingModeSelected,
                    onSaveAiBackendUrl = viewModel::onSaveAiBackendUrl,
                    onTestBackendConnection = viewModel::onTestBackendConnection
                )
            }
        }

        composeRule.onNodeWithText("Solving Mode").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Offline Only").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(SolvingModePreference.OFFLINE_ONLY, prefsRepo.currentMode())

        composeRule.onNodeWithText("Online Preferred").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(SolvingModePreference.ONLINE_PREFERRED, prefsRepo.currentMode())

        composeRule.onNodeWithText("Automatic").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(SolvingModePreference.AUTOMATIC, prefsRepo.currentMode())
    }

    @Test
    fun askAiScreenDisplaysClearUnsupportedOfflineStateWithoutFakingVerification() {
        composeRule.setContent {
            MathGeniusTheme {
                AskAiScreen(
                    uiState = AiAssistantUiState(
                        questionText = "Find the derivative of sin(x)",
                        availability = AppAvailabilitySnapshot(
                            solvingModePreference = SolvingModePreference.AUTOMATIC,
                            phase = AvailabilityPhase.OFFLINE_LOCAL_ACTIVE,
                            detailMessage = "No internet connection — local mathematics engine active"
                        ),
                        resultState = AiAssistantResultState.UnsupportedOffline(
                            title = "Unsupported Offline Question",
                            message = "Unsupported offline question — Online assistance required.",
                            canRetryOnline = true
                        )
                    ),
                    onModeSelected = {},
                    onQuestionTextChanged = {},
                    onUseSamplePrompt = { _, _ -> },
                    onSubmitQuestion = {},
                    onRequestHint = {},
                    onCancelRequest = {},
                    onEditableExpressionChanged = {},
                    onVerifyConfirmedExpressionLocally = {},
                    onOpenSolutionDetails = {},
                    onOpenOfflineSolver = {},
                    onNavigateBack = {}
                )
            }
        }

        composeRule.onNodeWithText("Offline — Local mathematics engine active").assertIsDisplayed()
        composeRule.onNodeWithText("Online Assistance Required").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Unsupported offline question — Online assistance required.").performScrollTo().assertIsDisplayed()
    }

    private class FakePrefsRepo : PreferencesRepository {
        private val flow = MutableStateFlow(UserPreferences())
        fun currentMode(): SolvingModePreference = flow.value.solvingModePreference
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
}
