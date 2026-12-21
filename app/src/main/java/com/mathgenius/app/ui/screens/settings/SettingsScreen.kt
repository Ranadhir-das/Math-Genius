package com.mathgenius.app.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.mathgenius.app.BuildConfig
import com.mathgenius.app.domain.model.AppLanguage
import com.mathgenius.app.domain.model.SolvingModePreference
import com.mathgenius.app.domain.model.ThemePreference
import com.mathgenius.app.ui.designsystem.components.AppAvailabilityBadge
import com.mathgenius.app.ui.designsystem.components.MathGeniusPrimaryButton
import com.mathgenius.app.ui.designsystem.components.MathGeniusSecondaryButton
import com.mathgenius.app.ui.designsystem.components.MathGeniusStatusIndicator
import com.mathgenius.app.ui.designsystem.components.StatusTone
import com.mathgenius.app.ui.designsystem.icons.MathGeniusIcons
import com.mathgenius.app.ui.designsystem.theme.MathGeniusSpacing
import com.mathgenius.app.ui.designsystem.theme.MathGeniusThemeTokens
import com.mathgenius.app.ui.viewmodel.BackendHealthUiState
import com.mathgenius.app.ui.viewmodel.SettingsUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onNavigateBack: () -> Unit,
    onThemeSelected: (ThemePreference) -> Unit,
    onLanguageSelected: (AppLanguage) -> Unit,
    onHapticFeedbackChanged: (Boolean) -> Unit,
    onCompactKeypadChanged: (Boolean) -> Unit,
    onShowCategoryDescriptionsChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onSolvingModeSelected: (SolvingModePreference) -> Unit = {},
    onSaveAiBackendUrl: (String) -> Unit = {},
    onTestBackendConnection: () -> Unit = {}
) {
    val prefs = uiState.preferences
    var urlDraft by remember(uiState.effectiveBackendUrl) {
        mutableStateOf(uiState.effectiveBackendUrl)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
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
            verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.lg)
        ) {
            SettingsSectionCard(
                title = "Appearance",
                subtitle = "Choose how Math Genius looks on your screen"
            ) {
                ThemePreference.entries.forEachIndexed { index, option ->
                    val icon = when (option) {
                        ThemePreference.SYSTEM -> MathGeniusIcons.ThemeSystem
                        ThemePreference.LIGHT -> MathGeniusIcons.ThemeLight
                        ThemePreference.DARK -> MathGeniusIcons.ThemeDark
                    }
                    ThemeOptionRow(
                        icon = icon,
                        label = option.label,
                        description = option.description,
                        selected = prefs.themePreference == option,
                        onClick = { onThemeSelected(option) }
                    )
                    if (index < ThemePreference.entries.lastIndex) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(horizontal = MathGeniusSpacing.md)
                        )
                    }
                }
            }

            SettingsSectionCard(
                title = "Language",
                subtitle = "Initial release ships in English with localization hooks ready"
            ) {
                AppLanguage.entries.forEach { language ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.RadioButton) { onLanguageSelected(language) }
                            .padding(horizontal = MathGeniusSpacing.md, vertical = MathGeniusSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)
                    ) {
                        Icon(
                            imageVector = MathGeniusIcons.Language,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = language.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Default study language (${language.code.uppercase()})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        RadioButton(
                            selected = prefs.language == language,
                            onClick = null
                        )
                    }
                }
            }

            SettingsSectionCard(
                title = "Interface Preferences",
                subtitle = "Lightweight display options saved via DataStore"
            ) {
                PreferenceToggleRow(
                    title = "Keypad tactile feedback",
                    description = "Subtle vibration when tapping math keys",
                    checked = prefs.hapticFeedbackEnabled,
                    onCheckedChange = onHapticFeedbackChanged
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(horizontal = MathGeniusSpacing.md)
                )
                PreferenceToggleRow(
                    title = "Compact math keypad",
                    description = "Tighter key height for smaller phone screens",
                    checked = prefs.compactKeypadLayout,
                    onCheckedChange = onCompactKeypadChanged
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(horizontal = MathGeniusSpacing.md)
                )
                PreferenceToggleRow(
                    title = "Show topic descriptions",
                    description = "Display short summaries on Home topic cards",
                    checked = prefs.showCategoryDescriptions,
                    onCheckedChange = onShowCategoryDescriptionsChanged
                )
            }

            SettingsSectionCard(
                title = "Solving Mode",
                subtitle = "Choose how Math Genius switches between offline math and online AI"
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = MathGeniusSpacing.md, vertical = MathGeniusSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        AppAvailabilityBadge(availability = uiState.availability)
                    }
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(horizontal = MathGeniusSpacing.md)
                    )
                    SolvingModePreference.entries.forEachIndexed { index, modeOption ->
                        val modeIcon = when (modeOption) {
                            SolvingModePreference.AUTOMATIC -> MathGeniusIcons.Sparkles
                            SolvingModePreference.OFFLINE_ONLY -> MathGeniusIcons.OfflineReady
                            SolvingModePreference.ONLINE_PREFERRED -> MathGeniusIcons.Check
                        }
                        ThemeOptionRow(
                            icon = modeIcon,
                            label = modeOption.label,
                            description = modeOption.description,
                            selected = prefs.solvingModePreference == modeOption,
                            onClick = { onSolvingModeSelected(modeOption) }
                        )
                        if (index < SolvingModePreference.entries.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(horizontal = MathGeniusSpacing.md)
                            )
                        }
                    }
                }
            }

            SettingsSectionCard(
                title = "Online AI Backend (Optional)",
                subtitle = "Connect to the Math Genius Django REST API for word problems and AI explanations"
            ) {
                Column(
                    modifier = Modifier.padding(MathGeniusSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)
                ) {
                    OutlinedTextField(
                        value = urlDraft,
                        onValueChange = { urlDraft = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Backend Base URL") },
                        placeholder = { Text("https://api.example.com/") }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
                    ) {
                        MathGeniusSecondaryButton(
                            text = "Save URL",
                            onClick = { onSaveAiBackendUrl(urlDraft) },
                            modifier = Modifier.weight(1f)
                        )
                        MathGeniusPrimaryButton(
                            text = "Test Connection",
                            onClick = onTestBackendConnection,
                            isLoading = uiState.backendHealth is BackendHealthUiState.Checking,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    when (val health = uiState.backendHealth) {
                        BackendHealthUiState.Idle -> Unit
                        BackendHealthUiState.Checking -> {
                            Text(
                                text = "Checking /api/v1/health/...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        is BackendHealthUiState.Connected -> {
                            val statusLabel = if (health.health.aiConfigured) {
                                "Connected • ${health.health.aiProvider} (${health.health.aiModel})"
                            } else {
                                "Backend Online • Provider Key Pending"
                            }
                            MathGeniusStatusIndicator(
                                label = statusLabel,
                                tone = if (health.health.aiConfigured) StatusTone.OFFLINE_READY else StatusTone.WARNING,
                                icon = MathGeniusIcons.Check
                            )
                        }
                        is BackendHealthUiState.Unavailable -> {
                            MathGeniusStatusIndicator(
                                label = "Backend Unavailable",
                                tone = StatusTone.WARNING,
                                icon = MathGeniusIcons.Info
                            )
                            Text(
                                text = health.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "No API keys are stored on Android. Camera photos are never uploaded automatically, and offline solving always works independently.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            SettingsSectionCard(
                title = "About Math Genius",
                subtitle = "Offline-first educational architecture"
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(MathGeniusSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MathGeniusStatusIndicator(
                            label = "Offline-First",
                            tone = StatusTone.OFFLINE_READY,
                            icon = MathGeniusIcons.OfflineReady
                        )
                        MathGeniusStatusIndicator(
                            label = "No Account Required",
                            tone = StatusTone.NEUTRAL
                        )
                    }
                    Spacer(modifier = Modifier.height(MathGeniusSpacing.xxs))
                    Text(
                        text = "Version ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Your preferences and solution history remain on your device. No login, tracking, or cloud account is required.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(MathGeniusSpacing.sm))
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    val extended = MathGeniusThemeTokens.colors
    Column(verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)) {
        Column(modifier = Modifier.padding(horizontal = 4.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = extended.cardSurface,
            border = BorderStroke(1.dp, extended.cardBorder)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun ThemeOptionRow(
    icon: ImageVector,
    label: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = MathGeniusSpacing.md, vertical = MathGeniusSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        RadioButton(
            selected = selected,
            onClick = null
        )
    }
}

@Composable
private fun PreferenceToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(horizontal = MathGeniusSpacing.md, vertical = MathGeniusSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MathGeniusSpacing.sm)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null
        )
    }
}
