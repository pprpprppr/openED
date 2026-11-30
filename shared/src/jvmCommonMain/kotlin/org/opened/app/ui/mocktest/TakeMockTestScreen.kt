package org.opened.app.ui.mocktest

import androidx.compose.animation.AnimatedVisibility
import org.opened.app.ui.platform.PlatformBackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.opened.app.ui.platform.openEdViewModel
import org.opened.app.core.ai.GenerationProgress
import org.opened.app.core.database.entity.MockTestQuestionEntity
import org.opened.app.core.database.model.ExamPatternCatalog
import org.opened.app.core.database.model.QuestionPaletteState
import org.opened.app.ui.components.RichMarkdownRenderer
import java.util.Locale

private fun sanitizeDisplayExamText(text: String): String {
    return text
        .replace("\\%", "%")
        .replace("\\$", "$")
        .replace("\\&", "&")
        .replace("\\#", "#")
        .replace(Regex("""`?\[\[(.*?)\]\]`?""")) { it.groupValues[1] }
        .replace("✦", "")
        .replace("★", "")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TakeMockTestScreen(
    testId: String,
    onNavigateBack: () -> Unit,
    onTestSubmitted: (String) -> Unit,
    viewModel: TakeMockTestViewModel = openEdViewModel()
) {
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
        onDispose {
            viewModel.cancelGeneration()
        }
    }

    // Handle system back press
    PlatformBackHandler {
        if (uiState.isGeneratingQuestions) {
            viewModel.cancelGeneration()
            onNavigateBack()
        } else {
            showExitDialog = true
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = {
                        if (uiState.isGeneratingQuestions) {
                            viewModel.cancelGeneration()
                            onNavigateBack()
                        } else {
                            showExitDialog = true
                        }
                    }) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Exit Exam")
                    }
                },
                title = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 6.dp)
                    ) {
                        Text(
                            text = if (uiState.totalQuestions > 0) "Question ${uiState.currentQuestionIndex + 1} of ${uiState.totalQuestions}" else "Mock Exam",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val courseTitle = uiState.testWithQuestions?.test?.title
                        if (!courseTitle.isNullOrBlank()) {
                            Text(
                                text = courseTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    if (uiState.currentQuestion != null && !uiState.isIncompleteGeneration) {
                        // Timer Chip
                        ExamTimerChip(remainingSeconds = uiState.remainingSeconds)

                        Spacer(modifier = Modifier.width(6.dp))

                        // Question Palette Toggle
                        IconButton(onClick = { viewModel.openPalette() }) {
                            Icon(
                                imageVector = Icons.Default.GridView,
                                contentDescription = "Question Palette"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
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
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(48.dp), strokeWidth = 3.dp)
                                Text(
                                    text = "Generating Exam Questions...",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (generationProgress.total > 0) {
                                    val countLabel = if (generationProgress.attempt > 1) {
                                        "Generated ${generationProgress.done}/${generationProgress.total} (Attempt ${generationProgress.attempt})"
                                    } else {
                                        "Generated ${generationProgress.done}/${generationProgress.total}"
                                    }
                                    Text(
                                        text = countLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    LinearProgressIndicator(
                                        progress = {
                                            (generationProgress.done.toFloat() / generationProgress.total.toFloat()).coerceIn(0f, 1f)
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Text(
                                    text = generationProgress.status.ifBlank {
                                        uiState.generationProgressText.ifBlank { "Synthesizing authentic questions, latex formulas, and detailed solutions..." }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                OutlinedButton(
                                    onClick = {
                                        viewModel.cancelGeneration()
                                        onNavigateBack()
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Cancel Generation")
                                }
                            }
                        }
                    }
                }

                uiState.isLoading && question == null && uiState.errorMessage == null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(48.dp), strokeWidth = 3.dp)
                            Text(
                                text = "Loading Mock Exam...",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Preparing questions, formula renderers, and timer.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                uiState.errorMessage != null || uiState.isIncompleteGeneration || (uiState.testWithQuestions != null && uiState.totalQuestions == 0) -> {
                    val savedCount = uiState.totalQuestions
                    val targetCount = uiState.targetQuestionCount.coerceAtLeast(savedCount)
                    val isPartial = uiState.isIncompleteGeneration && savedCount > 0
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(48.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = if (isPartial) "Incomplete Mock Exam ($savedCount/$targetCount saved)" else "Mock Exam Setup",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = uiState.errorMessage ?: if (isPartial) {
                                        "$savedCount of $targetCount questions are saved on device. Resume generation for the remaining ${targetCount - savedCount} questions before starting the exam."
                                    } else {
                                        "This mock exam has no questions generated yet. Tap below to generate them with AI and begin your exam."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Button(
                                    onClick = { viewModel.generateMissingQuestions() },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (isPartial) "Resume Generation (${targetCount - savedCount} left)" else "Generate Questions Now",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                OutlinedButton(
                                    onClick = onNavigateBack,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Back to Exam Prep")
                                }
                            }
                        }
                    }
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
                                .padding(horizontal = 16.dp),
                            contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                        // Question Header: Topic badge + Type badge + Flag for Review
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f, fill = false),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = question.topic,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }

                                    if (question.sectionName.isNotBlank() || question.negativeMarks > 0f || question.positiveMarks != 1.0f) {
                                        val markTag = if (question.negativeMarks > 0f) {
                                            "+${formatExamMarksShort(question.positiveMarks)}/-${formatExamMarksShort(question.negativeMarks)}"
                                        } else {
                                            "+${formatExamMarksShort(question.positiveMarks)}"
                                        }
                                        val badgeLabel = if (question.sectionName.isNotBlank()) {
                                            "${question.sectionName} ($markTag)"
                                        } else markTag
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                        ) {
                                            Text(
                                                text = badgeLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }

                                    if (question.isMultiSelect) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.tertiaryContainer
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(12.dp),
                                                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                                                )
                                                Text(
                                                    text = "Select all that apply",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                OutlinedButton(
                                    onClick = { viewModel.toggleFlag() },
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = if (question.isFlagged) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    border = BorderStroke(
                                        1.dp,
                                        if (question.isFlagged) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (question.isFlagged) Icons.Default.Flag else Icons.Default.OutlinedFlag,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (question.isFlagged) "Flagged" else "Flag",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Spacer(modifier = Modifier.width(6.dp))

                                val isThisRegen = uiState.regeneratingQuestionId == question.id
                                OutlinedButton(
                                    onClick = { showReportDialog = true },
                                    enabled = uiState.regeneratingQuestionId == null,
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    ),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    if (isThisRegen) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.AutoFixHigh,
                                            contentDescription = "Report bad question",
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (isThisRegen) "Replacing..." else "Report",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                    // Question Text with 2D Math LaTeX Render Engine
                    item {
                        ElevatedCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.elevatedCardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            )
                        ) {
                            Box(modifier = Modifier.padding(18.dp)) {
                                RichMarkdownRenderer(
                                    markdown = sanitizeDisplayExamText(question.questionText),
                                    onChapterClick = {},
                                    selectable = false
                                )
                            }
                        }
                    }

                    // Options List
                    val options = question.optionsList
                    val optionLetters = listOf("A", "B", "C", "D", "E", "F")

                    itemsIndexed(options) { index, optionText ->
                        val isSelected = question.effectiveSelectedIndices.contains(index)
                        val optionLetter = optionLetters.getOrElse(index) { "${index + 1}" }

                        ElevatedCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { viewModel.selectOption(index) },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.elevatedCardColors(
                                containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surface
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Indicator: Checkbox (rounded square) for MULTI_SELECT, Circle for SINGLE_CHOICE
                                if (question.isMultiSelect) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                        border = if (!isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = "Selected",
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            } else {
                                                Text(
                                                    text = optionLetter,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = optionLetter,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                // Option Content with Markdown & LaTeX support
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

            // Question Palette Bottom Sheet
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

            // Submit Confirmation Dialog
            if (uiState.showSubmitConfirmDialog) {
                val total = uiState.totalQuestions
                val answered = uiState.answeredCount
                val unanswered = total - answered
                val flagged = uiState.flaggedCount

                AlertDialog(
                    onDismissRequest = { viewModel.dismissSubmitConfirmation() },
                    title = { Text("Submit Mock Exam?", fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Summary of your responses:")
                            Text("• Total Questions: $total", fontWeight = FontWeight.SemiBold)
                            Text("• Answered: $answered", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                            if (unanswered > 0) {
                                Text("• Unanswered: $unanswered", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                            }
                            if (flagged > 0) {
                                Text("• Marked for Review: $flagged", color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.SemiBold)
                            }

                            if (unanswered > 0) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "⚠️ You still have $unanswered unanswered question(s). Unanswered questions will receive 0 points.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                viewModel.submitTest { testIdResult ->
                                    onTestSubmitted(testIdResult)
                                }
                            },
                            enabled = !uiState.isSubmitting
                        ) {
                            if (uiState.isSubmitting) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text("Confirm & Submit")
                            }
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { viewModel.dismissSubmitConfirmation() }) {
                            Text("Keep Testing")
                        }
                    }
                )
            }

            // Exit Warning Dialog
            if (showExitDialog) {
                AlertDialog(
                    onDismissRequest = { showExitDialog = false },
                    title = { Text("Exit Exam?", fontWeight = FontWeight.Bold) },
                    text = {
                        Text("Your responses and time spent are saved offline. You can resume this exam anytime from the course Exam Prep screen.")
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                showExitDialog = false
                                onNavigateBack()
                            }
                        ) {
                            Text("Exit Exam")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showExitDialog = false }) {
                            Text("Resume")
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun ExamTimerChip(remainingSeconds: Int) {
    val isUrgent = remainingSeconds <= 300 // Under 5 mins
    val hours = remainingSeconds / 3600
    val minutes = (remainingSeconds % 3600) / 60
    val seconds = remainingSeconds % 60

    val timeText = if (hours > 0) {
        String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isUrgent) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Timer,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = if (isUrgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = timeText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (isUrgent) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant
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
    Surface(
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Previous Button
            OutlinedButton(
                onClick = onPrev,
                enabled = canGoPrev,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Prev", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            // Clear Button
            TextButton(
                onClick = onClear,
                enabled = hasSelectedOption,
                modifier = Modifier.weight(0.9f),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
            ) {
                Icon(imageVector = Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Clear", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            // Next, Next Section, or Submit Button
            if (canGoNext) {
                Button(
                    onClick = onNext,
                    modifier = Modifier.weight(1.2f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Next", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(imageVector = Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            } else if (hasNextSection) {
                Button(
                    onClick = onAdvanceSection,
                    modifier = Modifier.weight(1.3f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Next Sec", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(imageVector = Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            } else {
                Button(
                    onClick = onSubmit,
                    modifier = Modifier.weight(1.4f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Submit", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuestionPaletteBottomSheet(
    testWithQuestions: org.opened.app.core.database.model.MockTestWithQuestions?,
    currentIndex: Int,
    useNtaStates: Boolean = true,
    strictSectionTimers: Boolean = false,
    activeSectionName: String = "",
    paletteCounts: Map<QuestionPaletteState, Int> = emptyMap(),
    onSelectQuestion: (Int) -> Unit,
    onDismiss: () -> Unit,
    onSubmitClick: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val questions = testWithQuestions?.questions.orEmpty()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Question Palette (${questions.size})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (strictSectionTimers && activeSectionName.isNotBlank()) {
                        Text(
                            text = "Locked to active section: $activeSectionName",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Button(
                    onClick = onSubmitClick,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Submit Exam")
                }
            }

            // Legend Row
            NtaPaletteLegendRow(
                useNtaStates = useNtaStates,
                counts = paletteCounts
            )

            // Grid of Question Numbers
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 44.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().height(260.dp)
            ) {
                gridItemsIndexed(questions) { index, question ->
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

                    Surface(
                        shape = CircleShape,
                        color = visual.containerColor,
                        border = visual.borderColor?.let { BorderStroke(if (isCurrent) 2.dp else 1.dp, it) },
                        modifier = Modifier
                            .size(44.dp)
                            .clickable(enabled = !isLockedOther) { onSelectQuestion(index) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.Bold,
                                color = visual.contentColor
                            )
                            if (visual.showAnsweredDot) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 3.dp)
                                        .size(6.dp)
                                        .background(Color(0xFF16A34A), CircleShape)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
