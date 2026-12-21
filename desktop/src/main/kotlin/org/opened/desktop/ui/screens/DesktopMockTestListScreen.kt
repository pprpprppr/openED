package org.opened.desktop.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Minimize
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.OutlinedFlag
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.opened.app.core.ai.GenerationProgress
import org.opened.app.core.ai.MockTestBatchPlanner
import org.opened.app.core.ai.provider.AiCostAggregator
import org.opened.app.core.ai.provider.TestCostBreakdown
import org.opened.app.core.analytics.MockTestAnalyticsEngine
import org.opened.app.core.database.entity.ExamCategory
import org.opened.app.core.database.entity.MockTestEntity
import org.opened.app.core.database.entity.MockTestQuestionEntity
import org.opened.app.core.database.entity.MockTestStatus
import org.opened.app.core.database.model.ExamPatternCatalog
import org.opened.app.core.database.model.QuestionPaletteState
import org.opened.app.ui.components.RichMarkdownRenderer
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
import org.opened.app.ui.mocktest.CreateMockTestDialog
import org.opened.app.ui.mocktest.ExamHubAnalyticsSection
import org.opened.app.ui.mocktest.ExamPausedOverlay
import org.opened.app.ui.mocktest.ExamSectionStripBar
import org.opened.app.ui.mocktest.GenerationProgressDialog
import org.opened.app.ui.mocktest.MockTestExportFormat
import org.opened.app.ui.mocktest.MockTestListViewModel
import org.opened.app.ui.mocktest.MockTestResultViewModel
import org.opened.app.ui.mocktest.NtaPaletteLegendRow
import org.opened.app.ui.mocktest.QuestionTimingAndGuessCard
import org.opened.app.ui.mocktest.ReportBadQuestionDialog
import org.opened.app.ui.mocktest.ResultFilter
import org.opened.app.ui.mocktest.ScoreTrendChartCard
import org.opened.app.ui.mocktest.SectionEvaluationBreakdownCard
import org.opened.app.ui.mocktest.TakeMockTestViewModel
import org.opened.app.ui.mocktest.TopicAccuracyOverTimeCard
import org.opened.app.ui.mocktest.TopicMasteryItem
import org.opened.app.ui.mocktest.formatExamMarksShort
import org.opened.app.ui.mocktest.paletteStateVisualStyle
import org.opened.app.ui.platform.PlatformBackHandler
import org.opened.app.ui.platform.openEdViewModel
import org.opened.app.ui.platform.rememberPlatformCopyFeedback
import org.opened.app.ui.platform.rememberPlatformFileExporter
import org.opened.app.ui.theme.AppTheme
import org.opened.app.ui.theme.ExamWidthPreset
import org.opened.desktop.ui.LocalDesktopLayoutController
import org.opened.desktop.ui.components.DesktopTextSizeMenuButton
import org.opened.desktop.ui.components.DesktopTextSizeSection
import org.opened.desktop.ui.components.formatRemainingClock
import org.opened.desktop.ui.components.handleDesktopFontZoomKeyEvent
import org.opened.desktop.ui.components.sanitizeDisplayExamText
import org.opened.desktop.ui.formatTextScalePercent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class DesktopTopicTestGroup(
    val topicName: String,
    val pathId: String?,
    val tests: List<MockTestEntity>
)

@Composable
fun DesktopMockTestListScreen(
    pathId: String = "",
    onNavigateBack: (() -> Unit)? = null,
    onTakeTest: (String) -> Unit,
    onViewResult: (String) -> Unit,
    viewModel: MockTestListViewModel = openEdViewModel()
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val layoutController = LocalDesktopLayoutController.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val generationProgress by viewModel.generationProgress.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val launchFileExport = rememberPlatformFileExporter { message ->
        coroutineScope.launch { snackbarHostState.showSnackbar(message) }
    }
    var testPendingDelete by remember { mutableStateOf<MockTestEntity?>(null) }

    LaunchedEffect(pathId) {
        viewModel.loadMockTests(pathId)
    }

    DisposableEffect(Unit) {
        onDispose {
            if (!layoutController.isWindowHostTransitioning()) {
                viewModel.cancelGeneration()
            }
        }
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
        map.map { (topic, tests) -> DesktopTopicTestGroup(topic, pathIdMap[topic], tests) }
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
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(colors.background)
        ) {
            AppTopBar(
                title = "Exam Prep",
                subtitle = uiState.course?.studyPath?.title ?: if (uiState.allMockTests.isNotEmpty()) {
                    "${uiState.allMockTests.size} exams • ${completedTests.size} completed" +
                        if (completedTests.isNotEmpty()) " • Avg $avgScore%" else ""
                } else null,
                onNavigateBack = onNavigateBack,
                actions = {
                    if (uiState.allMockTests.isNotEmpty()) {
                        AppButton(
                            text = "New Exam",
                            onClick = { viewModel.openCreateDialog() },
                            leadingIcon = Icons.Default.Add,
                            compactHeight = true
                        )
                    }
                }
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = spacing.xl),
                contentPadding = PaddingValues(top = spacing.md, bottom = spacing.xl),
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                if (uiState.scoreTrend.isNotEmpty() || uiState.topicTrends.isNotEmpty()) {
                    item(key = "dt_analytics") {
                        ExamHubAnalyticsSection(
                            scoreTrend = uiState.scoreTrend,
                            topicTrends = uiState.topicTrends,
                            totalFastGuesses = uiState.totalFastGuesses,
                            avgSecondsPerQuestion = uiState.avgSecondsPerQuestion
                        )
                    }
                }

                if (uiState.allMockTests.isNotEmpty()) {
                    item(key = "dt_filters") {
                        AppCard(
                            subtle = true,
                            contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.xs),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SelectionChips(
                                options = categoryOptions,
                                isSelected = { it == uiState.selectedCategory },
                                onSelect = viewModel::filterByCategory,
                                scrollable = true
                            )
                            if (pathId.isBlank() && uiState.groupingPaths.size > 1) {
                                SelectionChips(
                                    options = courseOptions,
                                    isSelected = { it == uiState.selectedCourseFilter },
                                    onSelect = viewModel::filterByCourse,
                                    scrollable = true
                                )
                            }
                        }
                    }
                }

                when {
                    uiState.isLoading && uiState.mockTests.isEmpty() -> {
                        item(key = "dt_loading") {
                            Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    }
                    groupedMockTests.isEmpty() -> {
                        item(key = "dt_empty") {
                            EmptyState(
                                icon = Icons.AutoMirrored.Filled.Assignment,
                                title = if (uiState.allMockTests.isEmpty()) "No Mock Exams Yet" else "No Matching Exams",
                                description = if (uiState.allMockTests.isEmpty()) {
                                    "Generate timed practice exams with 1 to ${MockTestBatchPlanner.MAX_QUESTIONS_PER_TEST} questions tailored to any course or standard."
                                } else {
                                    "Try another category or course filter, or generate a new mock exam."
                                },
                                actionLabel = "New Mock Exam",
                                actionIcon = Icons.Default.Add,
                                onAction = { viewModel.openCreateDialog() }
                            )
                        }
                    }
                    else -> {
                        groupedMockTests.forEach { group ->
                            val groupCompleted = group.tests.count { it.status == MockTestStatus.COMPLETED }
                            val groupAvg = if (groupCompleted > 0) {
                                group.tests.filter { it.status == MockTestStatus.COMPLETED }.map { it.score }.average().toInt()
                            } else 0
                            val isExpanded = expandedTopics[group.topicName] == true

                            item(key = "grp_${group.topicName}") {
                                DesktopTopicHeader(
                                    group = group,
                                    completedTests = groupCompleted,
                                    avgScore = groupAvg,
                                    isExpanded = isExpanded,
                                    onToggle = { expandedTopics[group.topicName] = !isExpanded },
                                    onNewTest = { viewModel.openCreateDialog(preselectedCourseId = group.pathId) }
                                )
                            }

                            if (isExpanded) {
                                val rows = group.tests.chunked(2)
                                items(rows.size, key = { idx -> "row_${group.topicName}_$idx" }) { rowIndex ->
                                    val rowItems = rows[rowIndex]
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(spacing.md)
                                    ) {
                                        rowItems.forEach { test ->
                                            val course = uiState.groupingPaths.find { it.studyPath.id == test.pathId }
                                            val savedCount = uiState.savedQuestionCounts[test.id] ?: test.totalQuestions
                                            DesktopMockTestCard(
                                                test = test,
                                                savedCount = savedCount,
                                                courseName = course?.studyPath?.topic,
                                                testCost = uiState.testCosts[test.id],
                                                onTakeTest = { onTakeTest(test.id) },
                                                onViewResult = { onViewResult(test.id) },
                                                onResumeGeneration = { viewModel.resumeMockTest(test.id) },
                                                onRegenerate = { viewModel.regenerateMockTestQuestions(test.id) },
                                                onExportPdf = {
                                                    viewModel.prepareExport(test.id, MockTestExportFormat.PDF, launchFileExport)
                                                },
                                                onExportHtml = {
                                                    viewModel.prepareExport(test.id, MockTestExportFormat.HTML, launchFileExport)
                                                },
                                                onDelete = { testPendingDelete = test },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        if (rowItems.size == 1) {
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
            onConfirm = { cat, exam, q, mins, title, pid, course, prompt, pattern ->
                viewModel.createMockTest(cat, exam, q, mins, title, pid, course, prompt, pattern)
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

    testPendingDelete?.let { pending ->
        AlertDialog(
            onDismissRequest = { testPendingDelete = null },
            title = { Text("Delete Mock Exam?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
            text = { Text("Remove \"${pending.title}\" and all saved answers?", style = MaterialTheme.typography.bodySmall, color = colors.textMuted) },
            confirmButton = {
                AppButton(
                    text = "Delete",
                    onClick = {
                        viewModel.deleteMockTest(pending.id)
                        testPendingDelete = null
                    },
                    variant = AppButtonVariant.DESTRUCTIVE
                )
            },
            dismissButton = {
                AppButton(text = "Cancel", onClick = { testPendingDelete = null }, variant = AppButtonVariant.GHOST)
            }
        )
    }
}

@Composable
private fun DesktopTopicHeader(
    group: DesktopTopicTestGroup,
    completedTests: Int,
    avgScore: Int,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    onNewTest: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    AppCard(
        onClick = onToggle,
        subtle = true,
        contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.xs),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (isExpanded) "Collapse" else "Expand",
                    tint = colors.primary
                )
                Spacer(modifier = Modifier.width(spacing.xs))
                Column {
                    Text(
                        text = group.topicName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "${group.tests.size} test(s)" +
                            (if (completedTests > 0) " • $completedTests done • Avg $avgScore%" else ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
            }
            AppButton(
                text = "New Test",
                onClick = onNewTest,
                variant = AppButtonVariant.TONAL,
                leadingIcon = Icons.Default.Add,
                compactHeight = true
            )
        }
    }
}

@Composable
private fun DesktopMockTestCard(
    test: MockTestEntity,
    savedCount: Int = test.totalQuestions,
    courseName: String?,
    testCost: TestCostBreakdown? = null,
    onTakeTest: () -> Unit,
    onViewResult: () -> Unit,
    onResumeGeneration: () -> Unit = {},
    onRegenerate: () -> Unit,
    onExportPdf: () -> Unit = {},
    onExportHtml: () -> Unit = {},
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val sdf = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }
    val statusColor = when (test.status) {
        MockTestStatus.COMPLETED -> if (test.score >= 70) colors.success else colors.warning
        MockTestStatus.IN_PROGRESS -> colors.warning
        MockTestStatus.GENERATING, MockTestStatus.PARTIAL -> colors.info
        MockTestStatus.NOT_STARTED -> colors.primary
    }
    val statusLabel = when (test.status) {
        MockTestStatus.COMPLETED -> "${test.score}% (${test.totalCorrect}/${test.totalQuestions})"
        MockTestStatus.IN_PROGRESS -> {
            val remainingSec = ((test.timeLimitMinutes.coerceAtLeast(1)) * 60 - test.timeSpentSeconds).coerceAtLeast(0)
            val timeLeftPart = if (test.timeSpentSeconds > 0) " • ${formatRemainingClock(remainingSec)} left" else ""
            "${test.totalAnswered}/${test.totalQuestions} answered$timeLeftPart"
        }
        MockTestStatus.GENERATING -> "Generating ($savedCount/${test.totalQuestions})"
        MockTestStatus.PARTIAL -> "Partial ($savedCount/${test.totalQuestions})"
        MockTestStatus.NOT_STARTED -> if (test.totalQuestions == 0) "Needs setup" else "Ready"
    }

    AppCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalAlignment = Alignment.CenterVertically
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (savedCount > 0) {
                    AppIconButton(
                        icon = Icons.Default.PictureAsPdf,
                        contentDescription = "Export Printable PDF",
                        onClick = onExportPdf,
                        tint = colors.primary
                    )
                    AppIconButton(
                        icon = Icons.Default.OpenInBrowser,
                        contentDescription = "Export Browser Exam",
                        onClick = onExportHtml,
                        tint = colors.secondary
                    )
                }
                AppIconButton(
                    icon = Icons.Default.DeleteOutline,
                    contentDescription = "Delete Exam",
                    onClick = onDelete,
                    tint = colors.textMuted
                )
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
        Text(
            text = "${test.totalQuestions} Qs • ${test.timeLimitMinutes}m" +
                (if (!courseName.isNullOrBlank()) " • $courseName" else "") +
                " • ${sdf.format(Date(test.createdAt))}$costSuffix",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(spacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            AppButton(
                text = "Regen",
                onClick = onRegenerate,
                variant = AppButtonVariant.OUTLINED,
                leadingIcon = Icons.Default.Refresh,
                compactHeight = true
            )
            when (test.status) {
                MockTestStatus.COMPLETED -> {
                    AppButton(
                        text = "View Solutions",
                        onClick = onViewResult,
                        variant = AppButtonVariant.TONAL,
                        compactHeight = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                MockTestStatus.GENERATING, MockTestStatus.PARTIAL -> {
                    AppButton(
                        text = "Resume Generation",
                        onClick = onResumeGeneration,
                        leadingIcon = Icons.Default.AutoAwesome,
                        compactHeight = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                else -> {
                    AppButton(
                        text = if (test.status == MockTestStatus.IN_PROGRESS) "Resume Exam" else "Start Exam",
                        onClick = onTakeTest,
                        leadingIcon = Icons.Default.PlayArrow,
                        compactHeight = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

