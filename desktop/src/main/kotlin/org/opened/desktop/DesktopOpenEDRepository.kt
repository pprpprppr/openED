package org.opened.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.opened.app.core.ai.AcademicDomainClassifier
import org.opened.app.core.database.entity.AiUsageLogEntity
import org.opened.app.core.database.entity.ChapterEntity
import org.opened.app.core.database.entity.ChapterLinkCrossRef
import org.opened.app.core.database.entity.ChapterQaEntity
import org.opened.app.core.database.entity.ChapterRevisionEntity
import org.opened.app.core.database.entity.CodePrepAttemptEntity
import org.opened.app.core.database.entity.CodePrepCategory
import org.opened.app.core.database.entity.CodePrepChallengeMode
import org.opened.app.core.database.entity.CodePrepModeMix
import org.opened.app.core.database.entity.CodePrepQuestionEntity
import org.opened.app.core.database.entity.CodePrepSessionStatus
import org.opened.app.core.database.entity.CodePrepSetEntity
import org.opened.app.core.database.entity.CodePrepSetWithQuestions
import org.opened.app.core.database.entity.CodePrepValidationStatus
import org.opened.app.core.database.entity.DocumentChunkEntity
import org.opened.app.core.database.entity.DocumentEntity
import org.opened.app.core.database.entity.ExamCategory
import org.opened.app.core.database.entity.ExamPlanEntity
import org.opened.app.core.database.entity.LearningObjectiveEntity
import org.opened.app.core.database.entity.MasteryQuizEntity
import org.opened.app.core.database.entity.MistakeRecordEntity
import org.opened.app.core.database.entity.MockTestAttemptEntity
import org.opened.app.core.database.entity.MockTestEntity
import org.opened.app.core.database.entity.MockTestPromptEntity
import org.opened.app.core.database.entity.MockTestQuestionEntity
import org.opened.app.core.database.entity.MockTestStatus
import org.opened.app.core.database.entity.ModuleEntity
import org.opened.app.core.database.entity.QuestionType
import org.opened.app.core.database.entity.RemedialLessonEntity
import org.opened.app.core.database.entity.StudyPathEntity
import org.opened.app.core.database.entity.StudyPlanTaskEntity
import org.opened.app.core.database.entity.SyncTombstoneEntity
import org.opened.app.core.database.model.ChapterLinkNode
import org.opened.app.core.database.model.ChapterStatus
import org.opened.app.core.database.model.ChapterWithDetails
import org.opened.app.core.database.model.MockTestWithQuestions
import org.opened.app.core.database.model.ModuleWithChapters
import org.opened.app.core.database.model.SearchResultItem
import org.opened.app.core.database.model.SearchResultType
import org.opened.app.core.database.model.StudyPathSummary
import org.opened.app.core.database.model.StudyPathWithModules
import org.opened.app.core.database.model.findMatchingPath
import org.opened.app.core.codeprep.CodePrepRepository
import org.opened.app.core.drive.BackupBundle
import org.opened.app.domain.repository.OpenEDRepository
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet
import java.util.UUID

/**
 * Pure JVM SQLite-JDBC implementation of OpenEDRepository matching the Android Room v7 schema,
 * ensuring full database & backup interoperability across Android, Linux, and Windows.
 */
class DesktopOpenEDRepository(
    dbPath: String = DesktopPaths.databaseFile.absolutePath
) : OpenEDRepository, CodePrepRepository {

    companion object {
        const val DESKTOP_SCHEMA_VERSION = 10
    }

    private val jdbcUrl = "jdbc:sqlite:$dbPath"
    private val dbLock = Any()
    private val changes = MutableStateFlow(0L)

    init {
        initializeSchema()
    }

    private fun <T> withConnection(transactional: Boolean = false, block: (Connection) -> T): T {
        synchronized(dbLock) {
            DriverManager.getConnection(jdbcUrl).use { conn ->
                conn.createStatement().use { st ->
                    st.execute("PRAGMA foreign_keys = ON;")
                    st.execute("PRAGMA journal_mode = WAL;")
                    st.execute("PRAGMA busy_timeout = 5000;")
                }
                if (!transactional) {
                    return block(conn)
                }
                conn.autoCommit = false
                try {
                    val result = block(conn)
                    conn.commit()
                    return result
                } catch (e: Throwable) {
                    runCatching { conn.rollback() }
                    throw e
                }
            }
        }
    }

    private fun notifyChanged() {
        changes.update { it + 1L }
    }

    private fun <T> reactiveFlow(loader: () -> T): Flow<T> = flow {
        changes.collect {
            emit(loader())
        }
    }.flowOn(Dispatchers.IO)

    private fun initializeSchema() {
        withConnection(transactional = true) { conn ->
            conn.createStatement().use { st ->
                st.executeUpdate(
                    """CREATE TABLE IF NOT EXISTS `schema_version` (`id` INTEGER NOT NULL PRIMARY KEY CHECK (`id` = 1), `version` INTEGER NOT NULL)"""
                )
            }

            val recordedVersion = readSchemaVersion(conn)
            if (recordedVersion == null) {
                val hasExistingStudyPaths = tableExists(conn, "study_paths")
                ensureCurrentTablesAndColumns(conn)
                if (!hasExistingStudyPaths) {
                    setSchemaVersion(conn, DESKTOP_SCHEMA_VERSION)
                } else {
                    setSchemaVersion(conn, 6)
                    migrateSchema(conn, fromVersion = 6, toVersion = DESKTOP_SCHEMA_VERSION)
                }
            } else if (recordedVersion < DESKTOP_SCHEMA_VERSION) {
                ensureCurrentTablesAndColumns(conn)
                migrateSchema(conn, fromVersion = recordedVersion, toVersion = DESKTOP_SCHEMA_VERSION)
            }
        }
    }

    private fun readSchemaVersion(conn: Connection): Int? {
        return conn.prepareStatement("SELECT `version` FROM `schema_version` WHERE `id` = 1").use { ps ->
            ps.executeQuery().use { rs -> if (rs.next()) rs.getInt("version") else null }
        }
    }

    private fun setSchemaVersion(conn: Connection, version: Int) {
        conn.prepareStatement(
            """INSERT INTO `schema_version` (`id`, `version`) VALUES (1, ?)
               ON CONFLICT(`id`) DO UPDATE SET `version` = excluded.`version`"""
        ).use { ps ->
            ps.setInt(1, version)
            ps.executeUpdate()
        }
        conn.createStatement().use { st ->
            st.execute("PRAGMA user_version = $version")
        }
    }

    private fun tableExists(conn: Connection, tableName: String): Boolean {
        return conn.prepareStatement("SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?").use { ps ->
            ps.setString(1, tableName)
            ps.executeQuery().use { rs -> rs.next() }
        }
    }

    private fun migrateSchema(conn: Connection, fromVersion: Int, toVersion: Int) {
        var current = fromVersion
        while (current < toVersion) {
            when (current) {
                6 -> {
                    conn.createStatement().use { st ->
                        st.executeUpdate("DROP INDEX IF EXISTS `index_flashcards_chapterId`")
                        st.executeUpdate("DROP INDEX IF EXISTS `index_flashcards_pathId`")
                        st.executeUpdate("DROP INDEX IF EXISTS `index_flashcards_nextReviewTimestamp`")
                        st.executeUpdate("DROP INDEX IF EXISTS `index_flashcards_state`")
                        st.executeUpdate("DROP TABLE IF EXISTS `flashcards`")
                    }
                    current = 7
                    setSchemaVersion(conn, current)
                }
                7 -> {
                    current = 8
                    setSchemaVersion(conn, current)
                }
                8 -> {
                    ensureCurrentTablesAndColumns(conn)
                    current = 9
                    setSchemaVersion(conn, current)
                }
                9 -> {
                    ensureCurrentTablesAndColumns(conn)
                    current = 10
                    setSchemaVersion(conn, current)
                }
                else -> {
                    current = toVersion
                    setSchemaVersion(conn, current)
                }
            }
        }
    }

    private fun ensureCurrentTablesAndColumns(conn: Connection) {
        conn.createStatement().use { st ->
            st.executeUpdate("""CREATE TABLE IF NOT EXISTS `study_paths` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `topic` TEXT NOT NULL, `userLevel` TEXT NOT NULL, `learningGoalsJson` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `progress` REAL NOT NULL, `customPrompt` TEXT NOT NULL DEFAULT '', `domain` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`id`))""")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_study_paths_topic` ON `study_paths` (`topic`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_study_paths_createdAt` ON `study_paths` (`createdAt`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_study_paths_updatedAt` ON `study_paths` (`updatedAt`)")

            st.executeUpdate("""CREATE TABLE IF NOT EXISTS `modules` (`id` TEXT NOT NULL, `pathId` TEXT NOT NULL, `title` TEXT NOT NULL, `orderIndex` INTEGER NOT NULL, `summary` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`pathId`) REFERENCES `study_paths`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)""")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_modules_pathId` ON `modules` (`pathId`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_modules_pathId_orderIndex` ON `modules` (`pathId`, `orderIndex`)")

            st.executeUpdate("""CREATE TABLE IF NOT EXISTS `chapters` (`id` TEXT NOT NULL, `moduleId` TEXT NOT NULL, `pathId` TEXT NOT NULL, `title` TEXT NOT NULL, `orderIndex` INTEGER NOT NULL, `markdownContent` TEXT NOT NULL, `summary` TEXT NOT NULL, `status` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`moduleId`) REFERENCES `modules`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`pathId`) REFERENCES `study_paths`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)""")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_chapters_moduleId` ON `chapters` (`moduleId`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_chapters_pathId` ON `chapters` (`pathId`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_chapters_moduleId_orderIndex` ON `chapters` (`moduleId`, `orderIndex`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_chapters_title` ON `chapters` (`title`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_chapters_status` ON `chapters` (`status`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_chapters_updatedAt` ON `chapters` (`updatedAt`)")

            st.executeUpdate("""CREATE TABLE IF NOT EXISTS `chapter_revisions` (`id` TEXT NOT NULL, `chapterId` TEXT NOT NULL, `previousMarkdown` TEXT NOT NULL, `changeReason` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`chapterId`) REFERENCES `chapters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)""")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_chapter_revisions_chapterId` ON `chapter_revisions` (`chapterId`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_chapter_revisions_chapterId_timestamp` ON `chapter_revisions` (`chapterId`, `timestamp`)")

            st.executeUpdate("""CREATE TABLE IF NOT EXISTS `chapter_links` (`sourceChapterId` TEXT NOT NULL, `targetChapterId` TEXT NOT NULL, `anchorText` TEXT NOT NULL, PRIMARY KEY(`sourceChapterId`, `targetChapterId`), FOREIGN KEY(`sourceChapterId`) REFERENCES `chapters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`targetChapterId`) REFERENCES `chapters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)""")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_chapter_links_sourceChapterId` ON `chapter_links` (`sourceChapterId`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_chapter_links_targetChapterId` ON `chapter_links` (`targetChapterId`)")

            st.executeUpdate("""CREATE TABLE IF NOT EXISTS `chapter_qas` (`id` TEXT NOT NULL, `chapterId` TEXT NOT NULL, `userQuestion` TEXT NOT NULL, `aiAnswer` TEXT NOT NULL, `isMergedIntoContent` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`chapterId`) REFERENCES `chapters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)""")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_chapter_qas_chapterId` ON `chapter_qas` (`chapterId`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_chapter_qas_chapterId_timestamp` ON `chapter_qas` (`chapterId`, `timestamp`)")

            st.executeUpdate("""CREATE TABLE IF NOT EXISTS `mastery_quizzes` (`id` TEXT NOT NULL, `chapterId` TEXT NOT NULL, `quizType` TEXT NOT NULL, `sessionDataJson` TEXT NOT NULL, `score` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`chapterId`) REFERENCES `chapters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)""")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_mastery_quizzes_chapterId` ON `mastery_quizzes` (`chapterId`)")

            st.executeUpdate("""CREATE TABLE IF NOT EXISTS `learning_objectives` (`id` TEXT NOT NULL, `chapterId` TEXT NOT NULL, `pathId` TEXT NOT NULL, `objectiveText` TEXT NOT NULL, `conceptKey` TEXT NOT NULL, `masteryScore` INTEGER NOT NULL, `status` TEXT NOT NULL, `confidenceScore` REAL NOT NULL, `studyDurationSeconds` INTEGER NOT NULL, `reviewCount` INTEGER NOT NULL, `lastEvaluatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`chapterId`) REFERENCES `chapters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`pathId`) REFERENCES `study_paths`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)""")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_learning_objectives_chapterId` ON `learning_objectives` (`chapterId`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_learning_objectives_pathId` ON `learning_objectives` (`pathId`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_learning_objectives_conceptKey` ON `learning_objectives` (`conceptKey`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_learning_objectives_status` ON `learning_objectives` (`status`)")

            st.executeUpdate("""CREATE TABLE IF NOT EXISTS `mistake_records` (`id` TEXT NOT NULL, `chapterId` TEXT NOT NULL, `pathId` TEXT NOT NULL, `conceptKey` TEXT NOT NULL, `questionPrompt` TEXT NOT NULL, `userSelectedAnswer` TEXT NOT NULL, `correctAnswer` TEXT NOT NULL, `explanation` TEXT NOT NULL, `failureCount` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`chapterId`) REFERENCES `chapters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`pathId`) REFERENCES `study_paths`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)""")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_mistake_records_chapterId` ON `mistake_records` (`chapterId`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_mistake_records_pathId` ON `mistake_records` (`pathId`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_mistake_records_conceptKey` ON `mistake_records` (`conceptKey`)")

            st.executeUpdate("""CREATE TABLE IF NOT EXISTS `remedial_lessons` (`id` TEXT NOT NULL, `chapterId` TEXT NOT NULL, `pathId` TEXT NOT NULL, `conceptKey` TEXT NOT NULL, `title` TEXT NOT NULL, `diagnosisReason` TEXT NOT NULL, `targetedMarkdown` TEXT NOT NULL, `isCompleted` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`chapterId`) REFERENCES `chapters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`pathId`) REFERENCES `study_paths`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)""")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_remedial_lessons_chapterId` ON `remedial_lessons` (`chapterId`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_remedial_lessons_pathId` ON `remedial_lessons` (`pathId`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_remedial_lessons_conceptKey` ON `remedial_lessons` (`conceptKey`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_remedial_lessons_isCompleted` ON `remedial_lessons` (`isCompleted`)")

            st.executeUpdate("""CREATE TABLE IF NOT EXISTS `documents` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `fileName` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `fileSizeBytes` INTEGER NOT NULL, `pageCount` INTEGER NOT NULL, `chunkCount` INTEGER NOT NULL, `summary` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))""")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_documents_title` ON `documents` (`title`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_documents_createdAt` ON `documents` (`createdAt`)")

            st.executeUpdate("""CREATE TABLE IF NOT EXISTS `document_chunks` (`id` TEXT NOT NULL, `documentId` TEXT NOT NULL, `chunkIndex` INTEGER NOT NULL, `pageNumber` INTEGER NOT NULL, `sectionTitle` TEXT NOT NULL, `rawText` TEXT NOT NULL, `tokenEstimate` INTEGER NOT NULL, `keywords` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)""")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_document_chunks_documentId` ON `document_chunks` (`documentId`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_document_chunks_documentId_chunkIndex` ON `document_chunks` (`documentId`, `chunkIndex`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_document_chunks_pageNumber` ON `document_chunks` (`pageNumber`)")

            st.executeUpdate("""CREATE TABLE IF NOT EXISTS `sync_tombstones` (`id` TEXT NOT NULL, `entityType` TEXT NOT NULL, `entityId` TEXT NOT NULL, `deletedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))""")
            st.executeUpdate("CREATE UNIQUE INDEX IF NOT EXISTS `index_sync_tombstones_entityType_entityId` ON `sync_tombstones` (`entityType`, `entityId`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_sync_tombstones_deletedAt` ON `sync_tombstones` (`deletedAt`)")

            st.executeUpdate("""CREATE TABLE IF NOT EXISTS `mock_tests` (`id` TEXT NOT NULL, `pathId` TEXT NOT NULL, `title` TEXT NOT NULL, `examCategory` TEXT NOT NULL, `targetExamName` TEXT NOT NULL, `totalQuestions` INTEGER NOT NULL, `timeLimitMinutes` INTEGER NOT NULL, `status` TEXT NOT NULL, `score` INTEGER NOT NULL, `totalCorrect` INTEGER NOT NULL, `totalAnswered` INTEGER NOT NULL, `timeSpentSeconds` INTEGER NOT NULL, `completedAt` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`pathId`) REFERENCES `study_paths`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)""")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_mock_tests_pathId` ON `mock_tests` (`pathId`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_mock_tests_status` ON `mock_tests` (`status`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_mock_tests_createdAt` ON `mock_tests` (`createdAt`)")

            st.executeUpdate("""CREATE TABLE IF NOT EXISTS `mock_test_questions` (`id` TEXT NOT NULL, `testId` TEXT NOT NULL, `questionIndex` INTEGER NOT NULL, `topic` TEXT NOT NULL, `questionText` TEXT NOT NULL, `optionsJson` TEXT NOT NULL, `correctOptionIndex` INTEGER NOT NULL, `explanation` TEXT NOT NULL, `userSelectedOption` INTEGER NOT NULL, `isFlagged` INTEGER NOT NULL, `questionType` TEXT NOT NULL DEFAULT 'SINGLE_CHOICE', `correctAnswers` TEXT NOT NULL DEFAULT '[]', `userSelectedAnswers` TEXT NOT NULL DEFAULT '[]', PRIMARY KEY(`id`), FOREIGN KEY(`testId`) REFERENCES `mock_tests`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)""")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_mock_test_questions_testId` ON `mock_test_questions` (`testId`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_mock_test_questions_testId_questionIndex` ON `mock_test_questions` (`testId`, `questionIndex`)")

            ensureColumnExists(conn, "study_paths", "customPrompt", "TEXT NOT NULL DEFAULT ''")
            ensureColumnExists(conn, "study_paths", "domain", "TEXT NOT NULL DEFAULT ''")
            ensureColumnExists(conn, "mock_tests", "patternId", "TEXT NOT NULL DEFAULT ''")
            ensureColumnExists(conn, "mock_tests", "examPatternJson", "TEXT NOT NULL DEFAULT ''")
            ensureColumnExists(conn, "mock_tests", "rawMarks", "REAL NOT NULL DEFAULT 0.0")
            ensureColumnExists(conn, "mock_tests", "maxMarks", "REAL NOT NULL DEFAULT 0.0")
            ensureColumnExists(conn, "mock_tests", "passedCutoffs", "INTEGER NOT NULL DEFAULT 1")
            ensureColumnExists(conn, "mock_tests", "customPrompt", "TEXT NOT NULL DEFAULT ''")
            st.executeUpdate("""CREATE TABLE IF NOT EXISTS `mock_test_prompts` (`id` TEXT NOT NULL, `testId` TEXT NOT NULL, `batchNumber` INTEGER NOT NULL, `totalBatches` INTEGER NOT NULL, `systemInstruction` TEXT NOT NULL, `promptText` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`testId`) REFERENCES `mock_tests`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)""")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_mock_test_prompts_testId` ON `mock_test_prompts` (`testId`)")
            st.executeUpdate("CREATE UNIQUE INDEX IF NOT EXISTS `index_mock_test_prompts_testId_batchNumber` ON `mock_test_prompts` (`testId`, `batchNumber`)")
            ensureColumnExists(conn, "mock_test_questions", "questionType", "TEXT NOT NULL DEFAULT 'SINGLE_CHOICE'")
            ensureColumnExists(conn, "mock_test_questions", "correctAnswers", "TEXT NOT NULL DEFAULT '[]'")
            ensureColumnExists(conn, "mock_test_questions", "userSelectedAnswers", "TEXT NOT NULL DEFAULT '[]'")
            ensureColumnExists(conn, "mock_test_questions", "sectionName", "TEXT NOT NULL DEFAULT ''")
            ensureColumnExists(conn, "mock_test_questions", "positiveMarks", "REAL NOT NULL DEFAULT 1.0")
            ensureColumnExists(conn, "mock_test_questions", "negativeMarks", "REAL NOT NULL DEFAULT 0.0")
            ensureColumnExists(conn, "mock_test_questions", "timeSpentSeconds", "INTEGER NOT NULL DEFAULT 0")
            ensureColumnExists(conn, "mock_test_questions", "isVisited", "INTEGER NOT NULL DEFAULT 0")
            ensureColumnExists(conn, "mock_test_questions", "regenerationCount", "INTEGER NOT NULL DEFAULT 0")
            ensureColumnExists(conn, "mock_test_questions", "reportReason", "TEXT NOT NULL DEFAULT ''")

            st.executeUpdate("""CREATE TABLE IF NOT EXISTS `ai_usage_logs` (`id` TEXT NOT NULL, `providerId` TEXT NOT NULL, `modelId` TEXT NOT NULL, `featureType` TEXT NOT NULL, `testId` TEXT, `pathId` TEXT, `inputTokens` INTEGER NOT NULL, `outputTokens` INTEGER NOT NULL, `estimatedCostUsd` REAL NOT NULL, `latencyMs` INTEGER NOT NULL, `isEstimatedTokens` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`id`))""")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_ai_usage_logs_timestamp` ON `ai_usage_logs` (`timestamp`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_ai_usage_logs_providerId` ON `ai_usage_logs` (`providerId`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_ai_usage_logs_featureType` ON `ai_usage_logs` (`featureType`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_ai_usage_logs_testId` ON `ai_usage_logs` (`testId`)")

            st.executeUpdate("""CREATE TABLE IF NOT EXISTS `mock_test_attempts` (`id` TEXT NOT NULL, `testId` TEXT NOT NULL, `pathId` TEXT NOT NULL, `title` TEXT NOT NULL, `examCategory` TEXT NOT NULL, `scorePercentage` INTEGER NOT NULL, `rawMarks` REAL NOT NULL, `maxMarks` REAL NOT NULL, `totalQuestions` INTEGER NOT NULL, `totalCorrect` INTEGER NOT NULL, `totalAnswered` INTEGER NOT NULL, `timeSpentSeconds` INTEGER NOT NULL, `guessCount` INTEGER NOT NULL, `topicBreakdownJson` TEXT NOT NULL, `completedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`testId`) REFERENCES `mock_tests`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)""")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_mock_test_attempts_testId` ON `mock_test_attempts` (`testId`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_mock_test_attempts_pathId` ON `mock_test_attempts` (`pathId`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_mock_test_attempts_completedAt` ON `mock_test_attempts` (`completedAt`)")

            st.executeUpdate("""CREATE TABLE IF NOT EXISTS `exam_plans` (`id` TEXT NOT NULL, `pathId` TEXT, `examName` TEXT NOT NULL, `targetExamDateMillis` INTEGER NOT NULL, `dailyMinutesTarget` INTEGER NOT NULL, `reminderEnabled` INTEGER NOT NULL, `reminderHour` INTEGER NOT NULL, `reminderMinute` INTEGER NOT NULL, `currentStreakDays` INTEGER NOT NULL, `longestStreakDays` INTEGER NOT NULL, `lastCompletedDateKey` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))""")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_exam_plans_pathId` ON `exam_plans` (`pathId`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_exam_plans_targetExamDateMillis` ON `exam_plans` (`targetExamDateMillis`)")

            st.executeUpdate("""CREATE TABLE IF NOT EXISTS `study_plan_tasks` (`id` TEXT NOT NULL, `planId` TEXT NOT NULL, `scheduledDateKey` TEXT NOT NULL, `scheduledDateMillis` INTEGER NOT NULL, `taskType` TEXT NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `targetId` TEXT, `estimatedMinutes` INTEGER NOT NULL, `isCompleted` INTEGER NOT NULL, `completedAt` INTEGER NOT NULL, `orderIndex` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`planId`) REFERENCES `exam_plans`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)""")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_study_plan_tasks_planId` ON `study_plan_tasks` (`planId`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_study_plan_tasks_planId_scheduledDateKey` ON `study_plan_tasks` (`planId`, `scheduledDateKey`)")

            st.executeUpdate("""CREATE TABLE IF NOT EXISTS `code_prep_sets` (`id` TEXT NOT NULL, `pathId` TEXT, `title` TEXT NOT NULL, `category` TEXT NOT NULL, `topicLabel` TEXT NOT NULL, `language` TEXT NOT NULL, `difficulty` TEXT NOT NULL, `modeMix` TEXT NOT NULL, `totalQuestions` INTEGER NOT NULL, `status` TEXT NOT NULL, `passedCount` INTEGER NOT NULL, `scorePercentage` INTEGER NOT NULL, `timeSpentSeconds` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `completedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))""")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_code_prep_sets_pathId` ON `code_prep_sets` (`pathId`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_code_prep_sets_category` ON `code_prep_sets` (`category`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_code_prep_sets_createdAt` ON `code_prep_sets` (`createdAt`)")

            st.executeUpdate("""CREATE TABLE IF NOT EXISTS `code_prep_questions` (`id` TEXT NOT NULL, `setId` TEXT NOT NULL, `questionIndex` INTEGER NOT NULL, `topic` TEXT NOT NULL, `language` TEXT NOT NULL, `challengeMode` TEXT NOT NULL, `title` TEXT NOT NULL, `promptMarkdown` TEXT NOT NULL, `starterCode` TEXT NOT NULL, `referenceSolution` TEXT NOT NULL, `shortExplanation` TEXT NOT NULL, `hintText` TEXT NOT NULL, `validationSpecJson` TEXT NOT NULL, `userCode` TEXT NOT NULL, `validationStatus` TEXT NOT NULL, `lastFeedbackJson` TEXT NOT NULL, `attemptsCount` INTEGER NOT NULL, `solutionRevealed` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`setId`) REFERENCES `code_prep_sets`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)""")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_code_prep_questions_setId` ON `code_prep_questions` (`setId`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_code_prep_questions_setId_questionIndex` ON `code_prep_questions` (`setId`, `questionIndex`)")

            st.executeUpdate("""CREATE TABLE IF NOT EXISTS `code_prep_attempts` (`id` TEXT NOT NULL, `setId` TEXT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL, `language` TEXT NOT NULL, `totalQuestions` INTEGER NOT NULL, `passedCount` INTEGER NOT NULL, `scorePercentage` INTEGER NOT NULL, `timeSpentSeconds` INTEGER NOT NULL, `completedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`setId`) REFERENCES `code_prep_sets`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)""")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_code_prep_attempts_setId` ON `code_prep_attempts` (`setId`)")
            st.executeUpdate("CREATE INDEX IF NOT EXISTS `index_code_prep_attempts_completedAt` ON `code_prep_attempts` (`completedAt`)")
        }
    }

    private fun ensureColumnExists(conn: Connection, tableName: String, columnName: String, columnDef: String) {
        val existingColumns = conn.prepareStatement("PRAGMA table_info(`$tableName`)").use { ps ->
            ps.executeQuery().use { rs ->
                buildSet {
                    while (rs.next()) {
                        add(rs.getString("name"))
                    }
                }
            }
        }
        if (columnName !in existingColumns) {
            conn.createStatement().use { st ->
                st.executeUpdate("ALTER TABLE `$tableName` ADD COLUMN `$columnName` $columnDef")
            }
        }
    }

    // ---- Row Mappers ----

    private fun ResultSet.toStudyPath() = StudyPathEntity(
        id = getString("id"),
        title = getString("title"),
        topic = getString("topic"),
        userLevel = getString("userLevel"),
        learningGoalsJson = getString("learningGoalsJson"),
        createdAt = getLong("createdAt"),
        updatedAt = getLong("updatedAt"),
        progress = getFloat("progress"),
        customPrompt = getString("customPrompt") ?: "",
        domain = getString("domain") ?: ""
    )

    private fun ResultSet.toModule() = ModuleEntity(
        id = getString("id"),
        pathId = getString("pathId"),
        title = getString("title"),
        orderIndex = getInt("orderIndex"),
        summary = getString("summary")
    )

    private fun ResultSet.toChapter() = ChapterEntity(
        id = getString("id"),
        moduleId = getString("moduleId"),
        pathId = getString("pathId"),
        title = getString("title"),
        orderIndex = getInt("orderIndex"),
        markdownContent = getString("markdownContent"),
        summary = getString("summary"),
        status = runCatching { ChapterStatus.valueOf(getString("status")) }.getOrDefault(ChapterStatus.PENDING),
        createdAt = getLong("createdAt"),
        updatedAt = getLong("updatedAt")
    )

    private fun ResultSet.toRevision() = ChapterRevisionEntity(
        id = getString("id"),
        chapterId = getString("chapterId"),
        previousMarkdown = getString("previousMarkdown"),
        changeReason = getString("changeReason"),
        timestamp = getLong("timestamp")
    )

    private fun ResultSet.toQa() = ChapterQaEntity(
        id = getString("id"),
        chapterId = getString("chapterId"),
        userQuestion = getString("userQuestion"),
        aiAnswer = getString("aiAnswer"),
        isMergedIntoContent = getInt("isMergedIntoContent") != 0,
        timestamp = getLong("timestamp")
    )

    private fun ResultSet.toMasteryQuiz() = MasteryQuizEntity(
        id = getString("id"),
        chapterId = getString("chapterId"),
        quizType = getString("quizType"),
        sessionDataJson = getString("sessionDataJson"),
        score = getInt("score"),
        timestamp = getLong("timestamp")
    )

    private fun ResultSet.toObjective() = LearningObjectiveEntity(
        id = getString("id"),
        chapterId = getString("chapterId"),
        pathId = getString("pathId"),
        objectiveText = getString("objectiveText"),
        conceptKey = getString("conceptKey"),
        masteryScore = getInt("masteryScore"),
        status = getString("status"),
        confidenceScore = getFloat("confidenceScore"),
        studyDurationSeconds = getLong("studyDurationSeconds"),
        reviewCount = getInt("reviewCount"),
        lastEvaluatedAt = getLong("lastEvaluatedAt")
    )

    private fun ResultSet.toMistake() = MistakeRecordEntity(
        id = getString("id"),
        chapterId = getString("chapterId"),
        pathId = getString("pathId"),
        conceptKey = getString("conceptKey"),
        questionPrompt = getString("questionPrompt"),
        userSelectedAnswer = getString("userSelectedAnswer"),
        correctAnswer = getString("correctAnswer"),
        explanation = getString("explanation"),
        failureCount = getInt("failureCount"),
        timestamp = getLong("timestamp")
    )

    private fun ResultSet.toRemedial() = RemedialLessonEntity(
        id = getString("id"),
        chapterId = getString("chapterId"),
        pathId = getString("pathId"),
        conceptKey = getString("conceptKey"),
        title = getString("title"),
        diagnosisReason = getString("diagnosisReason"),
        targetedMarkdown = getString("targetedMarkdown"),
        isCompleted = getInt("isCompleted") != 0,
        createdAt = getLong("createdAt")
    )

    private fun ResultSet.toDocument() = DocumentEntity(
        id = getString("id"),
        title = getString("title"),
        fileName = getString("fileName"),
        mimeType = getString("mimeType"),
        fileSizeBytes = getLong("fileSizeBytes"),
        pageCount = getInt("pageCount"),
        chunkCount = getInt("chunkCount"),
        summary = getString("summary"),
        createdAt = getLong("createdAt")
    )

    private fun ResultSet.toDocumentChunk() = DocumentChunkEntity(
        id = getString("id"),
        documentId = getString("documentId"),
        chunkIndex = getInt("chunkIndex"),
        pageNumber = getInt("pageNumber"),
        sectionTitle = getString("sectionTitle"),
        rawText = getString("rawText"),
        tokenEstimate = getInt("tokenEstimate"),
        keywords = getString("keywords"),
        createdAt = getLong("createdAt")
    )

    private fun ResultSet.toMockTest() = MockTestEntity(
        id = getString("id"),
        pathId = getString("pathId"),
        title = getString("title"),
        examCategory = runCatching { ExamCategory.valueOf(getString("examCategory")) }.getOrDefault(ExamCategory.GENERAL),
        targetExamName = getString("targetExamName"),
        totalQuestions = getInt("totalQuestions"),
        timeLimitMinutes = getInt("timeLimitMinutes"),
        status = runCatching { MockTestStatus.valueOf(getString("status")) }.getOrDefault(MockTestStatus.NOT_STARTED),
        score = getInt("score"),
        totalCorrect = getInt("totalCorrect"),
        totalAnswered = getInt("totalAnswered"),
        timeSpentSeconds = getInt("timeSpentSeconds"),
        completedAt = getLong("completedAt"),
        createdAt = getLong("createdAt"),
        patternId = runCatching { getString("patternId") }.getOrDefault(""),
        examPatternJson = runCatching { getString("examPatternJson") }.getOrDefault(""),
        rawMarks = runCatching { getFloat("rawMarks") }.getOrDefault(0f),
        maxMarks = runCatching { getFloat("maxMarks") }.getOrDefault(0f),
        passedCutoffs = runCatching { getInt("passedCutoffs") != 0 }.getOrDefault(true),
        customPrompt = runCatching { getString("customPrompt") }.getOrDefault("")
    )

    private fun ResultSet.toMockTestPrompt() = MockTestPromptEntity(
        id = getString("id"),
        testId = getString("testId"),
        batchNumber = getInt("batchNumber"),
        totalBatches = getInt("totalBatches"),
        systemInstruction = getString("systemInstruction") ?: "",
        promptText = getString("promptText") ?: "",
        createdAt = getLong("createdAt")
    )

    private fun decodeStringList(raw: String?): List<String> =
        runCatching { if (!raw.isNullOrBlank()) Json.decodeFromString<List<String>>(raw) else emptyList() }.getOrDefault(emptyList())

    private fun ResultSet.toMockTestQuestion() = MockTestQuestionEntity(
        id = getString("id"),
        testId = getString("testId"),
        questionIndex = getInt("questionIndex"),
        topic = getString("topic"),
        questionText = getString("questionText"),
        optionsJson = getString("optionsJson"),
        correctOptionIndex = getInt("correctOptionIndex"),
        explanation = getString("explanation"),
        userSelectedOption = getInt("userSelectedOption"),
        isFlagged = getInt("isFlagged") != 0,
        questionType = runCatching { QuestionType.valueOf(getString("questionType")) }.getOrDefault(QuestionType.SINGLE_CHOICE),
        correctAnswers = decodeStringList(getString("correctAnswers")),
        userSelectedAnswers = decodeStringList(getString("userSelectedAnswers")),
        sectionName = runCatching { getString("sectionName") }.getOrDefault(""),
        positiveMarks = runCatching { getFloat("positiveMarks") }.getOrDefault(1.0f),
        negativeMarks = runCatching { getFloat("negativeMarks") }.getOrDefault(0.0f),
        timeSpentSeconds = runCatching { getInt("timeSpentSeconds") }.getOrDefault(0),
        isVisited = runCatching { getInt("isVisited") != 0 }.getOrDefault(false),
        regenerationCount = runCatching { getInt("regenerationCount") }.getOrDefault(0),
        reportReason = runCatching { getString("reportReason") }.getOrDefault("")
    )

    private fun ResultSet.toAiUsageLog() = AiUsageLogEntity(
        id = getString("id"),
        providerId = getString("providerId"),
        modelId = getString("modelId"),
        featureType = getString("featureType"),
        testId = getString("testId"),
        pathId = getString("pathId"),
        inputTokens = getInt("inputTokens"),
        outputTokens = getInt("outputTokens"),
        estimatedCostUsd = getDouble("estimatedCostUsd"),
        latencyMs = getLong("latencyMs"),
        isEstimatedTokens = getInt("isEstimatedTokens") != 0,
        timestamp = getLong("timestamp")
    )

    private fun ResultSet.toMockTestAttempt() = MockTestAttemptEntity(
        id = getString("id"),
        testId = getString("testId"),
        pathId = getString("pathId"),
        title = getString("title"),
        examCategory = getString("examCategory"),
        scorePercentage = getInt("scorePercentage"),
        rawMarks = getFloat("rawMarks"),
        maxMarks = getFloat("maxMarks"),
        totalQuestions = getInt("totalQuestions"),
        totalCorrect = getInt("totalCorrect"),
        totalAnswered = getInt("totalAnswered"),
        timeSpentSeconds = getInt("timeSpentSeconds"),
        guessCount = getInt("guessCount"),
        topicBreakdownJson = getString("topicBreakdownJson"),
        completedAt = getLong("completedAt")
    )

    private fun ResultSet.toExamPlan() = ExamPlanEntity(
        id = getString("id"),
        pathId = getString("pathId"),
        examName = getString("examName"),
        targetExamDateMillis = getLong("targetExamDateMillis"),
        dailyMinutesTarget = getInt("dailyMinutesTarget"),
        reminderEnabled = getInt("reminderEnabled") != 0,
        reminderHour = getInt("reminderHour"),
        reminderMinute = getInt("reminderMinute"),
        currentStreakDays = getInt("currentStreakDays"),
        longestStreakDays = getInt("longestStreakDays"),
        lastCompletedDateKey = getString("lastCompletedDateKey"),
        createdAt = getLong("createdAt"),
        updatedAt = getLong("updatedAt")
    )

    private fun ResultSet.toStudyPlanTask() = StudyPlanTaskEntity(
        id = getString("id"),
        planId = getString("planId"),
        scheduledDateKey = getString("scheduledDateKey"),
        scheduledDateMillis = getLong("scheduledDateMillis"),
        taskType = getString("taskType"),
        title = getString("title"),
        description = getString("description"),
        targetId = getString("targetId"),
        estimatedMinutes = getInt("estimatedMinutes"),
        isCompleted = getInt("isCompleted") != 0,
        completedAt = getLong("completedAt"),
        orderIndex = getInt("orderIndex")
    )

    private fun ResultSet.toCodePrepSet() = CodePrepSetEntity(
        id = getString("id"),
        pathId = getString("pathId"),
        title = getString("title"),
        category = CodePrepCategory.fromId(getString("category")),
        topicLabel = getString("topicLabel"),
        language = getString("language"),
        difficulty = getString("difficulty"),
        modeMix = CodePrepModeMix.fromId(getString("modeMix")),
        totalQuestions = getInt("totalQuestions"),
        status = CodePrepSessionStatus.fromId(getString("status")),
        passedCount = getInt("passedCount"),
        scorePercentage = getInt("scorePercentage"),
        timeSpentSeconds = getInt("timeSpentSeconds"),
        createdAt = getLong("createdAt"),
        updatedAt = getLong("updatedAt"),
        completedAt = getLong("completedAt")
    )

    private fun ResultSet.toCodePrepQuestion() = CodePrepQuestionEntity(
        id = getString("id"),
        setId = getString("setId"),
        questionIndex = getInt("questionIndex"),
        topic = getString("topic"),
        language = getString("language"),
        challengeMode = CodePrepChallengeMode.fromId(getString("challengeMode")),
        title = getString("title"),
        promptMarkdown = getString("promptMarkdown"),
        starterCode = getString("starterCode"),
        referenceSolution = getString("referenceSolution"),
        shortExplanation = getString("shortExplanation"),
        hintText = getString("hintText"),
        validationSpecJson = getString("validationSpecJson"),
        userCode = getString("userCode"),
        validationStatus = CodePrepValidationStatus.fromId(getString("validationStatus")),
        lastFeedbackJson = getString("lastFeedbackJson"),
        attemptsCount = getInt("attemptsCount"),
        solutionRevealed = getInt("solutionRevealed") != 0,
        updatedAt = getLong("updatedAt")
    )

    private fun ResultSet.toCodePrepAttempt() = CodePrepAttemptEntity(
        id = getString("id"),
        setId = getString("setId"),
        title = getString("title"),
        category = getString("category"),
        language = getString("language"),
        totalQuestions = getInt("totalQuestions"),
        passedCount = getInt("passedCount"),
        scorePercentage = getInt("scorePercentage"),
        timeSpentSeconds = getInt("timeSpentSeconds"),
        completedAt = getLong("completedAt")
    )

    // ---- Insert / Upsert Helpers ----

    private fun upsertStudyPath(conn: Connection, p: StudyPathEntity) {
        conn.prepareStatement(
            """INSERT INTO study_paths (id, title, topic, userLevel, learningGoalsJson, createdAt, updatedAt, progress, customPrompt, domain)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                   title = excluded.title,
                   topic = excluded.topic,
                   userLevel = excluded.userLevel,
                   learningGoalsJson = excluded.learningGoalsJson,
                   createdAt = excluded.createdAt,
                   updatedAt = excluded.updatedAt,
                   progress = excluded.progress,
                   customPrompt = excluded.customPrompt,
                   domain = excluded.domain"""
        ).use { ps ->
            ps.setString(1, p.id); ps.setString(2, p.title); ps.setString(3, p.topic); ps.setString(4, p.userLevel)
            ps.setString(5, p.learningGoalsJson); ps.setLong(6, p.createdAt); ps.setLong(7, p.updatedAt)
            ps.setFloat(8, p.progress); ps.setString(9, p.customPrompt); ps.setString(10, p.domain)
            ps.executeUpdate()
        }
    }

    private fun upsertModules(conn: Connection, modules: List<ModuleEntity>) {
        if (modules.isEmpty()) return
        conn.prepareStatement(
            """INSERT INTO modules (id, pathId, title, orderIndex, summary)
               VALUES (?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                   pathId = excluded.pathId,
                   title = excluded.title,
                   orderIndex = excluded.orderIndex,
                   summary = excluded.summary"""
        ).use { ps ->
            for (m in modules) {
                ps.setString(1, m.id); ps.setString(2, m.pathId); ps.setString(3, m.title); ps.setInt(4, m.orderIndex); ps.setString(5, m.summary)
                ps.addBatch()
            }
            ps.executeBatch()
        }
    }

    private fun upsertChapters(conn: Connection, chapters: List<ChapterEntity>) {
        if (chapters.isEmpty()) return
        conn.prepareStatement(
            """INSERT INTO chapters (id, moduleId, pathId, title, orderIndex, markdownContent, summary, status, createdAt, updatedAt)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                   moduleId = excluded.moduleId,
                   pathId = excluded.pathId,
                   title = excluded.title,
                   orderIndex = excluded.orderIndex,
                   markdownContent = excluded.markdownContent,
                   summary = excluded.summary,
                   status = excluded.status,
                   createdAt = excluded.createdAt,
                   updatedAt = excluded.updatedAt"""
        ).use { ps ->
            for (c in chapters) {
                ps.setString(1, c.id); ps.setString(2, c.moduleId); ps.setString(3, c.pathId); ps.setString(4, c.title)
                ps.setInt(5, c.orderIndex); ps.setString(6, c.markdownContent); ps.setString(7, c.summary)
                ps.setString(8, c.status.name); ps.setLong(9, c.createdAt); ps.setLong(10, c.updatedAt)
                ps.addBatch()
            }
            ps.executeBatch()
        }
    }

    private fun upsertRevisions(conn: Connection, revisions: List<ChapterRevisionEntity>) {
        if (revisions.isEmpty()) return
        conn.prepareStatement(
            """INSERT INTO chapter_revisions (id, chapterId, previousMarkdown, changeReason, timestamp)
               VALUES (?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                   chapterId = excluded.chapterId,
                   previousMarkdown = excluded.previousMarkdown,
                   changeReason = excluded.changeReason,
                   timestamp = excluded.timestamp"""
        ).use { ps ->
            for (r in revisions) {
                ps.setString(1, r.id); ps.setString(2, r.chapterId); ps.setString(3, r.previousMarkdown)
                ps.setString(4, r.changeReason); ps.setLong(5, r.timestamp)
                ps.addBatch()
            }
            ps.executeBatch()
        }
    }

    private fun upsertLinks(conn: Connection, links: List<ChapterLinkCrossRef>) {
        if (links.isEmpty()) return
        conn.prepareStatement(
            """INSERT INTO chapter_links (sourceChapterId, targetChapterId, anchorText)
               VALUES (?, ?, ?)
               ON CONFLICT(sourceChapterId, targetChapterId) DO UPDATE SET
                   anchorText = excluded.anchorText"""
        ).use { ps ->
            for (l in links) {
                ps.setString(1, l.sourceChapterId); ps.setString(2, l.targetChapterId); ps.setString(3, l.anchorText)
                ps.addBatch()
            }
            ps.executeBatch()
        }
    }

    private fun upsertQas(conn: Connection, qas: List<ChapterQaEntity>) {
        if (qas.isEmpty()) return
        conn.prepareStatement(
            """INSERT INTO chapter_qas (id, chapterId, userQuestion, aiAnswer, isMergedIntoContent, timestamp)
               VALUES (?, ?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                   chapterId = excluded.chapterId,
                   userQuestion = excluded.userQuestion,
                   aiAnswer = excluded.aiAnswer,
                   isMergedIntoContent = excluded.isMergedIntoContent,
                   timestamp = excluded.timestamp"""
        ).use { ps ->
            for (q in qas) {
                ps.setString(1, q.id); ps.setString(2, q.chapterId); ps.setString(3, q.userQuestion)
                ps.setString(4, q.aiAnswer); ps.setInt(5, if (q.isMergedIntoContent) 1 else 0); ps.setLong(6, q.timestamp)
                ps.addBatch()
            }
            ps.executeBatch()
        }
    }

    private fun upsertMasteryQuizzes(conn: Connection, quizzes: List<MasteryQuizEntity>) {
        if (quizzes.isEmpty()) return
        conn.prepareStatement(
            """INSERT INTO mastery_quizzes (id, chapterId, quizType, sessionDataJson, score, timestamp)
               VALUES (?, ?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                   chapterId = excluded.chapterId,
                   quizType = excluded.quizType,
                   sessionDataJson = excluded.sessionDataJson,
                   score = excluded.score,
                   timestamp = excluded.timestamp"""
        ).use { ps ->
            for (q in quizzes) {
                ps.setString(1, q.id); ps.setString(2, q.chapterId); ps.setString(3, q.quizType)
                ps.setString(4, q.sessionDataJson); ps.setInt(5, q.score); ps.setLong(6, q.timestamp)
                ps.addBatch()
            }
            ps.executeBatch()
        }
    }

    private fun upsertObjectives(conn: Connection, objectives: List<LearningObjectiveEntity>) {
        if (objectives.isEmpty()) return
        conn.prepareStatement(
            """INSERT INTO learning_objectives (id, chapterId, pathId, objectiveText, conceptKey, masteryScore, status, confidenceScore, studyDurationSeconds, reviewCount, lastEvaluatedAt)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                   chapterId = excluded.chapterId,
                   pathId = excluded.pathId,
                   objectiveText = excluded.objectiveText,
                   conceptKey = excluded.conceptKey,
                   masteryScore = excluded.masteryScore,
                   status = excluded.status,
                   confidenceScore = excluded.confidenceScore,
                   studyDurationSeconds = excluded.studyDurationSeconds,
                   reviewCount = excluded.reviewCount,
                   lastEvaluatedAt = excluded.lastEvaluatedAt"""
        ).use { ps ->
            for (o in objectives) {
                ps.setString(1, o.id); ps.setString(2, o.chapterId); ps.setString(3, o.pathId); ps.setString(4, o.objectiveText)
                ps.setString(5, o.conceptKey); ps.setInt(6, o.masteryScore); ps.setString(7, o.status); ps.setFloat(8, o.confidenceScore)
                ps.setLong(9, o.studyDurationSeconds); ps.setInt(10, o.reviewCount); ps.setLong(11, o.lastEvaluatedAt)
                ps.addBatch()
            }
            ps.executeBatch()
        }
    }

    private fun upsertMistake(conn: Connection, m: MistakeRecordEntity) {
        conn.prepareStatement(
            """INSERT INTO mistake_records (id, chapterId, pathId, conceptKey, questionPrompt, userSelectedAnswer, correctAnswer, explanation, failureCount, timestamp)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                   chapterId = excluded.chapterId,
                   pathId = excluded.pathId,
                   conceptKey = excluded.conceptKey,
                   questionPrompt = excluded.questionPrompt,
                   userSelectedAnswer = excluded.userSelectedAnswer,
                   correctAnswer = excluded.correctAnswer,
                   explanation = excluded.explanation,
                   failureCount = excluded.failureCount,
                   timestamp = excluded.timestamp"""
        ).use { ps ->
            ps.setString(1, m.id); ps.setString(2, m.chapterId); ps.setString(3, m.pathId); ps.setString(4, m.conceptKey)
            ps.setString(5, m.questionPrompt); ps.setString(6, m.userSelectedAnswer); ps.setString(7, m.correctAnswer)
            ps.setString(8, m.explanation); ps.setInt(9, m.failureCount); ps.setLong(10, m.timestamp)
            ps.executeUpdate()
        }
    }

    private fun upsertRemedial(conn: Connection, r: RemedialLessonEntity) {
        conn.prepareStatement(
            """INSERT INTO remedial_lessons (id, chapterId, pathId, conceptKey, title, diagnosisReason, targetedMarkdown, isCompleted, createdAt)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                   chapterId = excluded.chapterId,
                   pathId = excluded.pathId,
                   conceptKey = excluded.conceptKey,
                   title = excluded.title,
                   diagnosisReason = excluded.diagnosisReason,
                   targetedMarkdown = excluded.targetedMarkdown,
                   isCompleted = excluded.isCompleted,
                   createdAt = excluded.createdAt"""
        ).use { ps ->
            ps.setString(1, r.id); ps.setString(2, r.chapterId); ps.setString(3, r.pathId); ps.setString(4, r.conceptKey)
            ps.setString(5, r.title); ps.setString(6, r.diagnosisReason); ps.setString(7, r.targetedMarkdown)
            ps.setInt(8, if (r.isCompleted) 1 else 0); ps.setLong(9, r.createdAt)
            ps.executeUpdate()
        }
    }

    private fun upsertDocument(conn: Connection, d: DocumentEntity) {
        conn.prepareStatement(
            """INSERT INTO documents (id, title, fileName, mimeType, fileSizeBytes, pageCount, chunkCount, summary, createdAt)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                   title = excluded.title,
                   fileName = excluded.fileName,
                   mimeType = excluded.mimeType,
                   fileSizeBytes = excluded.fileSizeBytes,
                   pageCount = excluded.pageCount,
                   chunkCount = excluded.chunkCount,
                   summary = excluded.summary,
                   createdAt = excluded.createdAt"""
        ).use { ps ->
            ps.setString(1, d.id); ps.setString(2, d.title); ps.setString(3, d.fileName); ps.setString(4, d.mimeType)
            ps.setLong(5, d.fileSizeBytes); ps.setInt(6, d.pageCount); ps.setInt(7, d.chunkCount)
            ps.setString(8, d.summary); ps.setLong(9, d.createdAt)
            ps.executeUpdate()
        }
    }

    private fun upsertDocumentChunks(conn: Connection, chunks: List<DocumentChunkEntity>) {
        if (chunks.isEmpty()) return
        conn.prepareStatement(
            """INSERT INTO document_chunks (id, documentId, chunkIndex, pageNumber, sectionTitle, rawText, tokenEstimate, keywords, createdAt)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                   documentId = excluded.documentId,
                   chunkIndex = excluded.chunkIndex,
                   pageNumber = excluded.pageNumber,
                   sectionTitle = excluded.sectionTitle,
                   rawText = excluded.rawText,
                   tokenEstimate = excluded.tokenEstimate,
                   keywords = excluded.keywords,
                   createdAt = excluded.createdAt"""
        ).use { ps ->
            for (c in chunks) {
                ps.setString(1, c.id); ps.setString(2, c.documentId); ps.setInt(3, c.chunkIndex); ps.setInt(4, c.pageNumber)
                ps.setString(5, c.sectionTitle); ps.setString(6, c.rawText); ps.setInt(7, c.tokenEstimate)
                ps.setString(8, c.keywords); ps.setLong(9, c.createdAt)
                ps.addBatch()
            }
            ps.executeBatch()
        }
    }

    private fun upsertTombstone(conn: Connection, t: SyncTombstoneEntity) {
        conn.prepareStatement(
            """INSERT INTO sync_tombstones (id, entityType, entityId, deletedAt)
               VALUES (?, ?, ?, ?)
               ON CONFLICT(entityType, entityId) DO UPDATE SET
                   deletedAt = MAX(sync_tombstones.deletedAt, excluded.deletedAt)"""
        ).use { ps ->
            ps.setString(1, t.id); ps.setString(2, t.entityType); ps.setString(3, t.entityId); ps.setLong(4, t.deletedAt)
            ps.executeUpdate()
        }
    }

    private fun upsertMockTest(conn: Connection, t: MockTestEntity) {
        conn.prepareStatement(
            """INSERT INTO mock_tests (id, pathId, title, examCategory, targetExamName, totalQuestions, timeLimitMinutes, status, score, totalCorrect, totalAnswered, timeSpentSeconds, completedAt, createdAt, patternId, examPatternJson, rawMarks, maxMarks, passedCutoffs, customPrompt)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                   pathId = excluded.pathId,
                   title = excluded.title,
                   examCategory = excluded.examCategory,
                   targetExamName = excluded.targetExamName,
                   totalQuestions = excluded.totalQuestions,
                   timeLimitMinutes = excluded.timeLimitMinutes,
                   status = excluded.status,
                   score = excluded.score,
                   totalCorrect = excluded.totalCorrect,
                   totalAnswered = excluded.totalAnswered,
                   timeSpentSeconds = excluded.timeSpentSeconds,
                   completedAt = excluded.completedAt,
                   createdAt = excluded.createdAt,
                   patternId = excluded.patternId,
                   examPatternJson = excluded.examPatternJson,
                   rawMarks = excluded.rawMarks,
                   maxMarks = excluded.maxMarks,
                   passedCutoffs = excluded.passedCutoffs,
                   customPrompt = excluded.customPrompt"""
        ).use { ps ->
            ps.setString(1, t.id); ps.setString(2, t.pathId); ps.setString(3, t.title); ps.setString(4, t.examCategory.name)
            ps.setString(5, t.targetExamName); ps.setInt(6, t.totalQuestions); ps.setInt(7, t.timeLimitMinutes); ps.setString(8, t.status.name)
            ps.setInt(9, t.score); ps.setInt(10, t.totalCorrect); ps.setInt(11, t.totalAnswered); ps.setInt(12, t.timeSpentSeconds)
            ps.setLong(13, t.completedAt); ps.setLong(14, t.createdAt)
            ps.setString(15, t.patternId); ps.setString(16, t.examPatternJson)
            ps.setFloat(17, t.rawMarks); ps.setFloat(18, t.maxMarks); ps.setInt(19, if (t.passedCutoffs) 1 else 0)
            ps.setString(20, t.customPrompt)
            ps.executeUpdate()
        }
    }

    private fun upsertMockTestPrompts(conn: Connection, prompts: List<MockTestPromptEntity>) {
        if (prompts.isEmpty()) return
        conn.prepareStatement(
            """INSERT OR REPLACE INTO mock_test_prompts (id, testId, batchNumber, totalBatches, systemInstruction, promptText, createdAt)
               VALUES (?, ?, ?, ?, ?, ?, ?)"""
        ).use { ps ->
            for (p in prompts) {
                ps.setString(1, p.id)
                ps.setString(2, p.testId)
                ps.setInt(3, p.batchNumber)
                ps.setInt(4, p.totalBatches)
                ps.setString(5, p.systemInstruction)
                ps.setString(6, p.promptText)
                ps.setLong(7, p.createdAt)
                ps.addBatch()
            }
            ps.executeBatch()
        }
    }

    private fun upsertMockTestQuestions(conn: Connection, questions: List<MockTestQuestionEntity>) {
        if (questions.isEmpty()) return
        conn.prepareStatement(
            """INSERT INTO mock_test_questions (id, testId, questionIndex, topic, questionText, optionsJson, correctOptionIndex, explanation, userSelectedOption, isFlagged, questionType, correctAnswers, userSelectedAnswers, sectionName, positiveMarks, negativeMarks, timeSpentSeconds, isVisited, regenerationCount, reportReason)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                   testId = excluded.testId,
                   questionIndex = excluded.questionIndex,
                   topic = excluded.topic,
                   questionText = excluded.questionText,
                   optionsJson = excluded.optionsJson,
                   correctOptionIndex = excluded.correctOptionIndex,
                   explanation = excluded.explanation,
                   userSelectedOption = excluded.userSelectedOption,
                   isFlagged = excluded.isFlagged,
                   questionType = excluded.questionType,
                   correctAnswers = excluded.correctAnswers,
                   userSelectedAnswers = excluded.userSelectedAnswers,
                   sectionName = excluded.sectionName,
                   positiveMarks = excluded.positiveMarks,
                   negativeMarks = excluded.negativeMarks,
                   timeSpentSeconds = excluded.timeSpentSeconds,
                   isVisited = excluded.isVisited,
                   regenerationCount = excluded.regenerationCount,
                   reportReason = excluded.reportReason"""
        ).use { ps ->
            for (q in questions) {
                ps.setString(1, q.id); ps.setString(2, q.testId); ps.setInt(3, q.questionIndex); ps.setString(4, q.topic)
                ps.setString(5, q.questionText); ps.setString(6, q.optionsJson); ps.setInt(7, q.correctOptionIndex); ps.setString(8, q.explanation)
                ps.setInt(9, q.userSelectedOption); ps.setInt(10, if (q.isFlagged) 1 else 0); ps.setString(11, q.questionType.name)
                ps.setString(12, Json.encodeToString(q.correctAnswers)); ps.setString(13, Json.encodeToString(q.userSelectedAnswers))
                ps.setString(14, q.sectionName); ps.setFloat(15, q.positiveMarks); ps.setFloat(16, q.negativeMarks)
                ps.setInt(17, q.timeSpentSeconds); ps.setInt(18, if (q.isVisited) 1 else 0)
                ps.setInt(19, q.regenerationCount); ps.setString(20, q.reportReason)
                ps.addBatch()
            }
            ps.executeBatch()
        }
    }

    private fun upsertAiUsageLogs(conn: Connection, logs: List<AiUsageLogEntity>) {
        if (logs.isEmpty()) return
        conn.prepareStatement(
            """INSERT INTO ai_usage_logs (id, providerId, modelId, featureType, testId, pathId, inputTokens, outputTokens, estimatedCostUsd, latencyMs, isEstimatedTokens, timestamp)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                   providerId = excluded.providerId,
                   modelId = excluded.modelId,
                   featureType = excluded.featureType,
                   testId = excluded.testId,
                   pathId = excluded.pathId,
                   inputTokens = excluded.inputTokens,
                   outputTokens = excluded.outputTokens,
                   estimatedCostUsd = excluded.estimatedCostUsd,
                   latencyMs = excluded.latencyMs,
                   isEstimatedTokens = excluded.isEstimatedTokens,
                   timestamp = excluded.timestamp"""
        ).use { ps ->
            for (l in logs) {
                ps.setString(1, l.id); ps.setString(2, l.providerId); ps.setString(3, l.modelId); ps.setString(4, l.featureType)
                ps.setString(5, l.testId); ps.setString(6, l.pathId); ps.setInt(7, l.inputTokens); ps.setInt(8, l.outputTokens)
                ps.setDouble(9, l.estimatedCostUsd); ps.setLong(10, l.latencyMs)
                ps.setInt(11, if (l.isEstimatedTokens) 1 else 0); ps.setLong(12, l.timestamp)
                ps.addBatch()
            }
            ps.executeBatch()
        }
    }

    private fun upsertMockTestAttempts(conn: Connection, attempts: List<MockTestAttemptEntity>) {
        if (attempts.isEmpty()) return
        conn.prepareStatement(
            """INSERT INTO mock_test_attempts (id, testId, pathId, title, examCategory, scorePercentage, rawMarks, maxMarks, totalQuestions, totalCorrect, totalAnswered, timeSpentSeconds, guessCount, topicBreakdownJson, completedAt)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                   testId = excluded.testId,
                   pathId = excluded.pathId,
                   title = excluded.title,
                   examCategory = excluded.examCategory,
                   scorePercentage = excluded.scorePercentage,
                   rawMarks = excluded.rawMarks,
                   maxMarks = excluded.maxMarks,
                   totalQuestions = excluded.totalQuestions,
                   totalCorrect = excluded.totalCorrect,
                   totalAnswered = excluded.totalAnswered,
                   timeSpentSeconds = excluded.timeSpentSeconds,
                   guessCount = excluded.guessCount,
                   topicBreakdownJson = excluded.topicBreakdownJson,
                   completedAt = excluded.completedAt"""
        ).use { ps ->
            for (a in attempts) {
                ps.setString(1, a.id); ps.setString(2, a.testId); ps.setString(3, a.pathId); ps.setString(4, a.title)
                ps.setString(5, a.examCategory); ps.setInt(6, a.scorePercentage); ps.setFloat(7, a.rawMarks); ps.setFloat(8, a.maxMarks)
                ps.setInt(9, a.totalQuestions); ps.setInt(10, a.totalCorrect); ps.setInt(11, a.totalAnswered)
                ps.setInt(12, a.timeSpentSeconds); ps.setInt(13, a.guessCount); ps.setString(14, a.topicBreakdownJson); ps.setLong(15, a.completedAt)
                ps.addBatch()
            }
            ps.executeBatch()
        }
    }

    private fun upsertExamPlans(conn: Connection, plans: List<ExamPlanEntity>) {
        if (plans.isEmpty()) return
        conn.prepareStatement(
            """INSERT INTO exam_plans (id, pathId, examName, targetExamDateMillis, dailyMinutesTarget, reminderEnabled, reminderHour, reminderMinute, currentStreakDays, longestStreakDays, lastCompletedDateKey, createdAt, updatedAt)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                   pathId = excluded.pathId,
                   examName = excluded.examName,
                   targetExamDateMillis = excluded.targetExamDateMillis,
                   dailyMinutesTarget = excluded.dailyMinutesTarget,
                   reminderEnabled = excluded.reminderEnabled,
                   reminderHour = excluded.reminderHour,
                   reminderMinute = excluded.reminderMinute,
                   currentStreakDays = excluded.currentStreakDays,
                   longestStreakDays = excluded.longestStreakDays,
                   lastCompletedDateKey = excluded.lastCompletedDateKey,
                   createdAt = excluded.createdAt,
                   updatedAt = excluded.updatedAt"""
        ).use { ps ->
            for (p in plans) {
                ps.setString(1, p.id); ps.setString(2, p.pathId); ps.setString(3, p.examName)
                ps.setLong(4, p.targetExamDateMillis); ps.setInt(5, p.dailyMinutesTarget)
                ps.setInt(6, if (p.reminderEnabled) 1 else 0); ps.setInt(7, p.reminderHour); ps.setInt(8, p.reminderMinute)
                ps.setInt(9, p.currentStreakDays); ps.setInt(10, p.longestStreakDays); ps.setString(11, p.lastCompletedDateKey)
                ps.setLong(12, p.createdAt); ps.setLong(13, p.updatedAt)
                ps.addBatch()
            }
            ps.executeBatch()
        }
    }

    private fun upsertStudyPlanTasks(conn: Connection, tasks: List<StudyPlanTaskEntity>) {
        if (tasks.isEmpty()) return
        conn.prepareStatement(
            """INSERT INTO study_plan_tasks (id, planId, scheduledDateKey, scheduledDateMillis, taskType, title, description, targetId, estimatedMinutes, isCompleted, completedAt, orderIndex)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                   planId = excluded.planId,
                   scheduledDateKey = excluded.scheduledDateKey,
                   scheduledDateMillis = excluded.scheduledDateMillis,
                   taskType = excluded.taskType,
                   title = excluded.title,
                   description = excluded.description,
                   targetId = excluded.targetId,
                   estimatedMinutes = excluded.estimatedMinutes,
                   isCompleted = excluded.isCompleted,
                   completedAt = excluded.completedAt,
                   orderIndex = excluded.orderIndex"""
        ).use { ps ->
            for (t in tasks) {
                ps.setString(1, t.id); ps.setString(2, t.planId); ps.setString(3, t.scheduledDateKey); ps.setLong(4, t.scheduledDateMillis)
                ps.setString(5, t.taskType); ps.setString(6, t.title); ps.setString(7, t.description)
                ps.setString(8, t.targetId); ps.setInt(9, t.estimatedMinutes)
                ps.setInt(10, if (t.isCompleted) 1 else 0); ps.setLong(11, t.completedAt); ps.setInt(12, t.orderIndex)
                ps.addBatch()
            }
            ps.executeBatch()
        }
    }

    private fun upsertCodePrepSets(conn: Connection, sets: List<CodePrepSetEntity>) {
        if (sets.isEmpty()) return
        conn.prepareStatement(
            """INSERT INTO code_prep_sets (id, pathId, title, category, topicLabel, language, difficulty, modeMix, totalQuestions, status, passedCount, scorePercentage, timeSpentSeconds, createdAt, updatedAt, completedAt)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                   pathId = excluded.pathId,
                   title = excluded.title,
                   category = excluded.category,
                   topicLabel = excluded.topicLabel,
                   language = excluded.language,
                   difficulty = excluded.difficulty,
                   modeMix = excluded.modeMix,
                   totalQuestions = excluded.totalQuestions,
                   status = excluded.status,
                   passedCount = excluded.passedCount,
                   scorePercentage = excluded.scorePercentage,
                   timeSpentSeconds = excluded.timeSpentSeconds,
                   createdAt = excluded.createdAt,
                   updatedAt = excluded.updatedAt,
                   completedAt = excluded.completedAt"""
        ).use { ps ->
            for (s in sets) {
                ps.setString(1, s.id); ps.setString(2, s.pathId); ps.setString(3, s.title); ps.setString(4, s.category.name)
                ps.setString(5, s.topicLabel); ps.setString(6, s.language); ps.setString(7, s.difficulty); ps.setString(8, s.modeMix.name)
                ps.setInt(9, s.totalQuestions); ps.setString(10, s.status.name); ps.setInt(11, s.passedCount); ps.setInt(12, s.scorePercentage)
                ps.setInt(13, s.timeSpentSeconds); ps.setLong(14, s.createdAt); ps.setLong(15, s.updatedAt); ps.setLong(16, s.completedAt)
                ps.addBatch()
            }
            ps.executeBatch()
        }
    }

    private fun upsertCodePrepQuestions(conn: Connection, questions: List<CodePrepQuestionEntity>) {
        if (questions.isEmpty()) return
        conn.prepareStatement(
            """INSERT INTO code_prep_questions (id, setId, questionIndex, topic, language, challengeMode, title, promptMarkdown, starterCode, referenceSolution, shortExplanation, hintText, validationSpecJson, userCode, validationStatus, lastFeedbackJson, attemptsCount, solutionRevealed, updatedAt)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                   setId = excluded.setId,
                   questionIndex = excluded.questionIndex,
                   topic = excluded.topic,
                   language = excluded.language,
                   challengeMode = excluded.challengeMode,
                   title = excluded.title,
                   promptMarkdown = excluded.promptMarkdown,
                   starterCode = excluded.starterCode,
                   referenceSolution = excluded.referenceSolution,
                   shortExplanation = excluded.shortExplanation,
                   hintText = excluded.hintText,
                   validationSpecJson = excluded.validationSpecJson,
                   userCode = excluded.userCode,
                   validationStatus = excluded.validationStatus,
                   lastFeedbackJson = excluded.lastFeedbackJson,
                   attemptsCount = excluded.attemptsCount,
                   solutionRevealed = excluded.solutionRevealed,
                   updatedAt = excluded.updatedAt"""
        ).use { ps ->
            for (q in questions) {
                ps.setString(1, q.id); ps.setString(2, q.setId); ps.setInt(3, q.questionIndex); ps.setString(4, q.topic)
                ps.setString(5, q.language); ps.setString(6, q.challengeMode.name); ps.setString(7, q.title); ps.setString(8, q.promptMarkdown)
                ps.setString(9, q.starterCode); ps.setString(10, q.referenceSolution); ps.setString(11, q.shortExplanation); ps.setString(12, q.hintText)
                ps.setString(13, q.validationSpecJson); ps.setString(14, q.userCode); ps.setString(15, q.validationStatus.name); ps.setString(16, q.lastFeedbackJson)
                ps.setInt(17, q.attemptsCount); ps.setInt(18, if (q.solutionRevealed) 1 else 0); ps.setLong(19, q.updatedAt)
                ps.addBatch()
            }
            ps.executeBatch()
        }
    }

    private fun upsertCodePrepAttempts(conn: Connection, attempts: List<CodePrepAttemptEntity>) {
        if (attempts.isEmpty()) return
        conn.prepareStatement(
            """INSERT INTO code_prep_attempts (id, setId, title, category, language, totalQuestions, passedCount, scorePercentage, timeSpentSeconds, completedAt)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                   setId = excluded.setId,
                   title = excluded.title,
                   category = excluded.category,
                   language = excluded.language,
                   totalQuestions = excluded.totalQuestions,
                   passedCount = excluded.passedCount,
                   scorePercentage = excluded.scorePercentage,
                   timeSpentSeconds = excluded.timeSpentSeconds,
                   completedAt = excluded.completedAt"""
        ).use { ps ->
            for (a in attempts) {
                ps.setString(1, a.id); ps.setString(2, a.setId); ps.setString(3, a.title); ps.setString(4, a.category)
                ps.setString(5, a.language); ps.setInt(6, a.totalQuestions); ps.setInt(7, a.passedCount); ps.setInt(8, a.scorePercentage)
                ps.setInt(9, a.timeSpentSeconds); ps.setLong(10, a.completedAt)
                ps.addBatch()
            }
            ps.executeBatch()
        }
    }

    // ---- Queries ----

    private fun queryStudyPathWithModules(conn: Connection, pathId: String): StudyPathWithModules? {
        val path = conn.prepareStatement("SELECT * FROM study_paths WHERE id = ?").use { ps ->
            ps.setString(1, pathId)
            ps.executeQuery().use { rs -> if (rs.next()) rs.toStudyPath() else null }
        } ?: return null

        val modules = conn.prepareStatement("SELECT * FROM modules WHERE pathId = ? ORDER BY orderIndex ASC").use { ps ->
            ps.setString(1, pathId)
            ps.executeQuery().use { rs ->
                buildList { while (rs.next()) add(rs.toModule()) }
            }
        }
        val chaptersByModule = conn.prepareStatement("SELECT * FROM chapters WHERE pathId = ? ORDER BY orderIndex ASC").use { ps ->
            ps.setString(1, pathId)
            ps.executeQuery().use { rs ->
                buildList { while (rs.next()) add(rs.toChapter()) }
            }
        }.groupBy { it.moduleId }

        return StudyPathWithModules(
            studyPath = path,
            modules = modules.map { mod -> ModuleWithChapters(module = mod, chapters = chaptersByModule[mod.id].orEmpty()) }
        )
    }

    private fun queryAllStudyPathsWithModules(conn: Connection): List<StudyPathWithModules> {
        val paths = conn.prepareStatement("SELECT * FROM study_paths ORDER BY updatedAt DESC").use { ps ->
            ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toStudyPath()) } }
        }
        if (paths.isEmpty()) return emptyList()
        val modulesByPath = conn.prepareStatement("SELECT * FROM modules ORDER BY orderIndex ASC").use { ps ->
            ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toModule()) } }
        }.groupBy { it.pathId }
        val chaptersByModule = conn.prepareStatement("SELECT * FROM chapters ORDER BY orderIndex ASC").use { ps ->
            ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toChapter()) } }
        }.groupBy { it.moduleId }

        return paths.map { p ->
            val mods = modulesByPath[p.id].orEmpty().map { m ->
                ModuleWithChapters(module = m, chapters = chaptersByModule[m.id].orEmpty())
            }
            StudyPathWithModules(studyPath = p, modules = mods)
        }
    }

    private fun queryChapterWithDetails(conn: Connection, chapterId: String): ChapterWithDetails? {
        val chapter = conn.prepareStatement("SELECT * FROM chapters WHERE id = ?").use { ps ->
            ps.setString(1, chapterId)
            ps.executeQuery().use { rs -> if (rs.next()) rs.toChapter() else null }
        } ?: return null

        val revisions = conn.prepareStatement("SELECT * FROM chapter_revisions WHERE chapterId = ? ORDER BY timestamp DESC").use { ps ->
            ps.setString(1, chapterId)
            ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toRevision()) } }
        }
        val qas = conn.prepareStatement("SELECT * FROM chapter_qas WHERE chapterId = ? ORDER BY timestamp ASC").use { ps ->
            ps.setString(1, chapterId)
            ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toQa()) } }
        }
        val outgoing = conn.prepareStatement(
            "SELECT c.* FROM chapters c INNER JOIN chapter_links l ON c.id = l.targetChapterId WHERE l.sourceChapterId = ?"
        ).use { ps ->
            ps.setString(1, chapterId)
            ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toChapter()) } }
        }
        val backlinks = conn.prepareStatement(
            "SELECT c.* FROM chapters c INNER JOIN chapter_links l ON c.id = l.sourceChapterId WHERE l.targetChapterId = ?"
        ).use { ps ->
            ps.setString(1, chapterId)
            ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toChapter()) } }
        }

        return ChapterWithDetails(
            chapter = chapter,
            revisions = revisions,
            qas = qas,
            outgoingChapters = outgoing,
            backlinkChapters = backlinks
        )
    }

    private fun queryStudyPathSummaries(conn: Connection): List<StudyPathSummary> {
        val sql = """
            SELECT s.*,
                   COUNT(DISTINCT m.id) AS totalModules,
                   COUNT(DISTINCT c.id) AS totalChapters,
                   COALESCE(COUNT(DISTINCT CASE WHEN c.status = 'COMPLETED' THEN c.id END), 0) AS completedChapters
            FROM study_paths s
            LEFT JOIN modules m ON m.pathId = s.id
            LEFT JOIN chapters c ON c.pathId = s.id
            GROUP BY s.id
            ORDER BY s.updatedAt DESC
        """.trimIndent()
        return conn.prepareStatement(sql).use { ps ->
            ps.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(
                            StudyPathSummary(
                                studyPath = rs.toStudyPath(),
                                totalModules = rs.getInt("totalModules"),
                                totalChapters = rs.getInt("totalChapters"),
                                completedChapters = rs.getInt("completedChapters")
                            )
                        )
                    }
                }
            }
        }
    }

    // ---- OpenEDRepository Interface Implementations ----

    override fun getAllStudyPathsFlow(): Flow<List<StudyPathWithModules>> = reactiveFlow {
        withConnection { queryAllStudyPathsWithModules(it) }
    }

    override fun getVisibleStudyPathsFlow(): Flow<List<StudyPathWithModules>> =
        getAllStudyPathsFlow().map { paths -> paths.filterNot { it.isExamPrepAnchor } }

    override fun getStudyPathSummariesFlow(): Flow<List<StudyPathSummary>> = reactiveFlow {
        withConnection { queryStudyPathSummaries(it) }
    }

    override fun getVisibleCoursesFlow(): Flow<List<StudyPathSummary>> =
        getStudyPathSummariesFlow().map { paths -> paths.filterNot { it.isExamPrepAnchor } }

    override fun getStudyPathWithModulesFlow(pathId: String): Flow<StudyPathWithModules?> = reactiveFlow {
        withConnection { queryStudyPathWithModules(it, pathId) }
    }

    override suspend fun getStudyPathWithModules(pathId: String): StudyPathWithModules? = withContext(Dispatchers.IO) {
        withConnection { queryStudyPathWithModules(it, pathId) }
    }

    override suspend fun saveStudyPath(path: StudyPathEntity) {
        withContext(Dispatchers.IO) {
            withConnection { upsertStudyPath(it, path) }
            notifyChanged()
        }
    }

    override suspend fun saveStudyPathWithModules(
        path: StudyPathEntity,
        modulesWithChapters: List<Pair<ModuleEntity, List<ChapterEntity>>>
    ) {
        withContext(Dispatchers.IO) {
            withConnection(transactional = true) { conn ->
                upsertStudyPath(conn, path)
                upsertModules(conn, modulesWithChapters.map { it.first })
                upsertChapters(conn, modulesWithChapters.flatMap { it.second })
            }
            notifyChanged()
        }
    }

    override suspend fun appendModulesWithChapters(
        pathId: String,
        modulesWithChapters: List<Pair<ModuleEntity, List<ChapterEntity>>>
    ) {
        withContext(Dispatchers.IO) {
            withConnection(transactional = true) { conn ->
                upsertModules(conn, modulesWithChapters.map { it.first })
                upsertChapters(conn, modulesWithChapters.flatMap { it.second })
            }
            recalculatePathProgress(pathId)
            notifyChanged()
        }
    }

    override suspend fun resolveOrCreateExamPrepPath(courseName: String): String {
        val trimmed = courseName.trim()
        require(trimmed.isNotBlank()) { "Course name must not be blank" }
        var createdNew = false
        val resolvedId = withContext(Dispatchers.IO) {
            withConnection(transactional = true) { conn ->
                val existing = findMatchingPath(trimmed, queryStudyPathSummaries(conn))
                if (existing != null) {
                    return@withConnection existing.studyPath.id
                }
                val newId = UUID.randomUUID().toString()
                val now = System.currentTimeMillis()
                conn.prepareStatement(
                    """INSERT INTO study_paths (id, title, topic, userLevel, learningGoalsJson, createdAt, updatedAt, progress, customPrompt, domain)
                       VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                       ON CONFLICT(id) DO NOTHING"""
                ).use { ps ->
                    ps.setString(1, newId)
                    ps.setString(2, trimmed)
                    ps.setString(3, trimmed)
                    ps.setString(4, StudyPathEntity.LEVEL_EXAM_PREP)
                    ps.setString(5, "[]")
                    ps.setLong(6, now)
                    ps.setLong(7, now)
                    ps.setFloat(8, 0.0f)
                    ps.setString(9, "")
                    ps.setString(10, AcademicDomainClassifier.detectAcademicDomain(topic = trimmed, courseTitle = trimmed).name)
                    createdNew = ps.executeUpdate() > 0
                }
                newId
            }
        }
        if (createdNew) notifyChanged()
        return resolvedId
    }

    override suspend fun promoteStudyPathWithModules(
        pathId: String,
        promotedUserLevel: String,
        learningGoalsJson: String,
        modulesWithChapters: List<Pair<ModuleEntity, List<ChapterEntity>>>,
        promotedDomain: String?
    ) {
        withContext(Dispatchers.IO) {
            withConnection(transactional = true) { conn ->
                val existing = conn.prepareStatement("SELECT * FROM study_paths WHERE id = ?").use { ps ->
                    ps.setString(1, pathId)
                    ps.executeQuery().use { rs -> if (rs.next()) rs.toStudyPath() else null }
                }
                if (existing != null) {
                    val resolvedDomain = promotedDomain?.takeIf { it.isNotBlank() }
                        ?: existing.domain.takeIf { it.isNotBlank() }
                        ?: AcademicDomainClassifier.detectAcademicDomain(
                            topic = existing.topic,
                            courseTitle = existing.title
                        ).name
                    upsertStudyPath(
                        conn,
                        existing.copy(
                            userLevel = promotedUserLevel,
                            learningGoalsJson = if (existing.learningGoalsJson == "[]" || existing.learningGoalsJson.isBlank()) {
                                learningGoalsJson
                            } else {
                                existing.learningGoalsJson
                            },
                            updatedAt = System.currentTimeMillis(),
                            domain = resolvedDomain
                        )
                    )
                }
                upsertModules(conn, modulesWithChapters.map { it.first })
                upsertChapters(conn, modulesWithChapters.flatMap { it.second })
            }
            recalculatePathProgress(pathId)
            notifyChanged()
        }
    }

    override suspend fun deleteStudyPath(pathId: String) {
        withContext(Dispatchers.IO) {
            withConnection(transactional = true) { conn ->
                conn.prepareStatement("DELETE FROM study_paths WHERE id = ?").use { ps ->
                    ps.setString(1, pathId)
                    ps.executeUpdate()
                }
                upsertTombstone(conn, SyncTombstoneEntity(entityType = "STUDY_PATH", entityId = pathId, deletedAt = System.currentTimeMillis()))
            }
            notifyChanged()
        }
    }

    override fun getChapterWithDetailsFlow(chapterId: String): Flow<ChapterWithDetails?> = reactiveFlow {
        withConnection { queryChapterWithDetails(it, chapterId) }
    }

    override suspend fun getChapterWithDetails(chapterId: String): ChapterWithDetails? = withContext(Dispatchers.IO) {
        withConnection { queryChapterWithDetails(it, chapterId) }
    }

    override suspend fun getChapter(chapterId: String): ChapterEntity? = withContext(Dispatchers.IO) {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM chapters WHERE id = ?").use { ps ->
                ps.setString(1, chapterId)
                ps.executeQuery().use { rs -> if (rs.next()) rs.toChapter() else null }
            }
        }
    }

    override suspend fun updateChapterContent(chapterId: String, content: String, status: ChapterStatus) {
        withContext(Dispatchers.IO) {
            val pathId = withConnection { conn ->
                val now = System.currentTimeMillis()
                conn.prepareStatement("UPDATE chapters SET markdownContent = ?, status = ?, updatedAt = ? WHERE id = ?").use { ps ->
                    ps.setString(1, content); ps.setString(2, status.name); ps.setLong(3, now); ps.setString(4, chapterId)
                    ps.executeUpdate()
                }
                conn.prepareStatement("SELECT pathId FROM chapters WHERE id = ?").use { ps ->
                    ps.setString(1, chapterId)
                    ps.executeQuery().use { rs -> if (rs.next()) rs.getString("pathId") else null }
                }
            }
            syncChapterLinks(chapterId, content)
            if (pathId != null) recalculatePathProgress(pathId)
            notifyChanged()
        }
    }

    override suspend fun updateChapterStatus(chapterId: String, status: ChapterStatus) {
        withContext(Dispatchers.IO) {
            val pathId = withConnection { conn ->
                val now = System.currentTimeMillis()
                conn.prepareStatement("UPDATE chapters SET status = ?, updatedAt = ? WHERE id = ?").use { ps ->
                    ps.setString(1, status.name); ps.setLong(2, now); ps.setString(3, chapterId)
                    ps.executeUpdate()
                }
                conn.prepareStatement("SELECT pathId FROM chapters WHERE id = ?").use { ps ->
                    ps.setString(1, chapterId)
                    ps.executeQuery().use { rs -> if (rs.next()) rs.getString("pathId") else null }
                }
            }
            if (pathId != null) recalculatePathProgress(pathId)
            notifyChanged()
        }
    }

    override suspend fun addChapterRevision(chapterId: String, previousMarkdown: String, changeReason: String): ChapterRevisionEntity {
        return withContext(Dispatchers.IO) {
            val rev = ChapterRevisionEntity(
                id = UUID.randomUUID().toString(),
                chapterId = chapterId,
                previousMarkdown = previousMarkdown,
                changeReason = changeReason,
                timestamp = System.currentTimeMillis()
            )
            withConnection { upsertRevisions(it, listOf(rev)) }
            notifyChanged()
            rev
        }
    }

    override suspend fun addChapterQa(chapterId: String, userQuestion: String, aiAnswer: String): ChapterQaEntity {
        return withContext(Dispatchers.IO) {
            val qa = ChapterQaEntity(
                id = UUID.randomUUID().toString(),
                chapterId = chapterId,
                userQuestion = userQuestion,
                aiAnswer = aiAnswer,
                isMergedIntoContent = false,
                timestamp = System.currentTimeMillis()
            )
            withConnection { upsertQas(it, listOf(qa)) }
            notifyChanged()
            qa
        }
    }

    override suspend fun markQaAsMerged(qaId: String, isMerged: Boolean) {
        withContext(Dispatchers.IO) {
            withConnection { conn ->
                conn.prepareStatement("UPDATE chapter_qas SET isMergedIntoContent = ? WHERE id = ?").use { ps ->
                    ps.setInt(1, if (isMerged) 1 else 0); ps.setString(2, qaId); ps.executeUpdate()
                }
            }
            notifyChanged()
        }
    }

    override suspend fun syncChapterLinks(chapterId: String, content: String) {
        withContext(Dispatchers.IO) {
            val regex = Regex("""\[\[(.*?)\]\]""")
            val titles = regex.findAll(content).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.distinct().toList()
            withConnection(transactional = true) { conn ->
                val refs = mutableListOf<ChapterLinkCrossRef>()
                for (title in titles) {
                    val target = conn.prepareStatement("SELECT id FROM chapters WHERE LOWER(title) = LOWER(?) LIMIT 1").use { ps ->
                        ps.setString(1, title)
                        ps.executeQuery().use { rs -> if (rs.next()) rs.getString("id") else null }
                    }
                    if (target != null && target != chapterId) {
                        refs.add(ChapterLinkCrossRef(sourceChapterId = chapterId, targetChapterId = target, anchorText = title))
                    }
                }
                conn.prepareStatement("DELETE FROM chapter_links WHERE sourceChapterId = ?").use { ps ->
                    ps.setString(1, chapterId); ps.executeUpdate()
                }
                upsertLinks(conn, refs.distinctBy { it.targetChapterId })
            }
            notifyChanged()
        }
    }

    override suspend fun findChapterByTitle(title: String): ChapterEntity? = withContext(Dispatchers.IO) {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM chapters WHERE LOWER(title) = LOWER(?) LIMIT 1").use { ps ->
                ps.setString(1, title.trim())
                ps.executeQuery().use { rs -> if (rs.next()) rs.toChapter() else null }
            }
        }
    }

    override suspend fun createTangentChapter(sourceChapterId: String, tangentTitle: String): ChapterEntity = withContext(Dispatchers.IO) {
        val created = withConnection(transactional = true) { conn ->
            val source = conn.prepareStatement("SELECT * FROM chapters WHERE id = ?").use { ps ->
                ps.setString(1, sourceChapterId)
                ps.executeQuery().use { rs -> if (rs.next()) rs.toChapter() else null }
            } ?: error("Source chapter not found")
            val maxOrder = conn.prepareStatement("SELECT COALESCE(MAX(orderIndex), ?) FROM chapters WHERE moduleId = ?").use { ps ->
                ps.setInt(1, source.orderIndex); ps.setString(2, source.moduleId)
                ps.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else source.orderIndex }
            }
            val now = System.currentTimeMillis()
            val tangent = ChapterEntity(
                id = UUID.randomUUID().toString(),
                moduleId = source.moduleId,
                pathId = source.pathId,
                title = tangentTitle.trim(),
                orderIndex = maxOrder + 1,
                markdownContent = "",
                summary = "Tangent deep-dive exploring $tangentTitle branching from '${source.title}'",
                status = ChapterStatus.PENDING,
                createdAt = now,
                updatedAt = now
            )
            upsertChapters(conn, listOf(tangent))
            upsertLinks(conn, listOf(
                ChapterLinkCrossRef(sourceChapterId, tangent.id, tangentTitle),
                ChapterLinkCrossRef(tangent.id, sourceChapterId, source.title)
            ))
            tangent
        }
        recalculatePathProgress(created.pathId)
        notifyChanged()
        created
    }

    override suspend fun recalculatePathProgress(pathId: String) {
        withContext(Dispatchers.IO) {
            withConnection { conn ->
                val statuses = conn.prepareStatement("SELECT status FROM chapters WHERE pathId = ?").use { ps ->
                    ps.setString(1, pathId)
                    ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.getString("status")) } }
                }
                if (statuses.isNotEmpty()) {
                    val completed = statuses.count { it == ChapterStatus.COMPLETED.name }
                    val progress = completed.toFloat() / statuses.size.toFloat()
                    conn.prepareStatement("UPDATE study_paths SET progress = ?, updatedAt = ? WHERE id = ?").use { ps ->
                        ps.setFloat(1, progress); ps.setLong(2, System.currentTimeMillis()); ps.setString(3, pathId)
                        ps.executeUpdate()
                    }
                }
            }
            notifyChanged()
        }
    }

    override suspend fun search(query: String): List<SearchResultItem> {
        if (query.isBlank()) return emptyList()
        return withContext(Dispatchers.IO) {
            withConnection { conn ->
                val results = mutableListOf<SearchResultItem>()
                val paths = conn.prepareStatement("SELECT id, title FROM study_paths").use { ps ->
                    ps.executeQuery().use { rs ->
                        buildMap { while (rs.next()) put(rs.getString("id"), rs.getString("title")) }
                    }
                }
                val like = "%${query.trim()}%"

                conn.prepareStatement(
                    "SELECT * FROM chapters WHERE title LIKE ? OR markdownContent LIKE ? OR summary LIKE ?"
                ).use { ps ->
                    ps.setString(1, like); ps.setString(2, like); ps.setString(3, like)
                    ps.executeQuery().use { rs ->
                        while (rs.next()) {
                            val ch = rs.toChapter()
                            val snippet = if (ch.markdownContent.isNotBlank()) extractSnippet(ch.markdownContent, query) else ch.summary.ifBlank { "Unwritten chapter" }
                            results.add(SearchResultItem(ch.id, ch.pathId, ch.id, ch.title, paths[ch.pathId] ?: "Unknown Course", snippet, SearchResultType.CHAPTER, ch.updatedAt))
                        }
                    }
                }

                conn.prepareStatement(
                    "SELECT r.*, c.pathId, c.title AS chapterTitle FROM chapter_revisions r INNER JOIN chapters c ON r.chapterId = c.id WHERE r.changeReason LIKE ? OR r.previousMarkdown LIKE ?"
                ).use { ps ->
                    ps.setString(1, like); ps.setString(2, like)
                    ps.executeQuery().use { rs ->
                        while (rs.next()) {
                            val rev = rs.toRevision()
                            val pId = rs.getString("pathId")
                            val cTitle = rs.getString("chapterTitle")
                            results.add(SearchResultItem(rev.id, pId, rev.chapterId, cTitle, paths[pId] ?: "Unknown Course", "Edit Note: ${rev.changeReason} | ${extractSnippet(rev.previousMarkdown, query)}", SearchResultType.REVISION_NOTE, rev.timestamp))
                        }
                    }
                }

                conn.prepareStatement(
                    "SELECT q.*, c.pathId, c.title AS chapterTitle FROM chapter_qas q INNER JOIN chapters c ON q.chapterId = c.id WHERE q.userQuestion LIKE ? OR q.aiAnswer LIKE ?"
                ).use { ps ->
                    ps.setString(1, like); ps.setString(2, like)
                    ps.executeQuery().use { rs ->
                        while (rs.next()) {
                            val qa = rs.toQa()
                            val pId = rs.getString("pathId")
                            val cTitle = rs.getString("chapterTitle")
                            results.add(SearchResultItem(qa.id, pId, qa.chapterId, cTitle, paths[pId] ?: "Unknown Course", "Q: ${qa.userQuestion}\nA: ${extractSnippet(qa.aiAnswer, query)}", SearchResultType.QA_THREAD, qa.timestamp))
                        }
                    }
                }

                results.sortedByDescending { it.timestamp }
            }
        }
    }

    private fun extractSnippet(text: String, query: String, maxLength: Int = 160): String {
        val index = text.indexOf(query, ignoreCase = true)
        if (index == -1) return text.take(maxLength).replace("\n", " ") + if (text.length > maxLength) "..." else ""
        val start = (index - 40).coerceAtLeast(0)
        val end = (index + query.length + 80).coerceAtMost(text.length)
        return (if (start > 0) "..." else "") + text.substring(start, end).replace("\n", " ") + (if (end < text.length) "..." else "")
    }

    // ---- Mastery / Feynman ----

    override fun getMasteryQuizzesFlow(chapterId: String): Flow<List<MasteryQuizEntity>> = reactiveFlow {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM mastery_quizzes WHERE chapterId = ? ORDER BY timestamp DESC").use { ps ->
                ps.setString(1, chapterId)
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toMasteryQuiz()) } }
            }
        }
    }

    override suspend fun saveMasteryQuiz(quiz: MasteryQuizEntity) {
        withContext(Dispatchers.IO) {
            withConnection { upsertMasteryQuizzes(it, listOf(quiz)) }
            notifyChanged()
        }
    }

    override suspend fun getAllQuizzes(): List<MasteryQuizEntity> = withContext(Dispatchers.IO) {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM mastery_quizzes").use { ps ->
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toMasteryQuiz()) } }
            }
        }
    }

    // ---- Adaptive Learning ----

    override fun getObjectivesForChapterFlow(chapterId: String): Flow<List<LearningObjectiveEntity>> = reactiveFlow {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM learning_objectives WHERE chapterId = ?").use { ps ->
                ps.setString(1, chapterId)
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toObjective()) } }
            }
        }
    }

    override suspend fun saveObjectives(objectives: List<LearningObjectiveEntity>) {
        withContext(Dispatchers.IO) {
            withConnection(transactional = true) { upsertObjectives(it, objectives) }
            notifyChanged()
        }
    }

    override suspend fun updateObjective(objective: LearningObjectiveEntity) {
        withContext(Dispatchers.IO) {
            withConnection { upsertObjectives(it, listOf(objective)) }
            notifyChanged()
        }
    }

    override fun getWeakObjectivesFlow(): Flow<List<LearningObjectiveEntity>> = reactiveFlow {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM learning_objectives WHERE status = 'NEEDS_REMEDIAL' OR masteryScore < 60").use { ps ->
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toObjective()) } }
            }
        }
    }

    override suspend fun recordMistake(mistake: MistakeRecordEntity) {
        withContext(Dispatchers.IO) {
            withConnection { conn ->
                val existing = conn.prepareStatement("SELECT * FROM mistake_records WHERE chapterId = ? AND conceptKey = ? LIMIT 1").use { ps ->
                    ps.setString(1, mistake.chapterId); ps.setString(2, mistake.conceptKey)
                    ps.executeQuery().use { rs -> if (rs.next()) rs.toMistake() else null }
                }
                if (existing != null) {
                    upsertMistake(
                        conn,
                        existing.copy(
                            failureCount = existing.failureCount + 1,
                            timestamp = System.currentTimeMillis(),
                            userSelectedAnswer = mistake.userSelectedAnswer,
                            questionPrompt = mistake.questionPrompt
                        )
                    )
                } else {
                    upsertMistake(conn, mistake)
                }
            }
            notifyChanged()
        }
    }

    override suspend fun getMistakesForChapter(chapterId: String): List<MistakeRecordEntity> = withContext(Dispatchers.IO) {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM mistake_records WHERE chapterId = ? ORDER BY failureCount DESC").use { ps ->
                ps.setString(1, chapterId)
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toMistake()) } }
            }
        }
    }

    override fun getMistakesForPathFlow(pathId: String): Flow<List<MistakeRecordEntity>> = reactiveFlow {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM mistake_records WHERE pathId = ? ORDER BY failureCount DESC, timestamp DESC").use { ps ->
                ps.setString(1, pathId)
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toMistake()) } }
            }
        }
    }

    override suspend fun saveRemedialLesson(lesson: RemedialLessonEntity) {
        withContext(Dispatchers.IO) {
            withConnection { upsertRemedial(it, lesson) }
            notifyChanged()
        }
    }

    override fun getRemedialLessonsForChapterFlow(chapterId: String): Flow<List<RemedialLessonEntity>> = reactiveFlow {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM remedial_lessons WHERE chapterId = ? ORDER BY createdAt DESC").use { ps ->
                ps.setString(1, chapterId)
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toRemedial()) } }
            }
        }
    }

    override fun getPendingRemedialLessonsFlow(): Flow<List<RemedialLessonEntity>> = reactiveFlow {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM remedial_lessons WHERE isCompleted = 0 ORDER BY createdAt DESC").use { ps ->
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toRemedial()) } }
            }
        }
    }

    override suspend fun markRemedialLessonCompleted(lessonId: String) {
        withContext(Dispatchers.IO) {
            withConnection { conn ->
                conn.prepareStatement("UPDATE remedial_lessons SET isCompleted = 1 WHERE id = ?").use { ps ->
                    ps.setString(1, lessonId); ps.executeUpdate()
                }
            }
            notifyChanged()
        }
    }

    // ---- Documents ----

    override fun getAllDocumentsFlow(): Flow<List<DocumentEntity>> = reactiveFlow {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM documents ORDER BY createdAt DESC").use { ps ->
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toDocument()) } }
            }
        }
    }

    override suspend fun getDocumentById(id: String): DocumentEntity? = withContext(Dispatchers.IO) {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM documents WHERE id = ?").use { ps ->
                ps.setString(1, id)
                ps.executeQuery().use { rs -> if (rs.next()) rs.toDocument() else null }
            }
        }
    }

    override suspend fun saveDocumentWithChunks(doc: DocumentEntity, chunks: List<DocumentChunkEntity>) {
        withContext(Dispatchers.IO) {
            withConnection(transactional = true) { conn ->
                upsertDocument(conn, doc)
                upsertDocumentChunks(conn, chunks)
            }
            notifyChanged()
        }
    }

    override suspend fun getChunksForDocument(documentId: String): List<DocumentChunkEntity> = withContext(Dispatchers.IO) {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM document_chunks WHERE documentId = ? ORDER BY chunkIndex ASC").use { ps ->
                ps.setString(1, documentId)
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toDocumentChunk()) } }
            }
        }
    }

    override suspend fun getChunksForDocuments(documentIds: List<String>): List<DocumentChunkEntity> {
        if (documentIds.isEmpty()) return emptyList()
        return withContext(Dispatchers.IO) {
            withConnection { conn ->
                val placeholders = documentIds.joinToString(",") { "?" }
                conn.prepareStatement("SELECT * FROM document_chunks WHERE documentId IN ($placeholders) ORDER BY chunkIndex ASC").use { ps ->
                    documentIds.forEachIndexed { i, id -> ps.setString(i + 1, id) }
                    ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toDocumentChunk()) } }
                }
            }
        }
    }

    override suspend fun searchDocumentChunks(query: String, limit: Int): List<DocumentChunkEntity> = withContext(Dispatchers.IO) {
        withConnection { conn ->
            val like = "%${query.trim()}%"
            conn.prepareStatement("SELECT * FROM document_chunks WHERE rawText LIKE ? OR sectionTitle LIKE ? OR keywords LIKE ? LIMIT ?").use { ps ->
                ps.setString(1, like); ps.setString(2, like); ps.setString(3, like); ps.setInt(4, limit)
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toDocumentChunk()) } }
            }
        }
    }

    override suspend fun deleteDocument(documentId: String) {
        withContext(Dispatchers.IO) {
            withConnection(transactional = true) { conn ->
                conn.prepareStatement("DELETE FROM document_chunks WHERE documentId = ?").use { ps -> ps.setString(1, documentId); ps.executeUpdate() }
                conn.prepareStatement("DELETE FROM documents WHERE id = ?").use { ps -> ps.setString(1, documentId); ps.executeUpdate() }
                upsertTombstone(conn, SyncTombstoneEntity(entityType = "DOCUMENT", entityId = documentId, deletedAt = System.currentTimeMillis()))
            }
            notifyChanged()
        }
    }

    // ---- Sync Tombstones ----

    override suspend fun getAllTombstones(): List<SyncTombstoneEntity> = withContext(Dispatchers.IO) {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM sync_tombstones").use { ps ->
                ps.executeQuery().use { rs ->
                    buildList {
                        while (rs.next()) {
                            add(SyncTombstoneEntity(rs.getString("id"), rs.getString("entityType"), rs.getString("entityId"), rs.getLong("deletedAt")))
                        }
                    }
                }
            }
        }
    }

    override suspend fun recordTombstone(entityType: String, entityId: String) {
        withContext(Dispatchers.IO) {
            withConnection { upsertTombstone(it, SyncTombstoneEntity(entityType = entityType, entityId = entityId, deletedAt = System.currentTimeMillis())) }
            notifyChanged()
        }
    }

    // ---- Knowledge Graph ----

    override suspend fun getAllChapterLinkNodes(): List<ChapterLinkNode> = withContext(Dispatchers.IO) {
        withConnection { conn ->
            val allChapters = conn.prepareStatement("SELECT * FROM chapters").use { ps ->
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toChapter()) } }
            }
            val linksBySource = conn.prepareStatement("SELECT sourceChapterId, targetChapterId FROM chapter_links").use { ps ->
                ps.executeQuery().use { rs ->
                    buildList { while (rs.next()) add(rs.getString("sourceChapterId") to rs.getString("targetChapterId")) }
                }
            }.groupBy({ it.first }, { it.second })

            allChapters.map { ch ->
                ChapterLinkNode(ch.id, ch.title, ch.pathId, ch.status, linksBySource[ch.id].orEmpty())
            }
        }
    }

    // ---- Exam Prep & Mock Tests ----

    override fun getAllMockTestsFlow(): Flow<List<MockTestEntity>> = reactiveFlow {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM mock_tests ORDER BY createdAt DESC").use { ps ->
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toMockTest()) } }
            }
        }
    }

    override fun getMockTestsForPathFlow(pathId: String): Flow<List<MockTestEntity>> = reactiveFlow {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM mock_tests WHERE pathId = ? ORDER BY createdAt DESC").use { ps ->
                ps.setString(1, pathId)
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toMockTest()) } }
            }
        }
    }

    override suspend fun getMockTestById(id: String): MockTestEntity? = withContext(Dispatchers.IO) {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM mock_tests WHERE id = ? LIMIT 1").use { ps ->
                ps.setString(1, id)
                ps.executeQuery().use { rs -> if (rs.next()) rs.toMockTest() else null }
            }
        }
    }

    override suspend fun getQuestionsForTest(testId: String): List<MockTestQuestionEntity> = withContext(Dispatchers.IO) {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM mock_test_questions WHERE testId = ? ORDER BY questionIndex ASC").use { ps ->
                ps.setString(1, testId)
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toMockTestQuestion()) } }
            }
        }
    }

    override suspend fun getQuestionsForPath(pathId: String): List<MockTestQuestionEntity> = withContext(Dispatchers.IO) {
        withConnection { conn ->
            conn.prepareStatement(
                "SELECT q.* FROM mock_test_questions q INNER JOIN mock_tests t ON q.testId = t.id WHERE t.pathId = ? ORDER BY t.createdAt DESC, q.questionIndex ASC"
            ).use { ps ->
                ps.setString(1, pathId)
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toMockTestQuestion()) } }
            }
        }
    }

    private fun queryMockTestWithQuestions(conn: Connection, id: String): MockTestWithQuestions? {
        val test = conn.prepareStatement("SELECT * FROM mock_tests WHERE id = ? LIMIT 1").use { ps ->
            ps.setString(1, id)
            ps.executeQuery().use { rs -> if (rs.next()) rs.toMockTest() else null }
        } ?: return null
        val questions = conn.prepareStatement("SELECT * FROM mock_test_questions WHERE testId = ? ORDER BY questionIndex ASC").use { ps ->
            ps.setString(1, id)
            ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toMockTestQuestion()) } }
        }
        return MockTestWithQuestions(test = test, questions = questions)
    }

    override suspend fun getMockTestWithQuestions(id: String): MockTestWithQuestions? = withContext(Dispatchers.IO) {
        withConnection { queryMockTestWithQuestions(it, id) }
    }

    override fun getMockTestWithQuestionsFlow(id: String): Flow<MockTestWithQuestions?> = reactiveFlow {
        withConnection { queryMockTestWithQuestions(it, id) }
    }

    override fun getMockTestQuestionCountsFlow(): Flow<Map<String, Int>> = reactiveFlow {
        withConnection { conn ->
            conn.prepareStatement("SELECT testId, COUNT(*) AS cnt FROM mock_test_questions GROUP BY testId").use { ps ->
                ps.executeQuery().use { rs ->
                    buildMap {
                        while (rs.next()) {
                            put(rs.getString("testId"), rs.getInt("cnt"))
                        }
                    }
                }
            }
        }
    }

    override suspend fun upsertMockTestHeader(test: MockTestEntity) {
        withContext(Dispatchers.IO) {
            withConnection { upsertMockTest(it, test) }
            notifyChanged()
        }
    }

    override suspend fun markStaleGeneratingMockTestsPartial(activeTestIds: Set<String>) {
        var changed = false
        withContext(Dispatchers.IO) {
            withConnection(transactional = true) { conn ->
                data class CandidateRow(
                    val id: String,
                    val status: String,
                    val totalQuestions: Int,
                    val totalAnswered: Int,
                    val timeSpentSeconds: Int,
                    val savedCount: Int
                )
                val candidates = conn.prepareStatement(
                    """SELECT t.id, t.status, t.totalQuestions, t.totalAnswered, t.timeSpentSeconds, COUNT(q.id) AS savedCount
                       FROM mock_tests t
                       LEFT JOIN mock_test_questions q ON q.testId = t.id
                       WHERE t.status IN (?, ?)
                       GROUP BY t.id"""
                ).use { ps ->
                    ps.setString(1, MockTestStatus.GENERATING.name)
                    ps.setString(2, MockTestStatus.PARTIAL.name)
                    ps.executeQuery().use { rs ->
                        buildList {
                            while (rs.next()) {
                                val id = rs.getString("id")
                                if (id !in activeTestIds) {
                                    add(
                                        CandidateRow(
                                            id = id,
                                            status = rs.getString("status"),
                                            totalQuestions = rs.getInt("totalQuestions"),
                                            totalAnswered = rs.getInt("totalAnswered"),
                                            timeSpentSeconds = rs.getInt("timeSpentSeconds"),
                                            savedCount = rs.getInt("savedCount")
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
                val updates = candidates.mapNotNull { row ->
                    when {
                        row.totalQuestions > 0 && row.savedCount >= row.totalQuestions -> {
                            val healed = if (row.totalAnswered > 0 || row.timeSpentSeconds > 0) {
                                MockTestStatus.IN_PROGRESS.name
                            } else {
                                MockTestStatus.NOT_STARTED.name
                            }
                            row.id to healed
                        }
                        row.status == MockTestStatus.GENERATING.name -> {
                            row.id to MockTestStatus.PARTIAL.name
                        }
                        else -> null
                    }
                }
                if (updates.isNotEmpty()) {
                    conn.prepareStatement("UPDATE mock_tests SET status = ? WHERE id = ?").use { ps ->
                        for ((id, newStatus) in updates) {
                            ps.setString(1, newStatus)
                            ps.setString(2, id)
                            ps.addBatch()
                        }
                        ps.executeBatch()
                    }
                    changed = true
                }
            }
            if (changed) notifyChanged()
        }
    }

    override suspend fun appendMockTestQuestions(questions: List<MockTestQuestionEntity>) {
        if (questions.isEmpty()) return
        withContext(Dispatchers.IO) {
            withConnection(transactional = true) { conn ->
                upsertMockTestQuestions(conn, questions)
            }
            notifyChanged()
        }
    }

    override suspend fun deleteQuestionsForTest(testId: String) {
        withContext(Dispatchers.IO) {
            withConnection { conn ->
                conn.prepareStatement("DELETE FROM mock_test_questions WHERE testId = ?").use { ps ->
                    ps.setString(1, testId)
                    ps.executeUpdate()
                }
            }
            notifyChanged()
        }
    }

    override suspend fun saveMockTestPrompt(prompt: MockTestPromptEntity) {
        withContext(Dispatchers.IO) {
            withConnection { conn -> upsertMockTestPrompts(conn, listOf(prompt)) }
            // Intentionally skip notifyChanged() so batch generation never triggers list UI recompositions.
        }
    }

    override suspend fun getPromptsForTest(testId: String): List<MockTestPromptEntity> = withContext(Dispatchers.IO) {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM mock_test_prompts WHERE testId = ? ORDER BY batchNumber ASC").use { ps ->
                ps.setString(1, testId)
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toMockTestPrompt()) } }
            }
        }
    }

    override suspend fun deletePromptsForTest(testId: String) {
        withContext(Dispatchers.IO) {
            withConnection { conn ->
                conn.prepareStatement("DELETE FROM mock_test_prompts WHERE testId = ?").use { ps ->
                    ps.setString(1, testId)
                    ps.executeUpdate()
                }
            }
        }
    }

    override suspend fun saveMockTestWithQuestions(test: MockTestEntity, questions: List<MockTestQuestionEntity>) {
        withContext(Dispatchers.IO) {
            withConnection(transactional = true) { conn ->
                upsertMockTest(conn, test)
                if (questions.isNotEmpty()) {
                    conn.prepareStatement("DELETE FROM mock_test_questions WHERE testId = ?").use { ps ->
                        ps.setString(1, test.id)
                        ps.executeUpdate()
                    }
                    upsertMockTestQuestions(conn, questions)
                }
            }
            notifyChanged()
        }
    }

    override suspend fun updateMockTest(test: MockTestEntity) {
        withContext(Dispatchers.IO) {
            withConnection { upsertMockTest(it, test) }
            notifyChanged()
        }
    }

    override suspend fun answerMockTestQuestion(
        questionId: String,
        selectedOptionIndex: Int,
        userSelectedAnswers: List<String>
    ) {
        withContext(Dispatchers.IO) {
            withConnection { conn ->
                conn.prepareStatement("UPDATE mock_test_questions SET userSelectedOption = ?, userSelectedAnswers = ? WHERE id = ?").use { ps ->
                    ps.setInt(1, selectedOptionIndex)
                    ps.setString(2, Json.encodeToString(userSelectedAnswers))
                    ps.setString(3, questionId)
                    ps.executeUpdate()
                }
            }
            notifyChanged()
        }
    }

    override suspend fun resetMockTestQuestions(testId: String) {
        withContext(Dispatchers.IO) {
            withConnection { conn ->
                conn.prepareStatement("UPDATE mock_test_questions SET userSelectedOption = -1, userSelectedAnswers = '[]', isFlagged = 0, timeSpentSeconds = 0, isVisited = 0 WHERE testId = ?").use { ps ->
                    ps.setString(1, testId); ps.executeUpdate()
                }
            }
            notifyChanged()
        }
    }

    override suspend fun toggleQuestionFlag(questionId: String, isFlagged: Boolean) {
        withContext(Dispatchers.IO) {
            withConnection { conn ->
                conn.prepareStatement("UPDATE mock_test_questions SET isFlagged = ? WHERE id = ?").use { ps ->
                    ps.setInt(1, if (isFlagged) 1 else 0); ps.setString(2, questionId); ps.executeUpdate()
                }
            }
            notifyChanged()
        }
    }

    override suspend fun updateQuestionTimingAndVisit(questionId: String, timeSpentSeconds: Int, isVisited: Boolean) {
        withContext(Dispatchers.IO) {
            withConnection { conn ->
                conn.prepareStatement("UPDATE mock_test_questions SET timeSpentSeconds = ?, isVisited = ? WHERE id = ?").use { ps ->
                    ps.setInt(1, timeSpentSeconds)
                    ps.setInt(2, if (isVisited) 1 else 0)
                    ps.setString(3, questionId)
                    ps.executeUpdate()
                }
            }
        }
    }

    override suspend fun replaceMockTestQuestion(question: MockTestQuestionEntity) {
        withContext(Dispatchers.IO) {
            withConnection { conn -> upsertMockTestQuestions(conn, listOf(question)) }
            notifyChanged()
        }
    }

    override suspend fun recordMockTestAttempt(attempt: MockTestAttemptEntity) {
        withContext(Dispatchers.IO) {
            withConnection { conn -> upsertMockTestAttempts(conn, listOf(attempt)) }
            notifyChanged()
        }
    }

    override fun getAllMockTestAttemptsFlow(): Flow<List<MockTestAttemptEntity>> = reactiveFlow {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM mock_test_attempts ORDER BY completedAt DESC").use { ps ->
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toMockTestAttempt()) } }
            }
        }
    }

    override fun getMockTestAttemptsForPathFlow(pathId: String): Flow<List<MockTestAttemptEntity>> = reactiveFlow {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM mock_test_attempts WHERE pathId = ? ORDER BY completedAt DESC").use { ps ->
                ps.setString(1, pathId)
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toMockTestAttempt()) } }
            }
        }
    }

    override fun getMockTestAttemptsForTestFlow(testId: String): Flow<List<MockTestAttemptEntity>> = reactiveFlow {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM mock_test_attempts WHERE testId = ? ORDER BY completedAt DESC").use { ps ->
                ps.setString(1, testId)
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toMockTestAttempt()) } }
            }
        }
    }

    override suspend fun recordAiUsageLog(log: AiUsageLogEntity) {
        withContext(Dispatchers.IO) {
            withConnection { conn -> upsertAiUsageLogs(conn, listOf(log)) }
            notifyChanged()
        }
    }

    override fun getAllAiUsageLogsFlow(): Flow<List<AiUsageLogEntity>> = reactiveFlow {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM ai_usage_logs ORDER BY timestamp DESC").use { ps ->
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toAiUsageLog()) } }
            }
        }
    }

    override fun getAiUsageLogsForTestFlow(testId: String): Flow<List<AiUsageLogEntity>> = reactiveFlow {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM ai_usage_logs WHERE testId = ? ORDER BY timestamp DESC").use { ps ->
                ps.setString(1, testId)
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toAiUsageLog()) } }
            }
        }
    }

    override suspend fun clearAiUsageLogs() {
        withContext(Dispatchers.IO) {
            withConnection { conn ->
                conn.createStatement().use { it.executeUpdate("DELETE FROM ai_usage_logs") }
            }
            notifyChanged()
        }
    }

    override fun getAllExamPlansFlow(): Flow<List<ExamPlanEntity>> = reactiveFlow {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM exam_plans ORDER BY targetExamDateMillis ASC").use { ps ->
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toExamPlan()) } }
            }
        }
    }

    override suspend fun getAllExamPlans(): List<ExamPlanEntity> = withContext(Dispatchers.IO) {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM exam_plans ORDER BY targetExamDateMillis ASC").use { ps ->
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toExamPlan()) } }
            }
        }
    }

    override suspend fun getExamPlanById(id: String): ExamPlanEntity? = withContext(Dispatchers.IO) {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM exam_plans WHERE id = ? LIMIT 1").use { ps ->
                ps.setString(1, id)
                ps.executeQuery().use { rs -> if (rs.next()) rs.toExamPlan() else null }
            }
        }
    }

    override suspend fun saveExamPlanWithTasks(plan: ExamPlanEntity, tasks: List<StudyPlanTaskEntity>) {
        withContext(Dispatchers.IO) {
            withConnection(transactional = true) { conn ->
                upsertExamPlans(conn, listOf(plan))
                conn.prepareStatement("DELETE FROM study_plan_tasks WHERE planId = ?").use { ps ->
                    ps.setString(1, plan.id)
                    ps.executeUpdate()
                }
                upsertStudyPlanTasks(conn, tasks)
            }
            notifyChanged()
        }
    }

    override suspend fun updateExamPlan(plan: ExamPlanEntity) {
        withContext(Dispatchers.IO) {
            withConnection { conn -> upsertExamPlans(conn, listOf(plan)) }
            notifyChanged()
        }
    }

    override suspend fun deleteExamPlan(planId: String) {
        withContext(Dispatchers.IO) {
            withConnection { conn ->
                conn.prepareStatement("DELETE FROM exam_plans WHERE id = ?").use { ps ->
                    ps.setString(1, planId)
                    ps.executeUpdate()
                }
            }
            notifyChanged()
        }
    }

    override fun getTasksForPlanFlow(planId: String): Flow<List<StudyPlanTaskEntity>> = reactiveFlow {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM study_plan_tasks WHERE planId = ? ORDER BY scheduledDateMillis ASC, orderIndex ASC").use { ps ->
                ps.setString(1, planId)
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toStudyPlanTask()) } }
            }
        }
    }

    override fun getAllStudyPlanTasksFlow(): Flow<List<StudyPlanTaskEntity>> = reactiveFlow {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM study_plan_tasks ORDER BY scheduledDateMillis ASC, orderIndex ASC").use { ps ->
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toStudyPlanTask()) } }
            }
        }
    }

    override suspend fun toggleStudyPlanTaskCompleted(taskId: String, isCompleted: Boolean) {
        withContext(Dispatchers.IO) {
            withConnection { conn ->
                conn.prepareStatement("UPDATE study_plan_tasks SET isCompleted = ?, completedAt = ? WHERE id = ?").use { ps ->
                    ps.setInt(1, if (isCompleted) 1 else 0)
                    ps.setLong(2, if (isCompleted) System.currentTimeMillis() else 0L)
                    ps.setString(3, taskId)
                    ps.executeUpdate()
                }
            }
            notifyChanged()
        }
    }

    override suspend fun deleteMockTest(id: String) {
        withContext(Dispatchers.IO) {
            withConnection(transactional = true) { conn ->
                val pathId = conn.prepareStatement("SELECT pathId FROM mock_tests WHERE id = ? LIMIT 1").use { ps ->
                    ps.setString(1, id)
                    ps.executeQuery().use { rs -> if (rs.next()) rs.getString("pathId") else null }
                }
                conn.prepareStatement("DELETE FROM mock_tests WHERE id = ?").use { ps -> ps.setString(1, id); ps.executeUpdate() }
                val now = System.currentTimeMillis()
                upsertTombstone(conn, SyncTombstoneEntity(entityType = "MOCK_TEST", entityId = id, deletedAt = now))
                if (pathId != null) {
                    val parentPath = conn.prepareStatement("SELECT * FROM study_paths WHERE id = ? LIMIT 1").use { ps ->
                        ps.setString(1, pathId)
                        ps.executeQuery().use { rs -> if (rs.next()) rs.toStudyPath() else null }
                    }
                    if (parentPath != null) {
                        val chapterCount = conn.prepareStatement("SELECT COUNT(*) FROM chapters WHERE pathId = ?").use { ps ->
                            ps.setString(1, pathId)
                            ps.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else 0 }
                        }
                        val remainingTests = conn.prepareStatement("SELECT COUNT(*) FROM mock_tests WHERE pathId = ?").use { ps ->
                            ps.setString(1, pathId)
                            ps.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else 0 }
                        }
                        if (parentPath.isExamPrepAnchor(chapterCount) && remainingTests == 0) {
                            conn.prepareStatement("DELETE FROM study_paths WHERE id = ?").use { ps ->
                                ps.setString(1, pathId)
                                ps.executeUpdate()
                            }
                            upsertTombstone(conn, SyncTombstoneEntity(entityType = "STUDY_PATH", entityId = pathId, deletedAt = now))
                        }
                    }
                }
            }
            notifyChanged()
        }
    }

    // ---- Desktop Code Prep Persistence ----

    override fun getAllCodePrepSetsFlow(): Flow<List<CodePrepSetEntity>> = reactiveFlow {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM code_prep_sets ORDER BY createdAt DESC").use { ps ->
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toCodePrepSet()) } }
            }
        }
    }

    override fun getCodePrepQuestionCountsFlow(): Flow<Map<String, Int>> = reactiveFlow {
        withConnection { conn ->
            conn.prepareStatement("SELECT setId, COUNT(*) as cnt FROM code_prep_questions GROUP BY setId").use { ps ->
                ps.executeQuery().use { rs ->
                    buildMap {
                        while (rs.next()) {
                            put(rs.getString("setId"), rs.getInt("cnt"))
                        }
                    }
                }
            }
        }
    }

    private fun queryCodePrepSetWithQuestions(conn: Connection, setId: String): CodePrepSetWithQuestions? {
        val set = conn.prepareStatement("SELECT * FROM code_prep_sets WHERE id = ? LIMIT 1").use { ps ->
            ps.setString(1, setId)
            ps.executeQuery().use { rs -> if (rs.next()) rs.toCodePrepSet() else null }
        } ?: return null
        val questions = conn.prepareStatement("SELECT * FROM code_prep_questions WHERE setId = ? ORDER BY questionIndex ASC").use { ps ->
            ps.setString(1, setId)
            ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toCodePrepQuestion()) } }
        }
        return CodePrepSetWithQuestions(set = set, questions = questions)
    }

    override fun getCodePrepSetWithQuestionsFlow(setId: String): Flow<CodePrepSetWithQuestions?> = reactiveFlow {
        withConnection { conn -> queryCodePrepSetWithQuestions(conn, setId) }
    }

    override suspend fun getCodePrepSetWithQuestions(setId: String): CodePrepSetWithQuestions? = withContext(Dispatchers.IO) {
        withConnection { conn -> queryCodePrepSetWithQuestions(conn, setId) }
    }

    override suspend fun getQuestionsForCodePrepPath(pathId: String): List<CodePrepQuestionEntity> = withContext(Dispatchers.IO) {
        withConnection { conn ->
            conn.prepareStatement(
                """SELECT q.* FROM code_prep_questions q
                   INNER JOIN code_prep_sets s ON q.setId = s.id
                   WHERE s.pathId = ?
                   ORDER BY s.createdAt DESC, q.questionIndex ASC"""
            ).use { ps ->
                ps.setString(1, pathId)
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toCodePrepQuestion()) } }
            }
        }
    }

    override suspend fun upsertCodePrepSetHeader(set: CodePrepSetEntity) {
        withContext(Dispatchers.IO) {
            withConnection { conn -> upsertCodePrepSets(conn, listOf(set)) }
            notifyChanged()
        }
    }

    override suspend fun appendCodePrepQuestions(questions: List<CodePrepQuestionEntity>) {
        if (questions.isEmpty()) return
        withContext(Dispatchers.IO) {
            withConnection(transactional = true) { conn -> upsertCodePrepQuestions(conn, questions) }
            notifyChanged()
        }
    }

    override suspend fun saveCodePrepSetWithQuestions(set: CodePrepSetEntity, questions: List<CodePrepQuestionEntity>) {
        withContext(Dispatchers.IO) {
            withConnection(transactional = true) { conn ->
                upsertCodePrepSets(conn, listOf(set))
                conn.prepareStatement("DELETE FROM code_prep_questions WHERE setId = ?").use { ps ->
                    ps.setString(1, set.id)
                    ps.executeUpdate()
                }
                upsertCodePrepQuestions(conn, questions)
            }
            notifyChanged()
        }
    }

    override suspend fun updateCodePrepSet(set: CodePrepSetEntity) {
        withContext(Dispatchers.IO) {
            withConnection { conn -> upsertCodePrepSets(conn, listOf(set)) }
            notifyChanged()
        }
    }

    override suspend fun replaceCodePrepQuestion(question: CodePrepQuestionEntity) {
        withContext(Dispatchers.IO) {
            withConnection { conn -> upsertCodePrepQuestions(conn, listOf(question)) }
            notifyChanged()
        }
    }

    override suspend fun saveCodePrepDraft(questionId: String, userCode: String) {
        withContext(Dispatchers.IO) {
            withConnection { conn ->
                conn.prepareStatement(
                    "UPDATE code_prep_questions SET userCode = ?, updatedAt = ? WHERE id = ?"
                ).use { ps ->
                    ps.setString(1, userCode)
                    ps.setLong(2, System.currentTimeMillis())
                    ps.setString(3, questionId)
                    ps.executeUpdate()
                }
            }
            notifyChanged()
        }
    }

    override suspend fun saveCodePrepValidationResult(
        questionId: String,
        userCode: String,
        validationStatus: CodePrepValidationStatus,
        feedbackJson: String,
        attemptsCount: Int,
        solutionRevealed: Boolean
    ) {
        withContext(Dispatchers.IO) {
            withConnection { conn ->
                conn.prepareStatement(
                    """UPDATE code_prep_questions
                       SET userCode = ?, validationStatus = ?, lastFeedbackJson = ?, attemptsCount = ?, solutionRevealed = MAX(solutionRevealed, ?), updatedAt = ?
                       WHERE id = ?"""
                ).use { ps ->
                    ps.setString(1, userCode)
                    ps.setString(2, validationStatus.name)
                    ps.setString(3, feedbackJson)
                    ps.setInt(4, attemptsCount)
                    ps.setInt(5, if (solutionRevealed) 1 else 0)
                    ps.setLong(6, System.currentTimeMillis())
                    ps.setString(7, questionId)
                    ps.executeUpdate()
                }
            }
            notifyChanged()
        }
    }

    override suspend fun markCodePrepSolutionRevealed(questionId: String) {
        withContext(Dispatchers.IO) {
            withConnection { conn ->
                conn.prepareStatement(
                    "UPDATE code_prep_questions SET solutionRevealed = 1, updatedAt = ? WHERE id = ?"
                ).use { ps ->
                    ps.setLong(1, System.currentTimeMillis())
                    ps.setString(2, questionId)
                    ps.executeUpdate()
                }
            }
            notifyChanged()
        }
    }

    override suspend fun resetCodePrepSetProgress(setId: String) {
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            withConnection(transactional = true) { conn ->
                conn.prepareStatement(
                    """UPDATE code_prep_questions
                       SET userCode = '', validationStatus = ?, lastFeedbackJson = '', attemptsCount = 0, solutionRevealed = 0, updatedAt = ?
                       WHERE setId = ?"""
                ).use { ps ->
                    ps.setString(1, CodePrepValidationStatus.UNANSWERED.name)
                    ps.setLong(2, now)
                    ps.setString(3, setId)
                    ps.executeUpdate()
                }
                conn.prepareStatement(
                    """UPDATE code_prep_sets
                       SET status = ?, passedCount = 0, scorePercentage = 0, timeSpentSeconds = 0, completedAt = 0, updatedAt = ?
                       WHERE id = ?"""
                ).use { ps ->
                    ps.setString(1, CodePrepSessionStatus.NOT_STARTED.name)
                    ps.setLong(2, now)
                    ps.setString(3, setId)
                    ps.executeUpdate()
                }
            }
            notifyChanged()
        }
    }

    override suspend fun markStaleGeneratingCodePrepSetsPartial(activeSetIds: Set<String>) {
        withContext(Dispatchers.IO) {
            var updatedRows = 0
            withConnection(transactional = true) { conn ->
                val generatingSets = conn.prepareStatement("SELECT * FROM code_prep_sets WHERE status = ?").use { ps ->
                    ps.setString(1, CodePrepSessionStatus.GENERATING.name)
                    ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toCodePrepSet()) } }
                }
                for (set in generatingSets) {
                    if (set.id in activeSetIds) continue
                    val count = conn.prepareStatement("SELECT COUNT(*) FROM code_prep_questions WHERE setId = ?").use { ps ->
                        ps.setString(1, set.id)
                        ps.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else 0 }
                    }
                    if (count > 0) {
                        conn.prepareStatement("UPDATE code_prep_sets SET status = ?, updatedAt = ? WHERE id = ?").use { ps ->
                            ps.setString(1, CodePrepSessionStatus.PARTIAL.name)
                            ps.setLong(2, System.currentTimeMillis())
                            ps.setString(3, set.id)
                            ps.executeUpdate()
                        }
                    } else {
                        conn.prepareStatement("DELETE FROM code_prep_sets WHERE id = ?").use { ps ->
                            ps.setString(1, set.id)
                            ps.executeUpdate()
                        }
                    }
                    updatedRows++
                }
            }
            if (updatedRows > 0) notifyChanged()
        }
    }

    override suspend fun deleteCodePrepSet(setId: String) {
        withContext(Dispatchers.IO) {
            withConnection(transactional = true) { conn ->
                conn.prepareStatement("DELETE FROM code_prep_sets WHERE id = ?").use { ps ->
                    ps.setString(1, setId)
                    ps.executeUpdate()
                }
                upsertTombstone(
                    conn,
                    SyncTombstoneEntity(entityType = "CODE_PREP_SET", entityId = setId, deletedAt = System.currentTimeMillis())
                )
            }
            notifyChanged()
        }
    }

    override suspend fun recordCodePrepAttempt(attempt: CodePrepAttemptEntity) {
        withContext(Dispatchers.IO) {
            withConnection { conn -> upsertCodePrepAttempts(conn, listOf(attempt)) }
            notifyChanged()
        }
    }

    override fun getAllCodePrepAttemptsFlow(): Flow<List<CodePrepAttemptEntity>> = reactiveFlow {
        withConnection { conn ->
            conn.prepareStatement("SELECT * FROM code_prep_attempts ORDER BY completedAt DESC").use { ps ->
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toCodePrepAttempt()) } }
            }
        }
    }

    // ---- Backup / Restore ----

    override suspend fun exportDatabase(): BackupBundle = withContext(Dispatchers.IO) {
        withConnection { conn ->
            BackupBundle(
                formatVersion = BackupBundle.CURRENT_FORMAT_VERSION,
                version = 3,
                exportedAt = System.currentTimeMillis(),
                appVersion = org.opened.app.core.AppBuildInfo.VERSION_NAME,
                studyPaths = conn.prepareStatement("SELECT * FROM study_paths").use { ps -> ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toStudyPath()) } } },
                modules = conn.prepareStatement("SELECT * FROM modules").use { ps -> ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toModule()) } } },
                chapters = conn.prepareStatement("SELECT * FROM chapters").use { ps -> ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toChapter()) } } },
                revisions = conn.prepareStatement("SELECT * FROM chapter_revisions").use { ps -> ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toRevision()) } } },
                links = conn.prepareStatement("SELECT * FROM chapter_links").use { ps -> ps.executeQuery().use { rs -> buildList { while (rs.next()) add(ChapterLinkCrossRef(rs.getString("sourceChapterId"), rs.getString("targetChapterId"), rs.getString("anchorText"))) } } },
                qas = conn.prepareStatement("SELECT * FROM chapter_qas").use { ps -> ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toQa()) } } },
                masteryQuizzes = conn.prepareStatement("SELECT * FROM mastery_quizzes").use { ps -> ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toMasteryQuiz()) } } },
                learningObjectives = conn.prepareStatement("SELECT * FROM learning_objectives").use { ps -> ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toObjective()) } } },
                mistakes = conn.prepareStatement("SELECT * FROM mistake_records").use { ps -> ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toMistake()) } } },
                remedials = conn.prepareStatement("SELECT * FROM remedial_lessons").use { ps -> ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toRemedial()) } } },
                documents = conn.prepareStatement("SELECT * FROM documents").use { ps -> ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toDocument()) } } },
                documentChunks = conn.prepareStatement("SELECT * FROM document_chunks").use { ps -> ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toDocumentChunk()) } } },
                tombstones = conn.prepareStatement("SELECT * FROM sync_tombstones").use { ps ->
                    ps.executeQuery().use { rs ->
                        buildList {
                            while (rs.next()) {
                                val t = SyncTombstoneEntity(rs.getString("id"), rs.getString("entityType"), rs.getString("entityId"), rs.getLong("deletedAt"))
                                if (!t.entityType.equals("FLASHCARD", ignoreCase = true)) add(t)
                            }
                        }
                    }
                },
                mockTests = conn.prepareStatement("SELECT * FROM mock_tests").use { ps -> ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toMockTest()) } } },
                mockTestQuestions = conn.prepareStatement("SELECT * FROM mock_test_questions").use { ps -> ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toMockTestQuestion()) } } },
                mockTestAttempts = conn.prepareStatement("SELECT * FROM mock_test_attempts").use { ps -> ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toMockTestAttempt()) } } },
                mockTestPrompts = conn.prepareStatement("SELECT * FROM mock_test_prompts ORDER BY testId ASC, batchNumber ASC").use { ps -> ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toMockTestPrompt()) } } },
                aiUsageLogs = conn.prepareStatement("SELECT * FROM ai_usage_logs").use { ps -> ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toAiUsageLog()) } } },
                examPlans = conn.prepareStatement("SELECT * FROM exam_plans").use { ps -> ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toExamPlan()) } } },
                studyPlanTasks = conn.prepareStatement("SELECT * FROM study_plan_tasks").use { ps -> ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toStudyPlanTask()) } } },
                codePrepSets = conn.prepareStatement("SELECT * FROM code_prep_sets").use { ps -> ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toCodePrepSet()) } } },
                codePrepQuestions = conn.prepareStatement("SELECT * FROM code_prep_questions").use { ps -> ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toCodePrepQuestion()) } } },
                codePrepAttempts = conn.prepareStatement("SELECT * FROM code_prep_attempts").use { ps -> ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toCodePrepAttempt()) } } }
            )
        }
    }

    override suspend fun importDatabase(bundle: BackupBundle, overwrite: Boolean) {
        BackupBundle.requireSupportedFormat(bundle)
        withContext(Dispatchers.IO) {
            val filteredTombstones = bundle.tombstones
                .filterNot { it.entityType.equals("FLASHCARD", ignoreCase = true) }
            withConnection(transactional = true) { conn ->
                if (overwrite) {
                    listOf(
                        "code_prep_attempts", "code_prep_questions", "code_prep_sets",
                        "study_plan_tasks", "exam_plans", "ai_usage_logs", "mock_test_attempts",
                        "mock_test_prompts", "mock_test_questions", "mock_tests", "mastery_quizzes",
                        "chapter_qas", "chapter_links", "chapter_revisions", "learning_objectives",
                        "mistake_records", "remedial_lessons", "chapters", "modules", "study_paths",
                        "document_chunks", "documents"
                    ).forEach { table -> conn.createStatement().use { it.executeUpdate("DELETE FROM $table") } }

                    bundle.studyPaths.forEach { upsertStudyPath(conn, it) }
                    upsertModules(conn, bundle.modules)
                    upsertChapters(conn, bundle.chapters)
                    upsertRevisions(conn, bundle.revisions)
                    upsertLinks(conn, bundle.links)
                    upsertQas(conn, bundle.qas)
                    upsertMasteryQuizzes(conn, bundle.masteryQuizzes)
                    upsertObjectives(conn, bundle.learningObjectives)
                    bundle.mistakes.forEach { upsertMistake(conn, it) }
                    bundle.remedials.forEach { upsertRemedial(conn, it) }
                    bundle.documents.forEach { upsertDocument(conn, it) }
                    upsertDocumentChunks(conn, bundle.documentChunks)
                    filteredTombstones.forEach { upsertTombstone(conn, it) }
                    bundle.mockTests.forEach { remoteTest ->
                        val localTest = conn.prepareStatement("SELECT * FROM mock_tests WHERE id = ? LIMIT 1").use { ps ->
                            ps.setString(1, remoteTest.id)
                            ps.executeQuery().use { rs -> if (rs.next()) rs.toMockTest() else null }
                        }
                        upsertMockTest(conn, BackupBundle.mergeMockTestForSync(localTest, remoteTest))
                    }
                    upsertMockTestQuestions(conn, bundle.mockTestQuestions)
                    upsertMockTestAttempts(conn, bundle.mockTestAttempts)
                    if (bundle.mockTestPrompts.isNotEmpty()) {
                        val existingTestIds = conn.prepareStatement("SELECT id FROM mock_tests").use { ps ->
                            ps.executeQuery().use { rs -> buildSet { while (rs.next()) add(rs.getString("id")) } }
                        }
                        upsertMockTestPrompts(conn, bundle.mockTestPrompts.filter { it.testId in existingTestIds })
                    }
                    upsertAiUsageLogs(conn, bundle.aiUsageLogs)
                    upsertExamPlans(conn, bundle.examPlans)
                    upsertStudyPlanTasks(conn, bundle.studyPlanTasks)
                    upsertCodePrepSets(conn, bundle.codePrepSets)
                    upsertCodePrepQuestions(conn, bundle.codePrepQuestions)
                    upsertCodePrepAttempts(conn, bundle.codePrepAttempts)
                } else {
                    filteredTombstones.forEach { upsertTombstone(conn, it) }
                    val tombstones = conn.prepareStatement("SELECT * FROM sync_tombstones").use { ps ->
                        ps.executeQuery().use { rs ->
                            buildMap {
                                while (rs.next()) {
                                    val t = SyncTombstoneEntity(rs.getString("id"), rs.getString("entityType"), rs.getString("entityId"), rs.getLong("deletedAt"))
                                    put("${t.entityType}:${t.entityId}", t)
                                }
                            }
                        }
                    }

                    bundle.studyPaths.filter { p ->
                        val t = tombstones["STUDY_PATH:${p.id}"]
                        t == null || p.updatedAt > t.deletedAt
                    }.forEach { upsertStudyPath(conn, it) }

                    upsertModules(conn, bundle.modules)

                    for (remoteChapter in bundle.chapters) {
                        val t = tombstones["CHAPTER:${remoteChapter.id}"]
                        if (t != null && remoteChapter.updatedAt <= t.deletedAt) continue

                        val local = conn.prepareStatement("SELECT * FROM chapters WHERE id = ?").use { ps ->
                            ps.setString(1, remoteChapter.id)
                            ps.executeQuery().use { rs -> if (rs.next()) rs.toChapter() else null }
                        }
                        if (local == null) {
                            upsertChapters(conn, listOf(remoteChapter))
                        } else if (local.markdownContent != remoteChapter.markdownContent) {
                            if (remoteChapter.updatedAt > local.updatedAt) {
                                upsertRevisions(
                                    conn,
                                    listOf(ChapterRevisionEntity(UUID.randomUUID().toString(), local.id, local.markdownContent, "Pre-sync merge local backup snapshot", System.currentTimeMillis()))
                                )
                                upsertChapters(conn, listOf(remoteChapter))
                            } else {
                                upsertRevisions(
                                    conn,
                                    listOf(ChapterRevisionEntity(UUID.randomUUID().toString(), local.id, remoteChapter.markdownContent, "Remote sync conflict revision backup", remoteChapter.updatedAt))
                                )
                            }
                        } else {
                            upsertChapters(conn, listOf(remoteChapter))
                        }
                    }

                    upsertRevisions(conn, bundle.revisions)
                    upsertLinks(conn, bundle.links)
                    upsertQas(conn, bundle.qas)

                    upsertMasteryQuizzes(conn, bundle.masteryQuizzes)
                    upsertObjectives(conn, bundle.learningObjectives)
                    bundle.mistakes.forEach { upsertMistake(conn, it) }
                    bundle.remedials.forEach { upsertRemedial(conn, it) }
                    bundle.documents.filter { d ->
                        val t = tombstones["DOCUMENT:${d.id}"]
                        t == null || d.createdAt > t.deletedAt
                    }.forEach { upsertDocument(conn, it) }
                    upsertDocumentChunks(conn, bundle.documentChunks)
                    bundle.mockTests.forEach { remoteTest ->
                        val localTest = conn.prepareStatement("SELECT * FROM mock_tests WHERE id = ? LIMIT 1").use { ps ->
                            ps.setString(1, remoteTest.id)
                            ps.executeQuery().use { rs -> if (rs.next()) rs.toMockTest() else null }
                        }
                        upsertMockTest(conn, BackupBundle.mergeMockTestForSync(localTest, remoteTest))
                    }
                    upsertMockTestQuestions(conn, bundle.mockTestQuestions)
                    upsertMockTestAttempts(conn, bundle.mockTestAttempts)
                    if (bundle.mockTestPrompts.isNotEmpty()) {
                        val existingTestIds = conn.prepareStatement("SELECT id FROM mock_tests").use { ps ->
                            ps.executeQuery().use { rs -> buildSet { while (rs.next()) add(rs.getString("id")) } }
                        }
                        upsertMockTestPrompts(conn, bundle.mockTestPrompts.filter { it.testId in existingTestIds })
                    }
                    upsertAiUsageLogs(conn, bundle.aiUsageLogs)
                    upsertExamPlans(conn, bundle.examPlans)
                    upsertStudyPlanTasks(conn, bundle.studyPlanTasks)

                    val keptSets = bundle.codePrepSets.filter { s ->
                        val t = tombstones["CODE_PREP_SET:${s.id}"]
                        t == null || s.updatedAt > t.deletedAt
                    }
                    upsertCodePrepSets(conn, keptSets)
                    val existingSetIds = conn.prepareStatement("SELECT id FROM code_prep_sets").use { ps ->
                        ps.executeQuery().use { rs ->
                            buildSet { while (rs.next()) add(rs.getString("id")) }
                        }
                    }
                    upsertCodePrepQuestions(conn, bundle.codePrepQuestions.filter { it.setId in existingSetIds })
                    upsertCodePrepAttempts(conn, bundle.codePrepAttempts.filter { it.setId in existingSetIds })
                }
            }
            notifyChanged()
        }
    }
}
