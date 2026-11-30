package org.opened.desktop.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.opened.app.core.database.entity.ExamPlanEntity
import org.opened.app.core.database.entity.PlanTaskType
import org.opened.app.ui.plan.CreateExamPlanDialog
import org.opened.app.ui.plan.ExamPlanViewModel
import org.opened.app.ui.plan.StudyPlanTaskRowCard
import org.opened.app.ui.platform.openEdViewModel
import org.opened.app.ui.platform.rememberPlatformExamReminderSync
import org.opened.desktop.ui.components.DesktopCard
import org.opened.desktop.ui.components.DesktopEmptyState
import org.opened.desktop.ui.components.DesktopPageHeader
import org.opened.desktop.ui.components.DesktopPillBadge
import org.opened.desktop.ui.theme.LocalDesktopTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopExamPlanScreen(
    onNavigateBack: () -> Unit,
    onOpenWorkspace: (pathId: String, chapterId: String?) -> Unit,
    onOpenMockTests: (pathId: String) -> Unit,
    viewModel: ExamPlanViewModel = openEdViewModel()
) {
    val tokens = LocalDesktopTokens.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val syncReminders = rememberPlatformExamReminderSync()
    var planPendingDelete by remember { mutableStateOf<ExamPlanEntity?>(null) }
    val sdf = remember { SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault()) }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        containerColor = tokens.canvas,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(tokens.canvas)
        ) {
            DesktopPageHeader(
                title = "Exam Countdown & Daily Study Plan",
                subtitle = "Schedule chapters, weak-topic revisions & checkpoint mocks backward with streaks",
                onBack = onNavigateBack,
                actions = {
                    Button(onClick = { viewModel.openCreateDialog() }, shape = RoundedCornerShape(10.dp)) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Exam Plan")
                    }
                }
            )

            if (uiState.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (uiState.plans.isEmpty()) {
                DesktopEmptyState(
                    icon = Icons.Default.CalendarMonth,
                    title = "No Active Exam Countdown",
                    description = "Pick your target exam date and link a course syllabus to generate a daily study roadmap.",
                    modifier = Modifier.fillMaxSize()
                ) {
                    Button(onClick = { viewModel.openCreateDialog() }, shape = RoundedCornerShape(10.dp)) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Create Exam Study Plan")
                    }
                }
            } else {
                val activePlan = uiState.activePlan ?: uiState.plans.first()
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    // Left Overview & Countdown Sidebar
                    Column(
                        modifier = Modifier
                            .width(360.dp)
                            .fillMaxHeight()
                            .background(tokens.sidebar)
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (uiState.plans.size > 1) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(uiState.plans, key = { it.id }) { p ->
                                    FilterChip(
                                        selected = p.id == activePlan.id,
                                        onClick = { viewModel.selectPlan(p.id) },
                                        label = { Text(p.examName) },
                                        leadingIcon = if (p.id == activePlan.id) {
                                            { Icon(Icons.Default.Check, null, modifier = Modifier.size(14.dp)) }
                                        } else null
                                    )
                                }
                            }
                        }

                        DesktopCard(borderColor = tokens.accent.copy(alpha = 0.45f), contentPadding = 18.dp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("ACTIVE COUNTDOWN", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = tokens.accent)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(activePlan.examName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                                    Text(
                                        text = "Exam: ${sdf.format(Date(activePlan.targetExamDateMillis))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.textMuted
                                    )
                                }
                                IconButton(onClick = { planPendingDelete = activePlan }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.DeleteOutline, "Delete Plan", tint = tokens.textMuted, modifier = Modifier.size(17.dp))
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                DesktopCard(subtle = true, modifier = Modifier.weight(1f), contentPadding = 12.dp) {
                                    Text("${uiState.daysLeft}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = tokens.accent)
                                    Text("Days Left", style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                                }
                                DesktopCard(subtle = true, modifier = Modifier.weight(1f), contentPadding = 12.dp) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(Icons.Default.LocalFireDepartment, null, tint = tokens.warning, modifier = Modifier.size(20.dp))
                                        Text("${activePlan.currentStreakDays}d", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = tokens.warning)
                                    }
                                    Text("Best ${activePlan.longestStreakDays}d", style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Plan Progress", style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                                Text("${uiState.completedTasksCount}/${uiState.totalTasksCount} blocks", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { uiState.overallProgressFraction },
                                modifier = Modifier.fillMaxWidth().height(8.dp)
                            )
                        }

                        DesktopCard(contentPadding = 16.dp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(
                                        imageVector = if (activePlan.reminderEnabled) Icons.Default.NotificationsActive else Icons.Default.Notifications,
                                        contentDescription = null,
                                        tint = if (activePlan.reminderEnabled) tokens.accent else tokens.textMuted
                                    )
                                    Column {
                                        Text("Daily Reminder", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                                        Text(
                                            text = if (activePlan.reminderEnabled) {
                                                String.format(Locale.US, "Active at %02d:00", activePlan.reminderHour)
                                            } else "Disabled",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.textMuted
                                        )
                                    }
                                }
                                Switch(
                                    checked = activePlan.reminderEnabled,
                                    onCheckedChange = { enabled ->
                                        viewModel.updateReminderSettings(
                                            plan = activePlan,
                                            enabled = enabled,
                                            hour = activePlan.reminderHour,
                                            minute = 0,
                                            onPlansUpdated = syncReminders
                                        )
                                    }
                                )
                            }

                            if (activePlan.reminderEnabled) {
                                Spacer(modifier = Modifier.height(8.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf(7, 9, 18, 20, 21).forEach { hr ->
                                        FilterChip(
                                            selected = activePlan.reminderHour == hr,
                                            onClick = {
                                                viewModel.updateReminderSettings(
                                                    plan = activePlan,
                                                    enabled = true,
                                                    hour = hr,
                                                    minute = 0,
                                                    onPlansUpdated = syncReminders
                                                )
                                            },
                                            label = { Text(String.format(Locale.US, "%02d:00", hr), fontSize = 11.sp) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(tokens.border))

                    // Right Schedule Column
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxHeight().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 28.dp)
                    ) {
                        item {
                            Text(
                                text = "TODAY'S QUEUE (${uiState.todayTasks.count { it.isCompleted }}/${uiState.todayTasks.size})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = tokens.accent,
                                letterSpacing = 0.8.sp
                            )
                        }

                        if (uiState.todayTasks.isEmpty()) {
                            item {
                                DesktopCard(subtle = true, contentPadding = 14.dp) {
                                    Text(
                                        text = "No pending tasks left for today. Pick any upcoming revision or run a mock exam.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.textMuted
                                    )
                                }
                            }
                        } else {
                            items(uiState.todayTasks, key = { "dt_today_${it.id}" }) { task ->
                                StudyPlanTaskRowCard(
                                    task = task,
                                    onToggle = { viewModel.toggleTaskCompleted(task) },
                                    onLaunch = {
                                        when (task.resolvedType) {
                                            PlanTaskType.MOCK_TEST -> onOpenMockTests(activePlan.pathId.orEmpty())
                                            PlanTaskType.CHAPTER -> activePlan.pathId?.let { pId -> onOpenWorkspace(pId, task.targetId) }
                                            PlanTaskType.REVISION -> activePlan.pathId?.let { pId -> onOpenWorkspace(pId, null) }
                                        }
                                    }
                                )
                            }
                        }

                        if (uiState.overdueTasks.isNotEmpty()) {
                            item {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "OVERDUE CATCH-UP (${uiState.overdueTasks.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.danger,
                                    letterSpacing = 0.8.sp
                                )
                            }
                            items(uiState.overdueTasks, key = { "dt_overdue_${it.id}" }) { task ->
                                StudyPlanTaskRowCard(
                                    task = task,
                                    isOverdue = true,
                                    onToggle = { viewModel.toggleTaskCompleted(task) },
                                    onLaunch = {
                                        when (task.resolvedType) {
                                            PlanTaskType.MOCK_TEST -> onOpenMockTests(activePlan.pathId.orEmpty())
                                            PlanTaskType.CHAPTER -> activePlan.pathId?.let { pId -> onOpenWorkspace(pId, task.targetId) }
                                            PlanTaskType.REVISION -> activePlan.pathId?.let { pId -> onOpenWorkspace(pId, null) }
                                        }
                                    }
                                )
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "BACKWARD SCHEDULE TIMELINE (${uiState.upcomingBuckets.size} DAYS)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textMuted,
                                letterSpacing = 0.8.sp
                            )
                        }

                        items(uiState.upcomingBuckets, key = { "dt_bucket_${it.dateKey}" }) { bucket ->
                            val isToday = bucket.dateKey == uiState.todayDateKey
                            DesktopCard(
                                borderColor = if (isToday) tokens.accent.copy(alpha = 0.55f) else tokens.border,
                                subtle = !isToday,
                                contentPadding = 14.dp
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (isToday) DesktopPillBadge(text = "TODAY", color = tokens.accent)
                                        Text(
                                            text = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(bucket.dateMillis)),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = tokens.textPrimary
                                        )
                                    }
                                    DesktopPillBadge(
                                        text = "${bucket.tasks.count { it.isCompleted }}/${bucket.tasks.size} • ${bucket.tasks.sumOf { it.estimatedMinutes }}m"
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                HorizontalDivider(color = tokens.border)
                                Spacer(modifier = Modifier.height(6.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    bucket.tasks.forEach { task ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth().clickable { viewModel.toggleTaskCompleted(task) }
                                        ) {
                                            Checkbox(checked = task.isCompleted, onCheckedChange = { viewModel.toggleTaskCompleted(task) })
                                            Text(
                                                text = task.title,
                                                style = MaterialTheme.typography.bodySmall,
                                                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                                                color = if (task.isCompleted) tokens.textMuted else tokens.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            DesktopPillBadge(text = "${task.resolvedType.label.split(" ")[0]} • ${task.estimatedMinutes}m")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiState.showCreateDialog) {
        CreateExamPlanDialog(
            courses = uiState.availableCourses,
            onDismiss = { viewModel.dismissCreateDialog() },
            onConfirm = { name, dateMillis, pathId, mins, remEnabled, remHour ->
                viewModel.createExamPlan(
                    examName = name,
                    targetDateMillis = dateMillis,
                    pathId = pathId,
                    dailyMinutesTarget = mins,
                    reminderEnabled = remEnabled,
                    reminderHour = remHour,
                    reminderMinute = 0,
                    onPlansUpdated = syncReminders
                )
            }
        )
    }

    planPendingDelete?.let { pending ->
        AlertDialog(
            onDismissRequest = { planPendingDelete = null },
            title = { Text("Delete Exam Plan?", fontWeight = FontWeight.Bold) },
            text = { Text("Remove \"${pending.examName}\" countdown and all scheduled tasks?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deletePlan(pending.id, onPlansUpdated = syncReminders)
                        planPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.danger)
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { planPendingDelete = null }) { Text("Cancel") } }
        )
    }
}
