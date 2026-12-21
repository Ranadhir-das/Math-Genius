package com.mathgenius.app.domain.repository

import com.mathgenius.app.domain.model.AppLanguage
import com.mathgenius.app.domain.model.SolvingModePreference
import com.mathgenius.app.domain.model.ThemePreference
import com.mathgenius.app.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow

/**
 * Contract for reading and persisting lightweight app preferences via DataStore.
 */
interface PreferencesRepository {
    val userPreferences: Flow<UserPreferences>

    suspend fun setThemePreference(preference: ThemePreference)
    suspend fun setLanguage(language: AppLanguage)
    suspend fun setHapticFeedbackEnabled(enabled: Boolean)
    suspend fun setCompactKeypadLayout(enabled: Boolean)
    suspend fun setShowCategoryDescriptions(show: Boolean)
    suspend fun setAiBackendBaseUrl(url: String) {}
    suspend fun setSolvingModePreference(mode: SolvingModePreference) {}
}
