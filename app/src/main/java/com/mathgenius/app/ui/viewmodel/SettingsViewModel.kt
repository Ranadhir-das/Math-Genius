package com.mathgenius.app.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mathgenius.app.BuildConfig
import com.mathgenius.app.domain.contract.AiBackendHealth
import com.mathgenius.app.domain.contract.OnlineAiResult
import com.mathgenius.app.domain.model.AppLanguage
import com.mathgenius.app.domain.model.ThemePreference
import com.mathgenius.app.domain.model.UserPreferences
import com.mathgenius.app.domain.repository.AiTutorRepository
import com.mathgenius.app.domain.repository.PreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
sealed interface BackendHealthUiState {
    data object Idle : BackendHealthUiState
    data object Checking : BackendHealthUiState
    data class Connected(val health: AiBackendHealth) : BackendHealthUiState
    data class Unavailable(val message: String) : BackendHealthUiState
}

@Immutable
data class SettingsUiState(
    val isLoading: Boolean = true,
    val preferences: UserPreferences = UserPreferences(),
    val effectiveBackendUrl: String = BuildConfig.AI_BACKEND_BASE_URL,
    val backendHealth: BackendHealthUiState = BackendHealthUiState.Idle
)

class SettingsViewModel(
    private val preferencesRepository: PreferencesRepository,
    private val aiTutorRepository: AiTutorRepository? = null
) : ViewModel() {

    private val healthState = MutableStateFlow<BackendHealthUiState>(BackendHealthUiState.Idle)

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesRepository.userPreferences,
        healthState
    ) { prefs, health ->
        SettingsUiState(
            isLoading = false,
            preferences = prefs,
            effectiveBackendUrl = prefs.aiBackendBaseUrl.ifBlank { BuildConfig.AI_BACKEND_BASE_URL },
            backendHealth = health
        )
    }.stateIn(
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

    fun onSaveAiBackendUrl(url: String) {
        viewModelScope.launch {
            preferencesRepository.setAiBackendBaseUrl(url.trim())
            healthState.value = BackendHealthUiState.Idle
        }
    }

    fun onTestBackendConnection() {
        val repo = aiTutorRepository
        if (repo == null) {
            healthState.value = BackendHealthUiState.Unavailable("Online AI service is not available.")
            return
        }
        healthState.value = BackendHealthUiState.Checking
        viewModelScope.launch {
            healthState.value = when (val res = repo.checkHealth()) {
                is OnlineAiResult.Success -> BackendHealthUiState.Connected(res.data)
                is OnlineAiResult.NotConfigured -> BackendHealthUiState.Unavailable(res.message)
                is OnlineAiResult.NetworkError -> BackendHealthUiState.Unavailable(res.message)
                is OnlineAiResult.Timeout -> BackendHealthUiState.Unavailable(res.message)
                is OnlineAiResult.RateLimited -> BackendHealthUiState.Unavailable(res.message)
                is OnlineAiResult.ServerError -> BackendHealthUiState.Unavailable(res.message)
                is OnlineAiResult.InvalidResponse -> BackendHealthUiState.Unavailable(res.message)
                is OnlineAiResult.Cancelled -> BackendHealthUiState.Idle
            }
        }
    }
}
