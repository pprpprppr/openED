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

/**
 * Finds an existing path matching [input] by title OR topic (trimmed, case-insensitive).
 * Always prioritizes non-anchor enrolled courses before falling back to an existing EXAM_PREP anchor.
 */
fun findMatchingPath(
    input: String,
    paths: List<StudyPathSummary>
): StudyPathSummary? {
    val trimmed = input.trim()
    if (trimmed.isBlank()) return null

    fun matches(summary: StudyPathSummary): Boolean =
        summary.studyPath.title.equals(trimmed, ignoreCase = true) ||
            summary.studyPath.topic.equals(trimmed, ignoreCase = true)

    return paths.firstOrNull { !it.isExamPrepAnchor && matches(it) }
        ?: paths.firstOrNull { it.isExamPrepAnchor && matches(it) }
}

/**
 * Resolves a valid course userLevel when promoting or expanding a path, never hardcoding
 * "INTERMEDIATE" and always replacing "EXAM_PREP" with a valid curriculum level.
 */
fun resolvePromotedCourseLevel(
    currentLevel: String,
    suggestedLevel: String = ""
): String {
    val currentUpper = currentLevel.trim().uppercase()
    if (currentUpper in org.opened.app.core.database.entity.StudyPathEntity.VALID_COURSE_LEVELS) {
        return currentUpper
    }
    val suggestedUpper = suggestedLevel.trim().uppercase()
    if (suggestedUpper in org.opened.app.core.database.entity.StudyPathEntity.VALID_COURSE_LEVELS) {
        return suggestedUpper
    }
    return org.opened.app.core.database.entity.StudyPathEntity.DEFAULT_USER_LEVEL
}

