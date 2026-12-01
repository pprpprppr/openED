package org.opened.app.ui.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.opened.app.ui.theme.AppTheme

enum class StatusSeverity {
    INFO,
    SUCCESS,
    WARNING,
    ERROR
}

@Composable
fun StatusBanner(
    message: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    severity: StatusSeverity = StatusSeverity.INFO,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null
) {
    val colors = AppTheme.colors
    val sizes = AppTheme.sizes
    val spacing = AppTheme.spacing
    val shape = MaterialTheme.shapes.medium

    val (fg, bg, defaultIcon) = when (severity) {
        StatusSeverity.INFO -> Triple(colors.info, colors.infoSoft, Icons.Default.Info)
        StatusSeverity.SUCCESS -> Triple(colors.success, colors.successSoft, Icons.Default.CheckCircle)
        StatusSeverity.WARNING -> Triple(colors.warning, colors.warningSoft, Icons.Default.WarningAmber)
        StatusSeverity.ERROR -> Triple(colors.danger, colors.dangerSoft, Icons.Default.ErrorOutline)
    }

    val effectiveClick = onClick ?: onAction
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = sizes.minTouchTarget)
            .clip(shape)
            .let { if (effectiveClick != null) it.clickable(onClick = effectiveClick) else it },
        shape = shape,
        color = bg,
        border = if (colors.isBorderless) null else BorderStroke(1.dp, fg.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.md, vertical = spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon ?: defaultIcon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(sizes.iconMd)
                )
                Spacer(modifier = Modifier.width(spacing.sm))
                Column(modifier = Modifier.weight(1f)) {
                    if (!title.isNullOrBlank()) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(modifier = Modifier.width(spacing.xs))
                AppButton(
                    text = actionLabel,
                    onClick = onAction,
                    variant = AppButtonVariant.GHOST,
                    compactHeight = true
                )
            }
            if (onDismiss != null) {
                AppIconButton(
                    icon = Icons.Default.Close,
                    contentDescription = "Dismiss",
                    onClick = onDismiss,
                    tint = colors.textMuted,
                    iconSize = sizes.iconSm
                )
            }
        }
    }
}
