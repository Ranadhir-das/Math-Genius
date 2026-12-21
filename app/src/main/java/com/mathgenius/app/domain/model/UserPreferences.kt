package com.mathgenius.app.domain.model

/**
 * User-selectable appearance mode stored in Preferences DataStore.
 */
enum class ThemePreference(
    val storageKey: String,
    val label: String,
    val description: String
) {
    SYSTEM(
        storageKey = "system",
        label = "System default",
        description = "Follows your Android device appearance"
    ),
    LIGHT(
        storageKey = "light",
        label = "Light",
        description = "Bright paper surface for daytime study"
    ),
    DARK(
        storageKey = "dark",
        label = "Dark",
        description = "Low-glare indigo palette for evening focus"
    );

    companion object {
        fun fromStorageKey(key: String?): ThemePreference {
            return entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) } ?: SYSTEM
        }
    }
}

/**
 * Supported application display languages.
 * Phase 1 ships with English; enum keeps future localization clean.
 */
enum class AppLanguage(
    val code: String,
    val displayName: String,
    val nativeName: String
) {
    ENGLISH(
        code = "en",
        displayName = "English",
        nativeName = "English"
    );

    companion object {
        fun fromCode(code: String?): AppLanguage {
            return entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ENGLISH
        }
    }
}

/**
 * User-configurable online/offline solving strategy stored in Preferences DataStore (Phase 5).
 */
enum class SolvingModePreference(
    val storageKey: String,
    val label: String,
    val shortLabel: String,
    val description: String
) {
    AUTOMATIC(
        storageKey = "automatic",
        label = "Automatic",
        shortLabel = "Auto",
        description = "Selects the best strategy and falls back offline automatically"
    ),
    OFFLINE_ONLY(
        storageKey = "offline_only",
        label = "Offline Only",
        shortLabel = "Offline Only",
        description = "Always solves locally and never sends questions to the backend"
    ),
    ONLINE_PREFERRED(
        storageKey = "online_preferred",
        label = "Online Preferred",
        shortLabel = "Online Pref",
        description = "Tries cloud AI first when reachable, then falls back to local solving"
    );

    companion object {
        fun fromStorageKey(key: String?): SolvingModePreference {
            return entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) } ?: AUTOMATIC
        }
    }
}

/**
 * Lightweight user preferences stored offline via Preferences DataStore.
 */
data class UserPreferences(
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val hapticFeedbackEnabled: Boolean = true,
    val compactKeypadLayout: Boolean = false,
    val showCategoryDescriptions: Boolean = true,
    val aiBackendBaseUrl: String = "",
    val solvingModePreference: SolvingModePreference = SolvingModePreference.AUTOMATIC
)
