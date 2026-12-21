package com.mathgenius.app.ui.screens.details

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mathgenius.app.domain.contract.AiExplanationType
import com.mathgenius.app.domain.model.AppAvailabilitySnapshot
import com.mathgenius.app.ui.designsystem.components.AppAvailabilityBadge
import com.mathgenius.app.ui.designsystem.components.InteractiveGeometryDiagramCard
import com.mathgenius.app.ui.designsystem.components.MathGeniusEmptyState
import com.mathgenius.app.ui.designsystem.components.MathGeniusLoadingIndicator
import com.mathgenius.app.ui.designsystem.components.MathGeniusPrimaryButton
import com.mathgenius.app.ui.designsystem.components.MathGeniusSecondaryButton
import com.mathgenius.app.ui.designsystem.components.MathGeniusStatusIndicator
import com.mathgenius.app.ui.designsystem.components.NumberLineCard
import com.mathgenius.app.ui.designsystem.components.StatusTone
import com.mathgenius.app.ui.designsystem.icons.MathGeniusIcons
import com.mathgenius.app.ui.designsystem.theme.MathGeniusSpacing
import com.mathgenius.app.ui.designsystem.theme.MathGeniusThemeTokens
import com.mathgenius.app.ui.viewmodel.AiExplanationPanelState
import com.mathgenius.app.ui.viewmodel.SolutionDetailsUiState
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.VerificationResult
import com.mathgenius.math.model.VerificationStatus

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SolutionDetailsScreen(
    uiState: SolutionDetailsUiState,
    onNavigateBack: () -> Unit,
    onToggleBookmark: () -> Unit,
    onDelete: () -> Unit,
    onNextStep: () -> Unit,
    onPreviousStep: () -> Unit,
    onRestartSteps: () -> Unit,
    onSelectStep: (Int) -> Unit,
    onToggleShowAllSteps: () -> Unit,
    modifier: Modifier = Modifier,
    onRequestAiExplanation: (AiExplanationType) -> Unit = {},
    onToggleMistakeInput: () -> Unit = {},
    onStudentAttemptChanged: (String) -> Unit = {},
    onCancelAiExplanation: () -> Unit = {},
    onDismissAiExplanation: () -> Unit = {}
) {
    val extended = MathGeniusThemeTokens.colors
    val solution = uiState.solution

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("Solution Details") },
                windowInsets = WindowInsets(0, 0, 0, 0),
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = MathGeniusIcons.ArrowBack,
                            contentDescription = "Navigate back"
                        )
                    }
                },
                actions = {
                    if (solution != null) {
                        IconButton(onClick = onToggleBookmark) {
                            Icon(
                                imageVector = if (solution.isBookmarked) {
                                    MathGeniusIcons.BookmarkFilled
                                } else {
                                    MathGeniusIcons.BookmarkOutline
                                },
                                contentDescription = if (solution.isBookmarked) {
                                    "Remove bookmark"
                                } else {
                                    "Bookmark solution"
                                },
                                tint = if (solution.isBookmarked) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                        IconButton(onClick = onDelete) {
                            Icon(
                                imageVector = MathGeniusIcons.Delete,
                                contentDescription = "Delete solution"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    MathGeniusLoadingIndicator(message = "Loading solution details...")
                }
            }

            solution == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(MathGeniusSpacing.md),
                    contentAlignment = Alignment.Center
                ) {
                    MathGeniusEmptyState(
                        icon = MathGeniusIcons.Info,
                        title = "Solution Not Found",
                        description = "This saved solution is no longer available in local history.",
                        actionLabel = "Go Back",
                        onActionClick = onNavigateBack
                    )
                }
            }

            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(MathGeniusSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.md)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MathGeniusStatusIndicator(
                            label = solution.mathematicsCategory.displayName,
                            tone = StatusTone.PHASE_INFO
                        )
                        MathGeniusStatusIndicator(
                            label = solution.inputSource.displayLabel,
                            tone = StatusTone.NEUTRAL
                        )
                        MathGeniusStatusIndicator(
                            label = solution.solvingMode.displayLabel,
                            tone = StatusTone.OFFLINE_READY,
                            icon = MathGeniusIcons.OfflineReady
                        )
                    }

                    // Original Question Card
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = extended.cardSurface,
                        border = BorderStroke(1.dp, extended.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(MathGeniusSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "QUESTION",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = solution.originalQuestion,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (solution.normalizedExpression != solution.originalQuestion) {
                                Text(
                                    text = "Normalized: ${solution.normalizedExpression}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Phase 6: Interactive Geometry Diagram synchronized with active step
                    uiState.geometryDiagram?.let { diagram ->
                        InteractiveGeometryDiagramCard(
                            diagram = diagram,
                            activeStepNumber = if (uiState.showAllSteps) null else uiState.activeStep?.stepNumber,
                            canvasHeight = 250.dp,
                            interactive = true
                        )
                    }

                    // Final Answer Hero Card
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Column(
                            modifier = Modifier.padding(MathGeniusSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "FINAL ANSWER",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                            Text(
                                text = solution.finalAnswer,
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            if (uiState.alternateForms.isNotEmpty()) {
                                Text(
                                    text = uiState.alternateForms.joinToString("  •  "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f)
                                )
                            }
                        }
                    }

                    // Phase 6: Inequality Number Line Representation
                    uiState.numberLine?.let { numberLine ->
                        NumberLineCard(numberLine = numberLine)
                    }

                    // Independent Verification Card
                    uiState.verification?.let { verification ->
                        VerificationSummaryCard(verification = verification)
                    }

                    // Interactive Step-by-Step Section
                    if (uiState.steps.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Step-by-Step Explanation",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            TextButton(onClick = onToggleShowAllSteps) {
                                Text(
                                    text = if (uiState.showAllSteps) "Guided Mode" else "Show All (${uiState.steps.size})"
                                )
                            }
                        }

                        if (uiState.showAllSteps) {
                            Column(verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)) {
                                uiState.steps.forEach { step ->
                                    MathStepCard(step = step, isActive = true)
                                }
                            }
                        } else {
                            InteractiveStepWalkthrough(
                                steps = uiState.steps,
                                currentStepIndex = uiState.currentStepIndex,
                                canGoPrevious = uiState.canGoPrevious,
                                canGoNext = uiState.canGoNext,
                                onPreviousStep = onPreviousStep,
                                onNextStep = onNextStep,
                                onRestartSteps = onRestartSteps,
                                onSelectStep = onSelectStep
                            )
                        }
                    }

                    // Phase 4 & 5: Optional AI Educational Explanations (honors Solving Mode & live availability)
                    AiEducationalTutorCard(
                        aiState = uiState.aiExplanationState,
                        availability = uiState.availability,
                        activeStepNumber = uiState.activeStep?.stepNumber,
                        showMistakeInput = uiState.showMistakeInput,
                        studentAttemptInput = uiState.studentAttemptInput,
                        onRequestExplanation = onRequestAiExplanation,
                        onToggleMistakeInput = onToggleMistakeInput,
                        onStudentAttemptChanged = onStudentAttemptChanged,
                        onCancel = onCancelAiExplanation,
                        onDismiss = onDismissAiExplanation
                    )

                    Spacer(modifier = Modifier.height(MathGeniusSpacing.md))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiEducationalTutorCard(
    aiState: AiExplanationPanelState,
    availability: AppAvailabilitySnapshot,
    activeStepNumber: Int?,
    showMistakeInput: Boolean,
    studentAttemptInput: String,
    onRequestExplanation: (AiExplanationType) -> Unit,
    onToggleMistakeInput: () -> Unit,
    onStudentAttemptChanged: (String) -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    val extended = MathGeniusThemeTokens.colors
    val isLoading = aiState is AiExplanationPanelState.Loading

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = extended.cardSurface,
        border = BorderStroke(1.dp, extended.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(MathGeniusSpacing.md),
            verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "AI Tutor Explanations",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                AppAvailabilityBadge(
                    availability = availability,
                    compact = true
                )
            }

            Text(
                text = "Ask AI why a step works or request a simpler explanation. Verified answers remain unchanged.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AssistChip(
                    enabled = !isLoading,
                    onClick = { onRequestExplanation(AiExplanationType.EXPLAIN_STEP) },
                    label = {
                        Text(
                            if (activeStepNumber != null) "Explain Step $activeStepNumber" else "Explain This Step"
                        )
                    }
                )
                AssistChip(
                    enabled = !isLoading,
                    onClick = { onRequestExplanation(AiExplanationType.SIMPLER_LANGUAGE) },
                    label = { Text("Simpler Language") }
                )
                AssistChip(
                    enabled = !isLoading,
                    onClick = { onRequestExplanation(AiExplanationType.WHY_FORMULA) },
                    label = { Text("Why This Formula?") }
                )
                AssistChip(
                    enabled = !isLoading,
                    onClick = { onRequestExplanation(AiExplanationType.ANOTHER_EXAMPLE) },
                    label = { Text("Another Example") }
                )
                AssistChip(
                    enabled = !isLoading,
                    onClick = { onRequestExplanation(AiExplanationType.GIVE_HINT) },
                    label = { Text("Give Hint") }
                )
                AssistChip(
                    enabled = !isLoading,
                    onClick = onToggleMistakeInput,
                    label = { Text("Explain My Mistake") }
                )
            }

            if (showMistakeInput) {
                OutlinedTextField(
                    value = studentAttemptInput,
                    onValueChange = onStudentAttemptChanged,
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 4,
                    enabled = !isLoading,
                    label = { Text("What did you try?") },
                    placeholder = { Text("e.g., I added 7 instead of subtracting 7") }
                )
                MathGeniusSecondaryButton(
                    text = "Check My Approach with AI",
                    onClick = { onRequestExplanation(AiExplanationType.EXPLAIN_MISTAKE) },
                    enabled = !isLoading && studentAttemptInput.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            when (aiState) {
                AiExplanationPanelState.Idle -> Unit

                is AiExplanationPanelState.Loading -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MathGeniusLoadingIndicator(
                            message = "Requesting \"${aiState.requestType.label}\"..."
                        )
                        TextButton(onClick = onCancel) {
                            Text("Cancel")
                        }
                    }
                }

                is AiExplanationPanelState.Error -> {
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
                                text = aiState.message,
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

                is AiExplanationPanelState.Success -> {
                    val res = aiState.result
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = extended.infoBadgeContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, extended.infoBadgeContent.copy(alpha = 0.25f))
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
                                Text(
                                    text = res.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onDismiss) {
                                    Text("Hide")
                                }
                            }
                            Text(
                                text = res.explanation,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (res.keyTakeaway.isNotBlank()) {
                                Text(
                                    text = "Key takeaway: ${res.keyTakeaway}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            res.followUpHint?.let { hint ->
                                Text(
                                    text = "Hint: $hint",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            res.workedExample?.let { ex ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.small,
                                    color = extended.cardSurface
                                ) {
                                    Text(
                                        text = "Practice example:\n$ex",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                            Text(
                                text = res.verificationDisclaimer,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VerificationSummaryCard(
    verification: VerificationResult
) {
    val extended = MathGeniusThemeTokens.colors
    val (container, content, tone) = when (verification.status) {
        VerificationStatus.VERIFIED -> Triple(
            extended.offlineBadgeContainer,
            extended.offlineBadgeContent,
            StatusTone.OFFLINE_READY
        )
        VerificationStatus.APPROXIMATELY_VERIFIED -> Triple(
            extended.infoBadgeContainer,
            extended.infoBadgeContent,
            StatusTone.PHASE_INFO
        )
        VerificationStatus.NOT_VERIFIED, VerificationStatus.UNABLE_TO_VERIFY -> Triple(
            extended.warningBadgeContainer,
            extended.warningBadgeContent,
            StatusTone.WARNING
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = container,
        border = BorderStroke(1.dp, content.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(MathGeniusSpacing.md),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MathGeniusStatusIndicator(
                    label = verification.status.displayLabel,
                    tone = tone,
                    icon = if (verification.status == VerificationStatus.VERIFIED) {
                        MathGeniusIcons.Check
                    } else {
                        MathGeniusIcons.Info
                    }
                )
                Text(
                    text = verification.method,
                    style = MaterialTheme.typography.labelSmall,
                    color = content
                )
            }
            verification.checkExpression?.let { check ->
                Text(
                    text = check,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = content
                )
            }
            Text(
                text = verification.details,
                style = MaterialTheme.typography.bodySmall,
                color = content.copy(alpha = 0.9f)
            )
        }
    }
}

@Composable
private fun InteractiveStepWalkthrough(
    steps: List<MathStep>,
    currentStepIndex: Int,
    canGoPrevious: Boolean,
    canGoNext: Boolean,
    onPreviousStep: () -> Unit,
    onNextStep: () -> Unit,
    onRestartSteps: () -> Unit,
    onSelectStep: (Int) -> Unit
) {
    val progress = (currentStepIndex + 1).toFloat() / steps.size.coerceAtLeast(1).toFloat()

    Column(verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Step ${currentStepIndex + 1} of ${steps.size}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            TextButton(
                onClick = onRestartSteps,
                enabled = currentStepIndex > 0,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text("Restart")
            }
        }

        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )

        // Direct step selector pills
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(steps, key = { idx, step -> "${idx}_${step.stepNumber}" }) { idx, step ->
                FilterChip(
                    selected = idx == currentStepIndex,
                    onClick = { onSelectStep(idx) },
                    label = { Text("Step ${step.stepNumber}") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }
        }

        AnimatedContent(
            targetState = steps[currentStepIndex],
            label = "activeStepCard"
        ) { step ->
            MathStepCard(step = step, isActive = true)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)
        ) {
            MathGeniusSecondaryButton(
                text = "Previous",
                onClick = onPreviousStep,
                enabled = canGoPrevious,
                modifier = Modifier.weight(1f)
            )
            if (canGoNext) {
                MathGeniusPrimaryButton(
                    text = "Next Step",
                    onClick = onNextStep,
                    modifier = Modifier.weight(1f)
                )
            } else {
                MathGeniusPrimaryButton(
                    text = "Restart Steps",
                    onClick = onRestartSteps,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MathStepCard(
    step: MathStep,
    isActive: Boolean
) {
    val extended = MathGeniusThemeTokens.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = extended.cardSurface,
        border = BorderStroke(
            width = if (isActive) 1.3.dp else 1.dp,
            color = if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else extended.cardBorder
        ),
        shadowElevation = if (isActive) 1.5.dp else 0.dp
    ) {
        Column(
            modifier = Modifier.padding(MathGeniusSpacing.md),
            verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = step.stepNumber.toString(),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
                Text(
                    text = step.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Text(
                    text = step.expression,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                )
            }

            Text(
                text = step.explanation,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            step.formula?.let { formula ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = extended.infoBadgeContainer
                ) {
                    Text(
                        text = "Formula: $formula",
                        style = MaterialTheme.typography.labelMedium,
                        color = extended.infoBadgeContent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}
