package org.opened.app.domain.repository

import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.opened.app.core.ai.AcademicDomainClassifier
import org.opened.app.core.codeprep.CodePrepRepository
import org.opened.app.core.database.OpenEDDatabase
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
import org.opened.app.core.database.entity.CodePrepSessionStatus
import org.opened.app.core.database.entity.CodePrepSetEntity
import org.opened.app.core.database.entity.CodePrepSetWithQuestions
import org.opened.app.core.database.entity.CodePrepValidationStatus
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
import org.opened.app.core.database.entity.MockTestStatus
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
import org.opened.app.core.database.model.SearchResultType
import org.opened.app.core.database.model.StudyPathSummary
import org.opened.app.core.database.model.StudyPathWithModules
import org.opened.app.core.database.model.findMatchingPath
import org.opened.app.core.drive.BackupBundle
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OpenEDRepositoryImpl @Inject constructor(
    private val database: OpenEDDatabase,
    private val studyPathDao: StudyPathDao,
    private val moduleDao: ModuleDao,
    private val chapterDao: ChapterDao,
    private val revisionDao: ChapterRevisionDao,
    private val linkDao: ChapterLinkDao,
    private val qaDao: ChapterQaDao,
    private val masteryQuizDao: MasteryQuizDao,
    private val adaptiveLearningDao: AdaptiveLearningDao,
    private val documentDao: DocumentDao,
    private val syncTombstoneDao: SyncTombstoneDao,
    private val mockTestDao: MockTestDao,
    private val aiUsageDao: AiUsageDao,
    private val examPlanDao: ExamPlanDao,
    private val codePrepDao: CodePrepDao
) : OpenEDRepository, CodePrepRepository {

    override fun getAllStudyPathsFlow(): Flow<List<StudyPathWithModules>> {
        return studyPathDao.getAllPathsWithModulesFlow()
    }

    override fun getVisibleStudyPathsFlow(): Flow<List<StudyPathWithModules>> {
        return getAllStudyPathsFlow().map { paths -> paths.filterNot { it.isExamPrepAnchor } }
    }

    override fun getStudyPathSummariesFlow(): Flow<List<StudyPathSummary>> {
        return studyPathDao.getStudyPathSummariesFlow()
    }

    override fun getVisibleCoursesFlow(): Flow<List<StudyPathSummary>> {
        return getStudyPathSummariesFlow().map { paths -> paths.filterNot { it.isExamPrepAnchor } }
    }

    override fun getStudyPathWithModulesFlow(pathId: String): Flow<StudyPathWithModules?> {
        return studyPathDao.getPathWithModulesFlow(pathId)
    }

    override suspend fun getStudyPathWithModules(pathId: String): StudyPathWithModules? {
        return withContext(Dispatchers.IO) {
            studyPathDao.getPathWithModules(pathId)
        }
    }

    override suspend fun saveStudyPath(path: StudyPathEntity) {
        withContext(Dispatchers.IO) {
            studyPathDao.upsertSafe(path)
        }
    }

    override suspend fun saveStudyPathWithModules(
        path: StudyPathEntity,
        modulesWithChapters: List<Pair<ModuleEntity, List<ChapterEntity>>>
    ) {
        withContext(Dispatchers.IO) {
            database.withTransaction {
                studyPathDao.upsertSafe(path)
                for ((module, chapters) in modulesWithChapters) {
                    moduleDao.upsertSafe(module)
                    chapterDao.insertAll(chapters)
                }
            }
        }
    }

    override suspend fun appendModulesWithChapters(
        pathId: String,
        modulesWithChapters: List<Pair<ModuleEntity, List<ChapterEntity>>>
    ) {
        withContext(Dispatchers.IO) {
            database.withTransaction {
                for ((module, chapters) in modulesWithChapters) {
                    moduleDao.upsertSafe(module)
                    chapterDao.insertAll(chapters)
                }
            }
            recalculatePathProgress(pathId)
        }
    }

    override suspend fun resolveOrCreateExamPrepPath(courseName: String): String {
        val trimmed = courseName.trim()
        require(trimmed.isNotBlank()) { "Course name must not be blank" }
        return withContext(Dispatchers.IO) {
            database.withTransaction {
                val existing = findMatchingPath(trimmed, studyPathDao.getStudyPathSummaries())
                if (existing != null) {
                    return@withTransaction existing.studyPath.id
                }
                val newId = UUID.randomUUID().toString()
                val now = System.currentTimeMillis()
                studyPathDao.insertIgnore(
                    StudyPathEntity(
                        id = newId,
                        title = trimmed,
                        topic = trimmed,
                        userLevel = StudyPathEntity.LEVEL_EXAM_PREP,
                        learningGoalsJson = "[]",
                        createdAt = now,
                        updatedAt = now,
                        domain = AcademicDomainClassifier.detectAcademicDomain(topic = trimmed, courseTitle = trimmed).name
                    )
                )
                newId
            }
        }
    }

    override suspend fun promoteStudyPathWithModules(
        pathId: String,
        promotedUserLevel: String,
        learningGoalsJson: String,
        modulesWithChapters: List<Pair<ModuleEntity, List<ChapterEntity>>>,
        promotedDomain: String?
    ) {
        withContext(Dispatchers.IO) {
            database.withTransaction {
                val existing = studyPathDao.getById(pathId)
                if (existing != null) {
                    val resolvedDomain = promotedDomain?.takeIf { it.isNotBlank() }
                        ?: existing.domain.takeIf { it.isNotBlank() }
                        ?: AcademicDomainClassifier.detectAcademicDomain(
                            topic = existing.topic,
                            courseTitle = existing.title
                        ).name
                    studyPathDao.update(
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
                for ((module, chapters) in modulesWithChapters) {
                    moduleDao.upsertSafe(module)
                    chapterDao.insertAll(chapters)
                }
            }
            recalculatePathProgress(pathId)
        }
    }

    override suspend fun deleteStudyPath(pathId: String) {
        withContext(Dispatchers.IO) {
            database.withTransaction {
                studyPathDao.deleteById(pathId)
                syncTombstoneDao.insertTombstone(
                    SyncTombstoneEntity(
                        entityType = "STUDY_PATH",
                        entityId = pathId,
                        deletedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    override fun getChapterWithDetailsFlow(chapterId: String): Flow<ChapterWithDetails?> {
        return chapterDao.getChapterWithDetailsFlow(chapterId)
    }

    override suspend fun getChapterWithDetails(chapterId: String): ChapterWithDetails? {
        return withContext(Dispatchers.IO) {
            chapterDao.getChapterWithDetails(chapterId)
        }
    }

    override suspend fun getChapter(chapterId: String): ChapterEntity? {
        return withContext(Dispatchers.IO) {
            chapterDao.getById(chapterId)
        }
    }

    override suspend fun updateChapterContent(chapterId: String, content: String, status: ChapterStatus) {
        withContext(Dispatchers.IO) {
            chapterDao.updateMarkdown(chapterId, content, status)
            syncChapterLinks(chapterId, content)
            val chapter = chapterDao.getById(chapterId)
            if (chapter != null) {
                recalculatePathProgress(chapter.pathId)
            }
        }
    }

    override suspend fun updateChapterStatus(chapterId: String, status: ChapterStatus) {
        withContext(Dispatchers.IO) {
            chapterDao.updateStatus(chapterId, status)
            val chapter = chapterDao.getById(chapterId)
            if (chapter != null) {
                recalculatePathProgress(chapter.pathId)
            }
        }
    }

    override suspend fun addChapterRevision(
        chapterId: String,
        previousMarkdown: String,
        changeReason: String
    ): ChapterRevisionEntity {
        return withContext(Dispatchers.IO) {
            val revision = ChapterRevisionEntity(
                id = UUID.randomUUID().toString(),
                chapterId = chapterId,
                previousMarkdown = previousMarkdown,
                changeReason = changeReason,
                timestamp = System.currentTimeMillis()
            )
            revisionDao.insert(revision)
            revision
        }
    }

    override suspend fun addChapterQa(
        chapterId: String,
        userQuestion: String,
        aiAnswer: String
    ): ChapterQaEntity {
        return withContext(Dispatchers.IO) {
            val qa = ChapterQaEntity(
                id = UUID.randomUUID().toString(),
                chapterId = chapterId,
                userQuestion = userQuestion,
                aiAnswer = aiAnswer,
                isMergedIntoContent = false,
                timestamp = System.currentTimeMillis()
            )
            qaDao.insert(qa)
            qa
        }
    }

    override suspend fun markQaAsMerged(qaId: String, isMerged: Boolean) {
        withContext(Dispatchers.IO) {
            qaDao.markAsMerged(qaId, isMerged)
        }
    }

    override suspend fun syncChapterLinks(chapterId: String, content: String) {
        withContext(Dispatchers.IO) {
            val regex = Regex("""\[\[(.*?)\]\]""")
            val matches = regex.findAll(content)
            val crossRefs = mutableListOf<ChapterLinkCrossRef>()

            for (match in matches) {
                val title = match.groupValues[1].trim()
                if (title.isNotEmpty()) {
                    val targetChapter = chapterDao.findByExactTitle(title)
                    if (targetChapter != null && targetChapter.id != chapterId) {
                        crossRefs.add(
                            ChapterLinkCrossRef(
                                sourceChapterId = chapterId,
                                targetChapterId = targetChapter.id,
                                anchorText = title
                            )
                        )
                    }
                }
            }

            database.withTransaction {
                linkDao.deleteOutgoingLinks(chapterId)
                if (crossRefs.isNotEmpty()) {
                    linkDao.insertLinks(crossRefs.distinctBy { it.targetChapterId })
                }
            }
        }
    }

    override suspend fun findChapterByTitle(title: String): ChapterEntity? {
        return withContext(Dispatchers.IO) {
            chapterDao.findByExactTitle(title.trim())
        }
    }

    override suspend fun createTangentChapter(sourceChapterId: String, tangentTitle: String): ChapterEntity {
        return withContext(Dispatchers.IO) {
            val source = requireNotNull(chapterDao.getById(sourceChapterId)) { "Source chapter not found" }
            val existingInModule = chapterDao.getChaptersForPath(source.pathId).filter { it.moduleId == source.moduleId }
            val nextOrder = (existingInModule.maxOfOrNull { it.orderIndex } ?: source.orderIndex) + 1

            val tangentChapter = ChapterEntity(
                id = UUID.randomUUID().toString(),
                moduleId = source.moduleId,
                pathId = source.pathId,
                title = tangentTitle.trim(),
                orderIndex = nextOrder,
                markdownContent = "",
                summary = "Tangent deep-dive exploring $tangentTitle branching from '${source.title}'",
                status = ChapterStatus.PENDING,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )

            database.withTransaction {
                chapterDao.insert(tangentChapter)
                linkDao.insertLink(
                    ChapterLinkCrossRef(
                        sourceChapterId = sourceChapterId,
                        targetChapterId = tangentChapter.id,
                        anchorText = tangentTitle
                    )
                )
                linkDao.insertLink(
                    ChapterLinkCrossRef(
                        sourceChapterId = tangentChapter.id,
                        targetChapterId = sourceChapterId,
                        anchorText = source.title
                    )
                )
            }

            recalculatePathProgress(source.pathId)
            tangentChapter
        }
    }

    override suspend fun recalculatePathProgress(pathId: String) {
        withContext(Dispatchers.IO) {
            val chapters = chapterDao.getChaptersForPath(pathId)
            if (chapters.isNotEmpty()) {
                val completedCount = chapters.count { it.status == ChapterStatus.COMPLETED }
                val progress = completedCount.toFloat() / chapters.size.toFloat()
                studyPathDao.updateProgress(pathId, progress)
            }
        }
    }

    override suspend fun search(query: String): List<SearchResultItem> {
        if (query.isBlank()) return emptyList()
        return withContext(Dispatchers.IO) {
            val results = mutableListOf<SearchResultItem>()
            val paths = studyPathDao.getAllForExport().associateBy { it.id }

            val chapters = chapterDao.searchChapters(query)
            for (ch in chapters) {
                val pathTitle = paths[ch.pathId]?.title ?: "Unknown Course"
                val snippet = if (ch.markdownContent.isNotBlank()) {
                    extractSnippet(ch.markdownContent, query)
                } else {
                    ch.summary.ifBlank { "Unwritten chapter" }
                }
                results.add(
                    SearchResultItem(
                        id = ch.id, pathId = ch.pathId, chapterId = ch.id,
                        chapterTitle = ch.title, pathTitle = pathTitle, snippet = snippet,
                        type = SearchResultType.CHAPTER, timestamp = ch.updatedAt
                    )
                )
            }

            val revisions = revisionDao.searchRevisions(query)
            for (rev in revisions) {
                val ch = chapterDao.getById(rev.chapterId)
                if (ch != null) {
                    val pathTitle = paths[ch.pathId]?.title ?: "Unknown Course"
                    results.add(
                        SearchResultItem(
                            id = rev.id, pathId = ch.pathId, chapterId = ch.id,
                            chapterTitle = ch.title, pathTitle = pathTitle,
                            snippet = "Edit Note: ${rev.changeReason} | ${extractSnippet(rev.previousMarkdown, query)}",
                            type = SearchResultType.REVISION_NOTE, timestamp = rev.timestamp
                        )
                    )
                }
            }

            val qas = qaDao.searchQas(query)
            for (qa in qas) {
                val ch = chapterDao.getById(qa.chapterId)
                if (ch != null) {
                    val pathTitle = paths[ch.pathId]?.title ?: "Unknown Course"
                    results.add(
                        SearchResultItem(
                            id = qa.id, pathId = ch.pathId, chapterId = ch.id,
                            chapterTitle = ch.title, pathTitle = pathTitle,
                            snippet = "Q: ${qa.userQuestion}\nA: ${extractSnippet(qa.aiAnswer, query)}",
                            type = SearchResultType.QA_THREAD, timestamp = qa.timestamp
                        )
                    )
                }
            }

            results.sortedByDescending { it.timestamp }
        }
    }

    private fun extractSnippet(text: String, query: String, maxLength: Int = 160): String {
        val index = text.indexOf(query, ignoreCase = true)
        if (index == -1) {
            return text.take(maxLength).replace("\n", " ") + (if (text.length > maxLength) "..." else "")
        }
        val start = (index - 40).coerceAtLeast(0)
        val end = (index + query.length + 80).coerceAtMost(text.length)
        val prefix = if (start > 0) "..." else ""
        val suffix = if (end < text.length) "..." else ""
        return prefix + text.substring(start, end).replace("\n", " ") + suffix
    }

    // ---- Mastery / Feynman ----

    override fun getMasteryQuizzesFlow(chapterId: String): Flow<List<MasteryQuizEntity>> =
        masteryQuizDao.getQuizzesForChapter(chapterId)

    override suspend fun saveMasteryQuiz(quiz: MasteryQuizEntity) {
        withContext(Dispatchers.IO) { masteryQuizDao.insert(quiz) }
    }

    override suspend fun getAllQuizzes(): List<MasteryQuizEntity> =
        withContext(Dispatchers.IO) { masteryQuizDao.getAllQuizzes() }

    // ---- Knowledge Graph ----

    override suspend fun getAllChapterLinkNodes(): List<ChapterLinkNode> {
        return withContext(Dispatchers.IO) {
            val allChapters = chapterDao.getAllForExport()
            val allLinks = linkDao.getAllForExport()
            val linksBySource = allLinks.groupBy { it.sourceChapterId }

            allChapters.map { ch ->
                ChapterLinkNode(
                    chapterId = ch.id,
                    chapterTitle = ch.title,
                    pathId = ch.pathId,
                    status = ch.status,
                    outgoingTargetIds = linksBySource[ch.id]?.map { it.targetChapterId } ?: emptyList()
                )
            }
        }
    }

    // ---- Backup/Restore ----

    override suspend fun exportDatabase(): BackupBundle {
        return withContext(Dispatchers.IO) {
            BackupBundle(
                formatVersion = BackupBundle.CURRENT_FORMAT_VERSION,
                version = 3,
                exportedAt = System.currentTimeMillis(),
                studyPaths = studyPathDao.getAllForExport(),
                modules = moduleDao.getAllForExport(),
                chapters = chapterDao.getAllForExport(),
                revisions = revisionDao.getAllForExport(),
                links = linkDao.getAllForExport(),
                qas = qaDao.getAllForExport(),
                masteryQuizzes = masteryQuizDao.getAllQuizzes(),
                learningObjectives = adaptiveLearningDao.getAllObjectives(),
                mistakes = adaptiveLearningDao.getAllMistakes(),
                remedials = adaptiveLearningDao.getAllRemedials(),
                documents = documentDao.getAllDocumentsSync(),
                documentChunks = documentDao.getAllChunksSync(),
                tombstones = syncTombstoneDao.getAllTombstones()
                    .filterNot { it.entityType.equals("FLASHCARD", ignoreCase = true) },
                mockTests = mockTestDao.getAllMockTests(),
                mockTestQuestions = mockTestDao.getAllMockTestQuestions(),
                mockTestAttempts = mockTestDao.getAllAttempts(),
                mockTestPrompts = mockTestDao.getAllMockTestPrompts(),
                aiUsageLogs = aiUsageDao.getAllLogs(),
                examPlans = examPlanDao.getAllPlans(),
                studyPlanTasks = examPlanDao.getAllTasks(),
                codePrepSets = codePrepDao.getAllSets(),
                codePrepQuestions = codePrepDao.getAllQuestions(),
                codePrepAttempts = codePrepDao.getAllAttempts()
            )
        }
    }

    override suspend fun importDatabase(bundle: BackupBundle, overwrite: Boolean) {
        BackupBundle.requireSupportedFormat(bundle)
        withContext(Dispatchers.IO) {
            val filteredTombstones = bundle.tombstones
                .filterNot { it.entityType.equals("FLASHCARD", ignoreCase = true) }
            database.withTransaction {
                if (overwrite) {
                    codePrepDao.clearAllAttempts()
                    codePrepDao.clearAllQuestions()
                    codePrepDao.clearAllSets()
                    examPlanDao.clearAllTasks()
                    examPlanDao.clearAllPlans()
                    aiUsageDao.clearAll()
                    masteryQuizDao.clearAll()
                    qaDao.clearAll()
                    linkDao.clearAll()
                    revisionDao.clearAll()
                    chapterDao.clearAll()
                    moduleDao.clearAll()
                    studyPathDao.clearAll()
                    adaptiveLearningDao.clearAllObjectives()
                    adaptiveLearningDao.clearAllMistakes()
                    adaptiveLearningDao.clearAllRemedials()
                    documentDao.clearAllChunks()
                    documentDao.clearAllDocuments()

                    // Insert fresh state
                    studyPathDao.insertAll(bundle.studyPaths)
                    moduleDao.insertAll(bundle.modules)
                    chapterDao.insertAll(bundle.chapters)
                    revisionDao.insertAll(bundle.revisions)
                    linkDao.insertLinks(bundle.links)
                    qaDao.insertAll(bundle.qas)
                    if (bundle.masteryQuizzes.isNotEmpty()) masteryQuizDao.insertAll(bundle.masteryQuizzes)
                    if (bundle.learningObjectives.isNotEmpty()) adaptiveLearningDao.insertObjectives(bundle.learningObjectives)
                    if (bundle.mistakes.isNotEmpty()) bundle.mistakes.forEach { adaptiveLearningDao.insertMistake(it) }
                    if (bundle.remedials.isNotEmpty()) bundle.remedials.forEach { adaptiveLearningDao.insertRemedialLesson(it) }
                    if (bundle.documents.isNotEmpty()) bundle.documents.forEach { documentDao.insertDocument(it) }
                    if (bundle.documentChunks.isNotEmpty()) documentDao.insertChunks(bundle.documentChunks)
                    if (filteredTombstones.isNotEmpty()) syncTombstoneDao.insertTombstones(filteredTombstones)
                    if (bundle.mockTests.isNotEmpty()) {
                        bundle.mockTests.forEach { mockTestDao.upsertMockTestHeaderSafe(it) }
                    }
                    if (bundle.mockTestQuestions.isNotEmpty()) {
                        mockTestDao.insertQuestions(bundle.mockTestQuestions)
                    }
                    if (bundle.mockTestAttempts.isNotEmpty()) {
                        mockTestDao.insertAttempts(bundle.mockTestAttempts)
                    }
                    if (bundle.mockTestPrompts.isNotEmpty()) {
                        val existingTestIds = mockTestDao.getAllMockTestIds().toSet()
                        val validPrompts = bundle.mockTestPrompts.filter { it.testId in existingTestIds }
                        if (validPrompts.isNotEmpty()) {
                            mockTestDao.upsertPrompts(validPrompts)
                        }
                    }
                    if (bundle.aiUsageLogs.isNotEmpty()) {
                        aiUsageDao.insertAll(bundle.aiUsageLogs)
                    }
                    if (bundle.examPlans.isNotEmpty()) {
                        examPlanDao.upsertPlansSafe(bundle.examPlans)
                    }
                    if (bundle.studyPlanTasks.isNotEmpty()) {
                        examPlanDao.insertTasks(bundle.studyPlanTasks)
                    }
                    if (bundle.codePrepSets.isNotEmpty()) {
                        codePrepDao.upsertSetsSafe(bundle.codePrepSets)
                    }
                    if (bundle.codePrepQuestions.isNotEmpty()) {
                        codePrepDao.upsertQuestions(bundle.codePrepQuestions)
                    }
                    if (bundle.codePrepAttempts.isNotEmpty()) {
                        codePrepDao.insertAttempts(bundle.codePrepAttempts)
                    }
                } else {
                    // Record-level merge with conflict resolution & tombstone preservation
                    // 1. Merge incoming tombstones
                    if (filteredTombstones.isNotEmpty()) {
                        syncTombstoneDao.insertTombstones(filteredTombstones)
                    }
                    val allTombstones = syncTombstoneDao.getAllTombstones().associateBy { "${it.entityType}:${it.entityId}" }

                    // 2. Filter deleted study paths
                    val validStudyPaths = bundle.studyPaths.filter { path ->
                        val tombstone = allTombstones["STUDY_PATH:${path.id}"]
                        tombstone == null || path.updatedAt > tombstone.deletedAt
                    }
                    studyPathDao.upsertAllSafe(validStudyPaths)
                    moduleDao.upsertAllSafe(bundle.modules)

                    // 3. Record-level chapter merge preserving user revision ancestry ("Never silently overwrite newer user content")
                    for (remoteChapter in bundle.chapters) {
                        val tombstone = allTombstones["CHAPTER:${remoteChapter.id}"]
                        if (tombstone != null && remoteChapter.updatedAt <= tombstone.deletedAt) continue

                        val localChapter = chapterDao.getById(remoteChapter.id)
                        if (localChapter == null) {
                            chapterDao.insert(remoteChapter)
                        } else if (localChapter.markdownContent != remoteChapter.markdownContent) {
                            if (remoteChapter.updatedAt > localChapter.updatedAt) {
                                // Remote is newer: archive local content to revisions before applying remote update
                                revisionDao.insert(
                                    ChapterRevisionEntity(
                                        id = UUID.randomUUID().toString(),
                                        chapterId = localChapter.id,
                                        previousMarkdown = localChapter.markdownContent,
                                        changeReason = "Pre-sync merge local backup snapshot",
                                        timestamp = System.currentTimeMillis()
                                    )
                                )
                                chapterDao.update(remoteChapter)
                            } else {
                                // Local is newer: preserve local content, archive incoming remote to revisions
                                revisionDao.insert(
                                    ChapterRevisionEntity(
                                        id = UUID.randomUUID().toString(),
                                        chapterId = localChapter.id,
                                        previousMarkdown = remoteChapter.markdownContent,
                                        changeReason = "Remote sync conflict revision backup",
                                        timestamp = remoteChapter.updatedAt
                                    )
                                )
                            }
                        } else {
                            chapterDao.update(remoteChapter)
                        }
                    }

                    // 4. Merge revisions, links, QAs
                    revisionDao.insertAll(bundle.revisions)
                    linkDao.insertLinks(bundle.links)
                    qaDao.insertAll(bundle.qas)

                    // 5. Merge quizzes & adaptive mastery
                    if (bundle.masteryQuizzes.isNotEmpty()) masteryQuizDao.insertAll(bundle.masteryQuizzes)
                    if (bundle.learningObjectives.isNotEmpty()) adaptiveLearningDao.insertObjectives(bundle.learningObjectives)
                    if (bundle.mistakes.isNotEmpty()) bundle.mistakes.forEach { adaptiveLearningDao.insertMistake(it) }
                    if (bundle.remedials.isNotEmpty()) bundle.remedials.forEach { adaptiveLearningDao.insertRemedialLesson(it) }

                    // 7. Merge documents & chunks
                    for (remoteDoc in bundle.documents) {
                        val tombstone = allTombstones["DOCUMENT:${remoteDoc.id}"]
                        if (tombstone == null || remoteDoc.createdAt > tombstone.deletedAt) {
                            documentDao.upsertDocumentSafe(remoteDoc)
                        }
                    }
                    if (bundle.documentChunks.isNotEmpty()) {
                        documentDao.insertChunks(bundle.documentChunks)
                    }

                    // 8. Merge mock tests, attempts, token logs & exam plans
                    if (bundle.mockTests.isNotEmpty()) {
                        bundle.mockTests.forEach { remoteTest ->
                            val localTest = mockTestDao.getMockTestById(remoteTest.id)
                            mockTestDao.upsertMockTestHeaderSafe(
                                BackupBundle.mergeMockTestForSync(localTest, remoteTest)
                            )
                        }
                    }
                    if (bundle.mockTestQuestions.isNotEmpty()) {
                        mockTestDao.insertQuestions(bundle.mockTestQuestions)
                    }
                    if (bundle.mockTestAttempts.isNotEmpty()) {
                        mockTestDao.insertAttempts(bundle.mockTestAttempts)
                    }
                    if (bundle.mockTestPrompts.isNotEmpty()) {
                        val existingTestIds = mockTestDao.getAllMockTestIds().toSet()
                        val validPrompts = bundle.mockTestPrompts.filter { it.testId in existingTestIds }
                        if (validPrompts.isNotEmpty()) {
                            mockTestDao.upsertPrompts(validPrompts)
                        }
                    }
                    if (bundle.aiUsageLogs.isNotEmpty()) {
                        aiUsageDao.insertAll(bundle.aiUsageLogs)
                    }
                    if (bundle.examPlans.isNotEmpty()) {
                        examPlanDao.upsertPlansSafe(bundle.examPlans)
                    }
                    if (bundle.studyPlanTasks.isNotEmpty()) {
                        examPlanDao.insertTasks(bundle.studyPlanTasks)
                    }

                    // 9. Merge Code Prep sets, questions & attempts honoring tombstones
                    val keptCodePrepSets = bundle.codePrepSets.filter { set ->
                        val tombstone = allTombstones["CODE_PREP_SET:${set.id}"]
                        tombstone == null || set.updatedAt > tombstone.deletedAt
                    }
                    if (keptCodePrepSets.isNotEmpty()) {
                        codePrepDao.upsertSetsSafe(keptCodePrepSets)
                    }
                    val existingCodePrepSetIds = codePrepDao.getAllSetIds().toSet()
                    val validQuestions = bundle.codePrepQuestions.filter { it.setId in existingCodePrepSetIds }
                    if (validQuestions.isNotEmpty()) {
                        codePrepDao.upsertQuestions(validQuestions)
                    }
                    val validAttempts = bundle.codePrepAttempts.filter { it.setId in existingCodePrepSetIds }
                    if (validAttempts.isNotEmpty()) {
                        codePrepDao.insertAttempts(validAttempts)
                    }
                }
            }
        }
    }

    // --- Adaptive Learning (Phase 4) ---
    override fun getObjectivesForChapterFlow(chapterId: String): Flow<List<LearningObjectiveEntity>> {
        return adaptiveLearningDao.getObjectivesForChapterFlow(chapterId)
    }

    override suspend fun saveObjectives(objectives: List<LearningObjectiveEntity>) {
        withContext(Dispatchers.IO) {
            adaptiveLearningDao.insertObjectives(objectives)
        }
    }

    override suspend fun updateObjective(objective: LearningObjectiveEntity) {
        withContext(Dispatchers.IO) {
            adaptiveLearningDao.updateObjective(objective)
        }
    }

    override fun getWeakObjectivesFlow(): Flow<List<LearningObjectiveEntity>> {
        return adaptiveLearningDao.getWeakObjectivesFlow()
    }

    override suspend fun recordMistake(mistake: MistakeRecordEntity) {
        withContext(Dispatchers.IO) {
            val existing = adaptiveLearningDao.findMistakeByConcept(mistake.chapterId, mistake.conceptKey)
            if (existing != null) {
                adaptiveLearningDao.insertMistake(
                    existing.copy(
                        failureCount = existing.failureCount + 1,
                        timestamp = System.currentTimeMillis(),
                        userSelectedAnswer = mistake.userSelectedAnswer,
                        questionPrompt = mistake.questionPrompt
                    )
                )
            } else {
                adaptiveLearningDao.insertMistake(mistake)
            }
        }
    }

    override suspend fun getMistakesForChapter(chapterId: String): List<MistakeRecordEntity> {
        return withContext(Dispatchers.IO) {
            adaptiveLearningDao.getMistakesForChapter(chapterId)
        }
    }

    override fun getMistakesForPathFlow(pathId: String): Flow<List<MistakeRecordEntity>> {
        return adaptiveLearningDao.getMistakesForPathFlow(pathId)
    }

    override suspend fun saveRemedialLesson(lesson: RemedialLessonEntity) {
        withContext(Dispatchers.IO) {
            adaptiveLearningDao.insertRemedialLesson(lesson)
        }
    }

    override fun getRemedialLessonsForChapterFlow(chapterId: String): Flow<List<RemedialLessonEntity>> {
        return adaptiveLearningDao.getRemedialLessonsForChapterFlow(chapterId)
    }

    override fun getPendingRemedialLessonsFlow(): Flow<List<RemedialLessonEntity>> {
        return adaptiveLearningDao.getPendingRemedialLessonsFlow()
    }

    override suspend fun markRemedialLessonCompleted(lessonId: String) {
        withContext(Dispatchers.IO) {
            adaptiveLearningDao.markRemedialLessonCompleted(lessonId)
        }
    }

    // --- Document Intelligence (Phase 6) ---
    override fun getAllDocumentsFlow(): Flow<List<DocumentEntity>> {
        return documentDao.getAllDocumentsFlow()
    }

    override suspend fun getDocumentById(id: String): DocumentEntity? {
        return withContext(Dispatchers.IO) {
            documentDao.getDocumentById(id)
        }
    }

    override suspend fun saveDocumentWithChunks(doc: DocumentEntity, chunks: List<DocumentChunkEntity>) {
        withContext(Dispatchers.IO) {
            database.withTransaction {
                documentDao.upsertDocumentSafe(doc)
                if (chunks.isNotEmpty()) {
                    documentDao.insertChunks(chunks)
                }
            }
        }
    }

    override suspend fun getChunksForDocument(documentId: String): List<DocumentChunkEntity> {
        return withContext(Dispatchers.IO) {
            documentDao.getChunksForDocument(documentId)
        }
    }

    override suspend fun getChunksForDocuments(documentIds: List<String>): List<DocumentChunkEntity> {
        return withContext(Dispatchers.IO) {
            documentDao.getChunksForDocuments(documentIds)
        }
    }

    override suspend fun searchDocumentChunks(query: String, limit: Int): List<DocumentChunkEntity> {
        return withContext(Dispatchers.IO) {
            documentDao.searchChunksByText(query, limit)
        }
    }

    override suspend fun deleteDocument(documentId: String) {
        withContext(Dispatchers.IO) {
            database.withTransaction {
                documentDao.deleteChunksForDocument(documentId)
                documentDao.deleteDocument(documentId)
                syncTombstoneDao.insertTombstone(
                    SyncTombstoneEntity(
                        entityType = "DOCUMENT",
                        entityId = documentId,
                        deletedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    override suspend fun getAllTombstones(): List<SyncTombstoneEntity> {
        return withContext(Dispatchers.IO) {
            syncTombstoneDao.getAllTombstones()
        }
    }

    override suspend fun recordTombstone(entityType: String, entityId: String) {
        withContext(Dispatchers.IO) {
            syncTombstoneDao.insertTombstone(
                SyncTombstoneEntity(
                    entityType = entityType,
                    entityId = entityId,
                    deletedAt = System.currentTimeMillis()
                )
            )
        }
    }

    // --- Exam Prep & Mock Tests ---
    override fun getAllMockTestsFlow(): Flow<List<MockTestEntity>> {
        return mockTestDao.getAllMockTestsFlow()
    }

    override fun getMockTestsForPathFlow(pathId: String): Flow<List<MockTestEntity>> {
        return mockTestDao.getMockTestsForPathFlow(pathId)
    }

    override suspend fun getMockTestById(id: String): MockTestEntity? {
        return withContext(Dispatchers.IO) {
            mockTestDao.getMockTestById(id)
        }
    }

    override suspend fun getQuestionsForTest(testId: String): List<MockTestQuestionEntity> {
        return withContext(Dispatchers.IO) {
            mockTestDao.getQuestionsForTest(testId)
        }
    }

    override suspend fun getQuestionsForPath(pathId: String): List<MockTestQuestionEntity> {
        return withContext(Dispatchers.IO) {
            mockTestDao.getQuestionsForPath(pathId)
        }
    }

    override suspend fun getMockTestWithQuestions(id: String): MockTestWithQuestions? {
        return withContext(Dispatchers.IO) {
            mockTestDao.getMockTestWithQuestions(id)
        }
    }

    override fun getMockTestWithQuestionsFlow(id: String): Flow<MockTestWithQuestions?> {
        return mockTestDao.getMockTestWithQuestionsFlow(id)
    }

    override fun getMockTestQuestionCountsFlow(): Flow<Map<String, Int>> {
        return mockTestDao.getQuestionCountsByTestFlow().map { tuples ->
            tuples.associate { it.testId to it.questionCount }
        }
    }

    override suspend fun upsertMockTestHeader(test: MockTestEntity) {
        withContext(Dispatchers.IO) {
            mockTestDao.upsertMockTestHeaderSafe(test)
        }
    }

    override suspend fun markStaleGeneratingMockTestsPartial(activeTestIds: Set<String>) {
        withContext(Dispatchers.IO) {
            database.withTransaction {
                val candidates = mockTestDao.getMockTestsByStatus(MockTestStatus.GENERATING) +
                    mockTestDao.getMockTestsByStatus(MockTestStatus.PARTIAL)
                candidates
                    .filter { it.id !in activeTestIds }
                    .forEach { stale ->
                        val savedCount = mockTestDao.getQuestionsForTest(stale.id).size
                        when {
                            stale.totalQuestions > 0 && savedCount >= stale.totalQuestions -> {
                                val healedStatus = if (stale.totalAnswered > 0 || stale.timeSpentSeconds > 0) {
                                    MockTestStatus.IN_PROGRESS
                                } else {
                                    MockTestStatus.NOT_STARTED
                                }
                                mockTestDao.updateMockTest(stale.copy(status = healedStatus))
                            }
                            stale.status == MockTestStatus.GENERATING -> {
                                mockTestDao.updateMockTest(stale.copy(status = MockTestStatus.PARTIAL))
                            }
                        }
                    }
            }
        }
    }

    override suspend fun appendMockTestQuestions(questions: List<MockTestQuestionEntity>) {
        if (questions.isEmpty()) return
        withContext(Dispatchers.IO) {
            mockTestDao.insertQuestions(questions)
        }
    }

    override suspend fun deleteQuestionsForTest(testId: String) {
        withContext(Dispatchers.IO) {
            mockTestDao.deleteQuestionsForTest(testId)
        }
    }

    override suspend fun saveMockTestWithQuestions(test: MockTestEntity, questions: List<MockTestQuestionEntity>) {
        withContext(Dispatchers.IO) {
            database.withTransaction {
                mockTestDao.upsertMockTestHeaderSafe(test)
                if (questions.isNotEmpty()) {
                    mockTestDao.insertQuestions(questions)
                }
            }
        }
    }

    override suspend fun updateMockTest(test: MockTestEntity) {
        withContext(Dispatchers.IO) {
            mockTestDao.updateMockTest(test)
        }
    }

    override suspend fun answerMockTestQuestion(
        questionId: String,
        selectedOptionIndex: Int,
        userSelectedAnswers: List<String>
    ) {
        withContext(Dispatchers.IO) {
            if (userSelectedAnswers.isNotEmpty()) {
                mockTestDao.updateQuestionMultiAnswer(questionId, selectedOptionIndex, userSelectedAnswers)
            } else {
                mockTestDao.updateQuestionMultiAnswer(questionId, selectedOptionIndex, emptyList())
            }
        }
    }

    override suspend fun resetMockTestQuestions(testId: String) {
        withContext(Dispatchers.IO) {
            mockTestDao.resetQuestionsForTest(testId)
        }
    }

    override suspend fun toggleQuestionFlag(questionId: String, isFlagged: Boolean) {
        withContext(Dispatchers.IO) {
            mockTestDao.updateQuestionFlag(questionId, isFlagged)
        }
    }

    override suspend fun updateQuestionTimingAndVisit(questionId: String, timeSpentSeconds: Int, isVisited: Boolean) {
        withContext(Dispatchers.IO) {
            mockTestDao.updateQuestionTimingAndVisit(questionId, timeSpentSeconds, isVisited)
        }
    }

    override suspend fun replaceMockTestQuestion(question: MockTestQuestionEntity) {
        withContext(Dispatchers.IO) {
            mockTestDao.updateQuestion(question)
        }
    }

    override suspend fun saveMockTestPrompt(prompt: MockTestPromptEntity) {
        withContext(Dispatchers.IO) {
            mockTestDao.upsertPrompt(prompt)
        }
    }

    override suspend fun getPromptsForTest(testId: String): List<MockTestPromptEntity> {
        return withContext(Dispatchers.IO) {
            mockTestDao.getPromptsForTest(testId)
        }
    }

    override suspend fun deletePromptsForTest(testId: String) {
        withContext(Dispatchers.IO) {
            mockTestDao.deletePromptsForTest(testId)
        }
    }

    override suspend fun recordMockTestAttempt(attempt: MockTestAttemptEntity) {
        withContext(Dispatchers.IO) {
            mockTestDao.insertAttempt(attempt)
        }
    }

    override fun getAllMockTestAttemptsFlow(): Flow<List<MockTestAttemptEntity>> =
        mockTestDao.getAllAttemptsFlow()

    override fun getMockTestAttemptsForPathFlow(pathId: String): Flow<List<MockTestAttemptEntity>> =
        mockTestDao.getAttemptsForPathFlow(pathId)

    override fun getMockTestAttemptsForTestFlow(testId: String): Flow<List<MockTestAttemptEntity>> =
        mockTestDao.getAttemptsForTestFlow(testId)

    override suspend fun recordAiUsageLog(log: AiUsageLogEntity) {
        withContext(Dispatchers.IO) {
            aiUsageDao.insert(log)
        }
    }

    override fun getAllAiUsageLogsFlow(): Flow<List<AiUsageLogEntity>> =
        aiUsageDao.getAllLogsFlow()

    override fun getAiUsageLogsForTestFlow(testId: String): Flow<List<AiUsageLogEntity>> =
        aiUsageDao.getLogsForTestFlow(testId)

    override suspend fun clearAiUsageLogs() {
        withContext(Dispatchers.IO) {
            aiUsageDao.clearAll()
        }
    }

    override fun getAllExamPlansFlow(): Flow<List<ExamPlanEntity>> =
        examPlanDao.getAllPlansFlow()

    override suspend fun getAllExamPlans(): List<ExamPlanEntity> =
        withContext(Dispatchers.IO) { examPlanDao.getAllPlans() }

    override suspend fun getExamPlanById(id: String): ExamPlanEntity? =
        withContext(Dispatchers.IO) { examPlanDao.getPlanById(id) }

    override suspend fun saveExamPlanWithTasks(plan: ExamPlanEntity, tasks: List<StudyPlanTaskEntity>) {
        withContext(Dispatchers.IO) {
            database.withTransaction {
                examPlanDao.upsertPlanSafe(plan)
                examPlanDao.deleteTasksForPlan(plan.id)
                if (tasks.isNotEmpty()) {
                    examPlanDao.insertTasks(tasks)
                }
            }
        }
    }

    override suspend fun updateExamPlan(plan: ExamPlanEntity) {
        withContext(Dispatchers.IO) {
            examPlanDao.upsertPlanSafe(plan)
        }
    }

    override suspend fun deleteExamPlan(planId: String) {
        withContext(Dispatchers.IO) {
            examPlanDao.deletePlan(planId)
        }
    }

    override fun getTasksForPlanFlow(planId: String): Flow<List<StudyPlanTaskEntity>> =
        examPlanDao.getTasksForPlanFlow(planId)

    override fun getAllStudyPlanTasksFlow(): Flow<List<StudyPlanTaskEntity>> =
        examPlanDao.getAllTasksFlow()

    override suspend fun toggleStudyPlanTaskCompleted(taskId: String, isCompleted: Boolean) {
        withContext(Dispatchers.IO) {
            val all = examPlanDao.getAllTasks()
            val target = all.firstOrNull { it.id == taskId } ?: return@withContext
            examPlanDao.upsertTask(
                target.copy(
                    isCompleted = isCompleted,
                    completedAt = if (isCompleted) System.currentTimeMillis() else 0L
                )
            )
        }
    }

    override suspend fun deleteMockTest(id: String) {
        withContext(Dispatchers.IO) {
            database.withTransaction {
                val existingTest = mockTestDao.getMockTestById(id)
                mockTestDao.deleteMockTest(id)
                val now = System.currentTimeMillis()
                syncTombstoneDao.insertTombstone(
                    SyncTombstoneEntity(
                        entityType = "MOCK_TEST",
                        entityId = id,
                        deletedAt = now
                    )
                )
                if (existingTest != null) {
                    val parentPath = studyPathDao.getById(existingTest.pathId)
                    if (parentPath != null) {
                        val chapterCount = chapterDao.countChaptersForPath(parentPath.id)
                        val remainingTests = mockTestDao.countMockTestsForPath(parentPath.id)
                        if (parentPath.isExamPrepAnchor(chapterCount) && remainingTests == 0) {
                            studyPathDao.deleteById(parentPath.id)
                            syncTombstoneDao.insertTombstone(
                                SyncTombstoneEntity(
                                    entityType = "STUDY_PATH",
                                    entityId = parentPath.id,
                                    deletedAt = now
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    // --- Code Prep ---

    override fun getAllCodePrepSetsFlow(): Flow<List<CodePrepSetEntity>> =
        codePrepDao.getAllSetsFlow()

    override fun getCodePrepQuestionCountsFlow(): Flow<Map<String, Int>> =
        codePrepDao.getQuestionCountsBySetFlow().map { tuples ->
            tuples.associate { it.setId to it.questionCount }
        }

    override fun getCodePrepSetWithQuestionsFlow(setId: String): Flow<CodePrepSetWithQuestions?> =
        codePrepDao.getSetWithQuestionsFlow(setId).map { loaded ->
            loaded?.copy(questions = loaded.questions.sortedBy { it.questionIndex })
        }

    override suspend fun getCodePrepSetWithQuestions(setId: String): CodePrepSetWithQuestions? =
        withContext(Dispatchers.IO) {
            codePrepDao.getSetWithQuestions(setId)?.let { loaded ->
                loaded.copy(questions = loaded.questions.sortedBy { it.questionIndex })
            }
        }

    override suspend fun getQuestionsForCodePrepPath(pathId: String): List<CodePrepQuestionEntity> =
        withContext(Dispatchers.IO) {
            codePrepDao.getQuestionsForPath(pathId)
        }

    override suspend fun upsertCodePrepSetHeader(set: CodePrepSetEntity) {
        withContext(Dispatchers.IO) {
            codePrepDao.upsertSetHeaderSafe(set)
        }
    }

    override suspend fun appendCodePrepQuestions(questions: List<CodePrepQuestionEntity>) {
        if (questions.isEmpty()) return
        withContext(Dispatchers.IO) {
            codePrepDao.upsertQuestions(questions)
        }
    }

    override suspend fun saveCodePrepSetWithQuestions(
        set: CodePrepSetEntity,
        questions: List<CodePrepQuestionEntity>
    ) {
        withContext(Dispatchers.IO) {
            database.withTransaction {
                codePrepDao.upsertSetHeaderSafe(set)
                codePrepDao.deleteQuestionsForSet(set.id)
                if (questions.isNotEmpty()) {
                    codePrepDao.upsertQuestions(questions)
                }
            }
        }
    }

    override suspend fun updateCodePrepSet(set: CodePrepSetEntity) {
        withContext(Dispatchers.IO) {
            codePrepDao.upsertSetHeaderSafe(set)
        }
    }

    override suspend fun replaceCodePrepQuestion(question: CodePrepQuestionEntity) {
        withContext(Dispatchers.IO) {
            codePrepDao.upsertQuestion(question)
        }
    }

    override suspend fun saveCodePrepDraft(questionId: String, userCode: String) {
        withContext(Dispatchers.IO) {
            codePrepDao.updateDraft(questionId, userCode, System.currentTimeMillis())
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
            codePrepDao.updateValidationResult(
                questionId = questionId,
                userCode = userCode,
                validationStatus = validationStatus,
                feedbackJson = feedbackJson,
                attemptsCount = attemptsCount,
                solutionRevealedInt = if (solutionRevealed) 1 else 0,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    override suspend fun markCodePrepSolutionRevealed(questionId: String) {
        withContext(Dispatchers.IO) {
            codePrepDao.markSolutionRevealed(questionId, System.currentTimeMillis())
        }
    }

    override suspend fun resetCodePrepSetProgress(setId: String) {
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            database.withTransaction {
                codePrepDao.resetQuestionsProgress(
                    setId = setId,
                    unansweredStatus = CodePrepValidationStatus.UNANSWERED,
                    updatedAt = now
                )
                codePrepDao.resetSetProgress(
                    setId = setId,
                    notStartedStatus = CodePrepSessionStatus.NOT_STARTED,
                    updatedAt = now
                )
            }
        }
    }

    override suspend fun markStaleGeneratingCodePrepSetsPartial(activeSetIds: Set<String>) {
        withContext(Dispatchers.IO) {
            database.withTransaction {
                val generatingSets = codePrepDao.getSetsByStatus(CodePrepSessionStatus.GENERATING)
                val now = System.currentTimeMillis()
                for (set in generatingSets) {
                    if (set.id in activeSetIds) continue
                    val count = codePrepDao.countQuestionsForSet(set.id)
                    if (count > 0) {
                        codePrepDao.updateSet(set.copy(status = CodePrepSessionStatus.PARTIAL, updatedAt = now))
                    } else {
                        codePrepDao.deleteSet(set.id)
                    }
                }
            }
        }
    }

    override suspend fun deleteCodePrepSet(setId: String) {
        withContext(Dispatchers.IO) {
            database.withTransaction {
                codePrepDao.deleteSet(setId)
                syncTombstoneDao.insertTombstone(
                    SyncTombstoneEntity(
                        entityType = "CODE_PREP_SET",
                        entityId = setId,
                        deletedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    override suspend fun recordCodePrepAttempt(attempt: CodePrepAttemptEntity) {
        withContext(Dispatchers.IO) {
            codePrepDao.insertAttempt(attempt)
        }
    }

    override fun getAllCodePrepAttemptsFlow(): Flow<List<CodePrepAttemptEntity>> =
        codePrepDao.getAllAttemptsFlow()
}
