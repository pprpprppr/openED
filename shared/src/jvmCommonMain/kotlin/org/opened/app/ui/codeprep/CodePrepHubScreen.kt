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
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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

