package com.mathgenius.app.ui.screens.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mathgenius.app.R
import com.mathgenius.app.domain.model.AppAvailabilitySnapshot
import com.mathgenius.app.ui.designsystem.components.AppAvailabilityBadge
import com.mathgenius.app.ui.designsystem.components.MathCategoryCard
import com.mathgenius.app.ui.designsystem.components.MathGeniusEmptyState
import com.mathgenius.app.ui.designsystem.components.MathGeniusLoadingIndicator
import com.mathgenius.app.ui.designsystem.components.MathGeniusStatusIndicator
import com.mathgenius.app.ui.designsystem.components.SectionHeading
import com.mathgenius.app.ui.designsystem.components.SolutionHistoryCard
import com.mathgenius.app.ui.designsystem.components.StatusTone
import com.mathgenius.app.ui.designsystem.icons.MathGeniusIcons
import com.mathgenius.app.ui.designsystem.icons.MathGeniusLogoMark
import com.mathgenius.app.ui.designsystem.theme.MathGeniusSpacing
import com.mathgenius.app.ui.designsystem.theme.MathGeniusThemeTokens
import com.mathgenius.app.ui.viewmodel.HomeUiState
import com.mathgenius.math.model.MathCategory

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onScanQuestionClick: () -> Unit,
    onTypeQuestionClick: () -> Unit,
    onAskAiClick: () -> Unit,
    onCategoryClick: (MathCategory) -> Unit,
    onHistoryClick: () -> Unit,
    onFormulaLibraryClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onSolutionClick: (Long) -> Unit,
    onToggleBookmark: (Long, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val categoryColumns = if (maxWidth >= 600.dp) 3 else 2
        val categoryRows = remember(uiState.categories, categoryColumns) {
            uiState.categories.chunked(categoryColumns)
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = MathGeniusSpacing.md,
                vertical = MathGeniusSpacing.md
            ),
            verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.lg)
        ) {
            item(key = "header", contentType = "header") {
                HomeTopHeader(onSettingsClick = onSettingsClick)
            }

            item(key = "hero", contentType = "hero") {
                WelcomeActionHero(
                    availability = uiState.availability,
                    onScanQuestionClick = onScanQuestionClick,
                    onTypeQuestionClick = onTypeQuestionClick
                )
            }

            item(key = "quick_tools", contentType = "quick_tools") {
                Column(verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)) {
                    QuickNavigationRow(
                        onHistoryClick = onHistoryClick,
                        onFormulaLibraryClick = onFormulaLibraryClick
                    )
                    QuickShortcutCard(
                        title = "Ask AI Tutor",
                        subtitle = "Word problems, hints & plain-English explanations (verified locally)",
                        icon = MathGeniusIcons.Sparkles,
                        iconContainer = MaterialTheme.colorScheme.tertiaryContainer,
                        iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                        onClick = onAskAiClick,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item(key = "categories_heading", contentType = "section_heading") {
                SectionHeading(
                    title = "Mathematics Topics",
                    subtitle = "All 8 topics active offline — Arithmetic to Calculus"
                )
            }

            items(
                items = categoryRows,
                key = { row -> row.joinToString("_") { it.storageKey } },
                contentType = { "category_row" }
            ) { rowCategories ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)
                ) {
                    rowCategories.forEach { category ->
                        MathCategoryCard(
                            category = category,
                            onClick = { onCategoryClick(category) },
                            showDescription = uiState.showCategoryDescriptions,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat(categoryColumns - rowCategories.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            item(key = "recent_heading", contentType = "section_heading") {
                SectionHeading(
                    title = "Recent Solutions",
                    subtitle = "Saved offline on your device",
                    actionLabel = "View all",
                    onActionClick = onHistoryClick
                )
            }

            if (uiState.isLoading) {
                item(key = "recent_loading", contentType = "loading") {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        MathGeniusLoadingIndicator(message = "Loading recent solutions...")
                    }
                }
            } else if (uiState.recentSolutions.isEmpty()) {
                item(key = "recent_empty", contentType = "empty") {
                    MathGeniusEmptyState(
                        icon = MathGeniusIcons.History,
                        title = "No solutions saved yet",
                        description = "Solve an arithmetic, fraction, percentage, or algebra problem offline and your step-by-step solutions will appear here automatically.",
                        actionLabel = "Open Solver",
                        onActionClick = onTypeQuestionClick
                    )
                }
            } else {
                items(
                    items = uiState.recentSolutions,
                    key = { it.id },
                    contentType = { "solution_card" }
                ) { record ->
                    SolutionHistoryCard(
                        solution = record,
                        onClick = { onSolutionClick(record.id) },
                        onToggleBookmark = { onToggleBookmark(record.id, record.isBookmarked) }
                    )
                }
            }

            item(key = "bottom_spacer", contentType = "spacer") {
                Spacer(modifier = Modifier.height(MathGeniusSpacing.xs))
            }
        }
    }
}

@Composable
private fun HomeTopHeader(
    onSettingsClick: () -> Unit
) {
    val extended = MathGeniusThemeTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm),
            modifier = Modifier.weight(1f)
        ) {
            MathGeniusLogoMark(size = 44.dp)
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.app_tagline),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Surface(
            shape = CircleShape,
            color = extended.cardSurface,
            border = BorderStroke(1.dp, extended.cardBorder)
        ) {
            IconButton(onClick = onSettingsClick) {
                Icon(
                    imageVector = MathGeniusIcons.Settings,
                    contentDescription = "Open Settings",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun WelcomeActionHero(
    availability: AppAvailabilitySnapshot,
    onScanQuestionClick: () -> Unit,
    onTypeQuestionClick: () -> Unit
) {
    val extended = MathGeniusThemeTokens.colors
    val gradient = remember(extended.heroGradientStart, extended.heroGradientEnd) {
        Brush.linearGradient(
            colors = listOf(extended.heroGradientStart, extended.heroGradientEnd)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(gradient)
            .padding(MathGeniusSpacing.lg)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.md)
        ) {
            AppAvailabilityBadge(availability = availability)

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Welcome back, learner",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                Text(
                    text = "Build or scan a problem to prepare for clear, step-by-step math guidance.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.88f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)
            ) {
                Button(
                    onClick = onScanQuestionClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF2836A8)
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(
                        imageVector = MathGeniusIcons.ScanQuestion,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Scan Question",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onTypeQuestionClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.65f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color.White.copy(alpha = 0.14f),
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(
                        imageVector = MathGeniusIcons.TypeQuestion,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Type Question",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickNavigationRow(
    onHistoryClick: () -> Unit,
    onFormulaLibraryClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)
    ) {
        QuickShortcutCard(
            title = "History",
            subtitle = "Saved solutions",
            icon = MathGeniusIcons.History,
            iconContainer = MaterialTheme.colorScheme.primaryContainer,
            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
            onClick = onHistoryClick,
            modifier = Modifier.weight(1f)
        )
        QuickShortcutCard(
            title = "Formula Library",
            subtitle = "Offline reference",
            icon = MathGeniusIcons.Formulas,
            iconContainer = MaterialTheme.colorScheme.secondaryContainer,
            iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
            onClick = onFormulaLibraryClick,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun QuickShortcutCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconContainer: Color,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = MathGeniusThemeTokens.colors
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = extended.cardSurface),
        border = BorderStroke(1.dp, extended.cardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp, pressedElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(MathGeniusSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(iconContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
