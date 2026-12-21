package org.opened.desktop.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppTextField
import org.opened.app.ui.theme.AppTheme

data class CommandPaletteEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val icon: ImageVector,
    val onExecute: () -> Unit
)

@Composable
fun DesktopCommandPaletteDialog(
    entries: List<CommandPaletteEntry>,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var query by remember { mutableStateOf("") }
    var selectedIndex by remember { mutableIntStateOf(0) }
    val focusRequester = remember { FocusRequester() }

    val filtered = remember(entries, query) {
        val q = query.trim()
        if (q.isEmpty()) entries.take(18)
        else entries.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.subtitle.contains(q, ignoreCase = true) ||
                it.badge.contains(q, ignoreCase = true)
        }.take(24)
    }

    LaunchedEffect(filtered.size) {
        if (selectedIndex !in filtered.indices) selectedIndex = 0
    }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = colors.surface,
            border = if (colors.isBorderless) null else BorderStroke(1.dp, colors.borderStrong),
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .widthIn(max = 620.dp)
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.Escape -> {
                            onDismiss()
                            true
                        }
                        Key.DirectionDown -> {
                            if (filtered.isNotEmpty()) selectedIndex = (selectedIndex + 1) % filtered.size
                            true
                        }
                        Key.DirectionUp -> {
                            if (filtered.isNotEmpty()) selectedIndex = (selectedIndex - 1 + filtered.size) % filtered.size
                            true
                        }
                        Key.Enter -> {
                            filtered.getOrNull(selectedIndex)?.let {
                                onDismiss()
                                it.onExecute()
                            }
                            true
                        }
                        else -> false
                    }
                }
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(spacing.md),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                AppTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        selectedIndex = 0
                    },
                    placeholder = "Jump to course, mock test, Code Prep, or action... (Esc to close)",
                    leadingIcon = Icons.Default.Search,
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
                )

                if (filtered.isEmpty()) {
                    Text(
                        text = "No matching commands or items.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted,
                        modifier = Modifier.padding(spacing.md)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                        contentPadding = PaddingValues(vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        itemsIndexed(filtered, key = { _, item -> item.id }) { idx, item ->
                            val isSelected = idx == selectedIndex
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = if (isSelected) colors.primarySoft else androidx.compose.ui.graphics.Color.Transparent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismiss()
                                        item.onExecute()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = spacing.sm, vertical = spacing.xs + 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                ) {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = null,
                                        tint = if (isSelected) colors.primary else colors.textMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (item.subtitle.isNotBlank()) {
                                            Text(
                                                text = item.subtitle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    AppBadge(
                                        text = item.badge,
                                        color = if (isSelected) colors.primary else colors.textMuted
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.size(0.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "↑↓ Navigate • Enter Open • Esc Close",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                    AppBadge(text = "Ctrl + K", color = colors.primary)
                }
            }
        }
    }
}

fun buildBaseCommandPaletteActions(
    onNewCourse: () -> Unit,
    onOpenCourses: () -> Unit,
    onOpenExams: () -> Unit,
    onOpenCodePrep: () -> Unit,
    onOpenStudyPlan: () -> Unit,
    onOpenSettings: () -> Unit,
    onCycleTheme: () -> Unit
): List<CommandPaletteEntry> = listOf(
    CommandPaletteEntry("act_new_course", "New Course", "Launch AI diagnostic course wizard", "Action", Icons.Default.Add, onNewCourse),
    CommandPaletteEntry("act_courses", "Courses Library", "View all study paths", "Navigate", Icons.AutoMirrored.Filled.MenuBook, onOpenCourses),
    CommandPaletteEntry("act_exams", "Exam Prep", "Browse or start mock tests", "Navigate", Icons.AutoMirrored.Filled.Assignment, onOpenExams),
    CommandPaletteEntry("act_code_prep", "Code Prep", "Interactive coding & infra drills", "Navigate", Icons.Default.Code, onOpenCodePrep),
    CommandPaletteEntry("act_plan", "Study Plan", "Exam countdown & daily schedule", "Navigate", Icons.Default.CalendarMonth, onOpenStudyPlan),
    CommandPaletteEntry("act_settings", "Settings", "Models, theme, updates & backup", "Navigate", Icons.Default.Settings, onOpenSettings),
    CommandPaletteEntry("act_theme", "Cycle Theme", "Switch appearance preset", "Action", Icons.Default.Palette, onCycleTheme)
)
