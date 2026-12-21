package com.mathgenius.app.ui.screens.scanner

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.mathgenius.app.data.ocr.ImagePreprocessor
import com.mathgenius.app.domain.contract.NormalizedCropRect
import com.mathgenius.app.ui.designsystem.components.MathGeniusEmptyState
import com.mathgenius.app.ui.designsystem.components.MathGeniusLoadingIndicator
import com.mathgenius.app.ui.designsystem.components.MathGeniusPrimaryButton
import com.mathgenius.app.ui.designsystem.components.MathGeniusSecondaryButton
import com.mathgenius.app.ui.designsystem.icons.MathGeniusIcons
import com.mathgenius.app.ui.designsystem.theme.MathGeniusSpacing
import com.mathgenius.app.ui.viewmodel.CameraPermissionState
import com.mathgenius.app.ui.viewmodel.ScannerStage
import com.mathgenius.app.ui.viewmodel.ScannerUiState
import com.mathgenius.math.model.MathInputToken
import com.mathgenius.math.model.QuestionSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerScreen(
    uiState: ScannerUiState,
    onPermissionResult: (Boolean) -> Unit,
    onCameraAvailabilityChanged: (available: Boolean, hasFlash: Boolean) -> Unit,
    onToggleFlash: () -> Unit,
    onCaptureStarted: () -> Unit,
    onImageAcquired: (jpegBytes: ByteArray, widthPx: Int, heightPx: Int, source: QuestionSource, defaultFullCrop: Boolean) -> Unit,
    onCaptureError: (String) -> Unit,
    onUpdateCropRect: (NormalizedCropRect) -> Unit,
    onRotateClockwise: () -> Unit,
    onRotateAndReRecognize: () -> Unit,
    onReturnToCrop: () -> Unit,
    onRetake: () -> Unit,
    onRunRecognition: () -> Unit,
    onSelectCandidateLine: (String) -> Unit,
    onApplySuggestion: (String) -> Unit,
    onTokenClick: (MathInputToken) -> Unit,
    onExpressionValueChange: (String, Int, Int) -> Unit,
    onBackspace: () -> Unit,
    onClearExpression: () -> Unit,
    onMoveCursorLeft: () -> Unit,
    onMoveCursorRight: () -> Unit,
    onToggleKeyboardMode: () -> Unit,
    onConfirmAndSolve: () -> Unit,
    onDismissSolveFeedback: () -> Unit,
    onNavigateBack: () -> Unit,
    onOpenSolver: () -> Unit,
    onOpenSolutionDetails: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onRequestAiOcrInterpretation: () -> Unit = {},
    onCancelAiOcrInterpretation: () -> Unit = {},
    onDismissAiOcrState: () -> Unit = {},
    onApplyAiProposedExpression: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onPermissionResult(granted)
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                ImagePreprocessor.loadBoundedJpegBytesFromUri(context, uri)
            }
            if (loaded != null) {
                val (bytes, dims) = loaded
                onImageAcquired(bytes, dims.first, dims.second, QuestionSource.GALLERY_IMPORT, true)
            } else {
                onCaptureError("Could not read the selected image from gallery.")
            }
        }
    }

    // Request CAMERA permission strictly when entering the Scanner workflow
    LaunchedEffect(Unit) {
        if (uiState.permissionState == CameraPermissionState.NOT_REQUESTED) {
            val alreadyGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
            if (alreadyGranted) {
                onPermissionResult(true)
            } else {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }

    val topTitle = when (uiState.stage) {
        ScannerStage.Capture -> "Scan Question"
        ScannerStage.CropAndAdjust -> "Adjust & Crop"
        ScannerStage.Recognizing -> "Recognizing Math"
        ScannerStage.ReviewAndCorrect -> "Review & Correct"
        is ScannerStage.RecognitionError -> "Scan Issue"
    }

    val handleBack: () -> Unit = {
        when (uiState.stage) {
            ScannerStage.Capture -> onNavigateBack()
            ScannerStage.CropAndAdjust -> onRetake()
            ScannerStage.Recognizing -> onReturnToCrop()
            ScannerStage.ReviewAndCorrect -> onReturnToCrop()
            is ScannerStage.RecognitionError -> onReturnToCrop()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(topTitle) },
                windowInsets = WindowInsets(0, 0, 0, 0),
                navigationIcon = {
                    IconButton(onClick = handleBack) {
                        Icon(
                            imageVector = MathGeniusIcons.ArrowBack,
                            contentDescription = "Navigate back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (val stage = uiState.stage) {
                ScannerStage.Capture -> {
                    CameraCaptureContent(
                        uiState = uiState,
                        onRequestPermission = {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        },
                        onCameraAvailabilityChanged = onCameraAvailabilityChanged,
                        onToggleFlash = onToggleFlash,
                        onCaptureStarted = onCaptureStarted,
                        onPhotoCaptured = { bytes, w, h ->
                            onImageAcquired(bytes, w, h, QuestionSource.CAMERA_SCAN, false)
                        },
                        onCaptureError = onCaptureError,
                        onPickFromGallery = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onOpenTypedSolver = onOpenSolver
                    )
                }

                ScannerStage.CropAndAdjust -> {
                    val captured = uiState.capturedImage
                    if (captured != null) {
                        ImageCropAdjustContent(
                            imageData = captured,
                            onUpdateCropRect = onUpdateCropRect,
                            onRotateClockwise = onRotateClockwise,
                            onRetake = onRetake,
                            onRecognize = onRunRecognition
                        )
                    } else {
                        onRetake()
                    }
                }

                ScannerStage.Recognizing -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        MathGeniusLoadingIndicator(
                            message = "Preprocessing image & running offline math OCR..."
                        )
                    }
                }

                ScannerStage.ReviewAndCorrect -> {
                    val recognized = uiState.recognizedQuestion
                    if (recognized != null) {
                        RecognitionReviewContent(
                            capturedImage = uiState.capturedImage,
                            recognizedQuestion = recognized,
                            editableExpression = uiState.editableExpression,
                            useSystemKeyboard = uiState.useSystemKeyboard,
                            hapticFeedbackEnabled = uiState.hapticFeedbackEnabled,
                            solveFeedback = uiState.solveFeedback,
                            ocrAiState = uiState.ocrAiState,
                            onSelectCandidateLine = onSelectCandidateLine,
                            onApplySuggestion = onApplySuggestion,
                            onRequestAiOcrInterpretation = onRequestAiOcrInterpretation,
                            onCancelAiOcrInterpretation = onCancelAiOcrInterpretation,
                            onDismissAiOcrState = onDismissAiOcrState,
                            onApplyAiProposedExpression = onApplyAiProposedExpression,
                            onTokenClick = onTokenClick,
                            onExpressionValueChange = onExpressionValueChange,
                            onBackspace = onBackspace,
                            onClearExpression = onClearExpression,
                            onMoveCursorLeft = onMoveCursorLeft,
                            onMoveCursorRight = onMoveCursorRight,
                            onToggleKeyboardMode = onToggleKeyboardMode,
                            onRecrop = onReturnToCrop,
                            onRotateAndReRecognize = onRotateAndReRecognize,
                            onRetake = onRetake,
                            onConfirmAndSolve = onConfirmAndSolve,
                            onDismissSolveFeedback = onDismissSolveFeedback,
                            onOpenSolutionDetails = onOpenSolutionDetails
                        )
                    } else {
                        onRetake()
                    }
                }

                is ScannerStage.RecognitionError -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(MathGeniusSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.md, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        MathGeniusEmptyState(
                            icon = MathGeniusIcons.ScanQuestion,
                            title = stage.title,
                            description = stage.message
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
                        ) {
                            MathGeniusSecondaryButton(
                                text = "Recrop",
                                onClick = onReturnToCrop,
                                modifier = Modifier.weight(1f)
                            )
                            MathGeniusSecondaryButton(
                                text = "Rotate",
                                onClick = onRotateAndReRecognize,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        MathGeniusPrimaryButton(
                            text = "Retake / Choose Photo",
                            leadingIcon = MathGeniusIcons.ScanQuestion,
                            onClick = onRetake,
                            modifier = Modifier.fillMaxWidth()
                        )
                        MathGeniusSecondaryButton(
                            text = "Type Question Manually",
                            leadingIcon = MathGeniusIcons.TypeQuestion,
                            onClick = onOpenSolver,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
