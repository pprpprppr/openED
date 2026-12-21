package org.opened.app.ui.mocktest

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.opened.app.core.ai.provider.AiCostAggregator
import org.opened.app.core.analytics.MockTestAnalyticsEngine
import org.opened.app.core.database.entity.MockTestQuestionEntity
import org.opened.app.core.database.model.ExamPatternCatalog
import org.opened.app.ui.components.RichMarkdownRenderer
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppIconButton
import org.opened.app.ui.designsystem.AppTopBar
import org.opened.app.ui.designsystem.EmptyState
import org.opened.app.ui.designsystem.SectionHeader
import org.opened.app.ui.designsystem.SelectionChipOption
import org.opened.app.ui.designsystem.SelectionChips
import org.opened.app.ui.platform.openEdViewModel
import org.opened.app.ui.platform.rememberPlatformFileExporter
import org.opened.app.ui.theme.AppTheme

@Composable
fun MockTestResultScreen(
    testId: String,
    onNavigateBack: () -> Unit,
    onRetakeTest: (String) -> Unit,
    viewModel: MockTestResultViewModel = openEdViewModel()
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showTopicBreakdown by remember { mutableStateOf(false) }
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
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AppTopBar(
                title = "Exam Results",
                subtitle = test?.title,
                onNavigateBack = onNavigateBack,
                actions = {
                    val hasQuestions = !uiState.testWithQuestions?.questions.isNullOrEmpty()
                    AppIconButton(
                        icon = Icons.Default.PictureAsPdf,
                        contentDescription = "Export PDF Paper",
                        enabled = hasQuestions,
                        tint = if (hasQuestions) colors.primary else colors.textMuted,
                        onClick = { viewModel.prepareExport(MockTestExportFormat.PDF, launchFileExport) }
                    )
                    AppIconButton(
                        icon = Icons.Default.OpenInBrowser,
                        contentDescription = "Export Interactive HTML",
                        enabled = hasQuestions,
                        tint = if (hasQuestions) colors.secondary else colors.textMuted,
                        onClick = { viewModel.prepareExport(MockTestExportFormat.HTML, launchFileExport) }
                    )
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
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
                        description = "Unable to find results for this exam session.",
                        actionLabel = "Back to Exam Prep",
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

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = spacing.screenHorizontal),
                        contentPadding = PaddingValues(top = spacing.sm, bottom = spacing.xl),
                        verticalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        item(key = "scorecard") {
                            ScorecardSummaryCard(
                                score = test.score,
                                totalCorrect = test.totalCorrect,
                                totalQuestions = test.totalQuestions,
                                timeSpentSeconds = test.timeSpentSeconds,
                                totalAnswered = test.totalAnswered
                            )
                        }

                        uiState.tokenCost?.let { cost ->
                            item(key = "token_cost") {
                                AppCard(
                                    subtle = true,
                                    contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.xs),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "AI Usage: ${AiCostAggregator.formatTokens(cost.totalTokens)} tok (${cost.requests} calls)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textMuted
                                        )
                                        Text(
                                            text = AiCostAggregator.formatUsd(cost.estimatedCostUsd),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.primary
                                        )
                                    }
                                }
                            }
                        }

                        val patternObj = ExamPatternCatalog.decodePattern(test.examPatternJson)
                        val scoreEval = uiState.testWithQuestions?.let { twq ->
                            ExamPatternCatalog.evaluateScore(twq.test, twq.questions, patternObj)
                        }
                        if (uiState.questions.isNotEmpty()) {
                            item(key = "result_export_actions") {
                                AppCard(
                                    subtle = true,
                                    contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.sm),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Export & Share Exam",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "Save, share, or open offline PDF paper & interactive HTML exam.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(spacing.xs))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                    ) {
                                        AppButton(
                                            text = "PDF Paper",
                                            onClick = { viewModel.prepareExport(MockTestExportFormat.PDF, launchFileExport) },
                                            variant = AppButtonVariant.TONAL,
                                            leadingIcon = Icons.Default.PictureAsPdf,
                                            compactHeight = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        AppButton(
                                            text = "HTML Exam",
                                            onClick = { viewModel.prepareExport(MockTestExportFormat.HTML, launchFileExport) },
                                            variant = AppButtonVariant.TONAL,
                                            leadingIcon = Icons.Default.OpenInBrowser,
                                            compactHeight = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(spacing.xs))
                                    val missedCount = uiState.questions.count { !it.isCorrect }
                                    val flaggedCount = uiState.questions.count { it.isFlagged }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                    ) {
                                        AppButton(
                                            text = if (missedCount > 0) "Anki CSV (Missed $missedCount)" else "Anki CSV",
                                            onClick = { viewModel.prepareMissedAnkiExport(launchFileExport) },
                                            variant = AppButtonVariant.OUTLINED,
                                            compactHeight = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (missedCount > 0) {
                                            AppButton(
                                                text = "Drill Missed ($missedCount)",
                                                onClick = {
                                                    viewModel.createFocusedDrillTest(FocusedDrillMode.MISSED, onRetakeTest)
                                                },
                                                variant = AppButtonVariant.PRIMARY,
                                                compactHeight = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                        } else if (flaggedCount > 0) {
                                            AppButton(
                                                text = "Drill Flagged ($flaggedCount)",
                                                onClick = {
                                                    viewModel.createFocusedDrillTest(FocusedDrillMode.FLAGGED, onRetakeTest)
                                                },
                                                variant = AppButtonVariant.PRIMARY,
                                                compactHeight = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (scoreEval != null && (patternObj != null || scoreEval.sectionSummaries.size > 1 || test.maxMarks > test.totalQuestions)) {
                            item(key = "section_eval") {
                                SectionEvaluationBreakdownCard(
                                    evaluation = scoreEval,
                                    patternName = patternObj?.examName ?: test.targetExamName,
                                    enforceCutoffs = patternObj?.enforceSectionCutoffs == true || (patternObj?.overallCutoffPercent ?: 0f) > 0f
                                )
                            }
                        }

                        item(key = "topic_breakdown") {
                            AppCard(
                                onClick = { showTopicBreakdown = !showTopicBreakdown },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text("Topic Mastery", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                        Text("${uiState.topicMasteryList.size} topics assessed", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                    }
                                    Icon(
                                        imageVector = if (showTopicBreakdown) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = if (showTopicBreakdown) "Collapse" else "Expand",
                                        tint = colors.textMuted
                                    )
                                }
                                AnimatedVisibility(visible = showTopicBreakdown) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(top = spacing.sm),
                                        verticalArrangement = Arrangement.spacedBy(spacing.sm)
                                    ) {
                                        uiState.topicMasteryList.forEach { TopicMasteryRow(item = it) }
                                    }
                                }
                            }
                        }

                        item(key = "timing_guesses") {
                            QuestionTimingAndGuessCard(
                                summary = uiState.questionTimingSummary,
                                onFilterGuesses = if (uiState.questionTimingSummary.fastGuessCount > 0) {
                                    { viewModel.setFilter(ResultFilter.FAST_GUESSES) }
                                } else null
                            )
                        }

                        if (uiState.scoreTrend.isNotEmpty()) {
                            item(key = "score_trend") { ScoreTrendChartCard(points = uiState.scoreTrend) }
                        }

                        if (uiState.topicTrends.isNotEmpty()) {
                            item(key = "topic_trends") { TopicAccuracyOverTimeCard(trends = uiState.topicTrends) }
                        }

                        item(key = "solutions_filter") {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                SectionHeader(title = "Solutions", count = uiState.filteredQuestions.size)
                                SelectionChips(
                                    options = filterOptions,
                                    isSelected = { it == uiState.selectedFilter },
                                    onSelect = viewModel::setFilter,
                                    scrollable = true
                                )
                            }
                        }

                        itemsIndexed(uiState.filteredQuestions, key = { _, q -> q.id }) { _, question ->
                            QuestionSolutionCard(
                                questionNumber = question.questionIndex + 1,
                                question = question,
                                isRegenerating = uiState.regeneratingQuestionId == question.id,
                                onReportBadQuestion = { questionPendingReport = question }
                            )
                        }

                        item(key = "result_footer_actions") {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = spacing.xs),
                                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                            ) {
                                AppButton(
                                    text = "Back",
                                    onClick = onNavigateBack,
                                    variant = AppButtonVariant.OUTLINED,
                                    leadingIcon = Icons.AutoMirrored.Filled.ArrowBack,
                                    modifier = Modifier.weight(1f)
                                )
                                AppButton(
                                    text = "Retake Exam",
                                    onClick = { viewModel.retakeTest(onRetakeTest) },
                                    leadingIcon = Icons.Default.Refresh,
                                    modifier = Modifier.weight(1.3f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    questionPendingReport?.let { pendingQ ->
        ReportBadQuestionDialog(
            questionNumber = pendingQ.questionIndex + 1,
            onDismiss = { questionPendingReport = null },
            onConfirm = { reason ->
                questionPendingReport = null
                viewModel.reportAndRegenerateQuestion(pendingQ.id, reason)
            }
        )
    }
}

@Composable
private fun ScorecardSummaryCard(
    score: Int,
    totalCorrect: Int,
    totalQuestions: Int,
    timeSpentSeconds: Int,
    totalAnswered: Int
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val (verdict, verdictIcon, accent) = when {
        score >= 85 -> Triple("Exam-Ready Mastery", Icons.Default.EmojiEvents, colors.success)
        score >= 70 -> Triple("Strong Pass", Icons.Default.CheckCircle, colors.success)
        score >= 50 -> Triple("Borderline — Review Weak Topics", Icons.Default.Bolt, colors.warning)
        else -> Triple("Needs Topic Review", Icons.Default.WarningAmber, colors.danger)
    }

    val minutes = timeSpentSeconds / 60
    val seconds = timeSpentSeconds % 60
    val timeFormatted = "${minutes}m ${seconds}s"

    AppCard(
        borderColor = accent.copy(alpha = 0.45f),
        containerColor = accent.copy(alpha = 0.08f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            Surface(
                shape = CircleShape,
                color = accent,
                modifier = Modifier.size(60.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "$score%",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(verdictIcon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                    Text(
                        text = verdict,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.md)
                ) {
                    Text("Correct $totalCorrect/$totalQuestions", style = MaterialTheme.typography.labelSmall, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                    Text("Attempted $totalAnswered/$totalQuestions", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                    Text(timeFormatted, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                }
            }
        }
    }
}

@Composable
private fun TopicMasteryRow(item: TopicMasteryItem) {
    val colors = AppTheme.colors
    val barColor = if (item.accuracyPercentage >= 70) colors.success else colors.danger
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = item.topic,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${item.accuracyPercentage}% (${item.correctCount}/${item.totalCount})",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = barColor
            )
        }
        LinearProgressIndicator(
            progress = { item.accuracyPercentage / 100f },
            color = barColor,
            trackColor = colors.surfaceSubtle,
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
        )
    }
}

@Composable
private fun QuestionSolutionCard(
    questionNumber: Int,
    question: MockTestQuestionEntity,
    isRegenerating: Boolean = false,
    onReportBadQuestion: (() -> Unit)? = null
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val isCorrect = question.isCorrect
    val isUnanswered = !question.isAnswered
    val optionLetters = listOf("A", "B", "C", "D", "E", "F")
    val statusColor = when {
        isCorrect -> colors.success
        isUnanswered -> colors.textMuted
        else -> colors.danger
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
                AppBadge(text = "Q$questionNumber", color = colors.primary)
                if (question.topic.isNotBlank()) {
                    AppBadge(text = question.topic, color = colors.secondary)
                }
                if (question.isMultiSelect) {
                    AppBadge(text = "Multi", color = colors.warning)
                }
            }
            AppBadge(
                text = when {
                    isCorrect -> "Correct"
                    isUnanswered -> "Skipped"
                    else -> "Incorrect"
                },
                color = statusColor
            )
        }

        if (question.timeSpentSeconds > 0 || MockTestAnalyticsEngine.isFastGuess(question)) {
            val isGuess = MockTestAnalyticsEngine.isFastGuess(question)
            Spacer(modifier = Modifier.height(spacing.xs))
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                if (question.timeSpentSeconds > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(12.dp), tint = colors.textMuted)
                        Text("${question.timeSpentSeconds}s", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                    }
                }
                if (isGuess) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(12.dp), tint = colors.warning)
                        Text("Fast Guess", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = colors.warning)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.xs))
        RichMarkdownRenderer(markdown = sanitizeDisplayExamText(question.questionText), onChapterClick = {})
        Spacer(modifier = Modifier.height(spacing.sm))

        val options = question.optionsList
        val correctIndices = question.effectiveCorrectIndices
        val selectedIndices = question.effectiveSelectedIndices

        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            options.forEachIndexed { optIdx, optText ->
                val isOptionSelected = selectedIndices.contains(optIdx)
                val isOptionCorrect = correctIndices.contains(optIdx)
                val isCorrectlySelected = isOptionCorrect && isOptionSelected
                val isMissed = isOptionCorrect && !isOptionSelected
                val isWronglySelected = !isOptionCorrect && isOptionSelected
                val optionLetter = optionLetters.getOrElse(optIdx) { "${optIdx + 1}" }

                val optBorder = when {
                    isCorrectlySelected -> colors.success
                    isWronglySelected -> colors.danger
                    isMissed -> colors.warning
                    else -> colors.border
                }
                val optBg = when {
                    isCorrectlySelected -> colors.successSoft
                    isWronglySelected -> colors.dangerSoft
                    isMissed -> colors.warningSoft
                    else -> colors.surfaceSubtle
                }

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = optBg,
                    border = BorderStroke(if (isCorrectlySelected || isWronglySelected || isMissed) 1.25.dp else 1.dp, optBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs + 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        Surface(
                            shape = if (question.isMultiSelect) RoundedCornerShape(6.dp) else CircleShape,
                            color = when {
                                isCorrectlySelected -> colors.success
                                isWronglySelected -> colors.danger
                                isMissed -> colors.warning
                                else -> colors.surface
                            },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = optionLetter,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isCorrectlySelected || isWronglySelected || isMissed) Color.White else colors.textMuted
                                )
                            }
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            RichMarkdownRenderer(markdown = sanitizeDisplayExamText(optText), onChapterClick = {})
                        }
                        when {
                            isCorrectlySelected -> Icon(Icons.Default.CheckCircle, contentDescription = "Correct", tint = colors.success, modifier = Modifier.size(16.dp))
                            isMissed -> Icon(Icons.Default.Check, contentDescription = "Missed correct answer", tint = colors.warning, modifier = Modifier.size(16.dp))
                            isWronglySelected -> Icon(Icons.Default.Cancel, contentDescription = "Incorrect choice", tint = colors.danger, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        if (question.explanation.isNotBlank()) {
            Spacer(modifier = Modifier.height(spacing.sm))
            AppCard(
                subtle = true,
                contentPadding = PaddingValues(spacing.sm),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Lightbulb, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                    Text("Explanation", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = colors.primary)
                }
                Spacer(modifier = Modifier.height(4.dp))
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
                    loading = isRegenerating,
                    compactHeight = true
                )
            }
        }
    }
}
