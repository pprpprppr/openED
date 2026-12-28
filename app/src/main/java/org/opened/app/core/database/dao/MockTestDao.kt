package org.opened.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import org.opened.app.core.database.entity.MockTestAttemptEntity
import org.opened.app.core.database.entity.MockTestEntity
import org.opened.app.core.database.entity.MockTestPromptEntity
import org.opened.app.core.database.entity.MockTestQuestionEntity
import org.opened.app.core.database.entity.MockTestStatus
import org.opened.app.core.database.model.MockTestWithQuestions

data class MockTestQuestionCountTuple(
    val testId: String,
    val questionCount: Int
)

@Dao
interface MockTestDao {

    /**
     * Inserts a new parent test row ignoring conflicts. Never uses OnConflictStrategy.REPLACE
     * so existing child questions are never wiped via ON DELETE CASCADE.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMockTest(test: MockTestEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertQuestions(questions: List<MockTestQuestionEntity>)

    @Update
    suspend fun updateMockTest(test: MockTestEntity)

    @Transaction
    suspend fun upsertMockTestHeaderSafe(test: MockTestEntity) {
        val rowId = insertMockTest(test)
        if (rowId == -1L) {
            updateMockTest(test)
        }
    }

    @Update
    suspend fun updateQuestion(question: MockTestQuestionEntity)

    @Query("SELECT testId, COUNT(*) AS questionCount FROM mock_test_questions GROUP BY testId")
    fun getQuestionCountsByTestFlow(): Flow<List<MockTestQuestionCountTuple>>

    @Query("DELETE FROM mock_test_questions WHERE testId = :testId")
    suspend fun deleteQuestionsForTest(testId: String)

    @Query("SELECT * FROM mock_tests WHERE pathId = :pathId ORDER BY createdAt DESC")
    fun getMockTestsForPathFlow(pathId: String): Flow<List<MockTestEntity>>

    @Query("SELECT * FROM mock_tests WHERE pathId = :pathId ORDER BY createdAt DESC")
    suspend fun getMockTestsForPath(pathId: String): List<MockTestEntity>

    @Query("SELECT COUNT(*) FROM mock_tests WHERE pathId = :pathId")
    suspend fun countMockTestsForPath(pathId: String): Int

    @Query("SELECT * FROM mock_tests ORDER BY createdAt DESC")
    fun getAllMockTestsFlow(): Flow<List<MockTestEntity>>

    @Query("SELECT * FROM mock_tests WHERE id = :id LIMIT 1")
    suspend fun getMockTestById(id: String): MockTestEntity?

    @Query("SELECT * FROM mock_tests WHERE status = :status")
    suspend fun getMockTestsByStatus(status: MockTestStatus): List<MockTestEntity>

    @Transaction
    @Query("SELECT * FROM mock_tests WHERE id = :id LIMIT 1")
    suspend fun getMockTestWithQuestions(id: String): MockTestWithQuestions?

    @Transaction
    @Query("SELECT * FROM mock_tests WHERE id = :id LIMIT 1")
    fun getMockTestWithQuestionsFlow(id: String): Flow<MockTestWithQuestions?>

    @Query("SELECT * FROM mock_test_questions WHERE testId = :testId ORDER BY questionIndex ASC")
    suspend fun getQuestionsForTest(testId: String): List<MockTestQuestionEntity>

    @Query("""
        SELECT q.* FROM mock_test_questions q
        INNER JOIN mock_tests t ON q.testId = t.id
        WHERE t.pathId = :pathId
        ORDER BY t.createdAt DESC, q.questionIndex ASC
    """)
    suspend fun getQuestionsForPath(pathId: String): List<MockTestQuestionEntity>

    @Query("UPDATE mock_test_questions SET userSelectedOption = :userSelectedOption WHERE id = :questionId")
    suspend fun updateQuestionAnswer(questionId: String, userSelectedOption: Int)

    @Query("UPDATE mock_test_questions SET userSelectedOption = :userSelectedOption, userSelectedAnswers = :userSelectedAnswers WHERE id = :questionId")
    suspend fun updateQuestionMultiAnswer(questionId: String, userSelectedOption: Int, userSelectedAnswers: List<String>)

    @Query("UPDATE mock_test_questions SET userSelectedOption = -1, userSelectedAnswers = '[]', isFlagged = 0, timeSpentSeconds = 0, isVisited = 0 WHERE testId = :testId")
    suspend fun resetQuestionsForTest(testId: String)

    @Query("UPDATE mock_test_questions SET isFlagged = :isFlagged WHERE id = :questionId")
    suspend fun updateQuestionFlag(questionId: String, isFlagged: Boolean)

    @Query("UPDATE mock_test_questions SET timeSpentSeconds = :timeSpentSeconds, isVisited = :isVisited WHERE id = :questionId")
    suspend fun updateQuestionTimingAndVisit(questionId: String, timeSpentSeconds: Int, isVisited: Boolean)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttempt(attempt: MockTestAttemptEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttempts(attempts: List<MockTestAttemptEntity>)

    @Query("SELECT * FROM mock_test_attempts ORDER BY completedAt DESC")
    fun getAllAttemptsFlow(): Flow<List<MockTestAttemptEntity>>

    @Query("SELECT * FROM mock_test_attempts WHERE pathId = :pathId ORDER BY completedAt DESC")
    fun getAttemptsForPathFlow(pathId: String): Flow<List<MockTestAttemptEntity>>

    @Query("SELECT * FROM mock_test_attempts WHERE testId = :testId ORDER BY completedAt DESC")
    fun getAttemptsForTestFlow(testId: String): Flow<List<MockTestAttemptEntity>>

    @Query("SELECT * FROM mock_test_attempts ORDER BY completedAt DESC")
    suspend fun getAllAttempts(): List<MockTestAttemptEntity>

    @Query("DELETE FROM mock_tests WHERE id = :id")
    suspend fun deleteMockTest(id: String)

    @Query("DELETE FROM mock_tests WHERE pathId = :pathId")
    suspend fun deleteMockTestsForPath(pathId: String)

    @Query("SELECT * FROM mock_tests ORDER BY createdAt DESC")
    suspend fun getAllMockTests(): List<MockTestEntity>

    @Query("SELECT id FROM mock_tests")
    suspend fun getAllMockTestIds(): List<String>

    @Query("SELECT * FROM mock_test_questions")
    suspend fun getAllMockTestQuestions(): List<MockTestQuestionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPrompt(prompt: MockTestPromptEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPrompts(prompts: List<MockTestPromptEntity>)

    @Query("SELECT * FROM mock_test_prompts WHERE testId = :testId ORDER BY batchNumber ASC")
    suspend fun getPromptsForTest(testId: String): List<MockTestPromptEntity>

    @Query("SELECT * FROM mock_test_prompts ORDER BY testId ASC, batchNumber ASC")
    suspend fun getAllMockTestPrompts(): List<MockTestPromptEntity>

    @Query("DELETE FROM mock_test_prompts WHERE testId = :testId")
    suspend fun deletePromptsForTest(testId: String)
}
