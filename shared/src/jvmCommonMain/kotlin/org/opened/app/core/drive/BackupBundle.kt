package org.opened.app.core.drive

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import org.opened.app.core.database.entity.ChapterEntity
import org.opened.app.core.database.entity.ChapterLinkCrossRef
import org.opened.app.core.database.entity.ChapterQaEntity
import org.opened.app.core.database.entity.ChapterRevisionEntity
import org.opened.app.core.database.entity.DocumentChunkEntity
import org.opened.app.core.database.entity.DocumentEntity
import org.opened.app.core.database.entity.LearningObjectiveEntity
import org.opened.app.core.database.entity.MasteryQuizEntity
import org.opened.app.core.database.entity.MistakeRecordEntity
import org.opened.app.core.database.entity.MockTestEntity
import org.opened.app.core.database.entity.MockTestQuestionEntity
import org.opened.app.core.database.entity.ModuleEntity
import org.opened.app.core.AppBuildInfo
import org.opened.app.core.database.entity.RemedialLessonEntity
import org.opened.app.core.database.entity.StudyPathEntity
import org.opened.app.core.database.entity.SyncTombstoneEntity

@Serializable
data class BackupBundle(
    val formatVersion: Int = CURRENT_FORMAT_VERSION,
    val version: Int = 3,
    val exportedAt: Long = System.currentTimeMillis(),
    val appVersion: String = AppBuildInfo.VERSION_NAME,
    val studyPaths: List<StudyPathEntity> = emptyList(),
    val modules: List<ModuleEntity> = emptyList(),
    val chapters: List<ChapterEntity> = emptyList(),
    val revisions: List<ChapterRevisionEntity> = emptyList(),
    val links: List<ChapterLinkCrossRef> = emptyList(),
    val qas: List<ChapterQaEntity> = emptyList(),
    val masteryQuizzes: List<MasteryQuizEntity> = emptyList(),
    // Phase 4: Adaptive Mastery
    val learningObjectives: List<LearningObjectiveEntity> = emptyList(),
    val mistakes: List<MistakeRecordEntity> = emptyList(),
    val remedials: List<RemedialLessonEntity> = emptyList(),
    // Phase 6: Document Intelligence
    val documents: List<DocumentEntity> = emptyList(),
    val documentChunks: List<DocumentChunkEntity> = emptyList(),
    // Phase 9: Sync Architecture
    val tombstones: List<SyncTombstoneEntity> = emptyList(),
    // Exam Prep & Mock Tests
    val mockTests: List<MockTestEntity> = emptyList(),
    val mockTestQuestions: List<MockTestQuestionEntity> = emptyList(),
    val mockTestAttempts: List<org.opened.app.core.database.entity.MockTestAttemptEntity> = emptyList(),
    // Token & Cost Tracker + Exam Countdown Plans
    val aiUsageLogs: List<org.opened.app.core.database.entity.AiUsageLogEntity> = emptyList(),
    val examPlans: List<org.opened.app.core.database.entity.ExamPlanEntity> = emptyList(),
    val studyPlanTasks: List<org.opened.app.core.database.entity.StudyPlanTaskEntity> = emptyList(),
    // Code Prep (Android & Desktop)
    val codePrepSets: List<org.opened.app.core.database.entity.CodePrepSetEntity> = emptyList(),
    val codePrepQuestions: List<org.opened.app.core.database.entity.CodePrepQuestionEntity> = emptyList(),
    val codePrepAttempts: List<org.opened.app.core.database.entity.CodePrepAttemptEntity> = emptyList()
) {
    companion object {
        const val CURRENT_FORMAT_VERSION = 2
        const val UNSUPPORTED_FORMAT_MESSAGE =
            "This backup was made with an older version of openED and can't be restored"

        fun decodeValidatedJson(json: Json, rawJson: String): BackupBundle {
            val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() as? JsonObject
                ?: throw IllegalArgumentException(UNSUPPORTED_FORMAT_MESSAGE)
            val parsedFormatVersion = (root["formatVersion"] as? JsonPrimitive)?.intOrNull ?: 0
            if (parsedFormatVersion < CURRENT_FORMAT_VERSION) {
                throw IllegalArgumentException(UNSUPPORTED_FORMAT_MESSAGE)
            }
            return json.decodeFromString(serializer(), rawJson)
        }

        fun requireSupportedFormat(bundle: BackupBundle) {
            if (bundle.formatVersion < CURRENT_FORMAT_VERSION) {
                throw IllegalArgumentException(UNSUPPORTED_FORMAT_MESSAGE)
            }
        }
    }
}
