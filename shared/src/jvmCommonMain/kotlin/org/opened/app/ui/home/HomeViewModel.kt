package org.opened.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.opened.app.core.ai.AiProvider
import org.opened.app.core.ai.formatUserFriendlyAiError
import org.opened.app.core.database.entity.MistakeRecordEntity
import org.opened.app.core.database.entity.StudyPlanTaskEntity
import org.opened.app.core.learning.Sm2Rating
import org.opened.app.core.learning.Sm2ReviewCardState
import org.opened.app.core.learning.Sm2ReviewScheduler
import org.opened.app.core.plan.StudyPlanScheduler
import org.opened.app.core.platform.ApiKeyStore
import org.opened.app.core.platform.UserPreferencesStore
import org.opened.app.domain.repository.OpenEDRepository
import javax.inject.Inject

class HomeViewModel @Inject constructor(
    private val repository: OpenEDRepository,
    private val apiKeyStorage: ApiKeyStore,
    private val preferencesRepository: UserPreferencesStore
) : ViewModel() {

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable is kotlinx.coroutines.CancellationException) return@CoroutineExceptionHandler
        _uiState.update {
            it.copy(
                errorMessage = formatUserFriendlyAiError(throwable),
                isLoading = false,
                isSearching = false
            )
        }
    }

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null

    init {
        checkApiKey()
        loadStudyPaths()
        observeActiveExamPlan()
        observeMistakeReviewQueue()
    }

    private val sm2Json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val sm2Serializer = MapSerializer(String.serializer(), Sm2ReviewCardState.serializer())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun observeMistakeReviewQueue() {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            combine(
                repository.getAllStudyPathsFlow().flatMapLatest { paths ->
                    if (paths.isEmpty()) flowOf(emptyList())
                    else combine(paths.map { repository.getMistakesForPathFlow(it.studyPath.id) }) { lists ->
                        lists.flatMap { it }.sortedWith(
                            compareByDescending<MistakeRecordEntity> { it.failureCount }
                                .thenByDescending { it.timestamp }
                        )
                    }
                },
                preferencesRepository.userPreferencesFlow
            ) { mistakes, prefs ->
                val states = runCatching {
                    sm2Json.decodeFromString(sm2Serializer, prefs.sm2ReviewStateJson.ifBlank { "{}" })
                }.getOrElse { emptyMap() }
                mistakes to states
            }
                .catch { e ->
                    if (e is kotlinx.coroutines.CancellationException) throw e
                }
                .collectLatest { (mistakes, states) ->
                    val now = System.currentTimeMillis()
                    val due = mistakes.filter { Sm2ReviewScheduler.isDue(states[it.id], now) }
                    _uiState.update {
                        it.copy(
                            mistakeReviewCards = mistakes,
                            dueMistakeCards = due,
                            sm2CardStates = states
                        )
                    }
                }
        }
    }

    fun rateMistakeCard(card: MistakeRecordEntity, rating: Sm2Rating) {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            val currentStates = _uiState.value.sm2CardStates.toMutableMap()
            val existing = currentStates[card.id] ?: Sm2ReviewCardState(cardId = card.id)
            val updated = Sm2ReviewScheduler.applyRating(existing, rating)
            currentStates[card.id] = updated
            val encoded = sm2Json.encodeToString(sm2Serializer, currentStates)
            preferencesRepository.setSm2ReviewStateJson(encoded)
            val now = System.currentTimeMillis()
            val due = _uiState.value.mistakeReviewCards.filter { Sm2ReviewScheduler.isDue(currentStates[it.id], now) }
            _uiState.update {
                it.copy(
                    sm2CardStates = currentStates,
                    dueMistakeCards = due
                )
            }
        }
    }

    private fun observeActiveExamPlan() {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            combine(
                repository.getAllExamPlansFlow(),
                repository.getAllStudyPlanTasksFlow()
            ) { plans, tasks -> plans to tasks }
                .catch { e ->
                    if (e is kotlinx.coroutines.CancellationException) throw e
                }
                .collectLatest { (plans, allTasks) ->
                    val primary = plans.minByOrNull { it.targetExamDateMillis }
                    if (primary == null) {
                        _uiState.update {
                            it.copy(
                                activeExamPlan = null,
                                examCountdownDays = 0,
                                todayPlanTasks = emptyList(),
                                overduePlanTasksCount = 0
                            )
                        }
                    } else {
                        val todayKey = StudyPlanScheduler.formatDateKey(System.currentTimeMillis())
                        val planTasks = allTasks.filter { it.planId == primary.id }
                        val todayList = planTasks.filter { it.scheduledDateKey == todayKey }
                        val overdue = planTasks.count { !it.isCompleted && it.scheduledDateKey < todayKey }
                        val daysLeft = StudyPlanScheduler.daysRemaining(primary.targetExamDateMillis)
                        _uiState.update {
                            it.copy(
                                activeExamPlan = primary,
                                examCountdownDays = daysLeft,
                                todayPlanTasks = todayList,
                                overduePlanTasksCount = overdue
                            )
                        }
                    }
                }
        }
    }

    fun toggleTodayPlanTask(task: StudyPlanTaskEntity) {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            repository.toggleStudyPlanTaskCompleted(task.id, !task.isCompleted)
            val plan = repository.getExamPlanById(task.planId) ?: return@launch
            val updatedTasks = repository.getTasksForPlanFlow(plan.id).first()
            val updatedPlan = StudyPlanScheduler.applyStreakToPlan(plan, updatedTasks)
            repository.updateExamPlan(updatedPlan)
        }
    }

    fun checkApiKey() {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            try {
                val prefs = preferencesRepository.userPreferencesFlow.first()
                val provider = AiProvider.fromId(prefs.selectedProvider)
                val hasKey = apiKeyStorage.hasApiKeyForProvider(provider)
                _uiState.update { it.copy(hasApiKey = hasKey, activeProviderName = provider.displayName) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = formatUserFriendlyAiError(e)) }
            }
        }
    }

    private fun loadStudyPaths() {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            _uiState.update { it.copy(isLoading = true) }
            try {
                repository.getVisibleCoursesFlow()
                    .catch { e ->
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        _uiState.update { it.copy(isLoading = false, errorMessage = e.localizedMessage ?: "Failed to load courses.") }
                    }
                    .collectLatest { paths ->
                        _uiState.update { it.copy(studyPaths = paths, isLoading = false) }
                    }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = e.localizedMessage ?: "Failed to load courses.") }
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()

        if (query.isBlank()) {
            _uiState.update { it.copy(searchResults = emptyList(), isSearching = false) }
            return
        }

        searchJob = viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            try {
                _uiState.update { it.copy(isSearching = true) }
                delay(250)
                val results = repository.search(query.trim())
                _uiState.update { it.copy(searchResults = results, isSearching = false) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isSearching = false, errorMessage = e.localizedMessage ?: "Search failed.") }
            }
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        _uiState.update { it.copy(searchQuery = "", searchResults = emptyList(), isSearching = false) }
    }

    fun deleteStudyPath(pathId: String) {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            try {
                repository.deleteStudyPath(pathId)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.localizedMessage ?: "Failed to delete course.") }
            }
        }
    }

    fun clearErrorMessage() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}
