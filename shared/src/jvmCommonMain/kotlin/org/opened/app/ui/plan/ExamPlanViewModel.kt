package org.opened.app.ui.plan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.opened.app.core.analytics.MockTestAnalyticsEngine
import org.opened.app.core.database.entity.ExamPlanEntity
import org.opened.app.core.database.entity.StudyPlanTaskEntity
import org.opened.app.core.database.model.StudyPathSummary
import org.opened.app.core.plan.StudyPlanScheduler
import org.opened.app.domain.repository.OpenEDRepository
import java.util.UUID
import javax.inject.Inject

data class DailyPlanBucket(
    val dateKey: String,
    val dateMillis: Long,
    val tasks: List<StudyPlanTaskEntity>
)

data class ExamPlanUiState(
    val plans: List<ExamPlanEntity> = emptyList(),
    val selectedPlanId: String? = null,
    val tasksForSelectedPlan: List<StudyPlanTaskEntity> = emptyList(),
    val availableCourses: List<StudyPathSummary> = emptyList(),
    val todayDateKey: String = StudyPlanScheduler.formatDateKey(System.currentTimeMillis()),
    val showCreateDialog: Boolean = false,
    val isLoading: Boolean = true,
    val statusMessage: String? = null
) {
    val activePlan: ExamPlanEntity?
        get() = plans.firstOrNull { it.id == selectedPlanId } ?: plans.firstOrNull()

    val daysLeft: Int
        get() = activePlan?.let { StudyPlanScheduler.daysRemaining(it.targetExamDateMillis) } ?: 0

    val todayTasks: List<StudyPlanTaskEntity>
        get() = tasksForSelectedPlan.filter { it.scheduledDateKey == todayDateKey }

    val overdueTasks: List<StudyPlanTaskEntity>
        get() = tasksForSelectedPlan.filter { !it.isCompleted && it.scheduledDateKey < todayDateKey }

    val upcomingBuckets: List<DailyPlanBucket>
        get() = tasksForSelectedPlan
            .groupBy { it.scheduledDateKey }
            .entries
            .sortedBy { it.key }
            .map { (key, list) ->
                DailyPlanBucket(
                    dateKey = key,
                    dateMillis = list.firstOrNull()?.scheduledDateMillis ?: 0L,
                    tasks = list.sortedBy { it.orderIndex }
                )
            }

    val totalTasksCount: Int
        get() = tasksForSelectedPlan.size

    val completedTasksCount: Int
        get() = tasksForSelectedPlan.count { it.isCompleted }

    val overallProgressFraction: Float
        get() = if (totalTasksCount > 0) {
            (completedTasksCount.toFloat() / totalTasksCount.toFloat()).coerceIn(0f, 1f)
        } else 0f
}

class ExamPlanViewModel @Inject constructor(
    private val repository: OpenEDRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExamPlanUiState())
    val uiState: StateFlow<ExamPlanUiState> = _uiState.asStateFlow()

    init {
        observePlans()
    }

    private fun observePlans() {
        viewModelScope.launch {
            combine(
                repository.getAllExamPlansFlow(),
                repository.getAllStudyPlanTasksFlow(),
                repository.getVisibleCoursesFlow()
            ) { plans, allTasks, courses ->
                Triple(plans, allTasks, courses)
            }.collectLatest { (plans, allTasks, courses) ->
                val todayKey = StudyPlanScheduler.formatDateKey(System.currentTimeMillis())
                _uiState.update { cur ->
                    val resolvedSelectedId = cur.selectedPlanId?.takeIf { id -> plans.any { it.id == id } }
                        ?: plans.firstOrNull()?.id
                    val planTasks = if (resolvedSelectedId != null) {
                        allTasks.filter { it.planId == resolvedSelectedId }
                    } else {
                        emptyList()
                    }
                    cur.copy(
                        plans = plans,
                        selectedPlanId = resolvedSelectedId,
                        tasksForSelectedPlan = planTasks,
                        availableCourses = courses,
                        todayDateKey = todayKey,
                        isLoading = false
                    )
                }
            }
        }
    }

    fun selectPlan(planId: String) {
        viewModelScope.launch {
            val allTasks = repository.getAllStudyPlanTasksFlow().first()
            _uiState.update { cur ->
                cur.copy(
                    selectedPlanId = planId,
                    tasksForSelectedPlan = allTasks.filter { it.planId == planId }
                )
            }
        }
    }

    fun openCreateDialog() {
        _uiState.update { it.copy(showCreateDialog = true) }
    }

    fun dismissCreateDialog() {
        _uiState.update { it.copy(showCreateDialog = false) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun createExamPlan(
        examName: String,
        targetDateMillis: Long,
        pathId: String?,
        dailyMinutesTarget: Int,
        reminderEnabled: Boolean,
        reminderHour: Int,
        reminderMinute: Int,
        onPlansUpdated: ((List<ExamPlanEntity>) -> Unit)? = null
    ) {
        val cleanName = examName.trim().ifBlank { "Target Exam Prep" }
        viewModelScope.launch {
            val planId = UUID.randomUUID().toString()
            val chapters = if (!pathId.isNullOrBlank()) {
                repository.getStudyPathWithModules(pathId)?.modules?.flatMap { it.chapters }.orEmpty()
            } else {
                emptyList()
            }

            val attempts = if (!pathId.isNullOrBlank()) {
                repository.getMockTestAttemptsForPathFlow(pathId).first()
            } else {
                repository.getAllMockTestAttemptsFlow().first()
            }
            val weakTopics = MockTestAnalyticsEngine.buildTopicAccuracyTrends(attempts)
                .filter { it.overallAccuracyPercent < 70 }
                .map { it.topic }

            val tasks = StudyPlanScheduler.generateBackwardSchedule(
                planId = planId,
                examName = cleanName,
                pathId = pathId,
                targetExamDateMillis = targetDateMillis,
                dailyMinutesTarget = dailyMinutesTarget,
                chapters = chapters,
                weakTopics = weakTopics
            )

            val newPlan = ExamPlanEntity(
                id = planId,
                pathId = pathId,
                examName = cleanName,
                targetExamDateMillis = targetDateMillis,
                dailyMinutesTarget = dailyMinutesTarget.coerceIn(15, 480),
                reminderEnabled = reminderEnabled,
                reminderHour = reminderHour.coerceIn(0, 23),
                reminderMinute = reminderMinute.coerceIn(0, 59)
            )
            repository.saveExamPlanWithTasks(newPlan, tasks)

            _uiState.update {
                it.copy(
                    selectedPlanId = planId,
                    showCreateDialog = false,
                    statusMessage = "Scheduled ${tasks.size} study blocks backward from $cleanName."
                )
            }
            onPlansUpdated?.invoke(repository.getAllExamPlans())
        }
    }

    fun toggleTaskCompleted(task: StudyPlanTaskEntity) {
        viewModelScope.launch {
            val nextCompleted = !task.isCompleted
            repository.toggleStudyPlanTaskCompleted(task.id, nextCompleted)

            val plan = repository.getExamPlanById(task.planId) ?: return@launch
            val updatedTasks = repository.getTasksForPlanFlow(plan.id).first()
            val updatedPlan = StudyPlanScheduler.applyStreakToPlan(plan, updatedTasks)
            repository.updateExamPlan(updatedPlan)
        }
    }

    fun updateReminderSettings(
        plan: ExamPlanEntity,
        enabled: Boolean,
        hour: Int,
        minute: Int,
        onPlansUpdated: ((List<ExamPlanEntity>) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val updated = plan.copy(
                reminderEnabled = enabled,
                reminderHour = hour.coerceIn(0, 23),
                reminderMinute = minute.coerceIn(0, 59),
                updatedAt = System.currentTimeMillis()
            )
            repository.updateExamPlan(updated)
            _uiState.update {
                it.copy(
                    statusMessage = if (enabled) {
                        String.format("Daily reminder set for %02d:%02d", updated.reminderHour, updated.reminderMinute)
                    } else {
                        "Daily reminders turned off for ${plan.examName}."
                    }
                )
            }
            onPlansUpdated?.invoke(repository.getAllExamPlans())
        }
    }

    fun deletePlan(planId: String, onPlansUpdated: ((List<ExamPlanEntity>) -> Unit)? = null) {
        viewModelScope.launch {
            repository.deleteExamPlan(planId)
            _uiState.update { it.copy(statusMessage = "Removed study plan.") }
            onPlansUpdated?.invoke(repository.getAllExamPlans())
        }
    }
}
