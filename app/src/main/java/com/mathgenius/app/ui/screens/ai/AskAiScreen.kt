package com.mathgenius.app.ui.screens.ai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mathgenius.app.domain.contract.AiGivenValue
import com.mathgenius.app.domain.repository.LocalVerificationOutcome
import com.mathgenius.app.ui.designsystem.components.AppAvailabilityBadge
import com.mathgenius.app.ui.designsystem.components.MathGeniusLoadingIndicator
import com.mathgenius.app.ui.designsystem.components.MathGeniusPrimaryButton
import com.mathgenius.app.ui.designsystem.components.MathGeniusSecondaryButton
import com.mathgenius.app.ui.designsystem.components.MathGeniusStatusIndicator
import com.mathgenius.app.ui.designsystem.components.StatusTone
import com.mathgenius.app.ui.designsystem.icons.MathGeniusIcons
import com.mathgenius.app.ui.designsystem.theme.MathGeniusSpacing
import com.mathgenius.app.ui.designsystem.theme.MathGeniusThemeTokens
import com.mathgenius.app.ui.viewmodel.AiAssistantResultState
import com.mathgenius.app.ui.viewmodel.AiAssistantUiState
import com.mathgenius.app.ui.viewmodel.AiQuestionMode
import com.mathgenius.math.model.VerificationStatus

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AskAiScreen(
    uiState: AiAssistantUiState,
    onModeSelected: (AiQuestionMode) -> Unit,
    onQuestionTextChanged: (String) -> Unit,
    onUseSamplePrompt: (String, AiQuestionMode) -> Unit,
    onSubmitQuestion: () -> Unit,
    onRequestHint: () -> Unit,
    onCancelRequest: () -> Unit,
    onEditableExpressionChanged: (String) -> Unit,
    onVerifyConfirmedExpressionLocally: () -> Unit,
    onOpenSolutionDetails: (Long) -> Unit,
    onOpenOfflineSolver: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = MathGeniusThemeTokens.colors
    val isLoading = uiState.resultState is AiAssistantResultState.Loading

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("Ask AI Tutor") },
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
                    AppAvailabilityBadge(
                        availability = uiState.availability,
                        compact = true,
                        modifier = Modifier.padding(end = MathGeniusSpacing.sm)
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = MathGeniusSpacing.md, vertical = MathGeniusSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.md)
        ) {
            // Live Connectivity & Solving Mode Banner
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = extended.cardSurface,
                border = BorderStroke(1.dp, extended.cardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppAvailabilityBadge(availability = uiState.availability)
                        Text(
                            text = "Mode: ${uiState.availability.solvingModePreference.shortLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = uiState.availability.detailMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Mode Switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
            ) {
                AiQuestionMode.entries.forEach { mode ->
                    FilterChip(
                        selected = uiState.mode == mode,
                        onClick = { onModeSelected(mode) },
                        label = { Text(mode.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }

            // Input Card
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
                    Text(
                        text = if (uiState.mode == AiQuestionMode.NATURAL_QUESTION) {
                            "Ask a mathematics question in plain English"
                        } else {
                            "Paste or type a word problem"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedTextField(
                        value = uiState.questionText,
                        onValueChange = onQuestionTextChanged,
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                        maxLines = 6,
                        enabled = !isLoading,
                        placeholder = {
                            Text(
                                text = if (uiState.mode == AiQuestionMode.NATURAL_QUESTION) {
                                    "e.g., What is 20 percent of 500?"
                                } else {
                                    "e.g., A shopkeeper increases the price of an item by 15%. Its original price was 200. What is the new price?"
                                }
                            )
                        }
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AssistChip(
                            onClick = {
                                onUseSamplePrompt("What is 20 percent of 500?", AiQuestionMode.NATURAL_QUESTION)
                            },
                            label = { Text("20% of 500") }
                        )
                        AssistChip(
                            onClick = {
                                onUseSamplePrompt(
                                    "A shopkeeper increases the price of an item by 15%. Its original price was 200. What is the new price?",
                                    AiQuestionMode.WORD_PROBLEM
                                )
                            },
                            label = { Text("Shopkeeper 15% increase") }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
                    ) {
                        MathGeniusPrimaryButton(
                            text = if (uiState.mode == AiQuestionMode.NATURAL_QUESTION) {
                                "Understand Question"
                            } else {
                                "Solve Word Problem"
                            },
                            onClick = onSubmitQuestion,
                            isLoading = isLoading,
                            enabled = !isLoading,
                            modifier = Modifier.weight(1.25f)
                        )
                        MathGeniusSecondaryButton(
                            text = "Give Hint",
                            onClick = onRequestHint,
                            enabled = !isLoading,
                            modifier = Modifier.weight(0.75f)
                        )
                    }

                    Text(
                        text = "AI translates & explains. Supported calculations are always computed and verified locally by Math Genius's offline engine.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Dynamic Result Area
            when (val result = uiState.resultState) {
                AiAssistantResultState.Idle -> Unit

                is AiAssistantResultState.Loading -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = extended.cardSurface,
                        border = BorderStroke(1.dp, extended.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(MathGeniusSpacing.lg),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)
                        ) {
                            MathGeniusLoadingIndicator(message = result.statusMessage)
                            TextButton(onClick = onCancelRequest) {
                                Text("Cancel Request")
                            }
                        }
                    }
                }

                is AiAssistantResultState.Error -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier.padding(MathGeniusSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)
                        ) {
                            Text(
                                text = result.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = result.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
                            ) {
                                if (result.canRetry) {
                                    MathGeniusPrimaryButton(
                                        text = "Retry",
                                        onClick = onSubmitQuestion,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                MathGeniusSecondaryButton(
                                    text = "Solve Offline Instead",
                                    onClick = onOpenOfflineSolver,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                is AiAssistantResultState.SolvedLocallyFallback -> {
                    val solved = result.solved
                    val tone = when (solved.verification.status) {
                        VerificationStatus.VERIFIED -> StatusTone.OFFLINE_READY
                        VerificationStatus.APPROXIMATELY_VERIFIED -> StatusTone.PHASE_INFO
                        VerificationStatus.NOT_VERIFIED,
                        VerificationStatus.UNABLE_TO_VERIFY -> StatusTone.WARNING
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = extended.cardSurface,
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier.padding(MathGeniusSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MathGeniusStatusIndicator(
                                    label = solved.verification.status.displayLabel,
                                    tone = tone,
                                    icon = if (solved.verification.status == VerificationStatus.VERIFIED) {
                                        MathGeniusIcons.Check
                                    } else {
                                        MathGeniusIcons.Info
                                    }
                                )
                                MathGeniusStatusIndicator(
                                    label = "Offline Fallback",
                                    tone = StatusTone.PHASE_INFO
                                )
                            }
                            Text(
                                text = result.fallbackNotice,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = solved.finalAnswer,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${solved.verification.method}: ${solved.verification.details}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            result.savedSolutionId?.let { id ->
                                MathGeniusPrimaryButton(
                                    text = "View Step-by-Step Solution (${solved.steps.size})",
                                    onClick = { onOpenSolutionDetails(id) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                is AiAssistantResultState.UnsupportedOffline -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = extended.warningBadgeContainer.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, extended.warningBadgeContent.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier.padding(MathGeniusSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)
                        ) {
                            MathGeniusStatusIndicator(
                                label = "Online Assistance Required",
                                tone = StatusTone.WARNING,
                                icon = MathGeniusIcons.Info
                            )
                            Text(
                                text = result.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = result.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
                            ) {
                                if (result.canRetryOnline) {
                                    MathGeniusPrimaryButton(
                                        text = "Retry Online",
                                        onClick = onSubmitQuestion,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                MathGeniusSecondaryButton(
                                    text = "Open Offline Solver",
                                    onClick = onOpenOfflineSolver,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                is AiAssistantResultState.HintReady -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = extended.infoBadgeContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, extended.infoBadgeContent.copy(alpha = 0.30f))
                    ) {
                        Column(
                            modifier = Modifier.padding(MathGeniusSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
                        ) {
                            MathGeniusStatusIndicator(
                                label = "Hint Only — Answer Withheld",
                                tone = StatusTone.PHASE_INFO
                            )
                            Text(
                                text = result.hint.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = result.hint.explanation,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (result.hint.keyTakeaway.isNotBlank()) {
                                Text(
                                    text = "Key idea: ${result.hint.keyTakeaway}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = result.hint.verificationDisclaimer,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                is AiAssistantResultState.QuestionUnderstood -> {
                    StructuredAiAnalysisSection(
                        intent = result.verified.aiUnderstanding.mathematicalIntent,
                        givenValues = result.verified.aiUnderstanding.givenValues,
                        variables = result.verified.aiUnderstanding.variables,
                        strategyOrSteps = listOfNotNull(
                            result.verified.aiUnderstanding.proposedSolutionStrategy.takeIf { it.isNotBlank() }
                        ),
                        explanation = result.verified.aiUnderstanding.explanation,
                        ambiguities = result.verified.aiUnderstanding.ambiguities,
                        requiresHumanConfirmation = result.verified.aiUnderstanding.requiresHumanConfirmation,
                        editableExpression = result.editableExpression,
                        localVerification = result.verified.localVerification,
                        providerTag = result.verified.aiUnderstanding.providerTag,
                        onEditableExpressionChanged = onEditableExpressionChanged,
                        onVerifyLocally = onVerifyConfirmedExpressionLocally,
                        onOpenSolutionDetails = onOpenSolutionDetails
                    )
                }

                is AiAssistantResultState.WordProblemInterpreted -> {
                    StructuredAiAnalysisSection(
                        intent = result.verified.aiInterpretation.mathematicalIntent,
                        givenValues = result.verified.aiInterpretation.givenValues,
                        variables = result.verified.aiInterpretation.unknownVariables,
                        strategyOrSteps = result.verified.aiInterpretation.stepPlan,
                        explanation = result.verified.aiInterpretation.explanation,
                        ambiguities = result.verified.aiInterpretation.ambiguities,
                        requiresHumanConfirmation = result.verified.aiInterpretation.requiresHumanConfirmation,
                        editableExpression = result.editableExpression,
                        localVerification = result.verified.localVerification,
                        providerTag = result.verified.aiInterpretation.providerTag,
                        onEditableExpressionChanged = onEditableExpressionChanged,
                        onVerifyLocally = onVerifyConfirmedExpressionLocally,
                        onOpenSolutionDetails = onOpenSolutionDetails
                    )
                }
            }

            Spacer(modifier = Modifier.height(MathGeniusSpacing.md))
        }
    }
}

@Composable
private fun StructuredAiAnalysisSection(
    intent: String,
    givenValues: List<AiGivenValue>,
    variables: List<String>,
    strategyOrSteps: List<String>,
    explanation: String,
    ambiguities: List<String>,
    requiresHumanConfirmation: Boolean,
    editableExpression: String,
    localVerification: LocalVerificationOutcome,
    providerTag: String,
    onEditableExpressionChanged: (String) -> Unit,
    onVerifyLocally: () -> Unit,
    onOpenSolutionDetails: (Long) -> Unit
) {
    val extended = MathGeniusThemeTokens.colors

    // 1. Authoritative Local Calculation & Verification Card (ALWAYS owned by :math-core)
    when (localVerification) {
        is LocalVerificationOutcome.DeterministicSolved -> {
            val solved = localVerification.solved
            val tone = when (solved.verification.status) {
                VerificationStatus.VERIFIED -> StatusTone.OFFLINE_READY
                VerificationStatus.APPROXIMATELY_VERIFIED -> StatusTone.PHASE_INFO
                VerificationStatus.NOT_VERIFIED,
                VerificationStatus.UNABLE_TO_VERIFY -> StatusTone.WARNING
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = extended.cardSurface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(MathGeniusSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MathGeniusStatusIndicator(
                            label = solved.verification.status.displayLabel,
                            tone = tone,
                            icon = if (solved.verification.status == VerificationStatus.VERIFIED) {
                                MathGeniusIcons.Check
                            } else {
                                MathGeniusIcons.Info
                            }
                        )
                        MathGeniusStatusIndicator(
                            label = "Computed Locally",
                            tone = StatusTone.PHASE_INFO
                        )
                    }
                    Text(
                        text = "Deterministic Final Answer",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = solved.finalAnswer,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${solved.verification.method}: ${solved.verification.details}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    localVerification.savedSolutionId?.let { id ->
                        MathGeniusPrimaryButton(
                            text = "View Step-by-Step Solution (${solved.steps.size})",
                            onClick = { onOpenSolutionDetails(id) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        is LocalVerificationOutcome.NotLocallyVerified -> {
            // Explicitly NEVER green Verified!
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = extended.warningBadgeContainer.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, extended.warningBadgeContent.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier.padding(MathGeniusSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
                ) {
                    MathGeniusStatusIndicator(
                        label = "${localVerification.verification.status.displayLabel} • AI Explanation Only",
                        tone = StatusTone.WARNING,
                        icon = MathGeniusIcons.Info
                    )
                    Text(
                        text = localVerification.reason,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }

    // 2. Structured Formulation & Human Confirmation Editor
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
                    text = "AI Mathematical Breakdown",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (requiresHumanConfirmation) {
                    MathGeniusStatusIndicator(
                        label = "Confirm Expression",
                        tone = StatusTone.WARNING
                    )
                }
            }

            if (intent.isNotBlank()) {
                Text(
                    text = "Intent: ${intent.replace('_', ' ')}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (givenValues.isNotEmpty()) {
                Text(
                    text = "Given values: " + givenValues.joinToString(" • ") { "${it.name} = ${it.value}" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (variables.isNotEmpty()) {
                Text(
                    text = "Variables: ${variables.joinToString(", ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            OutlinedTextField(
                value = editableExpression,
                onValueChange = onEditableExpressionChanged,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Structured Mathematical Expression") },
                placeholder = { Text("Edit or confirm expression for local engine") }
            )

            MathGeniusSecondaryButton(
                text = "Verify & Solve Locally",
                leadingIcon = MathGeniusIcons.Check,
                onClick = onVerifyLocally,
                enabled = editableExpression.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            )

            if (ambiguities.isNotEmpty()) {
                ambiguities.forEach { note ->
                    Text(
                        text = "• Ambiguity: $note",
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.warningBadgeContent
                    )
                }
            }

            if (explanation.isNotBlank()) {
                Text(
                    text = explanation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (strategyOrSteps.isNotEmpty()) {
                strategyOrSteps.forEachIndexed { idx, step ->
                    Text(
                        text = "${idx + 1}. $step",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (providerTag.isNotBlank()) {
                Text(
                    text = "AI Interpreter: $providerTag",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
