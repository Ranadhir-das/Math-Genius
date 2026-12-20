package com.mathgenius.app.ui.screens.scanner

import android.content.Context
import android.graphics.Bitmap
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mathgenius.app.data.ocr.ImagePreprocessor
import com.mathgenius.app.ui.designsystem.components.MathGeniusPrimaryButton
import com.mathgenius.app.ui.designsystem.components.MathGeniusSecondaryButton
import com.mathgenius.app.ui.designsystem.components.MathGeniusStatusIndicator
import com.mathgenius.app.ui.designsystem.components.StatusTone
import com.mathgenius.app.ui.designsystem.icons.MathGeniusIcons
import com.mathgenius.app.ui.designsystem.theme.MathGeniusSpacing
import com.mathgenius.app.ui.designsystem.theme.MathGeniusThemeTokens
import com.mathgenius.app.ui.viewmodel.CameraPermissionState
import com.mathgenius.app.ui.viewmodel.ScannerUiState
import java.util.concurrent.Executors

@Composable
fun CameraCaptureContent(
    uiState: ScannerUiState,
    onRequestPermission: () -> Unit,
    onCameraAvailabilityChanged: (available: Boolean, hasFlash: Boolean) -> Unit,
    onToggleFlash: () -> Unit,
    onCaptureStarted: () -> Unit,
    onPhotoCaptured: (jpegBytes: ByteArray, widthPx: Int, heightPx: Int) -> Unit,
    onCaptureError: (String) -> Unit,
    onPickFromGallery: () -> Unit,
    onOpenTypedSolver: () -> Unit,
    modifier: Modifier = Modifier
) {
    when {
        uiState.permissionState != CameraPermissionState.GRANTED -> {
            CameraPermissionFallbackContent(
                isDenied = uiState.permissionState == CameraPermissionState.DENIED,
                onRequestPermission = onRequestPermission,
                onPickFromGallery = onPickFromGallery,
                onOpenTypedSolver = onOpenTypedSolver,
                modifier = modifier
            )
        }

        !uiState.isCameraAvailable -> {
            CameraUnavailableContent(
                onPickFromGallery = onPickFromGallery,
                onOpenTypedSolver = onOpenTypedSolver,
                modifier = modifier
            )
        }

        else -> {
            LiveCameraXContent(
                isFlashEnabled = uiState.isFlashEnabled,
                hasFlashUnit = uiState.hasFlashUnit,
                isCapturing = uiState.isCapturing,
                captureErrorMessage = uiState.captureErrorMessage,
                onCameraAvailabilityChanged = onCameraAvailabilityChanged,
                onToggleFlash = onToggleFlash,
                onCaptureStarted = onCaptureStarted,
                onPhotoCaptured = onPhotoCaptured,
                onCaptureError = onCaptureError,
                onPickFromGallery = onPickFromGallery,
                modifier = modifier
            )
        }
    }
}

@Composable
private fun LiveCameraXContent(
    isFlashEnabled: Boolean,
    hasFlashUnit: Boolean,
    isCapturing: Boolean,
    captureErrorMessage: String?,
    onCameraAvailabilityChanged: (available: Boolean, hasFlash: Boolean) -> Unit,
    onToggleFlash: () -> Unit,
    onCaptureStarted: () -> Unit,
    onPhotoCaptured: (jpegBytes: ByteArray, widthPx: Int, heightPx: Int) -> Unit,
    onCaptureError: (String) -> Unit,
    onPickFromGallery: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val captureExecutor = remember { Executors.newSingleThreadExecutor() }

    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            cameraProvider?.unbindAll()
            captureExecutor.shutdown()
        }
    }

    LaunchedEffect(lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener(
            {
                try {
                    val provider = future.get()
                    cameraProvider = provider
                    val selector = when {
                        provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                        provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                        else -> null
                    }
                    if (selector == null) {
                        onCameraAvailabilityChanged(false, false)
                        return@addListener
                    }

                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val capture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()

                    provider.unbindAll()
                    val camera = provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                    imageCapture = capture
                    boundCamera = camera
                    onCameraAvailabilityChanged(true, camera.cameraInfo.hasFlashUnit())
                } catch (_: Exception) {
                    onCameraAvailabilityChanged(false, false)
                }
            },
            mainExecutor
        )
    }

    LaunchedEffect(isFlashEnabled, boundCamera) {
        val camera = boundCamera ?: return@LaunchedEffect
        if (camera.cameraInfo.hasFlashUnit()) {
            camera.cameraControl.enableTorch(isFlashEnabled)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = MathGeniusSpacing.md, vertical = MathGeniusSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.md)
    ) {
        // Camera Viewport with Equation Framing Guide
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(MaterialTheme.shapes.extraLarge)
                .background(Color(0xFF0E1220))
        ) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )

            // Educational framing reticle overlay
            Canvas(modifier = Modifier.fillMaxSize()) {
                val frameW = size.width * 0.88f
                val frameH = size.height * 0.34f
                val left = (size.width - frameW) / 2f
                val top = (size.height - frameH) / 2f
                val right = left + frameW
                val bottom = top + frameH

                // Dim outside framing zone lightly
                val scrim = Color.Black.copy(alpha = 0.42f)
                drawRect(scrim, Offset.Zero, Size(size.width, top))
                drawRect(scrim, Offset(0f, bottom), Size(size.width, size.height - bottom))
                drawRect(scrim, Offset(0f, top), Size(left, frameH))
                drawRect(scrim, Offset(right, top), Size(size.width - right, frameH))

                // Subtle outline + crisp corner brackets
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.35f),
                    topLeft = Offset(left, top),
                    size = Size(frameW, frameH),
                    cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx())
                )

                val corner = 24.dp.toPx()
                val stroke = 3.5.dp.toPx()
                val accent = Color(0xFF9FB1FF)
                drawLine(accent, Offset(left, top + corner), Offset(left, top), stroke, StrokeCap.Round)
                drawLine(accent, Offset(left, top), Offset(left + corner, top), stroke, StrokeCap.Round)
                drawLine(accent, Offset(right - corner, top), Offset(right, top), stroke, StrokeCap.Round)
                drawLine(accent, Offset(right, top), Offset(right, top + corner), stroke, StrokeCap.Round)
                drawLine(accent, Offset(left, bottom - corner), Offset(left, bottom), stroke, StrokeCap.Round)
                drawLine(accent, Offset(left, bottom), Offset(left + corner, bottom), stroke, StrokeCap.Round)
                drawLine(accent, Offset(right - corner, bottom), Offset(right, bottom), stroke, StrokeCap.Round)
                drawLine(accent, Offset(right, bottom), Offset(right, bottom - corner), stroke, StrokeCap.Round)
            }

            // Top overlay status & guidance pill
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = MathGeniusSpacing.md),
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.62f)
            ) {
                Text(
                    text = "Align one math equation inside the frame",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }

            if (captureErrorMessage != null) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(MathGeniusSpacing.md),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = captureErrorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // Camera Control Dock: Gallery | Capture Shutter | Flash
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = MathGeniusSpacing.sm),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(52.dp)
                ) {
                    IconButton(onClick = onPickFromGallery) {
                        Icon(
                            imageVector = MathGeniusIcons.Gallery,
                            contentDescription = "Import from Gallery",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Gallery",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Primary Capture Shutter Button
            Surface(
                onClick = {
                    val capture = imageCapture
                    if (capture == null || isCapturing) return@Surface
                    onCaptureStarted()
                    captureFromCameraX(
                        context = context,
                        imageCapture = capture,
                        executor = captureExecutor,
                        onSuccess = onPhotoCaptured,
                        onError = onCaptureError
                    )
                },
                enabled = !isCapturing && imageCapture != null,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                border = BorderStroke(4.dp, MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier
                    .size(74.dp)
                    .semantics { contentDescription = "Capture math photo" }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isCapturing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 3.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = MathGeniusIcons.ScanQuestion,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = CircleShape,
                    color = if (isFlashEnabled) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier.size(52.dp)
                ) {
                    IconButton(
                        onClick = onToggleFlash,
                        enabled = hasFlashUnit
                    ) {
                        Icon(
                            imageVector = if (isFlashEnabled) MathGeniusIcons.FlashOn else MathGeniusIcons.FlashOff,
                            contentDescription = if (isFlashEnabled) "Turn flash off" else "Turn flash on",
                            tint = if (!hasFlashUnit) {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            } else if (isFlashEnabled) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (hasFlashUnit) (if (isFlashEnabled) "Flash On" else "Flash") else "No Flash",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun captureFromCameraX(
    context: Context,
    imageCapture: ImageCapture,
    executor: java.util.concurrent.Executor,
    onSuccess: (jpegBytes: ByteArray, widthPx: Int, heightPx: Int) -> Unit,
    onError: (String) -> Unit
) {
    val mainExecutor = ContextCompat.getMainExecutor(context)
    imageCapture.takePicture(
        executor,
        object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                try {
                    val buffer = image.planes[0].buffer
                    val rawBytes = ByteArray(buffer.remaining())
                    buffer.get(rawBytes)
                    val rotation = image.imageInfo.rotationDegrees

                    val boundedBitmap: Bitmap? = ImagePreprocessor.decodeBoundedFromBytes(
                        bytes = rawBytes,
                        maxEdgePx = ImagePreprocessor.DEFAULT_MAX_EDGE_PX,
                        rotationDegrees = rotation
                    )
                    if (boundedBitmap == null) {
                        mainExecutor.execute { onError("Failed to process captured photo.") }
                        return
                    }
                    try {
                        val width = boundedBitmap.width
                        val height = boundedBitmap.height
                        val jpeg = ImagePreprocessor.compressToJpeg(boundedBitmap, quality = 90)
                        mainExecutor.execute { onSuccess(jpeg, width, height) }
                    } finally {
                        boundedBitmap.recycle()
                    }
                } catch (e: Exception) {
                    mainExecutor.execute {
                        onError(e.message ?: "Error reading camera image.")
                    }
                } finally {
                    image.close()
                }
            }

            override fun onError(exception: ImageCaptureException) {
                mainExecutor.execute {
                    onError(exception.message ?: "Camera capture failed. Please try again.")
                }
            }
        }
    )
}

@Composable
private fun CameraPermissionFallbackContent(
    isDenied: Boolean,
    onRequestPermission: () -> Unit,
    onPickFromGallery: () -> Unit,
    onOpenTypedSolver: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = MathGeniusThemeTokens.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(MathGeniusSpacing.md),
        verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.lg, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = extended.cardSurface,
            border = BorderStroke(1.dp, extended.cardBorder)
        ) {
            Column(
                modifier = Modifier.padding(MathGeniusSpacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)
            ) {
                MathGeniusStatusIndicator(
                    label = if (isDenied) "Camera Permission Denied" else "Camera Access Needed",
                    tone = if (isDenied) StatusTone.WARNING else StatusTone.PHASE_INFO,
                    icon = MathGeniusIcons.ScanQuestion
                )
                Text(
                    text = if (isDenied) "Camera Access Is Disabled" else "Scan Printed Math Offline",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (isDenied) {
                        "Camera permission was denied. You can grant permission again or import an existing math photo directly from your gallery without camera access."
                    } else {
                        "Math Genius uses your camera strictly on-device to photograph math questions. Photos are never uploaded to the cloud."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)
        ) {
            MathGeniusPrimaryButton(
                text = if (isDenied) "Grant Camera Permission" else "Enable Camera",
                leadingIcon = MathGeniusIcons.ScanQuestion,
                onClick = onRequestPermission,
                modifier = Modifier.fillMaxWidth()
            )
            MathGeniusSecondaryButton(
                text = "Import Photo from Gallery",
                leadingIcon = MathGeniusIcons.Gallery,
                onClick = onPickFromGallery,
                modifier = Modifier.fillMaxWidth()
            )
            MathGeniusSecondaryButton(
                text = "Type Question Instead",
                leadingIcon = MathGeniusIcons.TypeQuestion,
                onClick = onOpenTypedSolver,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun CameraUnavailableContent(
    onPickFromGallery: () -> Unit,
    onOpenTypedSolver: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = MathGeniusThemeTokens.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(MathGeniusSpacing.md),
        verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.lg, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = extended.cardSurface,
            border = BorderStroke(1.dp, extended.cardBorder)
        ) {
            Column(
                modifier = Modifier.padding(MathGeniusSpacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)
            ) {
                MathGeniusStatusIndicator(
                    label = "Camera Unavailable",
                    tone = StatusTone.WARNING,
                    icon = MathGeniusIcons.Info
                )
                Text(
                    text = "No Active Camera Detected",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "A live camera feed is unavailable on this device. You can still select a photo from your gallery for offline mathematical OCR or enter the expression manually.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        MathGeniusPrimaryButton(
            text = "Import Photo from Gallery",
            leadingIcon = MathGeniusIcons.Gallery,
            onClick = onPickFromGallery,
            modifier = Modifier.fillMaxWidth()
        )
        MathGeniusSecondaryButton(
            text = "Type Question Instead",
            leadingIcon = MathGeniusIcons.TypeQuestion,
            onClick = onOpenTypedSolver,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
