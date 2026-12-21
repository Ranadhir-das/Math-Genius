package com.mathgenius.app.ui.designsystem.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mathgenius.app.ui.designsystem.theme.MathGeniusSpacing
import com.mathgenius.app.ui.designsystem.theme.MathGeniusThemeTokens
import com.mathgenius.math.geometry.NumberLineData
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Lightweight native Jetpack Compose Canvas renderer for inequality [NumberLineData].
 * Displays open (○) vs closed (●) endpoint circles, shaded solution rays/segments, and interval notation.
 */
@Composable
fun NumberLineCard(
    numberLine: NumberLineData,
    modifier: Modifier = Modifier
) {
    val extended = MathGeniusThemeTokens.colors
    val primaryColor = MaterialTheme.colorScheme.primary
    val axisColor = MaterialTheme.colorScheme.onSurfaceVariant
    val bgColor = MaterialTheme.colorScheme.surface
    val tickPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
        }
    }
    val boldPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val axisBounds = remember(numberLine) {
        val finiteBounds = numberLine.intervals.flatMap { listOfNotNull(it.lowerBound, it.upperBound) }
        val minVal = if (finiteBounds.isEmpty()) -5.0 else floor(finiteBounds.min() - 3.0)
        val maxVal = if (finiteBounds.isEmpty()) 5.0 else ceil(finiteBounds.max() + 3.0)
        val span = (maxVal - minVal).coerceAtLeast(4.0)
        Triple(minVal, maxVal, span)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("number_line_card"),
        shape = MaterialTheme.shapes.large,
        color = extended.cardSurface,
        border = BorderStroke(1.dp, extended.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(MathGeniusSpacing.md),
            verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Number Line (${numberLine.variable})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                MathGeniusStatusIndicator(
                    label = numberLine.intervalNotation,
                    tone = StatusTone.PHASE_INFO
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
                    .semantics {
                        contentDescription = "Number line showing ${numberLine.intervalNotation}"
                    }
            ) {
                val padX = 24.dp.toPx()
                val leftX = padX
                val rightX = size.width - padX
                val axisY = size.height * 0.48f

                val (minVal, maxVal, span) = axisBounds

                fun mapX(v: Double): Float =
                    leftX + (((v - minVal) / span).toFloat().coerceIn(0f, 1f)) * (rightX - leftX)

                // Base axis line + arrowheads
                drawLine(axisColor, Offset(leftX, axisY), Offset(rightX, axisY), strokeWidth = 2.dp.toPx())
                val arrow = 6.dp.toPx()
                drawLine(axisColor, Offset(leftX, axisY), Offset(leftX + arrow, axisY - arrow * 0.7f), strokeWidth = 2.dp.toPx())
                drawLine(axisColor, Offset(leftX, axisY), Offset(leftX + arrow, axisY + arrow * 0.7f), strokeWidth = 2.dp.toPx())
                drawLine(axisColor, Offset(rightX, axisY), Offset(rightX - arrow, axisY - arrow * 0.7f), strokeWidth = 2.dp.toPx())
                drawLine(axisColor, Offset(rightX, axisY), Offset(rightX - arrow, axisY + arrow * 0.7f), strokeWidth = 2.dp.toPx())

                // Tick marks & numbers (reusing cached Paint instances)
                val step = when {
                    span <= 10.0 -> 1.0
                    span <= 24.0 -> 2.0
                    span <= 60.0 -> 5.0
                    else -> 10.0
                }
                tickPaint.color = axisColor.toArgb()
                tickPaint.textSize = 10.dp.toPx()
                boldPaint.color = primaryColor.toArgb()
                boldPaint.textSize = 11.dp.toPx()

                var t = ceil(minVal / step) * step
                while (t <= maxVal + 1e-6) {
                    val tx = mapX(t)
                    drawLine(axisColor, Offset(tx, axisY - 4.dp.toPx()), Offset(tx, axisY + 4.dp.toPx()), strokeWidth = 1.2.dp.toPx())
                    val label = if (abs(t - Math.round(t)) < 1e-6) Math.round(t).toString() else "%.1f".format(t)
                    drawContext.canvas.nativeCanvas.drawText(label, tx, axisY + 19.dp.toPx(), tickPaint)
                    t += step
                }

                // Shaded solution interval(s)
                if (!numberLine.isEmpty) {
                    numberLine.intervals.forEach { iv ->
                        val startX = iv.lowerBound?.let(::mapX) ?: leftX
                        val endX = iv.upperBound?.let(::mapX) ?: rightX
                        drawLine(
                            color = primaryColor,
                            start = Offset(startX, axisY),
                            end = Offset(endX, axisY),
                            strokeWidth = 5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        iv.lowerBound?.let { lb ->
                            val x = mapX(lb)
                            drawCircle(color = if (iv.lowerInclusive) primaryColor else bgColor, radius = 6.dp.toPx(), center = Offset(x, axisY))
                            drawCircle(color = primaryColor, radius = 6.dp.toPx(), center = Offset(x, axisY), style = Stroke(width = 2.2.dp.toPx()))
                            val txt = if (abs(lb - Math.round(lb)) < 1e-6) Math.round(lb).toString() else "%.2f".format(lb)
                            drawContext.canvas.nativeCanvas.drawText(txt, x, axisY - 11.dp.toPx(), boldPaint)
                        }
                        iv.upperBound?.let { ub ->
                            val x = mapX(ub)
                            drawCircle(color = if (iv.upperInclusive) primaryColor else bgColor, radius = 6.dp.toPx(), center = Offset(x, axisY))
                            drawCircle(color = primaryColor, radius = 6.dp.toPx(), center = Offset(x, axisY), style = Stroke(width = 2.2.dp.toPx()))
                            val txt = if (abs(ub - Math.round(ub)) < 1e-6) Math.round(ub).toString() else "%.2f".format(ub)
                            drawContext.canvas.nativeCanvas.drawText(txt, x, axisY - 11.dp.toPx(), boldPaint)
                        }
                    }
                }
            }
        }
    }
}
