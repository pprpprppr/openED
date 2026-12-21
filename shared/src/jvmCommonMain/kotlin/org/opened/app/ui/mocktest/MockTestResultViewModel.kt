package org.opened.app.ui.mocktest

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.opened.app.core.ai.AiLearningEngine
import org.opened.app.core.ai.provider.AiCostAggregator
import org.opened.app.core.ai.provider.TestCostBreakdown
import org.opened.app.core.database.entity.MockTestQuestionEntity
import org.opened.app.core.database.entity.MockTestStatus
import org.opened.app.core.database.model.MockTestWithQuestions
import org.opened.app.domain.repository.OpenEDRepository
import java.util.UUID
import javax.inject.Inject

enum class FocusedDrillMode(val label: String) {
    MISSED("Missed"),
    FLAGGED("Flagged"),
    MISSED_OR_FLAGGED("Missed & Flagged")
}

enum class ResultFilter(val label: String) {
    ALL("All Questions"),
    INCORRECT("Incorrect"),
    CORRECT("Correct"),
    FLAGGED("Flagged"),
    FAST_GUESSES("Fast Guesses")
}

data class TopicMasteryItem(
    val topic: String,
    val correctCount: Int,
    val totalCount: Int
) {
    val accuracyPercentage: Int
        get() = if (totalCount > 0) ((correctCount.toFloat() / totalCount.toFloat()) * 100).toInt() else 0
}

data class MockTestResultUiState(
    val testId: String = "",
    val testWithQuestions: MockTestWithQuestions? = null,
    val tokenCost: TestCostBreakdown? = null,
    val questionTimingSummary: org.opened.app.core.analytics.QuestionTimingSummary =
        org.opened.app.core.analytics.QuestionTimingSummary(),
    val scoreTrend: List<org.opened.app.core.analytics.ScoreTrendPoint> = emptyList(),
    val topicTrends: List<org.opened.app.core.analytics.TopicAccuracyTrend> = emptyList(),
    val selectedFilter: ResultFilter = ResultFilter.ALL,
    val isLoading: Boolean = false,
    val regeneratingQuestionId: String? = null,
    val actionMessage: String? = null,
    val errorMessage: String? = null
) {
    val questions: List<MockTestQuestionEntity>
        get() = testWithQuestions?.questions.orEmpty()

    val filteredQuestions: List<MockTestQuestionEntity>
        get() = when (selectedFilter) {
            ResultFilter.ALL -> questions
            ResultFilter.INCORRECT -> questions.filter { !it.isCorrect }
            ResultFilter.CORRECT -> questions.filter { it.isCorrect }
            ResultFilter.FLAGGED -> questions.filter { it.isFlagged }
            ResultFilter.FAST_GUESSES -> questions.filter {
                org.opened.app.core.analytics.MockTestAnalyticsEngine.isFastGuess(it)
            }
        }

    val topicMasteryList: List<TopicMasteryItem>
        get() {
            val grouped = questions.groupBy { it.topic }
            return grouped.map { (topic, qList) ->
                val correct = qList.count { it.isCorrect }
                TopicMasteryItem(topic, correct, qList.size)
            }.sortedBy { it.accuracyPercentage }
        }
}

class MockTestResultViewModel @Inject constructor(
    private val repository: OpenEDRepository,
    private val aiLearningEngine: AiLearningEngine? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(MockTestResultUiState())
    val uiState: StateFlow<MockTestResultUiState> = _uiState.asStateFlow()

    fun loadResult(testId: String) {
        _uiState.update { it.copy(testId = testId, isLoading = true) }
        viewModelScope.launch {
            val directTwq = repository.getMockTestWithQuestions(testId)
            if (directTwq != null) {
                val sorted = directTwq.copy(questions = directTwq.questions.sortedBy { it.questionIndex })
                val timing = org.opened.app.core.analytics.MockTestAnalyticsEngine.analyzeQuestionTiming(sorted.questions)
                _uiState.update { it.copy(testWithQuestions = sorted, questionTimingSummary = timing, isLoading = false) }
            }
            combine(
                repository.getMockTestWithQuestionsFlow(testId),
                repository.getAiUsageLogsForTestFlow(testId),
                repository.getAllMockTestAttemptsFlow(),
                repository.getAllMockTestsFlow()
            ) { twq, logs, allAttempts, allTests ->
                listOf(twq, logs, allAttempts, allTests)
            }.collect { tuple ->
                val twq = tuple[0] as MockTestWithQuestions?
                @Suppress("UNCHECKED_CAST")
                val logs = tuple[1] as List<org.opened.app.core.database.entity.AiUsageLogEntity>
                @Suppress("UNCHECKED_CAST")
                val allAttempts = tuple[2] as List<org.opened.app.core.database.entity.MockTestAttemptEntity>
                @Suppress("UNCHECKED_CAST")
                val allTests = tuple[3] as List<org.opened.app.core.database.entity.MockTestEntity>
                if (twq != null) {
                    val sorted = twq.copy(questions = twq.questions.sortedBy { it.questionIndex })
                    val testCost = AiCostAggregator.aggregate(logs, mapOf(twq.test.id to twq.test)).byTest.firstOrNull()
                    val timing = org.opened.app.core.analytics.MockTestAnalyticsEngine.analyzeQuestionTiming(sorted.questions)
                    val pathAttempts = allAttempts.filter { it.pathId == twq.test.pathId }
                    val scopedAttempts = if (pathAttempts.size >= 2 || allAttempts.size <= pathAttempts.size) {
                        pathAttempts
                    } else {
                        allAttempts
                    }
                    val scopedTests = if (pathAttempts.size >= 2) {
                        allTests.filter { it.pathId == twq.test.pathId }
                    } else {
                        allTests
                    }
                    val trend = org.opened.app.core.analytics.MockTestAnalyticsEngine.buildScoreTrend(
                        attempts = scopedAttempts,
                        completedTestsFallback = scopedTests
                    )
                    val topicTrendList = org.opened.app.core.analytics.MockTestAnalyticsEngine.buildTopicAccuracyTrends(scopedAttempts)
                    _uiState.update {
                        it.copy(
                            testWithQuestions = sorted,
                            tokenCost = testCost,
                            questionTimingSummary = timing,
                            scoreTrend = trend,
                            topicTrends = topicTrendList,
                            isLoading = false
                        )
                    }
                } else if (directTwq == null) {
                    _uiState.update { it.copy(isLoading = false) }
                }
            }
        }
    }

    fun setFilter(filter: ResultFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun retakeTest(onRetakeReady: (String) -> Unit) {
        val twq = _uiState.value.testWithQuestions ?: return
        viewModelScope.launch {
            val resetTest = twq.test.copy(
                status = MockTestStatus.NOT_STARTED,
                score = 0,
                totalCorrect = 0,
                totalAnswered = 0,
                timeSpentSeconds = 0,
                completedAt = 0L,
                rawMarks = 0f,
                passedCutoffs = true
            )
            repository.updateMockTest(resetTest)
            repository.resetMockTestQuestions(twq.test.id)
            onRetakeReady(twq.test.id)
        }
    }

    fun createFocusedDrillTest(
        mode: FocusedDrillMode,
        onReady: (String) -> Unit
    ) {
        val twq = _uiState.value.testWithQuestions ?: return
        val selected = when (mode) {
            FocusedDrillMode.MISSED -> twq.questions.filter { !it.isCorrect }
            FocusedDrillMode.FLAGGED -> twq.questions.filter { it.isFlagged }
            FocusedDrillMode.MISSED_OR_FLAGGED -> twq.questions.filter { !it.isCorrect || it.isFlagged }
        }.sortedBy { it.questionIndex }

        if (selected.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "No ${mode.label.lowercase()} questions available for a drill.") }
            return
        }

        viewModelScope.launch {
            val drillId = UUID.randomUUID().toString()
            val estimatedMinutes = (selected.size * 1.5f).toInt().coerceAtLeast(5)
            val drillTest = twq.test.copy(
                id = drillId,
                title = "${twq.test.title} — ${mode.label} Drill",
                totalQuestions = selected.size,
                timeLimitMinutes = estimatedMinutes,
                status = MockTestStatus.NOT_STARTED,
                score = 0,
                totalCorrect = 0,
                totalAnswered = 0,
                timeSpentSeconds = 0,
                completedAt = 0L,
                createdAt = System.currentTimeMillis(),
                rawMarks = 0f,
                maxMarks = selected.sumOf { it.positiveMarks.toDouble() }.toFloat(),
                passedCutoffs = true
            )
            val clonedQuestions = selected.mapIndexed { idx, q ->
                q.copy(
                    id = UUID.randomUUID().toString(),
                    testId = drillId,
                    questionIndex = idx,
                    userSelectedOption = -1,
                    userSelectedAnswers = emptyList(),
                    isFlagged = false,
                    timeSpentSeconds = 0,
                    isVisited = false
                )
            }
            repository.saveMockTestWithQuestions(drillTest, clonedQuestions)
            onReady(drillId)
        }
    }

    fun prepareMissedAnkiExport(
        onReady: (org.opened.app.ui.platform.PlatformExportFileRequest) -> Unit
    ) {
        val twq = _uiState.value.testWithQuestions
        val questions = twq?.questions?.sortedBy { it.questionIndex }.orEmpty()
        if (twq == null || questions.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "No questions available to export.") }
            return
        }
        val missed = questions.filter { !it.isCorrect }
        val exportPool = missed.ifEmpty { questions }
        viewModelScope.launch {
            val request = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                val fileBase = org.opened.app.core.export.MockTestExporter.sanitizeFileBase(twq.test.title)
                val suffix = if (missed.isNotEmpty()) "_missed_anki.csv" else "_anki_cards.csv"
                org.opened.app.ui.platform.PlatformExportFileRequest(
                    suggestedFileName = "${fileBase}${suffix}",
                    mimeType = "text/csv",
                    extension = "csv",
                    filterDescription = "Anki CSV Deck (*.csv)",
                    bytes = org.opened.app.core.export.MockTestExporter.generateAnkiCsv(
                        twq.test,
                        exportPool,
                        missedOnly = false
                    ).toByteArray(Charsets.UTF_8),
                    openAfterSave = false
                )
            }
            onReady(request)
        }
    }

    fun clearStatus() {
        _uiState.update { it.copy(actionMessage = null, errorMessage = null) }
    }

    fun prepareExport(
        format: MockTestExportFormat,
        onReady: (org.opened.app.ui.platform.PlatformExportFileRequest) -> Unit
    ) {
        val twq = _uiState.value.testWithQuestions
        val questions = twq?.questions?.sortedBy { it.questionIndex }.orEmpty()
        if (twq == null || questions.isEmpty()) {
            _uiState.update {
                it.copy(errorMessage = "No questions available to export.")
            }
            return
        }
        viewModelScope.launch {
            val request = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                buildMockTestExportRequest(twq.test, questions, format)
            }
            onReady(request)
        }
    }

    fun reportAndRegenerateQuestion(questionId: String, reason: String) {
        val engine = aiLearningEngine ?: return
        val twq = _uiState.value.testWithQuestions ?: return
        if (_uiState.value.regeneratingQuestionId != null) return

        _uiState.update { it.copy(regeneratingQuestionId = questionId, actionMessage = null, errorMessage = null) }
        viewModelScope.launch {
            engine.regenerateSingleQuestion(
                testId = twq.test.id,
                questionId = questionId,
                reportReason = reason
            ).fold(
                onSuccess = { replacement ->
                    _uiState.update {
                        it.copy(
                            regeneratingQuestionId = null,
                            actionMessage = "Replaced Q${replacement.questionIndex + 1} and recalculated exam score."
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            regeneratingQuestionId = null,
                            errorMessage = error.localizedMessage ?: "Failed to regenerate question."
                        )
                    }
                }
            )
        }
    }
}
