package com.mathgenius.app.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mathgenius.app.domain.model.AppLanguage
import com.mathgenius.app.domain.model.ThemePreference
import com.mathgenius.app.domain.model.UserPreferences
import com.mathgenius.app.domain.repository.PreferencesRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class SettingsUiState(
    val isLoading: Boolean = true,
    val preferences: UserPreferences = UserPreferences()
)

class SettingsViewModel(
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = preferencesRepository.userPreferences
        .map { prefs ->
            SettingsUiState(isLoading = false, preferences = prefs)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = SettingsUiState(isLoading = true)
        )

    fun onThemeSelected(preference: ThemePreference) {
        viewModelScope.launch {
            preferencesRepository.setThemePreference(preference)
        }
    }

    fun onLanguageSelected(language: AppLanguage) {
        viewModelScope.launch {
            preferencesRepository.setLanguage(language)
        }
    }

    fun onHapticFeedbackChanged(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setHapticFeedbackEnabled(enabled)
        }
    }

    fun onCompactKeypadChanged(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setCompactKeypadLayout(enabled)
        }
    }

    fun onShowCategoryDescriptionsChanged(show: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setShowCategoryDescriptions(show)
        }
    }
}
