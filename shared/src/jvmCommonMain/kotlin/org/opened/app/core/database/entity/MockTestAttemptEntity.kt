package org.opened.app.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class TopicAttemptStats(
    val topic: String,
    val correct: Int,
    val total: Int,
    val timeSpentSeconds: Int = 0,
    val guessCount: Int = 0
)

@Serializable
@Entity(
    tableName = "mock_test_attempts",
    foreignKeys = [
        ForeignKey(
            entity = MockTestEntity::class,
            parentColumns = ["id"],
            childColumns = ["testId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["testId"]),
        Index(value = ["pathId"]),
        Index(value = ["completedAt"])
    ]
)
data class MockTestAttemptEntity(
    @PrimaryKey
    val id: String,
    val testId: String,
    val pathId: String,
    val title: String,
    val examCategory: String,
    val scorePercentage: Int,
    val rawMarks: Float,
    val maxMarks: Float,
    val totalQuestions: Int,
    val totalCorrect: Int,
    val totalAnswered: Int,
    val timeSpentSeconds: Int,
    val guessCount: Int = 0,
    val topicBreakdownJson: String = "[]",
    val completedAt: Long = System.currentTimeMillis()
) {
    fun parsedTopicBreakdown(): List<TopicAttemptStats> {
        return try {
            attemptJson.decodeFromString<List<TopicAttemptStats>>(topicBreakdownJson)
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        private val attemptJson = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

        fun encodeTopicBreakdown(stats: List<TopicAttemptStats>): String =
            attemptJson.encodeToString(stats)
    }
}
