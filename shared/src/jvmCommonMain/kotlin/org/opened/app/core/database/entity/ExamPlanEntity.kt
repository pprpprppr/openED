package org.opened.app.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "exam_plans",
    indices = [
        Index(value = ["pathId"]),
        Index(value = ["targetExamDateMillis"])
    ]
)
data class ExamPlanEntity(
    @PrimaryKey
    val id: String,
    val pathId: String? = null,
    val examName: String,
    val targetExamDateMillis: Long,
    val dailyMinutesTarget: Int = 60,
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 20,
    val reminderMinute: Int = 0,
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val lastCompletedDateKey: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
