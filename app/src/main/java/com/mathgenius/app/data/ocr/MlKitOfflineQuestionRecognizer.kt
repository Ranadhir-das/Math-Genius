package com.mathgenius.app.data.ocr

import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.mathgenius.app.domain.contract.OfflineQuestionRecognizer
import com.mathgenius.app.domain.contract.RecognitionImageInput
import com.mathgenius.app.domain.contract.RecognitionOutcome
import com.mathgenius.app.domain.contract.RecognizedQuestion
import com.mathgenius.math.ocr.MathOcrPostProcessor
import com.mathgenius.math.ocr.OcrBox
import com.mathgenius.math.ocr.OcrElement
import com.mathgenius.math.ocr.OcrLine
import com.mathgenius.math.ocr.OcrRawDocument
import com.mathgenius.math.ocr.OcrSymbol
import com.mathgenius.math.ocr.OcrWarning
import com.mathgenius.math.ocr.OcrWarningCode
import com.mathgenius.math.ocr.OcrWarningSeverity
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Bundled offline Google ML Kit Text Recognition v2 adapter implementing
 * [OfflineQuestionRecognizer].
 *
 * Uses `com.google.mlkit:text-recognition` (bundled Latin model) so recognition
 * works offline from the very first launch without Play Services model download or
 * internet access, then delegates all mathematical layout reconstruction and
 * ambiguity checking to `:math-core`'s [MathOcrPostProcessor].
 */
class MlKitOfflineQuestionRecognizer(
    private val postProcessor: MathOcrPostProcessor = MathOcrPostProcessor(),
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default
) : OfflineQuestionRecognizer {

    @Volatile
    private var recognizerClient: TextRecognizer? = null

    @Synchronized
    private fun getOrCreateRecognizer(): TextRecognizer {
        return recognizerClient ?: TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            .also { recognizerClient = it }
    }

    @Synchronized
    override fun releaseResources() {
        val current = recognizerClient ?: return
        recognizerClient = null
        try {
            current.close()
        } catch (_: Exception) {
            // Best-effort native resource release on memory trim
        }
    }

    override suspend fun isModelReady(): Boolean = true

    override suspend fun recognize(input: RecognitionImageInput): RecognitionOutcome =
        withContext(computeDispatcher) {
            val startNanos = System.nanoTime()
            if (input.imageBytes.isEmpty()) {
                return@withContext RecognitionOutcome.Error("No image data provided for recognition.")
            }

            val decoded = ImagePreprocessor.decodeBoundedFromBytes(
                bytes = input.imageBytes,
                maxEdgePx = ImagePreprocessor.DEFAULT_MAX_EDGE_PX,
                rotationDegrees = input.rotationDegrees
            ) ?: return@withContext RecognitionOutcome.Error("Unable to decode the selected image.")

            var cropped: android.graphics.Bitmap? = null
            var preprocessed: PreprocessedOcrBitmap? = null
            try {
                cropped = ImagePreprocessor.cropBitmap(decoded, input.cropRect)
                preprocessed = ImagePreprocessor.preprocessForOcr(cropped)
                val enhanced = preprocessed.enhancedBitmap
                val quality = preprocessed.qualityReport

                if (!quality.isReadable) {
                    val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L
                    return@withContext RecognitionOutcome.NoMathDetected(
                        reason = quality.warnings.firstOrNull()?.message
                            ?: "Image is too small or lacks enough contrast to read.",
                        qualityReport = quality,
                        processingTimeMs = elapsedMs
                    )
                }

                val mlKitImage = InputImage.fromBitmap(enhanced, 0)
                val mlKitText = awaitMlKitText(mlKitImage)
                val extraWarnings = quality.warnings.toMutableList()
                val rawDoc = mapMlKitTextToDocument(
                    text = mlKitText,
                    preprocessed = preprocessed,
                    extraWarnings = extraWarnings
                )

                val mathResult = postProcessor.process(
                    document = rawDoc,
                    extraImageWarnings = extraWarnings
                )
                val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L

                if (mathResult.reconstructedExpression.isBlank()) {
                    RecognitionOutcome.NoMathDetected(
                        reason = "No mathematical expression was detected. Try cropping tightly around the equation in good light.",
                        qualityReport = quality,
                        processingTimeMs = elapsedMs
                    )
                } else {
                    RecognitionOutcome.Recognized(
                        RecognizedQuestion(
                            extractedText = mathResult.rawRecognizedText,
                            normalizedCandidate = mathResult.reconstructedExpression,
                            confidence = mathResult.averageConfidence,
                            ocrResult = mathResult,
                            qualityReport = quality,
                            processingTimeMs = elapsedMs
                        )
                    )
                }
            } catch (e: Exception) {
                RecognitionOutcome.Error(
                    reason = e.message ?: "Offline OCR failed while analyzing the image."
                )
            } finally {
                preprocessed?.enhancedBitmap?.recycle()
                if (cropped != null && cropped !== decoded) cropped.recycle()
                decoded.recycle()
            }
        }

    private suspend fun awaitMlKitText(inputImage: InputImage): Text =
        suspendCancellableCoroutine { cont ->
            getOrCreateRecognizer().process(inputImage)
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result)
                }
                .addOnFailureListener { error ->
                    if (cont.isActive) cont.resumeWithException(error)
                }
        }

    private fun mapMlKitTextToDocument(
        text: Text,
        preprocessed: PreprocessedOcrBitmap,
        extraWarnings: MutableList<OcrWarning>
    ): OcrRawDocument {
        val gray = preprocessed.grayLuminance
        val imgW = preprocessed.widthPx
        val imgH = preprocessed.heightPx
        val inkThreshold = preprocessed.inkThreshold
        val bars = preprocessed.horizontalBars
        var correctedPlusCount = 0

        val lines = mutableListOf<OcrLine>()
        for (block in text.textBlocks) {
            for (line in block.lines) {
                val elements = line.elements.map { elem ->
                    val isIsolatedSingleChar = elem.text.trim().length == 1
                    val symbols = if (elem.symbols.isNotEmpty()) {
                        elem.symbols.map { sym ->
                            val refined = ImagePreprocessor.refineOcrGlyph(
                                text = sym.text,
                                rawBox = sym.boundingBox.toOcrBox(),
                                isIsolatedSingleCharElement = isIsolatedSingleChar && elem.symbols.size == 1,
                                gray = gray,
                                imgW = imgW,
                                imgH = imgH,
                                inkThreshold = inkThreshold,
                                horizontalBars = bars
                            )
                            if (refined.correctedToPlus) correctedPlusCount++
                            OcrSymbol(
                                text = refined.text,
                                box = refined.tightenedBox,
                                confidence = sym.confidence.takeIf { !it.isNaN() && it > 0f }
                            )
                        }
                    } else {
                        emptyList()
                    }
                    val elemText = if (symbols.isNotEmpty()) {
                        symbols.joinToString("") { it.text }
                    } else {
                        val refinedElem = ImagePreprocessor.refineOcrGlyph(
                            text = elem.text,
                            rawBox = elem.boundingBox.toOcrBox(),
                            isIsolatedSingleCharElement = isIsolatedSingleChar,
                            gray = gray,
                            imgW = imgW,
                            imgH = imgH,
                            inkThreshold = inkThreshold,
                            horizontalBars = bars
                        )
                        if (refinedElem.correctedToPlus) correctedPlusCount++
                        refinedElem.text
                    }
                    OcrElement(
                        text = elemText,
                        box = elem.boundingBox.toOcrBox(),
                        confidence = elem.confidence.takeIf { !it.isNaN() && it > 0f },
                        symbols = symbols
                    )
                }
                val rebuiltLineText = if (elements.isNotEmpty()) {
                    elements.joinToString(" ") { it.text }
                } else {
                    line.text
                }
                lines.add(
                    OcrLine(
                        text = rebuiltLineText,
                        box = line.boundingBox.toOcrBox(),
                        confidence = line.confidence.takeIf { !it.isNaN() && it > 0f },
                        elements = elements
                    )
                )
            }
        }
        if (correctedPlusCount > 0) {
            extraWarnings.add(
                OcrWarning(
                    code = OcrWarningCode.PLUS_OPERATOR_RECONSTRUCTED,
                    message = "Verified '+' operator from symmetric cross-stroke geometry — please confirm.",
                    severity = OcrWarningSeverity.INFO
                )
            )
        }
        return OcrRawDocument(
            lines = lines,
            imageWidth = imgW,
            imageHeight = imgH,
            horizontalBars = bars
        )
    }

    private fun Rect?.toOcrBox(): OcrBox {
        if (this == null) return OcrBox(0f, 0f, 0f, 0f)
        return OcrBox(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())
    }
}
