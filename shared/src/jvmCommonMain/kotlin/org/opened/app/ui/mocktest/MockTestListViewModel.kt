package org.opened.app.ui.mocktest

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.opened.app.core.ai.AiLearningEngine
import org.opened.app.core.ai.GenerationProgress
import org.opened.app.core.ai.MockTestBatchPlanner
import org.opened.app.core.ai.provider.AiCostAggregator
import org.opened.app.core.ai.provider.TestCostBreakdown
import org.opened.app.core.database.entity.ExamCategory
import org.opened.app.core.database.entity.MockTestEntity
import org.opened.app.core.database.entity.MockTestPromptEntity
import org.opened.app.core.database.entity.MockTestStatus
import org.opened.app.core.database.entity.StudyPathEntity
import org.opened.app.core.database.model.StudyPathSummary
import org.opened.app.core.database.model.findMatchingPath
import org.opened.app.domain.repository.OpenEDRepository
import java.util.UUID
import javax.inject.Inject

data class MockTestListUiState(
    val pathId: String = "",
    val course: StudyPathSummary? = null,
    val enrolledCourses: List<StudyPathSummary> = emptyList(),
    val groupingPaths: List<StudyPathSummary> = emptyList(),
    val allMockTests: List<MockTestEntity> = emptyList(),
    val mockTests: List<MockTestEntity> = emptyList(),
    val selectedCategory: ExamCategory? = null,
    val selectedCourseFilter: String? = null,
    val isLoading: Boolean = false,
    val isGenerating: Boolean = false,
    val generationProgressText: String = "",
    val currentBatch: Int = 0,
    val totalBatches: Int = 0,
    val showCreateDialog: Boolean = false,
    val preselectedCourseId: String? = null,
    val isGeneratingPrompt: Boolean = false,
    val generatedCustomPrompt: String? = null,
    val promptGenerationError: String? = null,
    val maxOutputTokens: Int = MockTestBatchPlanner.DEFAULT_MAX_OUTPUT_TOKENS,
    val savedQuestionCounts: Map<String, Int> = emptyMap(),
    val testCosts: Map<String, TestCostBreakdown> = emptyMap(),
    val scoreTrend: List<org.opened.app.core.analytics.ScoreTrendPoint> = emptyList(),
    val topicTrends: List<org.opened.app.core.analytics.TopicAccuracyTrend> = emptyList(),
    val totalFastGuesses: Int = 0,
    val avgSecondsPerQuestion: Int = 0,
    val viewingPromptTest: MockTestEntity? = null,
    val viewingPrompts: List<MockTestPromptEntity> = emptyList(),
    val viewingCoursePromptFallback: String = "",
    val isLoadingPrompt: Boolean = false,
    val errorMessage: String? = null
)

class MockTestListViewModel @Inject constructor(
    private val repository: OpenEDRepository,
    private val aiLearningEngine: AiLearningEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(MockTestListUiState())
    val uiState: StateFlow<MockTestListUiState> = _uiState.asStateFlow()

    private val _generationProgress = MutableStateFlow(GenerationProgress())
    val generationProgress: StateFlow<GenerationProgress> = _generationProgress.asStateFlow()

    private var generationJob: Job? = null

    private var loadTestsJob: Job? = null
    private var loadPromptJob: Job? = null

    fun loadMockTests(pathId: String = "") {
        _uiState.update { it.copy(pathId = pathId, isLoading = true) }
        refreshMaxOutputTokensBudget()
        loadTestsJob?.cancel()
        loadTestsJob = viewModelScope.launch {
            if (generationJob?.isActive != true) {
                repository.markStaleGeneratingMockTestsPartial(aiLearningEngine.activeGeneratingTestIdsSnapshot())
            }
            val testsFlow = if (pathId.isNotBlank()) {
                repository.getMockTestsForPathFlow(pathId)
            } else {
                repository.getAllMockTestsFlow()
            }
            val attemptsFlow = if (pathId.isNotBlank()) {
                repository.getMockTestAttemptsForPathFlow(pathId)
            } else {
                repository.getAllMockTestAttemptsFlow()
            }
            combine(
                repository.getVisibleCoursesFlow(),
                repository.getStudyPathSummariesFlow(),
                testsFlow,
                repository.getMockTestQuestionCountsFlow(),
                repository.getAllAiUsageLogsFlow()
            ) { visibleCourses, allSummaries, tests, counts, usageLogs ->
                val testPathIds = tests.map { it.pathId }.toSet()
                val grouping = allSummaries.filter { !it.isExamPrepAnchor || it.studyPath.id in testPathIds }
                val specificCourse = if (pathId.isNotBlank()) allSummaries.find { it.studyPath.id == pathId } else null
                val costByTest = AiCostAggregator.aggregate(usageLogs, tests.associateBy { it.id })
                    .byTest
                    .associateBy { it.testId }
                listOf(visibleCourses, grouping, specificCourse, tests, counts, costByTest)
            }.combine(attemptsFlow) { tuple, attempts ->
                tuple to attempts
            }.collectLatest { (tuple, attempts) ->
                @Suppress("UNCHECKED_CAST")
                val visibleCourses = tuple[0] as List<StudyPathSummary>
                @Suppress("UNCHECKED_CAST")
                val grouping = tuple[1] as List<StudyPathSummary>
                val specificCourse = tuple[2] as StudyPathSummary?
                @Suppress("UNCHECKED_CAST")
                val tests = tuple[3] as List<MockTestEntity>
                @Suppress("UNCHECKED_CAST")
                val counts = tuple[4] as Map<String, Int>
                @Suppress("UNCHECKED_CAST")
                val costByTest = tuple[5] as Map<String, TestCostBreakdown>
                val scoreTrend = org.opened.app.core.analytics.MockTestAnalyticsEngine.buildScoreTrend(
                    attempts = attempts,
                    completedTestsFallback = tests
                )
                val topicTrends = org.opened.app.core.analytics.MockTestAnalyticsEngine.buildTopicAccuracyTrends(attempts)
                val totalFastGuesses = attempts.sumOf { it.guessCount }
                val avgPaceSec = if (scoreTrend.any { it.avgSecondsPerQuestion > 0 }) {
                    scoreTrend.filter { it.avgSecondsPerQuestion > 0 }.map { it.avgSecondsPerQuestion }.average().toInt()
                } else 0
                _uiState.update { state ->
                    val filtered = applyFilters(tests, state.selectedCategory, state.selectedCourseFilter)
                    state.copy(
                        course = specificCourse,
                        enrolledCourses = visibleCourses,
                        groupingPaths = grouping,
                        allMockTests = tests,
                        mockTests = filtered,
                        savedQuestionCounts = counts,
                        testCosts = costByTest,
                        scoreTrend = scoreTrend,
                        topicTrends = topicTrends,
                        totalFastGuesses = totalFastGuesses,
                        avgSecondsPerQuestion = avgPaceSec,
                        isLoading = false
                    )
                }
            }
        }
    }

    fun filterByCategory(category: ExamCategory?) {
        _uiState.update { state ->
            state.copy(
                selectedCategory = category,
                mockTests = applyFilters(state.allMockTests, category, state.selectedCourseFilter)
            )
        }
    }

    fun filterByCourse(pathId: String?) {
        _uiState.update { state ->
            state.copy(
                selectedCourseFilter = pathId,
                mockTests = applyFilters(state.allMockTests, state.selectedCategory, pathId)
            )
        }
    }

    private fun applyFilters(
        tests: List<MockTestEntity>,
        category: ExamCategory?,
        courseFilter: String?
    ): List<MockTestEntity> {
        return tests.filter { test ->
            val matchesCategory = category == null || test.examCategory == category
            val matchesCourse = courseFilter == null || test.pathId == courseFilter
            matchesCategory && matchesCourse
        }
    }

    fun openCreateDialog(preselectedCourseId: String? = null) {
        refreshMaxOutputTokensBudget()
        _uiState.update {
            it.copy(
                showCreateDialog = true,
                preselectedCourseId = preselectedCourseId,
                errorMessage = null,
                generatedCustomPrompt = null,
                promptGenerationError = null
            )
        }
    }

    private fun refreshMaxOutputTokensBudget() {
        viewModelScope.launch {
            runCatching {
                aiLearningEngine.estimateMockTestBatchPlan(100)
            }.onSuccess { plan ->
                _uiState.update { it.copy(maxOutputTokens = plan.effectiveMaxOutputTokens) }
            }
        }
    }

    fun dismissCreateDialog() {
        _uiState.update {
            it.copy(
                showCreateDialog = false,
                preselectedCourseId = null,
                generatedCustomPrompt = null,
                promptGenerationError = null
            )
        }
    }

    fun generateCustomPrompt(
        topic: String,
        category: ExamCategory,
        targetExam: String,
        userNotes: String
    ) {
        if (topic.isBlank()) {
            _uiState.update { it.copy(promptGenerationError = "Please enter or select a target course or topic first.") }
            return
        }
        _uiState.update { it.copy(isGeneratingPrompt = true, promptGenerationError = null) }
        viewModelScope.launch {
            val result = aiLearningEngine.generateMockTestCustomPrompt(
                topic = topic,
                examCategory = category,
                targetExamName = targetExam,
                userNotes = userNotes
            )
            result.fold(
                onSuccess = { generatedPrompt ->
                    _uiState.update {
                        it.copy(
                            isGeneratingPrompt = false,
                            generatedCustomPrompt = generatedPrompt,
                            promptGenerationError = null
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isGeneratingPrompt = false,
                            promptGenerationError = error.localizedMessage ?: "Failed to generate prompt."
                        )
                    }
                }
            )
        }
    }

    fun clearGeneratedPrompt() {
        _uiState.update { it.copy(generatedCustomPrompt = null, promptGenerationError = null) }
    }

    fun createMockTest(
        examCategory: ExamCategory,
        targetExamName: String,
        questionCount: Int,
        timeLimitMinutes: Int,
        customTitle: String,
        targetPathId: String? = null,
        customCourseName: String = "",
        customPrompt: String = "",
        examPattern: org.opened.app.core.database.model.ExamPatternConfig? = null
    ) {
        if (_uiState.value.isGenerating && generationJob?.isActive == true) return
        _uiState.update {
            it.copy(
                showCreateDialog = false,
                isGenerating = true,
                generationProgressText = "Analyzing course topics & preparing test outline...",
                currentBatch = 0,
                totalBatches = 0,
                errorMessage = null
            )
        }
        val initialTarget = questionCount.coerceIn(1, MockTestBatchPlanner.MAX_QUESTIONS_PER_TEST)
        _generationProgress.value = GenerationProgress(
            done = 0,
            total = initialTarget,
            attempt = 1,
            status = "Analyzing course topics & preparing test outline..."
        )

        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            val progressCollector = launch {
                aiLearningEngine.generationProgress.collect { progress ->
                    if (progress.total > 0 || progress.status.isNotBlank()) {
                        _generationProgress.value = progress
                    }
                }
            }
            try {
                var effectivePathId = targetPathId

                // Resolve or create custom target course atomically using unified title/topic matching
                if (effectivePathId.isNullOrBlank() && customCourseName.isNotBlank()) {
                    val matchedInUi = findMatchingPath(customCourseName, _uiState.value.groupingPaths)
                    effectivePathId = if (matchedInUi != null && !matchedInUi.isExamPrepAnchor) {
                        matchedInUi.studyPath.id
                    } else {
                        repository.resolveOrCreateExamPrepPath(customCourseName)
                    }
                }

                if (effectivePathId.isNullOrBlank()) {
                    effectivePathId = _uiState.value.pathId.ifBlank {
                        _uiState.value.selectedCourseFilter ?: _uiState.value.enrolledCourses.firstOrNull()?.studyPath?.id
                    }
                }

                if (effectivePathId.isNullOrBlank()) {
                    _uiState.update {
                        it.copy(
                            isGenerating = false,
                            errorMessage = "Please enter or select a target course for this mock test."
                        )
                    }
                    return@launch
                }

                val finalTitle = customTitle.ifBlank {
                    if (targetExamName.isNotBlank()) "$targetExamName Practice Mock Test"
                    else "${customCourseName.ifBlank { "Course" }} ${examCategory.displayName.split(" ")[0]} Exam"
                }

                val result = aiLearningEngine.generateFullMockTest(
                    pathId = effectivePathId,
                    title = finalTitle,
                    examCategory = examCategory,
                    targetExamName = targetExamName,
                    totalQuestions = questionCount,
                    timeLimitMinutes = timeLimitMinutes,
                    customPrompt = customPrompt,
                    examPattern = examPattern,
                    onProgress = { currentBatch, totalBatches, questionsGenerated ->
                        _uiState.update { state ->
                            state.copy(
                                currentBatch = currentBatch,
                                totalBatches = totalBatches,
                                generationProgressText = "Generating Part $currentBatch of $totalBatches ($questionsGenerated questions ready)..."
                            )
                        }
                    }
                )

                result.fold(
                    onSuccess = { createdTest ->
                        val savedCount = if (createdTest.status == MockTestStatus.PARTIAL) {
                            repository.getQuestionsForTest(createdTest.id).size
                        } else {
                            createdTest.totalQuestions
                        }
                        val partialWarning = if (createdTest.status == MockTestStatus.PARTIAL) {
                            val missing = (createdTest.totalQuestions - savedCount).coerceAtLeast(1)
                            "Saved $savedCount/${createdTest.totalQuestions} questions (incomplete). Tap Resume Generation to generate the remaining $missing."
                        } else null
                        _uiState.update {
                            it.copy(
                                isGenerating = false,
                                generationProgressText = "",
                                errorMessage = partialWarning
                            )
                        }
                    },
                    onFailure = { error ->
                        _uiState.update {
                            it.copy(
                                isGenerating = false,
                                generationProgressText = "",
                                errorMessage = error.localizedMessage ?: "Failed to generate mock test"
                            )
                        }
                    }
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        generationProgressText = ""
                    )
                }
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        generationProgressText = "",
                        errorMessage = e.localizedMessage ?: "Failed to generate mock test"
                    )
                }
            } finally {
                progressCollector.cancel()
            }
        }
    }

    fun deleteMockTest(testId: String) {
        viewModelScope.launch {
            repository.deleteMockTest(testId)
        }
    }

    fun regenerateMockTestQuestions(testId: String) {
        launchExistingTestGeneration(testId = testId, resetExisting = true)
    }

    fun resumeMockTest(testId: String) {
        launchExistingTestGeneration(testId = testId, resetExisting = false)
    }

    private fun launchExistingTestGeneration(testId: String, resetExisting: Boolean) {
        val statusMsg = if (resetExisting) "Regenerating exam questions..." else "Resuming question generation..."
        _uiState.update {
            it.copy(
                isGenerating = true,
                generationProgressText = statusMsg,
                currentBatch = 0,
                totalBatches = 0,
                errorMessage = null
            )
        }
        val existingTotal = _uiState.value.allMockTests.find { it.id == testId }?.totalQuestions ?: 0
        val savedAlready = if (resetExisting) 0 else (_uiState.value.savedQuestionCounts[testId] ?: 0)
        _generationProgress.value = GenerationProgress(
            done = savedAlready,
            total = existingTotal,
            attempt = 1,
            status = statusMsg
        )
        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            val progressCollector = launch {
                aiLearningEngine.generationProgress.collect { progress ->
                    if (progress.total > 0 || progress.status.isNotBlank()) {
                        _generationProgress.value = progress
                    }
                }
            }
            try {
                val result = aiLearningEngine.resumeOrRegenerateExistingTest(
                    testId = testId,
                    resetExisting = resetExisting,
                    onProgress = { currentBatch, totalBatches, questionsGenerated ->
                        _uiState.update {
                            it.copy(
                                currentBatch = currentBatch,
                                totalBatches = totalBatches,
                                generationProgressText = "Generating Part $currentBatch of $totalBatches ($questionsGenerated questions ready)..."
                            )
                        }
                    }
                )
                result.fold(
                    onSuccess = { questions ->
                        val latestTest = repository.getMockTestById(testId)
                        val partialWarning = if (latestTest != null && latestTest.status == MockTestStatus.PARTIAL) {
                            val missing = (latestTest.totalQuestions - questions.size).coerceAtLeast(1)
                            "Saved ${questions.size}/${latestTest.totalQuestions} questions (incomplete). Tap Resume Generation to generate the remaining $missing."
                        } else null
                        _uiState.update {
                            it.copy(
                                isGenerating = false,
                                generationProgressText = "",
                                errorMessage = partialWarning
                            )
                        }
                    },
                    onFailure = { error ->
                        _uiState.update {
                            it.copy(
                                isGenerating = false,
                                generationProgressText = "",
                                errorMessage = error.localizedMessage ?: "Failed to generate questions."
                            )
                        }
                    }
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                _uiState.update {
                    it.copy(isGenerating = false, generationProgressText = "")
                }
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        generationProgressText = "",
                        errorMessage = e.localizedMessage ?: "Failed to generate questions."
                    )
                }
            } finally {
                progressCollector.cancel()
            }
        }
    }

    fun cancelGeneration() {
        generationJob?.cancel()
        generationJob = null
        _generationProgress.update { it.copy(status = "Cancelled") }
        _uiState.update {
            it.copy(
                isGenerating = false,
                generationProgressText = ""
            )
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun viewMockTestPrompt(test: MockTestEntity) {
        loadPromptJob?.cancel()
        val coursePromptFallback = if (test.customPrompt.isBlank()) {
            _uiState.value.groupingPaths.firstOrNull { it.studyPath.id == test.pathId }?.studyPath?.customPrompt.orEmpty()
        } else ""
        _uiState.update {
            it.copy(
                viewingPromptTest = test,
                viewingPrompts = emptyList(),
                viewingCoursePromptFallback = coursePromptFallback,
                isLoadingPrompt = true
            )
        }
        loadPromptJob = viewModelScope.launch {
            val loaded = runCatching { repository.getPromptsForTest(test.id) }.getOrDefault(emptyList())
            _uiState.update { state ->
                if (state.viewingPromptTest?.id == test.id) {
                    state.copy(
                        viewingPrompts = loaded,
                        isLoadingPrompt = false
                    )
                } else state
            }
        }
    }

    fun dismissPromptDialog() {
        loadPromptJob?.cancel()
        loadPromptJob = null
        _uiState.update {
            it.copy(
                viewingPromptTest = null,
                viewingPrompts = emptyList(),
                viewingCoursePromptFallback = "",
                isLoadingPrompt = false
            )
        }
    }

    fun prepareExport(
        testId: String,
        format: MockTestExportFormat,
        onReady: (org.opened.app.ui.platform.PlatformExportFileRequest) -> Unit
    ) {
        viewModelScope.launch {
            val twq = repository.getMockTestWithQuestions(testId)
            val questions = twq?.questions?.sortedBy { it.questionIndex }.orEmpty()
            if (twq == null || questions.isEmpty()) {
                _uiState.update {
                    it.copy(errorMessage = "Generate questions before exporting this exam.")
                }
                return@launch
            }
            val request = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                buildMockTestExportRequest(twq.test, questions, format)
            }
            onReady(request)
        }
    }

    override fun onCleared() {
        super.onCleared()
        generationJob?.cancel()
        loadTestsJob?.cancel()
        loadPromptJob?.cancel()
    }
}
