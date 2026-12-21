package org.opened.desktop.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.opened.app.core.database.entity.CodePrepSessionStatus
import org.opened.app.core.database.entity.CodePrepSetEntity
import org.opened.app.core.database.entity.MockTestEntity
import org.opened.app.core.database.entity.MockTestStatus
import org.opened.app.core.database.model.ChapterStatus
import org.opened.app.core.database.model.SearchResultItem
import org.opened.app.core.database.model.SearchResultType
import org.opened.app.core.database.model.StudyPathSummary
import org.opened.app.core.database.model.StudyPathWithModules
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppTextField
import org.opened.app.ui.designsystem.EmptyState
import org.opened.app.ui.designsystem.SectionHeader
import org.opened.app.ui.designsystem.StatusBanner
import org.opened.app.ui.designsystem.StatusSeverity
import org.opened.app.ui.home.DailyMistakeReviewBanner
import org.opened.app.ui.home.HomeViewModel
import org.opened.app.ui.home.MistakeReviewDialog
import org.opened.app.ui.plan.HomeExamCountdownBanner
import org.opened.app.ui.platform.openEdViewModel
import org.opened.app.ui.theme.AppTheme
import org.opened.desktop.ui.components.DesktopContentHorizontalPadding
import org.opened.desktop.ui.components.DesktopContentMaxWidth
import org.opened.desktop.ui.components.DesktopContentVerticalPadding
import org.opened.desktop.ui.components.DesktopElevatedCard
import org.opened.desktop.ui.components.DesktopHoverIconButton
import org.opened.desktop.ui.components.DesktopPageHeader
import org.opened.desktop.ui.components.DesktopProgressBar
import org.opened.desktop.ui.components.DesktopTooltipBox
import org.opened.desktop.ui.components.formatRemainingClock
import org.opened.desktop.ui.components.pluralize
import org.opened.desktop.ui.components.shortenDisplayTitle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class ResumeActivityItem(
    val id: String,
    val badge: String,
    val title: String,
    val subtitle: String,
    val actionLabel: String,
    val icon: ImageVector,
    val onClick: () -> Unit
)

@Composable
fun DesktopHomeScreen(
    onNavigateToWizard: () -> Unit,
    onNavigateToWorkspace: (String, String?) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToMockTests: (String) -> Unit,
    onNavigateToStudyPlan: () -> Unit = {},
    onResumeMockTest: (String) -> Unit = {},
    onResumeCodePrep: (String) -> Unit = {},
    recentPaths: List<StudyPathWithModules> = emptyList(),
    recentMockTests: List<MockTestEntity> = emptyList(),
    recentCodePrepSets: List<CodePrepSetEntity> = emptyList(),
    viewModel: HomeViewModel = openEdViewModel()
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var courseToDelete by remember { mutableStateOf<StudyPathSummary?>(null) }
    var showMistakeReview by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.checkApiKey()
    }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { error ->
            snackbarHostState.showSnackbar(error)
            viewModel.clearErrorMessage()
        }
    }

    val resumeItems = remember(recentPaths, recentMockTests, recentCodePrepSets) {
        buildList {
            val activeCourse = recentPaths
                .filterNot { it.isExamPrepAnchor }
                .filter { it.totalChaptersCount > 0 }
                .maxByOrNull { it.studyPath.updatedAt }
            if (activeCourse != null) {
                val ordered = activeCourse.sortedModules.flatMap { it.sortedChapters }
                val targetChapter = ordered.firstOrNull { it.status != ChapterStatus.COMPLETED }
                    ?: ordered.maxByOrNull { it.updatedAt }
                add(
                    ResumeActivityItem(
                        id = "resume_course_${activeCourse.studyPath.id}",
                        badge = "Course",
                        title = shortenDisplayTitle(activeCourse.studyPath.title, 44),
                        subtitle = targetChapter?.let { shortenDisplayTitle(it.title, 54) }
                            ?: "${activeCourse.completedChaptersCount}/${activeCourse.totalChaptersCount} chapters done",
                        actionLabel = "Resume",
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        onClick = { onNavigateToWorkspace(activeCourse.studyPath.id, targetChapter?.id) }
                    )
                )
            }

            val inProgressExam = recentMockTests
                .filter { it.status == MockTestStatus.IN_PROGRESS }
                .maxByOrNull { it.createdAt }
            if (inProgressExam != null) {
                val remSec = (inProgressExam.timeLimitMinutes.coerceAtLeast(1) * 60 - inProgressExam.timeSpentSeconds).coerceAtLeast(0)
                val timePart = if (inProgressExam.timeSpentSeconds > 0) " • ${formatRemainingClock(remSec)} left" else ""
                add(
                    ResumeActivityItem(
                        id = "resume_exam_${inProgressExam.id}",
                        badge = "Mock Exam",
                        title = shortenDisplayTitle(inProgressExam.title, 44),
                        subtitle = "${inProgressExam.totalAnswered}/${inProgressExam.totalQuestions} answered$timePart",
                        actionLabel = "Resume",
                        icon = Icons.AutoMirrored.Filled.Assignment,
                        onClick = { onResumeMockTest(inProgressExam.id) }
                    )
                )
            }

            val activeCodePrep = recentCodePrepSets
                .filter { it.status != CodePrepSessionStatus.COMPLETED }
                .maxByOrNull { it.updatedAt }
            if (activeCodePrep != null) {
                val timePart = if (activeCodePrep.timeSpentSeconds > 0) " • ${formatRemainingClock(activeCodePrep.timeSpentSeconds)}" else ""
                add(
                    ResumeActivityItem(
                        id = "resume_cp_${activeCodePrep.id}",
                        badge = "Code Prep",
                        title = shortenDisplayTitle(activeCodePrep.title, 44),
                        subtitle = "${activeCodePrep.passedCount}/${activeCodePrep.totalQuestions} passed$timePart",
                        actionLabel = "Continue",
                        icon = Icons.Default.Code,
                        onClick = { onResumeCodePrep(activeCodePrep.id) }
                    )
                )
            }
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
                title = "Courses",
                subtitle = if (uiState.studyPaths.isEmpty()) {
                    "Provider: ${uiState.activeProviderName}"
                } else {
                    "${pluralize(uiState.studyPaths.size, "course")} • ${uiState.activeProviderName}"
                },
                actions = {
                    if (uiState.studyPaths.isNotEmpty()) {
                        AppButton(
                            text = "New Course",
                            onClick = onNavigateToWizard,
                            leadingIcon = Icons.Default.Add,
                            variant = AppButtonVariant.PRIMARY,
                            compactHeight = true
                        )
                    }
                }
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = DesktopContentHorizontalPadding, vertical = DesktopContentVerticalPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = DesktopContentMaxWidth)
                        .fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(spacing.md)
                ) {
                    AnimatedVisibility(visible = !uiState.hasApiKey) {
                        StatusBanner(
                            title = "${uiState.activeProviderName} API Key Required",
                            message = "Add your personal API key in Settings to generate courses and mock tests.",
                            severity = StatusSeverity.ERROR,
                            icon = Icons.Default.Key,
                            onClick = onNavigateToSettings,
                            actionLabel = "Open Settings",
                            onAction = onNavigateToSettings
                        )
                    }

                    AppTextField(
                        value = uiState.searchQuery,
                        onValueChange = { viewModel.onSearchQueryChanged(it) },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = "Search chapters, revisions, notes & Q&A...",
                        leadingIcon = Icons.Default.Search,
                        showClearButton = true
                    )

                    when {
                        uiState.searchQuery.isNotBlank() -> {
                            DesktopSearchResultsGrid(
                                results = uiState.searchResults,
                                isSearching = uiState.isSearching,
                                onResultClick = { item -> onNavigateToWorkspace(item.pathId, item.chapterId) }
                            )
                        }
                        uiState.isLoading && uiState.studyPaths.isEmpty() -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = colors.primary)
                            }
                        }
                        uiState.studyPaths.isEmpty() -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(spacing.md)
                            ) {
                                HomeExamCountdownBanner(
                                    activePlan = uiState.activeExamPlan,
                                    daysRemaining = uiState.examCountdownDays,
                                    todayTasks = uiState.todayPlanTasks,
                                    overdueCount = uiState.overduePlanTasksCount,
                                    onToggleTask = viewModel::toggleTodayPlanTask,
                                    onOpenStudyPlan = onNavigateToStudyPlan
                                )
                                DailyMistakeReviewBanner(
                                    dueCount = uiState.dueMistakeCards.size,
                                    totalCount = uiState.mistakeReviewCards.size,
                                    onStartReview = { showMistakeReview = true }
                                )
                                if (resumeItems.isNotEmpty()) {
                                    ContinueStudyingStrip(items = resumeItems)
                                }
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    EmptyState(
                                        icon = Icons.Default.AutoAwesome,
                                        title = "No courses yet",
                                        description = "Create a personalized curriculum or launch Exam Prep mock tests.",
                                        actionLabel = "Create Course",
                                        actionIcon = Icons.Default.Add,
                                        onAction = onNavigateToWizard
                                    )
                                }
                            }
                        }
                        else -> {
                            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                val columns = when {
                                    maxWidth >= 1180.dp -> 4
                                    maxWidth >= 820.dp -> 3
                                    else -> 2
                                }
                                val rows = remember(uiState.studyPaths, columns) {
                                    uiState.studyPaths.chunked(columns)
                                }
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                    contentPadding = PaddingValues(bottom = spacing.lg)
                                ) {
                                    item(key = "home_banners") {
                                        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                            HomeExamCountdownBanner(
                                                activePlan = uiState.activeExamPlan,
                                                daysRemaining = uiState.examCountdownDays,
                                                todayTasks = uiState.todayPlanTasks,
                                                overdueCount = uiState.overduePlanTasksCount,
                                                onToggleTask = viewModel::toggleTodayPlanTask,
                                                onOpenStudyPlan = onNavigateToStudyPlan
                                            )
                                            DailyMistakeReviewBanner(
                                                dueCount = uiState.dueMistakeCards.size,
                                                totalCount = uiState.mistakeReviewCards.size,
                                                onStartReview = { showMistakeReview = true }
                                            )
                                            if (resumeItems.isNotEmpty()) {
                                                ContinueStudyingStrip(items = resumeItems)
                                            }
                                        }
                                    }

                                    item(key = "courses_header") {
                                        SectionHeader(title = "Your Library", count = uiState.studyPaths.size)
                                    }

                                    items(rows, key = { row -> "course_row_${row.first().studyPath.id}" }) { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                                        ) {
                                            rowItems.forEach { item ->
                                                DesktopCourseCard(
                                                    item = item,
                                                    onOpenCourse = { onNavigateToWorkspace(item.studyPath.id, null) },
                                                    onOpenMockTests = { onNavigateToMockTests(item.studyPath.id) },
                                                    onDeleteRequest = { courseToDelete = item },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            repeat(columns - rowItems.size) {
                                                Spacer(modifier = Modifier.weight(1f))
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

    if (showMistakeReview) {
        val reviewPool = uiState.dueMistakeCards.ifEmpty { uiState.mistakeReviewCards }
        MistakeReviewDialog(
            cards = reviewPool,
            cardStates = uiState.sm2CardStates,
            onRateCard = viewModel::rateMistakeCard,
            onDismiss = { showMistakeReview = false }
        )
    }

    courseToDelete?.let { pending ->
        AlertDialog(
            onDismissRequest = { courseToDelete = null },
            title = { Text("Delete Course?", fontWeight = FontWeight.Bold) },
            text = {
                Text("Remove \"${pending.studyPath.title}\", its chapters, revisions, and mock tests?")
            },
            confirmButton = {
                AppButton(
                    text = "Delete",
                    onClick = {
                        viewModel.deleteStudyPath(pending.studyPath.id)
                        courseToDelete = null
                    },
                    variant = AppButtonVariant.DESTRUCTIVE,
                    compactHeight = true
                )
            },
            dismissButton = {
                AppButton(
                    text = "Cancel",
                    onClick = { courseToDelete = null },
                    variant = AppButtonVariant.GHOST,
                    compactHeight = true
                )
            }
        )
    }
}

@Composable
private fun ContinueStudyingStrip(items: List<ResumeActivityItem>) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        SectionHeader(title = "Continue Studying")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items.forEach { item ->
                DesktopElevatedCard(
                    onClick = item.onClick,
                    contentPadding = 14.dp,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            AppBadge(text = item.badge, color = colors.primary)
                        }
                        AppButton(
                            text = item.actionLabel,
                            onClick = item.onClick,
                            leadingIcon = Icons.Default.PlayArrow,
                            variant = AppButtonVariant.TONAL,
                            compactHeight = true
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = item.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            repeat((3 - items.size).coerceAtLeast(0)) {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun DesktopCourseCard(
    item: StudyPathSummary,
    onOpenCourse: () -> Unit,
    onOpenMockTests: () -> Unit,
    onDeleteRequest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val path = item.studyPath
    val totalChapters = item.totalChapters
    val completedChapters = item.completedChapters
    val progress = item.calculatedProgress.coerceIn(0f, 1f)
    val sdf = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }
    var menuExpanded by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val hasDistinctTopic = path.topic.isNotBlank() && !path.topic.equals(path.title, ignoreCase = true)

    ContextMenuArea(
        items = {
            listOf(
                ContextMenuItem("Continue Course", onOpenCourse),
                ContextMenuItem("Open Exam Prep", onOpenMockTests),
                ContextMenuItem("Delete", onDeleteRequest)
            )
        }
    ) {
        // Equal-height strategy without IntrinsicSize.Max: uniform heightIn + fixed title/topic lines
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 216.dp)
                .clip(MaterialTheme.shapes.medium)
                .hoverable(interactionSource)
                .clickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    onClick = onOpenCourse
                ),
            shape = MaterialTheme.shapes.medium,
            color = if (isHovered) colors.surfaceSubtle else colors.surface,
            border = BorderStroke(
                1.dp,
                if (isHovered) colors.borderStrong.copy(alpha = 0.65f)
                else colors.borderStrong.copy(alpha = if (colors.isBorderless) 0.28f else 0.4f)
            ),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppBadge(
                        text = path.userLevel.replace('_', ' '),
                        color = colors.primary
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = sdf.format(Date(path.updatedAt)),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                            maxLines = 1
                        )
                        Box {
                            DesktopHoverIconButton(
                                icon = Icons.Default.MoreVert,
                                contentDescription = "More options",
                                onClick = { menuExpanded = true },
                                size = 26.dp,
                                iconSize = 16.dp
                            )
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                                containerColor = colors.surface
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Exam Prep", color = colors.textPrimary) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.Assignment, contentDescription = null, tint = colors.textMuted) },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenMockTests()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete", color = colors.danger) },
                                    leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = colors.danger) },
                                    onClick = {
                                        menuExpanded = false
                                        onDeleteRequest()
                                    }
                                )
                            }
                        }
                    }
                }

                DesktopTooltipBox(tooltip = if (path.title.length > 48) path.title else "") {
                    Text(
                        text = path.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        minLines = 2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = if (hasDistinctTopic) path.topic else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                    minLines = 1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                contentDescription = null,
                                tint = colors.textMuted,
                                modifier = Modifier.size(AppTheme.sizes.iconXs)
                            )
                            Spacer(modifier = Modifier.width(spacing.xxs))
                            Text(
                                text = "${pluralize(item.totalModules, "module")} • ${pluralize(totalChapters, "chapter")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${(progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = colors.primary
                        )
                    }

                    DesktopProgressBar(
                        progress = progress,
                        height = 6.dp,
                        color = colors.primary,
                        trackColor = colors.surfaceSubtle
                    )
                }

                Spacer(modifier = Modifier.height(spacing.xxs))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppButton(
                        text = "Exam Prep",
                        onClick = onOpenMockTests,
                        leadingIcon = Icons.AutoMirrored.Filled.Assignment,
                        variant = AppButtonVariant.OUTLINED,
                        compactHeight = true
                    )

                    AppButton(
                        text = if (completedChapters > 0) "Continue" else "Open",
                        onClick = onOpenCourse,
                        leadingIcon = Icons.Default.School,
                        variant = AppButtonVariant.PRIMARY,
                        compactHeight = true
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopSearchResultsGrid(
    results: List<SearchResultItem>,
    isSearching: Boolean,
    onResultClick: (SearchResultItem) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    when {
        isSearching -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.primary)
            }
        }
        results.isEmpty() -> {
            EmptyState(
                icon = Icons.Default.Search,
                title = "No Matches Found",
                description = "Try another keyword across chapters, revisions, or Q&A."
            )
        }
        else -> {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                SectionHeader(title = "Search Results", count = results.size)
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 320.dp),
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    contentPadding = PaddingValues(bottom = spacing.lg)
                ) {
                    items(results, key = { "${it.type}_${it.id}" }) { result ->
                        val typeLabel = when (result.type) {
                            SearchResultType.CHAPTER -> "Chapter"
                            SearchResultType.REVISION_NOTE -> "Revision Note"
                            SearchResultType.QA_THREAD -> "Q&A"
                        }
                        AppCard(
                            onClick = { onResultClick(result) },
                            subtle = true,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppBadge(text = typeLabel, color = colors.primary)
                                Text(
                                    text = result.pathTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(spacing.xs))
                            Text(
                                text = result.chapterTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(spacing.xxs))
                            Text(
                                text = result.snippet,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
