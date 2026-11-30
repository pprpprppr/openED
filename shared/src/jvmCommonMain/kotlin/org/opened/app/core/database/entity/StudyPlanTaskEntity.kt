package org.opened.app.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
enum class PlanTaskType(val label: String) {
    CHAPTER("Study Chapter"),
    REVISION("Revision Session"),
    MOCK_TEST("Mock Exam");

    companion object {
        fun fromRaw(raw: String?): PlanTaskType {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CHAPTER
        }
    }
}

@Serializable
@Entity(
    tableName = "study_plan_tasks",
    foreignKeys = [
        ForeignKey(
            entity = ExamPlanEntity::class,
            parentColumns = ["id"],
            childColumns = ["planId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["planId"]),
        Index(value = ["planId", "scheduledDateKey"])
    ]
)
data class StudyPlanTaskEntity(
    @PrimaryKey
    val id: String,
    val planId: String,
    val scheduledDateKey: String,
    val scheduledDateMillis: Long,
    val taskType: String,
    val title: String,
    val description: String = "",
    val targetId: String? = null,
    val estimatedMinutes: Int = 30,
    val isCompleted: Boolean = false,
    val completedAt: Long = 0L,
    val orderIndex: Int = 0
) {
    val resolvedType: PlanTaskType
        get() = PlanTaskType.fromRaw(taskType)
}
