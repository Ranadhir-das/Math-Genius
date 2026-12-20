package com.mathgenius.math.model

/**
 * Identifies how a mathematical question entered Math Genius.
 * Persisted in Room (schema v2+) so History and Solution Details clearly distinguish
 * typed questions from camera-scanned and gallery-imported questions.
 */
enum class QuestionSource(
    val storageKey: String,
    val displayLabel: String
) {
    TYPED(
        storageKey = "typed",
        displayLabel = "Typed"
    ),
    CAMERA_SCAN(
        storageKey = "camera_scan",
        displayLabel = "Camera Scan"
    ),
    GALLERY_IMPORT(
        storageKey = "gallery_import",
        displayLabel = "Gallery Import"
    );

    companion object {
        fun fromStorageKey(key: String?): QuestionSource {
            if (key.isNullOrBlank()) return TYPED
            return entries.firstOrNull {
                it.storageKey.equals(key, ignoreCase = true) ||
                    it.name.equals(key, ignoreCase = true)
            } ?: TYPED
        }
    }
}
