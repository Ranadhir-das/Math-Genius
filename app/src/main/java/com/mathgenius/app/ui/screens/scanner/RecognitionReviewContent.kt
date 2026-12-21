package com.mathgenius.app.ui.screens.scanner

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mathgenius.app.data.ocr.ImagePreprocessor
import com.mathgenius.app.domain.contract.RecognizedQuestion
import com.mathgenius.app.ui.designsystem.components.MathExpressionInputField
import com.mathgenius.app.ui.designsystem.components.MathGeniusLoadingIndicator
import com.mathgenius.app.ui.designsystem.components.MathGeniusPrimaryButton
import com.mathgenius.app.ui.designsystem.components.MathGeniusSecondaryButton
import com.mathgenius.app.ui.designsystem.components.MathGeniusStatusIndicator
import com.mathgenius.app.ui.designsystem.components.MathKeyStyle
import com.mathgenius.app.ui.designsystem.components.MathKeypadKey
import com.mathgenius.app.ui.designsystem.components.StatusTone
import com.mathgenius.app.ui.designsystem.icons.MathGeniusIcons
import com.mathgenius.app.ui.designsystem.theme.MathGeniusSpacing
import com.mathgenius.app.ui.designsystem.theme.MathGeniusThemeTokens
import com.mathgenius.app.ui.viewmodel.CapturedImageData
import com.mathgenius.app.ui.viewmodel.OcrAiAssistState
import com.mathgenius.app.ui.viewmodel.SolverFeedback
import com.mathgenius.math.model.MathExpressionInput
import com.mathgenius.math.model.MathInputToken
import com.mathgenius.math.model.VerificationStatus
import com.mathgenius.math.ocr.OcrWarning
import com.mathgenius.math.ocr.OcrWarningSeverity

/**
 * Dedicated Recognition Preview & Correction screen.
 *
 * Shows the cropped captured image side-by-side with the reconstructed mathematical
 * expression, real OCR confidence/warnings, ambiguity quick-fix chips, cursor-aware
 * MathExpressionBuffer editor, Retake/Recrop/Rotate actions, and direct Phase 2 solving.
 */
@Composable
fun RecognitionReviewContent(
    capturedImage: CapturedImageData?,
    recognizedQuestion: RecognizedQuestion,
    editableExpression: MathExpressionInput,
    useSystemKeyboard: Boolean,
    hapticFeedbackEnabled: Boolean,
    solveFeedback: SolverFeedback,
    onSelectCandidateLine: (String) -> Unit,
    onApplySuggestion: (String) -> Unit,
    onTokenClick: (MathInputToken) -> Unit,
    onExpressionValueChange: (String, Int, Int) -> Unit,
    onBackspace: () -> Unit,
    onClearExpression: () -> Unit,
    onMoveCursorLeft: () -> Unit,
    onMoveCursorRight: () -> Unit,
    onToggleKeyboardMode: () -> Unit,
    onRecrop: () -> Unit,
    onRotateAndReRecognize: () -> Unit,
    onRetake: () -> Unit,
    onConfirmAndSolve: () -> Unit,
    onDismissSolveFeedback: () -> Unit,
    onOpenSolutionDetails: (Long) -> Unit,
    modifier: Modifier = Modifier,
    ocrAiState: OcrAiAssistState = OcrAiAssistState.Idle,
    onRequestAiOcrInterpretation: () -> Unit = {},
    onCancelAiOcrInterpretation: () -> Unit = {},
    onDismissAiOcrState: () -> Unit = {},
    onApplyAiProposedExpression: (String) -> Unit = {}
) {
    val extended = MathGeniusThemeTokens.colors
    val ocrResult = recognizedQuestion.ocrResult

    val croppedBitmap = remember(
        capturedImage?.jpegBytes,
        capturedImage?.rotationDegrees,
        capturedImage?.cropRect
    ) {
        if (capturedImage == null) {
            null
        } else {
            val decoded = ImagePreprocessor.decodeBoundedFromBytes(
                bytes = capturedImage.jpegBytes,
                maxEdgePx = 960,
                rotationDegrees = capturedImage.rotationDegrees
            )
            if (decoded == null) {
                null
            } else {
                val cropped = ImagePreprocessor.cropBitmap(decoded, capturedImage.cropRect)
                if (cropped !== decoded) decoded.recycle()
                cropped
            }
        }
    }
    DisposableEffect(croppedBitmap) {
        onDispose {
            if (croppedBitmap != null && !croppedBitmap.isRecycled) {
                croppedBitmap.recycle()
            }
        }
    }
    val croppedPreview = remember(croppedBitmap) { croppedBitmap?.asImageBitmap() }

    val quickCorrectionTokens = remember {
        listOf(
            MathInputToken.ADD,
            MathInputToken.SUBTRACT,
            MathInputToken.MULTIPLY,
            MathInputToken.DIVIDE,
            MathInputToken.EQUALS,
            MathInputToken.VARIABLE_X,
            MathInputToken.POWER,
            MathInputToken.SQUARE_ROOT,
            MathInputToken.CUBE_ROOT,
            MathInputToken.LEFT_PAREN,
            MathInputToken.RIGHT_PAREN,
            MathInputToken.PERCENT,
            MathInputToken.DECIMAL
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = MathGeniusSpacing.md, vertical = MathGeniusSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)
    ) {
        // Status & Real Confidence Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val conf = recognizedQuestion.confidence
            val confLabel = if (conf != null) {
                "${(conf * 100).toInt()}% Confidence"
            } else {
                "Review Expression"
            }
            val confTone = when {
                ocrResult.requiresUserReview -> StatusTone.WARNING
                conf != null && conf >= 0.85f -> StatusTone.OFFLINE_READY
                else -> StatusTone.PHASE_INFO
            }
            MathGeniusStatusIndicator(
                label = confLabel,
                tone = confTone,
                icon = if (ocrResult.requiresUserReview) MathGeniusIcons.Info else MathGeniusIcons.Check
            )
            if (capturedImage != null) {
                MathGeniusStatusIndicator(
                    label = capturedImage.source.displayLabel,
                    tone = StatusTone.PHASE_INFO
                )
            }
            if (recognizedQuestion.processingTimeMs > 0L) {
                MathGeniusStatusIndicator(
                    label = "${recognizedQuestion.processingTimeMs} ms",
                    tone = StatusTone.NEUTRAL
                )
            }
        }

        // Captured / Cropped Image Preview Card
        if (croppedPreview != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                shape = MaterialTheme.shapes.large,
                color = Color(0xFF0E1220),
                border = BorderStroke(1.dp, extended.cardBorder)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Image(
                        bitmap = croppedPreview,
                        contentDescription = "Cropped scanned math question preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(MathGeniusSpacing.xs)
                    )
                }
            }
        }

        // Warnings & Ambiguity Review Cards (never silently solves uncertain recognition)
        if (ocrResult.warnings.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ocrResult.warnings.forEach { warning ->
                    OcrWarningCard(
                        warning = warning,
                        onApplySuggestion = onApplySuggestion
                    )
                }
            }
        }

        // Multi-line Candidate Picker
        if (ocrResult.candidateLines.size > 1) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Detected Lines (tap to select):",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ocrResult.candidateLines, key = { it }) { line ->
                        FilterChip(
                            selected = editableExpression.rawText.trim() == line,
                            onClick = { onSelectCandidateLine(line) },
                            label = { Text(line) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
            }
        }

        // Editable Mathematical Expression Field (reuses MathExpressionBuffer!)
        MathExpressionInputField(
            input = editableExpression,
            onValueChange = onExpressionValueChange,
            onMoveCursorLeft = onMoveCursorLeft,
            onMoveCursorRight = onMoveCursorRight,
            useSystemKeyboard = useSystemKeyboard,
            onToggleKeyboardMode = onToggleKeyboardMode,
            onImeDone = onConfirmAndSolve,
            placeholder = "Edit recognized math expression before solving"
        )

        // Compact Mathematical Symbol Correction Bar
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            items(quickCorrectionTokens, key = { it.name }) { token ->
                MathKeypadKey(
                    label = token.displayText,
                    accessibilityLabel = token.accessibilityLabel,
                    style = MathKeyStyle.FUNCTION,
                    onClick = { onTokenClick(token) },
                    height = 40.dp,
                    hapticEnabled = hapticFeedbackEnabled,
                    modifier = Modifier.size(width = 48.dp, height = 40.dp)
                )
            }
            item(key = "backspace_key") {
                MathKeypadKey(
                    label = "Backspace",
                    accessibilityLabel = "Backspace",
                    style = MathKeyStyle.OPERATOR,
                    icon = MathGeniusIcons.Backspace,
                    onClick = onBackspace,
                    height = 40.dp,
                    hapticEnabled = hapticFeedbackEnabled,
                    modifier = Modifier.size(width = 56.dp, height = 40.dp)
                )
            }
            item(key = "clear_key") {
                MathKeypadKey(
                    label = "Clear",
                    accessibilityLabel = "Clear expression",
                    style = MathKeyStyle.DESTRUCTIVE,
                    onClick = onClearExpression,
                    height = 40.dp,
                    hapticEnabled = hapticFeedbackEnabled,
                    modifier = Modifier.size(width = 68.dp, height = 40.dp)
                )
            }
        }

        // Phase 4: Optional Text-Only AI OCR Interpretation (user-confirmed, never uploads image)
        AiOcrAssistSection(
            ocrAiState = ocrAiState,
            onRequestInterpretation = onRequestAiOcrInterpretation,
            onCancel = onCancelAiOcrInterpretation,
            onDismiss = onDismissAiOcrState,
            onApplyExpression = onApplyAiProposedExpression
        )

        // Phase 2 Live Solve Result / Error Area
        AnimatedVisibility(visible = solveFeedback != SolverFeedback.None) {
            ScanSolveFeedbackCard(
                feedback = solveFeedback,
                onDismiss = onDismissSolveFeedback,
                onOpenSolutionDetails = onOpenSolutionDetails
            )
        }

        // Primary Continue to Solve CTA
        MathGeniusPrimaryButton(
            text = if (ocrResult.requiresUserReview) {
                "Confirm & Continue to Solve"
            } else {
                "Continue to Solve"
            },
            leadingIcon = MathGeniusIcons.Check,
            onClick = onConfirmAndSolve,
            isLoading = solveFeedback is SolverFeedback.Solving,
            modifier = Modifier.fillMaxWidth()
        )

        // Secondary Correction Actions: Recrop | Rotate | Retake
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
        ) {
            MathGeniusSecondaryButton(
                text = "Recrop",
                onClick = onRecrop,
                modifier = Modifier.weight(1f)
            )
            MathGeniusSecondaryButton(
                text = "Rotate",
                onClick = onRotateAndReRecognize,
                modifier = Modifier.weight(1f)
            )
            MathGeniusSecondaryButton(
                text = "Retake",
                onClick = onRetake,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(MathGeniusSpacing.sm))
    }
}

@Composable
private fun AiOcrAssistSection(
    ocrAiState: OcrAiAssistState,
    onRequestInterpretation: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onApplyExpression: (String) -> Unit
) {
    val extended = MathGeniusThemeTokens.colors
    when (ocrAiState) {
        OcrAiAssistState.Idle -> {
            MathGeniusSecondaryButton(
                text = "Ask AI to Interpret OCR Text",
                leadingIcon = MathGeniusIcons.Sparkles,
                onClick = onRequestInterpretation,
                modifier = Modifier.fillMaxWidth()
            )
        }

        OcrAiAssistState.Loading -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = extended.cardSurface,
                border = BorderStroke(1.dp, extended.cardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MathGeniusLoadingIndicator(message = "Interpreting extracted text with AI (image not uploaded)...")
                    TextButton(onClick = onCancel) {
                        Text("Cancel")
                    }
                }
            }
        }

        is OcrAiAssistState.Error -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = ocrAiState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismiss) {
                        Text("Dismiss")
                    }
                }
            }
        }

        is OcrAiAssistState.Proposed -> {
            val res = ocrAiState.result
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = extended.infoBadgeContainer.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, extended.infoBadgeContent.copy(alpha = 0.3f))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MathGeniusStatusIndicator(
                            label = "AI Suggestion • Confirm Before Solving",
                            tone = StatusTone.PHASE_INFO
                        )
                        TextButton(onClick = onDismiss) {
                            Text("Dismiss")
                        }
                    }
                    if (res.explanation.isNotBlank()) {
                        Text(
                            text = res.explanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    res.detectedAmbiguities.forEach { amb ->
                        Text(
                            text = "• $amb",
                            style = MaterialTheme.typography.labelSmall,
                            color = extended.warningBadgeContent
                        )
                    }
                    res.proposedExpression?.let { proposed ->
                        AssistChip(
                            onClick = { onApplyExpression(proposed) },
                            label = { Text("Apply Proposed: $proposed") }
                        )
                    }
                    res.alternatives.forEach { alt ->
                        AssistChip(
                            onClick = { onApplyExpression(alt) },
                            label = { Text("Alternative: $alt") }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OcrWarningCard(
    warning: OcrWarning,
    onApplySuggestion: (String) -> Unit
) {
    val extended = MathGeniusThemeTokens.colors
    val isCaution = warning.severity == OcrWarningSeverity.CAUTION
    val container = if (isCaution) extended.warningBadgeContainer else extended.infoBadgeContainer
    val content = if (isCaution) extended.warningBadgeContent else extended.infoBadgeContent

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = container,
        border = BorderStroke(1.dp, content.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = MathGeniusIcons.Info,
                    contentDescription = null,
                    tint = content,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(16.dp)
                )
                Text(
                    text = warning.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = content,
                    modifier = Modifier.weight(1f)
                )
            }
            warning.suggestedReplacement?.let { suggestion ->
                AssistChip(
                    onClick = { onApplySuggestion(suggestion) },
                    label = { Text("Apply suggestion: $suggestion") }
                )
            }
        }
    }
}

@Composable
private fun ScanSolveFeedbackCard(
    feedback: SolverFeedback,
    onDismiss: () -> Unit,
    onOpenSolutionDetails: (Long) -> Unit
) {
    val extended = MathGeniusThemeTokens.colors
    when (feedback) {
        SolverFeedback.None -> Unit
        SolverFeedback.Solving -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = extended.cardSurface,
                border = BorderStroke(1.dp, extended.cardBorder)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(MathGeniusSpacing.sm),
                    contentAlignment = Alignment.Center
                ) {
                    MathGeniusLoadingIndicator(message = "Solving with Phase 2 offline engine...")
                }
            }
        }

        is SolverFeedback.StructuredError -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = extended.warningBadgeContainer,
                border = BorderStroke(1.dp, extended.warningBadgeContent.copy(alpha = 0.25f))
            ) {
                Column(
                    modifier = Modifier.padding(MathGeniusSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = feedback.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = extended.warningBadgeContent
                        )
                        TextButton(onClick = onDismiss) {
                            Text("Dismiss", color = extended.warningBadgeContent)
                        }
                    }
                    Text(
                        text = feedback.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.warningBadgeContent
                    )
                    feedback.suggestion?.let { tip ->
                        Text(
                            text = "Tip: $tip",
                            style = MaterialTheme.typography.labelSmall,
                            color = extended.warningBadgeContent.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        is SolverFeedback.SolvedResult -> {
            val outcome = feedback.outcome
            val v = outcome.verification
            val vTone = when (v.status) {
                VerificationStatus.VERIFIED -> StatusTone.OFFLINE_READY
                VerificationStatus.APPROXIMATELY_VERIFIED -> StatusTone.PHASE_INFO
                VerificationStatus.NOT_VERIFIED, VerificationStatus.UNABLE_TO_VERIFY -> StatusTone.WARNING
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                color = extended.cardSurface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                shadowElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier.padding(MathGeniusSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MathGeniusStatusIndicator(
                            label = outcome.status.displayLabel,
                            tone = StatusTone.PHASE_INFO
                        )
                        MathGeniusStatusIndicator(
                            label = v.status.displayLabel,
                            tone = vTone,
                            icon = if (v.status == VerificationStatus.VERIFIED) MathGeniusIcons.Check else MathGeniusIcons.Info
                        )
                    }
                    Text(
                        text = "Final Answer",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = outcome.finalAnswer,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (outcome.alternateForms.isNotEmpty()) {
                        Text(
                            text = outcome.alternateForms.joinToString("  •  "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    v.checkExpression?.let { check ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Text(
                                text = "Verification: $check",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    if (feedback.savedSolutionId != null) {
                        MathGeniusPrimaryButton(
                            text = "View Step-by-Step Solution (${outcome.steps.size})",
                            onClick = { onOpenSolutionDetails(feedback.savedSolutionId) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
