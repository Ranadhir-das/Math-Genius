package com.mathgenius.app.ui.screens.category

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mathgenius.app.ui.designsystem.components.MathGeniusPrimaryButton
import com.mathgenius.app.ui.designsystem.components.MathGeniusStatusIndicator
import com.mathgenius.app.ui.designsystem.components.StatusTone
import com.mathgenius.app.ui.designsystem.icons.MathGeniusIcons
import com.mathgenius.app.ui.designsystem.theme.MathGeniusSpacing
import com.mathgenius.app.ui.designsystem.theme.MathGeniusThemeTokens
import com.mathgenius.app.ui.screens.formulas.FormulaCatalog
import com.mathgenius.math.model.MathCategory

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryOverviewScreen(
    category: MathCategory,
    isOfflineEngineSupported: Boolean,
    onNavigateBack: () -> Unit,
    onOpenSolverForCategory: (MathCategory) -> Unit,
    modifier: Modifier = Modifier,
    onTryExampleInSolver: (MathCategory, String) -> Unit = { cat, _ -> onOpenSolverForCategory(cat) }
) {
    val extended = MathGeniusThemeTokens.colors
    val accent = extended.categoryAccent(category)
    val examples = remember(category) { FormulaCatalog.forCategory(category) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(category.displayName) },
                windowInsets = WindowInsets(0, 0, 0, 0),
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(MathGeniusSpacing.md),
            verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.md)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                color = extended.cardSurface,
                border = BorderStroke(1.dp, extended.cardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(MathGeniusSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.md)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(accent.container),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = category.symbolBadge,
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                color = accent.content
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            MathGeniusStatusIndicator(
                                label = if (isOfflineEngineSupported) {
                                    "Offline Engine Active"
                                } else {
                                    "Planned • Future Phase"
                                },
                                tone = if (isOfflineEngineSupported) {
                                    StatusTone.OFFLINE_READY
                                } else {
                                    StatusTone.PHASE_INFO
                                },
                                icon = if (isOfflineEngineSupported) MathGeniusIcons.OfflineReady else null
                            )
                            Text(
                                text = category.displayName,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Text(
                        text = category.shortDescription,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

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
                        text = if (isOfflineEngineSupported) "Supported Offline Capabilities" else "Planned Capabilities",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    category.plannedCapabilities.forEach { capability ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = MathGeniusIcons.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(16.dp)
                            )
                            Text(
                                text = capability,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (isOfflineEngineSupported && examples.isNotEmpty()) {
                Text(
                    text = "Quick Interactive Examples",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                examples.take(6).forEach { ex ->
                    Card(
                        onClick = { onTryExampleInSolver(category, ex.sampleProblem) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = extended.cardSurface),
                        border = BorderStroke(1.dp, extended.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(MathGeniusSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ex.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = ex.sampleProblem,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Icon(
                                imageVector = MathGeniusIcons.ChevronRight,
                                contentDescription = "Open example in Solver",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = extended.infoBadgeContainer
            ) {
                Text(
                    text = if (isOfflineEngineSupported) {
                        "${category.displayName} is solved deterministically offline with step-by-step explanations${if (category == MathCategory.GEOMETRY || category == MathCategory.TRIGONOMETRY) ", interactive diagrams," else ""} and independent verification."
                    } else {
                        "${category.displayName} is not yet supported in the offline deterministic engine. Attempting unsupported operations returns an honest status message instead of fabricated results."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = extended.infoBadgeContent,
                    modifier = Modifier.padding(MathGeniusSpacing.md)
                )
            }

            MathGeniusPrimaryButton(
                text = if (isOfflineEngineSupported) {
                    "Solve ${category.displayName} Offline"
                } else {
                    "Open Solver (${category.displayName})"
                },
                leadingIcon = MathGeniusIcons.TypeQuestion,
                onClick = { onOpenSolverForCategory(category) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
