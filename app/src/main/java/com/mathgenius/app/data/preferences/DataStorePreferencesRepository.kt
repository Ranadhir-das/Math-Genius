package com.mathgenius.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mathgenius.app.domain.model.AppLanguage
import com.mathgenius.app.domain.model.SolvingModePreference
import com.mathgenius.app.domain.model.ThemePreference
import com.mathgenius.app.domain.model.UserPreferences
import com.mathgenius.app.domain.repository.PreferencesRepository
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

val Context.mathGeniusPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "math_genius_preferences"
)

/**
 * Preferences DataStore implementation of [PreferencesRepository].
 *
 * Accepts a [DataStore] instance directly so JVM tests can supply isolated
 * temporary preference stores without touching application storage.
 */
class DataStorePreferencesRepository(
    private val dataStore: DataStore<Preferences>
) : PreferencesRepository {

    private object Keys {
        val THEME_PREFERENCE = stringPreferencesKey("theme_preference")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback_enabled")
        val COMPACT_KEYPAD = booleanPreferencesKey("compact_keypad_layout")
        val SHOW_CATEGORY_DESCRIPTIONS = booleanPreferencesKey("show_category_descriptions")
        val AI_BACKEND_BASE_URL = stringPreferencesKey("ai_backend_base_url")
        val SOLVING_MODE_PREFERENCE = stringPreferencesKey("solving_mode_preference")
    }

    override val userPreferences: Flow<UserPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            UserPreferences(
                themePreference = ThemePreference.fromStorageKey(prefs[Keys.THEME_PREFERENCE]),
                language = AppLanguage.fromCode(prefs[Keys.APP_LANGUAGE]),
                hapticFeedbackEnabled = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
                compactKeypadLayout = prefs[Keys.COMPACT_KEYPAD] ?: false,
                showCategoryDescriptions = prefs[Keys.SHOW_CATEGORY_DESCRIPTIONS] ?: true,
                aiBackendBaseUrl = prefs[Keys.AI_BACKEND_BASE_URL].orEmpty(),
                solvingModePreference = SolvingModePreference.fromStorageKey(
                    prefs[Keys.SOLVING_MODE_PREFERENCE]
                )
            )
        }

    override suspend fun setThemePreference(preference: ThemePreference) {
        dataStore.edit { prefs ->
            prefs[Keys.THEME_PREFERENCE] = preference.storageKey
        }
    }

    override suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { prefs ->
            prefs[Keys.APP_LANGUAGE] = language.code
        }
    }

    override suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.HAPTIC_FEEDBACK] = enabled
        }
    }

    override suspend fun setCompactKeypadLayout(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.COMPACT_KEYPAD] = enabled
        }
    }

    override suspend fun setShowCategoryDescriptions(show: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.SHOW_CATEGORY_DESCRIPTIONS] = show
        }
    }

    override suspend fun setAiBackendBaseUrl(url: String) {
        dataStore.edit { prefs ->
            prefs[Keys.AI_BACKEND_BASE_URL] = url.trim()
        }
    }

    override suspend fun setSolvingModePreference(mode: SolvingModePreference) {
        dataStore.edit { prefs ->
            prefs[Keys.SOLVING_MODE_PREFERENCE] = mode.storageKey
        }
    }
}
