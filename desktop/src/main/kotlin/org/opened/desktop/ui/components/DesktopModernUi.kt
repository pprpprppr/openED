package org.opened.desktop.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.TooltipPlacement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import org.opened.app.ui.theme.AppTheme
import org.opened.desktop.DesktopAppContainer
import java.awt.Cursor
import java.util.prefs.Preferences

val DesktopContentMaxWidth = 1360.dp
val DesktopContentHorizontalPadding = 28.dp
val DesktopContentVerticalPadding = 20.dp

fun pluralize(count: Int, singular: String, plural: String = "${singular}s"): String {
    return "$count ${if (count == 1) singular else plural}"
}

/**
 * Display-only title cleanup helper. Never persists or alters database titles/grouping keys.
 */
fun shortenDisplayTitle(raw: String, maxChars: Int = 72): String {
    var cleaned = sanitizeDisplayExamText(raw)
        .replace(Regex("[\\r\\n\\t]+"), " ")
        .replace(Regex("\\s{2,}"), " ")
        .trim()
    val boilerplateMarkers = listOf(
        "return only",
        "respond only",
        "do not include",
        "strictly prioritize",
        "focus on official",
        "generate a comprehensive",
        "create a mock"
    )
    val lower = cleaned.lowercase()
    for (marker in boilerplateMarkers) {
        val idx = lower.indexOf(marker)
        if (idx >= 16) {
            cleaned = cleaned.substring(0, idx).trimEnd(' ', '-', ':', ',', ';', '.')
            break
        }
    }
    if (cleaned.length <= maxChars) return cleaned
    val cut = cleaned.take(maxChars)
    val lastSpace = cut.lastIndexOf(' ')
    val base = if (lastSpace >= maxChars / 2) cut.substring(0, lastSpace) else cut
    return base.trimEnd(' ', '-', ':', ',', ';', '.') + "…"
}

object DesktopSidebarPrefs {
    private const val KEY_SIDEBAR_COLLAPSED = "sidebar_collapsed"

    fun loadCollapsed(): Boolean = runCatching {
        Preferences.userNodeForPackage(DesktopAppContainer::class.java)
            .getBoolean(KEY_SIDEBAR_COLLAPSED, false)
    }.getOrDefault(false)

    fun saveCollapsed(collapsed: Boolean) {
        runCatching {
            Preferences.userNodeForPackage(DesktopAppContainer::class.java)
                .putBoolean(KEY_SIDEBAR_COLLAPSED, collapsed)
        }
    }
}

@Composable
fun DesktopPageContainer(
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.TopCenter,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = DesktopContentHorizontalPadding, vertical = DesktopContentVerticalPadding),
        contentAlignment = contentAlignment
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = DesktopContentMaxWidth),
            content = content
        )
    }
}

@Composable
fun DesktopProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
    color: Color = AppTheme.colors.primary,
    trackColor: Color = AppTheme.colors.surfaceSubtle
) {
    val clamped = progress.coerceIn(0f, 1f)
    val shape = RoundedCornerShape(height / 2)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(trackColor)
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(clamped)
                    .clip(shape)
                    .background(color)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DesktopTooltipBox(
    tooltip: String,
    modifier: Modifier = Modifier,
    delayMillis: Int = 450,
    content: @Composable () -> Unit
) {
    val colors = AppTheme.colors
    if (tooltip.isBlank()) {
        Box(modifier = modifier) { content() }
        return
    }
    TooltipArea(
        tooltip = {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = colors.surfaceSubtle,
                border = BorderStroke(1.dp, colors.borderStrong.copy(alpha = 0.55f)),
                shadowElevation = 4.dp
            ) {
                Text(
                    text = tooltip,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textPrimary,
                    modifier = Modifier
                        .widthIn(max = 360.dp)
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }
        },
        delayMillis = delayMillis,
        tooltipPlacement = TooltipPlacement.CursorPoint(offset = DpOffset(0.dp, 18.dp)),
        modifier = modifier,
        content = content
    )
}

@Composable
fun DesktopHoverIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = AppTheme.colors.textMuted,
    hoverTint: Color = AppTheme.colors.textPrimary,
    size: Dp = 28.dp,
    iconSize: Dp = 16.dp,
    enabled: Boolean = true
) {
    val colors = AppTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val resolvedTint = when {
        !enabled -> colors.textMuted.copy(alpha = 0.4f)
        isHovered -> hoverTint
        else -> tint
    }
    DesktopTooltipBox(tooltip = contentDescription) {
        Box(
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(6.dp))
                .background(if (isHovered && enabled) colors.surfaceHover else Color.Transparent)
                .hoverable(interactionSource)
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    onClick = onClick
                )
                .semantics { this.contentDescription = contentDescription },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = resolvedTint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

data class DesktopCourseFilterOption(
    val id: String?,
    val displayLabel: String,
    val fullLabel: String
)

@Composable
fun DesktopSearchableCourseDropdown(
    options: List<DesktopCourseFilterOption>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    var expanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val selectedOption = options.firstOrNull { it.id == selectedId } ?: options.firstOrNull()
    val buttonLabel = if (selectedId == null) {
        "Course: All Courses"
    } else {
        "Course: ${selectedOption?.displayLabel ?: "Selected"}"
    }
    val filteredOptions = remember(options, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) options
        else options.filter { it.id == null || it.fullLabel.lowercase().contains(q) || it.displayLabel.lowercase().contains(q) }
    }

    Box(modifier = modifier) {
        DesktopTooltipBox(tooltip = selectedOption?.fullLabel ?: "Filter by course") {
            Surface(
                onClick = { expanded = !expanded },
                shape = RoundedCornerShape(8.dp),
                color = if (selectedId != null) colors.primarySoft else colors.surface,
                border = BorderStroke(
                    1.dp,
                    if (selectedId != null) colors.primary.copy(alpha = 0.5f) else colors.borderStrong.copy(alpha = 0.45f)
                ),
                modifier = Modifier.widthIn(min = 260.dp, max = 340.dp).height(34.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = buttonLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selectedId != null) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selectedId != null) colors.primary else colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = "Choose course",
                        tint = if (selectedId != null) colors.primary else colors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = {
                expanded = false
                searchQuery = ""
            },
            containerColor = colors.surface,
            modifier = Modifier.width(340.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = colors.surfaceSubtle,
                    border = BorderStroke(1.dp, colors.borderStrong.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth().height(34.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(14.dp)
                        )
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Search courses...",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textMuted
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.labelMedium.copy(color = colors.textPrimary),
                                cursorBrush = SolidColor(colors.primary),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear search",
                                tint = colors.textMuted,
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable { searchQuery = "" }
                            )
                        }
                    }
                }

                HorizontalDivider(color = colors.border.copy(alpha = 0.5f))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    filteredOptions.forEach { option ->
                        val isSelected = option.id == selectedId
                        val itemInteraction = remember { MutableInteractionSource() }
                        val itemHovered by itemInteraction.collectIsHoveredAsState()
                        DesktopTooltipBox(tooltip = option.fullLabel) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        when {
                                            isSelected -> colors.primarySoft
                                            itemHovered -> colors.surfaceHover
                                            else -> Color.Transparent
                                        }
                                    )
                                    .hoverable(itemInteraction)
                                    .clickable {
                                        onSelect(option.id)
                                        expanded = false
                                        searchQuery = ""
                                    }
                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = option.displayLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSelected) colors.primary else colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSelected) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = colors.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                    if (filteredOptions.isEmpty()) {
                        Text(
                            text = "No matching courses",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DesktopSplitPaneDivider(
    onDragDeltaPx: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var isDragging by remember { mutableStateOf(false) }
    val active = isHovered || isDragging
    val resizeCursor = remember { PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR)) }

    Box(
        modifier = modifier
            .width(8.dp)
            .fillMaxHeight()
            .pointerHoverIcon(resizeCursor)
            .hoverable(interactionSource)
            .draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { delta -> onDragDeltaPx(delta) },
                onDragStarted = { isDragging = true },
                onDragStopped = { isDragging = false }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(if (active) 2.dp else 1.dp)
                .fillMaxHeight()
                .background(
                    if (active) colors.primary else colors.borderStrong.copy(alpha = 0.45f)
                )
        )
    }
}

@Composable
fun DesktopHairlineBorder(alpha: Float = 0.35f): BorderStroke {
    val colors = AppTheme.colors
    return BorderStroke(1.dp, colors.borderStrong.copy(alpha = alpha))
}

@Composable
fun DesktopElevatedCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = 18.dp,
    borderColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = AppTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val resolvedBorder = borderColor?.let { BorderStroke(1.dp, it) }
        ?: if (isHovered && onClick != null) {
            BorderStroke(1.dp, colors.borderStrong.copy(alpha = 0.65f))
        } else {
            BorderStroke(1.dp, colors.borderStrong.copy(alpha = if (colors.isBorderless) 0.25f else 0.38f))
        }
    val surfaceColor = if (isHovered && onClick != null) colors.surfaceSubtle else colors.surface

    val baseModifier = if (onClick != null) {
        modifier
            .clip(MaterialTheme.shapes.medium)
            .hoverable(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
    } else {
        modifier.hoverable(interactionSource)
    }

    Surface(
        modifier = baseModifier,
        shape = MaterialTheme.shapes.medium,
        color = surfaceColor,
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
