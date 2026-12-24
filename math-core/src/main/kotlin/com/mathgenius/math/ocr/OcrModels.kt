package com.mathgenius.math.ocr

/**
 * Platform-independent 2D bounding box in image pixel coordinates.
 */
data class OcrBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f

    fun horizontalOverlapRatio(other: OcrBox): Float {
        val overlap = (minOf(right, other.right) - maxOf(left, other.left)).coerceAtLeast(0f)
        val minW = minOf(width, other.width)
        if (minW <= 0f) return 0f
        return overlap / minW
    }
}

data class OcrSymbol(
    val text: String,
    val box: OcrBox,
    val confidence: Float? = null
)

data class OcrElement(
    val text: String,
    val box: OcrBox,
    val confidence: Float? = null,
    val symbols: List<OcrSymbol> = emptyList()
)

data class OcrLine(
    val text: String,
    val box: OcrBox,
    val confidence: Float? = null,
    val elements: List<OcrElement> = emptyList()
)

/**
 * Horizontal line segment detected in the preprocessed binary image, used to improve
 * stacked fraction bar detection when text OCR ignores thin horizontal rules.
 */
data class HorizontalBarHint(
    val box: OcrBox
)

/**
 * Engine-agnostic OCR output document fed into [MathOcrPostProcessor].
 * Keeps mathematical layout reconstruction completely decoupled from ML Kit or any
 * future on-device neural math OCR backend.
 */
data class OcrRawDocument(
    val lines: List<OcrLine>,
    val imageWidth: Int,
    val imageHeight: Int,
    val horizontalBars: List<HorizontalBarHint> = emptyList()
)

enum class OcrWarningSeverity {
    INFO,
    CAUTION
}

enum class OcrWarningCode {
    LOW_CONFIDENCE,
    AMBIGUOUS_ONE_VS_L,
    AMBIGUOUS_ZERO_VS_O,
    AMBIGUOUS_X_VS_MULTIPLY,
    SUSPECTED_RADICAL,
    RADICAL_VINCULUM_RECONSTRUCTED,
    PLUS_OPERATOR_RECONSTRUCTED,
    MULTI_LINE_DETECTED,
    SUBSCRIPT_DETECTED,
    STACKED_FRACTION_RECONSTRUCTED,
    SUPERSCRIPT_RECONSTRUCTED,
    UNPARSEABLE_EXPRESSION,
    POOR_IMAGE_QUALITY
}

data class OcrWarning(
    val code: OcrWarningCode,
    val message: String,
    val severity: OcrWarningSeverity,
    val suggestedReplacement: String? = null
)

/**
 * Structured result produced by [MathOcrPostProcessor] for the Recognition Preview &
 * Correction screen. Never fabricates confidence scores or silently solves uncertain text.
 */
data class MathOcrResult(
    val rawRecognizedText: String,
    val reconstructedExpression: String,
    val candidateLines: List<String>,
    val averageConfidence: Float?,
    val requiresUserReview: Boolean,
    val warnings: List<OcrWarning>,
    val detectedStructures: List<String>,
    val isParserReady: Boolean
)
