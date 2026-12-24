package com.mathgenius.app.data.ocr

import android.graphics.Bitmap
import android.graphics.Color
import com.mathgenius.app.domain.contract.ImageQualityIssue
import com.mathgenius.app.domain.contract.NormalizedCropRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ImagePreprocessorTest {

    @Test
    fun boundedDecodeDownscalesLargeImageAndRespectsRotationAndCrop() {
        val large = Bitmap.createBitmap(2400, 1200, Bitmap.Config.ARGB_8888)
        large.eraseColor(Color.WHITE)
        val bytes = ImagePreprocessor.compressToJpeg(large, quality = 85)
        large.recycle()

        val decoded = ImagePreprocessor.decodeBoundedFromBytes(
            bytes = bytes,
            maxEdgePx = 800,
            rotationDegrees = 90
        )
        assertNotNull(decoded)
        // After 90-degree rotation, width & height swap and longest edge <= 800
        assertTrue(decoded!!.height <= 800)
        assertTrue(decoded.width <= 400)

        val cropped = ImagePreprocessor.cropBitmap(
            decoded,
            NormalizedCropRect(0.25f, 0.25f, 0.75f, 0.75f)
        )
        assertEquals((decoded.width / 2).toDouble(), cropped.width.toDouble(), 2.0)
        assertEquals((decoded.height / 2).toDouble(), cropped.height.toDouble(), 2.0)

        cropped.recycle()
        decoded.recycle()
    }

    @Test
    fun qualityValidationFlagsBlankDarkAndTooSmallImages() {
        val tiny = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888)
        val tinyReport = ImagePreprocessor.assessImageQuality(tiny)
        assertTrue(ImageQualityIssue.TOO_SMALL in tinyReport.issues)
        assertFalse(tinyReport.isReadable)
        tiny.recycle()

        val flatWhite = Bitmap.createBitmap(200, 120, Bitmap.Config.ARGB_8888)
        flatWhite.eraseColor(Color.WHITE)
        val blankReport = ImagePreprocessor.assessImageQuality(flatWhite)
        assertTrue(ImageQualityIssue.LOW_CONTRAST in blankReport.issues)
        assertFalse(blankReport.isReadable)
        flatWhite.recycle()

        val dark = Bitmap.createBitmap(200, 120, Bitmap.Config.ARGB_8888)
        dark.eraseColor(Color.rgb(10, 10, 10))
        val darkReport = ImagePreprocessor.assessImageQuality(dark)
        assertTrue(ImageQualityIssue.TOO_DARK in darkReport.issues)
        dark.recycle()
    }

    @Test
    fun preprocessEnhancesContrastToGrayscaleAndDetectsHorizontalFractionBar() {
        val w = 300
        val h = 160
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(w * h) { Color.rgb(225, 225, 220) }
        val ink = Color.rgb(40, 40, 45)
        fun fillRect(x0: Int, y0: Int, x1: Int, y1: Int) {
            for (y in y0 until y1) {
                val row = y * w
                for (x in x0 until x1) pixels[row + x] = ink
            }
        }
        // Draw crisp numerator block, horizontal fraction bar at y=78..82, and denominator block
        fillRect(120, 30, 175, 55)
        fillRect(80, 78, 220, 82)
        fillRect(130, 100, 165, 125)
        bmp.setPixels(pixels, 0, w, 0, 0, w, h)

        val result = ImagePreprocessor.preprocessForOcr(bmp)
        try {
            assertTrue(
                "Expected readable report, issues=${result.qualityReport.issues}",
                result.qualityReport.isReadable
            )
            assertEquals(w, result.enhancedBitmap.width)
            assertEquals(h, result.enhancedBitmap.height)
            // Verify grayscale output (R == G == B)
            val samplePx = result.enhancedBitmap.getPixel(10, 10)
            assertEquals(Color.red(samplePx), Color.green(samplePx))
            assertEquals(Color.green(samplePx), Color.blue(samplePx))
            // Verify horizontal fraction bar was detected around y=80
            assertTrue(
                "Expected horizontal bar hint near y=80, found ${result.horizontalBars}",
                result.horizontalBars.any { it.box.centerY in 72f..88f && it.box.width >= 100f }
            )
        } finally {
            result.enhancedBitmap.recycle()
            bmp.recycle()
        }
    }

    @Test
    fun refinesTiltedVinculumTightInkBoxesAndDisambiguatesPlusFromDigitFour() {
        val w = 400
        val h = 180
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(w * h) { Color.rgb(210, 210, 205) }
        val ink = Color.rgb(35, 35, 40)

        fun fillRect(x0: Int, y0: Int, x1: Int, y1: Int) {
            for (y in y0.coerceAtLeast(0) until y1.coerceAtMost(h)) {
                val row = y * w
                for (x in x0.coerceAtLeast(0) until x1.coerceAtMost(w)) pixels[row + x] = ink
            }
        }

        // 1. Draw a slightly tilted (~2°) square-root vinculum overbar across x=120..380, y=28..35
        for (x in 120 until 380) {
            val y = 34 - ((x - 120) * 6) / 260
            fillRect(x, y, x + 1, y + 4)
        }

        // 2. Draw base digit '3' (y=60..120) and raised smaller superscript '2' (y=52..92) below the bar
        fillRect(140, 60, 172, 120)
        fillRect(182, 52, 204, 92)

        // 3. Draw a symmetric mathematical '+' cross at x=230..280, y=68..118 (empty 4 corners!)
        fillRect(230, 89, 280, 97) // horizontal arm
        fillRect(251, 68, 259, 118) // vertical arm

        // 4. Draw an actual digit '4' at x=310..356, y=60..120 (heavy ink in top-right & bottom-right corners)
        fillRect(344, 60, 352, 120) // right vertical stem
        fillRect(310, 96, 356, 104) // low crossbar
        for (k in 0 until 36) {
            fillRect(344 - k, 60 + k, 350 - k, 66 + k) // diagonal stroke
        }

        bmp.setPixels(pixels, 0, w, 0, 0, w, h)
        val pre = ImagePreprocessor.preprocessForOcr(bmp)
        try {
            // Tilted vinculum overbar must be detected
            assertTrue(
                "Expected tilted vinculum bar in ${pre.horizontalBars}",
                pre.horizontalBars.any { it.box.width >= 200f && it.box.centerY in 25f..42f }
            )

            // Tightening ML Kit's sloppy full-line boxes (y=26..126) must strip the overbar and reveal raised superscript
            val refinedBase = ImagePreprocessor.refineOcrGlyph(
                text = "3",
                rawBox = com.mathgenius.math.ocr.OcrBox(136f, 26f, 176f, 126f),
                isIsolatedSingleCharElement = false,
                gray = pre.grayLuminance,
                imgW = pre.widthPx,
                imgH = pre.heightPx,
                inkThreshold = pre.inkThreshold,
                horizontalBars = pre.horizontalBars
            )
            val refinedSuper = ImagePreprocessor.refineOcrGlyph(
                text = "2",
                rawBox = com.mathgenius.math.ocr.OcrBox(178f, 26f, 208f, 126f),
                isIsolatedSingleCharElement = false,
                gray = pre.grayLuminance,
                imgW = pre.widthPx,
                imgH = pre.heightPx,
                inkThreshold = pre.inkThreshold,
                horizontalBars = pre.horizontalBars
            )
            assertTrue(
                "Expected tightened superscript height (${refinedSuper.tightenedBox.height}) <= 0.80 * base (${refinedBase.tightenedBox.height})",
                refinedSuper.tightenedBox.height <= refinedBase.tightenedBox.height * 0.80f
            )
            assertTrue(
                "Expected tightened superscript bottom (${refinedSuper.tightenedBox.bottom}) clearly higher than base (${refinedBase.tightenedBox.bottom})",
                refinedSuper.tightenedBox.bottom < refinedBase.tightenedBox.bottom - 18f
            )

            // Isolated '+' misread by ML Kit as '4' MUST be corrected to '+'
            val correctedPlus = ImagePreprocessor.refineOcrGlyph(
                text = "4",
                rawBox = com.mathgenius.math.ocr.OcrBox(226f, 64f, 284f, 122f),
                isIsolatedSingleCharElement = true,
                gray = pre.grayLuminance,
                imgW = pre.widthPx,
                imgH = pre.heightPx,
                inkThreshold = pre.inkThreshold,
                horizontalBars = pre.horizontalBars
            )
            assertEquals("+", correctedPlus.text)
            assertTrue(correctedPlus.correctedToPlus)

            // Genuine digit '4' MUST remain '4' (zero false positives)
            val realFour = ImagePreprocessor.refineOcrGlyph(
                text = "4",
                rawBox = com.mathgenius.math.ocr.OcrBox(306f, 56f, 360f, 124f),
                isIsolatedSingleCharElement = true,
                gray = pre.grayLuminance,
                imgW = pre.widthPx,
                imgH = pre.heightPx,
                inkThreshold = pre.inkThreshold,
                horizontalBars = pre.horizontalBars
            )
            assertEquals("4", realFour.text)
            assertFalse(realFour.correctedToPlus)
        } finally {
            pre.enhancedBitmap.recycle()
            bmp.recycle()
        }
    }
}
