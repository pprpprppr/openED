package org.opened.desktop.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.opened.app.core.ai.GenerationProgress
import org.opened.app.core.database.entity.CodePrepCategory
import org.opened.app.core.database.entity.CodePrepModeMix
import org.opened.app.core.database.entity.CodePrepQuestionEntity
import org.opened.app.core.database.entity.CodePrepSessionStatus
import org.opened.app.core.database.entity.CodePrepSetEntity
import org.opened.app.core.database.entity.CodePrepValidationFeedback
import org.opened.app.core.database.entity.CodePrepValidationStatus
import org.opened.app.core.database.model.StudyPathSummary
import org.opened.app.ui.components.CodeBlockView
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
import org.opened.app.ui.platform.openEdViewModel
import org.opened.app.ui.theme.AppTheme
import org.opened.app.ui.theme.CodeBackgroundDark
import org.opened.desktop.codeprep.CodePrepCatalog
import org.opened.desktop.codeprep.CodePrepHubViewModel
import org.opened.desktop.codeprep.CodePrepPlaygroundUiState
import org.opened.desktop.codeprep.CodePrepPlaygroundViewModel
import org.opened.desktop.codeprep.CodePrepResultFilter
import org.opened.desktop.codeprep.CodePrepResultViewModel
import org.opened.desktop.codeprep.CodePrepSyntaxHighlighter
import org.opened.desktop.codeprep.DesktopCodePrepEngine
import org.opened.desktop.ui.components.formatRemainingClock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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

    val categoryOptions = remember(uiState.allSets) {
        val total = uiState.allSets.size
        val allLabel = if (total > 0) "All ($total)" else "All"
        listOf(SelectionChipOption<CodePrepCategory?>(null, allLabel)) +
            CodePrepCategory.entries.map { cat ->
                val count = uiState.allSets.count { it.category == cat }
                SelectionChipOption<CodePrepCategory?>(cat, if (count > 0) "${cat.shortLabel} ($count)" else cat.shortLabel)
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
        ) {
            AppTopBar(
                title = "Code Prep",
                subtitle = if (uiState.allSets.isNotEmpty()) {
                    "${uiState.allSets.size} challenge set(s) • ${uiState.completedCount} completed" +
                        if (uiState.completedCount > 0) " • Avg ${uiState.avgScore}%" else ""
                } else {
                    "PC Interactive Playground — Languages, YAML, Kubernetes, Terraform & SQL"
                },
                actions = {
                    AppButton(
                        text = "New Code Prep",
                        onClick = { viewModel.openCreateDialog() },
                        leadingIcon = Icons.Default.Add,
                        compactHeight = true
                    )
                }
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = spacing.xl),
                contentPadding = PaddingValues(top = spacing.md, bottom = spacing.xl),
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                item(key = "cp_runtime_strip") {
                    AppCard(
                        subtle = true,
                        contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.sm),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Terminal, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Built-in YAML/K8s/Terraform/JSON/SQLite validators always active.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textPrimary
                                )
                            }
                            val toolLabels = if (uiState.availableToolchains.isEmpty()) {
                                "Local CLI: none detected"
                            } else {
                                "Local CLI detected: ${uiState.availableToolchains.joinToString(", ") { it.label }}"
                            }
                            AppBadge(text = toolLabels, color = colors.info, containerColor = colors.infoSoft)
                        }
                    }
                }

                if (uiState.allSets.isNotEmpty()) {
                    item(key = "cp_filters") {
                        AppCard(
                            subtle = true,
                            contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.xs),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SelectionChips(
                                options = categoryOptions,
                                isSelected = { it == uiState.selectedCategory },
                                onSelect = viewModel::selectCategory,
                                scrollable = true
                            )
                        }
                    }
                }

                when {
                    uiState.isLoading && uiState.allSets.isEmpty() -> {
                        item(key = "cp_loading") {
                            Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    }
                    uiState.filteredSets.isEmpty() -> {
                        item(key = "cp_empty") {
                            EmptyState(
                                icon = Icons.Default.Code,
                                title = if (uiState.allSets.isEmpty()) "No Code Prep Sets Yet" else "No Matching Code Prep Sets",
                                description = "Generate hands-on coding, partial-code completion, YAML, Kubernetes, Terraform, and SQL challenges with per-question validation and short explanations.",
                                actionLabel = "New Code Prep",
                                actionIcon = Icons.Default.Add,
                                onAction = { viewModel.openCreateDialog() }
                            )
                        }
                    }
                    else -> {
                        val rows = uiState.filteredSets.chunked(2)
                        items(rows.size, key = { idx -> "cp_row_$idx" }) { rowIdx ->
                            val pair = rows[rowIdx]
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(spacing.md)
                            ) {
                                pair.forEach { set ->
                                    val savedCount = uiState.questionCounts[set.id] ?: set.totalQuestions
                                    DesktopCodePrepCard(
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

    if (uiState.showCreateDialog) {
        CreateCodePrepDialog(
            enrolledCourses = uiState.enrolledCourses,
            preselectedCourseId = uiState.preselectedCourseId,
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
            title = { Text("Delete Code Prep Set?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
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

@Composable
private fun DesktopCodePrepCard(
    set: CodePrepSetEntity,
    savedCount: Int,
    onStartOrResume: () -> Unit,
    onViewResults: () -> Unit,
    onResumeGeneration: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val sdf = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }

    val statusColor = when (set.status) {
        CodePrepSessionStatus.COMPLETED -> if (set.scorePercentage >= 70) colors.success else colors.warning
        CodePrepSessionStatus.IN_PROGRESS -> colors.primary
        CodePrepSessionStatus.PARTIAL -> colors.warning
        CodePrepSessionStatus.GENERATING -> colors.info
        CodePrepSessionStatus.NOT_STARTED -> colors.textMuted
    }
    val statusLabel = when (set.status) {
        CodePrepSessionStatus.COMPLETED -> "${set.scorePercentage}% (${set.passedCount}/${set.totalQuestions})"
        CodePrepSessionStatus.IN_PROGRESS -> "${set.passedCount}/$savedCount Passed"
        CodePrepSessionStatus.PARTIAL -> "Partial ($savedCount/${set.totalQuestions})"
        CodePrepSessionStatus.GENERATING -> "Generating..."
        CodePrepSessionStatus.NOT_STARTED -> "Ready"
    }

    AppCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                AppBadge(text = set.language.uppercase(), color = colors.primary)
                AppBadge(text = set.category.shortLabel, color = colors.secondary)
                AppBadge(text = statusLabel, color = statusColor)
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = colors.textMuted, modifier = Modifier.size(16.dp))
            }
        }

        Spacer(modifier = Modifier.height(spacing.xs))
        Text(
            text = set.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(spacing.xxs))
        Text(
            text = "${set.totalQuestions} challenges • ${set.difficulty} • ${set.modeMix.label} • ${sdf.format(Date(set.createdAt))}",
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
            when (set.status) {
                CodePrepSessionStatus.COMPLETED -> {
                    AppButton(
                        text = "View Review",
                        onClick = onViewResults,
                        variant = AppButtonVariant.TONAL,
                        compactHeight = true,
                        modifier = Modifier.weight(1f)
                    )
                    AppButton(
                        text = "Open Playground",
                        onClick = onStartOrResume,
                        leadingIcon = Icons.Default.Code,
                        compactHeight = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                CodePrepSessionStatus.GENERATING, CodePrepSessionStatus.PARTIAL -> {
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
                        text = if (set.status == CodePrepSessionStatus.IN_PROGRESS) "Resume Prep" else "Start Prep",
                        onClick = onStartOrResume,
                        leadingIcon = Icons.Default.PlayArrow,
                        compactHeight = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun CreateCodePrepDialog(
    enrolledCourses: List<StudyPathSummary>,
    preselectedCourseId: String?,
    onDismiss: () -> Unit,
    onConfirm: (
        pathId: String?,
        title: String,
        category: CodePrepCategory,
        topicLabel: String,
        language: String,
        difficulty: String,
        modeMix: CodePrepModeMix,
        count: Int,
        customFocusPrompt: String
    ) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var selectedCategory by remember { mutableStateOf(CodePrepCategory.LANGUAGES) }
    val presetsForCategory = remember(selectedCategory) { CodePrepCatalog.presetsForCategory(selectedCategory) }
    var selectedPreset by remember { mutableStateOf(presetsForCategory.first()) }
    var topicLabel by remember { mutableStateOf(selectedPreset.label) }
    var languageInput by remember { mutableStateOf(selectedPreset.language) }
    var titleInput by remember { mutableStateOf("") }
    var selectedDifficulty by remember { mutableStateOf("INTERMEDIATE") }
    var selectedModeMix by remember { mutableStateOf(CodePrepModeMix.MIXED) }
    var selectedCount by remember { mutableStateOf(6) }
    var selectedCourseId by remember { mutableStateOf(preselectedCourseId) }
    var customPrompt by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Code Prep Session", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .width(620.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                SectionHeader(title = "Track")
                SelectionChips(
                    options = CodePrepCategory.entries.map { SelectionChipOption(it, it.shortLabel) },
                    isSelected = { it == selectedCategory },
                    onSelect = { cat ->
                        selectedCategory = cat
                        val nextPreset = CodePrepCatalog.presetsForCategory(cat).first()
                        selectedPreset = nextPreset
                        topicLabel = nextPreset.label
                        languageInput = nextPreset.language
                    },
                    scrollable = true
                )

                SectionHeader(title = "Topic Preset")
                SelectionChips(
                    options = presetsForCategory.map { SelectionChipOption(it, it.label) },
                    isSelected = { it.id == selectedPreset.id },
                    onSelect = { preset ->
                        selectedPreset = preset
                        topicLabel = preset.label
                        languageInput = preset.language
                    },
                    scrollable = true
                )

                Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    AppTextField(
                        value = topicLabel,
                        onValueChange = { topicLabel = it },
                        label = "Topic / Technology",
                        placeholder = "e.g., Kubernetes RBAC, Terraform AWS VPC, Python Async",
                        modifier = Modifier.weight(1.4f)
                    )
                    AppTextField(
                        value = languageInput,
                        onValueChange = { languageInput = it },
                        label = "Playground Syntax",
                        placeholder = "python / yaml / kubernetes / terraform / sql",
                        modifier = Modifier.weight(1f)
                    )
                }

                AppTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = "Session Title (Optional)",
                    placeholder = "Auto-named from topic if left blank",
                    modifier = Modifier.fillMaxWidth()
                )

                SectionHeader(title = "Question Style Mix")
                SelectionChips(
                    options = CodePrepModeMix.entries.map { SelectionChipOption(it, it.label) },
                    isSelected = { it == selectedModeMix },
                    onSelect = { selectedModeMix = it },
                    scrollable = true
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.md)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        SectionHeader(title = "Difficulty")
                        SelectionChips(
                            options = listOf("BEGINNER", "INTERMEDIATE", "ADVANCED").map { SelectionChipOption(it, it.lowercase().replaceFirstChar { c -> c.uppercase() }) },
                            isSelected = { it == selectedDifficulty },
                            onSelect = { selectedDifficulty = it },
                            scrollable = true
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        SectionHeader(title = "Challenge Count")
                        SelectionChips(
                            options = listOf(3, 5, 6, 8, 10, 12).map { SelectionChipOption(it, "$it Qs") },
                            isSelected = { it == selectedCount },
                            onSelect = { selectedCount = it },
                            scrollable = true
                        )
                    }
                }

                if (enrolledCourses.isNotEmpty()) {
                    SectionHeader(title = "Link Course (Optional)")
                    SelectionChips(
                        options = listOf(SelectionChipOption<String?>(null, "Standalone")) +
                            enrolledCourses.map { SelectionChipOption<String?>(it.studyPath.id, it.studyPath.topic.ifBlank { it.studyPath.title }) },
                        isSelected = { it == selectedCourseId },
                        onSelect = { selectedCourseId = it },
                        scrollable = true
                    )
                }

                AppTextField(
                    value = customPrompt,
                    onValueChange = { customPrompt = it },
                    label = "Custom Focus (Optional)",
                    placeholder = "e.g., Focus on multi-stage builds, liveness probes, or IAM least privilege",
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            AppButton(
                text = "Generate ($selectedCount Qs)",
                onClick = {
                    val guidance = if (customPrompt.isBlank()) selectedPreset.promptGuidance else "${selectedPreset.promptGuidance} $customPrompt"
                    onConfirm(
                        selectedCourseId,
                        titleInput,
                        selectedCategory,
                        topicLabel,
                        languageInput,
                        selectedDifficulty,
                        selectedModeMix,
                        selectedCount,
                        guidance
                    )
                },
                leadingIcon = Icons.Default.AutoAwesome,
                compactHeight = true
            )
        },
        dismissButton = {
            AppButton(text = "Cancel", onClick = onDismiss, variant = AppButtonVariant.GHOST, compactHeight = true)
        }
    )
}

@Composable
private fun CodePrepGenerationDialog(
    progress: GenerationProgress,
    onCancel: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Generating Code Prep", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                if (progress.total > 0) {
                    Text(
                        "${progress.done}/${progress.total} challenges prepared",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary
                    )
                    LinearProgressIndicator(
                        progress = { (progress.done.toFloat() / progress.total.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Text(
                    progress.status.ifBlank { "Synthesizing code templates, test specs, and explanations..." },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
            }
        },
        confirmButton = {
            AppButton(text = "Cancel", onClick = onCancel, variant = AppButtonVariant.DESTRUCTIVE, compactHeight = true)
        }
    )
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
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showNavigator by remember { mutableStateOf(true) }
    val editorFocusRequester = remember { FocusRequester() }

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
                else -> {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        // Left Pane: Specification + Validation Result + Short Explanation + Solution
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
                            modifier = Modifier
                                .weight(0.42f)
                                .fillMaxHeight()
                        )

                        if (!colors.isBorderless) {
                            Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(colors.border))
                        }

                        // Right Pane: Interactive Code Playground Editor
                        CodePrepEditorPane(
                            uiState = uiState,
                            question = activeQuestion,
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

                        // Far-right Navigator Sidebar (unrestricted access to any question)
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
            val verdictColor = if (feedback.isPassed) colors.success else colors.danger
            val verdictBg = if (feedback.isPassed) colors.successSoft else colors.dangerSoft
            AppCard(
                borderColor = verdictColor.copy(alpha = 0.6f)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = verdictBg
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.sm, vertical = spacing.xs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                            Icon(
                                imageVector = if (feedback.isPassed) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = verdictColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = feedback.verdictTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = verdictColor
                            )
                        }
                        AppBadge(text = "${feedback.score}%", color = verdictColor)
                    }
                }

                if (feedback.diagnostics.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(spacing.xs))
                    feedback.diagnostics.forEach { diag ->
                        Text(
                            text = "• $diag",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary
                        )
                    }
                }

                if (feedback.runtimeOutput.isNotBlank()) {
                    Spacer(modifier = Modifier.height(spacing.xs))
                    SectionHeader(title = if (feedback.usedLocalSandbox) "Local Sandbox Output" else "Execution Output")
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = CodeBackgroundDark,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = feedback.runtimeOutput,
                            style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = Color(0xFFE6EDF3)),
                            modifier = Modifier.padding(spacing.sm).horizontalScroll(rememberScrollState())
                        )
                    }
                }

                val explanation = feedback.shortExplanation.ifBlank { question.shortExplanation }
                if (explanation.isNotBlank()) {
                    Spacer(modifier = Modifier.height(spacing.xs))
                    HorizontalDivider(color = colors.border)
                    Spacer(modifier = Modifier.height(spacing.xs))
                    SectionHeader(title = "Short Explanation")
                    Text(
                        text = explanation,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary
                    )
                }

                Spacer(modifier = Modifier.height(spacing.sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    AppButton(
                        text = "Retry",
                        onClick = onRetryFocus,
                        variant = AppButtonVariant.OUTLINED,
                        leadingIcon = Icons.Default.Refresh,
                        compactHeight = true
                    )
                    if (!question.solutionRevealed) {
                        AppButton(
                            text = "Reveal Solution",
                            onClick = onRevealSolution,
                            variant = AppButtonVariant.TONAL,
                            leadingIcon = Icons.Default.Visibility,
                            compactHeight = true
                        )
                    }
                    if (hasNext) {
                        AppButton(
                            text = "Next Question",
                            onClick = onNextQuestion,
                            trailingIcon = Icons.AutoMirrored.Filled.ArrowForward,
                            compactHeight = true
                        )
                    }
                }
            }
        }

        if (question.solutionRevealed) {
            AppCard(borderColor = colors.info.copy(alpha = 0.55f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader(title = "Reference Solution")
                    AppButton(
                        text = "Load into Editor",
                        onClick = onLoadSolutionToEditor,
                        variant = AppButtonVariant.OUTLINED,
                        compactHeight = true
                    )
                }
                Spacer(modifier = Modifier.height(spacing.xs))
                CodeBlockView(
                    code = question.referenceSolution,
                    language = question.language,
                    modifier = Modifier.fillMaxWidth()
                )
                if (feedback == null && question.shortExplanation.isNotBlank()) {
                    Spacer(modifier = Modifier.height(spacing.xs))
                    SectionHeader(title = "Short Explanation")
                    Text(
                        text = question.shortExplanation,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun CodePrepEditorPane(
    uiState: CodePrepPlaygroundUiState,
    question: CodePrepQuestionEntity,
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
        // Editor Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.header)
                .padding(horizontal = spacing.md, vertical = spacing.xs),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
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

        // Code Editor Surface with synchronized line numbers and horizontal scroll
        val verticalScroll = rememberScrollState()
        val horizontalScroll = rememberScrollState()
        val lines = remember(fieldValue.text) { fieldValue.text.split('\n') }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(CodeBackgroundDark)
                .padding(spacing.sm)
        ) {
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
                    lines.indices.forEach { idx ->
                        Text(
                            text = "${idx + 1}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            lineHeight = 22.sp,
                            color = Color(0xFF6E7681)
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
                            color = Color(0xFFE6EDF3)
                        ),
                        cursorBrush = SolidColor(Color(0xFF58A6FF)),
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

        HorizontalDivider(color = colors.border)

        // Bottom Control Bar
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

@Composable
fun DesktopCodePrepResultScreen(
    setId: String,
    onNavigateBack: () -> Unit,
    onReopenPlayground: (String) -> Unit,
    viewModel: CodePrepResultViewModel = openEdViewModel()
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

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
        ) {
            AppTopBar(
                title = "Code Prep Summary",
                subtitle = set?.title,
                onNavigateBack = onNavigateBack,
                actions = {
                    if (set != null) {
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
                        CircularProgressIndicator()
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
                                .width(320.dp)
                                .fillMaxHeight()
                                .background(colors.sidebar)
                                .padding(spacing.lg),
                            verticalArrangement = Arrangement.spacedBy(spacing.md)
                        ) {
                            val scoreColor = if (set.scorePercentage >= 70) colors.success else colors.warning
                            AppCard(borderColor = scoreColor.copy(alpha = 0.5f)) {
                                SectionHeader(title = "Validation Score")
                                Text(
                                    text = "${set.scorePercentage}%",
                                    style = MaterialTheme.typography.displaySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = scoreColor
                                )
                                Spacer(modifier = Modifier.height(spacing.xs))
                                Text(
                                    text = "Passed: ${set.passedCount}/${uiState.questions.size}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.success
                                )
                                Text(
                                    text = "Time: ${formatRemainingClock(set.timeSpentSeconds)} • ${set.language.uppercase()}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textMuted
                                )
                            }
                        }

                        if (!colors.isBorderless) {
                            Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(colors.border))
                        }

                        Column(modifier = Modifier.weight(1f).fillMaxHeight().padding(spacing.lg)) {
                            SelectionChips(
                                options = CodePrepResultFilter.entries.map { SelectionChipOption(it, it.label) },
                                isSelected = { it == uiState.selectedFilter },
                                onSelect = viewModel::selectFilter,
                                scrollable = true
                            )
                            Spacer(modifier = Modifier.height(spacing.sm))
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(spacing.md),
                                contentPadding = PaddingValues(bottom = spacing.lg)
                            ) {
                                items(uiState.filteredQuestions, key = { it.id }) { q ->
                                    DesktopCodePrepReviewCard(q)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopCodePrepReviewCard(question: CodePrepQuestionEntity) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val badgeColor = when (question.validationStatus) {
        CodePrepValidationStatus.PASSED -> colors.success
        CodePrepValidationStatus.ASSISTED -> colors.info
        CodePrepValidationStatus.FAILED -> colors.danger
        CodePrepValidationStatus.UNANSWERED -> colors.textMuted
    }
    val feedback = remember(question.lastFeedbackJson) {
        CodePrepPlaygroundUiState.parseFeedbackSafely(question.lastFeedbackJson)
    }

    AppCard(borderColor = badgeColor.copy(alpha = 0.45f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppBadge(text = "Q${question.questionIndex + 1} • ${question.validationStatus.name}", color = badgeColor)
            AppBadge(text = question.language.uppercase(), color = colors.primary)
            AppBadge(text = question.challengeMode.shortTag, color = colors.secondary)
        }
        Spacer(modifier = Modifier.height(spacing.xs))
        Text(
            text = question.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(spacing.xs))
        RichMarkdownRenderer(markdown = question.promptMarkdown, onChapterClick = {})

        if (question.userCode.isNotBlank()) {
            Spacer(modifier = Modifier.height(spacing.sm))
            SectionHeader(title = "Your Code")
            CodeBlockView(code = question.userCode, language = question.language)
        }

        if (question.referenceSolution.isNotBlank()) {
            Spacer(modifier = Modifier.height(spacing.sm))
            SectionHeader(title = "Reference Solution")
            CodeBlockView(code = question.referenceSolution, language = question.language)
        }

        val explanation = feedback?.shortExplanation?.ifBlank { null } ?: question.shortExplanation
        if (explanation.isNotBlank()) {
            Spacer(modifier = Modifier.height(spacing.sm))
            AppCard(subtle = true, contentPadding = PaddingValues(spacing.sm)) {
                SectionHeader(title = "Short Explanation")
                Text(explanation, style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
            }
        }
    }
}
