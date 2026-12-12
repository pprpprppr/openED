package org.opened.app.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
enum class AiUsageFeature(val displayName: String) {
    SYLLABUS("Course Syllabus"),
    CHAPTER("Chapter Lesson"),
    REFINE_QA("Refine & Q&A"),
    MASTERY("Mastery Check"),
    MOCK_TEST_GEN("Mock Exam Generation"),
    QUESTION_REGEN("Question Regeneration"),
    PROMPT_ARCHITECT("Exam Prompt Builder"),
    STUDY_PLAN("Study Plan"),
    CODE_PREP("Code Prep"),
    DOCUMENT_INTEL("Document Analysis"),
    GENERAL("General AI");

    companion object {
        fun fromId(raw: String?): AiUsageFeature {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: GENERAL
        }
    }
}

@Serializable
@Entity(
    tableName = "ai_usage_logs",
    indices = [
        Index(value = ["timestamp"]),
        Index(value = ["providerId"]),
        Index(value = ["featureType"]),
        Index(value = ["testId"])
    ]
)
data class AiUsageLogEntity(
    @PrimaryKey
    val id: String,
    val providerId: String,
    val modelId: String,
    val featureType: String,
    val testId: String? = null,
    val pathId: String? = null,
    val inputTokens: Int,
    val outputTokens: Int,
    val estimatedCostUsd: Double,
    val latencyMs: Long = 0L,
    val isEstimatedTokens: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)
