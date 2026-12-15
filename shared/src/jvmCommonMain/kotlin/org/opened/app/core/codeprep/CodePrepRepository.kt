package org.opened.app.core.codeprep

import kotlinx.coroutines.flow.Flow
import org.opened.app.core.database.entity.CodePrepAttemptEntity
import org.opened.app.core.database.entity.CodePrepQuestionEntity
import org.opened.app.core.database.entity.CodePrepSetEntity
import org.opened.app.core.database.entity.CodePrepSetWithQuestions
import org.opened.app.core.database.entity.CodePrepValidationStatus

/**
 * Cross-platform persistence contract for Code Prep sessions, interactive playground drafts,
 * per-question validation feedback, and completion attempts.
 */
interface CodePrepRepository {
    fun getAllCodePrepSetsFlow(): Flow<List<CodePrepSetEntity>>
    fun getCodePrepQuestionCountsFlow(): Flow<Map<String, Int>>
    fun getCodePrepSetWithQuestionsFlow(setId: String): Flow<CodePrepSetWithQuestions?>
    suspend fun getCodePrepSetWithQuestions(setId: String): CodePrepSetWithQuestions?
    suspend fun getQuestionsForCodePrepPath(pathId: String): List<CodePrepQuestionEntity>

    suspend fun upsertCodePrepSetHeader(set: CodePrepSetEntity)
    suspend fun appendCodePrepQuestions(questions: List<CodePrepQuestionEntity>)
    suspend fun saveCodePrepSetWithQuestions(set: CodePrepSetEntity, questions: List<CodePrepQuestionEntity>)
    suspend fun updateCodePrepSet(set: CodePrepSetEntity)
    suspend fun replaceCodePrepQuestion(question: CodePrepQuestionEntity)

    suspend fun saveCodePrepDraft(questionId: String, userCode: String)
    suspend fun saveCodePrepValidationResult(
        questionId: String,
        userCode: String,
        validationStatus: CodePrepValidationStatus,
        feedbackJson: String,
        attemptsCount: Int,
        solutionRevealed: Boolean
    )
    suspend fun markCodePrepSolutionRevealed(questionId: String)
    suspend fun resetCodePrepSetProgress(setId: String)
    suspend fun markStaleGeneratingCodePrepSetsPartial(activeSetIds: Set<String> = emptySet())
    suspend fun deleteCodePrepSet(setId: String)

    suspend fun recordCodePrepAttempt(attempt: CodePrepAttemptEntity)
    fun getAllCodePrepAttemptsFlow(): Flow<List<CodePrepAttemptEntity>>
}
