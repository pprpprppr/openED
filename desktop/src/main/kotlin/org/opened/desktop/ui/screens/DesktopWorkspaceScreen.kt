package org.opened.desktop.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.opened.app.core.ai.AcademicDomainClassifier
import org.opened.app.core.database.model.ChapterStatus
import org.opened.app.core.database.model.StudyPathWithModules
import org.opened.app.ui.components.InlineRefineBottomSheet
import org.opened.app.ui.components.RichMarkdownRenderer
import org.opened.app.ui.components.SocraticQaBottomSheet
import org.opened.app.ui.components.SocraticQaSection
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppIconButton
import org.opened.app.ui.designsystem.EmptyState
import org.opened.app.ui.mastery.MasteryBottomSheet
import org.opened.app.ui.platform.PlatformBackHandler
import org.opened.app.ui.platform.openEdViewModel
import org.opened.app.ui.theme.AppTheme
import org.opened.app.ui.workspace.CourseWorkspaceViewModel
import org.opened.app.ui.workspace.RevisionHistoryBottomSheet

@Composable
fun DesktopWorkspaceScreen(
    pathId: String,
    initialChapterId: String? = null,
    onNavigateBack: () -> Unit,
    onNavigateToMockTests: () -> Unit,
    viewModel: CourseWorkspaceViewModel = openEdViewModel()
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showSyllabusSidebar by remember { mutableStateOf(true) }
    val readerListState = rememberLazyListState()

    LaunchedEffect(pathId, initialChapterId) {
        viewModel.initWorkspace(pathId, initialChapterId)
    }

    LaunchedEffect(uiState.errorMessage, uiState.statusMessage) {
        val msg = uiState.errorMessage ?: uiState.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearErrorMessage()
            viewModel.clearStatusMessage()
        }
    }

    PlatformBackHandler {
        if (uiState.isStreaming) {
            viewModel.cancelChapterStreaming()
        }
        onNavigateBack()
    }

    val currentChapter = uiState.chapterDetails?.chapter
    val chapterDetails = uiState.chapterDetails
    val hasContent = currentChapter != null && currentChapter.markdownContent.isNotBlank()

    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(colors.background)
        ) {
            AnimatedVisibility(visible = showSyllabusSidebar && uiState.pathWithModules != null) {
                uiState.pathWithModules?.let { path ->
                    DesktopSyllabusPanel(
                        pathWithModules = path,
                        activeChapterId = uiState.activeChapterId,
                        isExpandingCourse = uiState.isExpandingCourse,
                        onSelectChapter = { viewModel.selectChapter(it) },
                        onExpandCourse = { viewModel.expandCourseSyllabus() },
                        onNavigateToMockTests = onNavigateToMockTests
                    )
                }
            }

            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Surface(
                    color = colors.header,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = AppTheme.sizes.topBarHeight)
                                .padding(horizontal = spacing.md, vertical = spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                AppIconButton(
                                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = colors.textPrimary,
                                    onClick = {
                                        if (uiState.isStreaming) viewModel.cancelChapterStreaming()
                                        onNavigateBack()
                                    }
                                )
                                AppIconButton(
                                    icon = Icons.AutoMirrored.Filled.MenuOpen,
                                    contentDescription = "Toggle Syllabus",
                                    tint = colors.primary,
                                    onClick = { showSyllabusSidebar = !showSyllabusSidebar }
                                )
                                Spacer(modifier = Modifier.width(spacing.xs))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = currentChapter?.title ?: uiState.pathWithModules?.studyPath?.title ?: "Workspace",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = uiState.pathWithModules?.studyPath?.title.orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(spacing.sm))

                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                if (hasContent && !uiState.isStreaming) {
                                    WorkspaceToolbarButton(
                                        icon = Icons.Default.School,
                                        label = "Mastery",
                                        onClick = { viewModel.openMasterySheet() }
                                    )
                                    WorkspaceToolbarButton(
                                        icon = Icons.AutoMirrored.Filled.Chat,
                                        label = "Ask AI",
                                        onClick = { viewModel.openSocraticQaSheet() }
                                    )
                                    WorkspaceToolbarButton(
                                        icon = Icons.Default.Tune,
                                        label = "Refine",
                                        onClick = { viewModel.openRefineSheet() }
                                    )
                                    WorkspaceToolbarButton(
                                        icon = Icons.Default.History,
                                        label = "History",
                                        onClick = { viewModel.openRevisionSheet() }
                                    )
                                    WorkspaceToolbarButton(
                                        icon = Icons.Default.Refresh,
                                        label = "Regen",
                                        onClick = { viewModel.generateChapterContent() }
                                    )
                                }
                                WorkspaceToolbarButton(
                                    icon = Icons.AutoMirrored.Filled.Assignment,
                                    label = "Exam Prep",
                                    onClick = onNavigateToMockTests
                                )
                            }
                        }
                        HorizontalDivider(color = colors.border)
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    val pathWithModules = uiState.pathWithModules
                    when {
                        pathWithModules != null && pathWithModules.allChapters.isEmpty() -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(spacing.sm),
                                    modifier = Modifier.widthIn(max = 520.dp).padding(spacing.lg)
                                ) {
                                    EmptyState(
                                        icon = Icons.AutoMirrored.Filled.MenuBook,
                                        title = "Exam Prep Course",
                                        description = "\"${pathWithModules.studyPath.title}\" is set up for mock exams. Generate study modules or open Exam Prep.",
                                        actionLabel = if (uiState.isExpandingCourse) "Generating Syllabus..." else "Generate Syllabus",
                                        actionIcon = Icons.Default.AutoAwesome,
                                        onAction = { if (!uiState.isExpandingCourse) viewModel.generateSyllabusForCourse() }
                                    )
                                    AppButton(
                                        text = "Open Exam Prep",
                                        onClick = onNavigateToMockTests,
                                        leadingIcon = Icons.AutoMirrored.Filled.Assignment,
                                        variant = AppButtonVariant.OUTLINED
                                    )
                                }
                            }
                        }

                        currentChapter == null -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = colors.primary)
                            }
                        }

                        else -> {
                            val displayMarkdown = remember(
                                uiState.streamingContent,
                                uiState.isStreaming,
                                currentChapter.id,
                                currentChapter.markdownContent,
                                currentChapter.title
                            ) {
                                val raw = if (uiState.isStreaming && !uiState.streamingContent.isNullOrBlank()) {
                                    uiState.streamingContent.orEmpty()
                                } else {
                                    currentChapter.markdownContent
                                }
                                stripChapterTitleHeading(raw, currentChapter.title)
                            }

                            Column(modifier = Modifier.fillMaxSize()) {
                                if (uiState.isStreaming) {
                                    Surface(color = colors.primarySoft, modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.xs),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp,
                                                    color = colors.primary
                                                )
                                                Spacer(modifier = Modifier.width(spacing.sm))
                                                Text(
                                                    text = "Streaming lesson via ${uiState.activeProviderName}...",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = colors.primary,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                            AppButton(
                                                text = "Stop",
                                                onClick = { viewModel.cancelChapterStreaming() },
                                                leadingIcon = Icons.Default.Stop,
                                                variant = AppButtonVariant.DESTRUCTIVE,
                                                compactHeight = true
                                            )
                                        }
                                    }
                                }

                                Box(
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    LazyColumn(
                                        state = readerListState,
                                        modifier = Modifier
                                            .widthIn(max = AppTheme.sizes.maxReadingWidth)
                                            .fillMaxSize(),
                                        contentPadding = PaddingValues(horizontal = spacing.lg, vertical = spacing.md),
                                        verticalArrangement = Arrangement.spacedBy(spacing.md)
                                    ) {
                                        if (displayMarkdown.isBlank() && !uiState.isStreaming) {
                                            item {
                                                EmptyState(
                                                    icon = Icons.Default.AutoAwesome,
                                                    title = currentChapter.title,
                                                    description = currentChapter.summary.ifBlank {
                                                        "Generate rich explanations, code/math blocks, diagrams, and interactive cross-links."
                                                    },
                                                    actionLabel = "Generate Lesson",
                                                    actionIcon = Icons.Default.AutoAwesome,
                                                    onAction = { viewModel.generateChapterContent() }
                                                )
                                            }
                                        } else {
                                            item(key = "chapter_body_${currentChapter.id}") {
                                                AppCard(
                                                    contentPadding = PaddingValues(spacing.lg),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    RichMarkdownRenderer(
                                                        markdown = displayMarkdown,
                                                        onChapterClick = { targetTitle ->
                                                            viewModel.navigateToChapterByTitle(targetTitle)
                                                        },
                                                        isStreaming = uiState.isStreaming
                                                    )
                                                }
                                            }

                                            if (chapterDetails != null && !uiState.isStreaming) {
                                                item(key = "socratic_${currentChapter.id}") {
                                                    SocraticQaSection(
                                                        qas = chapterDetails.qas,
                                                        isAskingQuestion = uiState.isAskingQuestion,
                                                        onAskQuestion = { viewModel.askSocraticQuestion(it) },
                                                        onAppendToChapter = { viewModel.appendQaToChapter(it) },
                                                        onChapterClick = { viewModel.navigateToChapterByTitle(it) }
                                                    )
                                                }

                                                item(key = "mastery_footer_${currentChapter.id}") {
                                                    AppCard(
                                                        containerColor = colors.primarySoft.copy(alpha = 0.28f),
                                                        borderColor = colors.primary.copy(alpha = 0.35f),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.SpaceBetween
                                                        ) {
                                                            Column(modifier = Modifier.weight(1f)) {
                                                                Text(
                                                                    text = "Mastery Check & Recall",
                                                                    style = MaterialTheme.typography.titleMedium,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    color = colors.textPrimary
                                                                )
                                                                Text(
                                                                    text = "Test retention with an adaptive quiz or Feynman explanation.",
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                    color = colors.textMuted
                                                                )
                                                            }
                                                            Spacer(modifier = Modifier.width(spacing.sm))
                                                            AppButton(
                                                                text = "Test Mastery",
                                                                onClick = { viewModel.openMasterySheet() },
                                                                leadingIcon = Icons.Default.School,
                                                                variant = AppButtonVariant.PRIMARY,
                                                                compactHeight = true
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
                    }
                }
            }
        }
    }

    val activeDomain = remember(uiState.pathWithModules, currentChapter) {
        AcademicDomainClassifier.detectAcademicDomain(
            topic = uiState.pathWithModules?.studyPath?.topic.orEmpty(),
            courseTitle = uiState.pathWithModules?.studyPath?.title.orEmpty(),
            chapterTitle = currentChapter?.title.orEmpty()
        )
    }

    if (uiState.showRefineSheet) {
        InlineRefineBottomSheet(
            selectedSnippet = uiState.refineSnippet.orEmpty(),
            isRefining = uiState.isRefining,
            onDismiss = { viewModel.closeRefineSheet() },
            onApplyRefinement = { snippet, action, customPrompt ->
                viewModel.applyRefinement(action, customPrompt, snippet)
            },
            domain = activeDomain
        )
    }

    if (uiState.showMasterySheet && currentChapter != null) {
        MasteryBottomSheet(
            chapterId = currentChapter.id,
            onDismiss = { viewModel.closeMasterySheet() }
        )
    }

    if (uiState.showRevisionSheet && chapterDetails != null) {
        RevisionHistoryBottomSheet(
            revisions = chapterDetails.revisions,
            onRestoreRevision = { viewModel.restoreRevision(it) },
            onDismiss = { viewModel.closeRevisionSheet() }
        )
    }

    if (uiState.showSocraticQaSheet && chapterDetails != null) {
        SocraticQaBottomSheet(
            qas = chapterDetails.qas,
            isAskingQuestion = uiState.isAskingQuestion,
            onAskQuestion = { viewModel.askSocraticQuestion(it) },
            onAppendToChapter = { qa -> viewModel.appendQaToChapter(qa) },
            onChapterClick = { title -> viewModel.navigateToChapterByTitle(title) },
            onDismiss = { viewModel.closeSocraticQaSheet() }
        )
    }
}

@Composable
private fun DesktopSyllabusPanel(
    pathWithModules: StudyPathWithModules,
    activeChapterId: String?,
    isExpandingCourse: Boolean,
    onSelectChapter: (String) -> Unit,
    onExpandCourse: () -> Unit,
    onNavigateToMockTests: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val expandedModules = remember(pathWithModules.studyPath.id) {
        mutableStateMapOf<String, Boolean>().apply {
            pathWithModules.modules.forEach { put(it.module.id, true) }
        }
    }
    val sortedModules = remember(pathWithModules) { pathWithModules.sortedModules }
    val progress = pathWithModules.calculatedProgress.coerceIn(0f, 1f)

    Row(modifier = Modifier.width(280.dp).fillMaxHeight()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(colors.sidebar)
        ) {
            Column(modifier = Modifier.padding(spacing.md)) {
                AppBadge(text = pathWithModules.studyPath.userLevel, color = colors.primary)
                Spacer(modifier = Modifier.height(spacing.xs))
                Text(
                    text = pathWithModules.studyPath.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(spacing.xs))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${pathWithModules.completedChaptersCount}/${pathWithModules.totalChaptersCount} chapters",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                    Text(
                        text = "${(progress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.primary
                    )
                }
                Spacer(modifier = Modifier.height(spacing.xxs))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(MaterialTheme.shapes.small),
                    color = colors.primary,
                    trackColor = colors.surfaceSubtle
                )
            }

            HorizontalDivider(color = colors.border)

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                items(sortedModules, key = { it.module.id }) { mod ->
                    val isExpanded = expandedModules[mod.module.id] != false
                    val modInteraction = remember { MutableInteractionSource() }
                    val modHovered by modInteraction.collectIsHoveredAsState()
                    val modFocused by modInteraction.collectIsFocusedAsState()

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = AppTheme.sizes.minTouchTarget)
                            .clip(MaterialTheme.shapes.small)
                            .clickable(
                                interactionSource = modInteraction,
                                indication = androidx.compose.material3.ripple(),
                                onClick = { expandedModules[mod.module.id] = !isExpanded }
                            ),
                        shape = MaterialTheme.shapes.small,
                        color = if (modHovered) colors.surfaceHover else colors.surfaceSubtle,
                        border = if (modFocused) BorderStroke(1.5.dp, colors.primary) else null
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = mod.module.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (isExpanded) "Collapse module" else "Expand module",
                                tint = colors.textMuted,
                                modifier = Modifier.size(AppTheme.sizes.iconSm)
                            )
                        }
                    }

                    if (isExpanded) {
                        mod.sortedChapters.forEach { ch ->
                            val isActive = ch.id == activeChapterId
                            val chInteraction = remember(ch.id) { MutableInteractionSource() }
                            val chHovered by chInteraction.collectIsHoveredAsState()
                            val chFocused by chInteraction.collectIsFocusedAsState()
                            val statusIcon = when (ch.status) {
                                ChapterStatus.COMPLETED -> Icons.Default.CheckCircle
                                ChapterStatus.GENERATING -> Icons.Default.AutoAwesome
                                ChapterStatus.PENDING -> Icons.Default.RadioButtonUnchecked
                            }
                            val statusColor = when (ch.status) {
                                ChapterStatus.COMPLETED -> colors.success
                                ChapterStatus.GENERATING -> colors.warning
                                ChapterStatus.PENDING -> colors.textMuted
                            }
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = AppTheme.sizes.minTouchTarget)
                                    .padding(start = spacing.xs, top = 2.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable(
                                        interactionSource = chInteraction,
                                        indication = androidx.compose.material3.ripple(),
                                        onClick = { onSelectChapter(ch.id) }
                                    ),
                                shape = MaterialTheme.shapes.small,
                                color = when {
                                    isActive -> colors.primarySoft
                                    chHovered -> colors.surfaceHover
                                    else -> colors.sidebar
                                },
                                border = when {
                                    chFocused -> BorderStroke(1.5.dp, colors.primary)
                                    isActive -> BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f))
                                    else -> null
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = statusIcon,
                                        contentDescription = null,
                                        tint = if (isActive) colors.primary else statusColor,
                                        modifier = Modifier.size(AppTheme.sizes.iconXs)
                                    )
                                    Spacer(modifier = Modifier.width(spacing.xs))
                                    Text(
                                        text = ch.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isActive) colors.primary else colors.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.border)

            Column(
                modifier = Modifier.padding(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                AppButton(
                    text = if (isExpandingCourse) "Expanding..." else "Add 2 Modules",
                    onClick = onExpandCourse,
                    enabled = !isExpandingCourse,
                    loading = isExpandingCourse,
                    leadingIcon = Icons.Default.Add,
                    variant = AppButtonVariant.OUTLINED,
                    compactHeight = true,
                    modifier = Modifier.fillMaxWidth()
                )
                AppButton(
                    text = "Exam Prep",
                    onClick = onNavigateToMockTests,
                    leadingIcon = Icons.AutoMirrored.Filled.Assignment,
                    variant = AppButtonVariant.TONAL,
                    compactHeight = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(colors.border))
    }
}

@Composable
private fun WorkspaceToolbarButton(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    onClick: () -> Unit
) {
    AppButton(
        text = label,
        onClick = onClick,
        leadingIcon = icon,
        variant = if (active) AppButtonVariant.TONAL else AppButtonVariant.OUTLINED,
        compactHeight = true
    )
}

private val DESKTOP_CHAPTER_PREFIX_REGEX = Regex("^Chapter\\s+\\d+[:\\.\\-]?\\s*", RegexOption.IGNORE_CASE)

private fun stripChapterTitleHeading(markdown: String, chapterTitle: String): String {
    val lines = markdown.trimStart().lines()
    if (lines.isEmpty()) return markdown
    val firstLine = lines.first().trim()
    if (firstLine.startsWith("#") && !firstLine.startsWith("##")) {
        val headingText = firstLine.removePrefix("#").trim()
        val normalizedHeading = headingText.replace(DESKTOP_CHAPTER_PREFIX_REGEX, "").trim()
        val normalizedTitle = chapterTitle.replace(DESKTOP_CHAPTER_PREFIX_REGEX, "").trim()
        if (normalizedHeading.equals(normalizedTitle, ignoreCase = true) ||
            headingText.equals(chapterTitle, ignoreCase = true) ||
            headingText.startsWith("Chapter", ignoreCase = true)
        ) {
            return lines.drop(1).joinToString("\n").trimStart()
        }
    }
    return markdown
}
