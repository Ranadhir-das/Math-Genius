package com.mathgenius.app.domain.contract

import com.mathgenius.math.ocr.MathOcrResult
import com.mathgenius.math.ocr.OcrWarning

/**
 * Normalized crop rectangle with coordinates in `[0f, 1f]`.
 */
data class NormalizedCropRect(
    val left: Float = 0.05f,
    val top: Float = 0.25f,
    val right: Float = 0.95f,
    val bottom: Float = 0.75f
) {
    val width: Float get() = (right - left).coerceAtLeast(0.05f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.05f)

    fun sanitized(): NormalizedCropRect {
        val l = left.coerceIn(0f, 0.92f)
        val t = top.coerceIn(0f, 0.92f)
        val r = right.coerceIn(l + 0.08f, 1f)
        val b = bottom.coerceIn(t + 0.08f, 1f)
        return NormalizedCropRect(l, t, r, b)
    }

    companion object {
        val FULL = NormalizedCropRect(0f, 0f, 1f, 1f)
        val EQUATION_STRIP = NormalizedCropRect(0.05f, 0.30f, 0.95f, 0.70f)
    }
}

enum class ImageQualityIssue {
    TOO_SMALL,
    TOO_DARK,
    OVEREXPOSED,
    LOW_CONTRAST,
    BLURRY
}

data class ImageQualityReport(
    val widthPx: Int,
    val heightPx: Int,
    val meanLuminance: Float,
    val contrastStdDev: Float,
    val sharpnessScore: Float,
    val issues: List<ImageQualityIssue>,
    val warnings: List<OcrWarning>
) {
    val isReadable: Boolean get() = ImageQualityIssue.TOO_SMALL !in issues && ImageQualityIssue.LOW_CONTRAST !in issues
}

/**
 * Image payload delivered to [OfflineQuestionRecognizer].
 * Uses raw encoded bytes and optional crop/rotation parameters so the domain contract
 * stays decoupled from Android Bitmap or CameraX types.
 */
data class RecognitionImageInput(
    val imageBytes: ByteArray,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val rotationDegrees: Int = 0,
    val cropRect: NormalizedCropRect = NormalizedCropRect.FULL
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RecognitionImageInput) return false
        return imageBytes.contentEquals(other.imageBytes) &&
            widthPx == other.widthPx &&
            heightPx == other.heightPx &&
            rotationDegrees == other.rotationDegrees &&
            cropRect == other.cropRect
    }

    override fun hashCode(): Int {
        var result = imageBytes.contentHashCode()
        result = 31 * result + widthPx
        result = 31 * result + heightPx
        result = 31 * result + rotationDegrees
        result = 31 * result + cropRect.hashCode()
        return result
    }
}

data class RecognizedQuestion(
    val extractedText: String,
    val normalizedCandidate: String,
    val confidence: Float?,
    val ocrResult: MathOcrResult,
    val qualityReport: ImageQualityReport? = null,
    val processingTimeMs: Long = 0L
)

sealed interface RecognitionOutcome {
    data class NotAvailable(val message: String) : RecognitionOutcome
    data class Recognized(val question: RecognizedQuestion) : RecognitionOutcome
    data class NoMathDetected(
        val reason: String,
        val qualityReport: ImageQualityReport? = null,
        val processingTimeMs: Long = 0L
    ) : RecognitionOutcome
    data class Error(val reason: String) : RecognitionOutcome
}

/**
 * Offline OCR contract for scanning printed or handwritten math questions (Phase 3).
 *
 * Strictly responsible ONLY for extracting and reconstructing the mathematical expression;
 * solving and verification remain exclusively inside `:math-core`'s Phase 2 engine.
 */
interface OfflineQuestionRecognizer {
    suspend fun isModelReady(): Boolean
    suspend fun recognize(input: RecognitionImageInput): RecognitionOutcome

    /**
     * Releases any native/model resources held while idle (e.g. during low-memory trim).
     * Implementations recreate resources lazily if recognition is requested again.
     */
    fun releaseResources() = Unit
}
