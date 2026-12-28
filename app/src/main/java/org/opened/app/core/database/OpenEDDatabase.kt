package org.opened.app.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import org.opened.app.core.database.dao.AdaptiveLearningDao
import org.opened.app.core.database.dao.AiUsageDao
import org.opened.app.core.database.dao.ChapterDao
import org.opened.app.core.database.dao.ChapterLinkDao
import org.opened.app.core.database.dao.ChapterQaDao
import org.opened.app.core.database.dao.ChapterRevisionDao
import org.opened.app.core.database.dao.CodePrepDao
import org.opened.app.core.database.dao.DocumentDao
import org.opened.app.core.database.dao.ExamPlanDao
import org.opened.app.core.database.dao.MasteryQuizDao
import org.opened.app.core.database.dao.MockTestDao
import org.opened.app.core.database.dao.ModuleDao
import org.opened.app.core.database.dao.StudyPathDao
import org.opened.app.core.database.dao.SyncTombstoneDao
import org.opened.app.core.database.entity.AiUsageLogEntity
import org.opened.app.core.database.entity.ChapterEntity
import org.opened.app.core.database.entity.ChapterLinkCrossRef
import org.opened.app.core.database.entity.ChapterQaEntity
import org.opened.app.core.database.entity.ChapterRevisionEntity
import org.opened.app.core.database.entity.CodePrepAttemptEntity
import org.opened.app.core.database.entity.CodePrepQuestionEntity
import org.opened.app.core.database.entity.CodePrepSetEntity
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

@Database(
    entities = [
        StudyPathEntity::class,
        ModuleEntity::class,
        ChapterEntity::class,
        ChapterRevisionEntity::class,
        ChapterLinkCrossRef::class,
        ChapterQaEntity::class,
        MasteryQuizEntity::class,
        LearningObjectiveEntity::class,
        MistakeRecordEntity::class,
        RemedialLessonEntity::class,
        DocumentEntity::class,
        DocumentChunkEntity::class,
        SyncTombstoneEntity::class,
        MockTestEntity::class,
        MockTestQuestionEntity::class,
        MockTestAttemptEntity::class,
        MockTestPromptEntity::class,
        AiUsageLogEntity::class,
        ExamPlanEntity::class,
        StudyPlanTaskEntity::class,
        CodePrepSetEntity::class,
        CodePrepQuestionEntity::class,
        CodePrepAttemptEntity::class
    ],
    version = 11,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class OpenEDDatabase : RoomDatabase() {
    abstract fun studyPathDao(): StudyPathDao
    abstract fun moduleDao(): ModuleDao
    abstract fun chapterDao(): ChapterDao
    abstract fun chapterRevisionDao(): ChapterRevisionDao
    abstract fun chapterLinkDao(): ChapterLinkDao
    abstract fun chapterQaDao(): ChapterQaDao
    abstract fun masteryQuizDao(): MasteryQuizDao
    abstract fun adaptiveLearningDao(): AdaptiveLearningDao
    abstract fun documentDao(): DocumentDao
    abstract fun syncTombstoneDao(): SyncTombstoneDao
    abstract fun mockTestDao(): MockTestDao
    abstract fun aiUsageDao(): AiUsageDao
    abstract fun examPlanDao(): ExamPlanDao
    abstract fun codePrepDao(): CodePrepDao

    companion object {
        const val DATABASE_NAME = "opened_database.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Add flashcards table
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `flashcards` (
                        `id` TEXT NOT NULL,
                        `chapterId` TEXT NOT NULL,
                        `pathId` TEXT NOT NULL,
                        `front` TEXT NOT NULL,
                        `back` TEXT NOT NULL,
                        `intervalDays` INTEGER NOT NULL DEFAULT 1,
                        `easeFactor` REAL NOT NULL DEFAULT 2.5,
                        `repetitions` INTEGER NOT NULL DEFAULT 0,
                        `nextReviewTimestamp` INTEGER NOT NULL DEFAULT 0,
                        `createdAt` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`chapterId`) REFERENCES `chapters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`pathId`) REFERENCES `study_paths`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )"""
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_flashcards_chapterId` ON `flashcards` (`chapterId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_flashcards_pathId` ON `flashcards` (`pathId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_flashcards_nextReviewTimestamp` ON `flashcards` (`nextReviewTimestamp`)")

                // Add mastery_quizzes table
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `mastery_quizzes` (
                        `id` TEXT NOT NULL,
                        `chapterId` TEXT NOT NULL,
                        `quizType` TEXT NOT NULL,
                        `sessionDataJson` TEXT NOT NULL,
                        `score` INTEGER NOT NULL DEFAULT 0,
                        `timestamp` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`chapterId`) REFERENCES `chapters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )"""
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mastery_quizzes_chapterId` ON `mastery_quizzes` (`chapterId`)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Upgrade flashcards table with FSRS columns
                db.execSQL("ALTER TABLE `flashcards` ADD COLUMN `stability` REAL NOT NULL DEFAULT 1.0")
                db.execSQL("ALTER TABLE `flashcards` ADD COLUMN `difficulty` REAL NOT NULL DEFAULT 5.0")
                db.execSQL("ALTER TABLE `flashcards` ADD COLUMN `state` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `flashcards` ADD COLUMN `elapsedDays` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `flashcards` ADD COLUMN `lastReviewTimestamp` INTEGER NOT NULL DEFAULT 0")

                // 2. Create learning_objectives table
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `learning_objectives` (
                        `id` TEXT NOT NULL,
                        `chapterId` TEXT NOT NULL,
                        `pathId` TEXT NOT NULL,
                        `objectiveText` TEXT NOT NULL,
                        `conceptKey` TEXT NOT NULL,
                        `masteryScore` INTEGER NOT NULL DEFAULT 0,
                        `status` TEXT NOT NULL DEFAULT 'NOT_STARTED',
                        `confidenceScore` REAL NOT NULL DEFAULT 0.0,
                        `studyDurationSeconds` INTEGER NOT NULL DEFAULT 0,
                        `reviewCount` INTEGER NOT NULL DEFAULT 0,
                        `lastEvaluatedAt` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`chapterId`) REFERENCES `chapters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`pathId`) REFERENCES `study_paths`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )"""
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_learning_objectives_chapterId` ON `learning_objectives` (`chapterId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_learning_objectives_pathId` ON `learning_objectives` (`pathId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_learning_objectives_conceptKey` ON `learning_objectives` (`conceptKey`)")

                // 3. Create mistake_records table
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `mistake_records` (
                        `id` TEXT NOT NULL,
                        `chapterId` TEXT NOT NULL,
                        `pathId` TEXT NOT NULL,
                        `conceptKey` TEXT NOT NULL,
                        `questionPrompt` TEXT NOT NULL,
                        `userSelectedAnswer` TEXT NOT NULL,
                        `correctAnswer` TEXT NOT NULL,
                        `explanation` TEXT NOT NULL,
                        `failureCount` INTEGER NOT NULL DEFAULT 1,
                        `timestamp` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`chapterId`) REFERENCES `chapters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`pathId`) REFERENCES `study_paths`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )"""
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mistake_records_chapterId` ON `mistake_records` (`chapterId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mistake_records_pathId` ON `mistake_records` (`pathId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mistake_records_conceptKey` ON `mistake_records` (`conceptKey`)")

                // 4. Create remedial_lessons table
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `remedial_lessons` (
                        `id` TEXT NOT NULL,
                        `chapterId` TEXT NOT NULL,
                        `pathId` TEXT NOT NULL,
                        `conceptKey` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `diagnosisReason` TEXT NOT NULL,
                        `targetedMarkdown` TEXT NOT NULL,
                        `isCompleted` INTEGER NOT NULL DEFAULT 0,
                        `createdAt` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`chapterId`) REFERENCES `chapters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`pathId`) REFERENCES `study_paths`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )"""
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_remedial_lessons_chapterId` ON `remedial_lessons` (`chapterId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_remedial_lessons_pathId` ON `remedial_lessons` (`pathId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_remedial_lessons_conceptKey` ON `remedial_lessons` (`conceptKey`)")

                // 5. Create documents table
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `documents` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `fileSizeBytes` INTEGER NOT NULL DEFAULT 0,
                        `pageCount` INTEGER NOT NULL DEFAULT 1,
                        `chunkCount` INTEGER NOT NULL DEFAULT 0,
                        `summary` TEXT NOT NULL DEFAULT '',
                        `createdAt` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`)
                    )"""
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_documents_title` ON `documents` (`title`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_documents_createdAt` ON `documents` (`createdAt`)")

                // 6. Create document_chunks table
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `document_chunks` (
                        `id` TEXT NOT NULL,
                        `documentId` TEXT NOT NULL,
                        `chunkIndex` INTEGER NOT NULL,
                        `pageNumber` INTEGER NOT NULL DEFAULT 1,
                        `sectionTitle` TEXT NOT NULL DEFAULT '',
                        `rawText` TEXT NOT NULL,
                        `tokenEstimate` INTEGER NOT NULL DEFAULT 0,
                        `keywords` TEXT NOT NULL DEFAULT '',
                        `createdAt` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )"""
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_document_chunks_documentId` ON `document_chunks` (`documentId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_document_chunks_documentId_chunkIndex` ON `document_chunks` (`documentId`, `chunkIndex`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_document_chunks_pageNumber` ON `document_chunks` (`pageNumber`)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Create sync_tombstones table for multi-device sync conflict resolution
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `sync_tombstones` (
                        `id` TEXT NOT NULL,
                        `entityType` TEXT NOT NULL,
                        `entityId` TEXT NOT NULL,
                        `deletedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )"""
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_sync_tombstones_entityType_entityId` ON `sync_tombstones` (`entityType`, `entityId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_tombstones_deletedAt` ON `sync_tombstones` (`deletedAt`)")

                // 2. Query indexing for Phase 10 performance
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_chapters_status` ON `chapters` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_chapters_updatedAt` ON `chapters` (`updatedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_study_paths_updatedAt` ON `study_paths` (`updatedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_flashcards_state` ON `flashcards` (`state`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_learning_objectives_status` ON `learning_objectives` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_remedial_lessons_isCompleted` ON `remedial_lessons` (`isCompleted`)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Create mock_tests table
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `mock_tests` (
                        `id` TEXT NOT NULL,
                        `pathId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `examCategory` TEXT NOT NULL,
                        `targetExamName` TEXT NOT NULL,
                        `totalQuestions` INTEGER NOT NULL,
                        `timeLimitMinutes` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `score` INTEGER NOT NULL DEFAULT 0,
                        `totalCorrect` INTEGER NOT NULL DEFAULT 0,
                        `totalAnswered` INTEGER NOT NULL DEFAULT 0,
                        `timeSpentSeconds` INTEGER NOT NULL DEFAULT 0,
                        `completedAt` INTEGER NOT NULL DEFAULT 0,
                        `createdAt` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`pathId`) REFERENCES `study_paths`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )"""
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mock_tests_pathId` ON `mock_tests` (`pathId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mock_tests_status` ON `mock_tests` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mock_tests_createdAt` ON `mock_tests` (`createdAt`)")

                // 2. Create mock_test_questions table
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `mock_test_questions` (
                        `id` TEXT NOT NULL,
                        `testId` TEXT NOT NULL,
                        `questionIndex` INTEGER NOT NULL,
                        `topic` TEXT NOT NULL,
                        `questionText` TEXT NOT NULL,
                        `optionsJson` TEXT NOT NULL,
                        `correctOptionIndex` INTEGER NOT NULL,
                        `explanation` TEXT NOT NULL,
                        `userSelectedOption` INTEGER NOT NULL DEFAULT -1,
                        `isFlagged` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`testId`) REFERENCES `mock_tests`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )"""
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mock_test_questions_testId` ON `mock_test_questions` (`testId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mock_test_questions_testId_questionIndex` ON `mock_test_questions` (`testId`, `questionIndex`)")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Add customPrompt column to study_paths
                db.execSQL("ALTER TABLE `study_paths` ADD COLUMN `customPrompt` TEXT NOT NULL DEFAULT ''")

                // 2. Add questionType, correctAnswers, and userSelectedAnswers to mock_test_questions
                db.execSQL("ALTER TABLE `mock_test_questions` ADD COLUMN `questionType` TEXT NOT NULL DEFAULT 'SINGLE_CHOICE'")
                db.execSQL("ALTER TABLE `mock_test_questions` ADD COLUMN `correctAnswers` TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE `mock_test_questions` ADD COLUMN `userSelectedAnswers` TEXT NOT NULL DEFAULT '[]'")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP INDEX IF EXISTS `index_flashcards_chapterId`")
                db.execSQL("DROP INDEX IF EXISTS `index_flashcards_pathId`")
                db.execSQL("DROP INDEX IF EXISTS `index_flashcards_nextReviewTimestamp`")
                db.execSQL("DROP INDEX IF EXISTS `index_flashcards_state`")
                db.execSQL("DROP TABLE IF EXISTS `flashcards`")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `mock_tests` ADD COLUMN `patternId` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `mock_tests` ADD COLUMN `examPatternJson` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `mock_tests` ADD COLUMN `rawMarks` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `mock_tests` ADD COLUMN `maxMarks` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `mock_tests` ADD COLUMN `passedCutoffs` INTEGER NOT NULL DEFAULT 1")

                db.execSQL("ALTER TABLE `mock_test_questions` ADD COLUMN `sectionName` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `mock_test_questions` ADD COLUMN `positiveMarks` REAL NOT NULL DEFAULT 1.0")
                db.execSQL("ALTER TABLE `mock_test_questions` ADD COLUMN `negativeMarks` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `mock_test_questions` ADD COLUMN `timeSpentSeconds` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `mock_test_questions` ADD COLUMN `isVisited` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `mock_test_questions` ADD COLUMN `regenerationCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `mock_test_questions` ADD COLUMN `reportReason` TEXT NOT NULL DEFAULT ''")

                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `ai_usage_logs` (
                        `id` TEXT NOT NULL,
                        `providerId` TEXT NOT NULL,
                        `modelId` TEXT NOT NULL,
                        `featureType` TEXT NOT NULL,
                        `testId` TEXT,
                        `pathId` TEXT,
                        `inputTokens` INTEGER NOT NULL,
                        `outputTokens` INTEGER NOT NULL,
                        `estimatedCostUsd` REAL NOT NULL,
                        `latencyMs` INTEGER NOT NULL,
                        `isEstimatedTokens` INTEGER NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )"""
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_usage_logs_timestamp` ON `ai_usage_logs` (`timestamp`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_usage_logs_providerId` ON `ai_usage_logs` (`providerId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_usage_logs_featureType` ON `ai_usage_logs` (`featureType`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_usage_logs_testId` ON `ai_usage_logs` (`testId`)")

                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `mock_test_attempts` (
                        `id` TEXT NOT NULL,
                        `testId` TEXT NOT NULL,
                        `pathId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `examCategory` TEXT NOT NULL,
                        `scorePercentage` INTEGER NOT NULL,
                        `rawMarks` REAL NOT NULL,
                        `maxMarks` REAL NOT NULL,
                        `totalQuestions` INTEGER NOT NULL,
                        `totalCorrect` INTEGER NOT NULL,
                        `totalAnswered` INTEGER NOT NULL,
                        `timeSpentSeconds` INTEGER NOT NULL,
                        `guessCount` INTEGER NOT NULL,
                        `topicBreakdownJson` TEXT NOT NULL,
                        `completedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`testId`) REFERENCES `mock_tests`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )"""
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mock_test_attempts_testId` ON `mock_test_attempts` (`testId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mock_test_attempts_pathId` ON `mock_test_attempts` (`pathId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mock_test_attempts_completedAt` ON `mock_test_attempts` (`completedAt`)")

                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `exam_plans` (
                        `id` TEXT NOT NULL,
                        `pathId` TEXT,
                        `examName` TEXT NOT NULL,
                        `targetExamDateMillis` INTEGER NOT NULL,
                        `dailyMinutesTarget` INTEGER NOT NULL,
                        `reminderEnabled` INTEGER NOT NULL,
                        `reminderHour` INTEGER NOT NULL,
                        `reminderMinute` INTEGER NOT NULL,
                        `currentStreakDays` INTEGER NOT NULL,
                        `longestStreakDays` INTEGER NOT NULL,
                        `lastCompletedDateKey` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )"""
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_exam_plans_pathId` ON `exam_plans` (`pathId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_exam_plans_targetExamDateMillis` ON `exam_plans` (`targetExamDateMillis`)")

                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `study_plan_tasks` (
                        `id` TEXT NOT NULL,
                        `planId` TEXT NOT NULL,
                        `scheduledDateKey` TEXT NOT NULL,
                        `scheduledDateMillis` INTEGER NOT NULL,
                        `taskType` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `targetId` TEXT,
                        `estimatedMinutes` INTEGER NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `completedAt` INTEGER NOT NULL,
                        `orderIndex` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`planId`) REFERENCES `exam_plans`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )"""
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_study_plan_tasks_planId` ON `study_plan_tasks` (`planId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_study_plan_tasks_planId_scheduledDateKey` ON `study_plan_tasks` (`planId`, `scheduledDateKey`)")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `study_paths` ADD COLUMN `domain` TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `code_prep_sets` (
                        `id` TEXT NOT NULL,
                        `pathId` TEXT,
                        `title` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `topicLabel` TEXT NOT NULL,
                        `language` TEXT NOT NULL,
                        `difficulty` TEXT NOT NULL,
                        `modeMix` TEXT NOT NULL,
                        `totalQuestions` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `passedCount` INTEGER NOT NULL,
                        `scorePercentage` INTEGER NOT NULL,
                        `timeSpentSeconds` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `completedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )"""
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_code_prep_sets_pathId` ON `code_prep_sets` (`pathId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_code_prep_sets_category` ON `code_prep_sets` (`category`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_code_prep_sets_createdAt` ON `code_prep_sets` (`createdAt`)")

                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `code_prep_questions` (
                        `id` TEXT NOT NULL,
                        `setId` TEXT NOT NULL,
                        `questionIndex` INTEGER NOT NULL,
                        `topic` TEXT NOT NULL,
                        `language` TEXT NOT NULL,
                        `challengeMode` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `promptMarkdown` TEXT NOT NULL,
                        `starterCode` TEXT NOT NULL,
                        `referenceSolution` TEXT NOT NULL,
                        `shortExplanation` TEXT NOT NULL,
                        `hintText` TEXT NOT NULL,
                        `validationSpecJson` TEXT NOT NULL,
                        `userCode` TEXT NOT NULL,
                        `validationStatus` TEXT NOT NULL,
                        `lastFeedbackJson` TEXT NOT NULL,
                        `attemptsCount` INTEGER NOT NULL,
                        `solutionRevealed` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`setId`) REFERENCES `code_prep_sets`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )"""
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_code_prep_questions_setId` ON `code_prep_questions` (`setId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_code_prep_questions_setId_questionIndex` ON `code_prep_questions` (`setId`, `questionIndex`)")

                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `code_prep_attempts` (
                        `id` TEXT NOT NULL,
                        `setId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `language` TEXT NOT NULL,
                        `totalQuestions` INTEGER NOT NULL,
                        `passedCount` INTEGER NOT NULL,
                        `scorePercentage` INTEGER NOT NULL,
                        `timeSpentSeconds` INTEGER NOT NULL,
                        `completedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`setId`) REFERENCES `code_prep_sets`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )"""
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_code_prep_attempts_setId` ON `code_prep_attempts` (`setId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_code_prep_attempts_completedAt` ON `code_prep_attempts` (`completedAt`)")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `mock_tests` ADD COLUMN `customPrompt` TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `mock_test_prompts` (
                        `id` TEXT NOT NULL,
                        `testId` TEXT NOT NULL,
                        `batchNumber` INTEGER NOT NULL,
                        `totalBatches` INTEGER NOT NULL,
                        `systemInstruction` TEXT NOT NULL,
                        `promptText` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`testId`) REFERENCES `mock_tests`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )"""
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mock_test_prompts_testId` ON `mock_test_prompts` (`testId`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_mock_test_prompts_testId_batchNumber` ON `mock_test_prompts` (`testId`, `batchNumber`)")
            }
        }

        val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10,
            MIGRATION_10_11
        )
    }
}

typealias OpenEdDatabase = OpenEDDatabase
