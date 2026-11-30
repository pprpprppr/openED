package org.opened.app.ui.workspace

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.opened.app.core.ai.AcademicDomainClassifier
import org.opened.app.ui.components.InlineRefineBottomSheet
import org.opened.app.ui.components.RichMarkdownRenderer
import org.opened.app.ui.components.SocraticQaBottomSheet
import org.opened.app.ui.components.SocraticQaSection
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppIconButton
import org.opened.app.ui.designsystem.AppTopBar
import org.opened.app.ui.designsystem.EmptyState
import org.opened.app.ui.mastery.MasteryBottomSheet
import org.opened.app.ui.platform.PlatformBackHandler
import org.opened.app.ui.platform.openEdViewModel
import org.opened.app.ui.theme.AppTheme

@Composable
fun CourseWorkspaceScreen(
    pathId: String,
    initialChapterId: String?,
    onNavigateBack: () -> Unit,
    onNavigateToMockTests: () -> Unit = {},
    viewModel: CourseWorkspaceViewModel = openEdViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showOverflowMenu by remember { mutableStateOf(false) }
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    LaunchedEffect(pathId, initialChapterId) {
        viewModel.initWorkspace(pathId, initialChapterId)
    }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { error ->
            snackbarHostState.showSnackbar(error)
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        uiState.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    PlatformBackHandler {
        if (uiState.isStreaming) {
            viewModel.cancelChapterStreaming()
        }
        onNavigateBack()
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = colors.background
    ) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background),
            drawerContent = {
                CourseTreeDrawer(
                    pathWithModules = uiState.pathWithModules,
                    activeChapterId = uiState.activeChapterId,
                    isExpandingCourse = uiState.isExpandingCourse,
                    onChapterSelect = { chapterId ->
                        scope.launch { drawerState.close() }
                        viewModel.selectChapter(chapterId)
                    },
                    onExpandCourse = {
                        viewModel.expandCourseSyllabus()
                    },
                    onNavigateToMockTests = {
                        scope.launch { drawerState.close() }
                        onNavigateToMockTests()
                    }
                )
            }
        ) {
            val chapterDetails = uiState.chapterDetails
            val currentChapter = chapterDetails?.chapter
            val listState = rememberLazyListState()
            var isDockExpanded by rememberSaveable { mutableStateOf(false) }

            LaunchedEffect(listState.isScrollInProgress) {
                if (listState.isScrollInProgress && isDockExpanded) {
                    isDockExpanded = false
                }
            }

            Scaffold(
                containerColor = colors.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    AppTopBar(
                        title = currentChapter?.title ?: "Select Chapter",
                        subtitle = uiState.pathWithModules?.studyPath?.title,
                        leadingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AppIconButton(
                                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back to Courses",
                                    onClick = {
                                        if (uiState.isStreaming) {
                                            viewModel.cancelChapterStreaming()
                                        }
                                        onNavigateBack()
                                    }
                                )
                                AppIconButton(
                                    icon = Icons.Default.Menu,
                                    contentDescription = "Open Syllabus Drawer",
                                    onClick = { scope.launch { drawerState.open() } }
                                )
                            }
                        },
                        actions = {
                            if (currentChapter != null && currentChapter.markdownContent.isNotBlank() && !uiState.isStreaming) {
                                AppIconButton(
                                    icon = Icons.AutoMirrored.Filled.Assignment,
                                    contentDescription = "Exam Prep & Mock Tests",
                                    onClick = onNavigateToMockTests
                                )

                                Box {
                                    AppIconButton(
                                        icon = Icons.Default.MoreVert,
                                        contentDescription = "More options",
                                        onClick = { showOverflowMenu = true }
                                    )
                                    DropdownMenu(
                                        expanded = showOverflowMenu,
                                        onDismissRequest = { showOverflowMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Revision History") },
                                            leadingIcon = {
                                                Icon(imageVector = Icons.Default.History, contentDescription = null)
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                viewModel.openRevisionSheet()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Socratic Q&A") },
                                            leadingIcon = {
                                                Icon(imageVector = Icons.AutoMirrored.Filled.Chat, contentDescription = null)
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                viewModel.openSocraticQaSheet()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Refresh Content") },
                                            leadingIcon = {
                                                Icon(imageVector = Icons.Default.Refresh, contentDescription = null)
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                viewModel.generateChapterContent()
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    )
                },
                bottomBar = {}
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = spacing.screenHorizontal),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val pathWithModules = uiState.pathWithModules
                    if (pathWithModules != null && pathWithModules.allChapters.isEmpty()) {
                        Box(modifier = Modifier.widthIn(max = AppTheme.sizes.maxReadingWidth)) {
                            EmptyExamCoursePlaceholder(
                                courseTitle = pathWithModules.studyPath.title,
                                isGenerating = uiState.isExpandingCourse,
                                onNavigateToMockTests = onNavigateToMockTests,
                                onGenerateSyllabus = { viewModel.generateSyllabusForCourse() }
                            )
                        }
                    } else if (currentChapter == null) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = colors.primary)
                        }
                    } else {
                        val cleanMarkdown = remember(currentChapter.id, currentChapter.markdownContent, currentChapter.title) {
                            stripLeadingH1(currentChapter.markdownContent, currentChapter.title)
                        }

                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .widthIn(max = AppTheme.sizes.maxReadingWidth)
                                .fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 140.dp, top = spacing.xs)
                        ) {
                            item {
                                Column(modifier = Modifier.fillMaxWidth().padding(bottom = spacing.sm)) {
                                    Text(
                                        text = currentChapter.title,
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    if (currentChapter.summary.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(spacing.xxs))
                                        Text(
                                            text = currentChapter.summary,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.textMuted
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(spacing.sm))
                                    HorizontalDivider(color = colors.border)
                                }
                            }

                            if (currentChapter.markdownContent.isBlank() && !uiState.isStreaming) {
                                item {
                                    EmptyChapterCard(
                                        chapterTitle = currentChapter.title,
                                        providerName = uiState.activeProviderName,
                                        onGenerate = { viewModel.generateChapterContent() }
                                    )
                                }
                            }

                            if (uiState.isStreaming) {
                                item {
                                    StreamingHeaderBanner(
                                        providerName = uiState.activeProviderName,
                                        onStop = { viewModel.cancelChapterStreaming() }
                                    )
                                }
                                item {
                                    val currentMarkdown = uiState.streamingContent.orEmpty()
                                    if (currentMarkdown.isNotBlank()) {
                                        RichMarkdownRenderer(
                                            markdown = stripLeadingH1(currentMarkdown, currentChapter.title),
                                            onChapterClick = { viewModel.navigateToChapterByTitle(it) },
                                            selectable = false,
                                            isStreaming = true
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier.fillMaxWidth().padding(spacing.xl),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(color = colors.primary)
                                        }
                                    }
                                }
                            }

                            if (currentChapter.markdownContent.isNotBlank() && !uiState.isStreaming) {
                                item {
                                    RichMarkdownRenderer(
                                        markdown = cleanMarkdown,
                                        onChapterClick = { targetTitle ->
                                            viewModel.navigateToChapterByTitle(targetTitle)
                                        }
                                    )
                                }

                                item {
                                    Spacer(modifier = Modifier.height(spacing.lg))
                                    SocraticQaSection(
                                        qas = chapterDetails.qas,
                                        isAskingQuestion = uiState.isAskingQuestion,
                                        onAskQuestion = { viewModel.askSocraticQuestion(it) },
                                        onAppendToChapter = { qa -> viewModel.appendQaToChapter(qa) },
                                        onChapterClick = { viewModel.navigateToChapterByTitle(it) }
                                    )
                                }

                                item {
                                    Spacer(modifier = Modifier.height(spacing.md))
                                    AppCard(
                                        containerColor = colors.primarySoft.copy(alpha = 0.28f),
                                        borderColor = colors.primary.copy(alpha = 0.25f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.School,
                                                contentDescription = null,
                                                tint = colors.primary,
                                                modifier = Modifier.size(AppTheme.sizes.iconLg)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Mastery Challenge",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.textPrimary
                                                )
                                                Text(
                                                    text = "Verify retention with quiz or Feynman explanation.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.textMuted
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(spacing.sm))

                                        AppButton(
                                            text = "Test Mastery",
                                            onClick = { viewModel.openMasterySheet() },
                                            leadingIcon = Icons.Default.School,
                                            variant = AppButtonVariant.PRIMARY,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }

                                item {
                                    Spacer(modifier = Modifier.height(96.dp))
                                }
                            }
                        }
                    }

                    if (currentChapter != null && currentChapter.markdownContent.isNotBlank() && !uiState.isStreaming) {
                        Column(
                            modifier = Modifier
                                .align(if (isDockExpanded) Alignment.BottomCenter else Alignment.BottomEnd)
                                .navigationBarsPadding()
                                .padding(
                                    start = if (isDockExpanded) spacing.sm else 0.dp,
                                    end = spacing.sm,
                                    bottom = spacing.xs
                                ),
                            horizontalAlignment = if (isDockExpanded) Alignment.CenterHorizontally else Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            AnimatedVisibility(
                                visible = !isDockExpanded,
                                enter = fadeIn() + scaleIn(initialScale = 0.85f),
                                exit = fadeOut() + scaleOut(targetScale = 0.85f)
                            ) {
                                Surface(
                                    shape = MaterialTheme.shapes.extraLarge,
                                    tonalElevation = 4.dp,
                                    shadowElevation = 4.dp,
                                    color = colors.surface,
                                    border = BorderStroke(1.dp, colors.borderStrong),
                                    modifier = Modifier
                                        .heightIn(min = AppTheme.sizes.minTouchTarget)
                                        .clip(MaterialTheme.shapes.extraLarge)
                                        .clickable { isDockExpanded = true }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.xs),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            tint = colors.primary,
                                            modifier = Modifier.size(AppTheme.sizes.iconSm)
                                        )
                                        Text(
                                            text = "AI Tools",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textPrimary
                                        )
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowUp,
                                            contentDescription = "Expand AI tools",
                                            tint = colors.textMuted,
                                            modifier = Modifier.size(AppTheme.sizes.iconSm)
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(
                                visible = isDockExpanded,
                                enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
                                exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 })
                            ) {
                                Surface(
                                    shape = MaterialTheme.shapes.extraLarge,
                                    tonalElevation = 4.dp,
                                    shadowElevation = 6.dp,
                                    color = colors.surface,
                                    border = BorderStroke(1.dp, colors.borderStrong),
                                    modifier = Modifier
                                        .widthIn(max = 460.dp)
                                        .fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = spacing.xs, vertical = spacing.xxs),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        WorkspaceDockItem(
                                            icon = Icons.Default.AutoAwesome,
                                            label = "Refine",
                                            badgeCount = 0,
                                            accentColor = colors.primary,
                                            onClick = { viewModel.openRefineSheet() },
                                            modifier = Modifier.weight(1f)
                                        )
                                        WorkspaceDockItem(
                                            icon = Icons.Default.School,
                                            label = "Mastery",
                                            badgeCount = 0,
                                            accentColor = colors.secondary,
                                            onClick = { viewModel.openMasterySheet() },
                                            modifier = Modifier.weight(1f)
                                        )
                                        WorkspaceDockItem(
                                            icon = Icons.AutoMirrored.Filled.Chat,
                                            label = "Ask AI",
                                            badgeCount = 0,
                                            accentColor = colors.primary,
                                            onClick = { viewModel.openSocraticQaSheet() },
                                            modifier = Modifier.weight(1f)
                                        )
                                        AppIconButton(
                                            icon = Icons.Default.KeyboardArrowDown,
                                            contentDescription = "Minimize dock",
                                            tint = colors.textMuted,
                                            onClick = { isDockExpanded = false }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.showRefineSheet) {
                val domain = AcademicDomainClassifier.detectAcademicDomain(
                    topic = uiState.pathWithModules?.studyPath?.topic.orEmpty(),
                    courseTitle = uiState.pathWithModules?.studyPath?.title.orEmpty(),
                    chapterTitle = currentChapter?.title.orEmpty()
                )
                InlineRefineBottomSheet(
                    selectedSnippet = uiState.refineSnippet.orEmpty(),
                    isRefining = uiState.isRefining,
                    onDismiss = { viewModel.closeRefineSheet() },
                    onApplyRefinement = { snippet, action, customPrompt ->
                        viewModel.applyRefinement(action, customPrompt, snippet)
                    },
                    domain = domain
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
    }
}

private val CHAPTER_PREFIX_REGEX = Regex("^Chapter\\s+\\d+[:\\.\\-]?\\s*", RegexOption.IGNORE_CASE)

private fun stripLeadingH1(markdown: String, chapterTitle: String): String {
    val lines = markdown.trimStart().lines()
    if (lines.isEmpty()) return markdown
    val firstLine = lines.first().trim()
    if (firstLine.startsWith("#") && !firstLine.startsWith("##")) {
        val headingText = firstLine.removePrefix("#").trim()
        val normalizedHeading = headingText.replace(CHAPTER_PREFIX_REGEX, "").trim()
        val normalizedTitle = chapterTitle.replace(CHAPTER_PREFIX_REGEX, "").trim()
        if (normalizedHeading.equals(normalizedTitle, ignoreCase = true) ||
            headingText.equals(chapterTitle, ignoreCase = true) ||
            headingText.startsWith("Chapter", ignoreCase = true)
        ) {
            return lines.drop(1).joinToString("\n").trimStart()
        }
    }
    return markdown
}

@Composable
private fun EmptyChapterCard(
    chapterTitle: String,
    providerName: String,
    onGenerate: () -> Unit
) {
    EmptyState(
        icon = Icons.Default.AutoAwesome,
        title = "Lesson Ready to Generate",
        description = "Stream a structured lesson for '$chapterTitle' with $providerName.",
        actionLabel = "Generate Lesson",
        actionIcon = Icons.Default.AutoAwesome,
        onAction = onGenerate,
        modifier = Modifier.padding(vertical = AppTheme.spacing.md)
    )
}

@Composable
private fun StreamingHeaderBanner(
    providerName: String,
    onStop: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    AppCard(
        containerColor = colors.primarySoft.copy(alpha = 0.55f),
        borderColor = colors.primary.copy(alpha = 0.3f),
        contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.xs),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = spacing.sm)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = colors.primary
                )
                Spacer(modifier = Modifier.width(spacing.sm))
                Text(
                    text = "Streaming from $providerName...",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.onPrimarySoft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            AppButton(
                text = "Stop",
                onClick = onStop,
                leadingIcon = Icons.Default.StopCircle,
                variant = AppButtonVariant.DESTRUCTIVE,
                compactHeight = true
            )
        }
    }
}

@Composable
private fun EmptyExamCoursePlaceholder(
    courseTitle: String,
    isGenerating: Boolean = false,
    onNavigateToMockTests: () -> Unit,
    onGenerateSyllabus: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    AppCard(
        subtle = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = spacing.lg)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Assignment,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = colors.primary
            )
            Text(
                text = courseTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = "This course is configured for exam prep. Open mock tests directly or generate full study modules.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
                textAlign = TextAlign.Center
            )
            AppButton(
                text = "Open Exam Prep",
                onClick = onNavigateToMockTests,
                leadingIcon = Icons.AutoMirrored.Filled.Assignment,
                variant = AppButtonVariant.PRIMARY,
                modifier = Modifier.fillMaxWidth()
            )
            AppButton(
                text = if (isGenerating) "Generating Syllabus..." else "Generate Modules & Chapters",
                onClick = onGenerateSyllabus,
                enabled = !isGenerating,
                loading = isGenerating,
                leadingIcon = Icons.Default.AutoAwesome,
                variant = AppButtonVariant.OUTLINED,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun WorkspaceDockItem(
    icon: ImageVector,
    label: String,
    badgeCount: Int,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = Color.Transparent,
        modifier = modifier.heightIn(min = AppTheme.sizes.minTouchTarget)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                Surface(
                    shape = CircleShape,
                    color = accentColor.copy(alpha = 0.14f),
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            modifier = Modifier.size(AppTheme.sizes.iconSm),
                            tint = accentColor
                        )
                    }
                }
                if (badgeCount > 0) {
                    Surface(
                        shape = CircleShape,
                        color = colors.danger,
                        modifier = Modifier
                            .offset(x = 4.dp, y = (-2).dp)
                            .size(16.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                fontWeight = FontWeight.Bold,
                                color = colors.onPrimary
                            )
                        }
                    }
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )
        }
    }
}
