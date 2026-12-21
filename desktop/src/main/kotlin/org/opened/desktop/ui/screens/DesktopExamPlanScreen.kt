package org.opened.desktop.ui.screens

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.opened.app.core.database.entity.ExamPlanEntity
import org.opened.app.core.database.entity.PlanTaskType
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppChip
import org.opened.app.ui.designsystem.AppIconButton
import org.opened.app.ui.designsystem.EmptyState
import org.opened.app.ui.designsystem.SectionHeader
import org.opened.app.ui.designsystem.SelectionChipOption
import org.opened.app.ui.designsystem.SelectionChips
import org.opened.app.ui.plan.CreateExamPlanDialog
import org.opened.app.ui.plan.ExamPlanViewModel
import org.opened.app.ui.plan.StudyPlanTaskRowCard
import org.opened.app.ui.platform.openEdViewModel
import org.opened.app.ui.platform.rememberPlatformExamReminderSync
import org.opened.app.ui.theme.AppTheme
import org.opened.desktop.ui.components.DesktopPageHeader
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
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val syncReminders = rememberPlatformExamReminderSync()
    var planPendingDelete by remember { mutableStateOf<ExamPlanEntity?>(null) }
    val sdf = remember { SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault()) }
    val bucketSdf = remember { SimpleDateFormat("EEE, MMM d", Locale.getDefault()) }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(colors.background)
        ) {
            DesktopPageHeader(
                title = "Study Plan",
                subtitle = "Backward daily schedule, streaks & checkpoint mock exams",
                onBack = onNavigateBack,
                actions = {
                    if (uiState.plans.isNotEmpty()) {
                        AppButton(
                            text = "New Plan",
                            onClick = { viewModel.openCreateDialog() },
                            leadingIcon = Icons.Default.Add,
                            variant = AppButtonVariant.PRIMARY,
                            compactHeight = true
                        )
                    }
                }
            )

            when {
                uiState.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = colors.primary)
                    }
                }
                uiState.plans.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyState(
                            icon = Icons.Default.CalendarMonth,
                            title = "No Active Exam Plan",
                            description = "Pick your target exam date and course syllabus to generate a daily roadmap.",
                            actionLabel = "Create Plan",
                            actionIcon = Icons.Default.Add,
                            onAction = { viewModel.openCreateDialog() }
                        )
                    }
                }
                else -> {
                    val activePlan = uiState.activePlan ?: uiState.plans.first()
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth()
                                .widthIn(max = org.opened.desktop.ui.components.DesktopContentMaxWidth)
                        ) {
                        Column(
                            modifier = Modifier
                                .width(348.dp)
                                .fillMaxHeight()
                                .background(colors.sidebar)
                                .verticalScroll(rememberScrollState())
                                .padding(spacing.lg),
                            verticalArrangement = Arrangement.spacedBy(spacing.md)
                        ) {
                            if (uiState.plans.size > 1) {
                                SelectionChips(
                                    options = uiState.plans.map { SelectionChipOption(it.id, it.examName) },
                                    isSelected = { it == activePlan.id },
                                    onSelect = { viewModel.selectPlan(it) },
                                    scrollable = true
                                )
                            }

                            AppCard(
                                containerColor = colors.primarySoft.copy(alpha = 0.25f),
                                borderColor = colors.primary.copy(alpha = 0.35f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "ACTIVE COUNTDOWN",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.primary
                                        )
                                        Spacer(modifier = Modifier.height(spacing.xxs))
                                        Text(
                                            text = activePlan.examName,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = sdf.format(Date(activePlan.targetExamDateMillis)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textMuted
                                        )
                                    }
                                    AppIconButton(
                                        icon = Icons.Default.DeleteOutline,
                                        contentDescription = "Delete Plan",
                                        tint = colors.textMuted,
                                        onClick = { planPendingDelete = activePlan }
                                    )
                                }

                                Spacer(modifier = Modifier.height(spacing.sm))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                ) {
                                    AppCard(
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(spacing.sm)
                                    ) {
                                        Text(
                                            text = "${uiState.daysLeft}",
                                            style = MaterialTheme.typography.headlineMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.primary
                                        )
                                        Text(
                                            text = "Days Left",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textMuted
                                        )
                                    }
                                    AppCard(
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(spacing.sm)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(spacing.xxs)
                                        ) {
                                            Icon(
                                                Icons.Default.LocalFireDepartment,
                                                contentDescription = null,
                                                tint = colors.warning,
                                                modifier = Modifier.size(AppTheme.sizes.iconMd)
                                            )
                                            Text(
                                                text = "${activePlan.currentStreakDays}d",
                                                style = MaterialTheme.typography.headlineMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.warning
                                            )
                                        }
                                        Text(
                                            text = "Best ${activePlan.longestStreakDays}d",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textMuted
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(spacing.sm))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Plan Progress",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted
                                    )
                                    Text(
                                        text = "${uiState.completedTasksCount}/${uiState.totalTasksCount} blocks",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                }
                                Spacer(modifier = Modifier.height(spacing.xxs))
                                LinearProgressIndicator(
                                    progress = { uiState.overallProgressFraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(MaterialTheme.shapes.small),
                                    color = colors.primary,
                                    trackColor = colors.surfaceSubtle
                                )
                            }

                            AppCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                    ) {
                                        Icon(
                                            imageVector = if (activePlan.reminderEnabled) Icons.Default.NotificationsActive else Icons.Default.Notifications,
                                            contentDescription = null,
                                            tint = if (activePlan.reminderEnabled) colors.primary else colors.textMuted,
                                            modifier = Modifier.size(AppTheme.sizes.iconSm)
                                        )
                                        Column {
                                            Text(
                                                text = "Daily Reminder",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.textPrimary
                                            )
                                            Text(
                                                text = if (activePlan.reminderEnabled) {
                                                    String.format(Locale.US, "Active at %02d:00", activePlan.reminderHour)
                                                } else {
                                                    "Disabled"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textMuted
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
                                    Spacer(modifier = Modifier.height(spacing.xs))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                                    ) {
                                        listOf(7, 9, 18, 20, 21).forEach { hr ->
                                            AppChip(
                                                label = String.format(Locale.US, "%02d:00", hr),
                                                selected = activePlan.reminderHour == hr,
                                                onClick = {
                                                    viewModel.updateReminderSettings(
                                                        plan = activePlan,
                                                        enabled = true,
                                                        hour = hr,
                                                        minute = 0,
                                                        onPlansUpdated = syncReminders
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(colors.border))

                        Box(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            LazyColumn(
                                modifier = Modifier
                                    .widthIn(max = AppTheme.sizes.maxContentWidth)
                                    .fillMaxSize()
                                    .padding(horizontal = spacing.lg, vertical = spacing.md),
                                verticalArrangement = Arrangement.spacedBy(spacing.sm),
                                contentPadding = PaddingValues(bottom = spacing.xl)
                            ) {
                                item {
                                    SectionHeader(
                                        title = "Today's Focus (${uiState.todayTasks.count { it.isCompleted }}/${uiState.todayTasks.size})"
                                    )
                                }

                                if (uiState.todayTasks.isEmpty()) {
                                    item {
                                        AppCard(subtle = true, modifier = Modifier.fillMaxWidth()) {
                                            Text(
                                                text = "No pending tasks left for today. Review upcoming blocks or launch a mock test.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textMuted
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
                                        Spacer(modifier = Modifier.height(spacing.xs))
                                        SectionHeader(
                                            title = "Overdue Catch-Up",
                                            count = uiState.overdueTasks.size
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
                                    Spacer(modifier = Modifier.height(spacing.xs))
                                    SectionHeader(
                                        title = "Schedule Timeline",
                                        count = uiState.upcomingBuckets.size
                                    )
                                }

                                items(uiState.upcomingBuckets, key = { "dt_bucket_${it.dateKey}" }) { bucket ->
                                    val isToday = bucket.dateKey == uiState.todayDateKey
                                    AppCard(
                                        selected = isToday,
                                        subtle = !isToday,
                                        borderColor = if (isToday) colors.primary.copy(alpha = 0.55f) else colors.border,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (isToday) {
                                                    AppBadge(text = "TODAY", color = colors.primary)
                                                }
                                                Text(
                                                    text = bucketSdf.format(Date(bucket.dateMillis)),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.textPrimary
                                                )
                                            }
                                            AppBadge(
                                                text = "${bucket.tasks.count { it.isCompleted }}/${bucket.tasks.size} • ${bucket.tasks.sumOf { it.estimatedMinutes }}m",
                                                color = colors.textMuted,
                                                containerColor = colors.surface
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(spacing.xs))
                                        HorizontalDivider(color = colors.border)
                                        Spacer(modifier = Modifier.height(spacing.xxs))
                                        Column {
                                            bucket.tasks.forEach { task ->
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = AppTheme.sizes.minTouchTarget)
                                                        .clickable { viewModel.toggleTaskCompleted(task) }
                                                ) {
                                                    Checkbox(
                                                        checked = task.isCompleted,
                                                        onCheckedChange = { viewModel.toggleTaskCompleted(task) }
                                                    )
                                                    Text(
                                                        text = task.title,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                                                        color = if (task.isCompleted) colors.textMuted else colors.textPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Spacer(modifier = Modifier.width(spacing.xs))
                                                    AppBadge(
                                                        text = "${task.resolvedType.label.split(" ")[0]} • ${task.estimatedMinutes}m",
                                                        color = colors.primary
                                                    )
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
                AppButton(
                    text = "Delete",
                    onClick = {
                        viewModel.deletePlan(pending.id, onPlansUpdated = syncReminders)
                        planPendingDelete = null
                    },
                    variant = AppButtonVariant.DESTRUCTIVE,
                    compactHeight = true
                )
            },
            dismissButton = {
                AppButton(
                    text = "Cancel",
                    onClick = { planPendingDelete = null },
                    variant = AppButtonVariant.GHOST,
                    compactHeight = true
                )
            }
        )
    }
}
