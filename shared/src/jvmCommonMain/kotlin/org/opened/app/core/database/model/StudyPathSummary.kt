package org.opened.app.core.database.model

import androidx.room.Embedded
import org.opened.app.core.database.entity.StudyPathEntity

/**
 * Lightweight study path projection carrying SQL-aggregated module/chapter counts
 * so course pickers, home grids, and anchor filters never load chapter markdown blobs.
 */
data class StudyPathSummary(
    @Embedded
    val studyPath: StudyPathEntity,
    val totalModules: Int = 0,
    val totalChapters: Int = 0,
    val completedChapters: Int = 0
) {
    val isExamPrepAnchor: Boolean
        get() = studyPath.isExamPrepAnchor(totalChapters)

    val calculatedProgress: Float
        get() = if (totalChapters > 0) completedChapters.toFloat() / totalChapters.toFloat() else 0f
}

fun StudyPathWithModules.toSummary(): StudyPathSummary = StudyPathSummary(
    studyPath = studyPath,
    totalModules = modules.size,
    totalChapters = totalChaptersCount,
    completedChapters = completedChaptersCount
)
