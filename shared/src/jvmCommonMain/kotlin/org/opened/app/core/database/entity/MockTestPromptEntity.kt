package org.opened.app.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "mock_test_prompts",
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
        Index(value = ["testId", "batchNumber"], unique = true)
    ]
)
data class MockTestPromptEntity(
    @PrimaryKey
    val id: String,
    val testId: String,
    val batchNumber: Int,
    val totalBatches: Int,
    val systemInstruction: String = "",
    val promptText: String,
    val createdAt: Long = System.currentTimeMillis()
)
