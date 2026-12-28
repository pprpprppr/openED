package org.opened.app.ui.mocktest

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.opened.app.core.ai.GenerationProgress
import org.opened.app.core.ai.MockTestBatchPlanner
import org.opened.app.core.ai.provider.AiCostAggregator
import org.opened.app.core.ai.provider.TestCostBreakdown
import org.opened.app.core.database.entity.ExamCategory
import org.opened.app.core.database.entity.MockTestEntity
import org.opened.app.core.database.entity.MockTestStatus
import org.opened.app.core.database.model.ExamPatternCatalog
import org.opened.app.core.database.model.ExamPatternConfig
import org.opened.app.core.database.model.StudyPathSummary
import org.opened.app.core.database.model.findMatchingPath
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppIconButton
import org.opened.app.ui.designsystem.AppTextField
import org.opened.app.ui.designsystem.AppTopBar
import org.opened.app.ui.designsystem.EmptyState
import org.opened.app.ui.designsystem.SectionHeader
import org.opened.app.ui.designsystem.SelectionChipOption
import org.opened.app.ui.designsystem.SelectionChips
import org.opened.app.ui.designsystem.StatusBanner
import org.opened.app.ui.designsystem.StatusSeverity
import org.opened.app.ui.platform.openEdViewModel
import org.opened.app.ui.platform.rememberPlatformFileExporter
import org.opened.app.ui.theme.AppTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class TopicTestGroup(
    val topicName: String,
    val pathId: String?,
    val tests: List<MockTestEntity>
)

@Composable
fun MockTestListScreen(
    pathId: String = "",
    onNavigateBack: () -> Unit = {},
    onTakeTest: (String) -> Unit,
    onViewResult: (String) -> Unit,
    isTab: Boolean = false,
    viewModel: MockTestListViewModel = openEdViewModel()
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val generationProgress by viewModel.generationProgress.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val launchFileExport = rememberPlatformFileExporter { message ->
        coroutineScope.launch { snackbarHostState.showSnackbar(message) }
    }

    LaunchedEffect(pathId) {
        viewModel.loadMockTests(pathId)
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.cancelGeneration() }
    }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearError()
        }
    }

    val completedTests = remember(uiState.allMockTests) {
        uiState.allMockTests.filter { it.status == MockTestStatus.COMPLETED }
    }
    val avgScore = remember(completedTests) {
        if (completedTests.isNotEmpty()) completedTests.map { it.score }.average().toInt() else 0
    }

    val expandedTopics = remember { mutableStateMapOf<String, Boolean>() }
    val groupedMockTests = remember(uiState.mockTests, uiState.groupingPaths) {
        val groups = mutableListOf<TopicTestGroup>()
        val map = linkedMapOf<String, MutableList<MockTestEntity>>()
        val pathIdMap = mutableMapOf<String, String>()
        for (test in uiState.mockTests) {
            val matchedCourse = uiState.groupingPaths.find { it.studyPath.id == test.pathId }
            val topicKey = matchedCourse?.studyPath?.topic?.ifBlank { null }
                ?: matchedCourse?.studyPath?.title?.ifBlank { null }
                ?: test.targetExamName.ifBlank { null }
                ?: "General Practice"
            map.getOrPut(topicKey) { mutableListOf() }.add(test)
            if (matchedCourse != null) {
                pathIdMap[topicKey] = matchedCourse.studyPath.id
            } else if (test.pathId.isNotBlank()) {
                pathIdMap[topicKey] = test.pathId
            }
        }
        for ((topic, tests) in map) {
            groups.add(TopicTestGroup(topicName = topic, pathId = pathIdMap[topic], tests = tests))
        }
        groups
    }

    val categoryOptions = remember(uiState.allMockTests) {
        val total = uiState.allMockTests.size
        val allLabel = if (total > 0) "All ($total)" else "All"
        listOf(SelectionChipOption<ExamCategory?>(null, allLabel)) +
            ExamCategory.entries.map { cat ->
                val count = uiState.allMockTests.count { it.examCategory == cat }
                val base = cat.displayName.split(" ")[0]
                SelectionChipOption<ExamCategory?>(cat, if (count > 0) "$base ($count)" else base)
            }
    }

    val courseOptions = remember(uiState.groupingPaths) {
        listOf(SelectionChipOption<String?>(null, "All Courses")) +
            uiState.groupingPaths.map { SelectionChipOption<String?>(it.studyPath.id, it.studyPath.topic.ifBlank { it.studyPath.title }) }
    }

    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (!isTab) {
                AppTopBar(
                    title = "Exam Prep",
                    subtitle = uiState.course?.studyPath?.title,
                    onNavigateBack = onNavigateBack,
                    actions = {
                        if (uiState.allMockTests.isNotEmpty()) {
                            AppIconButton(
                                icon = Icons.Default.Add,
                                contentDescription = "Create Mock Exam",
                                onClick = { viewModel.openCreateDialog() }
                            )
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isTab) PaddingValues(0.dp) else innerPadding)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = spacing.screenHorizontal),
                contentPadding = PaddingValues(top = spacing.sm, bottom = 76.dp),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                if (uiState.allMockTests.isNotEmpty()) {
                    item(key = "exam_compact_header") {
                        CompactExamSummaryStrip(
                            totalTests = uiState.allMockTests.size,
                            completedTests = completedTests.size,
                            avgScore = avgScore,
                            showCreateAction = isTab,
                            onCreateClick = { viewModel.openCreateDialog() }
                        )
                    }
                }

                if (uiState.scoreTrend.isNotEmpty() || uiState.topicTrends.isNotEmpty()) {
                    item(key = "exam_analytics") {
                        ExamHubAnalyticsSection(
                            scoreTrend = uiState.scoreTrend,
                            topicTrends = uiState.topicTrends,
                            totalFastGuesses = uiState.totalFastGuesses,
                            avgSecondsPerQuestion = uiState.avgSecondsPerQuestion
                        )
                    }
                }

                if (uiState.allMockTests.isNotEmpty()) {
                    item(key = "category_filters") {
                        SelectionChips(
                            options = categoryOptions,
                            isSelected = { it == uiState.selectedCategory },
                            onSelect = viewModel::filterByCategory,
                            scrollable = true
                        )
                    }

                    if (uiState.groupingPaths.size > 1 && pathId.isBlank()) {
                        item(key = "course_filters") {
                            SelectionChips(
                                options = courseOptions,
                                isSelected = { it == uiState.selectedCourseFilter },
                                onSelect = viewModel::filterByCourse,
                                scrollable = true
                            )
                        }
                    }

                    item(key = "tests_header") {
                        SectionHeader(
                            title = "Mock Exams",
                            count = uiState.mockTests.size
                        )
                    }
                }

                if (uiState.mockTests.isEmpty() && !uiState.isLoading) {
                    item(key = "empty_mock_tests") {
                        EmptyState(
                            icon = Icons.AutoMirrored.Filled.Assignment,
                            title = if (uiState.allMockTests.isEmpty()) "No Mock Exams Yet" else "No Matching Exams",
                            description = if (uiState.allMockTests.isEmpty()) {
                                "Generate timed practice exams with 1 to ${MockTestBatchPlanner.MAX_QUESTIONS_PER_TEST} questions tailored to any course or standard."
                            } else {
                                "Adjust your category or course filter, or create a new mock exam."
                            },
                            actionLabel = "New Mock Exam",
                            actionIcon = Icons.Default.Add,
                            onAction = { viewModel.openCreateDialog() }
                        )
                    }
                } else {
                    groupedMockTests.forEach { group ->
                        val groupCompleted = group.tests.count { it.status == MockTestStatus.COMPLETED }
                        val groupAvg = if (groupCompleted > 0) {
                            group.tests.filter { it.status == MockTestStatus.COMPLETED }.map { it.score }.average().toInt()
                        } else 0
                        val isExpanded = expandedTopics[group.topicName] == true

                        item(key = "header_${group.topicName}") {
                            TopicSectionHeaderCard(
                                topicName = group.topicName,
                                totalTests = group.tests.size,
                                completedTests = groupCompleted,
                                avgScore = groupAvg,
                                isExpanded = isExpanded,
                                onToggleExpand = { expandedTopics[group.topicName] = !isExpanded },
                                onNewTestClick = { viewModel.openCreateDialog(preselectedCourseId = group.pathId) }
                            )
                        }

                        if (isExpanded) {
                            items(group.tests, key = { it.id }) { test ->
                                val matchedCourse = uiState.groupingPaths.find { it.studyPath.id == test.pathId }
                                val savedCount = uiState.savedQuestionCounts[test.id] ?: test.totalQuestions
                                MockTestCard(
                                    test = test,
                                    savedCount = savedCount,
                                    courseName = matchedCourse?.studyPath?.topic,
                                    testCost = uiState.testCosts[test.id],
                                    onTakeTest = { onTakeTest(test.id) },
                                    onViewResult = { onViewResult(test.id) },
                                    onResumeGeneration = { viewModel.resumeMockTest(test.id) },
                                    onViewPrompt = { viewModel.viewMockTestPrompt(test) },
                                    onRegenerate = { viewModel.regenerateMockTestQuestions(test.id) },
                                    onExportPdf = { viewModel.prepareExport(test.id, MockTestExportFormat.PDF, launchFileExport) },
                                    onExportHtml = { viewModel.prepareExport(test.id, MockTestExportFormat.HTML, launchFileExport) },
                                    onDelete = { viewModel.deleteMockTest(test.id) }
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.showCreateDialog) {
                val preselectedId = uiState.preselectedCourseId ?: uiState.pathId.ifBlank { uiState.selectedCourseFilter }
                val initialTopicHint = if (!preselectedId.isNullOrBlank() && uiState.enrolledCourses.none { it.studyPath.id == preselectedId }) {
                    uiState.groupingPaths.find { it.studyPath.id == preselectedId }?.studyPath?.topic
                } else null
                CreateMockTestDialog(
                    enrolledCourses = uiState.enrolledCourses,
                    initialCourseId = preselectedId,
                    initialTopicHint = initialTopicHint,
                    maxOutputTokens = uiState.maxOutputTokens,
                    isGeneratingPrompt = uiState.isGeneratingPrompt,
                    generatedCustomPrompt = uiState.generatedCustomPrompt,
                    promptGenerationError = uiState.promptGenerationError,
                    onGeneratePrompt = viewModel::generateCustomPrompt,
                    onClearGeneratedPrompt = viewModel::clearGeneratedPrompt,
                    onDismiss = viewModel::dismissCreateDialog,
                    onConfirm = { category, targetExam, count, timeLimit, customTitle, selectedCourseId, customCourse, customPrompt, examPattern ->
                        viewModel.createMockTest(
                            examCategory = category,
                            targetExamName = targetExam,
                            questionCount = count,
                            timeLimitMinutes = timeLimit,
                            customTitle = customTitle,
                            targetPathId = selectedCourseId,
                            customCourseName = customCourse,
                            customPrompt = customPrompt,
                            examPattern = examPattern
                        )
                    }
                )
            }

            if (uiState.isGenerating) {
                GenerationProgressDialog(
                    progressText = uiState.generationProgressText,
                    currentBatch = uiState.currentBatch,
                    totalBatches = uiState.totalBatches,
                    generationProgress = generationProgress,
                    onCancel = viewModel::cancelGeneration
                )
            }

            uiState.viewingPromptTest?.let { promptTest ->
                MockTestPromptDialog(
                    test = promptTest,
                    prompts = uiState.viewingPrompts,
                    coursePromptFallback = uiState.viewingCoursePromptFallback,
                    isLoading = uiState.isLoadingPrompt,
                    onDismiss = viewModel::dismissPromptDialog
                )
            }
        }
    }
}

@Composable
private fun CompactExamSummaryStrip(
    totalTests: Int,
    completedTests: Int,
    avgScore: Int,
    showCreateAction: Boolean,
    onCreateClick: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val summaryText = buildString {
        append("$totalTests ${if (totalTests == 1) "exam" else "exams"}")
        if (completedTests > 0) {
            append(" • $completedTests done • Avg $avgScore%")
        }
    }

    AppCard(
        subtle = true,
        contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.xs),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Exam Prep",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (showCreateAction) {
                AppButton(
                    text = "New Exam",
                    onClick = onCreateClick,
                    variant = AppButtonVariant.PRIMARY,
                    leadingIcon = Icons.Default.Add,
                    compactHeight = true
                )
            }
        }
    }
}

@Composable
private fun TopicSectionHeaderCard(
    topicName: String,
    totalTests: Int,
    completedTests: Int,
    avgScore: Int,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onNewTestClick: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    AppCard(
        onClick = onToggleExpand,
        subtle = true,
        contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.xs),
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
                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (isExpanded) "Collapse $topicName" else "Expand $topicName",
                    tint = colors.primary,
                    modifier = Modifier.size(AppTheme.sizes.iconMd)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = topicName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildString {
                        append("$totalTests ${if (totalTests == 1) "test" else "tests"}")
                        if (completedTests > 0) append(" • $completedTests done • $avgScore% avg")
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            AppButton(
                text = "New",
                onClick = onNewTestClick,
                variant = AppButtonVariant.TONAL,
                leadingIcon = Icons.Default.Add,
                compactHeight = true
            )
        }
    }
}

@Composable
private fun MockTestCard(
    test: MockTestEntity,
    savedCount: Int = test.totalQuestions,
    courseName: String? = null,
    testCost: TestCostBreakdown? = null,
    onTakeTest: () -> Unit,
    onViewResult: () -> Unit,
    onResumeGeneration: () -> Unit = {},
    onViewPrompt: () -> Unit = {},
    onRegenerate: () -> Unit,
    onExportPdf: () -> Unit = {},
    onExportHtml: () -> Unit = {},
    onDelete: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var showMenu by remember { mutableStateOf(false) }
    val formattedDate = remember(test.createdAt) {
        SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(test.createdAt))
    }

    val statusColor = when (test.status) {
        MockTestStatus.COMPLETED -> if (test.score >= 70) colors.success else colors.warning
        MockTestStatus.IN_PROGRESS -> colors.warning
        MockTestStatus.GENERATING, MockTestStatus.PARTIAL -> colors.info
        MockTestStatus.NOT_STARTED -> colors.textMuted
    }
    val statusLabel = when (test.status) {
        MockTestStatus.COMPLETED -> "${test.score}% (${test.totalCorrect}/${test.totalQuestions})"
        MockTestStatus.IN_PROGRESS -> {
            val remainingSec = ((test.timeLimitMinutes.coerceAtLeast(1)) * 60 - test.timeSpentSeconds).coerceAtLeast(0)
            val timeLeftPart = if (test.timeSpentSeconds > 0) " • ${formatExamClock(remainingSec)} left" else ""
            "${test.totalAnswered}/${test.totalQuestions} answered$timeLeftPart"
        }
        MockTestStatus.GENERATING -> "Generating $savedCount/${test.totalQuestions}"
        MockTestStatus.PARTIAL -> "Partial $savedCount/${test.totalQuestions}"
        MockTestStatus.NOT_STARTED -> if (test.totalQuestions == 0) "Needs setup" else "Ready"
    }

    AppCard(modifier = Modifier.fillMaxWidth()) {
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
                AppBadge(text = test.examCategory.displayName.split(" ")[0])
                AppBadge(text = statusLabel, color = statusColor)
                val decodedPattern = remember(test.examPatternJson) {
                    ExamPatternCatalog.decodePattern(test.examPatternJson)
                }
                if (decodedPattern != null && (decodedPattern.hasNegativeMarking() || kotlin.math.abs(decodedPattern.defaultPositiveMarks - 1.0f) >= 0.005f)) {
                    val negPart = if (decodedPattern.defaultNegativeMarks > 0f) {
                        "-${formatExamMarksShort(decodedPattern.defaultNegativeMarks)}"
                    } else "-0"
                    AppBadge(
                        text = "+${formatExamMarksShort(decodedPattern.defaultPositiveMarks)}/$negPart",
                        color = colors.secondary
                    )
                }
            }

            Box {
                AppIconButton(
                    icon = Icons.Default.MoreVert,
                    contentDescription = "Exam options",
                    onClick = { showMenu = true },
                    tint = colors.textMuted
                )
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    if (savedCount > 0) {
                        DropdownMenuItem(
                            text = { Text("Export PDF Paper") },
                            leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = colors.primary) },
                            onClick = { showMenu = false; onExportPdf() }
                        )
                        DropdownMenuItem(
                            text = { Text("Export Interactive HTML") },
                            leadingIcon = { Icon(Icons.Default.OpenInBrowser, contentDescription = null, tint = colors.secondary) },
                            onClick = { showMenu = false; onExportHtml() }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("View Prompt") },
                        leadingIcon = { Icon(Icons.Default.EditNote, contentDescription = null, tint = colors.secondary) },
                        onClick = { showMenu = false; onViewPrompt() }
                    )
                    DropdownMenuItem(
                        text = { Text("Regenerate Questions") },
                        leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null, tint = colors.primary) },
                        onClick = { showMenu = false; onRegenerate() }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete Exam") },
                        leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = colors.danger) },
                        onClick = { showMenu = false; onDelete() }
                    )
                }
            }
        }

        Text(
            text = test.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(spacing.xxs))

        val costSuffix = if (testCost != null && testCost.totalTokens > 0L) {
            " • ${AiCostAggregator.formatTokens(testCost.totalTokens)} tok (${AiCostAggregator.formatUsd(testCost.estimatedCostUsd)})"
        } else ""
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.Assignment, contentDescription = null, modifier = Modifier.size(13.dp), tint = colors.textMuted)
                Spacer(modifier = Modifier.width(3.dp))
                Text("${test.totalQuestions} Qs", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(13.dp), tint = colors.textMuted)
                Spacer(modifier = Modifier.width(3.dp))
                Text("${test.timeLimitMinutes}m", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
            }
            Text(
                text = (if (!courseName.isNullOrBlank()) "$courseName • " else "") + formattedDate + costSuffix,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(spacing.sm))

        if (savedCount > 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                AppButton(
                    text = "PDF Paper",
                    onClick = onExportPdf,
                    variant = AppButtonVariant.OUTLINED,
                    leadingIcon = Icons.Default.PictureAsPdf,
                    compactHeight = true,
                    modifier = Modifier.weight(1f)
                )
                AppButton(
                    text = "HTML Exam",
                    onClick = onExportHtml,
                    variant = AppButtonVariant.OUTLINED,
                    leadingIcon = Icons.Default.OpenInBrowser,
                    compactHeight = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(spacing.xs))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            when (test.status) {
                MockTestStatus.COMPLETED -> {
                    AppButton(
                        text = "Retake",
                        onClick = onTakeTest,
                        variant = AppButtonVariant.OUTLINED,
                        leadingIcon = Icons.Default.Refresh,
                        compactHeight = true,
                        modifier = Modifier.weight(1f)
                    )
                    AppButton(
                        text = "Solutions",
                        onClick = onViewResult,
                        variant = AppButtonVariant.PRIMARY,
                        compactHeight = true,
                        modifier = Modifier.weight(1.3f)
                    )
                }
                MockTestStatus.GENERATING, MockTestStatus.PARTIAL -> {
                    AppButton(
                        text = "Resume Generation",
                        onClick = onResumeGeneration,
                        variant = AppButtonVariant.PRIMARY,
                        leadingIcon = Icons.Default.AutoAwesome,
                        compactHeight = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                else -> {
                    AppButton(
                        text = when {
                            test.totalQuestions == 0 -> "Setup Exam"
                            test.status == MockTestStatus.IN_PROGRESS -> "Resume Exam"
                            else -> "Start Exam"
                        },
                        onClick = onTakeTest,
                        variant = AppButtonVariant.PRIMARY,
                        leadingIcon = if (test.totalQuestions == 0) Icons.Default.AutoAwesome else Icons.Default.PlayArrow,
                        compactHeight = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
fun CreateMockTestDialog(
    enrolledCourses: List<StudyPathSummary> = emptyList(),
    initialCourseId: String? = null,
    initialTopicHint: String? = null,
    maxOutputTokens: Int = MockTestBatchPlanner.DEFAULT_MAX_OUTPUT_TOKENS,
    isGeneratingPrompt: Boolean = false,
    generatedCustomPrompt: String? = null,
    promptGenerationError: String? = null,
    onGeneratePrompt: (topic: String, category: ExamCategory, targetExam: String, userNotes: String) -> Unit = { _, _, _, _ -> },
    onClearGeneratedPrompt: () -> Unit = {},
    onDismiss: () -> Unit,
    onConfirm: (
        category: ExamCategory,
        targetExam: String,
        questionCount: Int,
        timeLimit: Int,
        customTitle: String,
        selectedCourseId: String?,
        customCourseName: String,
        customPrompt: String,
        examPattern: ExamPatternConfig?
    ) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val initialCourse = remember(initialCourseId, enrolledCourses) {
        if (!initialCourseId.isNullOrBlank()) {
            enrolledCourses.find { it.studyPath.id == initialCourseId }
        } else {
            enrolledCourses.firstOrNull()
        }
    }

    var targetCourseText by remember {
        mutableStateOf(
            if (initialTopicHint != null && initialCourse == null) initialTopicHint
            else initialCourse?.studyPath?.topic.orEmpty()
        )
    }
    var selectedCourseId by remember {
        mutableStateOf(
            if (initialTopicHint != null && initialCourse == null) ""
            else initialCourse?.studyPath?.id.orEmpty()
        )
    }
    var selectedCategory by remember { mutableStateOf(ExamCategory.ENTRANCE) }
    var targetExamName by remember { mutableStateOf("") }
    var customTitle by remember { mutableStateOf("") }
    var customPrompt by remember { mutableStateOf("") }
    var questionCount by remember { mutableIntStateOf(10) }
    var isCustomQuestionCount by remember { mutableStateOf(false) }
    var customQuestionCountInput by remember { mutableStateOf("") }
    var timeLimitMinutes by remember { mutableIntStateOf(20) }
    var patternDraft by remember { mutableStateOf(MockTestPatternDraft()) }
    var showPatternSection by remember { mutableStateOf(false) }

    LaunchedEffect(generatedCustomPrompt) {
        if (!generatedCustomPrompt.isNullOrBlank()) {
            customPrompt = generatedCustomPrompt
            onClearGeneratedPrompt()
        }
    }

    val quickExamRecommendations = remember(selectedCategory) {
        when (selectedCategory) {
            ExamCategory.ENTRANCE -> listOf("JEE Advanced", "NEET-UG", "GRE", "GATE CSE", "CAT", "MCAT")
            ExamCategory.COMPETITIVE -> listOf("UPSC Prelims Paper 1", "IBPS PO", "SSC CGL", "State PSC", "CDS")
            ExamCategory.CERTIFICATION -> listOf("AWS SAA-C03", "Google Cloud PCA", "Azure AZ-104", "CISSP", "CKA", "CompTIA Security+")
            ExamCategory.UNIVERSITY -> listOf("University Midterm", "Semester Final", "AP Exam", "College Honors")
            ExamCategory.GENERAL -> listOf("Full Course Assessment", "Topic Mastery Challenge")
        }
    }

    fun updateQuestionCount(count: Int) {
        questionCount = count
        timeLimitMinutes = (count * selectedCategory.defaultTimePerQuestionMinutes).toInt().coerceAtLeast(10)
    }

    val isFormValid = targetCourseText.isNotBlank() && questionCount > 0
    val categoryOptions = remember {
        ExamCategory.entries.map { SelectionChipOption(it, it.displayName.split(" ")[0]) }
    }
    val courseOptions = remember(enrolledCourses) {
        enrolledCourses.map { SelectionChipOption(it, it.studyPath.topic) }
    }
    val examPresetOptions = remember(quickExamRecommendations) {
        quickExamRecommendations.map { SelectionChipOption(it, it) }
    }
    val countPresetOptions = remember {
        listOf(5, 10, 15, 20, 30, 50, 100, 200).map { SelectionChipOption(it, "$it Qs") } +
            SelectionChipOption(-1, "Custom", Icons.Default.Tune)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = colors.surface,
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 720.dp)
                .systemBarsPadding()
                .padding(vertical = spacing.md)
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(spacing.lg)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "New Mock Exam",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    AppIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = "Close",
                        onClick = onDismiss,
                        tint = colors.textMuted
                    )
                }

                AppTextField(
                    value = targetCourseText,
                    onValueChange = { input ->
                        targetCourseText = input
                        selectedCourseId = findMatchingPath(input, enrolledCourses)?.studyPath?.id.orEmpty()
                    },
                    label = "Target Course or Subject",
                    placeholder = "e.g. Quantum Computing, AWS Architecture",
                    leadingIcon = Icons.Default.School,
                    modifier = Modifier.fillMaxWidth()
                )

                if (courseOptions.isNotEmpty()) {
                    SelectionChips(
                        options = courseOptions,
                        isSelected = {
                            selectedCourseId == it.studyPath.id || targetCourseText.equals(it.studyPath.topic, ignoreCase = true)
                        },
                        onSelect = { course ->
                            selectedCourseId = course.studyPath.id
                            targetCourseText = course.studyPath.topic
                        },
                        scrollable = true
                    )
                }

                SectionHeader(title = "Exam Category")
                SelectionChips(
                    options = categoryOptions,
                    isSelected = { it == selectedCategory },
                    onSelect = { category ->
                        selectedCategory = category
                        targetExamName = ""
                        if (patternDraft.selectedPresetId != null) {
                            patternDraft = MockTestPatternDraft()
                        }
                        timeLimitMinutes = (questionCount * category.defaultTimePerQuestionMinutes).toInt().coerceAtLeast(10)
                    },
                    scrollable = true
                )

                AppTextField(
                    value = targetExamName,
                    onValueChange = { input ->
                        targetExamName = input
                        val matched = ExamPatternCatalog.findPreset(input, selectedCategory)
                        if (matched != null) patternDraft = draftFromExamPatternPreset(matched)
                    },
                    label = "Exam Standard (Optional)",
                    placeholder = "e.g. JEE Advanced, AWS SAA-C03, UPSC",
                    modifier = Modifier.fillMaxWidth()
                )

                SelectionChips(
                    options = examPresetOptions,
                    isSelected = { it == targetExamName },
                    onSelect = { rec ->
                        targetExamName = rec
                        val matched = ExamPatternCatalog.findPreset(rec, selectedCategory)
                        patternDraft = draftFromExamPatternPreset(matched)
                    },
                    scrollable = true
                )

                // Collapsible Exam Pattern & Marking
                AppCard(
                    onClick = { showPatternSection = !showPatternSection },
                    subtle = true,
                    contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.xs),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Marking & Sections",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            val patternSummary = remember(
                                patternDraft,
                                selectedCategory,
                                targetExamName,
                                questionCount,
                                timeLimitMinutes
                            ) {
                                formatPatternDraftSummary(
                                    draft = patternDraft,
                                    category = selectedCategory,
                                    targetExamName = targetExamName.trim(),
                                    questionCount = questionCount,
                                    timeLimitMinutes = timeLimitMinutes
                                )
                            }
                            Text(
                                text = patternSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                        }
                        Icon(
                            imageVector = if (showPatternSection) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (showPatternSection) "Hide pattern options" else "Show pattern options",
                            tint = colors.textMuted
                        )
                    }
                }
                AnimatedVisibility(visible = showPatternSection) {
                    ExamPatternSelectorCard(
                        selectedCategory = selectedCategory,
                        targetExamName = targetExamName,
                        questionCount = questionCount,
                        timeLimitMinutes = timeLimitMinutes,
                        draft = patternDraft,
                        onDraftChange = { patternDraft = it },
                        onPresetApplied = { preset ->
                            if (preset != null) {
                                targetExamName = preset.examName
                                selectedCategory = preset.examCategory
                            }
                        }
                    )
                }

                val batchPlan = remember(questionCount, maxOutputTokens) {
                    MockTestBatchPlanner.planBatches(questionCount, maxOutputTokens)
                }

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val wide = maxWidth >= 520.dp
                    if (wide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.md),
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1.3f), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                SectionHeader(title = "Questions (1-${MockTestBatchPlanner.MAX_QUESTIONS_PER_TEST})")
                                SelectionChips(
                                    options = countPresetOptions,
                                    isSelected = { opt ->
                                        if (opt == -1) isCustomQuestionCount else !isCustomQuestionCount && questionCount == opt
                                    },
                                    onSelect = { opt ->
                                        if (opt == -1) {
                                            isCustomQuestionCount = true
                                            if (customQuestionCountInput.isBlank()) customQuestionCountInput = questionCount.toString()
                                        } else {
                                            isCustomQuestionCount = false
                                            updateQuestionCount(opt)
                                        }
                                    }
                                )
                            }
                            Column(modifier = Modifier.weight(0.7f), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                SectionHeader(title = "Time Limit")
                                TimeStepperRow(
                                    timeLimitMinutes = timeLimitMinutes,
                                    onAdjust = { delta -> timeLimitMinutes = (timeLimitMinutes + delta).coerceAtLeast(5) }
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                            SectionHeader(title = "Questions (1-${MockTestBatchPlanner.MAX_QUESTIONS_PER_TEST})")
                            SelectionChips(
                                options = countPresetOptions,
                                isSelected = { opt ->
                                    if (opt == -1) isCustomQuestionCount else !isCustomQuestionCount && questionCount == opt
                                },
                                onSelect = { opt ->
                                    if (opt == -1) {
                                        isCustomQuestionCount = true
                                        if (customQuestionCountInput.isBlank()) customQuestionCountInput = questionCount.toString()
                                    } else {
                                        isCustomQuestionCount = false
                                        updateQuestionCount(opt)
                                    }
                                },
                                scrollable = true
                            )
                            SectionHeader(title = "Time Limit")
                            TimeStepperRow(
                                timeLimitMinutes = timeLimitMinutes,
                                onAdjust = { delta -> timeLimitMinutes = (timeLimitMinutes + delta).coerceAtLeast(5) }
                            )
                        }
                    }
                }

                if (isCustomQuestionCount) {
                    AppTextField(
                        value = customQuestionCountInput,
                        onValueChange = { input ->
                            customQuestionCountInput = input.filter { it.isDigit() }.take(3)
                            customQuestionCountInput.toIntOrNull()?.let { parsed ->
                                if (parsed > 0) updateQuestionCount(parsed.coerceIn(1, MockTestBatchPlanner.MAX_QUESTIONS_PER_TEST))
                            }
                        },
                        label = "Question Count (1-${MockTestBatchPlanner.MAX_QUESTIONS_PER_TEST})",
                        placeholder = "e.g. 50, 100, ${MockTestBatchPlanner.MAX_QUESTIONS_PER_TEST}",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text(
                    text = "~${batchPlan.estimatedCalls} AI call(s) • up to ${batchPlan.maxBatchSize} Qs/batch",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primary
                )

                SectionHeader(
                    title = "Focus Areas (Optional)",
                    action = {
                        AppButton(
                            text = if (isGeneratingPrompt) "Working..." else if (customPrompt.isBlank()) "Suggest" else "Polish",
                            onClick = {
                                onGeneratePrompt(
                                    targetCourseText.trim(),
                                    selectedCategory,
                                    targetExamName.trim(),
                                    customPrompt.trim()
                                )
                            },
                            variant = AppButtonVariant.TONAL,
                            leadingIcon = Icons.Default.AutoAwesome,
                            enabled = !isGeneratingPrompt && targetCourseText.isNotBlank(),
                            loading = isGeneratingPrompt,
                            compactHeight = true
                        )
                    }
                )

                if (promptGenerationError != null) {
                    StatusBanner(message = promptGenerationError, severity = StatusSeverity.ERROR)
                }

                AppTextField(
                    value = customPrompt,
                    onValueChange = { customPrompt = it },
                    placeholder = "Optional topics, edge cases, or question style...",
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                AppTextField(
                    value = customTitle,
                    onValueChange = { customTitle = it },
                    label = "Custom Title (Optional)",
                    placeholder = if (targetExamName.isNotBlank()) "$targetExamName Practice Exam" else "${targetCourseText.ifBlank { "Course" }} Mock Exam",
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider(thickness = 1.dp, color = colors.border)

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
                        text = "Generate Exam",
                        onClick = {
                            val effectivePattern = resolveEffectiveExamPattern(
                                draft = patternDraft,
                                category = selectedCategory,
                                targetExamName = targetExamName.trim(),
                                questionCount = questionCount,
                                timeLimitMinutes = timeLimitMinutes
                            )
                            onConfirm(
                                selectedCategory,
                                targetExamName.trim(),
                                questionCount,
                                timeLimitMinutes,
                                customTitle.trim(),
                                selectedCourseId.ifBlank { null },
                                targetCourseText.trim(),
                                customPrompt.trim(),
                                effectivePattern
                            )
                        },
                        enabled = isFormValid,
                        modifier = Modifier.weight(1.3f)
                    )
                }
            }
        }
    }
}

@Composable
private fun TimeStepperRow(
    timeLimitMinutes: Int,
    onAdjust: (Int) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
    ) {
        AppButton(
            text = "-5",
            onClick = { onAdjust(-5) },
            variant = AppButtonVariant.OUTLINED,
            compactHeight = true
        )
        Text(
            text = "$timeLimitMinutes min",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary
        )
        AppButton(
            text = "+5",
            onClick = { onAdjust(5) },
            variant = AppButtonVariant.OUTLINED,
            compactHeight = true
        )
    }
}

@Composable
fun GenerationProgressDialog(
    progressText: String,
    currentBatch: Int,
    totalBatches: Int,
    generationProgress: GenerationProgress = GenerationProgress(),
    onCancel: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    Dialog(onDismissRequest = onCancel) {
        AppCard(
            contentPadding = PaddingValues(spacing.xl),
            modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(40.dp), strokeWidth = 3.dp)
                Text(
                    text = "Generating Mock Exam",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                if (generationProgress.total > 0) {
                    val countLabel = if (generationProgress.attempt > 1) {
                        "${generationProgress.done}/${generationProgress.total} (Attempt ${generationProgress.attempt})"
                    } else {
                        "${generationProgress.done}/${generationProgress.total}"
                    }
                    Text(
                        text = countLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary
                    )
                    LinearProgressIndicator(
                        progress = { (generationProgress.done.toFloat() / generationProgress.total.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (totalBatches > 1) {
                    LinearProgressIndicator(
                        progress = { (currentBatch.toFloat() / totalBatches.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(
                    text = generationProgress.status.ifBlank { progressText.ifBlank { "Synthesizing exam questions..." } },
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    color = colors.textMuted
                )
                AppButton(
                    text = "Cancel",
                    onClick = onCancel,
                    variant = AppButtonVariant.DESTRUCTIVE,
                    leadingIcon = Icons.Default.Close,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
