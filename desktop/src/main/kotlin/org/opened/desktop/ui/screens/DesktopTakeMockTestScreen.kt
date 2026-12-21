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
fun DesktopTakeMockTestScreen(
    testId: String,
    onNavigateBack: () -> Unit,
    onTestSubmitted: (String) -> Unit,
    viewModel: TakeMockTestViewModel = openEdViewModel()
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val layoutController = LocalDesktopLayoutController.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val generationProgress by viewModel.generationProgress.collectAsStateWithLifecycle()
    var showExitDialog by remember { mutableStateOf(false) }
    var questionPendingReport by remember { mutableStateOf<MockTestQuestionEntity?>(null) }
    var showNavigator by rememberSaveable { mutableStateOf(true) }
    var showScratchpad by rememberSaveable { mutableStateOf(false) }
    var hideTimer by rememberSaveable { mutableStateOf(false) }
    var showViewMenu by remember { mutableStateOf(false) }
    var showShortcutsDialog by remember { mutableStateOf(false) }
    var isScratchpadFocused by remember { mutableStateOf(false) }
    var scratchpadText by rememberSaveable(testId) { mutableStateOf("") }
    val examFocusRequester = remember { FocusRequester() }
    val snackbarHostState = remember { SnackbarHostState() }
    val copyToClipboard = rememberPlatformCopyFeedback()

    LaunchedEffect(uiState.actionMessage) {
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
            if (!layoutController.isWindowHostTransitioning()) {
                viewModel.checkpointProgress()
                viewModel.cancelGeneration()
            }
        }
    }

    val handleBack = {
        if (uiState.isGeneratingQuestions) {
            viewModel.cancelGeneration()
            onNavigateBack()
        } else {
            showExitDialog = true
        }
    }

    LaunchedEffect(uiState.currentQuestion != null && !uiState.isIncompleteGeneration) {
        if (uiState.currentQuestion != null && !uiState.isIncompleteGeneration) {
            runCatching { examFocusRequester.requestFocus() }
        }
    }

    PlatformBackHandler(onBack = handleBack)

    val activeQuestion = uiState.currentQuestion
    val hasModalOpen = uiState.showSubmitConfirmDialog || showExitDialog || questionPendingReport != null

    LaunchedEffect(
        activeQuestion != null && !uiState.isIncompleteGeneration,
        showViewMenu,
        showShortcutsDialog,
        hasModalOpen,
        layoutController.isWindowFullscreen
    ) {
        if (activeQuestion != null && !uiState.isIncompleteGeneration &&
            !showViewMenu && !showShortcutsDialog && !hasModalOpen
        ) {
            runCatching { examFocusRequester.requestFocus() }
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
                .focusRequester(examFocusRequester)
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (handleDesktopFontZoomKeyEvent(event, layoutController.examFontScale, layoutController.onSetExamFontScale)) {
                        return@onPreviewKeyEvent true
                    }
                    if (event.type != KeyEventType.KeyUp) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.Escape -> when {
                            showViewMenu -> {
                                showViewMenu = false
                                true
                            }
                            showShortcutsDialog -> {
                                showShortcutsDialog = false
                                true
                            }
                            !hasModalOpen && layoutController.isWindowFullscreen -> {
                                layoutController.onSetWindowFullscreen(false)
                                true
                            }
                            !hasModalOpen -> {
                                handleBack()
                                true
                            }
                            else -> false
                        }
                        else -> {
                            val canTogglePauseKey = activeQuestion != null &&
                                !uiState.isIncompleteGeneration &&
                                !uiState.isGeneratingQuestions &&
                                !isScratchpadFocused &&
                                !hasModalOpen &&
                                !showShortcutsDialog &&
                                !showViewMenu &&
                                event.isShiftPressed &&
                                !event.isCtrlPressed &&
                                !event.isMetaPressed &&
                                !event.isAltPressed &&
                                event.key == Key.P
                            if (canTogglePauseKey) {
                                viewModel.togglePause()
                                return@onPreviewKeyEvent true
                            }
                            val allowExamKeys = activeQuestion != null &&
                                !uiState.isPaused &&
                                !uiState.isIncompleteGeneration &&
                                !uiState.isGeneratingQuestions &&
                                !isScratchpadFocused &&
                                !hasModalOpen &&
                                !showShortcutsDialog &&
                                !showViewMenu &&
                                !event.isCtrlPressed &&
                                !event.isMetaPressed &&
                                !event.isAltPressed &&
                                !event.isShiftPressed
                            if (!allowExamKeys) return@onPreviewKeyEvent false
                            when (event.key) {
                                Key.N, Key.DirectionRight -> if (uiState.nextAccessibleIndex != null) {
                                    viewModel.nextQuestion()
                                    true
                                } else false
                                Key.P, Key.DirectionLeft -> if (uiState.prevAccessibleIndex != null) {
                                    viewModel.prevQuestion()
                                    true
                                } else false
                                Key.F -> {
                                    viewModel.toggleFlag()
                                    true
                                }
                                Key.One, Key.NumPad1 -> if (activeQuestion.optionsList.isNotEmpty()) {
                                    viewModel.selectOption(0)
                                    true
                                } else false
                                Key.Two, Key.NumPad2 -> if (activeQuestion.optionsList.size > 1) {
                                    viewModel.selectOption(1)
                                    true
                                } else false
                                Key.Three, Key.NumPad3 -> if (activeQuestion.optionsList.size > 2) {
                                    viewModel.selectOption(2)
                                    true
                                } else false
                                Key.Four, Key.NumPad4 -> if (activeQuestion.optionsList.size > 3) {
                                    viewModel.selectOption(3)
                                    true
                                } else false
                                else -> false
                            }
                        }
                    }
                }
        ) {
            AppTopBar(
                title = uiState.testWithQuestions?.test?.title ?: "Mock Examination",
                subtitle = if (uiState.totalQuestions > 0) {
                    "Q${uiState.currentQuestionIndex + 1} / ${uiState.totalQuestions} • ${uiState.answeredCount} answered • ${uiState.flaggedCount} flagged"
                } else null,
                onNavigateBack = handleBack,
                actions = {
                    if (uiState.currentQuestion != null && !uiState.isIncompleteGeneration) {
                        val isCriticalTime = uiState.remainingSeconds < 120
                        val timerVisible = isCriticalTime || !hideTimer
                        val timerColor = when {
                            uiState.isPaused -> colors.warning
                            isCriticalTime -> colors.danger
                            hideTimer -> colors.textMuted
                            else -> colors.primary
                        }
                        Box(
                            modifier = Modifier
                                .heightIn(min = AppTheme.sizes.minTouchTarget)
                                .clip(MaterialTheme.shapes.small)
                                .clickable(enabled = !isCriticalTime) {
                                    hideTimer = !hideTimer
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = timerColor.copy(alpha = if (hideTimer && !isCriticalTime && !uiState.isPaused) 0.10f else 0.14f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = when {
                                            uiState.isPaused -> Icons.Default.Pause
                                            timerVisible -> Icons.Default.Timer
                                            else -> Icons.Default.VisibilityOff
                                        },
                                        contentDescription = when {
                                            uiState.isPaused -> "Timer paused"
                                            timerVisible -> "Click to hide timer"
                                            else -> "Click to show timer"
                                        },
                                        tint = timerColor,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = when {
                                            uiState.isPaused && timerVisible -> "Paused • ${formatRemainingClock(uiState.remainingSeconds)}"
                                            uiState.isPaused -> "Paused"
                                            timerVisible -> formatRemainingClock(uiState.remainingSeconds)
                                            else -> "Timer hidden"
                                        },
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = timerColor
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(spacing.xs))
                        AppButton(
                            text = if (uiState.isPaused) "Resume" else "Pause",
                            onClick = { viewModel.togglePause() },
                            leadingIcon = if (uiState.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            variant = if (uiState.isPaused) AppButtonVariant.PRIMARY else AppButtonVariant.OUTLINED,
                            compactHeight = true
                        )
                        Spacer(modifier = Modifier.width(spacing.xs))
                        Box {
                            AppButton(
                                text = "Aa ${formatTextScalePercent(layoutController.examFontScale)}",
                                onClick = { showViewMenu = !showViewMenu },
                                leadingIcon = Icons.Default.FormatSize,
                                variant = if (showViewMenu) AppButtonVariant.TONAL else AppButtonVariant.OUTLINED,
                                compactHeight = true
                            )
                            DropdownMenu(
                                expanded = showViewMenu,
                                onDismissRequest = { showViewMenu = false },
                                containerColor = colors.surface
                            ) {
                                ExamViewSettingsPopoverContent(
                                    selectedWidth = layoutController.examWidthPreset,
                                    selectedFontScale = layoutController.examFontScale,
                                    defaultFullscreen = layoutController.examDefaultFullscreen,
                                    isFullscreen = layoutController.isWindowFullscreen,
                                    hideTimer = hideTimer,
                                    canHideTimer = !isCriticalTime,
                                    onSelectWidth = layoutController.onSetExamWidthPreset,
                                    onSelectFontScale = layoutController.onSetExamFontScale,
                                    onToggleDefaultFullscreen = {
                                        layoutController.onSetExamDefaultFullscreen(!layoutController.examDefaultFullscreen)
                                    },
                                    onToggleFullscreen = {
                                        showViewMenu = false
                                        layoutController.onToggleWindowFullscreen()
                                    },
                                    onToggleTimer = {
                                        if (!isCriticalTime) hideTimer = !hideTimer
                                    }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(spacing.xs))
                        AppButton(
                            text = "Scratchpad",
                            onClick = { showScratchpad = !showScratchpad },
                            leadingIcon = Icons.Default.EditNote,
                            variant = if (showScratchpad) AppButtonVariant.TONAL else AppButtonVariant.OUTLINED,
                            enabled = !uiState.isPaused,
                            compactHeight = true
                        )
                        Spacer(modifier = Modifier.width(spacing.xs))
                        AppButton(
                            text = "Navigator",
                            onClick = { showNavigator = !showNavigator },
                            leadingIcon = Icons.AutoMirrored.Filled.MenuOpen,
                            variant = if (showNavigator) AppButtonVariant.TONAL else AppButtonVariant.OUTLINED,
                            enabled = !uiState.isPaused,
                            compactHeight = true
                        )
                        AppIconButton(
                            icon = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = "Exam Keyboard Shortcuts",
                            tint = colors.textMuted,
                            onClick = { showShortcutsDialog = true }
                        )
                        AppButton(
                            text = "Submit",
                            onClick = { viewModel.showSubmitConfirmation() },
                            compactHeight = true
                        )
                    }
                    if (layoutController.isWindowFullscreen) {
                        Spacer(modifier = Modifier.width(spacing.xs))
                        AppIconButton(
                            icon = Icons.Default.Minimize,
                            contentDescription = "Minimize Window",
                            tint = colors.textMuted,
                            onClick = layoutController.onMinimizeWindow
                        )
                        AppButton(
                            text = "Exit Full Screen",
                            onClick = { layoutController.onSetWindowFullscreen(false) },
                            leadingIcon = Icons.Default.FullscreenExit,
                            variant = AppButtonVariant.OUTLINED,
                            compactHeight = true
                        )
                    } else {
                        AppIconButton(
                            icon = Icons.Default.Fullscreen,
                            contentDescription = "Real Exam Full Screen (F11)",
                            tint = colors.textMuted,
                            onClick = layoutController.onToggleWindowFullscreen
                        )
                    }
                }
            )

            val question = uiState.currentQuestion
            val allQuestions = uiState.testWithQuestions?.questions.orEmpty()

            when {
                uiState.isGeneratingQuestions -> {
                    DesktopGenerationStateBox(
                        title = "Generating Exam Questions...",
                        subtitle = uiState.generationProgressText.ifBlank { "Synthesizing questions and solutions..." },
                        generationProgress = generationProgress,
                        onCancel = { viewModel.cancelGeneration(); onNavigateBack() }
                    )
                }
                uiState.isLoading && question == null && uiState.errorMessage == null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                question == null || uiState.isIncompleteGeneration -> {
                    val savedCount = uiState.totalQuestions
                    val targetCount = uiState.targetQuestionCount.coerceAtLeast(savedCount)
                    val isPartial = uiState.isIncompleteGeneration && savedCount > 0
                    EmptyState(
                        icon = Icons.Default.AutoAwesome,
                        title = if (isPartial) "Incomplete Exam ($savedCount/$targetCount)" else "Questions Not Generated",
                        description = uiState.errorMessage ?: if (isPartial) {
                            "$savedCount of $targetCount questions saved. Generate the remaining ${targetCount - savedCount}."
                        } else {
                            "Generate the question bank for this mock exam."
                        },
                        actionLabel = if (isPartial) "Resume (${targetCount - savedCount} left)" else "Generate Questions",
                        actionIcon = Icons.Default.AutoAwesome,
                        onAction = { viewModel.generateMissingQuestions() },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                uiState.isPaused -> {
                    ExamPausedOverlay(
                        remainingSeconds = uiState.remainingSeconds,
                        answeredCount = uiState.answeredCount,
                        totalQuestions = uiState.totalQuestions,
                        flaggedCount = uiState.flaggedCount,
                        hideTimer = hideTimer,
                        onResume = { viewModel.resumeTest() },
                        onSaveAndExit = { viewModel.pauseAndExit(onNavigateBack) },
                        onSubmit = { viewModel.showSubmitConfirmation() },
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                }
                else -> {
                    Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        ExamSectionStripBar(
                            sectionNames = uiState.sectionNames,
                            activeSectionIndex = uiState.activeSectionIndex,
                            onSelectSection = { viewModel.selectSection(it) }
                        )

                        val baseDensity = LocalDensity.current
                        val examDensity = remember(baseDensity, layoutController.examFontScale) {
                            Density(
                                density = baseDensity.density,
                                fontScale = baseDensity.fontScale * layoutController.examFontScale
                            )
                        }
                        val examMaxWidth = layoutController.examWidthPreset.maxWidthDp

                        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                CompositionLocalProvider(LocalDensity provides examDensity) {
                                    Box(
                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                        contentAlignment = Alignment.TopCenter
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .then(
                                                    if (examMaxWidth != null) {
                                                        Modifier.widthIn(max = examMaxWidth)
                                                    } else {
                                                        Modifier.fillMaxWidth()
                                                    }
                                                )
                                                .fillMaxSize()
                                                .verticalScroll(rememberScrollState())
                                                .padding(spacing.xl),
                                            verticalArrangement = Arrangement.spacedBy(spacing.md)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                                    AppBadge(text = "Q${uiState.currentQuestionIndex + 1} / ${uiState.totalQuestions}")
                                                    if (question.topic.isNotBlank()) {
                                                        AppBadge(text = question.topic, color = colors.secondary)
                                                    }
                                                    if (question.sectionName.isNotBlank() || question.negativeMarks > 0f || question.positiveMarks != 1.0f) {
                                                        val markTag = if (question.negativeMarks > 0f) {
                                                            "+${formatExamMarksShort(question.positiveMarks)}/-${formatExamMarksShort(question.negativeMarks)}"
                                                        } else {
                                                            "+${formatExamMarksShort(question.positiveMarks)}"
                                                        }
                                                        val secText = if (question.sectionName.isNotBlank()) "${question.sectionName} ($markTag)" else markTag
                                                        AppBadge(text = secText)
                                                    }
                                                    if (question.isMultiSelect) {
                                                        AppBadge(text = "Multi-Select", color = colors.warning)
                                                    }
                                                }

                                                Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                                    AppButton(
                                                        text = if (question.isFlagged) "Flagged" else "Flag",
                                                        onClick = { viewModel.toggleFlag() },
                                                        variant = if (question.isFlagged) AppButtonVariant.TONAL else AppButtonVariant.OUTLINED,
                                                        leadingIcon = if (question.isFlagged) Icons.Default.Flag else Icons.Default.OutlinedFlag,
                                                        compactHeight = true
                                                    )
                                                    val isThisRegen = uiState.regeneratingQuestionId == question.id
                                                    AppButton(
                                                        text = if (isThisRegen) "Replacing..." else "Report",
                                                        onClick = { questionPendingReport = question },
                                                        variant = AppButtonVariant.DESTRUCTIVE,
                                                        leadingIcon = Icons.Default.AutoFixHigh,
                                                        enabled = uiState.regeneratingQuestionId == null,
                                                        loading = isThisRegen,
                                                        compactHeight = true
                                                    )
                                                }
                                            }

                                            AppCard(modifier = Modifier.fillMaxWidth()) {
                                                RichMarkdownRenderer(
                                                    markdown = sanitizeDisplayExamText(question.questionText),
                                                    onChapterClick = {}
                                                )
                                            }

                                            val selectedIndices = question.effectiveSelectedIndices.toSet()
                                            question.optionsList.forEachIndexed { idx, optText ->
                                                val isSelected = idx in selectedIndices
                                                val letter = ('A' + idx).toString()
                                                AppCard(
                                                    onClick = { viewModel.selectOption(idx) },
                                                    selected = isSelected,
                                                    contentPadding = PaddingValues(spacing.md),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Surface(
                                                            shape = if (question.isMultiSelect) RoundedCornerShape(6.dp) else CircleShape,
                                                            color = if (isSelected) colors.primary else colors.surfaceSubtle,
                                                            border = if (question.isMultiSelect && !isSelected && !colors.isBorderless) {
                                                                BorderStroke(1.dp, colors.borderStrong)
                                                            } else null,
                                                            modifier = Modifier.size(28.dp)
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                if (question.isMultiSelect && isSelected) {
                                                                    Icon(Icons.Default.Check, contentDescription = "Selected", tint = colors.onPrimary, modifier = Modifier.size(16.dp))
                                                                } else {
                                                                    Text(letter, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = if (isSelected) colors.onPrimary else colors.textPrimary)
                                                                }
                                                            }
                                                        }
                                                        Spacer(modifier = Modifier.width(spacing.sm))
                                                        Box(modifier = Modifier.weight(1f)) {
                                                            RichMarkdownRenderer(
                                                                markdown = sanitizeDisplayExamText(optText),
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

                                if (!colors.isBorderless) {
                                    HorizontalDivider(thickness = 1.dp, color = colors.border)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(colors.header)
                                        .padding(horizontal = spacing.xl, vertical = spacing.xs),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                        AppButton(
                                            text = "Previous",
                                            onClick = { viewModel.prevQuestion() },
                                            variant = AppButtonVariant.OUTLINED,
                                            leadingIcon = Icons.AutoMirrored.Filled.ArrowBack,
                                            enabled = uiState.prevAccessibleIndex != null
                                        )
                                        AppButton(
                                            text = "Clear",
                                            onClick = { viewModel.clearCurrentAnswer() },
                                            variant = AppButtonVariant.GHOST,
                                            enabled = question.isAnswered
                                        )
                                    }

                                    if (uiState.nextAccessibleIndex != null) {
                                        AppButton(
                                            text = "Next Question",
                                            onClick = { viewModel.nextQuestion() },
                                            trailingIcon = Icons.AutoMirrored.Filled.ArrowForward
                                        )
                                    } else {
                                        AppButton(
                                            text = "Submit Exam",
                                            onClick = { viewModel.showSubmitConfirmation() },
                                            leadingIcon = Icons.Default.CheckCircle
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(visible = showScratchpad) {
                                Row(modifier = Modifier.fillMaxHeight()) {
                                    if (!colors.isBorderless) {
                                        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(colors.border))
                                    }
                                    DesktopExamScratchpadSidebar(
                                        text = scratchpadText,
                                        onTextChange = { scratchpadText = it },
                                        onCopy = {
                                            copyToClipboard("Exam Scratchpad", scratchpadText, "Scratchpad copied")
                                        },
                                        onClear = { scratchpadText = "" },
                                        onFocusChanged = { isScratchpadFocused = it },
                                        onClose = { showScratchpad = false }
                                    )
                                }
                            }

                            AnimatedVisibility(visible = showNavigator) {
                                Row(modifier = Modifier.fillMaxHeight()) {
                                    if (!colors.isBorderless) {
                                        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(colors.border))
                                    }
                                    DesktopQuestionPaletteSidebar(
                                        questions = allQuestions,
                                        currentIndex = uiState.currentQuestionIndex,
                                        useNtaStates = uiState.useNtaPaletteStates,
                                        paletteCounts = uiState.paletteStateCounts(),
                                        onSelectQuestion = { viewModel.selectQuestion(it) },
                                        onSubmit = { viewModel.showSubmitConfirmation() }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiState.showSubmitConfirmDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissSubmitConfirmation() },
            title = { Text("Submit Mock Exam?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
            text = {
                Text("Answered ${uiState.answeredCount} of ${uiState.totalQuestions} (${uiState.flaggedCount} flagged). Submit now?", style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
            },
            confirmButton = {
                AppButton(
                    text = if (uiState.isSubmitting) "Submitting..." else "Submit",
                    onClick = { viewModel.submitTest(onTestSubmitted) },
                    loading = uiState.isSubmitting
                )
            },
            dismissButton = {
                AppButton(text = "Continue", onClick = { viewModel.dismissSubmitConfirmation() }, variant = AppButtonVariant.GHOST)
            }
        )
    }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text("Pause & Exit?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
            text = { Text("Your progress is saved. You can resume anytime.", style = MaterialTheme.typography.bodySmall, color = colors.textMuted) },
            confirmButton = { AppButton(text = "Exit", onClick = { showExitDialog = false; viewModel.pauseAndExit(onNavigateBack) }) },
            dismissButton = { AppButton(text = "Stay", onClick = { showExitDialog = false }, variant = AppButtonVariant.GHOST) }
        )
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

    if (showShortcutsDialog) {
        ExamShortcutsHelpDialog(
            onDismiss = { showShortcutsDialog = false }
        )
    }
}

@Composable
private fun ExamViewSettingsPopoverContent(
    selectedWidth: ExamWidthPreset,
    selectedFontScale: Float,
    defaultFullscreen: Boolean,
    isFullscreen: Boolean,
    hideTimer: Boolean,
    canHideTimer: Boolean,
    onSelectWidth: (ExamWidthPreset) -> Unit,
    onSelectFontScale: (Float) -> Unit,
    onToggleDefaultFullscreen: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onToggleTimer: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val widthOptions = remember {
        ExamWidthPreset.entries.map { preset ->
            val shortLabel = when (preset) {
                ExamWidthPreset.FOCUSED -> "Focused"
                ExamWidthPreset.BALANCED -> "Wide"
                ExamWidthPreset.FULL -> "Full"
            }
            SelectionChipOption(preset, shortLabel)
        }
    }

    Column(
        modifier = Modifier
            .width(340.dp)
            .padding(horizontal = spacing.md, vertical = spacing.sm),
        verticalArrangement = Arrangement.spacedBy(spacing.sm)
    ) {
        Text(
            text = "Question Column Width",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        SelectionChips(
            options = widthOptions,
            isSelected = { it == selectedWidth },
            onSelect = onSelectWidth,
            showCheckWhenSelected = false
        )

        DesktopTextSizeSection(
            title = "Exam Text Size",
            selectedFontScale = selectedFontScale,
            onSelectFontScale = onSelectFontScale
        )

        if (!colors.isBorderless) {
            HorizontalDivider(color = colors.border)
        }

        ExamPopoverSwitchRow(
            label = "Real Exam Full Screen (F11)",
            checked = isFullscreen,
            onToggle = onToggleFullscreen
        )
        ExamPopoverSwitchRow(
            label = "Auto Full-Screen on Exam Start",
            checked = defaultFullscreen,
            onToggle = onToggleDefaultFullscreen
        )
        ExamPopoverSwitchRow(
            label = if (canHideTimer) "Hide Countdown Timer" else "Timer Locked (< 2 min left)",
            checked = if (canHideTimer) hideTimer else false,
            enabled = canHideTimer,
            onToggle = onToggleTimer
        )
    }
}

@Composable
private fun ExamPopoverSwitchRow(
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    onToggle: () -> Unit
) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppTheme.sizes.minTouchTarget)
            .clickable(enabled = enabled, onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = if (enabled) colors.textPrimary else colors.textMuted,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = { if (enabled) onToggle() }
        )
    }
}

@Composable
private fun DesktopExamScratchpadSidebar(
    text: String,
    onTextChange: (String) -> Unit,
    onCopy: () -> Unit,
    onClear: () -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    onClose: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    Column(
        modifier = Modifier
            .width(300.dp)
            .fillMaxHeight()
            .background(colors.sidebar)
            .padding(spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.xs)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SectionHeader(title = "Scratchpad", modifier = Modifier.weight(1f))
            Row {
                AppIconButton(
                    icon = Icons.Default.ContentCopy,
                    contentDescription = "Copy Scratchpad",
                    tint = colors.textMuted,
                    enabled = text.isNotBlank(),
                    onClick = onCopy
                )
                AppIconButton(
                    icon = Icons.Default.DeleteOutline,
                    contentDescription = "Clear Scratchpad",
                    tint = colors.textMuted,
                    enabled = text.isNotBlank(),
                    onClick = onClear
                )
                AppIconButton(
                    icon = Icons.Default.Close,
                    contentDescription = "Close Scratchpad",
                    tint = colors.textMuted,
                    onClick = onClose
                )
            }
        }
        Text(
            text = "Private rough work for formulas & eliminations (kept during this attempt).",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textMuted
        )
        AppTextField(
            value = text,
            onValueChange = onTextChange,
            placeholder = "Type formulas, reasoning steps, or eliminations...",
            singleLine = false,
            minLines = 12,
            maxLines = 40,
            showClearButton = false,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .onFocusChanged { onFocusChanged(it.isFocused) }
        )
    }
}

@Composable
private fun ExamShortcutsHelpDialog(
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val shortcuts = remember {
        listOf(
            "Next Question" to "N  or  Right Arrow",
            "Previous Question" to "P  or  Left Arrow",
            "Select Option A–D" to "1, 2, 3, 4",
            "Flag / Unflag Question" to "F",
            "Pause / Resume Exam" to "Shift + P",
            "Increase / Decrease Text Size" to "Ctrl + / Ctrl −",
            "Reset Text Size" to "Ctrl 0",
            "Full Screen Mode" to "F11",
            "Exit Full Screen" to "F11  or  Esc",
            "Pause & Exit Exam" to "Esc (when windowed)"
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Exam Keyboard Shortcuts",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Text(
                    text = "Shortcuts pause automatically while typing in the Scratchpad or any dialog.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
                Spacer(modifier = Modifier.height(spacing.xs))
                shortcuts.forEach { (action, keys) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = action,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary
                        )
                        AppBadge(text = keys, color = colors.primary)
                    }
                }
            }
        },
        confirmButton = {
            AppButton(text = "Done", onClick = onDismiss)
        }
    )
}

@Composable
private fun DesktopGenerationStateBox(
    title: String,
    subtitle: String,
    generationProgress: GenerationProgress = GenerationProgress(),
    onCancel: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AppCard(modifier = Modifier.width(420.dp), contentPadding = PaddingValues(spacing.xl)) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                CircularProgressIndicator()
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                if (generationProgress.total > 0) {
                    val countLabel = if (generationProgress.attempt > 1) {
                        "${generationProgress.done}/${generationProgress.total} (Attempt ${generationProgress.attempt})"
                    } else {
                        "${generationProgress.done}/${generationProgress.total}"
                    }
                    Text(countLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = colors.primary)
                    LinearProgressIndicator(
                        progress = { (generationProgress.done.toFloat() / generationProgress.total.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(
                    generationProgress.status.ifBlank { subtitle },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
                AppButton(text = "Cancel", onClick = onCancel, variant = AppButtonVariant.DESTRUCTIVE)
            }
        }
    }
}

@Composable
private fun DesktopQuestionPaletteSidebar(
    questions: List<MockTestQuestionEntity>,
    currentIndex: Int,
    useNtaStates: Boolean = true,
    paletteCounts: Map<QuestionPaletteState, Int> = emptyMap(),
    onSelectQuestion: (Int) -> Unit,
    onSubmit: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    Column(
        modifier = Modifier
            .width(280.dp)
            .fillMaxHeight()
            .background(colors.sidebar)
            .padding(spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.sm)
    ) {
        SectionHeader(title = "Navigator", count = questions.size)

        NtaPaletteLegendRow(useNtaStates = useNtaStates, counts = paletteCounts)

        if (!colors.isBorderless) {
            HorizontalDivider(thickness = 1.dp, color = colors.border)
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            itemsIndexed(questions, key = { _, q -> q.id }) { idx, q ->
                val isCurrent = idx == currentIndex
                val palState = ExamPatternCatalog.resolvePaletteState(q)
                val visual = paletteStateVisualStyle(
                    state = palState,
                    useNtaStates = useNtaStates,
                    isCurrent = isCurrent
                )
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onSelectQuestion(idx) },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier.size(40.dp),
                        shape = MaterialTheme.shapes.small,
                        color = visual.containerColor,
                        border = if (colors.isBorderless && !isCurrent) {
                            null
                        } else {
                            BorderStroke(
                                width = if (isCurrent) 2.dp else 1.dp,
                                color = visual.borderColor ?: colors.border
                            )
                        }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = visual.contentColor
                            )
                            if (visual.showAnsweredDot) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 3.dp)
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(colors.success)
                                )
                            }
                        }
                    }
                }
            }
        }

        AppButton(
            text = "Finish & Submit",
            onClick = onSubmit,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

