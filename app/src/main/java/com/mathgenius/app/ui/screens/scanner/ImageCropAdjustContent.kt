package com.mathgenius.app.ui.screens.scanner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mathgenius.app.data.ocr.ImagePreprocessor
import com.mathgenius.app.domain.contract.NormalizedCropRect
import com.mathgenius.app.ui.designsystem.components.MathGeniusPrimaryButton
import com.mathgenius.app.ui.designsystem.components.MathGeniusSecondaryButton
import com.mathgenius.app.ui.designsystem.components.MathGeniusStatusIndicator
import com.mathgenius.app.ui.designsystem.components.StatusTone
import com.mathgenius.app.ui.designsystem.icons.MathGeniusIcons
import com.mathgenius.app.ui.designsystem.theme.MathGeniusSpacing
import com.mathgenius.app.ui.viewmodel.CapturedImageData
import kotlin.math.abs

private enum class DragEdge {
    NONE, LEFT, RIGHT, TOP, BOTTOM, MOVE
}

/**
 * Interactive image review, crop, and rotation step before running offline OCR.
 */
@Composable
fun ImageCropAdjustContent(
    imageData: CapturedImageData,
    onUpdateCropRect: (NormalizedCropRect) -> Unit,
    onRotateClockwise: () -> Unit,
    onRetake: () -> Unit,
    onRecognize: () -> Unit,
    modifier: Modifier = Modifier
) {
    val decodedBitmap = remember(imageData.jpegBytes, imageData.rotationDegrees) {
        ImagePreprocessor.decodeBoundedFromBytes(
            bytes = imageData.jpegBytes,
            maxEdgePx = 1080,
            rotationDegrees = imageData.rotationDegrees
        )
    }
    DisposableEffect(decodedBitmap) {
        onDispose {
            if (decodedBitmap != null && !decodedBitmap.isRecycled) {
                decodedBitmap.recycle()
            }
        }
    }
    val previewBitmap = remember(decodedBitmap) { decodedBitmap?.asImageBitmap() }

    val latestCrop by rememberUpdatedState(imageData.cropRect)
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var activeEdge by remember { mutableStateOf(DragEdge.NONE) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = MathGeniusSpacing.md, vertical = MathGeniusSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Crop around the equation",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            MathGeniusStatusIndicator(
                label = imageData.source.displayLabel,
                tone = StatusTone.PHASE_INFO
            )
        }

        // Interactive Crop Viewport (aspect-ratio-preserving so crop coordinates map 1:1 to bitmap pixels)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(MaterialTheme.shapes.extraLarge)
                .background(Color(0xFF0E1220)),
            contentAlignment = Alignment.Center
        ) {
            val containerW = maxWidth
            val containerH = maxHeight
            val bmpRatio = if (previewBitmap != null && previewBitmap.height > 0) {
                previewBitmap.width.toFloat() / previewBitmap.height.toFloat()
            } else {
                1f
            }
            val containerRatio = if (containerH.value > 0f) containerW.value / containerH.value else 1f
            val fittedW = if (bmpRatio >= containerRatio) containerW else containerH * bmpRatio
            val fittedH = if (bmpRatio >= containerRatio) containerW / bmpRatio else containerH

            Box(
                modifier = Modifier
                    .size(width = fittedW, height = fittedH)
                    .onSizeChanged { viewportSize = it }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { start ->
                                val w = viewportSize.width.toFloat().coerceAtLeast(1f)
                                val h = viewportSize.height.toFloat().coerceAtLeast(1f)
                                val nx = start.x / w
                                val ny = start.y / h
                                val c = latestCrop
                                val tol = 0.08f
                                activeEdge = when {
                                    abs(nx - c.left) <= tol && ny in (c.top - tol)..(c.bottom + tol) -> DragEdge.LEFT
                                    abs(nx - c.right) <= tol && ny in (c.top - tol)..(c.bottom + tol) -> DragEdge.RIGHT
                                    abs(ny - c.top) <= tol && nx in (c.left - tol)..(c.right + tol) -> DragEdge.TOP
                                    abs(ny - c.bottom) <= tol && nx in (c.left - tol)..(c.right + tol) -> DragEdge.BOTTOM
                                    nx in c.left..c.right && ny in c.top..c.bottom -> DragEdge.MOVE
                                    else -> DragEdge.NONE
                                }
                            },
                            onDragEnd = { activeEdge = DragEdge.NONE },
                            onDragCancel = { activeEdge = DragEdge.NONE },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val w = viewportSize.width.toFloat().coerceAtLeast(1f)
                                val h = viewportSize.height.toFloat().coerceAtLeast(1f)
                                val dx = dragAmount.x / w
                                val dy = dragAmount.y / h
                                val c = latestCrop
                                val updated = when (activeEdge) {
                                    DragEdge.LEFT -> c.copy(left = (c.left + dx).coerceIn(0f, c.right - 0.12f))
                                    DragEdge.RIGHT -> c.copy(right = (c.right + dx).coerceIn(c.left + 0.12f, 1f))
                                    DragEdge.TOP -> c.copy(top = (c.top + dy).coerceIn(0f, c.bottom - 0.10f))
                                    DragEdge.BOTTOM -> c.copy(bottom = (c.bottom + dy).coerceIn(c.top + 0.10f, 1f))
                                    DragEdge.MOVE -> {
                                        val cw = c.right - c.left
                                        val ch = c.bottom - c.top
                                        val newL = (c.left + dx).coerceIn(0f, 1f - cw)
                                        val newT = (c.top + dy).coerceIn(0f, 1f - ch)
                                        NormalizedCropRect(newL, newT, newL + cw, newT + ch)
                                    }
                                    DragEdge.NONE -> c
                                }
                                onUpdateCropRect(updated)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                if (previewBitmap != null) {
                    Image(
                        bitmap = previewBitmap,
                        contentDescription = "Captured math image for cropping",
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Crop box overlay with dimmed margins & corner handles
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val c = imageData.cropRect
                    val left = c.left * size.width
                    val top = c.top * size.height
                    val right = c.right * size.width
                    val bottom = c.bottom * size.height
                    val cw = right - left
                    val ch = bottom - top

                    val scrim = Color.Black.copy(alpha = 0.52f)
                    drawRect(scrim, Offset.Zero, Size(size.width, top))
                    drawRect(scrim, Offset(0f, bottom), Size(size.width, size.height - bottom))
                    drawRect(scrim, Offset(0f, top), Size(left, ch))
                    drawRect(scrim, Offset(right, top), Size(size.width - right, ch))

                    drawRect(
                        color = Color.White,
                        topLeft = Offset(left, top),
                        size = Size(cw, ch),
                        style = Stroke(width = 2.dp.toPx())
                    )

                    val handle = 20.dp.toPx()
                    val stroke = 4.dp.toPx()
                    val accent = Color(0xFF9FB1FF)
                    drawLine(accent, Offset(left, top + handle), Offset(left, top), stroke, StrokeCap.Round)
                    drawLine(accent, Offset(left, top), Offset(left + handle, top), stroke, StrokeCap.Round)
                    drawLine(accent, Offset(right - handle, top), Offset(right, top), stroke, StrokeCap.Round)
                    drawLine(accent, Offset(right, top), Offset(right, top + handle), stroke, StrokeCap.Round)
                    drawLine(accent, Offset(left, bottom - handle), Offset(left, bottom), stroke, StrokeCap.Round)
                    drawLine(accent, Offset(left, bottom), Offset(left + handle, bottom), stroke, StrokeCap.Round)
                    drawLine(accent, Offset(right - handle, bottom), Offset(right, bottom), stroke, StrokeCap.Round)
                    drawLine(accent, Offset(right, bottom), Offset(right, bottom - handle), stroke, StrokeCap.Round)
                }
            }
        }

        // Preset Crop & Rotation Toolbar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = imageData.cropRect == NormalizedCropRect.EQUATION_STRIP,
                onClick = { onUpdateCropRect(NormalizedCropRect.EQUATION_STRIP) },
                label = { Text("Equation Strip") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
            FilterChip(
                selected = imageData.cropRect == NormalizedCropRect.FULL,
                onClick = { onUpdateCropRect(NormalizedCropRect.FULL) },
                label = { Text("Full Image") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
        ) {
            MathGeniusSecondaryButton(
                text = "Rotate 90°",
                leadingIcon = MathGeniusIcons.RotateRight,
                onClick = onRotateClockwise,
                modifier = Modifier.weight(1f)
            )
            MathGeniusSecondaryButton(
                text = "Retake",
                onClick = onRetake,
                modifier = Modifier.weight(1f)
            )
        }

        MathGeniusPrimaryButton(
            text = "Recognize Math Offline",
            leadingIcon = MathGeniusIcons.ScanQuestion,
            onClick = onRecognize,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
