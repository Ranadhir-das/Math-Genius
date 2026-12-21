package com.mathgenius.app.ui.screens.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.mathgenius.app.ui.designsystem.components.MathGeniusEmptyState
import com.mathgenius.app.ui.designsystem.components.MathGeniusLoadingIndicator
import com.mathgenius.app.ui.designsystem.components.MathGeniusSecondaryButton
import com.mathgenius.app.ui.designsystem.components.MathGeniusStatusIndicator
import com.mathgenius.app.ui.designsystem.components.SolutionHistoryCard
import com.mathgenius.app.ui.designsystem.components.StatusTone
import com.mathgenius.app.ui.designsystem.icons.MathGeniusIcons
import com.mathgenius.app.ui.designsystem.theme.MathGeniusSpacing
import com.mathgenius.app.ui.viewmodel.HistoryFilter
import com.mathgenius.app.ui.viewmodel.HistoryUiState

@Composable
fun HistoryScreen(
    uiState: HistoryUiState,
    onSelectFilter: (HistoryFilter) -> Unit,
    onSolutionClick: (Long) -> Unit,
    onToggleBookmark: (Long, Boolean) -> Unit,
    onDeleteSolution: (Long) -> Unit,
    onOpenSolver: () -> Unit,
    modifier: Modifier = Modifier,
    onLoadMore: () -> Unit = {}
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = MathGeniusSpacing.md, vertical = MathGeniusSpacing.md),
        verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Solution History",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Stored locally via Room on your device",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            MathGeniusStatusIndicator(
                label = "${uiState.totalCount} Saved",
                tone = StatusTone.NEUTRAL
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
        ) {
            HistoryFilter.entries.forEach { filter ->
                val count = when (filter) {
                    HistoryFilter.ALL -> uiState.totalCount
                    HistoryFilter.BOOKMARKED -> uiState.bookmarkedCount
                }
                FilterChip(
                    selected = uiState.selectedFilter == filter,
                    onClick = { onSelectFilter(filter) },
                    label = { Text("${filter.label} ($count)") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }
        }

        if (uiState.isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                MathGeniusLoadingIndicator(message = "Reading local solution history...")
            }
        } else if (uiState.solutions.isEmpty()) {
            val isBookmarkedFilter = uiState.selectedFilter == HistoryFilter.BOOKMARKED
            MathGeniusEmptyState(
                icon = if (isBookmarkedFilter) MathGeniusIcons.BookmarkOutline else MathGeniusIcons.History,
                title = if (isBookmarkedFilter) {
                    "No bookmarked solutions"
                } else {
                    "Your solution history is empty"
                },
                description = if (isBookmarkedFilter) {
                    "Bookmark important solved problems to keep them pinned for quick exam revision."
                } else {
                    "Solve a math problem in the Solver tab to automatically record verified answers and step-by-step explanations offline."
                },
                actionLabel = if (isBookmarkedFilter) null else "Go to Solver",
                onActionClick = if (isBookmarkedFilter) null else onOpenSolver,
                modifier = Modifier.padding(top = MathGeniusSpacing.md)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = MathGeniusSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)
            ) {
                items(
                    items = uiState.solutions,
                    key = { it.id },
                    contentType = { "history_item" }
                ) { record ->
                    SolutionHistoryCard(
                        solution = record,
                        onClick = { onSolutionClick(record.id) },
                        onToggleBookmark = { onToggleBookmark(record.id, record.isBookmarked) },
                        onDelete = { onDeleteSolution(record.id) }
                    )
                }
                if (uiState.hasMore) {
                    item(key = "load_more", contentType = "load_more") {
                        MathGeniusSecondaryButton(
                            text = "Load more solutions (${uiState.solutions.size} shown)",
                            onClick = onLoadMore,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = MathGeniusSpacing.xs)
                        )
                    }
                }
            }
        }
    }
}
