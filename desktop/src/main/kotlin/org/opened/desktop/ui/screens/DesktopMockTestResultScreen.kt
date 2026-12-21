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

@Composable
fun DesktopMockTestResultScreen(
    testId: String,
    onNavigateBack: () -> Unit,
    onRetakeTest: (String) -> Unit,
    viewModel: MockTestResultViewModel = openEdViewModel()
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val layoutController = LocalDesktopLayoutController.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var questionPendingReport by remember { mutableStateOf<MockTestQuestionEntity?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val launchFileExport = rememberPlatformFileExporter { message ->
        coroutineScope.launch { snackbarHostState.showSnackbar(message) }
    }

    LaunchedEffect(uiState.actionMessage, uiState.errorMessage) {
        val msg = uiState.actionMessage ?: uiState.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatus()
        }
    }

    LaunchedEffect(testId) {
        viewModel.loadResult(testId)
    }

    val test = uiState.testWithQuestions?.test

    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(colors.background)
                .onPreviewKeyEvent { event ->
                    handleDesktopFontZoomKeyEvent(event, layoutController.examFontScale, layoutController.onSetExamFontScale)
                }
        ) {
            AppTopBar(
                title = "Exam Results",
                subtitle = test?.title,
                onNavigateBack = onNavigateBack,
                actions = {
                    if (test != null) {
                        val hasQuestions = !uiState.testWithQuestions?.questions.isNullOrEmpty()
                        DesktopTextSizeMenuButton(
                            selectedFontScale = layoutController.examFontScale,
                            onSelectFontScale = layoutController.onSetExamFontScale,
                            title = "Exam Text Size"
                        )
                        Spacer(modifier = Modifier.width(spacing.xs))
                        AppButton(
                            text = "PDF",
                            onClick = { viewModel.prepareExport(MockTestExportFormat.PDF, launchFileExport) },
                            variant = AppButtonVariant.OUTLINED,
                            leadingIcon = Icons.Default.PictureAsPdf,
                            enabled = hasQuestions,
                            compactHeight = true
                        )
                        AppButton(
                            text = "HTML",
                            onClick = { viewModel.prepareExport(MockTestExportFormat.HTML, launchFileExport) },
                            variant = AppButtonVariant.OUTLINED,
                            leadingIcon = Icons.Default.OpenInBrowser,
                            enabled = hasQuestions,
                            compactHeight = true
                        )
                        AppButton(
                            text = "Retake",
                            onClick = { viewModel.retakeTest(onRetakeTest) },
                            leadingIcon = Icons.Default.Refresh,
                            compactHeight = true
                        )
                    }
                }
            )

            when {
                uiState.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                test == null -> {
                    EmptyState(
                        icon = Icons.Default.Cancel,
                        title = "Results Not Found",
                        description = "Unable to load results for this mock test.",
                        actionLabel = "Back",
                        onAction = onNavigateBack,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
                    val filterOptions = remember(uiState.questions) {
                        ResultFilter.entries.map { filter ->
                            val count = when (filter) {
                                ResultFilter.ALL -> uiState.questions.size
                                ResultFilter.INCORRECT -> uiState.questions.count { !it.isCorrect }
                                ResultFilter.CORRECT -> uiState.questions.count { it.isCorrect }
                                ResultFilter.FLAGGED -> uiState.questions.count { it.isFlagged }
                                ResultFilter.FAST_GUESSES -> uiState.questions.count { MockTestAnalyticsEngine.isFastGuess(it) }
                            }
                            val label = if (count > 0 || filter == ResultFilter.ALL) "${filter.label} ($count)" else filter.label
                            SelectionChipOption(filter, label)
                        }
                    }

                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .width(340.dp)
                                .fillMaxHeight()
                                .background(colors.sidebar)
                                .verticalScroll(rememberScrollState())
                                .padding(spacing.md),
                            verticalArrangement = Arrangement.spacedBy(spacing.md)
                        ) {
                            val scoreAccent = if (test.score >= 70) colors.success else colors.warning
                            val missedCount = uiState.questions.count { !it.isCorrect }
                            val flaggedCount = uiState.questions.count { it.isFlagged }
                            AppCard(borderColor = scoreAccent.copy(alpha = 0.5f)) {
                                SectionHeader(title = "Final Score")
                                Text(
                                    text = "${test.score}%",
                                    style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = scoreAccent
                                )
                                Spacer(modifier = Modifier.height(spacing.xs))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Correct: ${test.totalCorrect}/${test.totalQuestions}", style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = colors.success)
                                    Text("Time: ${test.timeSpentSeconds / 60}m ${test.timeSpentSeconds % 60}s", style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = colors.textMuted)
                                }
                                uiState.tokenCost?.let { cost ->
                                    Spacer(modifier = Modifier.height(spacing.xs))
                                    Text(
                                        text = "AI Spend: ${AiCostAggregator.formatTokens(cost.totalTokens)} tok • ${AiCostAggregator.formatUsd(cost.estimatedCostUsd)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.primary
                                    )
                                }
                                Spacer(modifier = Modifier.height(spacing.xs))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                    AppButton(
                                        text = if (missedCount > 0) "Anki CSV ($missedCount)" else "Anki CSV",
                                        onClick = { viewModel.prepareMissedAnkiExport(launchFileExport) },
                                        variant = AppButtonVariant.OUTLINED,
                                        compactHeight = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (missedCount > 0) {
                                        AppButton(
                                            text = "Drill Missed",
                                            onClick = {
                                                viewModel.createFocusedDrillTest(
                                                    org.opened.app.ui.mocktest.FocusedDrillMode.MISSED,
                                                    onRetakeTest
                                                )
                                            },
                                            compactHeight = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    } else if (flaggedCount > 0) {
                                        AppButton(
                                            text = "Drill Flagged",
                                            onClick = {
                                                viewModel.createFocusedDrillTest(
                                                    org.opened.app.ui.mocktest.FocusedDrillMode.FLAGGED,
                                                    onRetakeTest
                                                )
                                            },
                                            compactHeight = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            val patternObj = ExamPatternCatalog.decodePattern(test.examPatternJson)
                            val scoreEval = uiState.testWithQuestions?.let { twq ->
                                ExamPatternCatalog.evaluateScore(twq.test, twq.questions, patternObj)
                            }
                            if (scoreEval != null && (patternObj != null || scoreEval.sectionSummaries.size > 1 || test.maxMarks > test.totalQuestions)) {
                                SectionEvaluationBreakdownCard(
                                    evaluation = scoreEval,
                                    patternName = patternObj?.examName ?: test.targetExamName,
                                    enforceCutoffs = patternObj?.enforceSectionCutoffs == true || (patternObj?.overallCutoffPercent ?: 0f) > 0f
                                )
                            }

                            AppCard {
                                SectionHeader(title = "Topic Mastery", count = uiState.topicMasteryList.size)
                                Spacer(modifier = Modifier.height(spacing.xs))
                                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                    uiState.topicMasteryList.forEach { DesktopTopicMasteryRow(it) }
                                }
                            }

                            QuestionTimingAndGuessCard(
                                summary = uiState.questionTimingSummary,
                                onFilterGuesses = if (uiState.questionTimingSummary.fastGuessCount > 0) {
                                    { viewModel.setFilter(ResultFilter.FAST_GUESSES) }
                                } else null
                            )

                            if (uiState.scoreTrend.isNotEmpty()) {
                                ScoreTrendChartCard(points = uiState.scoreTrend)
                            }

                            if (uiState.topicTrends.isNotEmpty()) {
                                TopicAccuracyOverTimeCard(trends = uiState.topicTrends)
                            }
                        }

                        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(colors.border))

                        Column(modifier = Modifier.weight(1f).fillMaxHeight().padding(spacing.lg)) {
                            SelectionChips(
                                options = filterOptions,
                                isSelected = { it == uiState.selectedFilter },
                                onSelect = viewModel::setFilter,
                                scrollable = true
                            )
                            Spacer(modifier = Modifier.height(spacing.sm))
                            val baseDensity = LocalDensity.current
                            val resultDensity = remember(baseDensity, layoutController.examFontScale) {
                                Density(
                                    density = baseDensity.density,
                                    fontScale = baseDensity.fontScale * layoutController.examFontScale
                                )
                            }
                            CompositionLocalProvider(LocalDensity provides resultDensity) {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(spacing.sm),
                                    contentPadding = PaddingValues(bottom = spacing.lg)
                                ) {
                                    items(uiState.filteredQuestions, key = { it.id }) { q ->
                                        DesktopResultQuestionCard(
                                            question = q,
                                            isRegenerating = uiState.regeneratingQuestionId == q.id,
                                            enabled = uiState.regeneratingQuestionId == null,
                                            onReportBadQuestion = { questionPendingReport = q }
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

    questionPendingReport?.let { pending ->
        ReportBadQuestionDialog(
            questionNumber = pending.questionIndex + 1,
            onDismiss = { questionPendingReport = null },
            onConfirm = { reason ->
                questionPendingReport = null
                viewModel.reportAndRegenerateQuestion(pending.id, reason)
            }
        )
    }
}

@Composable
private fun DesktopTopicMasteryRow(item: TopicMasteryItem) {
    val colors = AppTheme.colors
    val pct = item.accuracyPercentage
    val color = when {
        pct >= 75 -> colors.success
        pct >= 50 -> colors.warning
        else -> colors.danger
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = item.topic,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text("${item.correctCount}/${item.totalCount} ($pct%)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = color)
        }
        LinearProgressIndicator(
            progress = { pct / 100f },
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
            color = color,
            trackColor = colors.surfaceSubtle
        )
    }
}

@Composable
private fun DesktopResultQuestionCard(
    question: MockTestQuestionEntity,
    isRegenerating: Boolean = false,
    enabled: Boolean = true,
    onReportBadQuestion: (() -> Unit)? = null
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val isCorrect = question.isCorrect
    val badgeColor = if (isCorrect) colors.success else colors.danger
    val selectedSet = question.effectiveSelectedIndices.toSet()
    val correctSet = question.effectiveCorrectIndices.toSet()

    AppCard(borderColor = badgeColor.copy(alpha = 0.4f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                AppBadge(
                    text = if (isCorrect) "Q${question.questionIndex + 1} • Correct" else "Q${question.questionIndex + 1} • Incorrect",
                    color = badgeColor
                )
                if (question.topic.isNotBlank()) {
                    AppBadge(text = question.topic, color = colors.secondary)
                }
                if (question.timeSpentSeconds > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(12.dp), tint = colors.textMuted)
                        Text("${question.timeSpentSeconds}s", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                    }
                }
                if (MockTestAnalyticsEngine.isFastGuess(question)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(12.dp), tint = colors.warning)
                        Text("Fast Guess", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = colors.warning)
                    }
                }
            }
            if (question.isFlagged) {
                AppBadge(text = "Flagged", color = colors.warning)
            }
        }

        Spacer(modifier = Modifier.height(spacing.xs))
        RichMarkdownRenderer(markdown = sanitizeDisplayExamText(question.questionText), onChapterClick = {})
        Spacer(modifier = Modifier.height(spacing.sm))

        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            question.optionsList.forEachIndexed { idx, opt ->
                val picked = idx in selectedSet
                val valid = idx in correctSet
                val optBorder = when {
                    valid -> colors.success
                    picked && !valid -> colors.danger
                    else -> colors.border
                }
                val optBg = when {
                    valid -> colors.successSoft
                    picked && !valid -> colors.dangerSoft
                    else -> colors.surfaceSubtle
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = optBg,
                    border = BorderStroke(1.dp, optBorder)
                ) {
                    Row(modifier = Modifier.padding(spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${'A' + idx}. ",
                            fontWeight = FontWeight.Bold,
                            color = when {
                                valid -> colors.success
                                picked -> colors.danger
                                else -> colors.textMuted
                            }
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            RichMarkdownRenderer(
                                markdown = sanitizeDisplayExamText(opt),
                                onChapterClick = {},
                                selectable = false,
                                isClickableCard = true
                            )
                        }
                    }
                }
            }
        }

        if (question.explanation.isNotBlank()) {
            Spacer(modifier = Modifier.height(spacing.sm))
            AppCard(subtle = true, contentPadding = PaddingValues(spacing.sm)) {
                SectionHeader(title = "Explanation")
                Spacer(modifier = Modifier.height(2.dp))
                RichMarkdownRenderer(markdown = sanitizeDisplayExamText(question.explanation), onChapterClick = {})
            }
        }

        if (onReportBadQuestion != null) {
            Spacer(modifier = Modifier.height(spacing.xs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (question.regenerationCount > 0) {
                    AppBadge(text = "Replaced ${question.regenerationCount}x")
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                AppButton(
                    text = if (isRegenerating) "Replacing..." else "Report Question",
                    onClick = onReportBadQuestion,
                    variant = AppButtonVariant.DESTRUCTIVE,
                    leadingIcon = Icons.Default.AutoFixHigh,
                    enabled = enabled && !isRegenerating,
                    loading = isRegenerating,
                    compactHeight = true
                )
            }
        }
    }
}
