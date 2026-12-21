package org.opened.app.ui.codeprep

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.opened.app.core.ai.GenerationProgress
import org.opened.app.core.ai.JsonRepairer
import org.opened.app.core.codeprep.AvailableToolchainInfo
import org.opened.app.core.codeprep.CodePrepEngine
import org.opened.app.core.codeprep.CodePrepRepository
import org.opened.app.core.codeprep.CodePrepToolchainRunner
import org.opened.app.core.codeprep.PlatformCodePrepSandboxes
import org.opened.app.core.database.entity.CodePrepAttemptEntity
import org.opened.app.core.database.entity.CodePrepCategory
import org.opened.app.core.database.entity.CodePrepModeMix
import org.opened.app.core.database.entity.CodePrepQuestionEntity
import org.opened.app.core.database.entity.CodePrepSessionStatus
import org.opened.app.core.database.entity.CodePrepSetEntity
import org.opened.app.core.database.entity.CodePrepSetWithQuestions
import org.opened.app.core.database.entity.CodePrepValidationFeedback
import org.opened.app.core.database.entity.CodePrepValidationStatus
import org.opened.app.core.database.model.StudyPathSummary
import org.opened.app.domain.repository.OpenEDRepository
import java.util.UUID

data class CodePrepHubUiState(
    val allSets: List<CodePrepSetEntity> = emptyList(),
    val questionCounts: Map<String, Int> = emptyMap(),
    val attempts: List<CodePrepAttemptEntity> = emptyList(),
    val enrolledCourses: List<StudyPathSummary> = emptyList(),
    val supportsLocalSandbox: Boolean = false,
    val availableToolchains: List<AvailableToolchainInfo> = emptyList(),
    val selectedCategory: CodePrepCategory? = null,
    val searchQuery: String = "",
    val isLoading: Boolean = true,
    val showCreateDialog: Boolean = false,
    val preselectedCourseId: String? = null,
    val preselectedCategory: CodePrepCategory? = null,
    val preselectedPresetId: String? = null,
    val isGenerating: Boolean = false,
    val errorMessage: String? = null
) {
    val filteredSets: List<CodePrepSetEntity>
        get() {
            val categoryScoped = selectedCategory?.let { cat -> allSets.filter { it.category == cat } } ?: allSets
            val query = searchQuery.trim().lowercase()
            if (query.isEmpty()) return categoryScoped
            return categoryScoped.filter { set ->
                set.title.lowercase().contains(query) ||
                    set.topicLabel.lowercase().contains(query) ||
                    set.language.lowercase().contains(query) ||
                    set.category.shortLabel.lowercase().contains(query)
            }
        }

    val completedCount: Int
        get() = allSets.count { it.status == CodePrepSessionStatus.COMPLETED }

    val avgScore: Int
        get() {
            val finished = allSets.filter { it.status == CodePrepSessionStatus.COMPLETED }
            return if (finished.isEmpty()) 0 else finished.map { it.scorePercentage }.average().toInt()
        }
}

class CodePrepHubViewModel(
    private val openEdRepository: OpenEDRepository,
    private val codePrepRepository: CodePrepRepository,
    private val engine: CodePrepEngine,
    private val toolchainRunner: CodePrepToolchainRunner = PlatformCodePrepSandboxes.defaultToolchainRunner
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        CodePrepHubUiState(supportsLocalSandbox = toolchainRunner.supportsLocalCliExecution)
    )
    val uiState: StateFlow<CodePrepHubUiState> = _uiState.asStateFlow()

    val generationProgress: StateFlow<GenerationProgress> = engine.generationProgress

    private var loadJob: Job? = null
    private var generationJob: Job? = null

    fun loadHub() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (generationJob?.isActive != true) {
                codePrepRepository.markStaleGeneratingCodePrepSetsPartial(engine.activeGeneratingSetIdsSnapshot())
            }
            if (toolchainRunner.supportsLocalCliExecution) {
                launch {
                    val tools = toolchainRunner.detectAvailableToolchains()
                    _uiState.update { it.copy(availableToolchains = tools) }
                }
            }
            combine(
                codePrepRepository.getAllCodePrepSetsFlow(),
                codePrepRepository.getCodePrepQuestionCountsFlow(),
                codePrepRepository.getAllCodePrepAttemptsFlow(),
                openEdRepository.getVisibleCoursesFlow()
            ) { sets, counts, attempts, courses ->
                listOf(sets, counts, attempts, courses)
            }.collect { tuple ->
                @Suppress("UNCHECKED_CAST")
                val sets = tuple[0] as List<CodePrepSetEntity>
                @Suppress("UNCHECKED_CAST")
                val counts = tuple[1] as Map<String, Int>
                @Suppress("UNCHECKED_CAST")
                val attempts = tuple[2] as List<CodePrepAttemptEntity>
                @Suppress("UNCHECKED_CAST")
                val courses = tuple[3] as List<StudyPathSummary>
                _uiState.update {
                    it.copy(
                        allSets = sets,
                        questionCounts = counts,
                        attempts = attempts,
                        enrolledCourses = courses,
                        isLoading = false
                    )
                }
            }
        }
    }

    fun selectCategory(category: CodePrepCategory?) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun openCreateDialog(
        preselectedCourseId: String? = null,
        preselectedCategory: CodePrepCategory? = null,
        preselectedPresetId: String? = null
    ) {
        _uiState.update {
            it.copy(
                showCreateDialog = true,
                preselectedCourseId = preselectedCourseId,
                preselectedCategory = preselectedCategory,
                preselectedPresetId = preselectedPresetId,
                errorMessage = null
            )
        }
    }

    fun dismissCreateDialog() {
        _uiState.update {
            it.copy(
                showCreateDialog = false,
                preselectedCategory = null,
                preselectedPresetId = null
            )
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun cancelGeneration() {
        generationJob?.cancel()
        generationJob = null
        _uiState.update { it.copy(isGenerating = false) }
    }

    fun generateCodePrepSet(
        pathId: String?,
        title: String,
        category: CodePrepCategory,
        topicLabel: String,
        language: String,
        difficulty: String,
        modeMix: CodePrepModeMix,
        totalQuestions: Int,
        customFocusPrompt: String,
        onGenerated: (String) -> Unit = {}
    ) {
        if (_uiState.value.isGenerating) return
        _uiState.update { it.copy(showCreateDialog = false, isGenerating = true, errorMessage = null) }
        generationJob = viewModelScope.launch {
            engine.generateCodePrepSet(
                pathId = pathId,
                title = title,
                category = category,
                topicLabel = topicLabel,
                language = language,
                difficulty = difficulty,
                modeMix = modeMix,
                totalQuestions = totalQuestions,
                customFocusPrompt = customFocusPrompt
            ).fold(
                onSuccess = { created ->
                    _uiState.update { it.copy(isGenerating = false) }
                    onGenerated(created.id)
                },
                onFailure = { error ->
                    val isCancelled = error is kotlinx.coroutines.CancellationException
                    _uiState.update {
                        it.copy(
                            isGenerating = false,
                            errorMessage = if (isCancelled) null else (error.localizedMessage ?: "Failed to generate Code Prep set.")
                        )
                    }
                }
            )
        }
    }

    fun resumePartialGeneration(setId: String, onReady: (String) -> Unit = {}) {
        if (_uiState.value.isGenerating) return
        _uiState.update { it.copy(isGenerating = true, errorMessage = null) }
        generationJob = viewModelScope.launch {
            engine.resumeCodePrepSet(setId).fold(
                onSuccess = { updated ->
                    _uiState.update { it.copy(isGenerating = false) }
                    onReady(updated.id)
                },
                onFailure = { error ->
                    val isCancelled = error is kotlinx.coroutines.CancellationException
                    _uiState.update {
                        it.copy(
                            isGenerating = false,
                            errorMessage = if (isCancelled) null else (error.localizedMessage ?: "Failed to resume generation.")
                        )
                    }
                }
            )
        }
    }

    fun deleteSet(setId: String) {
        viewModelScope.launch {
            codePrepRepository.deleteCodePrepSet(setId)
        }
    }
}

data class CodePrepPlaygroundUiState(
    val setId: String = "",
    val setWithQuestions: CodePrepSetWithQuestions? = null,
    val currentQuestionIndex: Int = 0,
    val editorBuffers: Map<String, String> = emptyMap(),
    val feedbackByQuestionId: Map<String, CodePrepValidationFeedback> = emptyMap(),
    val showHintForQuestionIds: Set<String> = emptySet(),
    val supportsLocalSandbox: Boolean = false,
    val useLocalSandbox: Boolean = false,
    val availableToolchains: List<AvailableToolchainInfo> = emptyList(),
    val isLoading: Boolean = true,
    val isValidating: Boolean = false,
    val isRegeneratingQuestion: Boolean = false,
    val isFinishing: Boolean = false,
    val isPaused: Boolean = false,
    val elapsedSeconds: Int = 0,
    val actionMessage: String? = null,
    val errorMessage: String? = null
) {
    val questions: List<CodePrepQuestionEntity>
        get() = setWithQuestions?.questions.orEmpty()

    val totalQuestions: Int
        get() = questions.size

    val currentQuestion: CodePrepQuestionEntity?
        get() = questions.getOrNull(currentQuestionIndex)

    val currentEditorCode: String
        get() {
            val q = currentQuestion ?: return ""
            return editorBuffers[q.id] ?: q.effectiveEditorCode
        }

    val currentFeedback: CodePrepValidationFeedback?
        get() {
            val q = currentQuestion ?: return null
            return feedbackByQuestionId[q.id] ?: parseFeedbackSafely(q.lastFeedbackJson)
        }

    val passedCount: Int
        get() = questions.count {
            it.validationStatus == CodePrepValidationStatus.PASSED ||
                it.validationStatus == CodePrepValidationStatus.ASSISTED
        }

    val attemptedCount: Int
        get() = questions.count { it.hasAttemptedValidation }

    val hasPrev: Boolean
        get() = currentQuestionIndex > 0

    val hasNext: Boolean
        get() = currentQuestionIndex < questions.lastIndex

    companion object {
        fun parseFeedbackSafely(rawJson: String): CodePrepValidationFeedback? {
            if (rawJson.isBlank()) return null
            return runCatching {
                JsonRepairer.lenientJson.decodeFromString(CodePrepValidationFeedback.serializer(), rawJson)
            }.getOrNull()
        }
    }
}

class CodePrepPlaygroundViewModel(
    private val codePrepRepository: CodePrepRepository,
    private val engine: CodePrepEngine,
    private val toolchainRunner: CodePrepToolchainRunner = PlatformCodePrepSandboxes.defaultToolchainRunner
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        CodePrepPlaygroundUiState(supportsLocalSandbox = toolchainRunner.supportsLocalCliExecution)
    )
    val uiState: StateFlow<CodePrepPlaygroundUiState> = _uiState.asStateFlow()

    private val flushScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loadJob: Job? = null
    private var draftSaveJob: Job? = null
    private var timerJob: Job? = null

    fun loadSession(setId: String) {
        if (_uiState.value.setId == setId && _uiState.value.setWithQuestions != null) return
        _uiState.update { it.copy(setId = setId, isLoading = true, errorMessage = null) }

        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (toolchainRunner.supportsLocalCliExecution) {
                launch {
                    val tools = toolchainRunner.detectAvailableToolchains()
                    _uiState.update { it.copy(availableToolchains = tools) }
                }
            }
            codePrepRepository.getCodePrepSetWithQuestionsFlow(setId).collect { loaded ->
                if (loaded == null) {
                    _uiState.update {
                        it.copy(setWithQuestions = null, isLoading = false, errorMessage = "Code Prep session not found.")
                    }
                    return@collect
                }
                val sorted = loaded.copy(questions = loaded.questions.sortedBy { it.questionIndex })
                _uiState.update { state ->
                    val mergedBuffers = state.editorBuffers.toMutableMap()
                    val mergedFeedback = state.feedbackByQuestionId.toMutableMap()
                    for (q in sorted.questions) {
                        if (q.id !in mergedBuffers) {
                            mergedBuffers[q.id] = q.effectiveEditorCode
                        }
                        if (q.id !in mergedFeedback && q.lastFeedbackJson.isNotBlank()) {
                            CodePrepPlaygroundUiState.parseFeedbackSafely(q.lastFeedbackJson)?.let {
                                mergedFeedback[q.id] = it
                            }
                        }
                    }
                    val safeIdx = state.currentQuestionIndex.coerceIn(0, (sorted.questions.size - 1).coerceAtLeast(0))
                    val nextElapsed = if (state.elapsedSeconds == 0) sorted.set.timeSpentSeconds else state.elapsedSeconds
                    state.copy(
                        setWithQuestions = sorted,
                        currentQuestionIndex = safeIdx,
                        editorBuffers = mergedBuffers,
                        feedbackByQuestionId = mergedFeedback,
                        elapsedSeconds = nextElapsed,
                        isLoading = false
                    )
                }
                startTimerIfNeeded()
            }
        }
    }

    private fun startTimerIfNeeded() {
        if (_uiState.value.isPaused || timerJob?.isActive == true) return
        timerJob = viewModelScope.launch {
            var ticks = 0
            while (!_uiState.value.isPaused) {
                delay(1000L)
                if (_uiState.value.isPaused) break
                _uiState.update { it.copy(elapsedSeconds = it.elapsedSeconds + 1) }
                ticks++
                if (ticks >= 10) {
                    ticks = 0
                    checkpointProgress()
                }
            }
        }
    }

    fun checkpointProgress() {
        val state = _uiState.value
        val swq = state.setWithQuestions ?: return
        val updatedSet = swq.set.copy(
            timeSpentSeconds = state.elapsedSeconds,
            updatedAt = System.currentTimeMillis()
        )
        flushActiveDraftAsync()
        flushScope.launch {
            runCatching {
                codePrepRepository.updateCodePrepSet(updatedSet)
            }
        }
    }

    fun pauseSession() {
        val state = _uiState.value
        if (state.isPaused || state.setWithQuestions == null) return
        timerJob?.cancel()
        timerJob = null
        _uiState.update { it.copy(isPaused = true) }
        checkpointProgress()
    }

    fun resumeSession() {
        val state = _uiState.value
        if (!state.isPaused || state.setWithQuestions == null) return
        _uiState.update { it.copy(isPaused = false) }
        startTimerIfNeeded()
    }

    fun togglePause() {
        if (_uiState.value.isPaused) resumeSession() else pauseSession()
    }

    fun updateEditorCode(newCode: String) {
        val question = _uiState.value.currentQuestion ?: return
        _uiState.update { state ->
            state.copy(editorBuffers = state.editorBuffers + (question.id to newCode))
        }
        draftSaveJob?.cancel()
        draftSaveJob = viewModelScope.launch {
            delay(350L)
            codePrepRepository.saveCodePrepDraft(question.id, newCode)
        }
    }

    fun resetCurrentStarterCode() {
        val question = _uiState.value.currentQuestion ?: return
        draftSaveJob?.cancel()
        val starter = question.starterCode
        _uiState.update { state ->
            state.copy(
                editorBuffers = state.editorBuffers + (question.id to starter),
                actionMessage = "Reset editor to starter template."
            )
        }
        viewModelScope.launch {
            codePrepRepository.saveCodePrepDraft(question.id, starter)
        }
    }

    fun selectQuestion(index: Int) {
        val questions = _uiState.value.questions
        if (index !in questions.indices) return
        flushActiveDraftAsync()
        _uiState.update { it.copy(currentQuestionIndex = index, errorMessage = null) }
    }

    fun nextQuestion() {
        val idx = _uiState.value.currentQuestionIndex
        if (idx < _uiState.value.questions.lastIndex) {
            selectQuestion(idx + 1)
        }
    }

    fun prevQuestion() {
        val idx = _uiState.value.currentQuestionIndex
        if (idx > 0) {
            selectQuestion(idx - 1)
        }
    }

    fun setUseLocalSandbox(enabled: Boolean) {
        _uiState.update { it.copy(useLocalSandbox = enabled) }
    }

    fun toggleHintForCurrentQuestion() {
        val qId = _uiState.value.currentQuestion?.id ?: return
        _uiState.update { state ->
            val updated = if (qId in state.showHintForQuestionIds) {
                state.showHintForQuestionIds - qId
            } else {
                state.showHintForQuestionIds + qId
            }
            state.copy(showHintForQuestionIds = updated)
        }
    }

    fun validateCurrentQuestion() {
        val state = _uiState.value
        val set = state.setWithQuestions?.set ?: return
        val question = state.currentQuestion ?: return
        if (state.isValidating) return

        val codeToValidate = state.editorBuffers[question.id] ?: question.effectiveEditorCode
        draftSaveJob?.cancel()
        _uiState.update { it.copy(isValidating = true, errorMessage = null, actionMessage = null) }

        viewModelScope.launch {
            runCatching {
                engine.validateQuestionAnswer(
                    set = set,
                    question = question,
                    userCode = codeToValidate,
                    useLocalSandbox = state.useLocalSandbox && state.supportsLocalSandbox
                )
            }.fold(
                onSuccess = { feedback ->
                    _uiState.update { curr ->
                        curr.copy(
                            isValidating = false,
                            feedbackByQuestionId = curr.feedbackByQuestionId + (question.id to feedback)
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isValidating = false,
                            errorMessage = error.localizedMessage ?: "Validation failed."
                        )
                    }
                }
            )
        }
    }

    fun revealSolution() {
        val question = _uiState.value.currentQuestion ?: return
        markQuestionRevealedOptimistically(question.id)
        viewModelScope.launch {
            codePrepRepository.markCodePrepSolutionRevealed(question.id)
        }
    }

    fun loadSolutionIntoEditor() {
        val question = _uiState.value.currentQuestion ?: return
        draftSaveJob?.cancel()
        val solution = question.referenceSolution
        markQuestionRevealedOptimistically(question.id)
        _uiState.update { state ->
            state.copy(
                editorBuffers = state.editorBuffers + (question.id to solution),
                actionMessage = "Reference solution loaded into editor. Modify or validate anytime."
            )
        }
        viewModelScope.launch {
            codePrepRepository.markCodePrepSolutionRevealed(question.id)
            codePrepRepository.saveCodePrepDraft(question.id, solution)
        }
    }

    private fun markQuestionRevealedOptimistically(questionId: String) {
        _uiState.update { state ->
            val currentSet = state.setWithQuestions ?: return@update state
            val updatedQuestions = currentSet.questions.map { q ->
                if (q.id == questionId) q.copy(solutionRevealed = true) else q
            }
            state.copy(setWithQuestions = currentSet.copy(questions = updatedQuestions))
        }
    }

    fun regenerateCurrentQuestion() {
        val state = _uiState.value
        val set = state.setWithQuestions?.set ?: return
        val question = state.currentQuestion ?: return
        if (state.isRegeneratingQuestion || state.isValidating) return

        _uiState.update { it.copy(isRegeneratingQuestion = true, errorMessage = null, actionMessage = null) }
        viewModelScope.launch {
            engine.regenerateSingleQuestion(set, question).fold(
                onSuccess = { replacement ->
                    _uiState.update { curr ->
                        curr.copy(
                            isRegeneratingQuestion = false,
                            editorBuffers = curr.editorBuffers + (replacement.id to replacement.starterCode),
                            feedbackByQuestionId = curr.feedbackByQuestionId - replacement.id,
                            actionMessage = "Generated a fresh variation for Q${replacement.questionIndex + 1}."
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isRegeneratingQuestion = false,
                            errorMessage = error.localizedMessage ?: "Failed to regenerate question."
                        )
                    }
                }
            )
        }
    }

    fun finishSession(onCompleted: (String) -> Unit) {
        val state = _uiState.value
        val twq = state.setWithQuestions ?: return
        if (state.isFinishing) return
        draftSaveJob?.cancel()
        _uiState.update { it.copy(isFinishing = true) }

        viewModelScope.launch {
            state.currentQuestion?.let { q ->
                val activeText = state.editorBuffers[q.id] ?: q.effectiveEditorCode
                codePrepRepository.saveCodePrepDraft(q.id, activeText)
            }
            val fresh = codePrepRepository.getCodePrepSetWithQuestions(twq.set.id) ?: twq
            val total = fresh.questions.size.coerceAtLeast(1)
            val passed = fresh.questions.count {
                it.validationStatus == CodePrepValidationStatus.PASSED ||
                    it.validationStatus == CodePrepValidationStatus.ASSISTED
            }
            val scorePct = ((passed.toFloat() / total.toFloat()) * 100f).toInt()
            val now = System.currentTimeMillis()
            val finishedSet = fresh.set.copy(
                totalQuestions = fresh.questions.size,
                status = CodePrepSessionStatus.COMPLETED,
                passedCount = passed,
                scorePercentage = scorePct,
                timeSpentSeconds = state.elapsedSeconds,
                completedAt = now,
                updatedAt = now
            )
            codePrepRepository.updateCodePrepSet(finishedSet)
            codePrepRepository.recordCodePrepAttempt(
                CodePrepAttemptEntity(
                    id = UUID.randomUUID().toString(),
                    setId = finishedSet.id,
                    title = finishedSet.title,
                    category = finishedSet.category.name,
                    language = finishedSet.language,
                    totalQuestions = fresh.questions.size,
                    passedCount = passed,
                    scorePercentage = scorePct,
                    timeSpentSeconds = state.elapsedSeconds,
                    completedAt = now
                )
            )
            _uiState.update { it.copy(isFinishing = false) }
            onCompleted(finishedSet.id)
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(actionMessage = null, errorMessage = null) }
    }

    fun flushDraftSynchronouslyOnExit() {
        val state = _uiState.value
        val q = state.currentQuestion ?: return
        val draft = state.editorBuffers[q.id] ?: return
        draftSaveJob?.cancel()
        flushScope.launch {
            runCatching {
                codePrepRepository.saveCodePrepDraft(q.id, draft)
                val latest = codePrepRepository.getCodePrepSetWithQuestions(state.setId) ?: return@runCatching
                codePrepRepository.updateCodePrepSet(
                    latest.set.copy(
                        timeSpentSeconds = state.elapsedSeconds,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    private fun flushActiveDraftAsync() {
        val q = _uiState.value.currentQuestion ?: return
        val draft = _uiState.value.editorBuffers[q.id] ?: return
        draftSaveJob?.cancel()
        viewModelScope.launch {
            codePrepRepository.saveCodePrepDraft(q.id, draft)
        }
    }

    fun stopBackgroundJobs() {
        loadJob?.cancel()
        timerJob?.cancel()
        draftSaveJob?.cancel()
    }

    override fun onCleared() {
        stopBackgroundJobs()
        super.onCleared()
    }
}

enum class CodePrepResultFilter(val label: String) {
    ALL("All"),
    PASSED("Passed"),
    FAILED("Needs Work"),
    ASSISTED("Solution Revealed")
}

data class CodePrepResultUiState(
    val setId: String = "",
    val setWithQuestions: CodePrepSetWithQuestions? = null,
    val selectedFilter: CodePrepResultFilter = CodePrepResultFilter.ALL,
    val isLoading: Boolean = true
) {
    val questions: List<CodePrepQuestionEntity>
        get() = setWithQuestions?.questions.orEmpty()

    val filteredQuestions: List<CodePrepQuestionEntity>
        get() = when (selectedFilter) {
            CodePrepResultFilter.ALL -> questions
            CodePrepResultFilter.PASSED -> questions.filter {
                it.validationStatus == CodePrepValidationStatus.PASSED ||
                    it.validationStatus == CodePrepValidationStatus.ASSISTED
            }
            CodePrepResultFilter.FAILED -> questions.filter {
                it.validationStatus == CodePrepValidationStatus.FAILED ||
                    it.validationStatus == CodePrepValidationStatus.UNANSWERED
            }
            CodePrepResultFilter.ASSISTED -> questions.filter { it.solutionRevealed }
        }
}

class CodePrepResultViewModel(
    private val codePrepRepository: CodePrepRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(CodePrepResultUiState())
    val uiState: StateFlow<CodePrepResultUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    fun loadResult(setId: String) {
        _uiState.update { it.copy(setId = setId, isLoading = true) }
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            codePrepRepository.getCodePrepSetWithQuestionsFlow(setId).collect { loaded ->
                val sorted = loaded?.copy(questions = loaded.questions.sortedBy { it.questionIndex })
                _uiState.update { it.copy(setWithQuestions = sorted, isLoading = false) }
            }
        }
    }

    fun selectFilter(filter: CodePrepResultFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun practiceAgain(onReady: (String) -> Unit) {
        val setId = _uiState.value.setId
        if (setId.isBlank()) return
        viewModelScope.launch {
            codePrepRepository.resetCodePrepSetProgress(setId)
            onReady(setId)
        }
    }
}
