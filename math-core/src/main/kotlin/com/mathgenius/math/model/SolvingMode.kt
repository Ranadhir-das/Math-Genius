package com.mathgenius.math.model

/**
 * Identifies which solving pipeline produced a recorded solution.
 */
enum class SolvingMode(
    val storageKey: String,
    val displayLabel: String
) {
    OFFLINE_ENGINE(
        storageKey = "offline_engine",
        displayLabel = "Offline Engine"
    ),
    ONLINE_AI(
        storageKey = "online_ai",
        displayLabel = "Online AI"
    ),
    HYBRID(
        storageKey = "hybrid",
        displayLabel = "Offline + AI"
    ),
    UNSOLVED(
        storageKey = "unsolved",
        displayLabel = "Pending"
    );

    companion object {
        fun fromStorageKey(key: String?): SolvingMode {
            if (key.isNullOrBlank()) return OFFLINE_ENGINE
            return entries.firstOrNull {
                it.storageKey.equals(key, ignoreCase = true) ||
                    it.name.equals(key, ignoreCase = true)
            } ?: OFFLINE_ENGINE
        }
    }
}
