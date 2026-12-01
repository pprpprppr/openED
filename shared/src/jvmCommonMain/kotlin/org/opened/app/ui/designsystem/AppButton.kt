package org.opened.app.ui.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.opened.app.ui.theme.AppTheme

enum class AppButtonVariant {
    PRIMARY,
    TONAL,
    OUTLINED,
    GHOST,
    DESTRUCTIVE
}

/**
 * Compact, density-aware button that preserves a >= 48dp interactive touch target while
 * displaying a sleek visual pill that expands cleanly with system font scaling.
 */
@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: AppButtonVariant = AppButtonVariant.PRIMARY,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    compactHeight: Boolean = false,
    shape: Shape = MaterialTheme.shapes.small,
    contentPadding: PaddingValues? = null
) {
    val colors = AppTheme.colors
    val sizes = AppTheme.sizes
    val spacing = AppTheme.spacing
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()

    val isEnabled = enabled && !loading
    val visualHeight = if (compactHeight) sizes.smallButtonHeight else sizes.buttonHeight
    val resolvedPadding = contentPadding ?: PaddingValues(
        horizontal = if (compactHeight) spacing.sm + 2.dp else spacing.md,
        vertical = 6.dp
    )

    val (bg, fg, border) = when (variant) {
        AppButtonVariant.PRIMARY -> Triple(
            if (isHovered && isEnabled) colors.primary.copy(alpha = 0.9f) else colors.primary,
            colors.onPrimary,
            if (isFocused) BorderStroke(2.dp, colors.borderStrong) else null
        )
        AppButtonVariant.TONAL -> Triple(
            if (isHovered && isEnabled) {
                colors.primarySoft.copy(alpha = (colors.primarySoft.alpha * 1.35f).coerceAtMost(0.95f))
            } else {
                colors.primarySoft
            },
            colors.onPrimarySoft,
            if (isFocused) BorderStroke(1.5.dp, colors.primary) else null
        )
        AppButtonVariant.OUTLINED -> Triple(
            if (isHovered && isEnabled) colors.surfaceSubtle else Color.Transparent,
            colors.textPrimary,
            BorderStroke(if (isFocused) 1.5.dp else 1.dp, if (isFocused) colors.primary else colors.borderStrong)
        )
        AppButtonVariant.GHOST -> Triple(
            if (isHovered && isEnabled) colors.surfaceSubtle else Color.Transparent,
            colors.primary,
            if (isFocused) BorderStroke(1.5.dp, colors.primary) else null
        )
        AppButtonVariant.DESTRUCTIVE -> Triple(
            if (isHovered && isEnabled) colors.dangerSoft else Color.Transparent,
            colors.danger,
            BorderStroke(if (isFocused) 1.5.dp else 1.dp, colors.danger.copy(alpha = 0.55f))
        )
    }

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = sizes.minTouchTarget, minHeight = sizes.minTouchTarget)
            .clip(shape)
            .clickable(
                enabled = isEnabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .defaultMinSize(minHeight = visualHeight)
                .alpha(if (isEnabled) 1f else 0.45f),
            shape = shape,
            color = bg,
            contentColor = fg,
            border = border,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Row(
                modifier = Modifier.padding(resolvedPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(sizes.iconXs),
                        strokeWidth = 2.dp,
                        color = fg
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                } else if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        modifier = Modifier.size(sizes.iconSm)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (variant == AppButtonVariant.PRIMARY) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!loading && trailingIcon != null) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = trailingIcon,
                        contentDescription = null,
                        modifier = Modifier.size(sizes.iconSm)
                    )
                }
            }
        }
    }
}

/**
 * Icon button enforcing a 48dp touch target, hover/focus highlight, and mandatory [contentDescription].
 */
@Composable
fun AppIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = AppTheme.colors.textPrimary,
    containerColor: Color = Color.Transparent,
    iconSize: Dp = AppTheme.sizes.iconMd
) {
    val colors = AppTheme.colors
    val sizes = AppTheme.sizes
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()

    val resolvedContainer = when {
        isHovered && enabled -> colors.surfaceSubtle
        else -> containerColor
    }
    val border = if (isFocused && enabled) BorderStroke(1.5.dp, colors.primary) else null

    Box(
        modifier = modifier
            .size(sizes.minTouchTarget)
            .clip(CircleShape)
            .semantics { this.contentDescription = contentDescription }
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = false, radius = 22.dp),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.size(34.dp).alpha(if (enabled) 1f else 0.4f),
            shape = CircleShape,
            color = resolvedContainer,
            border = border
        ) {
            Box(contentAlignment = Alignment.Center) {
                CompositionLocalProvider(LocalContentColor provides tint) {
                    Icon(
                        imageVector = icon,
                        contentDescription = contentDescription,
                        tint = tint,
                        modifier = Modifier.size(iconSize)
                    )
                }
            }
        }
    }
}
