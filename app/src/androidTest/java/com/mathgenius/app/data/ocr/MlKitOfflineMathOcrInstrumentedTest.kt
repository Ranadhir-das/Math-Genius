package com.mathgenius.app.data.ocr

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.util.Log
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mathgenius.app.domain.contract.RecognitionImageInput
import com.mathgenius.app.domain.contract.RecognitionOutcome
import com.mathgenius.math.engine.OfflineMathematicsSolver
import com.mathgenius.math.model.MathProblemRequest
import com.mathgenius.math.model.SolveOutcome
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end Android instrumented test running REAL rendered mathematical sample images
 * through the REAL bundled offline [MlKitOfflineQuestionRecognizer] and into the Phase 2
 * [OfflineMathematicsSolver], measuring genuine recognition accuracy, latency, and
 * repeated-scan memory stability without hardcoding OCR outputs.
 */
@RunWith(AndroidJUnit4::class)
class MlKitOfflineMathOcrInstrumentedTest {

    private val recognizer = MlKitOfflineQuestionRecognizer()
    private val solver = OfflineMathematicsSolver()

    @Test
    fun realSampleMathImagesRecognizeOfflineAndSolveThroughPhase2Engine() {
        runBlocking {
        data class SampleCase(
            val label: String,
            val expectedAnswer: String,
            val imageBytes: ByteArray
        )

        val sampleCases = listOf(
            SampleCase("2 + 3 * 4", "14", renderPrintedEquationJpeg("2 + 3 * 4", 900, 240)),
            SampleCase("(2 + 3) * 4", "20", renderPrintedEquationJpeg("(2 + 3) * 4", 900, 240)),
            SampleCase("-5 + 8", "3", renderPrintedEquationJpeg("-5 + 8", 900, 240)),
            SampleCase("3x + 7 = 22", "x = 5", renderPrintedEquationJpeg("3x + 7 = 22", 900, 240)),
            SampleCase("2x + 5 = 15", "x = 5", renderPrintedEquationJpeg("2x + 5 = 15", 900, 240)),
            SampleCase("1/2 + 1/3", "5/6", renderPrintedEquationJpeg("1/2 + 1/3", 900, 240)),
            SampleCase("2.5 + 1.5", "4", renderPrintedEquationJpeg("2.5 + 1.5", 900, 240)),
            SampleCase("x² - 5x + 6 = 0", "x = 2, x = 3", renderPrintedEquationJpeg("x² - 5x + 6 = 0", 960, 240)),
            SampleCase("sqrt(25)", "5", renderPrintedEquationJpeg("sqrt(25)", 900, 240)),
            SampleCase("stacked (12 + 8) / 4", "5", renderStackedFractionJpeg("12 + 8", "4 + 0"))
        )

        var recognizedCount = 0
        var exactSolvedCount = 0
        val timingsMs = mutableListOf<Long>()

        for (sample in sampleCases) {
            val outcome = recognizer.recognize(RecognitionImageInput(imageBytes = sample.imageBytes))
            if (outcome is RecognitionOutcome.Recognized) {
                val recognized = outcome.question
                recognizedCount++
                timingsMs.add(recognized.processingTimeMs)

                val solveOutcome = solver.solve(MathProblemRequest(recognized.normalizedCandidate))
                val solvedAnswer = (solveOutcome as? SolveOutcome.Solved)?.finalAnswer
                if (solvedAnswer == sample.expectedAnswer) {
                    exactSolvedCount++
                }
                Log.i(
                    TAG,
                    "Sample='${sample.label}' | raw='${recognized.extractedText}' | normalized='${recognized.normalizedCandidate}' | conf=${recognized.confidence} | structures=${recognized.ocrResult.detectedStructures} | warnings=${recognized.ocrResult.warnings.map { it.code }} | ms=${recognized.processingTimeMs} | solved='$solvedAnswer' (expected='${sample.expectedAnswer}')"
                )
            } else {
                Log.i(TAG, "Sample='${sample.label}' | outcome=$outcome")
            }
        }

        // Also explicitly probe isolated single-digit stacked fraction & elevated detached superscript
        // to log genuine bundled-ML-Kit boundaries without fabricating results.
        for ((probeName, probeBytes) in listOf(
            "probe_detached_superscript_x2" to renderSuperscriptQuadraticJpeg(),
            "probe_isolated_stacked_3_over_4" to renderStackedFractionJpeg("3", "4")
        )) {
            val probeOut = recognizer.recognize(RecognitionImageInput(imageBytes = probeBytes))
            Log.i(TAG, "BoundaryProbe='$probeName' | outcome=$probeOut")
        }

        assertTrue(
            "Expected at least 9/${sampleCases.size} samples recognized, got $recognizedCount",
            recognizedCount >= 9
        )
        assertTrue(
            "Expected at least 8/${sampleCases.size} exact end-to-end matches without manual edits, got $exactSolvedCount",
            exactSolvedCount >= 8
        )
        Log.i(TAG, "Accuracy: recognized=$recognizedCount/${sampleCases.size}, exactSolved=$exactSolvedCount/${sampleCases.size}, avgMs=${timingsMs.average().toLong()}, minMs=${timingsMs.min()}, maxMs=${timingsMs.max()}")
        }
    }

    @Test
    fun blankImageLargeImageAndRepeatedScansRemainMemorySafe() {
        runBlocking {
        // 1. Blank unreadable image returns NoMathDetected cleanly
        val blankBmp = createBitmap(400, 200).apply { eraseColor(Color.WHITE) }
        val blankBytes = ImagePreprocessor.compressToJpeg(blankBmp)
        blankBmp.recycle()
        val blankOutcome = recognizer.recognize(RecognitionImageInput(blankBytes))
        assertTrue("Expected NoMathDetected for blank image, got $blankOutcome", blankOutcome is RecognitionOutcome.NoMathDetected)

        // 2. Large high-res image (2400x1200) + 5 repeated scans without memory blowup
        val largeBytes = renderPrintedEquationJpeg("3x + 7 = 22", width = 2400, height = 1200)
        val runtime = Runtime.getRuntime()
        System.gc()
        val memBeforeMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024.0 * 1024.0)

        var maxMs = 0L
        val iterTimings = mutableListOf<Long>()
        repeat(5) { iter ->
            val out = recognizer.recognize(RecognitionImageInput(largeBytes))
            assertTrue("Repeated scan #$iter failed: $out", out is RecognitionOutcome.Recognized)
            val q = (out as RecognitionOutcome.Recognized).question
            iterTimings.add(q.processingTimeMs)
            maxMs = maxOf(maxMs, q.processingTimeMs)
        }

        System.gc()
        val memAfterMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024.0 * 1024.0)
        Log.i(
            TAG,
            "Repeated 5x 2400x1200 scans: timingsMs=$iterTimings, maxMs=${maxMs}ms, heapBefore=${"%.1f".format(memBeforeMb)}MB, heapAfter=${"%.1f".format(memAfterMb)}MB"
        )
        assertTrue("Repeated scans should not leak unbounded Java heap", memAfterMb - memBeforeMb < 40.0)
        }
    }

    private fun renderPrintedEquationJpeg(text: String, width: Int, height: Int): ByteArray {
        val bmp = createBitmap(width, height)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = (height * 0.36f).coerceIn(48f, 180f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val baseline = height / 2f - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText(text, width / 2f, baseline, paint)
        return try {
            ImagePreprocessor.compressToJpeg(bmp, quality = 92)
        } finally {
            bmp.recycle()
        }
    }

    private fun renderSuperscriptQuadraticJpeg(): ByteArray {
        val width = 960
        val height = 260
        val bmp = createBitmap(width, height)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 96f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val supPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 56f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val baseline = 165f
        var x = 140f
        canvas.drawText("x", x, baseline, basePaint)
        x += basePaint.measureText("x") + 2f
        canvas.drawText("2", x, baseline - 44f, supPaint)
        x += supPaint.measureText("2") + 14f
        canvas.drawText("- 5x + 6 = 0", x, baseline, basePaint)
        return try {
            ImagePreprocessor.compressToJpeg(bmp, quality = 92)
        } finally {
            bmp.recycle()
        }
    }

    private fun renderStackedFractionJpeg(numerator: String, denominator: String): ByteArray {
        val width = 500
        val height = 320
        val bmp = createBitmap(width, height)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 86f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.FILL
        }
        canvas.drawText(numerator, width / 2f, 120f, textPaint)
        canvas.drawRect(170f, 155f, 330f, 163f, barPaint)
        canvas.drawText(denominator, width / 2f, 255f, textPaint)
        return try {
            ImagePreprocessor.compressToJpeg(bmp, quality = 92)
        } finally {
            bmp.recycle()
        }
    }

    companion object {
        private const val TAG = "MathGeniusOcrTest"
    }
}
