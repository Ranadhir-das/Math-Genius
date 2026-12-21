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
                val rawDoc = mapMlKitTextToDocument(
                    text = mlKitText,
                    imageWidth = enhanced.width,
                    imageHeight = enhanced.height,
                    horizontalBars = preprocessed.horizontalBars
                )

                val mathResult = postProcessor.process(
                    document = rawDoc,
                    extraImageWarnings = quality.warnings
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
        imageWidth: Int,
        imageHeight: Int,
        horizontalBars: List<com.mathgenius.math.ocr.HorizontalBarHint>
    ): OcrRawDocument {
        val lines = mutableListOf<OcrLine>()
        for (block in text.textBlocks) {
            for (line in block.lines) {
                val elements = line.elements.map { elem ->
                    val symbols = elem.symbols.map { sym ->
                        OcrSymbol(
                            text = sym.text,
                            box = sym.boundingBox.toOcrBox(),
                            confidence = sym.confidence.takeIf { !it.isNaN() && it > 0f }
                        )
                    }
                    OcrElement(
                        text = elem.text,
                        box = elem.boundingBox.toOcrBox(),
                        confidence = elem.confidence.takeIf { !it.isNaN() && it > 0f },
                        symbols = symbols
                    )
                }
                lines.add(
                    OcrLine(
                        text = line.text,
                        box = line.boundingBox.toOcrBox(),
                        confidence = line.confidence.takeIf { !it.isNaN() && it > 0f },
                        elements = elements
                    )
                )
            }
        }
        return OcrRawDocument(
            lines = lines,
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            horizontalBars = horizontalBars
        )
    }

    private fun Rect?.toOcrBox(): OcrBox {
        if (this == null) return OcrBox(0f, 0f, 0f, 0f)
        return OcrBox(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())
    }
}
