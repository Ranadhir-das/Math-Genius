package com.mathgenius.app.ui.designsystem.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mathgenius.app.ui.designsystem.theme.MathGeniusSpacing
import com.mathgenius.app.ui.designsystem.theme.MathGeniusThemeTokens
import com.mathgenius.math.geometry.GeometryDiagramData
import com.mathgenius.math.geometry.Point2D
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Lightweight interactive native Jetpack Compose Canvas renderer for structured
 * [GeometryDiagramData].
 *
 * Features:
 * - Auto-fitted mathematical coordinate viewport (preserves aspect ratio & circles)
 * - Optional Cartesian grid + X/Y axes with numeric ticks
 * - Polygons, circles, sectors, solid/dashed line segments, angle arcs, 90° right-angle squares,
 *   vertices, and readable dimension labels
 * - Step-synchronized highlighting via [activeStepNumber] and distinct unknown-quantity accenting
 * - Pinch-to-zoom, drag pan, and Reset View button
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InteractiveGeometryDiagramCard(
    diagram: GeometryDiagramData,
    modifier: Modifier = Modifier,
    activeStepNumber: Int? = null,
    canvasHeight: Dp = 240.dp,
    interactive: Boolean = true
) {
    val extended = MathGeniusThemeTokens.colors
    var zoom by remember(diagram) { mutableFloatStateOf(1f) }
    var pan by remember(diagram) { mutableStateOf(Offset.Zero) }
    val isTransformed = abs(zoom - 1f) > 0.02f || pan != Offset.Zero

    val primaryColor = MaterialTheme.colorScheme.primary
    val unknownColor = MaterialTheme.colorScheme.tertiary
    val neutralStroke = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
    val gridLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val axisColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
    val labelBgColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)
    val labelTextColor = MaterialTheme.colorScheme.onSurface
    val surfaceCanvasColor = MaterialTheme.colorScheme.surfaceContainerLowest

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("geometry_diagram_card"),
        shape = MaterialTheme.shapes.extraLarge,
        color = extended.cardSurface,
        border = BorderStroke(1.dp, extended.cardBorder),
        shadowElevation = 1.dp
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = diagram.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    diagram.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (interactive && isTransformed) {
                    TextButton(
                        onClick = {
                            zoom = 1f
                            pan = Offset.Zero
                        }
                    ) {
                        Text("Reset View")
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(canvasHeight)
                    .clip(MaterialTheme.shapes.large)
                    .background(surfaceCanvasColor)
                    .semantics {
                        contentDescription = "Interactive geometry diagram: ${diagram.title}"
                    }
                    .then(
                        if (interactive) {
                            Modifier.pointerInput(diagram) {
                                detectTransformGestures { _, panChange, zoomChange, _ ->
                                    val nextZoom = (zoom * zoomChange).coerceIn(0.75f, 2.75f)
                                    zoom = nextZoom
                                    val limit = 220f * nextZoom
                                    pan = Offset(
                                        x = (pan.x + panChange.x).coerceIn(-limit, limit),
                                        y = (pan.y + panChange.y).coerceIn(-limit, limit)
                                    )
                                }
                            }
                        } else {
                            Modifier
                        }
                    )
            ) {
                GeometryCanvasDrawing(
                    diagram = diagram,
                    activeStepNumber = activeStepNumber,
                    zoom = zoom,
                    pan = pan,
                    primaryColor = primaryColor,
                    unknownColor = unknownColor,
                    neutralStroke = neutralStroke,
                    gridLineColor = gridLineColor,
                    axisColor = axisColor,
                    labelBgColor = labelBgColor,
                    labelTextColor = labelTextColor,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Legend & Given / Unknown summary
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DiagramLegendDot(color = primaryColor, label = if (activeStepNumber != null) "Step $activeStepNumber focus" else "Given geometry")
                DiagramLegendDot(color = unknownColor, label = "Unknown / result")
            }

            if (diagram.givens.isNotEmpty() || !diagram.unknownLabel.isNullOrBlank()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    diagram.givens.forEach { given ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Text(
                                text = "Given: $given",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    diagram.unknownLabel?.takeIf { it.isNotBlank() }?.let { unk ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = unknownColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "Find: $unk",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = unknownColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagramLegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun GeometryCanvasDrawing(
    diagram: GeometryDiagramData,
    activeStepNumber: Int?,
    zoom: Float,
    pan: Offset,
    primaryColor: Color,
    unknownColor: Color,
    neutralStroke: Color,
    gridLineColor: Color,
    axisColor: Color,
    labelBgColor: Color,
    labelTextColor: Color,
    modifier: Modifier = Modifier
) {
    val bounds = remember(diagram) { computeWorldBounds(diagram) }
    val textPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val tickPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
        }
    }
    val pillBgPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
    }
    val polygonPath = remember { Path() }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f) }

    Canvas(modifier = modifier) {
        val pad = 34.dp.toPx()
        val availW = (size.width - pad * 2f).coerceAtLeast(40f)
        val availH = (size.height - pad * 2f).coerceAtLeast(40f)

        val worldW = (bounds.maxX - bounds.minX).coerceAtLeast(1e-3)
        val worldH = (bounds.maxY - bounds.minY).coerceAtLeast(1e-3)
        val baseScale = minOf(availW / worldW.toFloat(), availH / worldH.toFloat())
        val scale = baseScale * zoom

        val worldCx = (bounds.minX + bounds.maxX) / 2.0
        val worldCy = (bounds.minY + bounds.maxY) / 2.0
        val screenCx = size.width / 2f + pan.x
        val screenCy = size.height / 2f + pan.y

        fun toScreen(pt: Point2D): Offset = Offset(
            x = screenCx + ((pt.x - worldCx) * scale).toFloat(),
            y = screenCy - ((pt.y - worldCy) * scale).toFloat()
        )

        textPaint.color = labelTextColor.toArgb()
        textPaint.textSize = 11.5.dp.toPx()
        tickPaint.color = axisColor.toArgb()
        tickPaint.textSize = 9.5.dp.toPx()
        pillBgPaint.color = labelBgColor.toArgb()

        fun drawTagText(text: String, center: Offset, accentColor: Color = labelTextColor) {
            textPaint.color = accentColor.toArgb()
            val textW = textPaint.measureText(text)
            val fm = textPaint.fontMetrics
            val textH = fm.descent - fm.ascent
            val padX = 5.dp.toPx()
            val padY = 2.5.dp.toPx()
            val left = (center.x - textW / 2f - padX).coerceIn(4f, (size.width - textW - padX * 2f - 4f).coerceAtLeast(4f))
            val top = (center.y - textH / 2f - padY).coerceIn(4f, (size.height - textH - padY * 2f - 4f).coerceAtLeast(4f))
            val right = left + textW + padX * 2f
            val bottom = top + textH + padY * 2f
            drawContext.canvas.nativeCanvas.drawRoundRect(left, top, right, bottom, 6f, 6f, pillBgPaint)
            val baseline = top + padY - fm.ascent
            drawContext.canvas.nativeCanvas.drawText(text, (left + right) / 2f, baseline, textPaint)
        }

        // 1. Optional Coordinate Grid & Axes
        diagram.coordinateGrid?.let { grid ->
            val step = chooseGridStep(maxOf(grid.maxX - grid.minX, grid.maxY - grid.minY))
            if (grid.showGrid) {
                var gx = ceil(grid.minX / step) * step
                while (gx <= grid.maxX + 1e-6) {
                    val p1 = toScreen(Point2D(gx, grid.minY))
                    val p2 = toScreen(Point2D(gx, grid.maxY))
                    drawLine(gridLineColor, p1, p2, strokeWidth = 1.dp.toPx())
                    gx += step
                }
                var gy = ceil(grid.minY / step) * step
                while (gy <= grid.maxY + 1e-6) {
                    val p1 = toScreen(Point2D(grid.minX, gy))
                    val p2 = toScreen(Point2D(grid.maxX, gy))
                    drawLine(gridLineColor, p1, p2, strokeWidth = 1.dp.toPx())
                    gy += step
                }
            }
            if (grid.showAxes) {
                if (0.0 in grid.minY..grid.maxY) {
                    val xStart = toScreen(Point2D(grid.minX, 0.0))
                    val xEnd = toScreen(Point2D(grid.maxX, 0.0))
                    drawLine(axisColor, xStart, xEnd, strokeWidth = 1.6.dp.toPx())
                    var tx = ceil(grid.minX / step) * step
                    while (tx <= grid.maxX + 1e-6) {
                        if (abs(tx) > 1e-6) {
                            val tp = toScreen(Point2D(tx, 0.0))
                            drawContext.canvas.nativeCanvas.drawText(
                                formatTick(tx),
                                tp.x,
                                (tp.y + 12.dp.toPx()).coerceAtMost(size.height - 4f),
                                tickPaint
                            )
                        }
                        tx += step
                    }
                }
                if (0.0 in grid.minX..grid.maxX) {
                    val yStart = toScreen(Point2D(0.0, grid.minY))
                    val yEnd = toScreen(Point2D(0.0, grid.maxY))
                    drawLine(axisColor, yStart, yEnd, strokeWidth = 1.6.dp.toPx())
                    var ty = ceil(grid.minY / step) * step
                    while (ty <= grid.maxY + 1e-6) {
                        if (abs(ty) > 1e-6) {
                            val tp = toScreen(Point2D(0.0, ty))
                            drawContext.canvas.nativeCanvas.drawText(
                                formatTick(ty),
                                (tp.x - 11.dp.toPx()).coerceAtLeast(12f),
                                tp.y + 3.dp.toPx(),
                                tickPaint
                            )
                        }
                        ty += step
                    }
                }
            }
        }

        // 2. Filled Polygons (reusing cached Path to avoid per-frame allocations)
        diagram.polygons.forEach { poly ->
            if (poly.vertices.size >= 3 && poly.fillTint) {
                val highlighted = activeStepNumber != null && activeStepNumber in poly.highlightStepIds
                polygonPath.reset()
                val first = toScreen(poly.vertices.first())
                polygonPath.moveTo(first.x, first.y)
                for (i in 1 until poly.vertices.size) {
                    val pt = toScreen(poly.vertices[i])
                    polygonPath.lineTo(pt.x, pt.y)
                }
                polygonPath.close()
                drawPath(
                    path = polygonPath,
                    color = primaryColor.copy(alpha = if (highlighted) 0.22f else 0.10f)
                )
            }
        }

        // 3. Filled Sectors
        diagram.sectors.forEach { sec ->
            val center = toScreen(sec.center)
            val rPx = (sec.radius * scale).toFloat()
            val highlighted = activeStepNumber != null && activeStepNumber in sec.highlightStepIds
            drawArc(
                color = unknownColor.copy(alpha = if (highlighted) 0.30f else 0.18f),
                startAngle = (-sec.startAngleDeg).toFloat(),
                sweepAngle = (-sec.sweepAngleDeg).toFloat(),
                useCenter = true,
                topLeft = Offset(center.x - rPx, center.y - rPx),
                size = Size(rPx * 2f, rPx * 2f)
            )
        }

        // 4. Circles
        diagram.circles.forEach { c ->
            val center = toScreen(c.center)
            val rPx = (c.radius * scale).toFloat()
            val highlighted = activeStepNumber != null && activeStepNumber in c.highlightStepIds
            val strokeColor = when {
                c.isUnknown -> unknownColor
                highlighted -> primaryColor
                else -> neutralStroke
            }
            drawCircle(
                color = primaryColor.copy(alpha = 0.06f),
                radius = rPx,
                center = center
            )
            drawCircle(
                color = strokeColor,
                radius = rPx,
                center = center,
                style = Stroke(width = if (highlighted || c.isUnknown) 2.6.dp.toPx() else 1.8.dp.toPx())
            )
            c.label?.let { lbl ->
                drawTagText(lbl, Offset(center.x, center.y - rPx - 12.dp.toPx()), strokeColor)
            }
        }

        // 5. Angle Arcs & Right-Angle Squares
        diagram.angleArcs.forEach { arc ->
            val vScreen = toScreen(arc.vertex)
            val highlighted = activeStepNumber != null && activeStepNumber in arc.highlightStepIds
            val arcColor = when {
                arc.isUnknown -> unknownColor
                highlighted -> primaryColor
                else -> primaryColor.copy(alpha = 0.72f)
            }
            if (arc.isRightAngle) {
                val sqSize = 13.dp.toPx()
                val rad1 = Math.toRadians(arc.startAngleDeg)
                val rad2 = Math.toRadians(arc.startAngleDeg + 90.0)
                val u1 = Offset((cos(rad1) * sqSize).toFloat(), (-sin(rad1) * sqSize).toFloat())
                val u2 = Offset((cos(rad2) * sqSize).toFloat(), (-sin(rad2) * sqSize).toFloat())
                val p1 = vScreen + u1
                val p2 = vScreen + u1 + u2
                val p3 = vScreen + u2
                drawLine(arcColor, p1, p2, strokeWidth = 1.8.dp.toPx())
                drawLine(arcColor, p2, p3, strokeWidth = 1.8.dp.toPx())
            } else {
                val arcRadius = 22.dp.toPx()
                drawArc(
                    color = arcColor.copy(alpha = 0.18f),
                    startAngle = (-arc.startAngleDeg).toFloat(),
                    sweepAngle = (-arc.sweepAngleDeg).toFloat(),
                    useCenter = true,
                    topLeft = Offset(vScreen.x - arcRadius, vScreen.y - arcRadius),
                    size = Size(arcRadius * 2f, arcRadius * 2f)
                )
                drawArc(
                    color = arcColor,
                    startAngle = (-arc.startAngleDeg).toFloat(),
                    sweepAngle = (-arc.sweepAngleDeg).toFloat(),
                    useCenter = false,
                    topLeft = Offset(vScreen.x - arcRadius, vScreen.y - arcRadius),
                    size = Size(arcRadius * 2f, arcRadius * 2f),
                    style = Stroke(width = if (highlighted || arc.isUnknown) 2.4.dp.toPx() else 1.7.dp.toPx())
                )
                arc.label?.let { lbl ->
                    val midAngle = Math.toRadians(arc.startAngleDeg + arc.sweepAngleDeg / 2.0)
                    val labelDist = 38.dp.toPx()
                    val pos = Offset(
                        x = vScreen.x + (cos(midAngle) * labelDist).toFloat(),
                        y = vScreen.y - (sin(midAngle) * labelDist).toFloat()
                    )
                    drawTagText(lbl, pos, arcColor)
                }
            }
        }

        // 6. Line Segments & Dimension Labels
        diagram.segments.forEach { seg ->
            val p1 = toScreen(seg.from)
            val p2 = toScreen(seg.to)
            val highlighted = activeStepNumber != null && activeStepNumber in seg.highlightStepIds
            val segColor = when {
                seg.isUnknown -> unknownColor
                highlighted -> primaryColor
                else -> neutralStroke
            }
            val width = when {
                seg.isUnknown || highlighted -> 3.0.dp.toPx()
                seg.isDashed -> 1.6.dp.toPx()
                else -> 2.0.dp.toPx()
            }
            drawLine(
                color = segColor,
                start = p1,
                end = p2,
                strokeWidth = width,
                cap = StrokeCap.Round,
                pathEffect = if (seg.isDashed) dashEffect else null
            )
            seg.label?.let { lbl ->
                val mid = Offset((p1.x + p2.x) / 2f, (p1.y + p2.y) / 2f)
                val dx = p2.x - p1.x
                val dy = p2.y - p1.y
                val len = hypot(dx, dy).coerceAtLeast(1f)
                val nx = -dy / len
                val ny = dx / len
                val offsetPos = Offset(mid.x + nx * 13.dp.toPx(), mid.y + ny * 13.dp.toPx())
                drawTagText(lbl, offsetPos, segColor)
            }
        }

        // 7. Vertices & Labeled Points
        diagram.points.forEach { pt ->
            val pos = toScreen(Point2D(pt.x, pt.y))
            val highlighted = activeStepNumber != null && activeStepNumber in pt.highlightStepIds
            val ptColor = when {
                pt.isUnknown -> unknownColor
                highlighted -> primaryColor
                else -> primaryColor
            }
            drawCircle(
                color = surfaceDotBorder(labelBgColor),
                radius = 5.5.dp.toPx(),
                center = pos
            )
            drawCircle(
                color = ptColor,
                radius = 4.dp.toPx(),
                center = pos
            )
            if (pt.label.isNotBlank()) {
                drawTagText(pt.label, Offset(pos.x, pos.y - 14.dp.toPx()), ptColor)
            }
        }
    }
}

private fun surfaceDotBorder(color: Color): Color = color.copy(alpha = 1f)

private data class WorldBounds(val minX: Double, val maxX: Double, val minY: Double, val maxY: Double)

private fun computeWorldBounds(diagram: GeometryDiagramData): WorldBounds {
    diagram.coordinateGrid?.let { g ->
        return WorldBounds(g.minX, g.maxX, g.minY, g.maxY)
    }
    val xs = mutableListOf<Double>()
    val ys = mutableListOf<Double>()
    diagram.points.forEach { xs.add(it.x); ys.add(it.y) }
    diagram.segments.forEach {
        xs.add(it.from.x); ys.add(it.from.y)
        xs.add(it.to.x); ys.add(it.to.y)
    }
    diagram.polygons.forEach { poly ->
        poly.vertices.forEach { xs.add(it.x); ys.add(it.y) }
    }
    diagram.circles.forEach { c ->
        xs.add(c.center.x - c.radius); xs.add(c.center.x + c.radius)
        ys.add(c.center.y - c.radius); ys.add(c.center.y + c.radius)
    }
    diagram.sectors.forEach { s ->
        xs.add(s.center.x - s.radius); xs.add(s.center.x + s.radius)
        ys.add(s.center.y - s.radius); ys.add(s.center.y + s.radius)
    }
    if (xs.isEmpty() || ys.isEmpty()) return WorldBounds(-4.0, 4.0, -4.0, 4.0)
    val minX = xs.min()
    val maxX = xs.max()
    val minY = ys.min()
    val maxY = ys.max()
    val padX = ((maxX - minX) * 0.16).coerceAtLeast(0.6)
    val padY = ((maxY - minY) * 0.16).coerceAtLeast(0.6)
    return WorldBounds(minX - padX, maxX + padX, minY - padY, maxY + padY)
}

private fun chooseGridStep(span: Double): Double = when {
    span <= 10.0 -> 1.0
    span <= 25.0 -> 2.0
    span <= 60.0 -> 5.0
    else -> 10.0
}

private fun formatTick(v: Double): String {
    val r = Math.round(v)
    return if (abs(v - r) < 1e-6) r.toString() else "%.1f".format(v)
}
