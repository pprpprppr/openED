package org.opened.app.ui.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.opened.app.ui.theme.AppTheme

/**
 * Unified selectable/action chip replacing inconsistent FilterChip / SegmentedButton / Surface pills.
 * Enforces a >= 48dp touch target vertically while maintaining a compact visual chip height.
 */
@Composable
fun AppChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    showCheckWhenSelected: Boolean = true,
    enabled: Boolean = true,
    selectedColor: Color = AppTheme.colors.primary,
    selectedContainerColor: Color = AppTheme.colors.primarySoft,
    selectedContentColor: Color = AppTheme.colors.onPrimarySoft
) {
    val colors = AppTheme.colors
    val sizes = AppTheme.sizes
    val shape = MaterialTheme.shapes.small
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()

    val bg = when {
        selected -> selectedContainerColor
        isHovered && enabled -> colors.surfaceHover
        else -> colors.surfaceSubtle
    }
    val fg = if (selected) selectedContentColor else colors.textPrimary
    val resolvedBorder = when {
        isFocused && enabled -> BorderStroke(1.25.dp, colors.primary)
        selected -> BorderStroke(1.25.dp, selectedColor.copy(alpha = 0.7f))
        colors.isBorderless -> null
        isHovered && enabled -> BorderStroke(1.dp, colors.borderStrong)
        else -> BorderStroke(1.dp, colors.border)
    }

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = sizes.minTouchTarget, minHeight = sizes.minTouchTarget)
            .clip(shape)
            .semantics { this.selected = selected }
            .clickable(
                enabled = enabled,
                role = Role.Checkbox,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .defaultMinSize(minHeight = sizes.chipHeight)
                .alpha(if (enabled) 1f else 0.45f),
            shape = shape,
            color = bg,
            contentColor = fg,
            border = resolvedBorder
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                val resolvedIcon = when {
                    leadingIcon != null -> leadingIcon
                    selected && showCheckWhenSelected -> Icons.Default.Check
                    else -> null
                }
                if (resolvedIcon != null) {
                    Icon(
                        imageVector = resolvedIcon,
                        contentDescription = null,
                        tint = if (selected) selectedColor else colors.textMuted,
                        modifier = Modifier.size(sizes.iconXs)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

data class SelectionChipOption<T>(
    val value: T,
    val label: String,
    val icon: ImageVector? = null
)

/**
 * Consistent single-select or multi-select chip group (FlowRow or horizontal LazyRow).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> SelectionChips(
    options: List<SelectionChipOption<T>>,
    isSelected: (T) -> Boolean,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    scrollable: Boolean = false,
    showCheckWhenSelected: Boolean = true,
    horizontalPadding: PaddingValues = PaddingValues(0.dp)
) {
    val gap = AppTheme.spacing.xs
    if (scrollable) {
        LazyRow(
            modifier = modifier,
            contentPadding = horizontalPadding,
            horizontalArrangement = Arrangement.spacedBy(gap)
        ) {
            items(options, key = { it.label }) { option ->
                AppChip(
                    label = option.label,
                    selected = isSelected(option.value),
                    onClick = { onSelect(option.value) },
                    leadingIcon = option.icon,
                    showCheckWhenSelected = showCheckWhenSelected
                )
            }
        }
    } else {
        FlowRow(
            modifier = modifier.padding(horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            options.forEach { option ->
                AppChip(
                    label = option.label,
                    selected = isSelected(option.value),
                    onClick = { onSelect(option.value) },
                    leadingIcon = option.icon,
                    showCheckWhenSelected = showCheckWhenSelected
                )
            }
        }
    }
}
