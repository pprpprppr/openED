package org.opened.app.ui.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.opened.app.ui.theme.AppDensity
import org.opened.app.ui.theme.AppTheme
import org.opened.app.ui.theme.OpenEDTheme

@Composable
fun DesignSystemGalleryContent() {
    val spacing = AppTheme.spacing
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        AppTopBar(
            title = "Design System",
            subtitle = "Density: ${AppTheme.density.label}",
            onNavigateBack = {},
            actions = {
                AppIconButton(
                    icon = Icons.Default.Add,
                    contentDescription = "Add item",
                    onClick = {}
                )
            }
        )

        StatusBanner(
            title = "API Key Required",
            message = "Configure your provider key in Settings to generate courses.",
            severity = StatusSeverity.WARNING,
            icon = Icons.Default.Key,
            actionLabel = "Configure",
            onAction = {}
        )

        SectionHeader(
            title = "Selection & Actions",
            count = 3,
            infoText = "Unified selection chips and 48dp touch-target buttons."
        )

        SelectionChips(
            options = listOf(
                SelectionChipOption("gemini", "Gemini"),
                SelectionChipOption("claude", "Claude"),
                SelectionChipOption("openai", "OpenAI")
            ),
            isSelected = { it == "gemini" },
            onSelect = {}
        )

        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            AppButton(
                text = "Primary",
                onClick = {},
                variant = AppButtonVariant.PRIMARY,
                leadingIcon = Icons.Default.AutoAwesome
            )
            AppButton(
                text = "Tonal",
                onClick = {},
                variant = AppButtonVariant.TONAL
            )
            AppButton(
                text = "Outlined",
                onClick = {},
                variant = AppButtonVariant.OUTLINED
            )
        }

        AppCard(onClick = {}) {
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                AppBadge(text = "CERTIFICATION")
                AppBadge(text = "84%", color = AppTheme.colors.success)
            }
            Text("Distributed Systems & Raft Consensus")
            SettingsToggleRow(
                title = "Compact Layout",
                subtitle = "Higher information density with 48dp touch targets.",
                checked = AppTheme.density == AppDensity.COMPACT,
                onCheckedChange = {}
            )
        }

        AppTextField(
            value = "eBPF Kernel Programming",
            onValueChange = {},
            label = "Target Topic",
            leadingIcon = Icons.Default.School,
            modifier = Modifier.fillMaxWidth()
        )

        EmptyState(
            icon = Icons.Default.School,
            title = "No Courses Yet",
            description = "Create your first personalized self-study course.",
            actionLabel = "New Course",
            actionIcon = Icons.Default.Add,
            onAction = {}
        )
    }
}

@Preview
@Composable
private fun DesignSystemLightCompactPreview() {
    OpenEDTheme(darkTheme = false, density = AppDensity.COMPACT) {
        Surface(color = AppTheme.colors.background) {
            DesignSystemGalleryContent()
        }
    }
}

@Preview
@Composable
private fun DesignSystemDarkCompactPreview() {
    OpenEDTheme(darkTheme = true, density = AppDensity.COMPACT) {
        Surface(color = AppTheme.colors.background) {
            DesignSystemGalleryContent()
        }
    }
}

@Preview
@Composable
private fun DesignSystemLightComfortablePreview() {
    OpenEDTheme(darkTheme = false, density = AppDensity.COMFORTABLE) {
        Surface(color = AppTheme.colors.background) {
            DesignSystemGalleryContent()
        }
    }
}
