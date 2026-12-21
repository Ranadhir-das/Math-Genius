package com.mathgenius.app.ui.screens.solver

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mathgenius.app.ui.designsystem.components.AppAvailabilityBadge
import com.mathgenius.app.ui.designsystem.components.InteractiveGeometryDiagramCard
import com.mathgenius.app.ui.designsystem.components.MathExpressionInputField
import com.mathgenius.app.ui.designsystem.components.MathGeniusLoadingIndicator
import com.mathgenius.app.ui.designsystem.components.MathGeniusPrimaryButton
import com.mathgenius.app.ui.designsystem.components.MathGeniusStatusIndicator
import com.mathgenius.app.ui.designsystem.components.MathKeyStyle
import com.mathgenius.app.ui.designsystem.components.MathKeypadKey
import com.mathgenius.app.ui.designsystem.components.NumberLineCard
import com.mathgenius.app.ui.designsystem.components.StatusTone
import com.mathgenius.app.ui.designsystem.icons.MathGeniusIcons
import com.mathgenius.app.ui.designsystem.theme.MathGeniusSpacing
import com.mathgenius.app.ui.designsystem.theme.MathGeniusThemeTokens
import com.mathgenius.app.ui.screens.formulas.FormulaCatalog
import com.mathgenius.app.ui.viewmodel.SolverFeedback
import com.mathgenius.app.ui.viewmodel.SolverUiState
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathInputToken
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.VerificationStatus

@Composable
fun SolverScreen(
    uiState: SolverUiState,
    onTokenClick: (MathInputToken) -> Unit,
    onExternalValueChange: (text: String, selectionStart: Int, selectionEnd: Int) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onMoveCursorLeft: () -> Unit,
    onMoveCursorRight: () -> Unit,
    onToggleKeyboardMode: () -> Unit,
    onSelectCategory: (MathCategory?) -> Unit,
    onSolveClick: () -> Unit,
    onDismissFeedback: () -> Unit,
    onOpenSolutionDetails: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onOpenAskAi: () -> Unit = {},
    onApplyTemplate: (String) -> Unit = {}
) {
    val keyHeight = if (uiState.compactKeypadLayout) 36.dp else 41.dp
    val scrollState = rememberScrollState()

    LaunchedEffect(uiState.feedback) {
        if (uiState.feedback != SolverFeedback.None) {
            scrollState.animateScrollTo(0)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = MathGeniusSpacing.md, vertical = MathGeniusSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Math Solver",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Offline calculus, geometry, trig, algebra, stats & step-by-step solver",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AppAvailabilityBadge(
                availability = uiState.availability,
                compact = true
            )
        }

        // Topic hint strip + explicit Ask AI shortcut
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            item(key = "ask_ai_shortcut") {
                AssistChip(
                    onClick = onOpenAskAi,
                    leadingIcon = {
                        Icon(
                            imageVector = MathGeniusIcons.Sparkles,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("Ask AI") }
                )
            }
            item(key = "auto_topic") {
                FilterChip(
                    selected = uiState.selectedCategory == null,
                    onClick = { onSelectCategory(null) },
                    label = { Text("Auto Topic") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }
            items(
                items = MathCategory.entries,
                key = { it.storageKey }
            ) { category ->
                FilterChip(
                    selected = uiState.selectedCategory == category,
                    onClick = {
                        onSelectCategory(if (uiState.selectedCategory == category) null else category)
                    },
                    label = { Text(category.displayName) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }
        }

        // Quick structured templates when a specific supported category is selected
        val topicTemplates = remember(uiState.selectedCategory) {
            uiState.selectedCategory?.let { FormulaCatalog.forCategory(it) }.orEmpty()
        }
        if (topicTemplates.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(items = topicTemplates, key = { "tpl_${it.id}" }) { entry ->
                    AssistChip(
                        onClick = { onApplyTemplate(entry.sampleProblem) },
                        label = { Text(entry.title) }
                    )
                }
            }
        }

        MathExpressionInputField(
            input = uiState.expressionInput,
            onValueChange = onExternalValueChange,
            onMoveCursorLeft = onMoveCursorLeft,
            onMoveCursorRight = onMoveCursorRight,
            useSystemKeyboard = uiState.useSystemKeyboard,
            onToggleKeyboardMode = onToggleKeyboardMode,
            onImeDone = onSolveClick
        )

        AnimatedVisibility(
            visible = uiState.feedback != SolverFeedback.None,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            SolverFeedbackSection(
                feedback = uiState.feedback,
                onDismiss = onDismissFeedback,
                onOpenSolutionDetails = onOpenSolutionDetails
            )
        }

        if (uiState.useSystemKeyboard) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
            ) {
                MathKeypadKey(
                    label = "Clear",
                    accessibilityLabel = "Clear expression",
                    style = MathKeyStyle.DESTRUCTIVE,
                    onClick = onClear,
                    height = 48.dp,
                    hapticEnabled = uiState.hapticFeedbackEnabled,
                    modifier = Modifier.weight(1f)
                )
                MathKeypadKey(
                    label = "Solve",
                    accessibilityLabel = "Solve expression",
                    style = MathKeyStyle.SOLVE,
                    onClick = onSolveClick,
                    height = 48.dp,
                    hapticEnabled = uiState.hapticFeedbackEnabled,
                    modifier = Modifier.weight(2.4f)
                )
            }
        } else {
            Spacer(modifier = Modifier.height(2.dp))
            MathKeypadGrid(
                keyHeight = keyHeight,
                hapticEnabled = uiState.hapticFeedbackEnabled,
                onTokenClick = onTokenClick,
                onBackspace = onBackspace,
                onClear = onClear,
                onSolveClick = onSolveClick
            )
        }
    }
}

@Composable
private fun SolverFeedbackSection(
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(MathGeniusSpacing.sm),
                    horizontalArrangement = Arrangement.Center
                ) {
                    MathGeniusLoadingIndicator(message = "Solving offline...")
                }
            }
        }

        is SolverFeedback.StructuredError -> {
            val isUnsupported = feedback.status == SolveStatus.UNSUPPORTED_OPERATION
            val container = if (isUnsupported) extended.infoBadgeContainer else extended.warningBadgeContainer
            val content = if (isUnsupported) extended.infoBadgeContent else extended.warningBadgeContent

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = container,
                border = BorderStroke(1.dp, content.copy(alpha = 0.25f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(MathGeniusSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = MathGeniusIcons.Info,
                                contentDescription = null,
                                tint = content,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = feedback.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = content
                            )
                        }
                        TextButton(
                            onClick = onDismiss,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("Dismiss", color = content)
                        }
                    }

                    Text(
                        text = feedback.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = content
                    )

                    if (!feedback.suggestion.isNullOrBlank()) {
                        Text(
                            text = "Tip: ${feedback.suggestion}",
                            style = MaterialTheme.typography.labelSmall,
                            color = content.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        is SolverFeedback.SolvedResult -> {
            val outcome = feedback.outcome
            val verification = outcome.verification
            val verificationTone = when (verification.status) {
                VerificationStatus.VERIFIED -> StatusTone.OFFLINE_READY
                VerificationStatus.APPROXIMATELY_VERIFIED -> StatusTone.PHASE_INFO
                VerificationStatus.NOT_VERIFIED, VerificationStatus.UNABLE_TO_VERIFY -> StatusTone.WARNING
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                color = extended.cardSurface,
                border = BorderStroke(1.4.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                shadowElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(MathGeniusSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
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
                                label = verification.status.displayLabel,
                                tone = verificationTone,
                                icon = if (verification.status == VerificationStatus.VERIFIED) {
                                    MathGeniusIcons.Check
                                } else {
                                    MathGeniusIcons.Info
                                }
                            )
                        }
                        TextButton(
                            onClick = onDismiss,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text("Close")
                        }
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

                    feedback.fallbackNotice?.let { notice ->
                        Text(
                            text = notice,
                            style = MaterialTheme.typography.bodySmall,
                            color = extended.infoBadgeContent
                        )
                    }

                    feedback.aiExplanation?.takeIf { it.isNotBlank() }?.let { explanation ->
                        Text(
                            text = explanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (outcome.alternateForms.isNotEmpty()) {
                        Text(
                            text = outcome.alternateForms.joinToString("  •  "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Live Geometry Diagram or Inequality Number-Line preview right inside Solver
                    outcome.geometryDiagram?.let { diagram ->
                        InteractiveGeometryDiagramCard(
                            diagram = diagram,
                            canvasHeight = 190.dp,
                            interactive = false
                        )
                    }
                    outcome.numberLine?.let { numberLine ->
                        NumberLineCard(numberLine = numberLine)
                    }

                    verification.checkExpression?.let { checkExpr ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Text(
                                text = "Verification: $checkExpr",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (outcome.steps.isNotEmpty()) {
                        Text(
                            text = "${outcome.steps.size} mathematical step(s) generated & saved to History.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (feedback.savedSolutionId != null) {
                        Spacer(modifier = Modifier.height(2.dp))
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

@Composable
private fun MathKeypadGrid(
    keyHeight: Dp,
    hapticEnabled: Boolean,
    onTokenClick: (MathInputToken) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onSolveClick: () -> Unit
) {
    val gap = 6.dp

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(gap)
    ) {
        // Row 0: Algebra & Tools (x, =, %, x², ∛)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(gap)
        ) {
            TokenKey(MathInputToken.VARIABLE_X, MathKeyStyle.FUNCTION, keyHeight, hapticEnabled, onTokenClick, Modifier.weight(1f))
            TokenKey(MathInputToken.EQUALS, MathKeyStyle.OPERATOR, keyHeight, hapticEnabled, onTokenClick, Modifier.weight(1f))
            TokenKey(MathInputToken.PERCENT, MathKeyStyle.FUNCTION, keyHeight, hapticEnabled, onTokenClick, Modifier.weight(1f))
            TokenKey(MathInputToken.SQUARED, MathKeyStyle.FUNCTION, keyHeight, hapticEnabled, onTokenClick, Modifier.weight(1f))
            TokenKey(MathInputToken.CUBE_ROOT, MathKeyStyle.FUNCTION, keyHeight, hapticEnabled, onTokenClick, Modifier.weight(1f))
        }

        // Row 1: Parentheses, Power, Square Root
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(gap)
        ) {
            TokenKey(MathInputToken.LEFT_PAREN, MathKeyStyle.FUNCTION, keyHeight, hapticEnabled, onTokenClick, Modifier.weight(1f))
            TokenKey(MathInputToken.RIGHT_PAREN, MathKeyStyle.FUNCTION, keyHeight, hapticEnabled, onTokenClick, Modifier.weight(1f))
            TokenKey(MathInputToken.POWER, MathKeyStyle.FUNCTION, keyHeight, hapticEnabled, onTokenClick, Modifier.weight(1f))
            TokenKey(MathInputToken.SQUARE_ROOT, MathKeyStyle.FUNCTION, keyHeight, hapticEnabled, onTokenClick, Modifier.weight(1f))
        }

        // Row 2: 7 8 9 ÷
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(gap)
        ) {
            TokenKey(MathInputToken.DIGIT_7, MathKeyStyle.DIGIT, keyHeight, hapticEnabled, onTokenClick, Modifier.weight(1f))
            TokenKey(MathInputToken.DIGIT_8, MathKeyStyle.DIGIT, keyHeight, hapticEnabled, onTokenClick, Modifier.weight(1f))
            TokenKey(MathInputToken.DIGIT_9, MathKeyStyle.DIGIT, keyHeight, hapticEnabled, onTokenClick, Modifier.weight(1f))
            TokenKey(MathInputToken.DIVIDE, MathKeyStyle.OPERATOR, keyHeight, hapticEnabled, onTokenClick, Modifier.weight(1f))
        }

        // Row 3: 4 5 6 ×
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(gap)
        ) {
            TokenKey(MathInputToken.DIGIT_4, MathKeyStyle.DIGIT, keyHeight, hapticEnabled, onTokenClick, Modifier.weight(1f))
            TokenKey(MathInputToken.DIGIT_5, MathKeyStyle.DIGIT, keyHeight, hapticEnabled, onTokenClick, Modifier.weight(1f))
            TokenKey(MathInputToken.DIGIT_6, MathKeyStyle.DIGIT, keyHeight, hapticEnabled, onTokenClick, Modifier.weight(1f))
            TokenKey(MathInputToken.MULTIPLY, MathKeyStyle.OPERATOR, keyHeight, hapticEnabled, onTokenClick, Modifier.weight(1f))
        }

        // Row 4: 1 2 3 −
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(gap)
        ) {
            TokenKey(MathInputToken.DIGIT_1, MathKeyStyle.DIGIT, keyHeight, hapticEnabled, onTokenClick, Modifier.weight(1f))
            TokenKey(MathInputToken.DIGIT_2, MathKeyStyle.DIGIT, keyHeight, hapticEnabled, onTokenClick, Modifier.weight(1f))
            TokenKey(MathInputToken.DIGIT_3, MathKeyStyle.DIGIT, keyHeight, hapticEnabled, onTokenClick, Modifier.weight(1f))
            TokenKey(MathInputToken.SUBTRACT, MathKeyStyle.OPERATOR, keyHeight, hapticEnabled, onTokenClick, Modifier.weight(1f))
        }

        // Row 5: Clear, 0, Decimal, +
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(gap)
        ) {
            MathKeypadKey(
                label = "Clear",
                accessibilityLabel = "Clear expression",
                style = MathKeyStyle.DESTRUCTIVE,
                onClick = onClear,
                height = keyHeight,
                hapticEnabled = hapticEnabled,
                modifier = Modifier.weight(1f)
            )
            TokenKey(MathInputToken.DIGIT_0, MathKeyStyle.DIGIT, keyHeight, hapticEnabled, onTokenClick, Modifier.weight(1f))
            TokenKey(MathInputToken.DECIMAL, MathKeyStyle.DIGIT, keyHeight, hapticEnabled, onTokenClick, Modifier.weight(1f))
            TokenKey(MathInputToken.ADD, MathKeyStyle.OPERATOR, keyHeight, hapticEnabled, onTokenClick, Modifier.weight(1f))
        }

        // Row 6: Backspace + Solve
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(gap)
        ) {
            MathKeypadKey(
                label = "Backspace",
                accessibilityLabel = "Backspace",
                style = MathKeyStyle.FUNCTION,
                icon = MathGeniusIcons.Backspace,
                onClick = onBackspace,
                height = keyHeight,
                hapticEnabled = hapticEnabled,
                modifier = Modifier.weight(1.3f)
            )
            MathKeypadKey(
                label = "Solve",
                accessibilityLabel = "Solve expression",
                style = MathKeyStyle.SOLVE,
                onClick = onSolveClick,
                height = keyHeight,
                hapticEnabled = hapticEnabled,
                modifier = Modifier.weight(2.7f)
            )
        }
    }
}

@Composable
private fun TokenKey(
    token: MathInputToken,
    style: MathKeyStyle,
    height: Dp,
    hapticEnabled: Boolean,
    onTokenClick: (MathInputToken) -> Unit,
    modifier: Modifier = Modifier
) {
    MathKeypadKey(
        label = token.displayText,
        accessibilityLabel = token.accessibilityLabel,
        style = style,
        onClick = { onTokenClick(token) },
        height = height,
        hapticEnabled = hapticEnabled,
        modifier = modifier
    )
}
