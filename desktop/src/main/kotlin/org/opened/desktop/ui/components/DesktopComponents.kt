package org.opened.desktop.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppIconButton
import org.opened.app.ui.theme.AppTheme
import org.opened.desktop.DesktopThemeMode
import java.util.Locale

@Composable
fun DesktopCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    subtle: Boolean = false,
    borderColor: Color? = null,
    contentPadding: Dp = AppTheme.spacing.cardPadding,
    content: @Composable ColumnScope.() -> Unit
) {
    AppCard(
        modifier = modifier,
        onClick = onClick,
        subtle = subtle,
        borderColor = borderColor,
        contentPadding = PaddingValues(contentPadding),
        content = content
    )
}

@Composable
fun DesktopPillBadge(
    text: String,
    color: Color = AppTheme.colors.primary,
    containerColor: Color = color.copy(alpha = 0.14f),
    modifier: Modifier = Modifier
) {
    AppBadge(
        text = text,
        color = color,
        containerColor = containerColor,
        modifier = modifier
    )
}

@Composable
fun DesktopPageHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {}
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.header)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppTheme.sizes.topBarHeight)
                .padding(horizontal = spacing.lg, vertical = spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                if (onBack != null) {
                    AppIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary,
                        onClick = onBack
                    )
                    Spacer(modifier = Modifier.width(spacing.xs))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                actions()
            }
        }
        if (!colors.isBorderless) {
            HorizontalDivider(color = colors.border)
        }
    }
}

@Composable
fun DesktopThemeSwitcher(
    currentMode: DesktopThemeMode,
    onSelectMode: (DesktopThemeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    // Concise 3-mode sidebar quick switch: Dark, White, or Borderless Zen (preserving light/dark polarity)
    val quickItems = listOf(
        Triple(
            "Dark",
            Icons.Default.DarkMode,
            if (currentMode.isBorderless) DesktopThemeMode.ZEN_DARK else DesktopThemeMode.MODERN_DARK
        ) to (currentMode.isDark && !currentMode.isBorderless && currentMode != DesktopThemeMode.EXISTING),
        Triple(
            "Light",
            Icons.Default.LightMode,
            if (currentMode.isBorderless) DesktopThemeMode.LINEN_LIGHT else DesktopThemeMode.MODERN_WHITE
        ) to (!currentMode.isDark && !currentMode.isBorderless),
        Triple(
            "Zen",
            Icons.Default.AutoAwesome,
            when {
                currentMode == DesktopThemeMode.ZEN_DARK -> DesktopThemeMode.LINEN_LIGHT
                currentMode == DesktopThemeMode.LINEN_LIGHT -> DesktopThemeMode.ZEN_DARK
                currentMode.isDark -> DesktopThemeMode.ZEN_DARK
                else -> DesktopThemeMode.LINEN_LIGHT
            }
        ) to (currentMode.isBorderless || currentMode == DesktopThemeMode.EXISTING)
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(colors.surfaceSubtle)
            .let { if (colors.isBorderless) it else it.border(1.dp, colors.border, MaterialTheme.shapes.small) }
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        quickItems.forEach { (item, selected) ->
            val (label, icon, targetMode) = item
            val interactionSource = remember { MutableInteractionSource() }
            val isHovered by interactionSource.collectIsHoveredAsState()
            val isFocused by interactionSource.collectIsFocusedAsState()
            val bg = when {
                selected -> colors.primary
                isHovered -> colors.surfaceHover
                else -> Color.Transparent
            }
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 34.dp)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.material3.ripple(),
                        onClick = { onSelectMode(targetMode) }
                    ),
                shape = MaterialTheme.shapes.extraSmall,
                color = bg,
                border = if (isFocused) BorderStroke(1.5.dp, colors.primary) else null
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (selected) colors.onPrimary else colors.textMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) colors.onPrimary else colors.textMuted,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
fun DesktopEmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit = {}
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    Box(
        modifier = modifier.fillMaxWidth().padding(spacing.lg),
        contentAlignment = Alignment.Center
    ) {
        AppCard(
            modifier = Modifier.widthIn(max = 460.dp),
            contentPadding = PaddingValues(spacing.xl)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = colors.primarySoft,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(AppTheme.sizes.iconLg)
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
                Spacer(modifier = Modifier.height(spacing.xs))
                action()
            }
        }
    }
}

fun sanitizeDisplayExamText(text: String): String {
    return text
        .replace("\\%", "%")
        .replace("\\$", "$")
        .replace("\\&", "&")
        .replace("\\#", "#")
        .replace(Regex("""`?\[\[(.*?)\]\]`?""")) { it.groupValues[1] }
        .replace("✦", "")
        .replace("★", "")
}

fun formatRemainingClock(seconds: Int): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) {
        String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}
