package org.opened.desktop.ui.screens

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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.opened.app.core.codeprep.AvailableToolchainInfo
import org.opened.app.core.codeprep.CodePrepCatalog
import org.opened.app.core.codeprep.CodePrepTopicPreset
import org.opened.app.core.database.entity.CodePrepCategory
import org.opened.app.core.database.entity.CodePrepQuestionEntity
import org.opened.app.core.database.entity.CodePrepSetEntity
import org.opened.app.core.database.entity.CodePrepValidationFeedback
import org.opened.app.core.database.entity.CodePrepValidationStatus
import org.opened.app.ui.codeprep.CodePrepGenerationDialog
import org.opened.app.ui.codeprep.CodePrepHubViewModel
import org.opened.app.ui.codeprep.CodePrepPlaygroundUiState
import org.opened.app.ui.codeprep.CodePrepPlaygroundViewModel
import org.opened.app.ui.codeprep.CodePrepReferenceSolutionCard
import org.opened.app.ui.codeprep.CodePrepResultFilter
import org.opened.app.ui.codeprep.CodePrepResultViewModel
import org.opened.app.ui.codeprep.CodePrepReviewCard
import org.opened.app.ui.codeprep.CodePrepSegmentPill
import org.opened.app.ui.codeprep.CodePrepSetCard
import org.opened.app.ui.codeprep.CodePrepSyntaxHighlighter
import org.opened.app.ui.codeprep.CodePrepValidationFeedbackCard
import org.opened.app.ui.codeprep.CreateCodePrepDialog
import org.opened.app.ui.codeprep.codePrepShortPresetName
import org.opened.app.ui.codeprep.formatCodePrepLanguageDisplay
import org.opened.app.ui.components.RichMarkdownRenderer
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppTopBar
import org.opened.app.ui.designsystem.EmptyState
import org.opened.app.ui.designsystem.SectionHeader
import org.opened.app.ui.platform.openEdViewModel
import org.opened.app.ui.theme.AppTheme
import org.opened.app.ui.theme.CodeCursorDark
import org.opened.app.ui.theme.CodeLineNumberDark
import org.opened.app.ui.theme.CodeTextDark
import org.opened.app.ui.theme.CodeBackgroundDark
import org.opened.desktop.ui.LocalDesktopLayoutController
import org.opened.desktop.ui.components.DesktopPageHeader
import org.opened.desktop.ui.components.DesktopTextSizeMenuButton
import org.opened.desktop.ui.components.formatRemainingClock
import org.opened.desktop.ui.components.handleDesktopFontZoomKeyEvent

@Composable
fun DesktopCodePrepHubScreen(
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
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(colors.background)
        ) {
            DesktopPageHeader(
                title = "Code Prep",
                subtitle = if (uiState.allSets.isNotEmpty()) {
                    "${uiState.allSets.size} sets · ${uiState.completedCount} completed" +
                        if (uiState.completedCount > 0) " · Avg ${uiState.avgScore}%" else ""
                } else {
                    "Languages, YAML, Kubernetes, Terraform & SQL"
                },
                actions = {
                    if (uiState.allSets.isNotEmpty()) {
                        AppButton(
                            text = "New Code Prep",
                            onClick = { viewModel.openCreateDialog(preselectedCategory = uiState.selectedCategory) },
                            leadingIcon = Icons.Default.Add,
                            compactHeight = true
                        )
                    }
                }
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = spacing.lg),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = AppTheme.sizes.maxContentWidth)
                        .fillMaxSize()
                ) {
                    if (uiState.allSets.isNotEmpty()) {
                        CodePrepHubToolbar(
                            visibleCategories = visibleCategories,
                            categoryCounts = categoryCounts,
                            totalCount = uiState.allSets.size,
                            selectedCategory = uiState.selectedCategory,
                            searchQuery = uiState.searchQuery,
                            showSearch = uiState.allSets.size >= 4 || uiState.searchQuery.isNotBlank(),
                            toolchains = uiState.availableToolchains,
                            onSelectCategory = viewModel::selectCategory,
                            onSearchChange = viewModel::updateSearchQuery,
                            modifier = Modifier.padding(top = spacing.md, bottom = spacing.sm)
                        )
                        if (!colors.isBorderless) {
                            HorizontalDivider(color = colors.border)
                        }
                    }

                    when {
                        uiState.isLoading && uiState.allSets.isEmpty() -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(strokeWidth = 2.5.dp, color = colors.primary)
                            }
                        }
                        uiState.allSets.isEmpty() -> {
                            CodePrepEmptyStudio(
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
                        uiState.filteredSets.isEmpty() -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                EmptyState(
                                    icon = Icons.Default.Code,
                                    title = "No matching sets",
                                    description = "Try clearing your category filter or search query.",
                                    actionLabel = "Reset Filters",
                                    onAction = {
                                        viewModel.selectCategory(null)
                                        viewModel.updateSearchQuery("")
                                    }
                                )
                            }
                        }
                        else -> {
                            val rows = uiState.filteredSets.chunked(2)
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(top = spacing.md, bottom = spacing.xl),
                                verticalArrangement = Arrangement.spacedBy(spacing.md)
                            ) {
                                items(rows.size, key = { idx -> "cp_row_${rows[idx].first().id}" }) { rowIdx ->
                                    val pair = rows[rowIdx]
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(spacing.md)
                                    ) {
                                        pair.forEach { set ->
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
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        if (pair.size == 1) {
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
            text = { Text("Remove \"${pending.title}\" and all playground drafts and validation results?", style = MaterialTheme.typography.bodySmall, color = colors.textMuted) },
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
                AppButton(text = "Cancel", onClick = { setPendingDelete = null }, variant = AppButtonVariant.GHOST, compactHeight = true)
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CodePrepHubToolbar(
    visibleCategories: List<CodePrepCategory>,
    categoryCounts: Map<CodePrepCategory, Int>,
    totalCount: Int,
    selectedCategory: CodePrepCategory?,
    searchQuery: String,
    showSearch: Boolean,
    toolchains: List<AvailableToolchainInfo>,
    onSelectCategory: (CodePrepCategory?) -> Unit,
    onSearchChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.xs)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CodePrepSegmentPill(
                    label = "All ($totalCount)",
                    selected = selectedCategory == null,
                    onClick = { onSelectCategory(null) }
                )
                visibleCategories.forEach { cat ->
                    val count = categoryCounts[cat] ?: 0
                    val chipLabel = if (count > 0) "${cat.shortLabel} ($count)" else cat.shortLabel
                    CodePrepSegmentPill(
                        label = chipLabel,
                        selected = selectedCategory == cat,
                        onClick = { onSelectCategory(cat) }
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                if (showSearch) {
                    CodePrepSearchField(
                        query = searchQuery,
                        onQueryChange = onSearchChange
                    )
                }
                val runtimeSummary = if (toolchains.isEmpty()) {
                    "Validators ready"
                } else {
                    "CLI: ${toolchains.take(2).joinToString(", ") { it.label }}"
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(colors.success)
                    )
                    Text(
                        text = runtimeSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun CodePrepSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Surface(
        modifier = modifier.width(210.dp).height(32.dp),
        shape = MaterialTheme.shapes.small,
        color = colors.surfaceSubtle,
        border = if (colors.isBorderless) null else BorderStroke(1.dp, colors.border)
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(14.dp)
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = "Filter sets...",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textMuted,
                        maxLines = 1
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.labelMedium.copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Clear filter",
                    tint = colors.textMuted,
                    modifier = Modifier
                        .size(14.dp)
                        .clickable { onQueryChange("") }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CodePrepEmptyStudio(
    quickPresets: List<CodePrepTopicPreset>,
    onNewSession: () -> Unit,
    onQuickStart: (CodePrepTopicPreset) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    Box(
        modifier = modifier.padding(spacing.lg),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 540.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            Surface(
                modifier = Modifier.size(48.dp),
                shape = MaterialTheme.shapes.medium,
                color = colors.surfaceSubtle,
                border = if (colors.isBorderless) null else BorderStroke(1.dp, colors.border)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Code,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.xxs)
            ) {
                Text(
                    text = "Practice code & configs",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Text(
                    text = "Generate coding, partial-completion, YAML, Kubernetes, Terraform, and SQL sets with per-question validation and short explanations.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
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

@Composable
fun DesktopCodePrepPlaygroundScreen(
    setId: String,
    onNavigateBack: () -> Unit,
    onSessionFinished: (String) -> Unit,
    viewModel: CodePrepPlaygroundViewModel = openEdViewModel()
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val layoutController = LocalDesktopLayoutController.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showNavigator by remember { mutableStateOf(true) }
    val editorFocusRequester = remember { FocusRequester() }
    val baseDensity = LocalDensity.current
    val codePrepDensity = remember(baseDensity, layoutController.codePrepFontScale) {
        Density(
            density = baseDensity.density,
            fontScale = baseDensity.fontScale * layoutController.codePrepFontScale
        )
    }

    LaunchedEffect(setId) {
        viewModel.loadSession(setId)
    }

    DisposableEffect(setId) {
        onDispose {
            viewModel.checkpointProgress()
            viewModel.flushDraftSynchronouslyOnExit()
        }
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
                    handleDesktopFontZoomKeyEvent(
                        event = event,
                        currentScale = layoutController.codePrepFontScale,
                        onSelectScale = layoutController.onSetCodePrepFontScale
                    )
                }
        ) {
            AppTopBar(
                title = activeSet?.title ?: "Code Prep Playground",
                subtitle = if (uiState.totalQuestions > 0) {
                    "Q${uiState.currentQuestionIndex + 1} / ${uiState.totalQuestions} • ${uiState.passedCount} passed • ${formatRemainingClock(uiState.elapsedSeconds)}"
                } else null,
                onNavigateBack = {
                    viewModel.flushDraftSynchronouslyOnExit()
                    onNavigateBack()
                },
                actions = {
                    if (activeQuestion != null) {
                        AppButton(
                            text = if (uiState.isPaused) "Resume" else "Pause",
                            onClick = viewModel::togglePause,
                            leadingIcon = if (uiState.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            variant = if (uiState.isPaused) AppButtonVariant.PRIMARY else AppButtonVariant.OUTLINED,
                            compactHeight = true
                        )
                        Spacer(modifier = Modifier.width(spacing.xs))
                        DesktopTextSizeMenuButton(
                            selectedFontScale = layoutController.codePrepFontScale,
                            onSelectFontScale = layoutController.onSetCodePrepFontScale,
                            title = "Code Prep Text Size"
                        )
                        Spacer(modifier = Modifier.width(spacing.xs))
                        AppButton(
                            text = "Navigator",
                            onClick = { showNavigator = !showNavigator },
                            leadingIcon = Icons.AutoMirrored.Filled.MenuOpen,
                            variant = if (showNavigator) AppButtonVariant.TONAL else AppButtonVariant.OUTLINED,
                            compactHeight = true
                        )
                        Spacer(modifier = Modifier.width(spacing.xs))
                        AppButton(
                            text = if (uiState.isFinishing) "Finishing..." else "Finish Session",
                            onClick = { viewModel.finishSession(onSessionFinished) },
                            loading = uiState.isFinishing,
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
                activeQuestion == null -> {
                    EmptyState(
                        icon = Icons.Default.Code,
                        title = "Session Not Available",
                        description = uiState.errorMessage ?: "Unable to load this Code Prep session.",
                        actionLabel = "Back to Hub",
                        onAction = onNavigateBack,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                uiState.isPaused -> {
                    org.opened.app.ui.mocktest.ExamPausedOverlay(
                        remainingSeconds = uiState.elapsedSeconds,
                        answeredCount = uiState.passedCount,
                        totalQuestions = uiState.totalQuestions,
                        flaggedCount = 0,
                        onResume = viewModel::resumeSession,
                        onSaveAndExit = {
                            viewModel.flushDraftSynchronouslyOnExit()
                            onNavigateBack()
                        },
                        onSubmit = { viewModel.finishSession(onSessionFinished) },
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                }
                else -> {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        CompositionLocalProvider(LocalDensity provides codePrepDensity) {
                            CodePrepPromptAndFeedbackPane(
                                question = activeQuestion,
                                feedback = activeFeedback,
                                showHint = activeQuestion.id in uiState.showHintForQuestionIds,
                                hasNext = uiState.hasNext,
                                onToggleHint = viewModel::toggleHintForCurrentQuestion,
                                onRetryFocus = { runCatching { editorFocusRequester.requestFocus() } },
                                onNextQuestion = viewModel::nextQuestion,
                                onRevealSolution = viewModel::revealSolution,
                                onLoadSolutionToEditor = viewModel::loadSolutionIntoEditor,
                                userCode = uiState.currentEditorCode,
                                modifier = Modifier
                                    .weight(0.42f)
                                    .fillMaxHeight()
                            )
                        }

                        if (!colors.isBorderless) {
                            Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(colors.border))
                        }

                        CodePrepEditorPane(
                            uiState = uiState,
                            question = activeQuestion,
                            editorDensity = codePrepDensity,
                            editorFocusRequester = editorFocusRequester,
                            onCodeChange = viewModel::updateEditorCode,
                            onResetStarter = viewModel::resetCurrentStarterCode,
                            onToggleLocalSandbox = viewModel::setUseLocalSandbox,
                            onRevealSolution = viewModel::revealSolution,
                            onRegenerateQuestion = viewModel::regenerateCurrentQuestion,
                            onValidate = viewModel::validateCurrentQuestion,
                            onPrev = viewModel::prevQuestion,
                            onNext = viewModel::nextQuestion,
                            onFinish = { viewModel.finishSession(onSessionFinished) },
                            modifier = Modifier
                                .weight(0.58f)
                                .fillMaxHeight()
                        )

                        AnimatedVisibility(visible = showNavigator) {
                            Row(modifier = Modifier.fillMaxHeight()) {
                                if (!colors.isBorderless) {
                                    Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(colors.border))
                                }
                                CodePrepNavigatorSidebar(
                                    questions = uiState.questions,
                                    currentIndex = uiState.currentQuestionIndex,
                                    onSelectQuestion = viewModel::selectQuestion,
                                    onFinish = { viewModel.finishSession(onSessionFinished) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CodePrepPromptAndFeedbackPane(
    question: CodePrepQuestionEntity,
    feedback: CodePrepValidationFeedback?,
    showHint: Boolean,
    hasNext: Boolean,
    onToggleHint: () -> Unit,
    onRetryFocus: () -> Unit,
    onNextQuestion: () -> Unit,
    onRevealSolution: () -> Unit,
    onLoadSolutionToEditor: () -> Unit,
    userCode: String? = null,
    modifier: Modifier = Modifier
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
        modifier = modifier
            .background(colors.surface)
            .verticalScroll(rememberScrollState())
            .padding(spacing.lg),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalAlignment = Alignment.CenterVertically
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start
            ) {
                TextButton(onClick = onToggleHint) {
                    Icon(Icons.Default.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (showHint) "Hide Hint" else "Show Hint")
                }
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

        if (feedback != null) {
            CodePrepValidationFeedbackCard(
                question = question,
                feedback = feedback,
                hasNext = hasNext,
                onRetryFocus = onRetryFocus,
                onRevealSolution = onRevealSolution,
                onNextQuestion = onNextQuestion
            )
        }

        if (question.solutionRevealed) {
            CodePrepReferenceSolutionCard(
                question = question,
                showFallbackExplanation = feedback == null,
                onLoadSolutionToEditor = onLoadSolutionToEditor,
                userCode = userCode
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CodePrepEditorPane(
    uiState: CodePrepPlaygroundUiState,
    question: CodePrepQuestionEntity,
    editorDensity: Density,
    editorFocusRequester: FocusRequester,
    onCodeChange: (String) -> Unit,
    onResetStarter: () -> Unit,
    onToggleLocalSandbox: (Boolean) -> Unit,
    onRevealSolution: () -> Unit,
    onRegenerateQuestion: () -> Unit,
    onValidate: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val indentSize = remember(question.language) { CodePrepCatalog.defaultIndentSize(question.language) }
    val vmCode = uiState.currentEditorCode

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

    Column(modifier = modifier.background(colors.background)) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.header)
                .padding(horizontal = spacing.md, vertical = spacing.xs),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Text(
                    text = "${question.language.uppercase()} Playground",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                AppBadge(text = "Spaces: $indentSize", color = colors.textMuted)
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
                        text = "Local Runtime Sandbox (Opt-in)",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textPrimary
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppButton(
                    text = "Reset Starter",
                    onClick = onResetStarter,
                    leadingIcon = Icons.Default.Restore,
                    variant = AppButtonVariant.OUTLINED,
                    compactHeight = true
                )
                if (!question.solutionRevealed) {
                    AppButton(
                        text = "Reveal Solution",
                        onClick = onRevealSolution,
                        leadingIcon = Icons.Default.Visibility,
                        variant = AppButtonVariant.GHOST,
                        compactHeight = true
                    )
                }
                AppButton(
                    text = if (uiState.isRegeneratingQuestion) "Regenerating..." else "Regen Q",
                    onClick = onRegenerateQuestion,
                    leadingIcon = Icons.Default.Refresh,
                    variant = AppButtonVariant.OUTLINED,
                    enabled = !uiState.isValidating && !uiState.isRegeneratingQuestion,
                    compactHeight = true
                )
            }
        }

        HorizontalDivider(color = colors.border)

        val verticalScroll = rememberScrollState()
        val horizontalScroll = rememberScrollState()
        val lineCount = remember(fieldValue.text) { fieldValue.text.count { it == '\n' } + 1 }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(CodeBackgroundDark)
                .padding(spacing.sm)
        ) {
            CompositionLocalProvider(LocalDensity provides editorDensity) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(verticalScroll)
                        .padding(spacing.xs)
                ) {
                    Column(
                        modifier = Modifier.padding(end = 14.dp),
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
                                fieldValue = updated
                                onCodeChange(updated.text)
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
                                .defaultMinSize(minWidth = 720.dp, minHeight = 420.dp)
                                .focusRequester(editorFocusRequester)
                                .onPreviewKeyEvent { keyEvent ->
                                    if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    when {
                                        keyEvent.key == Key.Tab -> {
                                            val spaces = " ".repeat(indentSize)
                                            val start = fieldValue.selection.start.coerceIn(0, fieldValue.text.length)
                                            val end = fieldValue.selection.end.coerceIn(start, fieldValue.text.length)
                                            val nextText = fieldValue.text.replaceRange(start, end, spaces)
                                            val nextCursor = start + spaces.length
                                            val nextValue = TextFieldValue(nextText, TextRange(nextCursor))
                                            fieldValue = nextValue
                                            onCodeChange(nextText)
                                            true
                                        }
                                        keyEvent.key == Key.Enter && (keyEvent.isCtrlPressed || keyEvent.isMetaPressed) -> {
                                            onValidate()
                                            true
                                        }
                                        keyEvent.key == Key.Enter -> {
                                            val start = fieldValue.selection.start.coerceIn(0, fieldValue.text.length)
                                            val end = fieldValue.selection.end.coerceIn(start, fieldValue.text.length)
                                            val lineStart = fieldValue.text.lastIndexOf('\n', start - 1) + 1
                                            val currentLinePrefix = fieldValue.text.substring(lineStart, start)
                                            val indent = currentLinePrefix.takeWhile { it == ' ' }
                                            val trimmedPrefix = currentLinePrefix.trimEnd()
                                            val extraIndent = if (trimmedPrefix.endsWith("{") || trimmedPrefix.endsWith(":")) {
                                                " ".repeat(indentSize)
                                            } else ""
                                            val inserted = "\n$indent$extraIndent"
                                            val nextText = fieldValue.text.replaceRange(start, end, inserted)
                                            val nextCursor = start + inserted.length
                                            val nextValue = TextFieldValue(nextText, TextRange(nextCursor))
                                            fieldValue = nextValue
                                            onCodeChange(nextText)
                                            true
                                        }
                                        else -> false
                                    }
                                }
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = colors.border)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.header)
                .padding(horizontal = spacing.lg, vertical = spacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppButton(
                text = "Previous",
                onClick = onPrev,
                enabled = uiState.hasPrev,
                leadingIcon = Icons.AutoMirrored.Filled.ArrowBack,
                variant = AppButtonVariant.OUTLINED,
                compactHeight = true
            )

            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Ctrl+Enter to validate",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
                AppButton(
                    text = if (uiState.isValidating) "Validating..." else "Validate Answer",
                    onClick = onValidate,
                    leadingIcon = Icons.Default.CheckCircle,
                    loading = uiState.isValidating,
                    enabled = !uiState.isValidating && !uiState.isRegeneratingQuestion,
                    compactHeight = true
                )
            }

            if (uiState.hasNext) {
                AppButton(
                    text = "Next Question",
                    onClick = onNext,
                    trailingIcon = Icons.AutoMirrored.Filled.ArrowForward,
                    variant = AppButtonVariant.TONAL,
                    compactHeight = true
                )
            } else {
                AppButton(
                    text = "Finish & Summary",
                    onClick = onFinish,
                    loading = uiState.isFinishing,
                    compactHeight = true
                )
            }
        }
    }
}

@Composable
private fun CodePrepNavigatorSidebar(
    questions: List<CodePrepQuestionEntity>,
    currentIndex: Int,
    onSelectQuestion: (Int) -> Unit,
    onFinish: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    Column(
        modifier = Modifier
            .width(250.dp)
            .fillMaxHeight()
            .background(colors.sidebar)
            .padding(spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.sm)
    ) {
        SectionHeader(title = "Challenges", count = questions.size)

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Green: Passed • Blue: Assisted", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
            Text("Red: Retry • Neutral: Open", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
        }

        if (!colors.isBorderless) {
            HorizontalDivider(color = colors.border)
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            itemsIndexed(questions, key = { _, q -> q.id }) { idx, q ->
                val isCurrent = idx == currentIndex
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
                    onClick = { onSelectQuestion(idx) },
                    shape = MaterialTheme.shapes.small,
                    color = bg,
                    border = BorderStroke(
                        width = if (isCurrent) 2.dp else 1.dp,
                        color = if (isCurrent) colors.primary else fg.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier.size(44.dp)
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
            onClick = onFinish,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopCodePrepResultScreen(
    setId: String,
    onNavigateBack: () -> Unit,
    onReopenPlayground: (String) -> Unit,
    viewModel: CodePrepResultViewModel = openEdViewModel()
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val layoutController = LocalDesktopLayoutController.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val baseDensity = LocalDensity.current
    val codePrepDensity = remember(baseDensity, layoutController.codePrepFontScale) {
        Density(
            density = baseDensity.density,
            fontScale = baseDensity.fontScale * layoutController.codePrepFontScale
        )
    }

    LaunchedEffect(setId) {
        viewModel.loadResult(setId)
    }

    val set = uiState.setWithQuestions?.set

    Scaffold(containerColor = colors.background) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(colors.background)
                .onPreviewKeyEvent { event ->
                    handleDesktopFontZoomKeyEvent(
                        event = event,
                        currentScale = layoutController.codePrepFontScale,
                        onSelectScale = layoutController.onSetCodePrepFontScale
                    )
                }
        ) {
            DesktopPageHeader(
                title = "Code Prep Summary",
                subtitle = set?.title,
                onBack = onNavigateBack,
                actions = {
                    if (set != null) {
                        DesktopTextSizeMenuButton(
                            selectedFontScale = layoutController.codePrepFontScale,
                            onSelectFontScale = layoutController.onSetCodePrepFontScale,
                            title = "Code Prep Text Size"
                        )
                        Spacer(modifier = Modifier.width(spacing.xs))
                        AppButton(
                            text = "Edit in Playground",
                            onClick = { onReopenPlayground(set.id) },
                            variant = AppButtonVariant.OUTLINED,
                            leadingIcon = Icons.Default.Code,
                            compactHeight = true
                        )
                        Spacer(modifier = Modifier.width(spacing.xs))
                        AppButton(
                            text = "Practice Again",
                            onClick = { viewModel.practiceAgain(onReopenPlayground) },
                            leadingIcon = Icons.Default.Refresh,
                            compactHeight = true
                        )
                    }
                }
            )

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
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .width(296.dp)
                                .fillMaxHeight()
                                .background(colors.sidebar)
                                .padding(spacing.lg),
                            verticalArrangement = Arrangement.spacedBy(spacing.md)
                        ) {
                            val scoreColor = if (set.scorePercentage >= 70) colors.success else colors.warning
                            AppCard {
                                SectionHeader(title = "Validation Score")
                                Spacer(modifier = Modifier.height(spacing.xs))
                                Text(
                                    text = "${set.scorePercentage}%",
                                    style = MaterialTheme.typography.displaySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scoreColor
                                )
                                Spacer(modifier = Modifier.height(spacing.xs))
                                Text(
                                    text = "${set.passedCount}/${uiState.questions.size} challenges passed",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "${formatRemainingClock(set.timeSpentSeconds)} · ${formatCodePrepLanguageDisplay(set.language)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                            }
                        }

                        if (!colors.isBorderless) {
                            Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(colors.border))
                        }

                        Column(modifier = Modifier.weight(1f).fillMaxHeight().padding(spacing.lg)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CodePrepResultFilter.entries.forEach { filter ->
                                    CodePrepSegmentPill(
                                        label = filter.label,
                                        selected = filter == uiState.selectedFilter,
                                        onClick = { viewModel.selectFilter(filter) }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(spacing.sm))
                            CompositionLocalProvider(LocalDensity provides codePrepDensity) {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(spacing.md),
                                    contentPadding = PaddingValues(bottom = spacing.lg)
                                ) {
                                    items(uiState.filteredQuestions, key = { it.id }) { q ->
                                        CodePrepReviewCard(q)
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
