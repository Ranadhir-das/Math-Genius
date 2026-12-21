package com.mathgenius.app.ui.designsystem.icons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mathgenius.app.ui.designsystem.theme.MathGeniusThemeTokens

/**
 * Lightweight, zero-dependency vector icon set built directly as cached [ImageVector]s.
 * Avoids pulling in the multi-megabyte `material-icons-extended` artifact to keep APK size
 * and memory overhead minimal on 3GB/4GB RAM Android phones.
 */
object MathGeniusIcons {

    private fun icon(
        name: String,
        block: ImageVector.Builder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply(block).build()

    val Home: ImageVector by lazy {
        icon("Home") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 10.5f)
                lineTo(12f, 3f)
                lineTo(21f, 10.5f)
                moveTo(5.5f, 9f)
                verticalLineTo(20f)
                horizontalLineTo(18.5f)
                verticalLineTo(9f)
                moveTo(9.5f, 20f)
                verticalLineTo(14f)
                horizontalLineTo(14.5f)
                verticalLineTo(20f)
            }
        }
    }

    val Solver: ImageVector by lazy {
        icon("Solver") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                // Calculator outer frame
                moveTo(5f, 3f)
                horizontalLineTo(19f)
                verticalLineTo(21f)
                horizontalLineTo(5f)
                close()
                // Display divider
                moveTo(8f, 7.5f)
                horizontalLineTo(16f)
                // Keypad dots/operators
                moveTo(8.5f, 12.5f)
                horizontalLineTo(10.5f)
                moveTo(13.5f, 12.5f)
                horizontalLineTo(15.5f)
                moveTo(8.5f, 16.5f)
                horizontalLineTo(10.5f)
                moveTo(13.5f, 16.5f)
                horizontalLineTo(15.5f)
            }
        }
    }

    val History: ImageVector by lazy {
        icon("History") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3.5f, 12f)
                arcTo(8.5f, 8.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 6.2f, 18.2f)
                moveTo(3.5f, 7f)
                verticalLineTo(12f)
                horizontalLineTo(8f)
                moveTo(12f, 7.5f)
                verticalLineTo(12.5f)
                lineTo(15.5f, 14.5f)
            }
        }
    }

    val Formulas: ImageVector by lazy {
        icon("Formulas") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 5f)
                horizontalLineTo(11f)
                curveTo(11.6f, 5f, 12f, 5.4f, 12f, 6f)
                verticalLineTo(19f)
                curveTo(12f, 18.2f, 11.2f, 17.5f, 10.2f, 17.5f)
                horizontalLineTo(4f)
                close()
                moveTo(20f, 5f)
                horizontalLineTo(13f)
                curveTo(12.4f, 5f, 12f, 5.4f, 12f, 6f)
                verticalLineTo(19f)
                curveTo(12f, 18.2f, 12.8f, 17.5f, 13.8f, 17.5f)
                horizontalLineTo(20f)
                close()
            }
        }
    }

    val Settings: ImageVector by lazy {
        icon("Settings") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                // Inner hub circle
                moveTo(14.8f, 12f)
                arcTo(2.8f, 2.8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 9.2f, 12f)
                arcTo(2.8f, 2.8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 14.8f, 12f)
                // Outer gear body ring
                moveTo(18.2f, 12f)
                arcTo(6.2f, 6.2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 5.8f, 12f)
                arcTo(6.2f, 6.2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 18.2f, 12f)
                // Gear teeth around perimeter
                moveTo(12f, 3.2f)
                verticalLineTo(5.6f)
                moveTo(12f, 18.4f)
                verticalLineTo(20.8f)
                moveTo(3.2f, 12f)
                horizontalLineTo(5.6f)
                moveTo(18.4f, 12f)
                horizontalLineTo(20.8f)
                moveTo(5.8f, 5.8f)
                lineTo(7.5f, 7.5f)
                moveTo(16.5f, 16.5f)
                lineTo(18.2f, 18.2f)
                moveTo(18.2f, 5.8f)
                lineTo(16.5f, 7.5f)
                moveTo(7.5f, 16.5f)
                lineTo(5.8f, 18.2f)
            }
        }
    }

    val ScanQuestion: ImageVector by lazy {
        icon("ScanQuestion") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                // Viewfinder corners
                moveTo(4f, 8f)
                verticalLineTo(5f)
                horizontalLineTo(8f)
                moveTo(16f, 5f)
                horizontalLineTo(20f)
                verticalLineTo(8f)
                moveTo(20f, 16f)
                verticalLineTo(19f)
                horizontalLineTo(16f)
                moveTo(8f, 19f)
                horizontalLineTo(4f)
                verticalLineTo(16f)
                // Scan beam
                moveTo(6.5f, 12f)
                horizontalLineTo(17.5f)
            }
        }
    }

    val TypeQuestion: ImageVector by lazy {
        icon("TypeQuestion") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 6.5f)
                horizontalLineTo(21f)
                verticalLineTo(17.5f)
                horizontalLineTo(3f)
                close()
                moveTo(6.5f, 10f)
                horizontalLineTo(8f)
                moveTo(11f, 10f)
                horizontalLineTo(13f)
                moveTo(16f, 10f)
                horizontalLineTo(17.5f)
                moveTo(7.5f, 14f)
                horizontalLineTo(16.5f)
            }
        }
    }

    val ArrowBack: ImageVector by lazy {
        icon("ArrowBack") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(19f, 12f)
                horizontalLineTo(5f)
                moveTo(11f, 6f)
                lineTo(5f, 12f)
                lineTo(11f, 18f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        icon("ChevronRight") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 6f)
                lineTo(15f, 12f)
                lineTo(9f, 18f)
            }
        }
    }

    val ChevronLeft: ImageVector by lazy {
        icon("ChevronLeft") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15f, 6f)
                lineTo(9f, 12f)
                lineTo(15f, 18f)
            }
        }
    }

    val BookmarkFilled: ImageVector by lazy {
        icon("BookmarkFilled") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(6f, 4f)
                horizontalLineTo(18f)
                verticalLineTo(20f)
                lineTo(12f, 15.8f)
                lineTo(6f, 20f)
                close()
            }
        }
    }

    val BookmarkOutline: ImageVector by lazy {
        icon("BookmarkOutline") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 4f)
                horizontalLineTo(18f)
                verticalLineTo(20f)
                lineTo(12f, 15.8f)
                lineTo(6f, 20f)
                close()
            }
        }
    }

    val Delete: ImageVector by lazy {
        icon("Delete") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 7f)
                horizontalLineTo(20f)
                moveTo(9f, 7f)
                verticalLineTo(4.5f)
                horizontalLineTo(15f)
                verticalLineTo(7f)
                moveTo(6.5f, 7f)
                lineTo(7.5f, 19.5f)
                horizontalLineTo(16.5f)
                lineTo(17.5f, 7f)
                moveTo(10f, 11f)
                verticalLineTo(16f)
                moveTo(14f, 11f)
                verticalLineTo(16f)
            }
        }
    }

    val Backspace: ImageVector by lazy {
        icon("Backspace") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 6f)
                horizontalLineTo(20f)
                verticalLineTo(18f)
                horizontalLineTo(9f)
                lineTo(3.5f, 12f)
                close()
                moveTo(12f, 9.5f)
                lineTo(16.5f, 14.5f)
                moveTo(16.5f, 9.5f)
                lineTo(12f, 14.5f)
            }
        }
    }

    val Check: ImageVector by lazy {
        icon("Check") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 12.5f)
                lineTo(9.5f, 17f)
                lineTo(19f, 7.5f)
            }
        }
    }

    val Info: ImageVector by lazy {
        icon("Info") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(21f, 12f)
                arcTo(9f, 9f, 0f, isMoreThanHalf = true, isPositiveArc = true, 3f, 12f)
                arcTo(9f, 9f, 0f, isMoreThanHalf = true, isPositiveArc = true, 21f, 12f)
                moveTo(12f, 11f)
                verticalLineTo(16f)
                moveTo(12f, 8f)
                horizontalLineTo(12.01f)
            }
        }
    }

    val OfflineReady: ImageVector by lazy {
        icon("OfflineReady") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(13f, 3f)
                lineTo(6f, 13.5f)
                horizontalLineTo(12f)
                lineTo(11f, 21f)
                lineTo(18f, 10.5f)
                horizontalLineTo(12f)
                close()
            }
        }
    }

    val ThemeLight: ImageVector by lazy {
        icon("ThemeLight") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(16f, 12f)
                arcTo(4f, 4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 8f, 12f)
                arcTo(4f, 4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 16f, 12f)
                moveTo(12f, 3f)
                verticalLineTo(5f)
                moveTo(12f, 19f)
                verticalLineTo(21f)
                moveTo(3f, 12f)
                horizontalLineTo(5f)
                moveTo(19f, 12f)
                horizontalLineTo(21f)
                moveTo(5.6f, 5.6f)
                lineTo(7f, 7f)
                moveTo(17f, 17f)
                lineTo(18.4f, 18.4f)
                moveTo(18.4f, 5.6f)
                lineTo(17f, 7f)
                moveTo(7f, 17f)
                lineTo(5.6f, 18.4f)
            }
        }
    }

    val ThemeDark: ImageVector by lazy {
        icon("ThemeDark") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(19.5f, 14.5f)
                arcTo(7.5f, 7.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 9.5f, 4.5f)
                arcTo(6f, 6f, 0f, isMoreThanHalf = false, isPositiveArc = false, 19.5f, 14.5f)
                close()
            }
        }
    }

    val ThemeSystem: ImageVector by lazy {
        icon("ThemeSystem") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(20f, 12f)
                arcTo(8f, 8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 4f, 12f)
                arcTo(8f, 8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 20f, 12f)
                moveTo(12f, 4f)
                verticalLineTo(20f)
            }
        }
    }

    val Language: ImageVector by lazy {
        icon("Language") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(20.5f, 12f)
                arcTo(8.5f, 8.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 3.5f, 12f)
                arcTo(8.5f, 8.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 20.5f, 12f)
                moveTo(4f, 12f)
                horizontalLineTo(20f)
                moveTo(12f, 3.5f)
                curveTo(14.6f, 6.2f, 14.6f, 17.8f, 12f, 20.5f)
                moveTo(12f, 3.5f)
                curveTo(9.4f, 6.2f, 9.4f, 17.8f, 12f, 20.5f)
            }
        }
    }

    val FlashOn: ImageVector by lazy {
        icon("FlashOn") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(13f, 2.5f)
                lineTo(5.5f, 13f)
                horizontalLineTo(12f)
                lineTo(11f, 21.5f)
                lineTo(18.5f, 11f)
                horizontalLineTo(12f)
                close()
            }
        }
    }

    val FlashOff: ImageVector by lazy {
        icon("FlashOff") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 4f)
                lineTo(20f, 20f)
                moveTo(13f, 3f)
                lineTo(9.5f, 8f)
                moveTo(14.5f, 11f)
                horizontalLineTo(18.5f)
                lineTo(15.5f, 15.2f)
                moveTo(7.5f, 10.5f)
                lineTo(5.5f, 13f)
                horizontalLineTo(12f)
                lineTo(11f, 21f)
                lineTo(13.5f, 17.5f)
            }
        }
    }

    val Gallery: ImageVector by lazy {
        icon("Gallery") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 5f)
                horizontalLineTo(20f)
                verticalLineTo(19f)
                horizontalLineTo(4f)
                close()
                moveTo(9.5f, 9.5f)
                arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 6.5f, 9.5f)
                arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 9.5f, 9.5f)
                moveTo(4.5f, 16.5f)
                lineTo(9.5f, 12f)
                lineTo(13.5f, 15.5f)
                lineTo(16.5f, 13f)
                lineTo(19.5f, 16.5f)
            }
        }
    }

    val RotateRight: ImageVector by lazy {
        icon("RotateRight") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(20f, 12f)
                arcTo(8f, 8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 16.5f, 5.4f)
                moveTo(16.5f, 2.5f)
                verticalLineTo(6.5f)
                horizontalLineTo(12.5f)
            }
        }
    }

    val Crop: ImageVector by lazy {
        icon("Crop") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(7f, 3f)
                verticalLineTo(17f)
                horizontalLineTo(21f)
                moveTo(3f, 7f)
                horizontalLineTo(17f)
                verticalLineTo(21f)
            }
        }
    }

    val Sparkles: ImageVector by lazy {
        icon("Sparkles") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3f)
                lineTo(13.8f, 8.2f)
                lineTo(19f, 10f)
                lineTo(13.8f, 11.8f)
                lineTo(12f, 17f)
                lineTo(10.2f, 11.8f)
                lineTo(5f, 10f)
                lineTo(10.2f, 8.2f)
                close()
                moveTo(18.5f, 15.5f)
                lineTo(19.3f, 17.7f)
                lineTo(21.5f, 18.5f)
                lineTo(19.3f, 19.3f)
                lineTo(18.5f, 21.5f)
                lineTo(17.7f, 19.3f)
                lineTo(15.5f, 18.5f)
                lineTo(17.7f, 17.7f)
                close()
            }
        }
    }
}

/**
 * Custom geometric emblem placeholder for the Math Genius brand mark (Sigma + spark).
 */
@Composable
fun MathGeniusLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    val extended = MathGeniusThemeTokens.colors
    val gradient = Brush.linearGradient(
        colors = listOf(extended.heroGradientStart, extended.heroGradientEnd)
    )
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(gradient),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.62f)) {
            val w = this.size.width
            val h = this.size.height
            val sigmaPath = Path().apply {
                moveTo(w * 0.76f, h * 0.16f)
                lineTo(w * 0.20f, h * 0.16f)
                lineTo(w * 0.54f, h * 0.50f)
                lineTo(w * 0.20f, h * 0.84f)
                lineTo(w * 0.76f, h * 0.84f)
            }
            drawPath(
                path = sigmaPath,
                color = Color.White,
                style = Stroke(
                    width = w * 0.13f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
            // Small educational spark accent at upper right
            drawCircle(
                color = Color(0xFF6AE0CC),
                radius = w * 0.10f,
                center = Offset(w * 0.86f, h * 0.18f)
            )
        }
    }
}
