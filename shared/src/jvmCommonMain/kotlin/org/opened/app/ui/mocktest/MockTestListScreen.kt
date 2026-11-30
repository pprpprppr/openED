package org.opened.app.ui.mocktest

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import org.opened.app.ui.platform.rememberPlatformFileExporter
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.opened.app.ui.platform.openEdViewModel
import org.opened.app.core.ai.GenerationProgress
import org.opened.app.core.ai.MockTestBatchPlanner
import org.opened.app.core.ai.provider.AiCostAggregator
import org.opened.app.core.ai.provider.TestCostBreakdown
import org.opened.app.core.database.entity.ExamCategory
import org.opened.app.core.database.entity.MockTestEntity
import org.opened.app.core.database.entity.MockTestStatus
import org.opened.app.core.database.model.StudyPathSummary
import org.opened.app.core.database.model.findMatchingPath
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MockTestListScreen(
    pathId: String = "",
    onNavigateBack: () -> Unit = {},
    onTakeTest: (String) -> Unit,
    onViewResult: (String) -> Unit,
    isTab: Boolean = false,
    viewModel: MockTestListViewModel = openEdViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val generationProgress by viewModel.generationProgress.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val launchFileExport = rememberPlatformFileExporter { message ->
        coroutineScope.launch { snackbarHostState.showSnackbar(message) }
    }

    LaunchedEffect(pathId) {
        viewModel.loadMockTests(pathId)
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.cancelGeneration()
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearError()
        }
    }

    val completedTests = remember(uiState.allMockTests) {
        uiState.allMockTests.filter { it.status == MockTestStatus.COMPLETED }
    }
    val avgScore = remember(completedTests) {
        if (completedTests.isNotEmpty()) completedTests.map { it.score }.average().toInt() else 0
    }

    val collapsedTopics = remember { mutableStateMapOf<String, Boolean>() }
    val groupedMockTests = remember(uiState.mockTests, uiState.groupingPaths) {
        val groups = mutableListOf<TopicTestGroup>()
        val map = linkedMapOf<String, MutableList<MockTestEntity>>()
        val pathIdMap = mutableMapOf<String, String>()

        for (test in uiState.mockTests) {
            val matchedCourse = uiState.groupingPaths.find { it.studyPath.id == test.pathId }
            val topicKey = matchedCourse?.studyPath?.topic?.ifBlank { null }
                ?: matchedCourse?.studyPath?.title?.ifBlank { null }
                ?: test.targetExamName.ifBlank { null }
                ?: "General Practice"

            map.getOrPut(topicKey) { mutableListOf() }.add(test)
            if (matchedCourse != null) {
                pathIdMap[topicKey] = matchedCourse.studyPath.id
            } else if (test.pathId.isNotBlank()) {
                pathIdMap[topicKey] = test.pathId
            }
        }

        for ((topic, tests) in map) {
            groups.add(
                TopicTestGroup(
                    topicName = topic,
                    pathId = pathIdMap[topic],
                    tests = tests
                )
            )
        }
        groups
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (!isTab) {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = "Exam Prep & Mock Tests",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            uiState.course?.studyPath?.title?.let { courseTitle ->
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
                        IconButton(onClick = { viewModel.openCreateDialog() }) {
                            Icon(imageVector = Icons.Default.Add, contentDescription = "Create Mock Test")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isTab) PaddingValues(0.dp) else innerPadding)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = 80.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header Banner with Quick Stats
                item {
                    ExamPrepHeaderBanner(
                        courseTitle = uiState.course?.studyPath?.title ?: "All Courses",
                        totalTests = uiState.allMockTests.size,
                        completedTests = completedTests.size,
                        avgScore = avgScore,
                        onCreateTestClick = { viewModel.openCreateDialog() }
                    )
                }

                if (uiState.scoreTrend.isNotEmpty() || uiState.topicTrends.isNotEmpty()) {
                    item {
                        ExamHubAnalyticsSection(
                            scoreTrend = uiState.scoreTrend,
                            topicTrends = uiState.topicTrends,
                            totalFastGuesses = uiState.totalFastGuesses,
                            avgSecondsPerQuestion = uiState.avgSecondsPerQuestion
                        )
                    }
                }

                // Category Filter Chips
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "EXAM CATEGORY",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                letterSpacing = 1.sp
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    val isSelected = uiState.selectedCategory == null
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { viewModel.filterByCategory(null) },
                                        label = { Text("All Exams (${uiState.allMockTests.size})") },
                                        leadingIcon = if (isSelected) {
                                            { Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp)) }
                                        } else null
                                    )
                                }
                                items(ExamCategory.values()) { category ->
                                    val isSelected = uiState.selectedCategory == category
                                    val count = uiState.allMockTests.count { it.examCategory == category }
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { viewModel.filterByCategory(category) },
                                        label = { Text("${category.displayName.split(" ")[0]} ($count)") },
                                        leadingIcon = if (isSelected) {
                                            { Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp)) }
                                        } else null
                                    )
                                }
                            }
                        }
                    }
                }

                // Course / Topic Filter Chips (anchors that own mock tests stay visible here)
                if (uiState.groupingPaths.size > 1 && pathId.isBlank()) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "FILTER BY COURSE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    letterSpacing = 1.sp
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    item {
                                        val isSelected = uiState.selectedCourseFilter == null
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = { viewModel.filterByCourse(null) },
                                            label = { Text("All Courses") },
                                            leadingIcon = if (isSelected) {
                                                { Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp)) }
                                            } else null
                                        )
                                    }
                                    items(uiState.groupingPaths, key = { it.studyPath.id }) { course ->
                                        val isSelected = uiState.selectedCourseFilter == course.studyPath.id
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = { viewModel.filterByCourse(course.studyPath.id) },
                                            label = { Text(course.studyPath.topic) },
                                            leadingIcon = if (isSelected) {
                                                { Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp)) }
                                            } else null
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Tests List Header
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "MOCK TESTS (${uiState.mockTests.size})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 1.sp
                        )
                    }
                }

                if (uiState.mockTests.isEmpty() && !uiState.isLoading) {
                    item {
                        EmptyMockTestsCard(onCreateClick = { viewModel.openCreateDialog() })
                    }
                } else {
                    groupedMockTests.forEach { group ->
                        val groupCompleted = group.tests.count { it.status == MockTestStatus.COMPLETED }
                        val groupAvg = if (groupCompleted > 0) {
                            group.tests.filter { it.status == MockTestStatus.COMPLETED }.map { it.score }.average().toInt()
                        } else 0
                        val isExpanded = collapsedTopics[group.topicName] != true

                        item(key = "header_${group.topicName}") {
                            TopicSectionHeaderCard(
                                topicName = group.topicName,
                                totalTests = group.tests.size,
                                completedTests = groupCompleted,
                                avgScore = groupAvg,
                                isExpanded = isExpanded,
                                onToggleExpand = {
                                    collapsedTopics[group.topicName] = isExpanded
                                },
                                onNewTestClick = {
                                    viewModel.openCreateDialog(preselectedCourseId = group.pathId)
                                }
                            )
                        }

                        if (isExpanded) {
                            items(group.tests, key = { it.id }) { test ->
                                val matchedCourse = uiState.groupingPaths.find { it.studyPath.id == test.pathId }
                                val savedCount = uiState.savedQuestionCounts[test.id] ?: test.totalQuestions
                                MockTestCard(
                                    test = test,
                                    savedCount = savedCount,
                                    courseName = matchedCourse?.studyPath?.topic,
                                    testCost = uiState.testCosts[test.id],
                                    onTakeTest = { onTakeTest(test.id) },
                                    onViewResult = { onViewResult(test.id) },
                                    onResumeGeneration = { viewModel.resumeMockTest(test.id) },
                                    onRegenerate = { viewModel.regenerateMockTestQuestions(test.id) },
                                    onExportPdf = { viewModel.prepareExport(test.id, MockTestExportFormat.PDF, launchFileExport) },
                                    onExportHtml = { viewModel.prepareExport(test.id, MockTestExportFormat.HTML, launchFileExport) },
                                    onDelete = { viewModel.deleteMockTest(test.id) }
                                )
                            }
                        }
                    }
                }
            }

            // Create Mock Test Dialog
            if (uiState.showCreateDialog) {
                val preselectedId = uiState.preselectedCourseId ?: uiState.pathId.ifBlank { uiState.selectedCourseFilter }
                val initialTopicHint = if (!preselectedId.isNullOrBlank() && uiState.enrolledCourses.none { it.studyPath.id == preselectedId }) {
                    uiState.groupingPaths.find { it.studyPath.id == preselectedId }?.studyPath?.topic
                } else null
                CreateMockTestDialog(
                    enrolledCourses = uiState.enrolledCourses,
                    initialCourseId = preselectedId,
                    initialTopicHint = initialTopicHint,
                    maxOutputTokens = uiState.maxOutputTokens,
                    isGeneratingPrompt = uiState.isGeneratingPrompt,
                    generatedCustomPrompt = uiState.generatedCustomPrompt,
                    promptGenerationError = uiState.promptGenerationError,
                    onGeneratePrompt = { topic, category, targetExam, notes ->
                        viewModel.generateCustomPrompt(topic, category, targetExam, notes)
                    },
                    onClearGeneratedPrompt = { viewModel.clearGeneratedPrompt() },
                    onDismiss = { viewModel.dismissCreateDialog() },
                    onConfirm = { category, targetExam, count, timeLimit, customTitle, selectedCourseId, customCourse, customPrompt, examPattern ->
                        viewModel.createMockTest(
                            examCategory = category,
                            targetExamName = targetExam,
                            questionCount = count,
                            timeLimitMinutes = timeLimit,
                            customTitle = customTitle,
                            targetPathId = selectedCourseId,
                            customCourseName = customCourse,
                            customPrompt = customPrompt,
                            examPattern = examPattern
                        )
                    }
                )
            }

            // Generating Progress Dialog
            if (uiState.isGenerating) {
                GenerationProgressDialog(
                    progressText = uiState.generationProgressText,
                    currentBatch = uiState.currentBatch,
                    totalBatches = uiState.totalBatches,
                    generationProgress = generationProgress,
                    onCancel = { viewModel.cancelGeneration() }
                )
            }
        }
    }
}

@Composable
private fun ExamPrepHeaderBanner(
    courseTitle: String,
    totalTests: Int,
    completedTests: Int,
    avgScore: Int,
    onCreateTestClick: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Psychology,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = "Exam Prep & Mock Test Studio",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Entrance • Competitive • Professional Certifications",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Text(
                text = "Generate realistic objective-type mock tests modeled after real test standards (e.g. JEE, NEET, GRE, GATE, UPSC, AWS SAA, CISSP). High question volumes (up to 300 questions) are automatically generated in token-budgeted batches so every module is covered without truncation.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Performance Summary Pills
            if (totalTests > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = totalTests.toString(),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Total Tests",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = completedTests.toString(),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            Text(
                                text = "Completed",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (completedTests > 0) "$avgScore%" else "—",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (avgScore >= 70) Color(0xFF10B981) else MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = "Avg Score",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onCreateTestClick,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Create Mock Test", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun EmptyMockTestsCard(onCreateClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Assignment,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
            )
            Text(
                text = "No Mock Tests Created Yet",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Add your first mock test with 5 to 50 realistic multiple-choice questions to assess your mastery under timed exam conditions.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            OutlinedButton(
                onClick = onCreateClick,
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Generate Mock Test")
            }
        }
    }
}

data class TopicTestGroup(
    val topicName: String,
    val pathId: String?,
    val tests: List<MockTestEntity>
)

@Composable
private fun TopicSectionHeaderCard(
    topicName: String,
    totalTests: Int,
    completedTests: Int,
    avgScore: Int,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onNewTestClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onToggleExpand),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.School,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = topicName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = "$totalTests ${if (totalTests == 1) "Test" else "Tests"}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }

                        if (completedTests > 0) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = if (avgScore >= 70) Color(0xFF10B981).copy(alpha = 0.2f) else MaterialTheme.colorScheme.errorContainer
                            ) {
                                Text(
                                    text = "$avgScore% Avg ($completedTests done)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (avgScore >= 70) Color(0xFF047857) else MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilledTonalButton(
                    onClick = onNewTestClick,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "New Test",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                IconButton(
                    onClick = onToggleExpand,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (isExpanded) "Collapse" else "Expand",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun MockTestCard(
    test: MockTestEntity,
    savedCount: Int = test.totalQuestions,
    courseName: String? = null,
    testCost: TestCostBreakdown? = null,
    onTakeTest: () -> Unit,
    onViewResult: () -> Unit,
    onResumeGeneration: () -> Unit = {},
    onRegenerate: () -> Unit,
    onExportPdf: () -> Unit = {},
    onExportHtml: () -> Unit = {},
    onDelete: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val formattedDate = remember(test.createdAt) {
        val sdf = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
        sdf.format(Date(test.createdAt))
    }

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header Row: Category Badge, Exam Name, Course Name, Menu
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = when (test.examCategory) {
                            ExamCategory.ENTRANCE -> Color(0xFF8B5CF6).copy(alpha = 0.2f)
                            ExamCategory.COMPETITIVE -> Color(0xFFF59E0B).copy(alpha = 0.2f)
                            ExamCategory.CERTIFICATION -> Color(0xFF06B6D4).copy(alpha = 0.2f)
                            ExamCategory.UNIVERSITY -> Color(0xFF3B82F6).copy(alpha = 0.2f)
                            ExamCategory.GENERAL -> MaterialTheme.colorScheme.surfaceVariant
                        }
                    ) {
                        Text(
                            text = test.examCategory.displayName.replace(" Exam", ""),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = when (test.examCategory) {
                                ExamCategory.ENTRANCE -> Color(0xFF7C3AED)
                                ExamCategory.COMPETITIVE -> Color(0xFFD97706)
                                ExamCategory.CERTIFICATION -> Color(0xFF0891B2)
                                ExamCategory.UNIVERSITY -> Color(0xFF2563EB)
                                ExamCategory.GENERAL -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }

                    if (test.targetExamName.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = test.targetExamName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    val decodedPattern = remember(test.examPatternJson) {
                        org.opened.app.core.database.model.ExamPatternCatalog.decodePattern(test.examPatternJson)
                    }
                    if (decodedPattern != null && decodedPattern.hasNegativeMarking()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        ) {
                            Text(
                                text = "+${formatExamMarksShort(decodedPattern.defaultPositiveMarks)}/-${formatExamMarksShort(decodedPattern.defaultNegativeMarks)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    if (!courseName.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.School,
                                    contentDescription = null,
                                    modifier = Modifier.size(10.dp),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = courseName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Box {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Menu",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Export Printable PDF") },
                            onClick = {
                                showMenu = false
                                onExportPdf()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Export Browser Exam (HTML)") },
                            onClick = {
                                showMenu = false
                                onExportHtml()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Regenerate Questions") },
                            leadingIcon = {
                                Icon(Icons.Default.Refresh, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            },
                            onClick = {
                                showMenu = false
                                onRegenerate()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete Mock Test") },
                            leadingIcon = {
                                Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            },
                            onClick = {
                                showMenu = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            // Title
            Text(
                text = test.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // Metadata Row: Questions, Time limit, Date
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Assignment,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${test.totalQuestions} Questions",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${test.timeLimitMinutes} mins",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = formattedDate,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (testCost != null && testCost.totalTokens > 0L) {
                Text(
                    text = "AI Usage: ${AiCostAggregator.formatTokens(testCost.totalTokens)} tokens (${AiCostAggregator.formatUsd(testCost.estimatedCostUsd)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Action / Status Section
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (test.status) {
                    MockTestStatus.COMPLETED -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (test.score >= 70) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = if (test.score >= 70) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.error
                                    )
                                    Text(
                                        text = "Score: ${test.score}% (${test.totalCorrect}/${test.totalQuestions})",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (test.score >= 70) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onTakeTest,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Icon(imageVector = Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Retake",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = onViewResult,
                                modifier = Modifier.weight(1.3f),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "View Solutions",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    MockTestStatus.IN_PROGRESS -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Text(
                                    text = "In Progress (${test.totalAnswered}/${test.totalQuestions})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Button(
                                onClick = onTakeTest,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Resume Exam",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    MockTestStatus.GENERATING, MockTestStatus.PARTIAL -> {
                        val isCurrentlyGenerating = test.status == MockTestStatus.GENERATING
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Text(
                                    text = if (isCurrentlyGenerating) {
                                        "Generating ($savedCount/${test.totalQuestions})"
                                    } else {
                                        "Partial ($savedCount/${test.totalQuestions} saved)"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Button(
                                onClick = onResumeGeneration,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Icon(imageVector = Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Resume Generation",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    MockTestStatus.NOT_STARTED -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (test.totalQuestions == 0) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = if (test.totalQuestions == 0) "Needs Setup" else "Not Started",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (test.totalQuestions == 0) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Button(
                                onClick = onTakeTest,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = if (test.totalQuestions == 0) Icons.Default.AutoAwesome else Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (test.totalQuestions == 0) "Setup Exam" else "Start Exam",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateMockTestDialog(
    enrolledCourses: List<StudyPathSummary> = emptyList(),
    initialCourseId: String? = null,
    initialTopicHint: String? = null,
    maxOutputTokens: Int = MockTestBatchPlanner.DEFAULT_MAX_OUTPUT_TOKENS,
    isGeneratingPrompt: Boolean = false,
    generatedCustomPrompt: String? = null,
    promptGenerationError: String? = null,
    onGeneratePrompt: (topic: String, category: ExamCategory, targetExam: String, userNotes: String) -> Unit = { _, _, _, _ -> },
    onClearGeneratedPrompt: () -> Unit = {},
    onDismiss: () -> Unit,
    onConfirm: (
        category: ExamCategory,
        targetExam: String,
        questionCount: Int,
        timeLimit: Int,
        customTitle: String,
        selectedCourseId: String?,
        customCourseName: String,
        customPrompt: String,
        examPattern: org.opened.app.core.database.model.ExamPatternConfig?
    ) -> Unit
) {
    val initialCourse = remember(initialCourseId, enrolledCourses) {
        if (!initialCourseId.isNullOrBlank()) {
            enrolledCourses.find { it.studyPath.id == initialCourseId }
        } else {
            enrolledCourses.firstOrNull()
        }
    }

    var targetCourseText by remember {
        mutableStateOf(
            if (initialTopicHint != null && initialCourse == null) {
                initialTopicHint
            } else {
                initialCourse?.studyPath?.topic.orEmpty()
            }
        )
    }
    var selectedCourseId by remember {
        mutableStateOf(
            if (initialTopicHint != null && initialCourse == null) "" else initialCourse?.studyPath?.id.orEmpty()
        )
    }
    var selectedCategory by remember { mutableStateOf(ExamCategory.ENTRANCE) }
    var targetExamName by remember { mutableStateOf("") }
    var customTitle by remember { mutableStateOf("") }
    var customPrompt by remember { mutableStateOf("") }
    var questionCount by remember { mutableIntStateOf(10) }
    var isCustomQuestionCount by remember { mutableStateOf(false) }
    var customQuestionCountInput by remember { mutableStateOf("") }
    var timeLimitMinutes by remember { mutableIntStateOf(20) }
    var patternDraft by remember { mutableStateOf(MockTestPatternDraft()) }

    LaunchedEffect(generatedCustomPrompt) {
        if (!generatedCustomPrompt.isNullOrBlank()) {
            customPrompt = generatedCustomPrompt
            onClearGeneratedPrompt()
        }
    }

    val quickExamRecommendations = remember(selectedCategory) {
        when (selectedCategory) {
            ExamCategory.ENTRANCE -> listOf("JEE Advanced", "NEET-UG", "GRE", "GATE CSE", "CAT", "MCAT")
            ExamCategory.COMPETITIVE -> listOf("UPSC Prelims Paper 1", "IBPS PO", "SSC CGL", "State PSC", "CDS")
            ExamCategory.CERTIFICATION -> listOf("AWS SAA-C03", "Google Cloud PCA", "Azure AZ-104", "CISSP", "CKA", "CompTIA Security+")
            ExamCategory.UNIVERSITY -> listOf("University Midterm", "Semester Final", "AP Exam", "College Honors")
            ExamCategory.GENERAL -> listOf("Full Course Assessment", "Topic Mastery Challenge")
        }
    }

    fun updateQuestionCount(count: Int) {
        questionCount = count
        timeLimitMinutes = (count * selectedCategory.defaultTimePerQuestionMinutes).toInt().coerceAtLeast(10)
    }

    val isFormValid = targetCourseText.isNotBlank() && questionCount > 0

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(vertical = 16.dp)
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Generate Mock Exam",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                // 1. Target Course / Subject Input
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "TARGET COURSE / SUBJECT",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (selectedCourseId.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            ) {
                                Text(
                                    text = "Enrolled Course",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = targetCourseText,
                        onValueChange = { input ->
                            targetCourseText = input
                            val matched = findMatchingPath(input, enrolledCourses)
                            selectedCourseId = matched?.studyPath?.id.orEmpty()
                        },
                        placeholder = { Text("e.g. Quantum Computing, Organic Chemistry, AWS Architecture...") },
                        leadingIcon = {
                            Icon(Icons.Default.School, contentDescription = null, modifier = Modifier.size(20.dp))
                        },
                        trailingIcon = {
                            if (targetCourseText.isNotEmpty()) {
                                IconButton(onClick = {
                                    targetCourseText = ""
                                    selectedCourseId = ""
                                }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Suggestion chips for enrolled study paths
                    if (enrolledCourses.isNotEmpty()) {
                        Text(
                            text = "Or pick from your study paths:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            enrolledCourses.forEach { course ->
                                val isSelected = selectedCourseId == course.studyPath.id || targetCourseText.equals(course.studyPath.topic, ignoreCase = true)
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        selectedCourseId = course.studyPath.id
                                        targetCourseText = course.studyPath.topic
                                    },
                                    label = { Text(course.studyPath.topic) },
                                    leadingIcon = if (isSelected) {
                                        { Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp)) }
                                    } else null
                                )
                            }
                        }
                    }
                }

                // 2. Exam Category Selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "EXAM CATEGORY",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ExamCategory.values().forEach { category ->
                            FilterChip(
                                selected = selectedCategory == category,
                                onClick = {
                                    selectedCategory = category
                                    targetExamName = ""
                                    patternDraft = MockTestPatternDraft()
                                    timeLimitMinutes = (questionCount * category.defaultTimePerQuestionMinutes).toInt().coerceAtLeast(10)
                                },
                                label = { Text(category.displayName.split(" ")[0]) }
                            )
                        }
                    }
                }

                // 3. Target Exam Standard
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "TARGET EXAM STANDARD",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = targetExamName,
                        onValueChange = { input ->
                            targetExamName = input
                            val matched = org.opened.app.core.database.model.ExamPatternCatalog.findPreset(input, selectedCategory)
                            if (matched != null) {
                                patternDraft = draftFromExamPatternPreset(matched)
                            }
                        },
                        placeholder = { Text("e.g. JEE Advanced, AWS SAA-C03, UPSC...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Quick Exam Pills
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        quickExamRecommendations.forEach { recExam ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.clickable {
                                    targetExamName = recExam
                                    val matched = org.opened.app.core.database.model.ExamPatternCatalog.findPreset(recExam, selectedCategory)
                                    patternDraft = draftFromExamPatternPreset(matched)
                                }
                            ) {
                                Text(
                                    text = recExam,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    ExamPatternSelectorCard(
                        selectedCategory = selectedCategory,
                        targetExamName = targetExamName,
                        questionCount = questionCount,
                        timeLimitMinutes = timeLimitMinutes,
                        draft = patternDraft,
                        onDraftChange = { patternDraft = it },
                        onPresetApplied = { preset ->
                            if (preset != null) {
                                targetExamName = preset.examName
                                selectedCategory = preset.examCategory
                            }
                        }
                    )
                }

                // 4. Question Count Selector (with Custom count support)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "NUMBER OF QUESTIONS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(5, 10, 15, 20, 30, 50, 100, 200).forEach { count ->
                            FilterChip(
                                selected = !isCustomQuestionCount && questionCount == count,
                                onClick = {
                                    isCustomQuestionCount = false
                                    updateQuestionCount(count)
                                },
                                label = { Text("$count Qs") }
                            )
                        }
                        FilterChip(
                            selected = isCustomQuestionCount,
                            onClick = {
                                isCustomQuestionCount = true
                                if (customQuestionCountInput.isBlank()) {
                                    customQuestionCountInput = questionCount.toString()
                                }
                            },
                            label = { Text("Custom") },
                            leadingIcon = if (isCustomQuestionCount) {
                                { Icon(Icons.Default.Tune, null, modifier = Modifier.size(16.dp)) }
                            } else null
                        )
                    }

                    if (isCustomQuestionCount) {
                        OutlinedTextField(
                            value = customQuestionCountInput,
                            onValueChange = { input ->
                                customQuestionCountInput = input.filter { it.isDigit() }.take(3)
                                val parsed = customQuestionCountInput.toIntOrNull()
                                if (parsed != null && parsed > 0) {
                                    val clamped = parsed.coerceIn(1, MockTestBatchPlanner.MAX_QUESTIONS_PER_TEST)
                                    updateQuestionCount(clamped)
                                }
                            },
                            label = { Text("Custom Question Count (1 - ${MockTestBatchPlanner.MAX_QUESTIONS_PER_TEST})") },
                            placeholder = { Text("e.g. 50, 100, 200, 300") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    val batchPlan = remember(questionCount, maxOutputTokens) {
                        MockTestBatchPlanner.planBatches(questionCount, maxOutputTokens)
                    }
                    Text(
                        text = "Estimated ~${batchPlan.estimatedCalls} AI call(s) (up to ${batchPlan.maxBatchSize} Qs/batch at ${batchPlan.effectiveMaxOutputTokens} output tokens).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                // 5. Time Limit
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "TIME LIMIT: $timeLimitMinutes MINUTES",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { timeLimitMinutes = (timeLimitMinutes - 5).coerceAtLeast(5) },
                            shape = CircleShape,
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Text("-5", fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = "$timeLimitMinutes mins",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedButton(
                            onClick = { timeLimitMinutes += 5 },
                            shape = CircleShape,
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Text("+5", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // 6. Custom Prompt / Focus Areas (Optional) with AI Prompt Architect
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "CUSTOM PROMPT / FOCUS AREAS (OPTIONAL)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalButton(
                            onClick = {
                                onGeneratePrompt(
                                    targetCourseText.trim(),
                                    selectedCategory,
                                    targetExamName.trim(),
                                    customPrompt.trim()
                                )
                            },
                            enabled = !isGeneratingPrompt && targetCourseText.isNotBlank(),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            if (isGeneratingPrompt) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Architecting...",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (customPrompt.isBlank()) "✨ Generate from Topic" else "✨ Polish with AI",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }

                    if (promptGenerationError != null) {
                        Text(
                            text = promptGenerationError,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    OutlinedTextField(
                        value = customPrompt,
                        onValueChange = { customPrompt = it },
                        placeholder = {
                            Text("e.g. Focus on practical scenarios, include tricky assertion-reason statements, emphasize Section 3 edge cases...")
                        },
                        minLines = 2,
                        maxLines = 4,
                        leadingIcon = {
                            Icon(
                                Icons.Default.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        trailingIcon = {
                            if (customPrompt.isNotEmpty()) {
                                IconButton(onClick = { customPrompt = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Optional focus instructions passed directly to the AI question generator.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // 7. Custom Title (Optional)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "CUSTOM TITLE (OPTIONAL)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = customTitle,
                        onValueChange = { customTitle = it },
                        placeholder = {
                            val defaultTitle = if (targetExamName.isNotBlank()) "$targetExamName Practice Exam"
                            else "${targetCourseText.ifBlank { "Course" }} ${selectedCategory.displayName.split(" ")[0]} Mock Test"
                            Text(defaultTitle)
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(vertical = 10.dp)
                    ) {
                        Text(
                            text = "Cancel",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = {
                            val effectivePattern = resolveEffectiveExamPattern(
                                draft = patternDraft,
                                category = selectedCategory,
                                targetExamName = targetExamName.trim(),
                                questionCount = questionCount,
                                timeLimitMinutes = timeLimitMinutes
                            )
                            onConfirm(
                                selectedCategory,
                                targetExamName.trim(),
                                questionCount,
                                timeLimitMinutes,
                                customTitle.trim(),
                                selectedCourseId.ifBlank { null },
                                targetCourseText.trim(),
                                customPrompt.trim(),
                                effectivePattern
                            )
                        },
                        enabled = isFormValid,
                        modifier = Modifier.weight(1.3f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(vertical = 10.dp)
                    ) {
                        Text(
                            text = "Generate Test",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(60.dp))
            }
        }
    }
}

@Composable
private fun GenerationProgressDialog(
    progressText: String,
    currentBatch: Int,
    totalBatches: Int,
    generationProgress: GenerationProgress = GenerationProgress(),
    onCancel: () -> Unit
) {
    Dialog(onDismissRequest = onCancel) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(48.dp),
                    strokeWidth = 3.dp
                )

                Text(
                    text = "Crafting Mock Exam",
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
                } else if (totalBatches > 1) {
                    val progressFloat = if (totalBatches > 0) currentBatch.toFloat() / totalBatches.toFloat() else 0f
                    LinearProgressIndicator(
                        progress = { progressFloat },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text(
                    text = generationProgress.status.ifBlank {
                        progressText.ifBlank { "Synthesizing authentic questions..." }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Partitioning the syllabus into dedicated parts ensures that every module is thoroughly covered without AI token exhaustion or truncated questions.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        "Cancel Generation",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
