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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.opened.app.core.ai.AiProvider
import org.opened.app.core.ai.formatUserFriendlyAiError
import org.opened.app.core.database.entity.StudyPlanTaskEntity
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
