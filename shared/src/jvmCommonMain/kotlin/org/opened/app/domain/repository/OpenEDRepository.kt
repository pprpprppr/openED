package org.opened.app.domain.repository

import kotlinx.coroutines.flow.Flow
import org.opened.app.core.database.entity.AiUsageLogEntity
import org.opened.app.core.database.entity.ChapterEntity
import org.opened.app.core.database.entity.ChapterQaEntity
import org.opened.app.core.database.entity.ChapterRevisionEntity
import org.opened.app.core.database.entity.DocumentChunkEntity
import org.opened.app.core.database.entity.DocumentEntity
import org.opened.app.core.database.entity.ExamPlanEntity
import org.opened.app.core.database.entity.LearningObjectiveEntity
import org.opened.app.core.database.entity.MasteryQuizEntity
import org.opened.app.core.database.entity.MistakeRecordEntity
import org.opened.app.core.database.entity.MockTestAttemptEntity
import org.opened.app.core.database.entity.MockTestEntity
import org.opened.app.core.database.entity.MockTestPromptEntity
import org.opened.app.core.database.entity.MockTestQuestionEntity
import org.opened.app.core.database.entity.ModuleEntity
import org.opened.app.core.database.entity.RemedialLessonEntity
import org.opened.app.core.database.entity.StudyPathEntity
import org.opened.app.core.database.entity.StudyPlanTaskEntity
import org.opened.app.core.database.entity.SyncTombstoneEntity
import org.opened.app.core.database.model.ChapterLinkNode
import org.opened.app.core.database.model.ChapterStatus
import org.opened.app.core.database.model.ChapterWithDetails
import org.opened.app.core.database.model.MockTestWithQuestions
import org.opened.app.core.database.model.SearchResultItem
import org.opened.app.core.database.model.StudyPathSummary
import org.opened.app.core.database.model.StudyPathWithModules
import org.opened.app.core.drive.BackupBundle

interface OpenEDRepository {
    fun getAllStudyPathsFlow(): Flow<List<StudyPathWithModules>>
    fun getVisibleStudyPathsFlow(): Flow<List<StudyPathWithModules>>
    fun getStudyPathSummariesFlow(): Flow<List<StudyPathSummary>>
    fun getVisibleCoursesFlow(): Flow<List<StudyPathSummary>>
    fun getStudyPathWithModulesFlow(pathId: String): Flow<StudyPathWithModules?>
    suspend fun getStudyPathWithModules(pathId: String): StudyPathWithModules?
    suspend fun saveStudyPath(path: StudyPathEntity)
    suspend fun saveStudyPathWithModules(
        path: StudyPathEntity,
        modulesWithChapters: List<Pair<ModuleEntity, List<ChapterEntity>>>
    )
    suspend fun appendModulesWithChapters(
        pathId: String,
        modulesWithChapters: List<Pair<ModuleEntity, List<ChapterEntity>>>
    )
    suspend fun resolveOrCreateExamPrepPath(courseName: String): String
    suspend fun promoteStudyPathWithModules(
        pathId: String,
        promotedUserLevel: String,
        learningGoalsJson: String,
        modulesWithChapters: List<Pair<ModuleEntity, List<ChapterEntity>>>,
        promotedDomain: String? = null
    )
    suspend fun deleteStudyPath(pathId: String)

    fun getChapterWithDetailsFlow(chapterId: String): Flow<ChapterWithDetails?>
    suspend fun getChapterWithDetails(chapterId: String): ChapterWithDetails?
    suspend fun getChapter(chapterId: String): ChapterEntity?
    suspend fun updateChapterContent(chapterId: String, content: String, status: ChapterStatus = ChapterStatus.COMPLETED)
    suspend fun updateChapterStatus(chapterId: String, status: ChapterStatus)

    suspend fun addChapterRevision(chapterId: String, previousMarkdown: String, changeReason: String): ChapterRevisionEntity
    suspend fun addChapterQa(chapterId: String, userQuestion: String, aiAnswer: String): ChapterQaEntity
    suspend fun markQaAsMerged(qaId: String, isMerged: Boolean = true)

    suspend fun syncChapterLinks(chapterId: String, content: String)
    suspend fun findChapterByTitle(title: String): ChapterEntity?
    suspend fun createTangentChapter(sourceChapterId: String, tangentTitle: String): ChapterEntity

    suspend fun recalculatePathProgress(pathId: String)
    suspend fun search(query: String): List<SearchResultItem>

    // --- Mastery / Feynman ---
    fun getMasteryQuizzesFlow(chapterId: String): Flow<List<MasteryQuizEntity>>
    suspend fun saveMasteryQuiz(quiz: MasteryQuizEntity)
    suspend fun getAllQuizzes(): List<MasteryQuizEntity>

    // --- Adaptive Learning (Phase 4) ---
    fun getObjectivesForChapterFlow(chapterId: String): Flow<List<LearningObjectiveEntity>>
    suspend fun saveObjectives(objectives: List<LearningObjectiveEntity>)
    suspend fun updateObjective(objective: LearningObjectiveEntity)
    fun getWeakObjectivesFlow(): Flow<List<LearningObjectiveEntity>>
    suspend fun recordMistake(mistake: MistakeRecordEntity)
    suspend fun getMistakesForChapter(chapterId: String): List<MistakeRecordEntity>
    fun getMistakesForPathFlow(pathId: String): Flow<List<MistakeRecordEntity>>
    suspend fun saveRemedialLesson(lesson: RemedialLessonEntity)
    fun getRemedialLessonsForChapterFlow(chapterId: String): Flow<List<RemedialLessonEntity>>
    fun getPendingRemedialLessonsFlow(): Flow<List<RemedialLessonEntity>>
    suspend fun markRemedialLessonCompleted(lessonId: String)

    // --- Document Intelligence (Phase 6) ---
    fun getAllDocumentsFlow(): Flow<List<DocumentEntity>>
    suspend fun getDocumentById(id: String): DocumentEntity?
    suspend fun saveDocumentWithChunks(doc: DocumentEntity, chunks: List<DocumentChunkEntity>)
    suspend fun getChunksForDocument(documentId: String): List<DocumentChunkEntity>
    suspend fun getChunksForDocuments(documentIds: List<String>): List<DocumentChunkEntity>
    suspend fun searchDocumentChunks(query: String, limit: Int = 20): List<DocumentChunkEntity>
    suspend fun deleteDocument(documentId: String)

    // --- Multi-Device Sync & Tombstones (Phase 9) ---
    suspend fun getAllTombstones(): List<SyncTombstoneEntity>
    suspend fun recordTombstone(entityType: String, entityId: String)

    // --- Knowledge Graph ---
    suspend fun getAllChapterLinkNodes(): List<ChapterLinkNode>

    // --- Exam Prep & Mock Tests ---
    fun getAllMockTestsFlow(): Flow<List<MockTestEntity>>
    fun getMockTestsForPathFlow(pathId: String): Flow<List<MockTestEntity>>
    suspend fun getMockTestById(id: String): MockTestEntity?
    suspend fun getQuestionsForTest(testId: String): List<MockTestQuestionEntity>
    suspend fun getQuestionsForPath(pathId: String): List<MockTestQuestionEntity>
    suspend fun getMockTestWithQuestions(id: String): MockTestWithQuestions?
    fun getMockTestWithQuestionsFlow(id: String): Flow<MockTestWithQuestions?>
    fun getMockTestQuestionCountsFlow(): Flow<Map<String, Int>>
    suspend fun upsertMockTestHeader(test: MockTestEntity)
    suspend fun markStaleGeneratingMockTestsPartial(activeTestIds: Set<String> = emptySet())
    suspend fun appendMockTestQuestions(questions: List<MockTestQuestionEntity>)
    suspend fun deleteQuestionsForTest(testId: String)
    suspend fun saveMockTestWithQuestions(test: MockTestEntity, questions: List<MockTestQuestionEntity>)
    suspend fun updateMockTest(test: MockTestEntity)
    suspend fun answerMockTestQuestion(
        questionId: String,
        selectedOptionIndex: Int,
        userSelectedAnswers: List<String> = emptyList()
    )
    suspend fun resetMockTestQuestions(testId: String)
    suspend fun toggleQuestionFlag(questionId: String, isFlagged: Boolean)
    suspend fun updateQuestionTimingAndVisit(questionId: String, timeSpentSeconds: Int, isVisited: Boolean = true)
    suspend fun replaceMockTestQuestion(question: MockTestQuestionEntity)
    suspend fun saveMockTestPrompt(prompt: MockTestPromptEntity)
    suspend fun getPromptsForTest(testId: String): List<MockTestPromptEntity>
    suspend fun deletePromptsForTest(testId: String)
    suspend fun deleteMockTest(id: String)

    // --- Mock Test Attempts & Analytics ---
    suspend fun recordMockTestAttempt(attempt: MockTestAttemptEntity)
    fun getAllMockTestAttemptsFlow(): Flow<List<MockTestAttemptEntity>>
    fun getMockTestAttemptsForPathFlow(pathId: String): Flow<List<MockTestAttemptEntity>>
    fun getMockTestAttemptsForTestFlow(testId: String): Flow<List<MockTestAttemptEntity>>

    // --- AI Token & Cost Tracker ---
    suspend fun recordAiUsageLog(log: AiUsageLogEntity)
    fun getAllAiUsageLogsFlow(): Flow<List<AiUsageLogEntity>>
    fun getAiUsageLogsForTestFlow(testId: String): Flow<List<AiUsageLogEntity>>
    suspend fun clearAiUsageLogs()

    // --- Exam Countdown & Daily Plans ---
    fun getAllExamPlansFlow(): Flow<List<ExamPlanEntity>>
    suspend fun getAllExamPlans(): List<ExamPlanEntity>
    suspend fun getExamPlanById(id: String): ExamPlanEntity?
    suspend fun saveExamPlanWithTasks(plan: ExamPlanEntity, tasks: List<StudyPlanTaskEntity>)
    suspend fun updateExamPlan(plan: ExamPlanEntity)
    suspend fun deleteExamPlan(planId: String)
    fun getTasksForPlanFlow(planId: String): Flow<List<StudyPlanTaskEntity>>
    fun getAllStudyPlanTasksFlow(): Flow<List<StudyPlanTaskEntity>>
    suspend fun toggleStudyPlanTaskCompleted(taskId: String, isCompleted: Boolean)

    // --- Backup/Restore ---
    suspend fun exportDatabase(): BackupBundle
    suspend fun importDatabase(bundle: BackupBundle, overwrite: Boolean)
}
