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
}
