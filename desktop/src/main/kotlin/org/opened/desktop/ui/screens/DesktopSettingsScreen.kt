package org.opened.desktop.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppTopBar
import org.opened.app.ui.designsystem.SectionHeader
import org.opened.app.ui.theme.ClassicDarkAppColors
import org.opened.app.ui.theme.DarkAppColors
import org.opened.app.ui.theme.LightAppColors
import org.opened.app.ui.theme.LinenLightAppColors
import org.opened.app.ui.theme.NordicDarkAppColors
import org.opened.app.ui.theme.SepiaLightAppColors
import org.opened.app.ui.theme.ZenDarkAppColors
import org.opened.app.ui.platform.LocalPlatformBackupSection
import org.opened.app.ui.platform.openEdViewModel
import org.opened.app.ui.settings.ActiveModelSettingsSection
import org.opened.app.ui.settings.AiProviderSettingsSection
import org.opened.app.ui.settings.AppearanceAccessibilitySettingsSection
import org.opened.app.ui.settings.GeneratePromptDialog
import org.opened.app.ui.settings.SettingsViewModel
import org.opened.app.ui.settings.CheckForUpdatesCard
import org.opened.app.ui.settings.TokenCostTrackerSection
import org.opened.app.ui.settings.TutorPersonaSettingsSection
import org.opened.app.ui.theme.AppTheme
import org.opened.desktop.DesktopThemeMode

private enum class DesktopSettingsCategory(val label: String, val icon: ImageVector) {
    APPEARANCE("Themes & Display", Icons.Default.Palette),
    AI_ENGINE("AI Engine & Models", Icons.Default.Key),
    TOKEN_USAGE("Token & Cost Usage", Icons.Default.Paid),
    PERSONA("Tutor Persona & Prompts", Icons.Default.Psychology),
    SYNC_BACKUP("Sync, Backup & Export", Icons.Default.CloudSync)
}

@Composable
fun DesktopSettingsScreen(
    currentThemeMode: DesktopThemeMode,
    onSelectThemeMode: (DesktopThemeMode) -> Unit,
    onNavigateBack: (() -> Unit)? = null,
    viewModel: SettingsViewModel = openEdViewModel()
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedCategory by remember { mutableStateOf(DesktopSettingsCategory.APPEARANCE) }

    LaunchedEffect(uiState.statusMessage, uiState.errorMessage) {
        val msg = uiState.statusMessage ?: uiState.errorMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatus()
        }
    }

    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(colors.background)
        ) {
            AppTopBar(
                title = "Settings",
                subtitle = "${uiState.selectedProvider.displayName} • ${uiState.uiDensity.label} density",
                onNavigateBack = onNavigateBack
            )

            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                // Left Category Rail
                Column(
                    modifier = Modifier
                        .width(224.dp)
                        .fillMaxHeight()
                        .background(colors.sidebar)
                        .padding(spacing.md),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    DesktopSettingsCategory.entries.forEach { cat ->
                        val active = selectedCategory == cat
                        val interactionSource = remember { MutableInteractionSource() }
                        val hovered by interactionSource.collectIsHoveredAsState()
                        val shape = MaterialTheme.shapes.small
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = AppTheme.sizes.minTouchTarget)
                                .clip(shape)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = androidx.compose.material3.ripple()
                                ) { selectedCategory = cat },
                            shape = shape,
                            color = when {
                                active -> colors.primarySoft
                                hovered -> colors.surfaceSubtle
                                else -> Color.Transparent
                            },
                            border = if (active) BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f)) else null
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = cat.icon,
                                    contentDescription = null,
                                    tint = if (active) colors.primary else colors.textMuted,
                                    modifier = Modifier.size(AppTheme.sizes.iconMd)
                                )
                                Spacer(modifier = Modifier.width(spacing.sm))
                                Text(
                                    text = cat.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) colors.primary else colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (!colors.isBorderless) {
                    Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(colors.border))
                }

                // Right Category Stage
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = spacing.xl, vertical = spacing.lg),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 820.dp)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(spacing.sectionGap)
                    ) {
                        when (selectedCategory) {
                            DesktopSettingsCategory.APPEARANCE -> {
                                AppearanceAccessibilitySettingsSection(
                                    uiState = uiState,
                                    viewModel = viewModel,
                                    topSlot = {
                                        DesktopThemePickerGrid(
                                            currentThemeMode = currentThemeMode,
                                            onSelectThemeMode = onSelectThemeMode
                                        )
                                    }
                                )
                            }
                            DesktopSettingsCategory.AI_ENGINE -> {
                                AiProviderSettingsSection(uiState = uiState, viewModel = viewModel)
                                ActiveModelSettingsSection(uiState = uiState, viewModel = viewModel)
                            }
                            DesktopSettingsCategory.TOKEN_USAGE -> {
                                TokenCostTrackerSection(
                                    summary = uiState.tokenCostSummary,
                                    onClearHistory = viewModel::clearTokenUsageLogs,
                                    monthlySpendUsd = uiState.monthlySpendUsd,
                                    monthlyBudgetUsd = uiState.monthlyBudgetUsd,
                                    onUpdateMonthlyBudget = viewModel::setMonthlyBudgetUsd
                                )
                            }
                            DesktopSettingsCategory.PERSONA -> {
                                TutorPersonaSettingsSection(uiState = uiState, viewModel = viewModel)
                            }
                            DesktopSettingsCategory.SYNC_BACKUP -> {
                                LocalPlatformBackupSection.current(uiState, viewModel)
                                CheckForUpdatesCard()
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiState.showGeneratePromptDialog) {
        GeneratePromptDialog(
            uiState = uiState,
            onDraftChange = viewModel::setPromptIdeaDraft,
            onGenerate = viewModel::generateSystemInstructionPrompt,
            onApply = viewModel::applyGeneratedPrompt,
            onDismiss = viewModel::closeGeneratePromptDialog
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopThemePickerGrid(
    currentThemeMode: DesktopThemeMode,
    onSelectThemeMode: (DesktopThemeMode) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    SectionHeader(
        title = "Themes (Dark, Light & 2026 Borderless)",
        infoText = "Includes 2026 tonal borderless themes (Zen Ink, Nordic, Soft Linen, Warm Sepia) and framed workspaces."
    )
    Spacer(modifier = Modifier.height(spacing.xs))
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        maxItemsInEachRow = 4
    ) {
        DesktopThemeMode.entries.forEach { mode ->
            val isSelected = currentThemeMode == mode
            val previewPalette = when (mode) {
                DesktopThemeMode.MODERN_DARK -> DarkAppColors
                DesktopThemeMode.MODERN_WHITE -> LightAppColors
                DesktopThemeMode.ZEN_DARK -> ZenDarkAppColors
                DesktopThemeMode.NORDIC_DARK -> NordicDarkAppColors
                DesktopThemeMode.LINEN_LIGHT -> LinenLightAppColors
                DesktopThemeMode.SEPIA_LIGHT -> SepiaLightAppColors
                DesktopThemeMode.EXISTING -> ClassicDarkAppColors
            }
            val previewIcon = when {
                mode == DesktopThemeMode.EXISTING -> Icons.Default.AutoAwesome
                mode.isDark -> Icons.Default.DarkMode
                else -> Icons.Default.LightMode
            }

            AppCard(
                onClick = { onSelectThemeMode(mode) },
                selected = isSelected,
                modifier = Modifier.weight(1f, fill = true).widthIn(min = 150.dp),
                contentPadding = PaddingValues(spacing.sm)
            ) {
                // Realistic miniature window preview showing framed vs borderless tonal card layering
                Surface(
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = MaterialTheme.shapes.small,
                    color = previewPalette.background,
                    border = if (mode.isBorderless) null else BorderStroke(1.dp, previewPalette.border)
                ) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.width(24.dp).fillMaxHeight().background(previewPalette.sidebar))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .padding(6.dp)
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                shape = MaterialTheme.shapes.extraSmall,
                                color = previewPalette.surface,
                                border = if (mode.isBorderless) null else BorderStroke(1.dp, previewPalette.border)
                            ) {
                                Box(modifier = Modifier.padding(6.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .width(32.dp)
                                            .height(7.dp)
                                            .clip(MaterialTheme.shapes.extraSmall)
                                            .background(previewPalette.primary)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(spacing.xs))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            previewIcon,
                            contentDescription = null,
                            tint = if (isSelected) colors.primary else colors.textMuted,
                            modifier = Modifier.size(AppTheme.sizes.iconXs)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (mode.isBorderless) {
                        AppBadge(text = "Borderless", color = colors.primary)
                    }
                    if (isSelected) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(Icons.Default.Check, contentDescription = "Selected", tint = colors.primary, modifier = Modifier.size(AppTheme.sizes.iconXs))
                    }
                }
            }
        }
    }
}
