package org.opened.desktop.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.opened.app.core.database.model.SearchResultItem
import org.opened.app.core.database.model.SearchResultType
import org.opened.app.core.database.model.StudyPathSummary
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppIconButton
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
import org.opened.desktop.ui.components.DesktopPageHeader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DesktopHomeScreen(
    onNavigateToWizard: () -> Unit,
    onNavigateToWorkspace: (String, String?) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToMockTests: (String) -> Unit,
    onNavigateToStudyPlan: () -> Unit = {},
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
                    "${uiState.studyPaths.size} courses • ${uiState.activeProviderName}"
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
                    .padding(horizontal = spacing.lg, vertical = spacing.md),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = AppTheme.sizes.maxContentWidth)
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

                    if (uiState.searchQuery.isBlank()) {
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
                    }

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
                        else -> {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 310.dp),
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(spacing.sm),
                                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                contentPadding = PaddingValues(bottom = spacing.lg)
                            ) {
                                items(uiState.studyPaths, key = { it.studyPath.id }) { item ->
                                    DesktopCourseCard(
                                        item = item,
                                        onOpenCourse = { onNavigateToWorkspace(item.studyPath.id, null) },
                                        onOpenMockTests = { onNavigateToMockTests(item.studyPath.id) },
                                        onDeleteRequest = { courseToDelete = item }
                                    )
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
private fun DesktopCourseCard(
    item: StudyPathSummary,
    onOpenCourse: () -> Unit,
    onOpenMockTests: () -> Unit,
    onDeleteRequest: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val path = item.studyPath
    val totalChapters = item.totalChapters
    val completedChapters = item.completedChapters
    val progress = item.calculatedProgress.coerceIn(0f, 1f)
    val sdf = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }

    AppCard(
        onClick = onOpenCourse,
        modifier = Modifier.fillMaxWidth()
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = sdf.format(Date(path.updatedAt)),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
                AppIconButton(
                    icon = Icons.Default.DeleteOutline,
                    contentDescription = "Delete course",
                    tint = colors.textMuted,
                    onClick = onDeleteRequest
                )
            }
        }

        Spacer(modifier = Modifier.height(spacing.xs))

        Text(
            text = path.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        if (path.topic.isNotBlank() && !path.topic.equals(path.title, ignoreCase = true)) {
            Spacer(modifier = Modifier.height(spacing.xxs))
            Text(
                text = path.topic,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(spacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(AppTheme.sizes.iconXs)
                )
                Spacer(modifier = Modifier.width(spacing.xxs))
                Text(
                    text = "${item.totalModules} modules • $totalChapters chapters",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }
            Text(
                text = "${(progress * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = colors.primary
            )
        }

        Spacer(modifier = Modifier.height(spacing.xs))

        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(MaterialTheme.shapes.small),
            color = colors.primary,
            trackColor = colors.surfaceSubtle
        )

        Spacer(modifier = Modifier.height(spacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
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
                variant = AppButtonVariant.TONAL,
                compactHeight = true,
                modifier = Modifier.weight(1f)
            )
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
