package org.opened.app.ui.mocktest

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.OutlinedFlag
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.opened.app.core.ai.GenerationProgress
import org.opened.app.core.database.model.ExamPatternCatalog
import org.opened.app.core.database.model.MockTestWithQuestions
import org.opened.app.core.database.model.QuestionPaletteState
import org.opened.app.ui.components.RichMarkdownRenderer
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppIconButton
import org.opened.app.ui.designsystem.AppTopBar
import org.opened.app.ui.designsystem.EmptyState
import org.opened.app.ui.designsystem.StatusBanner
import org.opened.app.ui.designsystem.StatusSeverity
import org.opened.app.ui.platform.PlatformBackHandler
import org.opened.app.ui.platform.openEdViewModel
import org.opened.app.ui.theme.AppTheme
import java.util.Locale

internal fun sanitizeDisplayExamText(text: String): String {
    return text
        .replace("\\%", "%")
        .replace("\\$", "$")
        .replace("\\&", "&")
        .replace("\\#", "#")
        .replace(Regex("""`?\[\[(.*?)\]\]`?""")) { it.groupValues[1] }
        .replace("✦", "")
        .replace("★", "")
}

@Composable
fun TakeMockTestScreen(
    testId: String,
    onNavigateBack: () -> Unit,
    onTestSubmitted: (String) -> Unit,
    viewModel: TakeMockTestViewModel = openEdViewModel()
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val generationProgress by viewModel.generationProgress.collectAsStateWithLifecycle()
    var showExitDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.actionMessage, uiState.errorMessage) {
        val msg = uiState.actionMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearActionMessage()
        }
    }

    LaunchedEffect(testId) {
        viewModel.loadTest(testId)
    }

    DisposableEffect(testId) {
        onDispose { viewModel.cancelGeneration() }
    }

    PlatformBackHandler {
        if (uiState.isGeneratingQuestions) {
            viewModel.cancelGeneration()
            onNavigateBack()
        } else {
            showExitDialog = true
        }
    }

    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AppTopBar(
                title = if (uiState.totalQuestions > 0) {
                    "Q ${uiState.currentQuestionIndex + 1} / ${uiState.totalQuestions}"
                } else "Mock Exam",
                subtitle = uiState.testWithQuestions?.test?.title,
                navigationIcon = Icons.Default.Close,
                navigationContentDescription = "Exit Exam",
                onNavigateBack = {
                    if (uiState.isGeneratingQuestions) {
                        viewModel.cancelGeneration()
                        onNavigateBack()
                    } else {
                        showExitDialog = true
                    }
                },
                actions = {
                    if (uiState.currentQuestion != null && !uiState.isIncompleteGeneration) {
                        ExamTimerChip(remainingSeconds = uiState.remainingSeconds)
                        AppIconButton(
                            icon = Icons.Default.GridView,
                            contentDescription = "Question Palette",
                            onClick = { viewModel.openPalette() }
                        )
                    }
                }
            )
        },
        bottomBar = {
            if (uiState.currentQuestion != null && !uiState.isIncompleteGeneration) {
                ExamBottomNavigation(
                    currentIndex = uiState.currentQuestionIndex,
                    totalQuestions = uiState.totalQuestions,
                    hasSelectedOption = uiState.currentQuestion?.isAnswered == true,
                    canGoPrev = uiState.prevAccessibleIndex != null,
                    canGoNext = uiState.nextAccessibleIndex != null,
                    hasNextSection = uiState.strictSectionTimers && uiState.hasNextUnlockedSection,
                    onPrev = { viewModel.prevQuestion() },
                    onNext = { viewModel.nextQuestion() },
                    onAdvanceSection = { viewModel.advanceToNextSection() },
                    onClear = { viewModel.clearCurrentAnswer() },
                    onSubmit = { viewModel.showSubmitConfirmation() }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val question = uiState.currentQuestion

            when {
                uiState.isGeneratingQuestions -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        AppCard(
                            subtle = true,
                            modifier = Modifier.fillMaxWidth().padding(spacing.lg)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(spacing.sm)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(40.dp), strokeWidth = 3.dp)
                                Text("Generating Exam Questions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                if (generationProgress.total > 0) {
                                    val countLabel = if (generationProgress.attempt > 1) {
                                        "${generationProgress.done}/${generationProgress.total} (Attempt ${generationProgress.attempt})"
                                    } else {
                                        "${generationProgress.done}/${generationProgress.total}"
                                    }
                                    Text(countLabel, style = MaterialTheme.typography.labelLarge, color = colors.primary, fontWeight = FontWeight.SemiBold)
                                    LinearProgressIndicator(
                                        progress = { (generationProgress.done.toFloat() / generationProgress.total.toFloat()).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Text(
                                    text = generationProgress.status.ifBlank { uiState.generationProgressText.ifBlank { "Synthesizing questions..." } },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textMuted,
                                    textAlign = TextAlign.Center
                                )
                                AppButton(
                                    text = "Cancel",
                                    onClick = { viewModel.cancelGeneration(); onNavigateBack() },
                                    variant = AppButtonVariant.DESTRUCTIVE,
                                    leadingIcon = Icons.Default.Close
                                )
                            }
                        }
                    }
                }

                uiState.isLoading && question == null && uiState.errorMessage == null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                uiState.errorMessage != null || uiState.isIncompleteGeneration || (uiState.testWithQuestions != null && uiState.totalQuestions == 0) -> {
                    val savedCount = uiState.totalQuestions
                    val targetCount = uiState.targetQuestionCount.coerceAtLeast(savedCount)
                    val isPartial = uiState.isIncompleteGeneration && savedCount > 0
                    EmptyState(
                        icon = Icons.Default.AutoAwesome,
                        title = if (isPartial) "Incomplete Mock Exam ($savedCount/$targetCount)" else "Mock Exam Setup",
                        description = uiState.errorMessage ?: if (isPartial) {
                            "$savedCount of $targetCount questions saved. Resume generation for the remaining ${targetCount - savedCount}."
                        } else {
                            "No questions generated yet for this mock exam."
                        },
                        actionLabel = if (isPartial) "Resume (${targetCount - savedCount} left)" else "Generate Questions",
                        actionIcon = Icons.Default.AutoAwesome,
                        onAction = { viewModel.generateMissingQuestions() },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                question != null -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        ExamSectionStripBar(
                            sectionNames = uiState.sectionNames,
                            activeSectionIndex = uiState.activeSectionIndex,
                            lockedSections = uiState.lockedSections,
                            strictSectionTimers = uiState.strictSectionTimers,
                            activeSectionRemainingSec = uiState.activeSectionRemainingSec,
                            hasNextUnlockedSection = uiState.hasNextUnlockedSection,
                            onSelectSection = { viewModel.selectSection(it) },
                            onAdvanceSection = { viewModel.advanceToNextSection() }
                        )

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(horizontal = spacing.screenHorizontal),
                            contentPadding = PaddingValues(top = spacing.sm, bottom = spacing.lg),
                            verticalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            // Compact Question Metadata & Quick Actions
                            item(key = "q_meta_${question.id}") {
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
                                        if (question.topic.isNotBlank()) {
                                            AppBadge(text = question.topic, color = colors.secondary)
                                        }
                                        if (question.sectionName.isNotBlank() || question.negativeMarks > 0f || question.positiveMarks != 1.0f) {
                                            val markTag = if (question.negativeMarks > 0f) {
                                                "+${formatExamMarksShort(question.positiveMarks)}/-${formatExamMarksShort(question.negativeMarks)}"
                                            } else {
                                                "+${formatExamMarksShort(question.positiveMarks)}"
                                            }
                                            val badgeLabel = if (question.sectionName.isNotBlank()) "${question.sectionName} ($markTag)" else markTag
                                            AppBadge(text = badgeLabel)
                                        }
                                        if (question.isMultiSelect) {
                                            AppBadge(text = "Multi-select", color = colors.warning)
                                        }
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        AppIconButton(
                                            icon = if (question.isFlagged) Icons.Default.Flag else Icons.Default.OutlinedFlag,
                                            contentDescription = if (question.isFlagged) "Unflag question" else "Flag question for review",
                                            onClick = { viewModel.toggleFlag() },
                                            tint = if (question.isFlagged) colors.warning else colors.textMuted
                                        )
                                        val isThisRegen = uiState.regeneratingQuestionId == question.id
                                        AppIconButton(
                                            icon = Icons.Default.AutoFixHigh,
                                            contentDescription = if (isThisRegen) "Replacing question" else "Report bad question",
                                            enabled = uiState.regeneratingQuestionId == null,
                                            onClick = { showReportDialog = true },
                                            tint = colors.danger
                                        )
                                    }
                                }
                            }

                            // Question Stem
                            item(key = "q_stem_${question.id}") {
                                AppCard(modifier = Modifier.fillMaxWidth()) {
                                    RichMarkdownRenderer(
                                        markdown = sanitizeDisplayExamText(question.questionText),
                                        onChapterClick = {},
                                        selectable = false
                                    )
                                }
                            }

                            // Options
                            val options = question.optionsList
                            val optionLetters = listOf("A", "B", "C", "D", "E", "F")
                            itemsIndexed(options, key = { idx, _ -> "opt_${question.id}_$idx" }) { index, optionText ->
                                val isSelected = question.effectiveSelectedIndices.contains(index)
                                val optionLetter = optionLetters.getOrElse(index) { "${index + 1}" }

                                AppCard(
                                    onClick = { viewModel.selectOption(index) },
                                    selected = isSelected,
                                    contentPadding = PaddingValues(spacing.md),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                    ) {
                                        Surface(
                                            shape = if (question.isMultiSelect) RoundedCornerShape(6.dp) else CircleShape,
                                            color = if (isSelected) colors.primary else colors.surfaceSubtle,
                                            border = if (!isSelected) BorderStroke(1.dp, colors.borderStrong) else null,
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                if (question.isMultiSelect && isSelected) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = "Selected",
                                                        tint = colors.onPrimary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                } else {
                                                    Text(
                                                        text = optionLetter,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (isSelected) colors.onPrimary else colors.textPrimary
                                                    )
                                                }
                                            }
                                        }
                                        Box(modifier = Modifier.weight(1f)) {
                                            RichMarkdownRenderer(
                                                markdown = sanitizeDisplayExamText(optionText),
                                                onChapterClick = {},
                                                selectable = false,
                                                isClickableCard = true
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.showPalette) {
                QuestionPaletteBottomSheet(
                    testWithQuestions = uiState.testWithQuestions,
                    currentIndex = uiState.currentQuestionIndex,
                    useNtaStates = uiState.useNtaPaletteStates,
                    strictSectionTimers = uiState.strictSectionTimers,
                    activeSectionName = uiState.activeSectionName,
                    paletteCounts = uiState.paletteStateCounts(),
                    onSelectQuestion = { viewModel.selectQuestion(it) },
                    onDismiss = { viewModel.closePalette() },
                    onSubmitClick = {
                        viewModel.closePalette()
                        viewModel.showSubmitConfirmation()
                    }
                )
            }

            val qForReport = uiState.currentQuestion
            if (showReportDialog && qForReport != null) {
                ReportBadQuestionDialog(
                    questionNumber = qForReport.questionIndex + 1,
                    onDismiss = { showReportDialog = false },
                    onConfirm = { reason ->
                        showReportDialog = false
                        viewModel.reportAndRegenerateQuestion(qForReport.id, reason)
                    }
                )
            }

            if (uiState.showSubmitConfirmDialog) {
                val total = uiState.totalQuestions
                val answered = uiState.answeredCount
                val unanswered = total - answered
                val flagged = uiState.flaggedCount

                AlertDialog(
                    onDismissRequest = { viewModel.dismissSubmitConfirmation() },
                    title = { Text("Submit Mock Exam?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                            Text("Answered: $answered / $total", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = colors.primary)
                            if (flagged > 0) {
                                Text("Marked for review: $flagged", style = MaterialTheme.typography.bodySmall, color = colors.warning)
                            }
                            if (unanswered > 0) {
                                StatusBanner(
                                    message = "$unanswered unanswered question(s) will receive 0 points.",
                                    severity = StatusSeverity.WARNING
                                )
                            }
                        }
                    },
                    confirmButton = {
                        AppButton(
                            text = if (uiState.isSubmitting) "Submitting..." else "Submit",
                            onClick = { viewModel.submitTest(onTestSubmitted) },
                            loading = uiState.isSubmitting
                        )
                    },
                    dismissButton = {
                        AppButton(
                            text = "Keep Testing",
                            onClick = { viewModel.dismissSubmitConfirmation() },
                            variant = AppButtonVariant.GHOST
                        )
                    }
                )
            }

            if (showExitDialog) {
                AlertDialog(
                    onDismissRequest = { showExitDialog = false },
                    title = { Text("Exit Exam?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
                    text = { Text("Your progress is saved offline. You can resume anytime from Exam Prep.", style = MaterialTheme.typography.bodySmall, color = colors.textMuted) },
                    confirmButton = {
                        AppButton(text = "Exit", onClick = { showExitDialog = false; onNavigateBack() })
                    },
                    dismissButton = {
                        AppButton(text = "Resume", onClick = { showExitDialog = false }, variant = AppButtonVariant.GHOST)
                    }
                )
            }
        }
    }
}

@Composable
private fun ExamTimerChip(remainingSeconds: Int) {
    val colors = AppTheme.colors
    val isUrgent = remainingSeconds <= 300
    val hours = remainingSeconds / 3600
    val minutes = (remainingSeconds % 3600) / 60
    val seconds = remainingSeconds % 60
    val timeText = if (hours > 0) {
        String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (isUrgent) colors.dangerSoft else colors.surfaceSubtle,
        border = BorderStroke(1.dp, if (isUrgent) colors.danger.copy(alpha = 0.4f) else colors.border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Timer,
                contentDescription = "Remaining time",
                modifier = Modifier.size(14.dp),
                tint = if (isUrgent) colors.danger else colors.textMuted
            )
            Text(
                text = timeText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (isUrgent) colors.danger else colors.textPrimary
            )
        }
    }
}

@Composable
private fun ExamBottomNavigation(
    currentIndex: Int,
    totalQuestions: Int,
    hasSelectedOption: Boolean,
    canGoPrev: Boolean = currentIndex > 0,
    canGoNext: Boolean = currentIndex < totalQuestions - 1,
    hasNextSection: Boolean = false,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onAdvanceSection: () -> Unit = {},
    onClear: () -> Unit,
    onSubmit: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    Surface(
        color = colors.header,
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
    ) {
        Column {
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.md, vertical = spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppButton(
                    text = "Prev",
                    onClick = onPrev,
                    variant = AppButtonVariant.OUTLINED,
                    leadingIcon = Icons.AutoMirrored.Filled.ArrowBack,
                    enabled = canGoPrev,
                    modifier = Modifier.weight(1f)
                )
                AppButton(
                    text = "Clear",
                    onClick = onClear,
                    variant = AppButtonVariant.GHOST,
                    leadingIcon = Icons.Default.Clear,
                    enabled = hasSelectedOption,
                    modifier = Modifier.weight(0.9f)
                )
                when {
                    canGoNext -> {
                        AppButton(
                            text = "Next",
                            onClick = onNext,
                            trailingIcon = Icons.AutoMirrored.Filled.ArrowForward,
                            modifier = Modifier.weight(1.1f)
                        )
                    }
                    hasNextSection -> {
                        AppButton(
                            text = "Next Sec",
                            onClick = onAdvanceSection,
                            trailingIcon = Icons.AutoMirrored.Filled.ArrowForward,
                            modifier = Modifier.weight(1.2f)
                        )
                    }
                    else -> {
                        AppButton(
                            text = "Submit",
                            onClick = onSubmit,
                            modifier = Modifier.weight(1.2f)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuestionPaletteBottomSheet(
    testWithQuestions: MockTestWithQuestions?,
    currentIndex: Int,
    useNtaStates: Boolean = true,
    strictSectionTimers: Boolean = false,
    activeSectionName: String = "",
    paletteCounts: Map<QuestionPaletteState, Int> = emptyMap(),
    onSelectQuestion: (Int) -> Unit,
    onDismiss: () -> Unit,
    onSubmitClick: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val questions = testWithQuestions?.questions.orEmpty()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.lg, vertical = spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Question Palette (${questions.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    if (strictSectionTimers && activeSectionName.isNotBlank()) {
                        Text(
                            text = "Locked to: $activeSectionName",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.primary
                        )
                    }
                }
                AppButton(
                    text = "Submit Exam",
                    onClick = onSubmitClick,
                    compactHeight = true
                )
            }

            NtaPaletteLegendRow(useNtaStates = useNtaStates, counts = paletteCounts)

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
                modifier = Modifier.fillMaxWidth().height(250.dp)
            ) {
                gridItemsIndexed(questions, key = { _, q -> q.id }) { index, question ->
                    val isCurrent = index == currentIndex
                    val state = ExamPatternCatalog.resolvePaletteState(question)
                    val isLockedOther = strictSectionTimers &&
                        activeSectionName.isNotBlank() &&
                        !question.sectionName.equals(activeSectionName, ignoreCase = true)
                    val visual = paletteStateVisualStyle(
                        state = state,
                        useNtaStates = useNtaStates,
                        isCurrent = isCurrent,
                        isLockedOtherSection = isLockedOther
                    )

                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !isLockedOther) { onSelectQuestion(index) },
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = visual.containerColor,
                            border = visual.borderColor?.let { BorderStroke(if (isCurrent) 2.dp else 1.dp, it) },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = visual.contentColor
                                )
                                if (visual.showAnsweredDot) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = 3.dp)
                                            .size(5.dp)
                                            .background(colors.success, CircleShape)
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
