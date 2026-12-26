package org.opened.app.ui.mocktest

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.opened.app.core.ai.AiLearningEngine
import org.opened.app.core.ai.GenerationProgress
import org.opened.app.core.database.entity.MistakeRecordEntity
import org.opened.app.core.database.entity.MockTestQuestionEntity
import org.opened.app.core.database.entity.MockTestStatus
import org.opened.app.core.database.model.ExamPatternCatalog
import org.opened.app.core.database.model.ExamPatternConfig
import org.opened.app.core.database.model.MockTestWithQuestions
import org.opened.app.core.database.model.QuestionPaletteState
import org.opened.app.domain.repository.OpenEDRepository
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject

data class TakeMockTestUiState(
    val testId: String = "",
    val testWithQuestions: MockTestWithQuestions? = null,
    val currentQuestionIndex: Int = 0,
    val remainingSeconds: Int = 0,
    val isTimerRunning: Boolean = false,
    val isPaused: Boolean = false,
    val isLoading: Boolean = true,
    val isGeneratingQuestions: Boolean = false,
    val generationProgressText: String = "",
    val showPalette: Boolean = false,
    val showSubmitConfirmDialog: Boolean = false,
    val isSubmitting: Boolean = false,
    val regeneratingQuestionId: String? = null,
    val examPattern: ExamPatternConfig? = null,
    val sectionNames: List<String> = emptyList(),
    val activeSectionIndex: Int = 0,
    val sectionRemainingSeconds: Map<String, Int> = emptyMap(),
    val lockedSections: Set<String> = emptySet(),
    val actionMessage: String? = null,
    val errorMessage: String? = null
) {
    val currentQuestion: MockTestQuestionEntity?
        get() = testWithQuestions?.questions?.getOrNull(currentQuestionIndex)

    val totalQuestions: Int
        get() = testWithQuestions?.questions?.size ?: 0

    val answeredCount: Int
        get() = testWithQuestions?.questions?.count { it.isAnswered } ?: 0

    val flaggedCount: Int
        get() = testWithQuestions?.questions?.count { it.isFlagged } ?: 0

    val targetQuestionCount: Int
        get() = testWithQuestions?.test?.totalQuestions ?: 0

    val useNtaPaletteStates: Boolean
        get() = examPattern?.useNtaPaletteStates ?: true

    val strictSectionTimers: Boolean
        get() = false

    val activeSectionName: String
        get() = sectionNames.getOrNull(activeSectionIndex).orEmpty()

    val activeSectionRemainingSec: Int?
        get() = null

    val hasNextUnlockedSection: Boolean
        get() = false

    fun isQuestionAccessible(index: Int): Boolean {
        return testWithQuestions?.questions?.getOrNull(index) != null
    }

    val prevAccessibleIndex: Int?
        get() = (currentQuestionIndex - 1).takeIf { it >= 0 }

    val nextAccessibleIndex: Int?
        get() {
            val questions = testWithQuestions?.questions.orEmpty()
            return (currentQuestionIndex + 1).takeIf { it in questions.indices }
        }

    fun paletteStateCounts(): Map<QuestionPaletteState, Int> {
        val counts = QuestionPaletteState.entries.associateWith { 0 }.toMutableMap()
        testWithQuestions?.questions.orEmpty().forEach { q ->
            val st = ExamPatternCatalog.resolvePaletteState(q)
            counts[st] = (counts[st] ?: 0) + 1
        }
        return counts
    }

    val isIncompleteGeneration: Boolean
        get() {
            val twq = testWithQuestions ?: return false
            return twq.test.status == MockTestStatus.GENERATING ||
                twq.test.status == MockTestStatus.PARTIAL ||
                (twq.test.status != MockTestStatus.COMPLETED && twq.questions.size < twq.test.totalQuestions)
        }
}

class TakeMockTestViewModel @Inject constructor(
    private val repository: OpenEDRepository,
    private val aiLearningEngine: AiLearningEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(TakeMockTestUiState())
    val uiState: StateFlow<TakeMockTestUiState> = _uiState.asStateFlow()

    private val _generationProgress = MutableStateFlow(GenerationProgress())
    val generationProgress: StateFlow<GenerationProgress> = _generationProgress.asStateFlow()

    private var timerJob: Job? = null
    private var questionGenJob: Job? = null
    private var loadJob: Job? = null
    private val persistenceMutex = Mutex()
    private val pendingLocalMutations = AtomicInteger(0)
    private val timingLock = Any()
    private var activeQuestionTimingId: String? = null
    private var activeQuestionElapsedDelta: Int = 0

    private fun recordActiveQuestionTick(questionId: String?) {
        if (questionId == null) return
        synchronized(timingLock) {
            if (activeQuestionTimingId == questionId) {
                activeQuestionElapsedDelta++
            } else {
                activeQuestionTimingId = questionId
                activeQuestionElapsedDelta = 1
            }
        }
    }

    private fun resetActiveQuestionTiming(newQuestionId: String? = null) {
        synchronized(timingLock) {
            activeQuestionTimingId = newQuestionId
            activeQuestionElapsedDelta = 0
        }
    }

    private fun flushActiveQuestionElapsedIntoState(): MockTestQuestionEntity? {
        val (targetId, delta) = synchronized(timingLock) {
            val pair = activeQuestionTimingId to activeQuestionElapsedDelta
            activeQuestionElapsedDelta = 0
            pair
        }
        if (delta <= 0 || targetId == null) {
            return _uiState.value.currentQuestion
        }
        var flushedQuestion: MockTestQuestionEntity? = null
        _uiState.update { state ->
            val twq = state.testWithQuestions ?: return@update state
            val idx = twq.questions.indexOfFirst { it.id == targetId }
            if (idx < 0) return@update state
            val updatedQs = twq.questions.toMutableList()
            val updatedQ = updatedQs[idx].copy(
                timeSpentSeconds = updatedQs[idx].timeSpentSeconds + delta,
                isVisited = true
            )
            updatedQs[idx] = updatedQ
            flushedQuestion = updatedQ
            state.copy(testWithQuestions = twq.copy(questions = updatedQs))
        }
        return flushedQuestion ?: _uiState.value.currentQuestion
    }

    fun loadTest(testId: String) {
        if (_uiState.value.testId == testId && _uiState.value.testWithQuestions != null && _uiState.value.totalQuestions > 0) {
            return
        }

        val isSwitchingTest = _uiState.value.testId != testId
        if (isSwitchingTest) {
            resetActiveQuestionTiming()
        }
        _uiState.update {
            if (isSwitchingTest) {
                TakeMockTestUiState(testId = testId, isLoading = true)
            } else {
                it.copy(testId = testId, isLoading = true, errorMessage = null)
            }
        }

        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                if (questionGenJob?.isActive != true) {
                    repository.markStaleGeneratingMockTestsPartial(aiLearningEngine.activeGeneratingTestIdsSnapshot())
                }
                // Immediate direct load for instantaneous response
                val directTest = repository.getMockTestById(testId)
                val directQuestions = repository.getQuestionsForTest(testId)
                var directTwq = if (directTest != null) {
                    MockTestWithQuestions(directTest, directQuestions)
                } else {
                    repository.getMockTestWithQuestions(testId)
                }

                if (directTwq != null && directTwq.questions.isEmpty() && directQuestions.isNotEmpty()) {
                    directTwq = directTwq.copy(questions = directQuestions)
                }

                if (directTwq != null) {
                    applyTestLoaded(directTwq)
                }

                // Continuous Flow collection for live updates
                repository.getMockTestWithQuestionsFlow(testId).collect { flowTwq ->
                    val currentInMemoryQuestions = _uiState.value.testWithQuestions
                        ?.takeIf { it.test.id == testId }
                        ?.questions
                        ?.takeIf { it.isNotEmpty() }
                    val effectiveTwq = when {
                        flowTwq != null && flowTwq.questions.isNotEmpty() -> flowTwq
                        flowTwq != null && currentInMemoryQuestions != null -> flowTwq.copy(questions = currentInMemoryQuestions)
                        flowTwq != null && directQuestions.isNotEmpty() -> flowTwq.copy(questions = directQuestions)
                        else -> flowTwq ?: directTwq
                    }

                    if (effectiveTwq != null) {
                        applyTestLoaded(effectiveTwq)
                    } else if (directTwq == null) {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = "Mock exam not found. It may have been deleted."
                            )
                        }
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.localizedMessage ?: "Failed to load mock exam."
                    )
                }
            }
        }
    }

    fun generateMissingQuestions() {
        val testId = _uiState.value.testId.ifBlank {
            _uiState.value.testWithQuestions?.test?.id.orEmpty()
        }
        if (testId.isBlank()) return

        _uiState.update {
            it.copy(
                isGeneratingQuestions = true,
                generationProgressText = "Preparing exam questions...",
                errorMessage = null
            )
        }
        val twq = _uiState.value.testWithQuestions
        _generationProgress.value = GenerationProgress(
            done = twq?.questions?.size ?: 0,
            total = twq?.test?.totalQuestions ?: 0,
            attempt = 1,
            status = "Preparing exam questions..."
        )

        questionGenJob?.cancel()
        questionGenJob = viewModelScope.launch {
            val progressCollector = launch {
                aiLearningEngine.generationProgress.collect { progress ->
                    if (progress.total > 0 || progress.status.isNotBlank()) {
                        _generationProgress.value = progress
                    }
                }
            }
            try {
                val result = aiLearningEngine.generateQuestionsForExistingTest(
                    testId = testId,
                    onProgress = { currentBatch, totalBatches, questionsGenerated ->
                        _uiState.update {
                            it.copy(
                                generationProgressText = "Generating Part $currentBatch of $totalBatches ($questionsGenerated questions ready)..."
                            )
                        }
                    }
                )

                result.fold(
                    onSuccess = { questions ->
                        val test = repository.getMockTestById(testId)
                        if (test != null) {
                            val loadedTwq = MockTestWithQuestions(test, questions)
                            applyTestLoaded(loadedTwq)
                        }
                        val partialWarning = if (test != null && test.status == MockTestStatus.PARTIAL) {
                            val missing = (test.totalQuestions - questions.size).coerceAtLeast(1)
                            "Saved ${questions.size}/${test.totalQuestions} questions (incomplete). Tap Resume Generation to generate the remaining $missing."
                        } else null
                        _uiState.update {
                            it.copy(
                                isGeneratingQuestions = false,
                                generationProgressText = "",
                                errorMessage = partialWarning
                            )
                        }
                    },
                    onFailure = { error ->
                        _uiState.update {
                            it.copy(
                                isGeneratingQuestions = false,
                                generationProgressText = "",
                                errorMessage = error.localizedMessage ?: "Failed to generate questions. Please try again."
                            )
                        }
                    }
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                _uiState.update {
                    it.copy(
                        isGeneratingQuestions = false,
                        generationProgressText = ""
                    )
                }
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isGeneratingQuestions = false,
                        generationProgressText = "",
                        errorMessage = e.localizedMessage ?: "Failed to generate questions. Please try again."
                    )
                }
            } finally {
                progressCollector.cancel()
            }
        }
    }

    fun cancelGeneration() {
        questionGenJob?.cancel()
        questionGenJob = null
        _generationProgress.update { it.copy(status = "Cancelled") }
        _uiState.update {
            it.copy(
                isGeneratingQuestions = false,
                generationProgressText = ""
            )
        }
    }

    private suspend fun applyTestLoaded(twq: MockTestWithQuestions) {
        val hasPendingLocalWrites = pendingLocalMutations.get() > 0 &&
            _uiState.value.testWithQuestions?.test?.id == twq.test.id
        if (hasPendingLocalWrites) {
            return
        }

        val test = twq.test
        val sortedQuestions = twq.questions.sortedBy { it.questionIndex }
        val pattern = ExamPatternCatalog.decodePattern(test.examPatternJson)
        val sectionOrder = resolveOrderedSectionNames(sortedQuestions, pattern)
        val isIncomplete = test.status == MockTestStatus.GENERATING ||
            test.status == MockTestStatus.PARTIAL ||
            (test.status != MockTestStatus.COMPLETED && sortedQuestions.size < test.totalQuestions)
        val timeLimitSec = (test.timeLimitMinutes.coerceAtLeast(1)) * 60
        val initialRemaining = if (test.timeSpentSeconds > 0) {
            (timeLimitSec - test.timeSpentSeconds).coerceAtLeast(0)
        } else {
            timeLimitSec
        }

        val shouldMarkInProgress = !isIncomplete && sortedQuestions.isNotEmpty() && test.status == MockTestStatus.NOT_STARTED
        val effectiveTest = if (shouldMarkInProgress) test.copy(status = MockTestStatus.IN_PROGRESS) else test

        val initialQuestionIndex = _uiState.value.currentQuestionIndex.coerceIn(0, (sortedQuestions.size - 1).coerceAtLeast(0))
        val initialQuestions = if (!isIncomplete && sortedQuestions.isNotEmpty()) {
            sortedQuestions.mapIndexed { idx, q ->
                if (idx == initialQuestionIndex && !q.isVisited) q.copy(isVisited = true) else q
            }
        } else {
            sortedQuestions
        }

        val activeQSec = initialQuestions.getOrNull(initialQuestionIndex)?.sectionName.orEmpty()
        val initialActiveSectionIndex = if (sectionOrder.isNotEmpty()) {
            sectionOrder.indexOfFirst { it.equals(activeQSec, ignoreCase = true) }
                .takeIf { it >= 0 }
                ?: _uiState.value.activeSectionIndex.coerceIn(0, sectionOrder.lastIndex)
        } else 0

        val finalInitialQuestions = initialQuestions

        _uiState.update { state ->
            val curRemaining = if (state.remainingSeconds > 0) state.remainingSeconds else initialRemaining
            val safeQuestionIdx = state.currentQuestionIndex.coerceIn(0, (finalInitialQuestions.size - 1).coerceAtLeast(0))
            val safeQSec = finalInitialQuestions.getOrNull(safeQuestionIdx)?.sectionName.orEmpty()
            val safeActiveSecIdx = if (sectionOrder.isNotEmpty()) {
                sectionOrder.indexOfFirst { it.equals(safeQSec, ignoreCase = true) }
                    .takeIf { it >= 0 }
                    ?: initialActiveSectionIndex
            } else 0
            state.copy(
                testWithQuestions = twq.copy(test = effectiveTest, questions = finalInitialQuestions),
                remainingSeconds = curRemaining,
                currentQuestionIndex = safeQuestionIdx,
                examPattern = pattern,
                sectionNames = sectionOrder,
                activeSectionIndex = safeActiveSecIdx,
                sectionRemainingSeconds = emptyMap(),
                lockedSections = emptySet(),
                isLoading = false,
                errorMessage = if (finalInitialQuestions.isEmpty() && !isIncomplete) "This mock exam has no questions generated yet." else null
            )
        }

        if (shouldMarkInProgress) {
            persistenceMutex.withLock {
                repository.updateMockTest(effectiveTest)
            }
        }

        val firstVisible = finalInitialQuestions.getOrNull(initialQuestionIndex)
        if (!isIncomplete && firstVisible != null && sortedQuestions.getOrNull(initialQuestionIndex)?.isVisited == false) {
            persistenceMutex.withLock {
                repository.updateQuestionTimingAndVisit(firstVisible.id, firstVisible.timeSpentSeconds, true)
            }
        }

        if (timerJob == null && !_uiState.value.isPaused && !isIncomplete && effectiveTest.status != MockTestStatus.COMPLETED && finalInitialQuestions.isNotEmpty()) {
            startTimer()
        }
    }

    private fun resolveOrderedSectionNames(
        questions: List<MockTestQuestionEntity>,
        pattern: ExamPatternConfig?
    ): List<String> {
        val distinctInQuestions = questions.map { it.sectionName.trim() }.filter { it.isNotBlank() }.distinct()
        if (distinctInQuestions.isEmpty()) return emptyList()
        if (pattern == null || pattern.sections.isEmpty()) return distinctInQuestions
        val ordered = mutableListOf<String>()
        pattern.sections.forEach { sec ->
            val matched = distinctInQuestions.firstOrNull { it.equals(sec.name, ignoreCase = true) }
            if (matched != null && matched !in ordered) ordered.add(matched)
        }
        distinctInQuestions.forEach { name ->
            if (name !in ordered) ordered.add(name)
        }
        return ordered
    }

    private fun startTimer() {
        if (_uiState.value.isPaused) return
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            _uiState.update { it.copy(isTimerRunning = true) }
            var tickPersistCounter = 0
            while (_uiState.value.remainingSeconds > 0 && !_uiState.value.isPaused) {
                delay(1000L)
                if (_uiState.value.isPaused) break
                var shouldAutoSubmitAfterTick = false
                var tickedQuestionId: String? = null

                _uiState.update { state ->
                    if (state.isPaused) return@update state
                    val newRemaining = (state.remainingSeconds - 1).coerceAtLeast(0)
                    tickedQuestionId = state.currentQuestion?.id
                    if (newRemaining == 0) shouldAutoSubmitAfterTick = true
                    state.copy(remainingSeconds = newRemaining)
                }

                if (_uiState.value.isPaused) break
                recordActiveQuestionTick(tickedQuestionId)

                tickPersistCounter++
                if (tickPersistCounter >= 10) {
                    tickPersistCounter = 0
                    checkpointProgress()
                }

                if (shouldAutoSubmitAfterTick) break
            }
            _uiState.update { it.copy(isTimerRunning = false) }
            // Auto submit only when time expires (never when paused)
            if (!_uiState.value.isPaused && _uiState.value.remainingSeconds == 0) {
                submitTest { /* navigated by screen */ }
            }
        }
    }

    fun checkpointProgress() {
        val state = _uiState.value
        val twq = state.testWithQuestions ?: return
        if (
            state.isSubmitting ||
            state.isIncompleteGeneration ||
            state.isGeneratingQuestions ||
            twq.test.status == MockTestStatus.COMPLETED ||
            state.totalQuestions == 0
        ) {
            return
        }

        val activeQ = flushActiveQuestionElapsedIntoState()
        val latestState = _uiState.value
        val latestTwq = latestState.testWithQuestions ?: twq
        val spentSec = ((latestTwq.test.timeLimitMinutes.coerceAtLeast(1)) * 60 - latestState.remainingSeconds).coerceAtLeast(0)
        val updatedTest = latestTwq.test.copy(
            status = if (latestTwq.test.status == MockTestStatus.NOT_STARTED) MockTestStatus.IN_PROGRESS else latestTwq.test.status,
            timeSpentSeconds = spentSec
        )

        pendingLocalMutations.incrementAndGet()
        _uiState.update {
            it.copy(testWithQuestions = latestTwq.copy(test = updatedTest))
        }
        viewModelScope.launch {
            try {
                persistenceMutex.withLock {
                    if (activeQ != null) {
                        runCatching {
                            repository.updateQuestionTimingAndVisit(activeQ.id, activeQ.timeSpentSeconds, true)
                        }
                    }
                    runCatching {
                        repository.updateMockTest(updatedTest)
                    }
                }
            } finally {
                pendingLocalMutations.decrementAndGet()
            }
        }
    }

    fun pauseTest() {
        val state = _uiState.value
        val twq = state.testWithQuestions ?: return
        if (
            state.isPaused ||
            state.isSubmitting ||
            state.isIncompleteGeneration ||
            state.isGeneratingQuestions ||
            twq.test.status == MockTestStatus.COMPLETED ||
            state.totalQuestions == 0
        ) {
            return
        }

        timerJob?.cancel()
        timerJob = null
        val activeQ = flushActiveQuestionElapsedIntoState()
        val latestState = _uiState.value
        val latestTwq = latestState.testWithQuestions ?: twq
        val spentSec = ((latestTwq.test.timeLimitMinutes.coerceAtLeast(1)) * 60 - latestState.remainingSeconds).coerceAtLeast(0)
        val updatedTest = latestTwq.test.copy(
            status = if (latestTwq.test.status == MockTestStatus.NOT_STARTED) MockTestStatus.IN_PROGRESS else latestTwq.test.status,
            timeSpentSeconds = spentSec
        )

        pendingLocalMutations.incrementAndGet()
        _uiState.update {
            it.copy(
                testWithQuestions = latestTwq.copy(test = updatedTest),
                isTimerRunning = false,
                isPaused = true,
                showPalette = false
            )
        }

        viewModelScope.launch {
            try {
                persistenceMutex.withLock {
                    if (activeQ != null) {
                        repository.updateQuestionTimingAndVisit(activeQ.id, activeQ.timeSpentSeconds, true)
                    }
                    repository.updateMockTest(updatedTest)
                }
            } finally {
                pendingLocalMutations.decrementAndGet()
            }
        }
    }

    fun resumeTest() {
        val state = _uiState.value
        val twq = state.testWithQuestions ?: return
        if (!state.isPaused || state.isSubmitting || twq.test.status == MockTestStatus.COMPLETED) {
            return
        }
        _uiState.update { it.copy(isPaused = false) }
        if (state.remainingSeconds > 0 && !state.isIncompleteGeneration && state.totalQuestions > 0) {
            startTimer()
        }
    }

    fun togglePause() {
        if (_uiState.value.isPaused) resumeTest() else pauseTest()
    }

    fun pauseAndExit(onExit: () -> Unit) {
        val state = _uiState.value
        val twq = state.testWithQuestions
        if (
            twq == null ||
            state.isSubmitting ||
            state.isIncompleteGeneration ||
            state.isGeneratingQuestions ||
            twq.test.status == MockTestStatus.COMPLETED ||
            state.totalQuestions == 0
        ) {
            onExit()
            return
        }

        timerJob?.cancel()
        timerJob = null
        val activeQ = flushActiveQuestionElapsedIntoState()
        val latestState = _uiState.value
        val latestTwq = latestState.testWithQuestions ?: twq
        val spentSec = ((latestTwq.test.timeLimitMinutes.coerceAtLeast(1)) * 60 - latestState.remainingSeconds).coerceAtLeast(0)
        val updatedTest = latestTwq.test.copy(
            status = if (latestTwq.test.status == MockTestStatus.NOT_STARTED) MockTestStatus.IN_PROGRESS else latestTwq.test.status,
            timeSpentSeconds = spentSec
        )

        _uiState.update {
            it.copy(
                testWithQuestions = latestTwq.copy(test = updatedTest),
                isTimerRunning = false,
                isPaused = true,
                showPalette = false
            )
        }

        viewModelScope.launch {
            try {
                persistenceMutex.withLock {
                    if (activeQ != null) {
                        runCatching {
                            repository.updateQuestionTimingAndVisit(activeQ.id, activeQ.timeSpentSeconds, true)
                        }
                    }
                    runCatching {
                        repository.updateMockTest(updatedTest)
                    }
                }
            } finally {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    onExit()
                }
            }
        }
    }

    private fun navigateToQuestionIndex(targetIndex: Int, closeSheet: Boolean = false) {
        if (_uiState.value.isPaused) return
        val previousQ = flushActiveQuestionElapsedIntoState()
        val state = _uiState.value
        val twq = state.testWithQuestions ?: return
        val questions = twq.questions
        if (targetIndex !in questions.indices) return

        val destination = questions[targetIndex]
        resetActiveQuestionTiming(destination.id)

        val newSecIndex = if (destination.sectionName.isNotBlank() && state.sectionNames.isNotEmpty()) {
            state.sectionNames.indexOfFirst { it.equals(destination.sectionName, ignoreCase = true) }
                .takeIf { it >= 0 } ?: state.activeSectionIndex
        } else state.activeSectionIndex

        val updatedQuestions = questions.mapIndexed { idx, q ->
            if (idx == targetIndex && !q.isVisited) q.copy(isVisited = true) else q
        }
        val destUpdated = updatedQuestions[targetIndex]

        pendingLocalMutations.incrementAndGet()
        _uiState.update { cur ->
            cur.copy(
                testWithQuestions = twq.copy(questions = updatedQuestions),
                currentQuestionIndex = targetIndex,
                activeSectionIndex = newSecIndex,
                showPalette = if (closeSheet) false else cur.showPalette
            )
        }

        viewModelScope.launch {
            try {
                persistenceMutex.withLock {
                    if (previousQ != null && previousQ.id != destUpdated.id) {
                        repository.updateQuestionTimingAndVisit(previousQ.id, previousQ.timeSpentSeconds, true)
                    }
                    repository.updateQuestionTimingAndVisit(destUpdated.id, destUpdated.timeSpentSeconds, true)
                }
            } finally {
                pendingLocalMutations.decrementAndGet()
            }
        }
    }

    fun selectSection(sectionIndex: Int) {
        val state = _uiState.value
        val targetSec = state.sectionNames.getOrNull(sectionIndex) ?: return
        val firstQIndex = state.testWithQuestions?.questions?.indexOfFirst {
            it.sectionName.equals(targetSec, ignoreCase = true)
        } ?: -1
        if (firstQIndex >= 0) {
            navigateToQuestionIndex(firstQIndex)
        }
    }

    fun advanceToNextSection() {
        val state = _uiState.value
        val nextIdx = (state.activeSectionIndex + 1).takeIf { it < state.sectionNames.size } ?: return
        selectSection(nextIdx)
    }

    fun selectQuestion(index: Int) {
        navigateToQuestionIndex(index, closeSheet = true)
    }

    fun nextQuestion() {
        val nextIdx = _uiState.value.nextAccessibleIndex ?: return
        navigateToQuestionIndex(nextIdx)
    }

    fun prevQuestion() {
        val prevIdx = _uiState.value.prevAccessibleIndex ?: return
        navigateToQuestionIndex(prevIdx)
    }

    fun selectOption(optionIndex: Int) {
        if (_uiState.value.isPaused) return
        val question = _uiState.value.currentQuestion ?: return
        val currentTwq = _uiState.value.testWithQuestions ?: return
        if (optionIndex !in question.optionsList.indices) return
        val optionText = question.optionsList[optionIndex]

        val (newUserSelectedOption, newSelectedAnswers) = if (question.isMultiSelect) {
            val currentSelectedIndices = question.effectiveSelectedIndices.toMutableList()
            if (optionIndex in currentSelectedIndices) {
                currentSelectedIndices.removeAll { it == optionIndex }
            } else {
                currentSelectedIndices.add(optionIndex)
            }
            val normalizedIndices = currentSelectedIndices.distinct().sorted()
            val primaryIdx = normalizedIndices.firstOrNull() ?: -1
            val answers = normalizedIndices.map { idx ->
                question.optionsList[idx].ifBlank { idx.toString() }
            }
            Pair(primaryIdx, answers)
        } else {
            Pair(optionIndex, listOf(optionText.ifBlank { optionIndex.toString() }))
        }

        // Update in-memory state immediately for instantaneous responsive feedback
        val updatedQuestions = currentTwq.questions.map { q ->
            if (q.id == question.id) {
                q.copy(
                    userSelectedOption = newUserSelectedOption,
                    userSelectedAnswers = newSelectedAnswers
                )
            } else q
        }
        val updatedAnsweredCount = updatedQuestions.count { it.isAnswered }
        val updatedTest = currentTwq.test.copy(totalAnswered = updatedAnsweredCount)

        pendingLocalMutations.incrementAndGet()
        _uiState.update {
            it.copy(testWithQuestions = currentTwq.copy(test = updatedTest, questions = updatedQuestions))
        }

        // Persist sequentially to prevent out-of-order DB writes or stale flow overwrites
        viewModelScope.launch {
            try {
                persistenceMutex.withLock {
                    repository.answerMockTestQuestion(question.id, newUserSelectedOption, newSelectedAnswers)
                    repository.updateMockTest(updatedTest)
                }
            } finally {
                pendingLocalMutations.decrementAndGet()
            }
        }
    }

    fun clearCurrentAnswer() {
        if (_uiState.value.isPaused) return
        val question = _uiState.value.currentQuestion ?: return
        val currentTwq = _uiState.value.testWithQuestions ?: return

        val updatedQuestions = currentTwq.questions.map { q ->
            if (q.id == question.id) {
                q.copy(userSelectedOption = -1, userSelectedAnswers = emptyList())
            } else q
        }
        val updatedAnsweredCount = updatedQuestions.count { it.isAnswered }
        val updatedTest = currentTwq.test.copy(totalAnswered = updatedAnsweredCount)

        pendingLocalMutations.incrementAndGet()
        _uiState.update {
            it.copy(testWithQuestions = currentTwq.copy(test = updatedTest, questions = updatedQuestions))
        }

        viewModelScope.launch {
            try {
                persistenceMutex.withLock {
                    repository.answerMockTestQuestion(question.id, -1, emptyList())
                    repository.updateMockTest(updatedTest)
                }
            } finally {
                pendingLocalMutations.decrementAndGet()
            }
        }
    }

    fun toggleFlag() {
        if (_uiState.value.isPaused) return
        val question = _uiState.value.currentQuestion ?: return
        val currentTwq = _uiState.value.testWithQuestions ?: return
        val newFlag = !question.isFlagged

        val updatedQuestions = currentTwq.questions.map { q ->
            if (q.id == question.id) q.copy(isFlagged = newFlag) else q
        }

        pendingLocalMutations.incrementAndGet()
        _uiState.update {
            it.copy(testWithQuestions = currentTwq.copy(questions = updatedQuestions))
        }

        viewModelScope.launch {
            try {
                persistenceMutex.withLock {
                    repository.toggleQuestionFlag(question.id, newFlag)
                }
            } finally {
                pendingLocalMutations.decrementAndGet()
            }
        }
    }

    fun openPalette() {
        if (_uiState.value.isPaused) return
        _uiState.update { it.copy(showPalette = true) }
    }

    fun closePalette() {
        _uiState.update { it.copy(showPalette = false) }
    }

    fun showSubmitConfirmation() {
        _uiState.update { it.copy(showSubmitConfirmDialog = true) }
    }

    fun dismissSubmitConfirmation() {
        _uiState.update { it.copy(showSubmitConfirmDialog = false) }
    }

    fun clearActionMessage() {
        _uiState.update { it.copy(actionMessage = null) }
    }

    fun reportAndRegenerateQuestion(questionId: String, reason: String) {
        if (_uiState.value.isPaused) return
        val currentTwq = _uiState.value.testWithQuestions ?: return
        if (_uiState.value.regeneratingQuestionId != null) return

        _uiState.update { it.copy(regeneratingQuestionId = questionId, errorMessage = null, actionMessage = null) }
        viewModelScope.launch {
            aiLearningEngine.regenerateSingleQuestion(
                testId = currentTwq.test.id,
                questionId = questionId,
                reportReason = reason
            ).fold(
                onSuccess = { replacement ->
                    pendingLocalMutations.incrementAndGet()
                    try {
                        val latestTwq = _uiState.value.testWithQuestions ?: currentTwq
                        val updatedQuestions = latestTwq.questions.map { if (it.id == replacement.id) replacement else it }
                        synchronized(timingLock) {
                            if (activeQuestionTimingId == replacement.id) {
                                activeQuestionElapsedDelta = 0
                            }
                        }
                        val updatedTest = latestTwq.test.copy(totalAnswered = updatedQuestions.count { it.isAnswered })
                        persistenceMutex.withLock {
                            repository.updateMockTest(updatedTest)
                        }
                        _uiState.update {
                            it.copy(
                                testWithQuestions = latestTwq.copy(test = updatedTest, questions = updatedQuestions),
                                regeneratingQuestionId = null,
                                actionMessage = "Replaced Q${replacement.questionIndex + 1} cleanly."
                            )
                        }
                    } finally {
                        pendingLocalMutations.decrementAndGet()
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

    fun submitTest(onCompleted: (String) -> Unit) {
        if (_uiState.value.testWithQuestions == null) return
        timerJob?.cancel()
        timerJob = null
        val flushedActiveQ = flushActiveQuestionElapsedIntoState()

        _uiState.update { it.copy(isSubmitting = true, isTimerRunning = false, isPaused = false, showSubmitConfirmDialog = false) }

        viewModelScope.launch {
            try {
                persistenceMutex.withLock {
                    val twq = _uiState.value.testWithQuestions ?: return@withLock
                    val questions = twq.questions
                    val totalQuestions = questions.size
                    var totalCorrect = 0
                    var totalAnswered = 0

                    // Load course chapters if available so mistake records reference a valid chapterId foreign key
                    val pathDetails = runCatching { repository.getStudyPathWithModules(twq.test.pathId) }.getOrNull()
                    val allChapters = pathDetails?.modules?.flatMap { it.chapters }.orEmpty()

                    for (q in questions) {
                        if (q.isAnswered) {
                            totalAnswered++
                            if (q.isCorrect) {
                                totalCorrect++
                            } else {
                                // Find a valid chapter in the course or fallback chapter to satisfy foreign key constraint
                                val validChapter = allChapters.firstOrNull { ch ->
                                    ch.title.contains(q.topic, ignoreCase = true) || q.topic.contains(ch.title, ignoreCase = true)
                                } ?: allChapters.firstOrNull()

                                if (validChapter != null) {
                                    val userSelectedText = if (q.userSelectedAnswers.isNotEmpty()) {
                                        q.userSelectedAnswers.joinToString(", ")
                                    } else {
                                        q.optionsList.getOrNull(q.userSelectedOption).orEmpty()
                                    }
                                    val correctText = if (q.correctAnswers.isNotEmpty()) {
                                        q.correctAnswers.joinToString(", ")
                                    } else {
                                        q.optionsList.getOrNull(q.correctOptionIndex).orEmpty()
                                    }
                                    runCatching {
                                        repository.recordMistake(
                                            MistakeRecordEntity(
                                                id = UUID.randomUUID().toString(),
                                                chapterId = validChapter.id,
                                                pathId = twq.test.pathId,
                                                conceptKey = q.topic,
                                                questionPrompt = q.questionText,
                                                userSelectedAnswer = userSelectedText,
                                                correctAnswer = correctText,
                                                explanation = q.explanation,
                                                failureCount = 1,
                                                timestamp = System.currentTimeMillis()
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    val evaluation = ExamPatternCatalog.evaluateScore(
                        test = twq.test,
                        questions = questions,
                        pattern = _uiState.value.examPattern
                    )

                    val activeQ = flushedActiveQ ?: _uiState.value.currentQuestion
                    if (activeQ != null) {
                        runCatching {
                            repository.updateQuestionTimingAndVisit(activeQ.id, activeQ.timeSpentSeconds, true)
                        }
                    }

                    val totalLimitSec = twq.test.timeLimitMinutes * 60
                    val spentSec = (totalLimitSec - _uiState.value.remainingSeconds).coerceAtLeast(0)

                    val completedTest = twq.test.copy(
                        status = MockTestStatus.COMPLETED,
                        score = evaluation.percentage,
                        totalCorrect = evaluation.totalCorrect,
                        totalAnswered = evaluation.totalCorrect + evaluation.totalIncorrect,
                        timeSpentSeconds = spentSec,
                        completedAt = System.currentTimeMillis(),
                        rawMarks = evaluation.rawMarks,
                        maxMarks = evaluation.maxMarks,
                        passedCutoffs = evaluation.passedCutoffs
                    )

                    repository.updateMockTest(completedTest)

                    runCatching {
                        val attempt = org.opened.app.core.analytics.MockTestAnalyticsEngine.buildAttemptEntity(
                            test = completedTest,
                            questions = questions,
                            evaluation = evaluation
                        )
                        repository.recordMockTestAttempt(attempt)
                    }
                }

                val submittedTestId = _uiState.value.testWithQuestions?.test?.id ?: _uiState.value.testId
                _uiState.update { it.copy(isSubmitting = false) }
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    onCompleted(submittedTestId)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        errorMessage = "Error saving exam results: ${e.localizedMessage ?: "Unknown error"}"
                    )
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        questionGenJob?.cancel()
        loadJob?.cancel()
    }
}
