package com.mathgenius.app.ui.screens.scanner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mathgenius.app.ui.designsystem.components.MathGeniusPrimaryButton
import com.mathgenius.app.ui.designsystem.components.MathGeniusStatusIndicator
import com.mathgenius.app.ui.designsystem.components.StatusTone
import com.mathgenius.app.ui.designsystem.icons.MathGeniusIcons
import com.mathgenius.app.ui.designsystem.theme.MathGeniusSpacing
import com.mathgenius.app.ui.designsystem.theme.MathGeniusThemeTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerScreen(
    onNavigateBack: () -> Unit,
    onOpenSolver: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = MathGeniusThemeTokens.colors
    val primary = MaterialTheme.colorScheme.primary

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("Scan Question") },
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
                .padding(horizontal = MathGeniusSpacing.md, vertical = MathGeniusSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp),
                shape = MaterialTheme.shapes.extraLarge,
                color = extended.cardSurface,
                border = BorderStroke(1.dp, extended.cardBorder)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(MathGeniusSpacing.xl),
                    contentAlignment = Alignment.Center
                ) {
                    // Pure Compose viewfinder artwork — zero bundled camera/OCR dependencies in Phase 1
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val corner = 28.dp.toPx()
                        val stroke = 3.5.dp.toPx()
                        val w = size.width
                        val h = size.height
                        val color = primary.copy(alpha = 0.72f)

                        // Top-left
                        drawLine(color, Offset(0f, corner), Offset(0f, 0f), stroke, StrokeCap.Round)
                        drawLine(color, Offset(0f, 0f), Offset(corner, 0f), stroke, StrokeCap.Round)
                        // Top-right
                        drawLine(color, Offset(w - corner, 0f), Offset(w, 0f), stroke, StrokeCap.Round)
                        drawLine(color, Offset(w, 0f), Offset(w, corner), stroke, StrokeCap.Round)
                        // Bottom-left
                        drawLine(color, Offset(0f, h - corner), Offset(0f, h), stroke, StrokeCap.Round)
                        drawLine(color, Offset(0f, h), Offset(corner, h), stroke, StrokeCap.Round)
                        // Bottom-right
                        drawLine(color, Offset(w - corner, h), Offset(w, h), stroke, StrokeCap.Round)
                        drawLine(color, Offset(w, h - corner), Offset(w, h), stroke, StrokeCap.Round)
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)
                    ) {
                        MathGeniusStatusIndicator(
                            label = "Phase 3 • Offline OCR",
                            tone = StatusTone.PHASE_INFO,
                            icon = MathGeniusIcons.ScanQuestion
                        )
                        Text(
                            text = "Camera Scanner Placeholder",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "On-device equation recognition will connect here through OfflineQuestionRecognizer.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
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
                    verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
                ) {
                    Text(
                        text = "Planned Phase 3 Capabilities",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    ScannerBullet("Lightweight offline OCR optimized for 3GB and 4GB RAM devices")
                    ScannerBullet("Automatic transfer of scanned text into the Math Expression editor")
                    ScannerBullet("Camera permission requested only when Phase 3 scanning ships")
                }
            }

            MathGeniusPrimaryButton(
                text = "Type Question Instead",
                leadingIcon = MathGeniusIcons.TypeQuestion,
                onClick = onOpenSolver,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(MathGeniusSpacing.sm))
        }
    }
}

@Composable
private fun ScannerBullet(text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = MathGeniusIcons.Check,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
