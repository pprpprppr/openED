package org.opened.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import org.opened.app.core.database.entity.CodePrepAttemptEntity
import org.opened.app.core.database.entity.CodePrepQuestionEntity
import org.opened.app.core.database.entity.CodePrepSessionStatus
import org.opened.app.core.database.entity.CodePrepSetEntity
import org.opened.app.core.database.entity.CodePrepSetWithQuestions
import org.opened.app.core.database.entity.CodePrepValidationStatus

data class CodePrepQuestionCountTuple(
    val setId: String,
    val questionCount: Int
)

@Dao
interface CodePrepDao {

    /**
     * Inserts a parent Code Prep set ignoring conflicts so existing child questions/attempts
     * are never wiped via ON DELETE CASCADE.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSetIgnore(set: CodePrepSetEntity): Long

    @Update
    suspend fun updateSet(set: CodePrepSetEntity)

    @Transaction
    suspend fun upsertSetHeaderSafe(set: CodePrepSetEntity) {
        val rowId = insertSetIgnore(set)
        if (rowId == -1L) {
            updateSet(set)
        }
    }

    @Transaction
    suspend fun upsertSetsSafe(sets: List<CodePrepSetEntity>) {
        sets.forEach { upsertSetHeaderSafe(it) }
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertQuestions(questions: List<CodePrepQuestionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertQuestion(question: CodePrepQuestionEntity)

    @Query("SELECT * FROM code_prep_sets ORDER BY createdAt DESC")
    fun getAllSetsFlow(): Flow<List<CodePrepSetEntity>>

    @Query("SELECT * FROM code_prep_sets ORDER BY createdAt DESC")
    suspend fun getAllSets(): List<CodePrepSetEntity>

    @Query("SELECT id FROM code_prep_sets")
    suspend fun getAllSetIds(): List<String>

    @Query("SELECT * FROM code_prep_questions")
    suspend fun getAllQuestions(): List<CodePrepQuestionEntity>

    @Query("SELECT setId, COUNT(*) AS questionCount FROM code_prep_questions GROUP BY setId")
    fun getQuestionCountsBySetFlow(): Flow<List<CodePrepQuestionCountTuple>>

    @Transaction
    @Query("SELECT * FROM code_prep_sets WHERE id = :setId LIMIT 1")
    fun getSetWithQuestionsFlow(setId: String): Flow<CodePrepSetWithQuestions?>

    @Transaction
    @Query("SELECT * FROM code_prep_sets WHERE id = :setId LIMIT 1")
    suspend fun getSetWithQuestions(setId: String): CodePrepSetWithQuestions?

    @Query(
        """
        SELECT q.* FROM code_prep_questions q
        INNER JOIN code_prep_sets s ON q.setId = s.id
        WHERE s.pathId = :pathId
        ORDER BY s.createdAt DESC, q.questionIndex ASC
        """
    )
    suspend fun getQuestionsForPath(pathId: String): List<CodePrepQuestionEntity>

    @Query("SELECT COUNT(*) FROM code_prep_questions WHERE setId = :setId")
    suspend fun countQuestionsForSet(setId: String): Int

    @Query("DELETE FROM code_prep_questions WHERE setId = :setId")
    suspend fun deleteQuestionsForSet(setId: String)

    @Query("UPDATE code_prep_questions SET userCode = :userCode, updatedAt = :updatedAt WHERE id = :questionId")
    suspend fun updateDraft(questionId: String, userCode: String, updatedAt: Long)

    @Query(
        """
        UPDATE code_prep_questions
        SET userCode = :userCode,
            validationStatus = :validationStatus,
            lastFeedbackJson = :feedbackJson,
            attemptsCount = :attemptsCount,
            solutionRevealed = MAX(solutionRevealed, :solutionRevealedInt),
            updatedAt = :updatedAt
        WHERE id = :questionId
        """
    )
    suspend fun updateValidationResult(
        questionId: String,
        userCode: String,
        validationStatus: CodePrepValidationStatus,
        feedbackJson: String,
        attemptsCount: Int,
        solutionRevealedInt: Int,
        updatedAt: Long
    )

    @Query("UPDATE code_prep_questions SET solutionRevealed = 1, updatedAt = :updatedAt WHERE id = :questionId")
    suspend fun markSolutionRevealed(questionId: String, updatedAt: Long)

    @Query(
        """
        UPDATE code_prep_questions
        SET userCode = '',
            validationStatus = :unansweredStatus,
            lastFeedbackJson = '',
            attemptsCount = 0,
            solutionRevealed = 0,
            updatedAt = :updatedAt
        WHERE setId = :setId
        """
    )
    suspend fun resetQuestionsProgress(
        setId: String,
        unansweredStatus: CodePrepValidationStatus,
        updatedAt: Long
    )

    @Query(
        """
        UPDATE code_prep_sets
        SET status = :notStartedStatus,
            passedCount = 0,
            scorePercentage = 0,
            timeSpentSeconds = 0,
            completedAt = 0,
            updatedAt = :updatedAt
        WHERE id = :setId
        """
    )
    suspend fun resetSetProgress(
        setId: String,
        notStartedStatus: CodePrepSessionStatus,
        updatedAt: Long
    )

    @Query("SELECT * FROM code_prep_sets WHERE status = :status")
    suspend fun getSetsByStatus(status: CodePrepSessionStatus): List<CodePrepSetEntity>

    @Query("DELETE FROM code_prep_sets WHERE id = :setId")
    suspend fun deleteSet(setId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttempt(attempt: CodePrepAttemptEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttempts(attempts: List<CodePrepAttemptEntity>)

    @Query("SELECT * FROM code_prep_attempts ORDER BY completedAt DESC")
    fun getAllAttemptsFlow(): Flow<List<CodePrepAttemptEntity>>

    @Query("SELECT * FROM code_prep_attempts ORDER BY completedAt DESC")
    suspend fun getAllAttempts(): List<CodePrepAttemptEntity>

    @Query("DELETE FROM code_prep_attempts")
    suspend fun clearAllAttempts()

    @Query("DELETE FROM code_prep_questions")
    suspend fun clearAllQuestions()

    @Query("DELETE FROM code_prep_sets")
    suspend fun clearAllSets()
}
