package org.opened.app.ui.workspace

import androidx.compose.runtime.Immutable
import org.opened.app.core.database.model.ChapterWithDetails
import org.opened.app.core.database.model.StudyPathWithModules

@Immutable
data class CourseWorkspaceUiState(
    val pathWithModules: StudyPathWithModules? = null,
    val activeChapterId: String? = null,
    val chapterDetails: ChapterWithDetails? = null,
    val streamingContent: String? = null,
    val isStreaming: Boolean = false,
    val isRefining: Boolean = false,
    val isAskingQuestion: Boolean = false,
    val showRefineSheet: Boolean = false,
    val refineSnippet: String = "",
    val activeProviderName: String = "AI",
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    // Socratic Q&A
    val showSocraticQaSheet: Boolean = false,
    // Mastery / Feynman
    val showMasterySheet: Boolean = false,
    // Revision History
    val showRevisionSheet: Boolean = false,
    // Course Expansion
    val isExpandingCourse: Boolean = false,
    // Interactive Laboratory
    val showLabSheet: Boolean = false
)
