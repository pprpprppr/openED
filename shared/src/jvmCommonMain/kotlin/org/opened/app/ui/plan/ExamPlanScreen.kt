package org.opened.app.ui.plan

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.opened.app.core.database.entity.ExamPlanEntity
import org.opened.app.core.database.entity.PlanTaskType
import org.opened.app.core.database.entity.StudyPlanTaskEntity
import org.opened.app.core.database.model.StudyPathSummary
import org.opened.app.core.plan.StudyPlanScheduler
import org.opened.app.ui.platform.openEdViewModel
import org.opened.app.ui.platform.rememberPlatformExamReminderSync
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

@Composable
fun HomeExamCountdownBanner(
    activePlan: ExamPlanEntity?,
    daysRemaining: Int,
    todayTasks: List<StudyPlanTaskEntity>,
    overdueCount: Int,
    onToggleTask: (StudyPlanTaskEntity) -> Unit,
    onOpenStudyPlan: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onOpenStudyPlan() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.38f)
        )
    ) {
        if (activePlan == null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "Set Exam Countdown & Daily Study Plan",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Schedule chapters, weak-topic revision & mock tests backward with streaks.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TextButton(onClick = onOpenStudyPlan) {
                    Text("Set Plan", fontWeight = FontWeight.Bold)
                }
            }
        } else {
            val doneToday = todayTasks.count { it.isCompleted }
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${activePlan.examName} Countdown",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val overdueText = if (overdueCount > 0) " • $overdueCount overdue" else ""
                        Text(
                            text = "Today: $doneToday/${todayTasks.size} completed$overdueText",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = "${daysRemaining}d left",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                        if (activePlan.currentStreakDays > 0) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFF59E0B).copy(alpha = 0.2f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LocalFireDepartment,
                                        contentDescription = null,
                                        tint = Color(0xFFD97706),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "${activePlan.currentStreakDays}d",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFD97706)
                                    )
                                }
                            }
                        }
                    }
                }

                if (todayTasks.isNotEmpty()) {
                    todayTasks.take(3).forEach { task ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleTask(task) }
                        ) {
                            Checkbox(
                                checked = task.isCompleted,
                                onCheckedChange = { onToggleTask(task) },
                                modifier = Modifier.size(30.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.bodySmall,
                                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                                color = if (task.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = task.resolvedType.label.split(" ")[0],
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExamPlanScreen(
    isTab: Boolean = false,
    onNavigateBack: () -> Unit = {},
    onOpenWorkspace: (pathId: String, chapterId: String?) -> Unit = { _, _ -> },
    onOpenMockTests: (pathId: String) -> Unit = {},
    viewModel: ExamPlanViewModel = openEdViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val syncPlatformReminders = rememberPlatformExamReminderSync()
    var planPendingDelete by remember { mutableStateOf<ExamPlanEntity?>(null) }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (!isTab) {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = {
                        Column {
                            Text("Exam Countdown & Study Plan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Backward scheduling, streaks & daily reminders", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    actions = {
                        IconButton(onClick = { viewModel.openCreateDialog() }) {
                            Icon(Icons.Default.Add, contentDescription = "Create Exam Plan")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isTab) PaddingValues(0.dp) else innerPadding)
        ) {
            if (uiState.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                val activePlan = uiState.activePlan
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (uiState.plans.isNotEmpty()) {
                                LazyRow(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(uiState.plans, key = { it.id }) { p ->
                                        FilterChip(
                                            selected = p.id == activePlan?.id,
                                            onClick = { viewModel.selectPlan(p.id) },
                                            label = { Text(p.examName) },
                                            leadingIcon = if (p.id == activePlan?.id) {
                                                { Icon(Icons.Default.Check, null, modifier = Modifier.size(15.dp)) }
                                            } else null
                                        )
                                    }
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                            Button(
                                onClick = { viewModel.openCreateDialog() },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("New Plan")
                            }
                        }
                    }

                    if (activePlan == null) {
                        item {
                            ElevatedCard(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CalendarMonth,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Text(
                                        text = "No Active Exam Countdown",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Pick your exam date and course to automatically schedule uncompleted chapters, weak-topic revisions, and checkpoint mock exams backward.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(onClick = { viewModel.openCreateDialog() }, shape = RoundedCornerShape(12.dp)) {
                                        Text("Create Exam Study Plan")
                                    }
                                }
                            }
                        }
                    } else {
                        // Countdown Hero Card
                        item {
                            ExamPlanCountdownHeroCard(
                                plan = activePlan,
                                daysLeft = uiState.daysLeft,
                                completedCount = uiState.completedTasksCount,
                                totalCount = uiState.totalTasksCount,
                                progressFraction = uiState.overallProgressFraction,
                                onToggleReminder = { enabled ->
                                    viewModel.updateReminderSettings(
                                        plan = activePlan,
                                        enabled = enabled,
                                        hour = activePlan.reminderHour,
                                        minute = activePlan.reminderMinute,
                                        onPlansUpdated = syncPlatformReminders
                                    )
                                },
                                onChangeReminderHour = { hour ->
                                    viewModel.updateReminderSettings(
                                        plan = activePlan,
                                        enabled = true,
                                        hour = hour,
                                        minute = 0,
                                        onPlansUpdated = syncPlatformReminders
                                    )
                                },
                                onDeletePlan = { planPendingDelete = activePlan }
                            )
                        }

                        // Today's Tasks
                        item {
                            Text(
                                text = "TODAY'S FOCUS (${uiState.todayTasks.count { it.isCompleted }}/${uiState.todayTasks.size})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                letterSpacing = 0.8.sp
                            )
                        }

                        if (uiState.todayTasks.isEmpty()) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "All tasks scheduled for today are clear. Review upcoming blocks or launch a practice mock exam!",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        } else {
                            items(uiState.todayTasks, key = { "today_${it.id}" }) { task ->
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

                        // Overdue catch-up
                        if (uiState.overdueTasks.isNotEmpty()) {
                            item {
                                Text(
                                    text = "OVERDUE CATCH-UP (${uiState.overdueTasks.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.error,
                                    letterSpacing = 0.8.sp
                                )
                            }
                            items(uiState.overdueTasks, key = { "overdue_${it.id}" }) { task ->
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

                        // Full Backward Timeline
                        item {
                            Text(
                                text = "BACKWARD SCHEDULE TIMELINE (${uiState.upcomingBuckets.size} DAYS)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                letterSpacing = 0.8.sp
                            )
                        }
                        items(uiState.upcomingBuckets, key = { "bucket_${it.dateKey}" }) { bucket ->
                            DailyBucketScheduleCard(
                                bucket = bucket,
                                isToday = bucket.dateKey == uiState.todayDateKey,
                                onToggleTask = { viewModel.toggleTaskCompleted(it) }
                            )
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
                    onPlansUpdated = syncPlatformReminders
                )
            }
        )
    }

    planPendingDelete?.let { pending ->
        AlertDialog(
            onDismissRequest = { planPendingDelete = null },
            title = { Text("Delete Exam Plan?", fontWeight = FontWeight.Bold) },
            text = { Text("Remove \"${pending.examName}\" countdown and all its scheduled daily tasks?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deletePlan(pending.id, onPlansUpdated = syncPlatformReminders)
                        planPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { planPendingDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ExamPlanCountdownHeroCard(
    plan: ExamPlanEntity,
    daysLeft: Int,
    completedCount: Int,
    totalCount: Int,
    progressFraction: Float,
    onToggleReminder: (Boolean) -> Unit,
    onChangeReminderHour: (Int) -> Unit,
    onDeletePlan: () -> Unit
) {
    val sdf = remember { SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault()) }

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
        )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(plan.examName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Exam Date: ${sdf.format(Date(plan.targetExamDateMillis))} • ${plan.dailyMinutesTarget}m/day target",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDeletePlan, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete plan", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                ) {
                    Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(daysLeft.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                        Text("Days Left", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                ) {
                    Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Default.LocalFireDepartment, null, tint = Color(0xFFD97706), modifier = Modifier.size(20.dp))
                            Text("${plan.currentStreakDays}d", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = Color(0xFFD97706))
                        }
                        Text("Streak (Best ${plan.longestStreakDays}d)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Plan Completion", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                    Text("$completedCount / $totalCount blocks", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
                LinearProgressIndicator(
                    progress = { progressFraction },
                    modifier = Modifier.fillMaxWidth().height(8.dp)
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (plan.reminderEnabled) Icons.Default.NotificationsActive else Icons.Default.Notifications,
                        contentDescription = null,
                        tint = if (plan.reminderEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text("Daily Study Reminder", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (plan.reminderEnabled) {
                                String.format(Locale.US, "Scheduled daily at %02d:00", plan.reminderHour)
                            } else "Reminders disabled",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = plan.reminderEnabled,
                    onCheckedChange = onToggleReminder
                )
            }

            if (plan.reminderEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(7, 9, 18, 20, 21).forEach { hr ->
                        FilterChip(
                            selected = plan.reminderHour == hr,
                            onClick = { onChangeReminderHour(hr) },
                            label = { Text(String.format(Locale.US, "%02d:00", hr), fontSize = 11.sp) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StudyPlanTaskRowCard(
    task: StudyPlanTaskEntity,
    isOverdue: Boolean = false,
    onToggle: () -> Unit,
    onLaunch: (() -> Unit)? = null
) {
    val typeColor = when (task.resolvedType) {
        PlanTaskType.CHAPTER -> MaterialTheme.colorScheme.primary
        PlanTaskType.REVISION -> Color(0xFF9333EA)
        PlanTaskType.MOCK_TEST -> Color(0xFFD97706)
    }
    val typeIcon = when (task.resolvedType) {
        PlanTaskType.CHAPTER -> Icons.AutoMirrored.Filled.MenuBook
        PlanTaskType.REVISION -> Icons.Default.Refresh
        PlanTaskType.MOCK_TEST -> Icons.AutoMirrored.Filled.Assignment
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = if (isOverdue) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Checkbox(checked = task.isCompleted, onCheckedChange = { onToggle() })
            Surface(
                shape = CircleShape,
                color = typeColor.copy(alpha = 0.15f),
                modifier = Modifier.size(30.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(typeIcon, contentDescription = null, tint = typeColor, modifier = Modifier.size(16.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${task.resolvedType.label} • ${task.estimatedMinutes}m${if (isOverdue) " • Due ${task.scheduledDateKey}" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (onLaunch != null && task.targetId != null) {
                TextButton(onClick = onLaunch) {
                    Text(
                        text = if (task.resolvedType == PlanTaskType.MOCK_TEST) "Practice" else "Open",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun DailyBucketScheduleCard(
    bucket: DailyPlanBucket,
    isToday: Boolean,
    onToggleTask: (StudyPlanTaskEntity) -> Unit
) {
    val sdf = remember { SimpleDateFormat("EEE, MMM d", Locale.getDefault()) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (isToday) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        border = BorderStroke(
            width = if (isToday) 1.5.dp else 1.dp,
            color = if (isToday) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        )
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = (if (isToday) "TODAY • " else "") + sdf.format(Date(bucket.dateMillis)),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
                val totalMin = bucket.tasks.sumOf { it.estimatedMinutes }
                Text(
                    text = "${bucket.tasks.count { it.isCompleted }}/${bucket.tasks.size} • ${totalMin}m",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            bucket.tasks.forEach { task ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { onToggleTask(task) }
                ) {
                    Checkbox(
                        checked = task.isCompleted,
                        onCheckedChange = { onToggleTask(task) },
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.bodySmall,
                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${task.resolvedType.label.split(" ")[0]} • ${task.estimatedMinutes}m",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateExamPlanDialog(
    courses: List<StudyPathSummary>,
    onDismiss: () -> Unit,
    onConfirm: (
        examName: String,
        targetDateMillis: Long,
        pathId: String?,
        dailyMinutesTarget: Int,
        reminderEnabled: Boolean,
        reminderHour: Int
    ) -> Unit
) {
    var examName by remember { mutableStateOf("") }
    var selectedPathId by remember { mutableStateOf(courses.firstOrNull()?.studyPath?.id.orEmpty()) }
    var daysOut by remember { mutableIntStateOf(14) }
    var dailyMinutes by remember { mutableIntStateOf(60) }
    var reminderEnabled by remember { mutableStateOf(true) }
    var reminderHour by remember { mutableIntStateOf(20) }

    val targetLocalDate = remember(daysOut) {
        LocalDate.now().plusDays(daysOut.toLong().coerceAtLeast(1))
    }
    val targetMillis = remember(targetLocalDate) {
        StudyPlanScheduler.toDateMillis(targetLocalDate)
    }
    val sdf = remember { SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault()) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(0.92f).padding(vertical = 16.dp).imePadding()
        ) {
            Column(
                modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("New Exam Countdown & Study Plan", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

                OutlinedTextField(
                    value = examName,
                    onValueChange = { examName = it },
                    label = { Text("Target Exam Name") },
                    placeholder = { Text("e.g. JEE Advanced, GATE CSE, AWS SAA-C03...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("JEE Advanced", "NEET-UG", "GATE CSE", "UPSC Prelims", "AWS SAA-C03", "Semester Final").forEach { preset ->
                        FilterChip(
                            selected = examName == preset,
                            onClick = { examName = preset },
                            label = { Text(preset, fontSize = 11.sp) }
                        )
                    }
                }

                if (courses.isNotEmpty()) {
                    Text("LINK COURSE SYLLABUS", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        courses.forEach { course ->
                            val selected = selectedPathId == course.studyPath.id
                            FilterChip(
                                selected = selected,
                                onClick = { selectedPathId = course.studyPath.id },
                                label = { Text(course.studyPath.topic) },
                                leadingIcon = if (selected) { { Icon(Icons.Default.Check, null, modifier = Modifier.size(14.dp)) } } else null
                            )
                        }
                        FilterChip(
                            selected = selectedPathId.isBlank(),
                            onClick = { selectedPathId = "" },
                            label = { Text("Mock/Revision Only") }
                        )
                    }
                }

                Text("EXAM DATE TARGET: ${sdf.format(Date(targetMillis))} ($daysOut days)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(7, 14, 21, 30, 45, 60, 90).forEach { presetDays ->
                        FilterChip(
                            selected = daysOut == presetDays,
                            onClick = { daysOut = presetDays },
                            label = { Text("${presetDays}d") }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { daysOut = (daysOut - 1).coerceAtLeast(1) }) { Text("-1 day") }
                    OutlinedButton(onClick = { daysOut = (daysOut + 1).coerceAtMost(365) }) { Text("+1 day") }
                    OutlinedButton(onClick = { daysOut = (daysOut + 7).coerceAtMost(365) }) { Text("+1 wk") }
                }

                Text("DAILY STUDY TARGET: $dailyMinutes MINUTES", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(30, 60, 90, 120, 180).forEach { mins ->
                        FilterChip(
                            selected = dailyMinutes == mins,
                            onClick = { dailyMinutes = mins },
                            label = { Text("${mins}m") }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Enable Daily Reminder", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(String.format(Locale.US, "Notify at %02d:00 when tasks are due", reminderHour), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
                }

                if (reminderEnabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(7, 9, 18, 20, 21).forEach { hr ->
                            FilterChip(
                                selected = reminderHour == hr,
                                onClick = { reminderHour = hr },
                                label = { Text(String.format(Locale.US, "%02d:00", hr), fontSize = 11.sp) }
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Cancel") }
                    Button(
                        onClick = {
                            onConfirm(
                                examName.trim().ifBlank {
                                    courses.firstOrNull { it.studyPath.id == selectedPathId }?.studyPath?.topic ?: "Target Exam"
                                },
                                targetMillis,
                                selectedPathId.ifBlank { null },
                                dailyMinutes,
                                reminderEnabled,
                                reminderHour
                            )
                        },
                        modifier = Modifier.weight(1.3f)
                    ) {
                        Text("Schedule Plan", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
