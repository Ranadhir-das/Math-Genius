package com.mathgenius.app.domain.contract

/**
 * Image payload delivered to [OfflineQuestionRecognizer] in Phase 3.
 * Uses raw bytes and dimensions so the domain contract stays decoupled from
 * CameraX or Android Bitmap classes.
 */
data class RecognitionImageInput(
    val imageBytes: ByteArray,
    val widthPx: Int,
    val heightPx: Int,
    val rotationDegrees: Int = 0
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RecognitionImageInput) return false
        return imageBytes.contentEquals(other.imageBytes) &&
            widthPx == other.widthPx &&
            heightPx == other.heightPx &&
            rotationDegrees == other.rotationDegrees
    }

    override fun hashCode(): Int {
        var result = imageBytes.contentHashCode()
        result = 31 * result + widthPx
        result = 31 * result + heightPx
        result = 31 * result + rotationDegrees
        return result
    }
}

data class RecognizedQuestion(
    val extractedText: String,
    val normalizedCandidate: String,
    val confidence: Float
)

sealed interface RecognitionOutcome {
    data class NotAvailable(val message: String) : RecognitionOutcome
    data class Recognized(val question: RecognizedQuestion) : RecognitionOutcome
    data class NoMathDetected(val reason: String) : RecognitionOutcome
    data class Error(val reason: String) : RecognitionOutcome
}

/**
 * Offline OCR contract for scanning printed or handwritten math questions (Phase 3).
 *
 * ## Phase 3 Integration Contract
 * - Runs on-device using a compact model suitable for 3GB/4GB RAM Android phones.
 * - Produces normalized mathematical text that feeds into `:math-core`'s
 *   `MathExpressionInput` and `QuestionParser`.
 * - Operates completely independently from [OnlineAIService].
 *
 * ## Phase 1 Boundary
 * No OCR model or fake recognizer implementation is bundled in Phase 1.
 */
interface OfflineQuestionRecognizer {
    suspend fun isModelReady(): Boolean
    suspend fun recognize(input: RecognitionImageInput): RecognitionOutcome
}
