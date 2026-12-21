package org.opened.app.ui.codeprep

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.opened.app.core.codeprep.CodePrepCatalog
import org.opened.app.core.codeprep.CodePrepTopicPreset
import org.opened.app.core.database.entity.CodePrepCategory
import org.opened.app.core.database.entity.CodePrepQuestionEntity
import org.opened.app.core.database.entity.CodePrepSetEntity
import org.opened.app.core.database.entity.CodePrepValidationFeedback
import org.opened.app.core.database.entity.CodePrepValidationStatus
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
import org.opened.app.ui.platform.PlatformBackHandler
import org.opened.app.ui.platform.openEdViewModel
import org.opened.app.ui.theme.AppTheme
import org.opened.app.ui.theme.CodeBorderDark
import org.opened.app.ui.theme.CodeCursorDark
import org.opened.app.ui.theme.CodeHeaderDark
import org.opened.app.ui.theme.CodeLineNumberDark
import org.opened.app.ui.theme.CodeSurfaceDark
import org.opened.app.ui.theme.CodeTextDark
import org.opened.app.ui.theme.CodeBackgroundDark

enum class CodePrepMobileTab(val label: String) {
    PROBLEM("Problem"),
    EDITOR("Editor"),
    FEEDBACK("Feedback")
}

private val codePrepQuickSymbolKeys: List<Pair<String, String?>> = listOf(
    "Tab" to null,
    "{" to "{",
    "}" to "}",
    "(" to "(",
    ")" to ")",
    ":" to ":",
    "_" to "_",
    "[" to "[",
    "]" to "]",
    "\"" to "\"",
    "'" to "'",
    "=" to "=",
    "-" to "-",
    "#" to "#",
    ";" to ";",
    "." to ".",
    "<" to "<",
    ">" to ">",
    "|" to "|"
)

fun insertEditorSnippet(
    current: TextFieldValue,
    snippet: String
): TextFieldValue {
    val start = current.selection.start.coerceIn(0, current.text.length)
    val end = current.selection.end.coerceIn(start, current.text.length)
    val nextText = current.text.replaceRange(start, end, snippet)
    val nextCursor = start + snippet.length
    return TextFieldValue(text = nextText, selection = TextRange(nextCursor))
}

fun applyAutoIndentOnSoftNewline(
    previous: TextFieldValue,
    updated: TextFieldValue,
    indentSize: Int
): TextFieldValue {
    if (updated.text.length != previous.text.length + 1) return updated
    val cursor = updated.selection.start
    if (cursor <= 0 || cursor > updated.text.length) return updated
    if (updated.text[cursor - 1] != '\n') return updated

    val lineStart = updated.text.lastIndexOf('\n', cursor - 2) + 1
    val prevLinePrefix = updated.text.substring(lineStart, cursor - 1)
    val baseIndent = prevLinePrefix.takeWhile { it == ' ' }
    val trimmed = prevLinePrefix.trimEnd()
    val extraIndent = if (trimmed.endsWith("{") || trimmed.endsWith(":")) {
        " ".repeat(indentSize)
    } else ""
    val indentInsert = "$baseIndent$extraIndent"
    if (indentInsert.isEmpty()) return updated

    val nextText = updated.text.replaceRange(cursor, cursor, indentInsert)
    return TextFieldValue(text = nextText, selection = TextRange(cursor + indentInsert.length))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CodePrepHubScreen(
    isTab: Boolean = false,
    onNavigateBack: () -> Unit = {},
    onStartOrResumeSession: (String) -> Unit,
    onViewResults: (String) -> Unit,
    viewModel: CodePrepHubViewModel = openEdViewModel()
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val generationProgress by viewModel.generationProgress.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var setPendingDelete by remember { mutableStateOf<CodePrepSetEntity?>(null) }

    LaunchedEffect(Unit) {
        viewModel.loadHub()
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

    val categoryCounts = remember(uiState.allSets) {
        CodePrepCategory.entries.associateWith { cat ->
            uiState.allSets.count { it.category == cat }
        }
    }
    val visibleCategories = remember(uiState.allSets, uiState.selectedCategory) {
        CodePrepCategory.entries.filter { cat ->
            (categoryCounts[cat] ?: 0) > 0 || cat == uiState.selectedCategory
        }
    }
    val quickStartPresets = remember {
        listOf("lang_python", "lang_kotlin", "yaml_github_actions", "k8s_workloads", "tf_basics", "sql_queries")
            .mapNotNull { id -> CodePrepCatalog.presets.firstOrNull { it.id == id } }
    }

    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (!isTab) {
                AppTopBar(
                    title = "Code Prep",
                    onNavigateBack = onNavigateBack,
                    actions = {
                        if (uiState.allSets.isNotEmpty()) {
                            AppIconButton(
                                icon = Icons.Default.Add,
                                contentDescription = "New Code Prep",
                                onClick = { viewModel.openCreateDialog(preselectedCategory = uiState.selectedCategory) }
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
            when {
                uiState.isLoading && uiState.allSets.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(strokeWidth = 2.5.dp, color = colors.primary)
                    }
                }
                uiState.allSets.isEmpty() -> {
                    MobileCodePrepEmptyStudio(
                        quickPresets = quickStartPresets,
                        onNewSession = { viewModel.openCreateDialog() },
                        onQuickStart = { preset ->
                            viewModel.openCreateDialog(
                                preselectedCategory = preset.category,
                                preselectedPresetId = preset.id
                            )
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = spacing.screenHorizontal),
                        contentPadding = PaddingValues(top = spacing.sm, bottom = 76.dp),
                        verticalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        item(key = "cp_compact_summary") {
                            CompactCodePrepSummaryStrip(
                                totalSets = uiState.allSets.size,
                                completedSets = uiState.completedCount,
                                avgScore = uiState.avgScore,
                                showCreateAction = isTab,
                                onCreateClick = { viewModel.openCreateDialog(preselectedCategory = uiState.selectedCategory) }
                            )
                        }

                        if (uiState.allSets.size >= 4 || uiState.searchQuery.isNotBlank()) {
                            item(key = "cp_search") {
                                AppTextField(
                                    value = uiState.searchQuery,
                                    onValueChange = viewModel::updateSearchQuery,
                                    placeholder = "Filter code prep sets...",
                                    leadingIcon = Icons.Default.Search,
                                    showClearButton = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        item(key = "cp_categories") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CodePrepSegmentPill(
                                    label = "All (${uiState.allSets.size})",
                                    selected = uiState.selectedCategory == null,
                                    onClick = { viewModel.selectCategory(null) }
                                )
                                visibleCategories.forEach { cat ->
                                    val count = categoryCounts[cat] ?: 0
                                    val label = if (count > 0) "${cat.shortLabel} ($count)" else cat.shortLabel
                                    CodePrepSegmentPill(
                                        label = label,
                                        selected = uiState.selectedCategory == cat,
                                        onClick = { viewModel.selectCategory(cat) }
                                    )
                                }
                            }
                        }

                        if (uiState.filteredSets.isEmpty()) {
                            item(key = "cp_empty_filtered") {
                                EmptyState(
                                    icon = Icons.Default.Code,
                                    title = "No matching sets",
                                    description = "Clear your category filter or search query to view all sets.",
                                    actionLabel = "Reset Filters",
                                    onAction = {
                                        viewModel.selectCategory(null)
                                        viewModel.updateSearchQuery("")
                                    },
                                    modifier = Modifier.padding(top = spacing.lg)
                                )
                            }
                        } else {
                            items(uiState.filteredSets, key = { it.id }) { set ->
                                val savedCount = uiState.questionCounts[set.id] ?: set.totalQuestions
                                CodePrepSetCard(
                                    set = set,
                                    savedCount = savedCount,
                                    onStartOrResume = { onStartOrResumeSession(set.id) },
                                    onViewResults = { onViewResults(set.id) },
                                    onResumeGeneration = {
                                        viewModel.resumePartialGeneration(set.id) { readyId ->
                                            onStartOrResumeSession(readyId)
                                        }
                                    },
                                    onDelete = { setPendingDelete = set },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiState.showCreateDialog) {
        CreateCodePrepDialog(
            enrolledCourses = uiState.enrolledCourses,
            preselectedCourseId = uiState.preselectedCourseId,
            preselectedCategory = uiState.preselectedCategory ?: uiState.selectedCategory,
            preselectedPresetId = uiState.preselectedPresetId,
            onDismiss = viewModel::dismissCreateDialog,
            onConfirm = { pathId, title, category, topicLabel, language, difficulty, modeMix, count, customPrompt ->
                viewModel.generateCodePrepSet(
                    pathId = pathId,
                    title = title,
                    category = category,
                    topicLabel = topicLabel,
                    language = language,
                    difficulty = difficulty,
                    modeMix = modeMix,
                    totalQuestions = count,
                    customFocusPrompt = customPrompt,
                    onGenerated = { newId -> onStartOrResumeSession(newId) }
                )
            }
        )
    }

    if (uiState.isGenerating) {
        CodePrepGenerationDialog(
            progress = generationProgress,
            onCancel = viewModel::cancelGeneration
        )
    }

    setPendingDelete?.let { pending ->
        AlertDialog(
            onDismissRequest = { setPendingDelete = null },
            title = { Text("Delete Code Prep Set?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "Remove \"${pending.title}\" and all playground drafts and validation results?",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
            },
            confirmButton = {
                AppButton(
                    text = "Delete",
                    onClick = {
                        viewModel.deleteSet(pending.id)
                        setPendingDelete = null
                    },
                    variant = AppButtonVariant.DESTRUCTIVE,
                    compactHeight = true
                )
            },
            dismissButton = {
                AppButton(
                    text = "Cancel",
                    onClick = { setPendingDelete = null },
                    variant = AppButtonVariant.GHOST,
                    compactHeight = true
                )
            }
        )
    }
}

@Composable
private fun CompactCodePrepSummaryStrip(
    totalSets: Int,
    completedSets: Int,
    avgScore: Int,
    showCreateAction: Boolean,
    onCreateClick: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceSubtle,
        border = if (colors.isBorderless) null else BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.md, vertical = spacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$totalSets ${if (totalSets == 1) "set" else "sets"} · $completedSets completed",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Text(
                    text = if (completedSets > 0) "Avg score $avgScore%" else "Languages, YAML, K8s, Terraform & SQL",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (showCreateAction) {
                Spacer(modifier = Modifier.width(spacing.sm))
                AppButton(
                    text = "New Set",
                    onClick = onCreateClick,
                    leadingIcon = Icons.Default.Add,
                    compactHeight = true
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MobileCodePrepEmptyStudio(
    quickPresets: List<CodePrepTopicPreset>,
    onNewSession: () -> Unit,
    onQuickStart: (CodePrepTopicPreset) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    Box(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(spacing.lg),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            Surface(
                modifier = Modifier.size(52.dp),
                shape = MaterialTheme.shapes.medium,
                color = colors.surfaceSubtle,
                border = if (colors.isBorderless) null else BorderStroke(1.dp, colors.border)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Code,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                Text(
                    text = "Practice code & configs",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Generate coding, partial-completion, YAML, Kubernetes, Terraform, and SQL drills with validation and short explanations.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                    textAlign = TextAlign.Center
                )
            }

            AppButton(
                text = "New Code Prep",
                onClick = onNewSession,
                leadingIcon = Icons.Default.Add,
                compactHeight = true
            )

            if (quickPresets.isNotEmpty()) {
                Spacer(modifier = Modifier.height(spacing.xs))
                if (!colors.isBorderless) {
                    HorizontalDivider(color = colors.border)
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    Text(
                        text = "QUICK START",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textMuted
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickPresets.forEach { preset ->
                            CodePrepSegmentPill(
                                label = codePrepShortPresetName(preset),
                                selected = false,
                                onClick = { onQuickStart(preset) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CodePrepPlaygroundScreen(
    setId: String,
    onNavigateBack: () -> Unit,
    onSessionFinished: (String) -> Unit,
    viewModel: CodePrepPlaygroundViewModel = openEdViewModel()
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember(setId) { mutableStateOf(CodePrepMobileTab.PROBLEM) }
    var showNavigatorSheet by remember { mutableStateOf(false) }
    var wasValidating by remember { mutableStateOf(false) }
    val editorFocusRequester = remember { FocusRequester() }

    val handleExit: () -> Unit = {
        viewModel.flushDraftSynchronouslyOnExit()
        onNavigateBack()
    }

    PlatformBackHandler(enabled = true, onBack = handleExit)

    LaunchedEffect(setId) {
        viewModel.loadSession(setId)
    }

    DisposableEffect(setId) {
        onDispose { viewModel.flushDraftSynchronouslyOnExit() }
    }

    LaunchedEffect(uiState.actionMessage, uiState.errorMessage) {
        val msg = uiState.actionMessage ?: uiState.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    val activeQuestion = uiState.currentQuestion
    val activeFeedback = uiState.currentFeedback
    val activeSet = uiState.setWithQuestions?.set

    LaunchedEffect(uiState.isValidating, activeFeedback) {
        if (wasValidating && !uiState.isValidating && activeFeedback != null) {
            selectedTab = CodePrepMobileTab.FEEDBACK
        }
        wasValidating = uiState.isValidating
    }

    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AppTopBar(
                title = activeSet?.title ?: "Code Prep",
                subtitle = if (uiState.totalQuestions > 0) {
                    "Q${uiState.currentQuestionIndex + 1}/${uiState.totalQuestions} • ${uiState.passedCount} passed • ${formatCodePrepClock(uiState.elapsedSeconds)}"
                } else null,
                onNavigateBack = handleExit,
                actions = {
                    if (activeQuestion != null) {
                        AppIconButton(
                            icon = Icons.Default.GridView,
                            contentDescription = "Question Navigator",
                            onClick = { showNavigatorSheet = true }
                        )
                        AppButton(
                            text = if (uiState.isFinishing) "..." else "Finish",
                            onClick = { viewModel.finishSession(onSessionFinished) },
                            loading = uiState.isFinishing,
                            compactHeight = true
                        )
                        Spacer(modifier = Modifier.width(spacing.xs))
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .background(colors.background)
        ) {
            when {
                uiState.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = colors.primary)
                    }
                }
                activeQuestion == null -> {
                    EmptyState(
                        icon = Icons.Default.Code,
                        title = "Session Not Available",
                        description = uiState.errorMessage ?: "Unable to load this Code Prep session.",
                        actionLabel = "Back to Hub",
                        onAction = handleExit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
                    CodePrepMobileTabBar(
                        selectedTab = selectedTab,
                        feedback = activeFeedback,
                        onSelectTab = { selectedTab = it }
                    )

                    if (!colors.isBorderless) {
                        HorizontalDivider(color = colors.border)
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        when (selectedTab) {
                            CodePrepMobileTab.PROBLEM -> {
                                MobileCodePrepProblemTab(
                                    question = activeQuestion,
                                    showHint = activeQuestion.id in uiState.showHintForQuestionIds,
                                    onToggleHint = viewModel::toggleHintForCurrentQuestion,
                                    onRevealSolution = viewModel::revealSolution,
                                    onLoadSolutionToEditor = {
                                        viewModel.loadSolutionIntoEditor()
                                        selectedTab = CodePrepMobileTab.EDITOR
                                    },
                                    onOpenEditor = {
                                        selectedTab = CodePrepMobileTab.EDITOR
                                    }
                                )
                            }
                            CodePrepMobileTab.EDITOR -> {
                                MobileCodePrepEditorTab(
                                    uiState = uiState,
                                    question = activeQuestion,
                                    showHint = activeQuestion.id in uiState.showHintForQuestionIds,
                                    editorFocusRequester = editorFocusRequester,
                                    onCodeChange = viewModel::updateEditorCode,
                                    onResetStarter = viewModel::resetCurrentStarterCode,
                                    onToggleLocalSandbox = viewModel::setUseLocalSandbox,
                                    onRevealSolution = viewModel::revealSolution,
                                    onRegenerateQuestion = viewModel::regenerateCurrentQuestion,
                                    onValidate = viewModel::validateCurrentQuestion
                                )
                            }
                            CodePrepMobileTab.FEEDBACK -> {
                                MobileCodePrepFeedbackTab(
                                    question = activeQuestion,
                                    feedback = activeFeedback,
                                    hasNext = uiState.hasNext,
                                    onRetryFocus = {
                                        selectedTab = CodePrepMobileTab.EDITOR
                                        runCatching { editorFocusRequester.requestFocus() }
                                    },
                                    onGoToEditor = {
                                        selectedTab = CodePrepMobileTab.EDITOR
                                    },
                                    onNextQuestion = {
                                        viewModel.nextQuestion()
                                        selectedTab = CodePrepMobileTab.PROBLEM
                                    },
                                    onRevealSolution = viewModel::revealSolution,
                                    onLoadSolutionToEditor = {
                                        viewModel.loadSolutionIntoEditor()
                                        selectedTab = CodePrepMobileTab.EDITOR
                                    }
                                )
                            }
                        }
                    }

                    if (!colors.isBorderless) {
                        HorizontalDivider(color = colors.border)
                    }

                    MobileCodePrepBottomActionBar(
                        hasPrev = uiState.hasPrev,
                        hasNext = uiState.hasNext,
                        isValidating = uiState.isValidating,
                        isRegenerating = uiState.isRegeneratingQuestion,
                        isFinishing = uiState.isFinishing,
                        onPrev = {
                            viewModel.prevQuestion()
                            selectedTab = CodePrepMobileTab.PROBLEM
                        },
                        onValidate = viewModel::validateCurrentQuestion,
                        onNext = {
                            viewModel.nextQuestion()
                            selectedTab = CodePrepMobileTab.PROBLEM
                        },
                        onFinish = { viewModel.finishSession(onSessionFinished) }
                    )
                }
            }
        }
    }

    if (showNavigatorSheet && activeQuestion != null) {
        ModalBottomSheet(
            onDismissRequest = { showNavigatorSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = spacing.lg, vertical = spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                SectionHeader(title = "Challenges", count = uiState.questions.size)
                Text(
                    text = "Green: Passed • Blue: Assisted • Red: Needs Work",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )

                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    itemsIndexed(uiState.questions, key = { _, q -> q.id }) { idx, q ->
                        val isCurrent = idx == uiState.currentQuestionIndex
                        val bg = when (q.validationStatus) {
                            CodePrepValidationStatus.PASSED -> colors.successSoft
                            CodePrepValidationStatus.ASSISTED -> colors.infoSoft
                            CodePrepValidationStatus.FAILED -> colors.dangerSoft
                            CodePrepValidationStatus.UNANSWERED -> colors.surfaceSubtle
                        }
                        val fg = when (q.validationStatus) {
                            CodePrepValidationStatus.PASSED -> colors.success
                            CodePrepValidationStatus.ASSISTED -> colors.info
                            CodePrepValidationStatus.FAILED -> colors.danger
                            CodePrepValidationStatus.UNANSWERED -> colors.textPrimary
                        }
                        Surface(
                            onClick = {
                                viewModel.selectQuestion(idx)
                                selectedTab = CodePrepMobileTab.PROBLEM
                                showNavigatorSheet = false
                            },
                            shape = MaterialTheme.shapes.small,
                            color = bg,
                            border = BorderStroke(
                                width = if (isCurrent) 2.dp else 1.dp,
                                color = if (isCurrent) colors.primary else fg.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier.height(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = fg
                                )
                            }
                        }
                    }
                }

                AppButton(
                    text = "Finish Session",
                    onClick = {
                        showNavigatorSheet = false
                        viewModel.finishSession(onSessionFinished)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(spacing.xs))
            }
        }
    }
}

@Composable
private fun CodePrepMobileTabBar(
    selectedTab: CodePrepMobileTab,
    feedback: CodePrepValidationFeedback?,
    onSelectTab: (CodePrepMobileTab) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    Surface(color = colors.header) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.md, vertical = spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            CodePrepMobileTab.entries.forEach { tab ->
                val selected = tab == selectedTab
                val bg = if (selected) colors.primarySoft else colors.surfaceSubtle
                val fg = if (selected) colors.onPrimarySoft else colors.textMuted
                Surface(
                    onClick = { onSelectTab(tab) },
                    shape = MaterialTheme.shapes.small,
                    color = bg,
                    border = if (selected) {
                        BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f))
                    } else if (colors.isBorderless) {
                        null
                    } else {
                        BorderStroke(1.dp, colors.border)
                    },
                    modifier = Modifier.weight(1f).height(36.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = spacing.xs),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = fg,
                            maxLines = 1
                        )
                        if (tab == CodePrepMobileTab.FEEDBACK && feedback != null) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (feedback.isPassed) colors.success else colors.danger)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MobileCodePrepProblemTab(
    question: CodePrepQuestionEntity,
    showHint: Boolean,
    onToggleHint: () -> Unit,
    onRevealSolution: () -> Unit,
    onLoadSolutionToEditor: () -> Unit,
    onOpenEditor: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val statusBadgeColor = when (question.validationStatus) {
        CodePrepValidationStatus.PASSED -> colors.success
        CodePrepValidationStatus.ASSISTED -> colors.info
        CodePrepValidationStatus.FAILED -> colors.danger
        CodePrepValidationStatus.UNANSWERED -> colors.textMuted
    }
    val statusLabel = when (question.validationStatus) {
        CodePrepValidationStatus.PASSED -> "Passed"
        CodePrepValidationStatus.ASSISTED -> "Assisted Pass"
        CodePrepValidationStatus.FAILED -> "Needs Work"
        CodePrepValidationStatus.UNANSWERED -> "Not Validated"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.screenHorizontal, vertical = spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            AppBadge(text = question.language.uppercase(), color = colors.primary)
            AppBadge(text = question.challengeMode.label, color = colors.secondary)
            AppBadge(text = statusLabel, color = statusBadgeColor)
        }

        Text(
            text = "Q${question.questionIndex + 1}. ${question.title}",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary
        )

        if (question.topic.isNotBlank()) {
            Text(
                text = "Topic: ${question.topic}",
                style = MaterialTheme.typography.labelMedium,
                color = colors.textMuted
            )
        }

        AppCard(subtle = true) {
            RichMarkdownRenderer(
                markdown = question.promptMarkdown,
                onChapterClick = {}
            )
        }

        if (question.hintText.isNotBlank()) {
            TextButton(onClick = onToggleHint) {
                Icon(Icons.Default.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (showHint) "Hide Hint" else "Show Hint")
            }
            AnimatedVisibility(visible = showHint) {
                AppCard(borderColor = colors.warning.copy(alpha = 0.5f)) {
                    SectionHeader(title = "Hint")
                    Text(
                        text = question.hintText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            AppButton(
                text = "Open Code Editor",
                onClick = onOpenEditor,
                leadingIcon = Icons.Default.Code,
                modifier = Modifier.weight(1f)
            )
            if (!question.solutionRevealed) {
                AppButton(
                    text = "Reveal",
                    onClick = onRevealSolution,
                    leadingIcon = Icons.Default.Visibility,
                    variant = AppButtonVariant.OUTLINED
                )
            }
        }

        if (question.solutionRevealed) {
            CodePrepReferenceSolutionCard(
                question = question,
                showFallbackExplanation = true,
                onLoadSolutionToEditor = onLoadSolutionToEditor
            )
        }
    }
}

@Composable
private fun MobileCodePrepEditorTab(
    uiState: CodePrepPlaygroundUiState,
    question: CodePrepQuestionEntity,
    showHint: Boolean,
    editorFocusRequester: FocusRequester,
    onCodeChange: (String) -> Unit,
    onResetStarter: () -> Unit,
    onToggleLocalSandbox: (Boolean) -> Unit,
    onRevealSolution: () -> Unit,
    onRegenerateQuestion: () -> Unit,
    onValidate: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val indentSize = remember(question.language) { CodePrepCatalog.defaultIndentSize(question.language) }
    val vmCode = uiState.currentEditorCode
    var promptExpanded by remember(question.id) { mutableStateOf(false) }

    var fieldValue by remember(question.id) {
        mutableStateOf(TextFieldValue(text = vmCode, selection = TextRange(vmCode.length)))
    }
    LaunchedEffect(vmCode, question.id) {
        if (fieldValue.text != vmCode) {
            val clampedPos = fieldValue.selection.start.coerceIn(0, vmCode.length)
            fieldValue = TextFieldValue(text = vmCode, selection = TextRange(clampedPos))
        }
    }

    val syntaxVisual = remember(question.language) {
        CodePrepSyntaxHighlighter.visualTransformation(question.language)
    }
    val isSql = CodePrepCatalog.normalizeLanguageId(question.language) == "sql"

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        // Compact Mobile Editor Action Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.header)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = spacing.sm, vertical = spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppBadge(text = formatCodePrepLanguageDisplay(question.language), color = colors.primary)
            AppBadge(text = "Spaces: $indentSize", color = colors.textMuted)
            AppBadge(
                text = if (isSql) "SQLite Sandbox" else "Structural + AI",
                color = if (isSql) colors.success else colors.info
            )

            if (uiState.supportsLocalSandbox) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onToggleLocalSandbox(!uiState.useLocalSandbox) }
                        .padding(end = spacing.xs)
                ) {
                    Checkbox(
                        checked = uiState.useLocalSandbox,
                        onCheckedChange = onToggleLocalSandbox
                    )
                    Text(
                        text = "Local Sandbox",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textPrimary
                    )
                }
            }

            AppButton(
                text = "Reset",
                onClick = onResetStarter,
                leadingIcon = Icons.Default.Restore,
                variant = AppButtonVariant.OUTLINED,
                compactHeight = true
            )
            if (!question.solutionRevealed) {
                AppButton(
                    text = "Reveal",
                    onClick = onRevealSolution,
                    leadingIcon = Icons.Default.Visibility,
                    variant = AppButtonVariant.GHOST,
                    compactHeight = true
                )
            }
            AppButton(
                text = if (uiState.isRegeneratingQuestion) "Regen..." else "Regen Q",
                onClick = onRegenerateQuestion,
                leadingIcon = Icons.Default.Refresh,
                variant = AppButtonVariant.OUTLINED,
                enabled = !uiState.isValidating && !uiState.isRegeneratingQuestion,
                compactHeight = true
            )
        }

        // Collapsible mini prompt banner so learner can glance at requirements without switching tabs
        Surface(
            color = colors.surfaceSubtle,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { promptExpanded = !promptExpanded }
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.md, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Q${question.questionIndex + 1}: ${question.title}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = if (promptExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (promptExpanded) "Collapse prompt" else "Expand prompt",
                        tint = colors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                AnimatedVisibility(visible = promptExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 170.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(start = spacing.md, end = spacing.md, bottom = spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        RichMarkdownRenderer(
                            markdown = question.promptMarkdown,
                            onChapterClick = {}
                        )
                        if (showHint && question.hintText.isNotBlank()) {
                            Text(
                                text = "Hint: ${question.hintText}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.warning
                            )
                        }
                    }
                }
            }
        }

        if (!colors.isBorderless) {
            HorizontalDivider(color = colors.border)
        }

        // Monospace Code Editor with synchronized line numbers + horizontal scroll
        val verticalScroll = rememberScrollState()
        val horizontalScroll = rememberScrollState()
        val lineCount = remember(fieldValue.text) { fieldValue.text.count { it == '\n' } + 1 }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(CodeBackgroundDark)
                .padding(horizontal = spacing.xs, vertical = spacing.xs)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(verticalScroll)
                    .padding(spacing.xs)
            ) {
                Column(
                    modifier = Modifier.padding(end = 10.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    for (lineNum in 1..lineCount) {
                        Text(
                            text = "$lineNum",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            lineHeight = 22.sp,
                            color = CodeLineNumberDark
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(horizontalScroll)
                ) {
                    BasicTextField(
                        value = fieldValue,
                        onValueChange = { updated ->
                            val indented = applyAutoIndentOnSoftNewline(fieldValue, updated, indentSize)
                            fieldValue = indented
                            onCodeChange(indented.text)
                        },
                        textStyle = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            lineHeight = 22.sp,
                            color = CodeTextDark
                        ),
                        cursorBrush = SolidColor(CodeCursorDark),
                        visualTransformation = syntaxVisual,
                        modifier = Modifier
                            .fillMaxSize()
                            .defaultMinSize(minWidth = 640.dp, minHeight = 300.dp)
                            .focusRequester(editorFocusRequester)
                            .onPreviewKeyEvent { keyEvent ->
                                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when {
                                    keyEvent.key == Key.Tab -> {
                                        val nextValue = insertEditorSnippet(fieldValue, " ".repeat(indentSize))
                                        fieldValue = nextValue
                                        onCodeChange(nextValue.text)
                                        true
                                    }
                                    keyEvent.key == Key.Enter && (keyEvent.isCtrlPressed || keyEvent.isMetaPressed) -> {
                                        onValidate()
                                        true
                                    }
                                    keyEvent.key == Key.Enter -> {
                                        val start = fieldValue.selection.start.coerceIn(0, fieldValue.text.length)
                                        val lineStart = fieldValue.text.lastIndexOf('\n', start - 1) + 1
                                        val currentLinePrefix = fieldValue.text.substring(lineStart, start)
                                        val indent = currentLinePrefix.takeWhile { it == ' ' }
                                        val trimmedPrefix = currentLinePrefix.trimEnd()
                                        val extraIndent = if (trimmedPrefix.endsWith("{") || trimmedPrefix.endsWith(":")) {
                                            " ".repeat(indentSize)
                                        } else ""
                                        val nextValue = insertEditorSnippet(fieldValue, "\n$indent$extraIndent")
                                        fieldValue = nextValue
                                        onCodeChange(nextValue.text)
                                        true
                                    }
                                    else -> false
                                }
                            }
                    )
                }
            }
        }

        // Quick Symbol Keys Bar above the IME / Bottom Bar
        CodePrepQuickSymbolBar(
            indentSize = indentSize,
            onInsertSnippet = { snippet ->
                val nextValue = insertEditorSnippet(fieldValue, snippet)
                fieldValue = nextValue
                onCodeChange(nextValue.text)
                runCatching { editorFocusRequester.requestFocus() }
            }
        )
    }
}

@Composable
private fun CodePrepQuickSymbolBar(
    indentSize: Int,
    onInsertSnippet: (String) -> Unit
) {
    Surface(
        color = CodeHeaderDark,
        border = BorderStroke(1.dp, CodeBorderDark),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            codePrepQuickSymbolKeys.forEach { (label, literalSnippet) ->
                val snippet = literalSnippet ?: " ".repeat(indentSize)
                Surface(
                    color = CodeSurfaceDark,
                    shape = MaterialTheme.shapes.extraSmall,
                    border = BorderStroke(1.dp, CodeBorderDark),
                    modifier = Modifier
                        .height(34.dp)
                        .defaultMinSize(minWidth = 36.dp)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .semantics {
                            contentDescription = "Insert $label"
                            role = Role.Button
                        }
                        .clickable { onInsertSnippet(snippet) }
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CodeTextDark,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MobileCodePrepFeedbackTab(
    question: CodePrepQuestionEntity,
    feedback: CodePrepValidationFeedback?,
    hasNext: Boolean,
    onRetryFocus: () -> Unit,
    onGoToEditor: () -> Unit,
    onNextQuestion: () -> Unit,
    onRevealSolution: () -> Unit,
    onLoadSolutionToEditor: () -> Unit
) {
    val spacing = AppTheme.spacing
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.screenHorizontal, vertical = spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        if (feedback != null) {
            CodePrepValidationFeedbackCard(
                question = question,
                feedback = feedback,
                hasNext = hasNext,
                onRetryFocus = onRetryFocus,
                onRevealSolution = onRevealSolution,
                onNextQuestion = onNextQuestion
            )
        } else {
            EmptyState(
                icon = Icons.Default.CheckCircle,
                title = "No validation yet",
                description = "Write or fix your solution in the Editor tab, then tap Validate to run structural checks and AI feedback.",
                actionLabel = "Go to Editor",
                onAction = onGoToEditor
            )
        }

        if (question.solutionRevealed) {
            CodePrepReferenceSolutionCard(
                question = question,
                showFallbackExplanation = feedback == null,
                onLoadSolutionToEditor = onLoadSolutionToEditor
            )
        }
    }
}

@Composable
private fun MobileCodePrepBottomActionBar(
    hasPrev: Boolean,
    hasNext: Boolean,
    isValidating: Boolean,
    isRegenerating: Boolean,
    isFinishing: Boolean,
    onPrev: () -> Unit,
    onValidate: () -> Unit,
    onNext: () -> Unit,
    onFinish: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    Surface(color = colors.header) {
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
                enabled = hasPrev,
                leadingIcon = Icons.AutoMirrored.Filled.ArrowBack,
                variant = AppButtonVariant.OUTLINED,
                compactHeight = true
            )

            AppButton(
                text = if (isValidating) "Validating..." else "Validate",
                onClick = onValidate,
                leadingIcon = Icons.Default.CheckCircle,
                loading = isValidating,
                enabled = !isValidating && !isRegenerating,
                compactHeight = true,
                modifier = Modifier.weight(1f)
            )

            if (hasNext) {
                AppButton(
                    text = "Next",
                    onClick = onNext,
                    trailingIcon = Icons.AutoMirrored.Filled.ArrowForward,
                    variant = AppButtonVariant.TONAL,
                    compactHeight = true
                )
            } else {
                AppButton(
                    text = "Finish",
                    onClick = onFinish,
                    loading = isFinishing,
                    variant = AppButtonVariant.TONAL,
                    compactHeight = true
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CodePrepResultScreen(
    setId: String,
    onNavigateBack: () -> Unit,
    onReopenPlayground: (String) -> Unit,
    viewModel: CodePrepResultViewModel = openEdViewModel()
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    PlatformBackHandler(enabled = true, onBack = onNavigateBack)

    LaunchedEffect(setId) {
        viewModel.loadResult(setId)
    }

    val set = uiState.setWithQuestions?.set

    Scaffold(
        containerColor = colors.background,
        topBar = {
            AppTopBar(
                title = "Code Prep Summary",
                subtitle = set?.title,
                onNavigateBack = onNavigateBack
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(colors.background)
        ) {
            when {
                uiState.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(strokeWidth = 2.5.dp, color = colors.primary)
                    }
                }
                set == null -> {
                    EmptyState(
                        icon = Icons.Default.Code,
                        title = "Summary Not Found",
                        description = "Unable to load summary for this Code Prep session.",
                        actionLabel = "Back",
                        onAction = onNavigateBack,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = spacing.screenHorizontal),
                        contentPadding = PaddingValues(top = spacing.sm, bottom = spacing.xl),
                        verticalArrangement = Arrangement.spacedBy(spacing.md)
                    ) {
                        item(key = "cp_result_score") {
                            val scoreColor = if (set.scorePercentage >= 70) colors.success else colors.warning
                            AppCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        SectionHeader(title = "Validation Score")
                                        Spacer(modifier = Modifier.height(spacing.xs))
                                        Text(
                                            text = "${set.passedCount}/${uiState.questions.size} challenges passed",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = "${formatCodePrepClock(set.timeSpentSeconds)} · ${formatCodePrepLanguageDisplay(set.language)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textMuted
                                        )
                                    }
                                    Text(
                                        text = "${set.scorePercentage}%",
                                        style = MaterialTheme.typography.displaySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = scoreColor
                                    )
                                }

                                Spacer(modifier = Modifier.height(spacing.sm))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                ) {
                                    AppButton(
                                        text = "Playground",
                                        onClick = { onReopenPlayground(set.id) },
                                        variant = AppButtonVariant.OUTLINED,
                                        leadingIcon = Icons.Default.Code,
                                        compactHeight = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    AppButton(
                                        text = "Practice Again",
                                        onClick = { viewModel.practiceAgain(onReopenPlayground) },
                                        leadingIcon = Icons.Default.Refresh,
                                        compactHeight = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        item(key = "cp_result_filters") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CodePrepResultFilter.entries.forEach { filter ->
                                    CodePrepSegmentPill(
                                        label = filter.label,
                                        selected = filter == uiState.selectedFilter,
                                        onClick = { viewModel.selectFilter(filter) }
                                    )
                                }
                            }
                        }

                        items(uiState.filteredQuestions, key = { it.id }) { q ->
                            CodePrepReviewCard(q)
                        }
                    }
                }
            }
        }
    }
}
