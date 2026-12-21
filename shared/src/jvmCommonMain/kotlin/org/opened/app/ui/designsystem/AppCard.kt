package org.opened.app.ui.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.opened.app.ui.theme.AppTheme

/**
 * Flat bordered card backed by [AppTheme] tokens. Supports hover and keyboard focus states
 * when [onClick] is provided, and avoids expensive drop-shadows on long lists.
 */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    subtle: Boolean = false,
    selected: Boolean = false,
    borderColor: Color? = null,
    containerColor: Color? = null,
    shape: Shape = MaterialTheme.shapes.medium,
    contentPadding: PaddingValues = PaddingValues(AppTheme.spacing.cardPadding),
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = AppTheme.colors
    val isClickable = onClick != null
    val interactionSource: MutableInteractionSource?
    val isHovered: Boolean
    val isFocused: Boolean
    if (isClickable) {
        val source = remember { MutableInteractionSource() }
        val hovered by source.collectIsHoveredAsState()
        val focused by source.collectIsFocusedAsState()
        interactionSource = source
        isHovered = hovered
        isFocused = focused
    } else {
        interactionSource = null
        isHovered = false
        isFocused = false
    }

    val resolvedBg = containerColor ?: when {
        selected -> colors.primarySoft
        subtle && isHovered && isClickable -> colors.surfaceHover
        subtle -> colors.surfaceSubtle
        isHovered && isClickable -> colors.surfaceSubtle
        else -> colors.surface
    }
    val resolvedBorder: BorderStroke? = when {
        isFocused && isClickable -> BorderStroke(1.5.dp, colors.primary)
        selected -> BorderStroke(if (isClickable) 1.5.dp else 1.dp, colors.primary)
        borderColor != null -> BorderStroke(1.dp, borderColor)
        colors.isBorderless -> null
        isHovered && isClickable -> BorderStroke(1.dp, colors.borderStrong)
        else -> BorderStroke(1.dp, colors.border)
    }

    val clickableModifier = if (onClick != null && interactionSource != null) {
        Modifier
            .defaultMinSize(minHeight = AppTheme.sizes.minTouchTarget)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
    } else {
        Modifier
    }

    Surface(
        modifier = modifier.then(clickableModifier),
        shape = shape,
        color = resolvedBg,
        border = resolvedBorder,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

/**
 * Compact status/category pill badge with >= 4.5:1 foreground contrast.
 */
@Composable
fun AppBadge(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = AppTheme.colors.primary,
    containerColor: Color = color.copy(alpha = 0.14f)
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraSmall,
        color = containerColor
    ) {
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}
