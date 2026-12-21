package org.opened.app.ui.plan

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.opened.app.core.database.entity.ExamPlanEntity
import org.opened.app.core.database.entity.PlanTaskType
import org.opened.app.core.database.entity.StudyPlanTaskEntity
import org.opened.app.core.database.model.StudyPathSummary
import org.opened.app.core.plan.StudyPlanScheduler
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppChip
import org.opened.app.ui.designsystem.AppIconButton
import org.opened.app.ui.designsystem.AppTextField
import org.opened.app.ui.designsystem.AppTopBar
import org.opened.app.ui.designsystem.EmptyState
import org.opened.app.ui.designsystem.SectionHeader
import org.opened.app.ui.designsystem.SelectionChipOption
import org.opened.app.ui.designsystem.SelectionChips
import org.opened.app.ui.platform.openEdViewModel
import org.opened.app.ui.platform.rememberPlatformExamReminderSync
import org.opened.app.ui.theme.AppTheme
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
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    AppCard(
        onClick = onOpenStudyPlan,
        containerColor = colors.primarySoft.copy(alpha = 0.28f),
        borderColor = colors.primary.copy(alpha = 0.25f),
        modifier = modifier.fillMaxWidth()
    ) {
        if (activePlan == null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(AppTheme.sizes.iconMd)
                    )
                    Column {
                        Text(
                            text = "Exam Countdown & Plan",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Schedule chapters, revision & mock tests backward.",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(spacing.sm))
                AppButton(
                    text = "Set Plan",
                    onClick = onOpenStudyPlan,
                    variant = AppButtonVariant.TONAL,
                    compactHeight = true
                )
            }
        } else {
            val doneToday = todayTasks.count { it.isCompleted }
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activePlan.examName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val overdueText = if (overdueCount > 0) " • $overdueCount overdue" else ""
                        Text(
                            text = "Today: $doneToday/${todayTasks.size} completed$overdueText",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        AppBadge(
                            text = "${daysRemaining}d left",
                            color = colors.onPrimary,
                            containerColor = colors.primary
                        )
                        if (activePlan.currentStreakDays > 0) {
                            AppBadge(
                                text = "${activePlan.currentStreakDays}d streak",
                                color = colors.warning
                            )
                        }
                    }
                }

                if (todayTasks.isNotEmpty()) {
                    todayTasks.take(3).forEach { task ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = AppTheme.sizes.minTouchTarget)
                                .clickable { onToggleTask(task) }
                        ) {
                            Checkbox(
                                checked = task.isCompleted,
                                onCheckedChange = { onToggleTask(task) }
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
                            Text(
                                text = task.resolvedType.label.split(" ")[0],
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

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
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (!isTab) {
                AppTopBar(
                    title = "Study Plan",
                    onNavigateBack = onNavigateBack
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
                    CircularProgressIndicator(color = colors.primary)
                }
            } else {
                val activePlan = uiState.activePlan
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = spacing.screenHorizontal),
                    contentPadding = PaddingValues(top = spacing.sm, bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(spacing.sectionGap)
                ) {
                    if (uiState.plans.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    SelectionChips(
                                        options = uiState.plans.map { SelectionChipOption(it.id, it.examName) },
                                        isSelected = { it == activePlan?.id },
                                        onSelect = { viewModel.selectPlan(it) },
                                        scrollable = true
                                    )
                                }
                                Spacer(modifier = Modifier.width(spacing.sm))
                                AppButton(
                                    text = "New Plan",
                                    onClick = { viewModel.openCreateDialog() },
                                    leadingIcon = Icons.Default.Add,
                                    variant = AppButtonVariant.TONAL,
                                    compactHeight = true
                                )
                            }
                        }
                    }

                    if (activePlan == null) {
                        item {
                            EmptyState(
                                icon = Icons.Default.CalendarMonth,
                                title = "No active exam plan",
                                description = "Pick your exam date and course to schedule chapters, revisions, and mock exams.",
                                actionLabel = "Create Plan",
                                actionIcon = Icons.Default.Add,
                                onAction = { viewModel.openCreateDialog() }
                            )
                        }
                    } else {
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

                        item {
                            SectionHeader(
                                title = "Today's Focus (${uiState.todayTasks.count { it.isCompleted }}/${uiState.todayTasks.size})"
                            )
                        }

                        if (uiState.todayTasks.isEmpty()) {
                            item {
                                AppCard(subtle = true, modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "All tasks scheduled for today are clear. Review upcoming blocks or practice a mock test.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textMuted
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

                        if (uiState.overdueTasks.isNotEmpty()) {
                            item {
                                SectionHeader(
                                    title = "Overdue Catch-Up",
                                    count = uiState.overdueTasks.size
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

                        item {
                            SectionHeader(
                                title = "Schedule Timeline",
                                count = uiState.upcomingBuckets.size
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
                AppButton(
                    text = "Delete",
                    onClick = {
                        viewModel.deletePlan(pending.id, onPlansUpdated = syncPlatformReminders)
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
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    AppCard(
        containerColor = colors.primarySoft.copy(alpha = 0.25f),
        borderColor = colors.primary.copy(alpha = 0.25f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = plan.examName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = "${sdf.format(Date(plan.targetExamDateMillis))} • ${plan.dailyMinutesTarget}m/day",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }
            AppIconButton(
                icon = Icons.Default.Delete,
                contentDescription = "Delete plan",
                tint = colors.textMuted,
                onClick = onDeletePlan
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
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = daysLeft.toString(),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.primary
                    )
                    Text(
                        text = "Days Left",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
            }
            AppCard(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(spacing.sm)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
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
                            text = "${plan.currentStreakDays}d",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.warning
                        )
                    }
                    Text(
                        text = "Streak (Best ${plan.longestStreakDays}d)",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Plan Completion",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Text(
                text = "$completedCount/$totalCount blocks",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = colors.primary
            )
        }
        Spacer(modifier = Modifier.height(spacing.xxs))
        LinearProgressIndicator(
            progress = { progressFraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(MaterialTheme.shapes.small),
            color = colors.primary,
            trackColor = colors.surfaceSubtle
        )

        Spacer(modifier = Modifier.height(spacing.sm))
        HorizontalDivider(color = colors.border)
        Spacer(modifier = Modifier.height(spacing.xs))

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
                    imageVector = if (plan.reminderEnabled) Icons.Default.NotificationsActive else Icons.Default.Notifications,
                    contentDescription = null,
                    tint = if (plan.reminderEnabled) colors.primary else colors.textMuted,
                    modifier = Modifier.size(AppTheme.sizes.iconSm)
                )
                Column {
                    Text(
                        text = "Daily Reminder",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (plan.reminderEnabled) {
                            String.format(Locale.US, "Daily at %02d:00", plan.reminderHour)
                        } else {
                            "Disabled"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
            }
            Switch(
                checked = plan.reminderEnabled,
                onCheckedChange = onToggleReminder
            )
        }

        if (plan.reminderEnabled) {
            Spacer(modifier = Modifier.height(spacing.xs))
            SelectionChips(
                options = listOf(7, 9, 18, 20, 21).map { hr ->
                    SelectionChipOption(hr, String.format(Locale.US, "%02d:00", hr))
                },
                isSelected = { it == plan.reminderHour },
                onSelect = onChangeReminderHour,
                scrollable = true
            )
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
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val typeColor = when (task.resolvedType) {
        PlanTaskType.CHAPTER -> colors.primary
        PlanTaskType.REVISION -> colors.secondary
        PlanTaskType.MOCK_TEST -> colors.warning
    }
    val typeIcon = when (task.resolvedType) {
        PlanTaskType.CHAPTER -> Icons.AutoMirrored.Filled.MenuBook
        PlanTaskType.REVISION -> Icons.Default.Refresh
        PlanTaskType.MOCK_TEST -> Icons.AutoMirrored.Filled.Assignment
    }

    AppCard(
        containerColor = if (isOverdue) colors.danger.copy(alpha = 0.08f) else colors.surface,
        borderColor = if (isOverdue) colors.danger.copy(alpha = 0.35f) else colors.border,
        contentPadding = PaddingValues(horizontal = spacing.sm, vertical = spacing.xs),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppTheme.sizes.minTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            Checkbox(checked = task.isCompleted, onCheckedChange = { onToggle() })
            Icon(
                imageVector = typeIcon,
                contentDescription = null,
                tint = typeColor,
                modifier = Modifier.size(AppTheme.sizes.iconSm)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                    color = if (task.isCompleted) colors.textMuted else colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${task.resolvedType.label} • ${task.estimatedMinutes}m${if (isOverdue) " • Due ${task.scheduledDateKey}" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isOverdue) colors.danger else colors.textMuted
                )
            }
            if (onLaunch != null && task.targetId != null) {
                AppButton(
                    text = if (task.resolvedType == PlanTaskType.MOCK_TEST) "Practice" else "Open",
                    onClick = onLaunch,
                    variant = AppButtonVariant.GHOST,
                    compactHeight = true
                )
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
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    AppCard(
        subtle = !isToday,
        selected = isToday,
        borderColor = if (isToday) colors.primary.copy(alpha = 0.55f) else colors.border,
        contentPadding = PaddingValues(spacing.md),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = (if (isToday) "TODAY • " else "") + sdf.format(Date(bucket.dateMillis)),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (isToday) colors.primary else colors.textPrimary
            )
            val totalMin = bucket.tasks.sumOf { it.estimatedMinutes }
            Text(
                text = "${bucket.tasks.count { it.isCompleted }}/${bucket.tasks.size} • ${totalMin}m",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted
            )
        }
        Spacer(modifier = Modifier.height(spacing.xs))
        bucket.tasks.forEach { task ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = AppTheme.sizes.minTouchTarget)
                    .clickable { onToggleTask(task) }
            ) {
                Checkbox(
                    checked = task.isCompleted,
                    onCheckedChange = { onToggleTask(task) }
                )
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodySmall,
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                    color = if (task.isCompleted) colors.textMuted else colors.textPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(spacing.xs))
                Text(
                    text = "${task.resolvedType.label.split(" ")[0]} • ${task.estimatedMinutes}m",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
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
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = colors.surface,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .systemBarsPadding()
                .padding(vertical = spacing.md)
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .padding(spacing.lg)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "New Study Plan",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    AppIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = "Close",
                        onClick = onDismiss
                    )
                }

                AppTextField(
                    value = examName,
                    onValueChange = { examName = it },
                    label = "Target Exam Name",
                    placeholder = "e.g. JEE Advanced, GATE CSE, AWS SAA-C03",
                    modifier = Modifier.fillMaxWidth()
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    listOf("JEE Advanced", "NEET-UG", "GATE CSE", "UPSC Prelims", "AWS SAA-C03", "Semester Final").forEach { preset ->
                        AppChip(
                            label = preset,
                            selected = examName == preset,
                            onClick = { examName = preset }
                        )
                    }
                }

                if (courses.isNotEmpty()) {
                    SectionHeader(title = "Course Syllabus")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        courses.forEach { course ->
                            AppChip(
                                label = course.studyPath.topic,
                                selected = selectedPathId == course.studyPath.id,
                                onClick = { selectedPathId = course.studyPath.id }
                            )
                        }
                        AppChip(
                            label = "Mock/Revision Only",
                            selected = selectedPathId.isBlank(),
                            onClick = { selectedPathId = "" }
                        )
                    }
                }

                SectionHeader(title = "Target Date: ${sdf.format(Date(targetMillis))} ($daysOut d)")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    listOf(7, 14, 21, 30, 45, 60, 90).forEach { presetDays ->
                        AppChip(
                            label = "${presetDays}d",
                            selected = daysOut == presetDays,
                            onClick = { daysOut = presetDays }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    AppButton(
                        text = "-1d",
                        onClick = { daysOut = (daysOut - 1).coerceAtLeast(1) },
                        variant = AppButtonVariant.OUTLINED,
                        compactHeight = true
                    )
                    AppButton(
                        text = "+1d",
                        onClick = { daysOut = (daysOut + 1).coerceAtMost(365) },
                        variant = AppButtonVariant.OUTLINED,
                        compactHeight = true
                    )
                    AppButton(
                        text = "+1w",
                        onClick = { daysOut = (daysOut + 7).coerceAtMost(365) },
                        variant = AppButtonVariant.OUTLINED,
                        compactHeight = true
                    )
                }

                SectionHeader(title = "Daily Study Target ($dailyMinutes min)")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    listOf(30, 60, 90, 120, 180).forEach { mins ->
                        AppChip(
                            label = "${mins}m",
                            selected = dailyMinutes == mins,
                            onClick = { dailyMinutes = mins }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Daily Reminder",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = String.format(Locale.US, "Notify at %02d:00 when tasks are due", reminderHour),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                    Switch(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
                }

                if (reminderEnabled) {
                    SelectionChips(
                        options = listOf(7, 9, 18, 20, 21).map { hr ->
                            SelectionChipOption(hr, String.format(Locale.US, "%02d:00", hr))
                        },
                        isSelected = { it == reminderHour },
                        onSelect = { reminderHour = it },
                        scrollable = true
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    AppButton(
                        text = "Cancel",
                        onClick = onDismiss,
                        variant = AppButtonVariant.OUTLINED,
                        modifier = Modifier.weight(1f)
                    )
                    AppButton(
                        text = "Schedule Plan",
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
                        variant = AppButtonVariant.PRIMARY,
                        modifier = Modifier.weight(1.3f)
                    )
                }
            }
        }
    }
}
