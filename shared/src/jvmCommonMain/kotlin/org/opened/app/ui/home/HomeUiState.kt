package org.opened.app.ui.home

import androidx.compose.runtime.Immutable
import org.opened.app.core.database.entity.ExamPlanEntity
import org.opened.app.core.database.entity.MistakeRecordEntity
import org.opened.app.core.database.entity.StudyPlanTaskEntity
import org.opened.app.core.database.model.SearchResultItem
import org.opened.app.core.database.model.StudyPathSummary
import org.opened.app.core.learning.Sm2ReviewCardState

@Immutable
data class HomeUiState(
    val studyPaths: List<StudyPathSummary> = emptyList(),
    val searchQuery: String = "",
    val searchResults: List<SearchResultItem> = emptyList(),
    val isSearching: Boolean = false,
    val isLoading: Boolean = false,
    val hasApiKey: Boolean = true,
    val activeProviderName: String = "AI",
    val activeExamPlan: ExamPlanEntity? = null,
    val examCountdownDays: Int = 0,
    val todayPlanTasks: List<StudyPlanTaskEntity> = emptyList(),
    val overduePlanTasksCount: Int = 0,
    val mistakeReviewCards: List<MistakeRecordEntity> = emptyList(),
    val dueMistakeCards: List<MistakeRecordEntity> = emptyList(),
    val sm2CardStates: Map<String, Sm2ReviewCardState> = emptyMap(),
    val errorMessage: String? = null
)
