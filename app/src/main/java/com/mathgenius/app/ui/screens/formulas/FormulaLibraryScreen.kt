package com.mathgenius.app.ui.screens.formulas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mathgenius.app.ui.designsystem.components.MathGeniusStatusIndicator
import com.mathgenius.app.ui.designsystem.components.StatusTone
import com.mathgenius.app.ui.designsystem.icons.MathGeniusIcons
import com.mathgenius.app.ui.designsystem.theme.MathGeniusSpacing
import com.mathgenius.app.ui.designsystem.theme.MathGeniusThemeTokens
import com.mathgenius.math.model.MathCategory

@Composable
fun FormulaLibraryScreen(
    onCategoryClick: (MathCategory) -> Unit,
    modifier: Modifier = Modifier,
    onTryFormulaInSolver: (MathCategory, String) -> Unit = { cat, _ -> onCategoryClick(cat) }
) {
    val extended = MathGeniusThemeTokens.colors
    var selectedCategoryKey by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedCategory = remember(selectedCategoryKey) {
        selectedCategoryKey?.let { MathCategory.fromStorageKey(it) }
    }
    val filterCategories = remember {
        listOf(
            MathCategory.CALCULUS,
            MathCategory.GEOMETRY,
            MathCategory.TRIGONOMETRY,
            MathCategory.ALGEBRA,
            MathCategory.STATISTICS,
            MathCategory.PROBABILITY,
            MathCategory.ARITHMETIC,
            MathCategory.FRACTIONS
        )
    }
    val visibleEntries = remember(selectedCategory) {
        if (selectedCategory == null) {
            FormulaCatalog.entries
        } else {
            FormulaCatalog.forCategory(selectedCategory)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = MathGeniusSpacing.md,
            vertical = MathGeniusSpacing.md
        ),
        verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)
    ) {
        item(key = "header", contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Formula Library",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Offline reference formulas & interactive examples",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                MathGeniusStatusIndicator(
                    label = "Offline Ready",
                    tone = StatusTone.OFFLINE_READY,
                    icon = MathGeniusIcons.OfflineReady
                )
            }
        }

        item(key = "category_filters", contentType = "filters") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                item(key = "all") {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategoryKey = null },
                        label = { Text("All (${FormulaCatalog.entries.size})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
                items(
                    items = filterCategories,
                    key = { it.storageKey }
                ) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = {
                            selectedCategoryKey = if (selectedCategory == cat) null else cat.storageKey
                        },
                        label = { Text(cat.displayName) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }
        }

        items(
            items = visibleEntries,
            key = { it.id },
            contentType = { "formula_entry" }
        ) { entry ->
            val accent = extended.categoryAccent(entry.category)
            Card(
                onClick = { onTryFormulaInSolver(entry.category, entry.sampleProblem) },
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = extended.cardSurface),
                border = BorderStroke(1.dp, extended.cardBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp, pressedElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(MathGeniusSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(accent.container),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = entry.category.symbolBadge,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = accent.content
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = entry.category.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = { onTryFormulaInSolver(entry.category, entry.sampleProblem) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("Try")
                        }
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Text(
                            text = entry.formula,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }

                    Text(
                        text = entry.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Example: ${entry.sampleProblem}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (selectedCategory == null) {
            item(key = "calculus_scope_note", contentType = "note") {
                Card(
                    onClick = { onCategoryClick(MathCategory.CALCULUS) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = extended.infoBadgeContainer.copy(alpha = 0.55f)),
                    border = BorderStroke(1.dp, extended.cardBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(MathGeniusSpacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.md)
                    ) {
                        Icon(
                            imageVector = MathGeniusIcons.Info,
                            contentDescription = null,
                            tint = extended.infoBadgeContent,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Calculus Offline Scope",
                                style = MaterialTheme.typography.titleSmall,
                                color = extended.infoBadgeContent
                            )
                            Text(
                                text = "Single-variable differentiation, elementary & polynomial integration, standard limits, tangent lines, and degree ≤ 3 extrema run 100% offline. Partial derivatives and non-elementary integrals remain honestly marked unsupported.",
                                style = MaterialTheme.typography.bodySmall,
                                color = extended.infoBadgeContent.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
            }
        }
    }
}
