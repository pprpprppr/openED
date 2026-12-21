package org.opened.app.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import org.opened.app.ui.codeprep.CodePrepHubScreen
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppIconButton
import org.opened.app.ui.designsystem.AppTextField
import org.opened.app.ui.designsystem.AppTopBar
import org.opened.app.ui.designsystem.EmptyState
import org.opened.app.ui.designsystem.SectionHeader
import org.opened.app.ui.designsystem.StatusBanner
import org.opened.app.ui.designsystem.StatusSeverity
import org.opened.app.ui.mocktest.MockTestListScreen
import org.opened.app.ui.plan.ExamPlanScreen
import org.opened.app.ui.plan.HomeExamCountdownBanner
import org.opened.app.ui.platform.openEdViewModel
import org.opened.app.ui.theme.AppTheme
import org.opened.app.ui.theme.LocalReducedMotion
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    onNavigateToWizard: () -> Unit,
    onNavigateToWorkspace: (String, String?) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToMockTests: (String) -> Unit = {},
    onTakeMockTest: (String) -> Unit = {},
    onViewMockTestResult: (String) -> Unit = {},
    onStartCodePrepSession: (String) -> Unit = {},
    onViewCodePrepResult: (String) -> Unit = {},
    viewModel: HomeViewModel = openEdViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showMistakeReview by remember { mutableStateOf(false) }
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val reducedMotion = LocalReducedMotion.current

    LaunchedEffect(Unit) {
        viewModel.checkApiKey()
    }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { error ->
            snackbarHostState.showSnackbar(error)
            viewModel.clearErrorMessage()
        }
    }

    val tabTitles = listOf("openED", "Exam Prep", "Code Prep", "Study Plan")
    val activeTab = if (selectedTab in tabTitles.indices) selectedTab else 0

    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            val icon = when (activeTab) {
                1 -> Icons.AutoMirrored.Filled.Assignment
                2 -> Icons.Default.Code
                3 -> Icons.Default.CalendarMonth
                else -> Icons.Default.AutoAwesome
            }
            AppTopBar(
                title = tabTitles[activeTab],
                leadingContent = {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(AppTheme.sizes.iconMd)
                    )
                },
                actions = {
                    AppIconButton(
                        icon = Icons.Default.Settings,
                        contentDescription = "Settings",
                        onClick = onNavigateToSettings
                    )
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = colors.surface) {
                NavigationBarItem(
                    selected = activeTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.School, contentDescription = "Courses") },
                    label = { Text("Courses", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                NavigationBarItem(
                    selected = activeTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.AutoMirrored.Filled.Assignment, contentDescription = "Exam Prep") },
                    label = { Text("Exam Prep", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                NavigationBarItem(
                    selected = activeTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Code, contentDescription = "Code Prep") },
                    label = { Text("Code Prep", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                NavigationBarItem(
                    selected = activeTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.CalendarMonth, contentDescription = "Study Plan") },
                    label = { Text("Study Plan", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        },
        floatingActionButton = {
            if (activeTab == 0 && uiState.studyPaths.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = onNavigateToWizard,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("New Course") },
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                    elevation = FloatingActionButtonDefaults.elevation(2.dp)
                )
            }
        }
    ) { innerPadding ->
        Crossfade(
            targetState = activeTab,
            animationSpec = tween(if (reducedMotion) 0 else 160),
            label = "HomeTabTransition",
            modifier = Modifier
                .padding(innerPadding)
                .imePadding()
        ) { tabIndex ->
            when (tabIndex) {
                0 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = spacing.screenHorizontal),
                        verticalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        AnimatedVisibility(visible = !uiState.hasApiKey) {
                            StatusBanner(
                                title = "${uiState.activeProviderName} API Key Required",
                                message = "Configure your API key in Settings to generate courses and quizzes.",
                                severity = StatusSeverity.ERROR,
                                icon = Icons.Default.Key,
                                onClick = onNavigateToSettings,
                                actionLabel = "Settings",
                                onAction = onNavigateToSettings
                            )
                        }

                        AppTextField(
                            value = uiState.searchQuery,
                            onValueChange = { viewModel.onSearchQueryChanged(it) },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = "Search chapters, notes & Q&A...",
                            leadingIcon = Icons.Default.Search,
                            showClearButton = true
                        )

                        if (uiState.searchQuery.isNotBlank()) {
                            SearchResultsList(
                                results = uiState.searchResults,
                                isSearching = uiState.isSearching,
                                onResultClick = { item ->
                                    onNavigateToWorkspace(item.pathId, item.chapterId)
                                }
                            )
                        } else {
                            HomeExamCountdownBanner(
                                activePlan = uiState.activeExamPlan,
                                daysRemaining = uiState.examCountdownDays,
                                todayTasks = uiState.todayPlanTasks,
                                overdueCount = uiState.overduePlanTasksCount,
                                onToggleTask = viewModel::toggleTodayPlanTask,
                                onOpenStudyPlan = { selectedTab = 3 }
                            )

                            DailyMistakeReviewBanner(
                                dueCount = uiState.dueMistakeCards.size,
                                totalCount = uiState.mistakeReviewCards.size,
                                onStartReview = { showMistakeReview = true }
                            )

                            if (uiState.isLoading && uiState.studyPaths.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = colors.primary)
                                }
                            } else if (uiState.studyPaths.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    EmptyState(
                                        icon = Icons.Default.Book,
                                        title = "No courses yet",
                                        description = "Pick any topic to generate a structured self-study course.",
                                        actionLabel = "Create Course",
                                        actionIcon = Icons.Default.AutoAwesome,
                                        onAction = onNavigateToWizard
                                    )
                                }
                            } else {
                                CourseLibraryList(
                                    studyPaths = uiState.studyPaths,
                                    onCourseClick = { path ->
                                        onNavigateToWorkspace(path.studyPath.id, null)
                                    },
                                    onDeleteCourse = { pathId ->
                                        viewModel.deleteStudyPath(pathId)
                                    },
                                    onMockTestsClick = { pathId ->
                                        onNavigateToMockTests(pathId)
                                    }
                                )
                            }
                        }
                    }
                }
                1 -> {
                    MockTestListScreen(
                        pathId = "",
                        isTab = true,
                        onTakeTest = onTakeMockTest,
                        onViewResult = onViewMockTestResult
                    )
                }
                2 -> {
                    CodePrepHubScreen(
                        isTab = true,
                        onStartOrResumeSession = onStartCodePrepSession,
                        onViewResults = onViewCodePrepResult
                    )
                }
                3 -> {
                    ExamPlanScreen(
                        isTab = true,
                        onOpenWorkspace = onNavigateToWorkspace,
                        onOpenMockTests = onNavigateToMockTests
                    )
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
}

@Composable
private fun CourseLibraryList(
    studyPaths: List<StudyPathSummary>,
    onCourseClick: (StudyPathSummary) -> Unit,
    onDeleteCourse: (String) -> Unit,
    onMockTestsClick: (String) -> Unit = {}
) {
    val spacing = AppTheme.spacing
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        contentPadding = PaddingValues(bottom = 84.dp)
    ) {
        item {
            SectionHeader(
                title = "Courses",
                count = studyPaths.size
            )
        }

        items(studyPaths, key = { it.studyPath.id }) { pathSummary ->
            StudyPathCard(
                pathSummary = pathSummary,
                onClick = { onCourseClick(pathSummary) },
                onDelete = { onDeleteCourse(pathSummary.studyPath.id) },
                onMockTestsClick = { onMockTestsClick(pathSummary.studyPath.id) }
            )
        }
    }
}

@Composable
private fun StudyPathCard(
    pathSummary: StudyPathSummary,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onMockTestsClick: () -> Unit = {}
) {
    val path = pathSummary.studyPath
    var showMenu by remember { mutableStateOf(false) }
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    val formattedDate = remember(path.updatedAt) {
        SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(path.updatedAt))
    }

    AppCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                AppBadge(
                    text = path.topic.uppercase(),
                    color = colors.primary,
                    containerColor = colors.primarySoft.copy(alpha = 0.7f)
                )
                AppBadge(
                    text = path.userLevel,
                    color = colors.textMuted,
                    containerColor = colors.surfaceSubtle
                )
            }

            Box {
                AppIconButton(
                    icon = Icons.Default.MoreVert,
                    contentDescription = "Course options",
                    onClick = { showMenu = true }
                )

                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Exam Prep & Mock Tests") },
                        leadingIcon = {
                            Icon(
                                Icons.AutoMirrored.Filled.Assignment,
                                contentDescription = null,
                                tint = colors.primary
                            )
                        },
                        onClick = {
                            showMenu = false
                            onMockTestsClick()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete Course") },
                        leadingIcon = {
                            Icon(Icons.Default.Delete, contentDescription = null, tint = colors.danger)
                        },
                        onClick = {
                            showMenu = false
                            onDelete()
                        }
                    )
                }
            }
        }

        Text(
            text = path.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(spacing.xs))

        val progress = pathSummary.calculatedProgress
        val completed = pathSummary.completedChapters
        val total = pathSummary.totalChapters

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$completed/$total chapters",
                style = MaterialTheme.typography.labelMedium,
                color = colors.textMuted
            )
            Text(
                text = "${(progress * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = colors.primary
            )
        }

        Spacer(modifier = Modifier.height(spacing.xxs))

        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = colors.primary,
            trackColor = colors.surfaceSubtle
        )

        Spacer(modifier = Modifier.height(spacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${pathSummary.totalModules} modules • $formattedDate",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            AppButton(
                text = "Exam Prep",
                onClick = onMockTestsClick,
                leadingIcon = Icons.AutoMirrored.Filled.Assignment,
                variant = AppButtonVariant.TONAL,
                compactHeight = true
            )
        }
    }
}

@Composable
private fun SearchResultsList(
    results: List<SearchResultItem>,
    isSearching: Boolean,
    onResultClick: (SearchResultItem) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    if (isSearching) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(spacing.xl),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(modifier = Modifier.size(28.dp), color = colors.primary)
        }
    } else if (results.isEmpty()) {
        EmptyState(
            icon = Icons.Default.Search,
            title = "No matches found",
            description = "Try a different keyword across chapters, notes, or Q&A."
        )
    } else {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
            contentPadding = PaddingValues(bottom = 84.dp)
        ) {
            item {
                SectionHeader(title = "Matches", count = results.size)
            }

            items(results, key = { "${it.type}_${it.id}" }) { item ->
                SearchResultCard(item = item, onClick = { onResultClick(item) })
            }
        }
    }
}

@Composable
private fun SearchResultCard(
    item: SearchResultItem,
    onClick: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val badgeLabel = when (item.type) {
        SearchResultType.CHAPTER -> "CHAPTER"
        SearchResultType.REVISION_NOTE -> "EDIT HISTORY"
        SearchResultType.QA_THREAD -> "Q&A"
    }
    val badgeColor = when (item.type) {
        SearchResultType.CHAPTER -> colors.primary
        SearchResultType.REVISION_NOTE -> colors.secondary
        SearchResultType.QA_THREAD -> colors.secondary
    }

    AppCard(
        onClick = onClick,
        subtle = true,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            AppBadge(text = badgeLabel, color = badgeColor)
            Text(
                text = item.pathTitle,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(spacing.xs))

        Text(
            text = item.chapterTitle,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )

        Spacer(modifier = Modifier.height(spacing.xxs))

        Text(
            text = item.snippet,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}
