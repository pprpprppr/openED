package org.opened.app.core.ai

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.opened.app.core.ai.provider.AiCompletionResponse
import org.opened.app.core.ai.provider.AiUsageAttribution
import org.opened.app.core.ai.provider.NonRetryableHttpException
import org.opened.app.core.ai.provider.withAiUsageAttribution
import org.opened.app.core.database.entity.AiUsageFeature
import org.opened.app.core.database.entity.ChapterEntity
import org.opened.app.core.database.entity.ChapterQaEntity
import org.opened.app.core.database.entity.ChapterRevisionEntity
import org.opened.app.core.database.entity.ExamCategory
import org.opened.app.core.database.entity.MockTestEntity
import org.opened.app.core.database.entity.MockTestPromptEntity
import org.opened.app.core.database.entity.MockTestQuestionEntity
import org.opened.app.core.database.entity.MockTestStatus
import org.opened.app.core.database.entity.ModuleEntity
import org.opened.app.core.database.entity.QuestionType
import org.opened.app.core.database.entity.StudyPathEntity
import org.opened.app.core.database.model.ChapterStatus
import org.opened.app.core.database.model.ExamPatternCatalog
import org.opened.app.core.database.model.ExamPatternConfig
import org.opened.app.core.database.model.ExamSectionConfig
import org.opened.app.core.database.model.resolvePromotedCourseLevel
import org.opened.app.core.platform.UserPreferencesStore
import org.opened.app.domain.repository.OpenEDRepository
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class GenerationProgress(
    val done: Int = 0,
    val total: Int = 0,
    val attempt: Int = 1,
    val status: String = ""
)

@Singleton
class AiLearningEngine @Inject constructor(
    private val multiAiClient: MultiAiClient,
    private val repository: OpenEDRepository,
    private val preferencesRepository: UserPreferencesStore
) {
    private val _generationProgress = MutableStateFlow(GenerationProgress())
    val generationProgress: StateFlow<GenerationProgress> = _generationProgress.asStateFlow()

    private val activeGeneratingTestIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val usagePersistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        multiAiClient.capabilityRegistry.tokenUsageTracker.setPersistenceListener { log ->
            usagePersistenceScope.launch {
                runCatching { repository.recordAiUsageLog(log) }
            }
        }
    }

    fun activeGeneratingTestIdsSnapshot(): Set<String> = activeGeneratingTestIds.toSet()
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        allowTrailingComma = true
        coerceInputValues = true
    }

    fun detectAcademicDomain(
        topic: String,
        courseTitle: String = "",
        chapterTitle: String = ""
    ): AcademicDomain {
        return AcademicDomainClassifier.detectAcademicDomain(topic, courseTitle, chapterTitle)
    }

    fun buildSystemInstruction(
        prefs: org.opened.app.core.datastore.UserPreferences,
        userLevel: String,
        domain: AcademicDomain = AcademicDomain.GENERAL_INTERDISCIPLINARY,
        tutorPersonaOverride: String? = null,
        customInstructionsOverride: String? = null
    ): String {
        val baseInstruction = org.opened.app.core.datastore.UserPreferences.DEFAULT_SYSTEM_INSTRUCTIONS
        val personaInstruction = resolveTutorPersonaInstruction(tutorPersonaOverride)
        val globalCustom = prefs.customSystemInstructions.trim()
            .takeIf { it.isNotBlank() && it != baseInstruction }
        val courseCustom = customInstructionsOverride?.trim()
            ?.takeIf { it.isNotBlank() && it != baseInstruction && it != globalCustom }
        val allowCode = domain == AcademicDomain.SOFTWARE_AND_CS ||
            customPromptExplicitlyRequestsCode(courseCustom)

        val layeredInstruction = buildList {
            add(baseInstruction)
            if (!personaInstruction.isNullOrBlank()) {
                add("TUTOR PERSONA:\n$personaInstruction")
            }
            if (!globalCustom.isNullOrBlank()) {
                add("GLOBAL CUSTOM INSTRUCTIONS:\n$globalCustom")
            }
            if (!courseCustom.isNullOrBlank()) {
                add(
                    "COURSE-LEVEL SYSTEM INSTRUCTIONS (takes precedence over global custom instructions if they conflict):\n$courseCustom"
                )
            }
        }.joinToString("\n\n")

        return getEffectiveSystemInstruction(
            baseInstruction = layeredInstruction,
            userLevel = userLevel,
            domain = domain,
            learningLanguage = prefs.learningLanguage,
            bilingualTerminology = prefs.bilingualTerminologyEnabled,
            allowCodeInNonCs = allowCode && domain != AcademicDomain.SOFTWARE_AND_CS
        )
    }

    internal fun resolveTutorPersonaInstruction(tutorPersonaOverride: String?): String? {
        val trimmed = tutorPersonaOverride?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val matched = TutorPersonaRegistry.ALL_PERSONAS.firstOrNull {
            it.id.equals(trimmed, ignoreCase = true)
        }
        return when {
            matched == null -> trimmed
            matched.id == TutorPersonaRegistry.CUSTOM.id -> null
            else -> matched.instruction.trim().ifBlank { null }
        }
    }

    fun customPromptExplicitlyRequestsCode(customPrompt: String?): Boolean {
        if (customPrompt.isNullOrBlank()) return false
        val negationRegex = Regex("""\b(no|not|don't|never|without|forbid|avoid|ban)\b""")
        val positiveRegex = Regex("""\b(include|add|show|use|with|allow|generate|write|provide|demonstrate|run)\b[\s\S]{0,40}\b(code|python|javascript|typescript|sql|r\s+script|programming|scripts?|snippets?)\b""")
        return customPrompt.lowercase()
            .split(Regex("""[.!?;,\n]+"""))
            .any { clause ->
                val trimmed = clause.trim()
                trimmed.isNotEmpty() && !negationRegex.containsMatchIn(trimmed) && positiveRegex.containsMatchIn(trimmed)
            }
    }

    internal fun getEffectiveSystemInstruction(
        baseInstruction: String,
        userLevel: String,
        domain: AcademicDomain = AcademicDomain.GENERAL_INTERDISCIPLINARY,
        learningLanguage: String = "English",
        bilingualTerminology: Boolean = false,
        allowCodeInNonCs: Boolean = false
    ): String {
        val isBeginner = normalizeLevel(userLevel) == LearnerLevel.BEGINNER

        val technicalRule = if (domain == AcademicDomain.SOFTWARE_AND_CS) {
            """
TECHNICAL COURSE RULE:
- Open with what the thing is and why a practitioner needs it, in at most 3 sentences.
- Do NOT use cognitive psychology, epistemology, philosophy, cybernetics, history of ideas or 'human intuition' framing unless the topic is literally about them.
- No everyday-life analogies (rooms, kitchens, libraries) for intermediate/advanced learners. Beginners get at most ONE short analogy (max 3 sentences).
- Prefer, in order: runnable code/config, CLI commands with expected output, comparison tables, architecture diagrams, common errors and fixes, best practices.
- Every concept needs a concrete example from real tools, commands or code.
- Code blocks are required and expected in this course.
""".trimIndent()
        } else {
            ""
        }

        val nonCodeRule = if (domain != AcademicDomain.SOFTWARE_AND_CS && !allowCodeInNonCs) {
            """
DISCIPLINE INTEGRITY & NON-PROGRAMMING RULE:
This course is in the discipline of ${domain.displayName}.
STRICTLY FORBID generating Python, JavaScript, C++, or any programming code blocks (```python, ```javascript, etc.) or pseudocode!
Do not force software engineering or programming paradigms into this academic discipline. Use discipline-authentic models, case studies, formulas ($$...$$) if mathematically necessary, or Markdown tables.
""".trimIndent()
        } else {
            ""
        }

        val beginnerRule = if (isBeginner) {
            val analogyGuidance = if (domain == AcademicDomain.SOFTWARE_AND_CS) {
                "at most one brief everyday analogy (max 3 sentences) before switching to concrete examples"
            } else {
                "relatable analogies"
            }
            """
CRITICAL PEDAGOGY RULE: The learner is a COMPLETE BEGINNER. Override any general instructions asking for excessive complexity or deep internals. Use plain, everyday English, zero unexplained jargon, $analogyGuidance, and gradual step-by-step examples.
""".trimIndent()
        } else {
            ""
        }

        val languageRule = if (!learningLanguage.equals("English", ignoreCase = true)) {
            """
GLOBAL LOCALIZATION RULE:
Teach and generate all lesson content, explanations, and concepts natively in $learningLanguage.
${if (bilingualTerminology) "BILINGUAL TECHNICAL ACCESSIBILITY: When introducing key concepts or specialized domain terms, display the $learningLanguage terminology alongside the standard English terminology in parentheses (e.g. 'Termino (English Term)')." else ""}
""".trimIndent()
        } else {
            ""
        }

        return listOf(baseInstruction, languageRule, technicalRule, nonCodeRule, beginnerRule).filter { it.isNotBlank() }.joinToString("\n\n")
    }

    suspend fun generateDiagnosticQuestions(
        topic: String,
        tutorPersonaOverride: String? = null,
        customInstructionsOverride: String? = null
    ): Result<List<DiagnosticQuestion>> = withContext(Dispatchers.IO) {
        runCatching {
            val prefs = preferencesRepository.userPreferencesFlow.first()
            val domain = AcademicDomainClassifier.detectAcademicDomain(topic)
            val prompt = Prompts.diagnosticInterviewPrompt(topic)
            val effectiveSystemInstruction = buildSystemInstruction(
                prefs = prefs,
                userLevel = "INTERMEDIATE",
                domain = domain,
                tutorPersonaOverride = tutorPersonaOverride,
                customInstructionsOverride = customInstructionsOverride
            )

            val rawOutput = withAiUsageAttribution(AiUsageFeature.SYLLABUS) {
                multiAiClient.generateContent(
                    systemInstruction = effectiveSystemInstruction,
                    prompt = prompt,
                    isJson = true
                )
            }
            val cleanedJson = cleanJsonOutput(rawOutput)
            val response = json.decodeFromString(DiagnosticQuestionsResponse.serializer(), cleanedJson)
            val seenIds = mutableSetOf<String>()
            response.questions.mapIndexed { index, q ->
                val candidateId = q.id.trim()
                val uniqueId = if (candidateId.isBlank() || !seenIds.add(candidateId)) {
                    var fallback = "q_${index + 1}"
                    while (!seenIds.add(fallback)) {
                        fallback = "${fallback}_x"
                    }
                    fallback
                } else {
                    candidateId
                }
                q.copy(id = uniqueId)
            }
        }
    }

    suspend fun generateSyllabus(
        topic: String,
        userLevel: String,
        answers: Map<String, List<String>>,
        domainOverride: AcademicDomain? = null,
        tutorPersonaOverride: String? = null,
        customInstructionsOverride: String? = null
    ): Result<SyllabusResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val prefs = preferencesRepository.userPreferencesFlow.first()
            val domain = domainOverride ?: AcademicDomainClassifier.detectAcademicDomain(topic)
            val summaryBuilder = StringBuilder()
            summaryBuilder.append("User Self-Assessed Level: $userLevel\n")
            for ((q, ansList) in answers) {
                summaryBuilder.append("- $q: ${ansList.joinToString(", ")}\n")
            }

            val prompt = Prompts.syllabusGenerationPrompt(topic, userLevel, summaryBuilder.toString(), domain)
            val effectiveSystemInstruction = buildSystemInstruction(
                prefs = prefs,
                userLevel = userLevel,
                domain = domain,
                tutorPersonaOverride = tutorPersonaOverride,
                customInstructionsOverride = customInstructionsOverride
            )
            val rawOutput = withAiUsageAttribution(AiUsageFeature.SYLLABUS) {
                multiAiClient.generateContent(
                    systemInstruction = effectiveSystemInstruction,
                    prompt = prompt,
                    isJson = true,
                    taskType = org.opened.app.core.ai.provider.AiTaskType.CURRICULUM_SYNTHESIS
                )
            }
            val cleanedJson = cleanJsonOutput(rawOutput)
            val parsed = json.decodeFromString(SyllabusResponse.serializer(), cleanedJson)
            val resolvedDomain = domainOverride ?: AcademicDomainClassifier.resolveCourseDomain(
                topic = topic.ifBlank { parsed.topic },
                courseTitle = parsed.title,
                fallbackDomain = parsed.domain
            )
            parsed.copy(
                userLevel = userLevel.ifBlank { parsed.userLevel },
                domain = resolvedDomain.name
            )
        }
    }

    private fun buildModulesWithChapters(
        pathId: String,
        syllabus: SyllabusResponse,
        startingModuleIndex: Int = 0
    ): List<Pair<ModuleEntity, List<ChapterEntity>>> =
        syllabus.modules.mapIndexed { modIndex, modItem ->
            val moduleId = UUID.randomUUID().toString()
            val moduleEntity = ModuleEntity(
                id = moduleId,
                pathId = pathId,
                title = modItem.title,
                orderIndex = startingModuleIndex + modIndex,
                summary = modItem.summary
            )
            val chapterEntities = modItem.chapters.mapIndexed { chIndex, chItem ->
                ChapterEntity(
                    id = UUID.randomUUID().toString(),
                    moduleId = moduleId,
                    pathId = pathId,
                    title = chItem.title,
                    orderIndex = chIndex,
                    markdownContent = "",
                    summary = chItem.summary,
                    status = ChapterStatus.PENDING
                )
            }
            moduleEntity to chapterEntities
        }

    suspend fun persistGeneratedSyllabus(syllabus: SyllabusResponse, customPrompt: String = ""): String = withContext(Dispatchers.IO) {
        val pathId = UUID.randomUUID().toString()
        val resolvedDomain = AcademicDomainClassifier.resolveCourseDomain(
            topic = syllabus.topic,
            courseTitle = syllabus.title,
            fallbackDomain = syllabus.domain
        )
        val studyPath = StudyPathEntity(
            id = pathId,
            title = syllabus.title,
            topic = syllabus.topic,
            userLevel = resolvePromotedCourseLevel(syllabus.userLevel),
            learningGoalsJson = json.encodeToString(syllabus.prerequisites),
            progress = 0f,
            customPrompt = customPrompt,
            domain = resolvedDomain.name
        )
        val modulesWithChapters = buildModulesWithChapters(pathId, syllabus)
        repository.saveStudyPathWithModules(studyPath, modulesWithChapters)
        pathId
    }

    /**
     * Promotes an existing (possibly EXAM_PREP anchor) path into a full course in place
     * by attaching the generated modules/chapters and clearing any EXAM_PREP userLevel.
     */
    suspend fun populateExistingCourseFromSyllabus(pathId: String, syllabus: SyllabusResponse): String = withContext(Dispatchers.IO) {
        val existingWithModules = requireNotNull(repository.getStudyPathWithModules(pathId)) {
            "Course not found: $pathId"
        }
        val existingPath = existingWithModules.studyPath
        val promotedLevel = resolvePromotedCourseLevel(
            currentLevel = existingPath.userLevel,
            suggestedLevel = syllabus.userLevel
        )
        val resolvedDomain = AcademicDomainClassifier.parseDomainOrNull(existingPath.domain)
            ?.takeIf { it != AcademicDomain.GENERAL_INTERDISCIPLINARY }
            ?: AcademicDomainClassifier.resolveCourseDomain(
                topic = existingPath.topic.ifBlank { syllabus.topic },
                courseTitle = existingPath.title.ifBlank { syllabus.title },
                fallbackDomain = syllabus.domain
            )
        val startingModuleIndex = existingWithModules.modules.size
        val modulesWithChapters = buildModulesWithChapters(pathId, syllabus, startingModuleIndex)
        repository.promoteStudyPathWithModules(
            pathId = pathId,
            promotedUserLevel = promotedLevel,
            learningGoalsJson = json.encodeToString(syllabus.prerequisites),
            modulesWithChapters = modulesWithChapters,
            promotedDomain = resolvedDomain.name
        )
        pathId
    }

    suspend fun expandCourseSyllabus(pathId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val pathWithModules = requireNotNull(repository.getStudyPathWithModules(pathId)) { "Course not found: $pathId" }
            val prefs = preferencesRepository.userPreferencesFlow.first()
            val studyPath = pathWithModules.studyPath

            val existingOutline = pathWithModules.sortedModules.map { modWithChapters ->
                modWithChapters.module.title to modWithChapters.sortedChapters.map { it.title }
            }

            val domain = AcademicDomainClassifier.resolveStudyPathDomain(studyPath)
            val prompt = Prompts.expandCoursePrompt(
                courseTitle = studyPath.title,
                topic = studyPath.topic,
                userLevel = studyPath.userLevel,
                existingModulesWithChapters = existingOutline,
                domain = domain
            )

            val effectiveSystemInstruction = buildSystemInstruction(
                prefs = prefs,
                userLevel = studyPath.userLevel,
                domain = domain,
                customInstructionsOverride = studyPath.customPrompt.ifBlank { null }
            )
            val rawOutput = withAiUsageAttribution(AiUsageFeature.SYLLABUS) {
                multiAiClient.generateContent(
                    systemInstruction = effectiveSystemInstruction,
                    prompt = prompt,
                    isJson = true,
                    taskType = org.opened.app.core.ai.provider.AiTaskType.CURRICULUM_SYNTHESIS
                )
            }
            val cleanedJson = cleanJsonOutput(rawOutput)
            val response = json.decodeFromString(ExpandCourseResponse.serializer(), cleanedJson)

            val currentModuleCount = pathWithModules.modules.size
            val newModulesWithChapters = mutableListOf<Pair<ModuleEntity, List<ChapterEntity>>>()

            response.modules.take(2).forEachIndexed { index, modItem ->
                val newOrderIndex = currentModuleCount + index
                val moduleId = UUID.randomUUID().toString()
                val moduleEntity = ModuleEntity(
                    id = moduleId,
                    pathId = pathId,
                    title = modItem.title,
                    orderIndex = newOrderIndex,
                    summary = modItem.summary
                )
                val chapterEntities = modItem.chapters.mapIndexed { chIndex, chItem ->
                    ChapterEntity(
                        id = UUID.randomUUID().toString(),
                        moduleId = moduleId,
                        pathId = pathId,
                        title = chItem.title,
                        orderIndex = chIndex,
                        markdownContent = "",
                        summary = chItem.summary,
                        status = ChapterStatus.PENDING
                    )
                }
                newModulesWithChapters.add(Pair(moduleEntity, chapterEntities))
            }

            if (newModulesWithChapters.isNotEmpty()) {
                repository.appendModulesWithChapters(pathId, newModulesWithChapters)
            }
        }
    }

    fun streamChapterContent(
        chapterId: String,
        userLevelOverride: String? = null,
        domainOverride: AcademicDomain? = null
    ): Flow<String> = flow {
        val chapter = requireNotNull(repository.getChapter(chapterId)) { "Chapter not found: $chapterId" }
        val pathWithModules = requireNotNull(repository.getStudyPathWithModules(chapter.pathId)) { "Path not found" }
        val currentModule = pathWithModules.modules.find { it.module.id == chapter.moduleId }?.module

        val orderedModules = pathWithModules.sortedModules
        val orderedChapters = orderedModules.flatMap { it.sortedChapters }
        val currentIdx = orderedChapters.indexOfFirst { it.id == chapterId }
        val previousChapterSummary = orderedChapters.getOrNull(currentIdx - 1)?.let { formatAdjacentChapterSummary(it) }
        val nextChapterSummary = orderedChapters.getOrNull(currentIdx + 1)?.let { formatAdjacentChapterSummary(it) }

        val currentModuleOrder = currentModule?.orderIndex ?: 0
        val sameModuleChapterTitles = orderedModules
            .firstOrNull { it.module.id == chapter.moduleId }
            ?.sortedChapters
            ?.filter { it.id != chapterId }
            ?.map { it.title }
            .orEmpty()
        val otherModuleChapterTitles = orderedModules
            .filter { it.module.id != chapter.moduleId }
            .sortedBy { kotlin.math.abs(it.module.orderIndex - currentModuleOrder) }
            .flatMap { it.sortedChapters }
            .filter { it.id != chapterId }
            .map { it.title }

        if (chapter.markdownContent.isNotBlank()) {
            repository.addChapterRevision(
                chapterId = chapterId,
                previousMarkdown = chapter.markdownContent,
                changeReason = "Pre-regeneration backup snapshot"
            )
        }

        repository.updateChapterStatus(chapterId, ChapterStatus.GENERATING)

        val domain = domainOverride ?: AcademicDomainClassifier.resolveStudyPathDomain(pathWithModules.studyPath)
        val effectiveUserLevel = userLevelOverride?.takeIf { it.isNotBlank() } ?: pathWithModules.studyPath.userLevel
        val allowCodeInNonCs = domain != AcademicDomain.SOFTWARE_AND_CS &&
            customPromptExplicitlyRequestsCode(pathWithModules.studyPath.customPrompt)
        val prefs = preferencesRepository.userPreferencesFlow.first()
        val effectiveSystemInstruction = buildSystemInstruction(
            prefs = prefs,
            userLevel = effectiveUserLevel,
            domain = domain,
            customInstructionsOverride = pathWithModules.studyPath.customPrompt.ifBlank { null }
        )
        // ChapterEntity does not persist syllabus keyConcepts yet; Prompts.kt omits the line when empty.
        val prompt = Prompts.chapterContentPrompt(
            courseTitle = pathWithModules.studyPath.title,
            topic = pathWithModules.studyPath.topic,
            userLevel = effectiveUserLevel,
            moduleTitle = currentModule?.title ?: "Module",
            chapterTitle = chapter.title,
            chapterSummary = chapter.summary,
            keyConcepts = emptyList(),
            otherChapterTitles = otherModuleChapterTitles,
            sameModuleChapterTitles = sameModuleChapterTitles,
            previousChapterSummary = previousChapterSummary,
            nextChapterSummary = nextChapterSummary,
            domain = domain,
            allowCodeInNonCs = allowCodeInNonCs
        )

        val accumulatedText = StringBuilder()
        try {
            multiAiClient.streamGenerateContent(
                systemInstruction = effectiveSystemInstruction,
                prompt = prompt,
                taskType = org.opened.app.core.ai.provider.AiTaskType.CHAPTER_LESSON
            ).flowOn(AiUsageAttribution(AiUsageFeature.CHAPTER, pathId = chapter.pathId)).collect { chunk ->
                accumulatedText.append(chunk)
                emit(chunk)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            throw e
        } finally {
            kotlinx.coroutines.withContext(NonCancellable) {
                var markdownToSave = accumulatedText.toString().trim()
                if (markdownToSave.isNotEmpty()) {
                    if (domain != AcademicDomain.SOFTWARE_AND_CS && !allowCodeInNonCs) {
                        markdownToSave = sanitizeNonCsCodeBlocks(markdownToSave)
                    }
                    markdownToSave = org.opened.app.core.source.EducationalDisclaimerManager.injectDisclaimerIfNeeded(markdownToSave, domain)
                    repository.updateChapterContent(chapterId, markdownToSave, ChapterStatus.COMPLETED)
                } else {
                    repository.updateChapterStatus(chapterId, ChapterStatus.PENDING)
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun formatAdjacentChapterSummary(chapter: ChapterEntity): String {
        val cleanSummary = chapter.summary.trim().replace(Regex("\\s+"), " ").take(180)
        return if (cleanSummary.isNotEmpty()) "${chapter.title} — $cleanSummary" else chapter.title
    }

    fun sanitizeNonCsCodeBlocks(markdown: String): String {
        val fencedBlockRegex = Regex("""```([a-zA-Z0-9_+#-]+)[^\n]*\n[\s\S]*?```""", RegexOption.IGNORE_CASE)
        if (!fencedBlockRegex.containsMatchIn(markdown)) return markdown

        val preservedFences = setOf("mermaid", "diagram", "chart", "plot", "math", "latex", "tex")
        val disallowedLangs = setOf("python", "py", "javascript", "js", "typescript", "ts", "c", "cpp", "c++", "java", "rust", "go", "csharp", "cs", "kotlin")

        return fencedBlockRegex.replace(markdown) { matchResult ->
            val lang = matchResult.groupValues[1].lowercase()
            if (lang in preservedFences || lang !in disallowedLangs) {
                matchResult.value
            } else {
                val inner = matchResult.value
                    .lines()
                    .drop(1)
                    .dropLast(1)
                    .joinToString("\n")
                    .trim()
                "> [!NOTE] Conceptual Model\n> ${inner.replace("\n", "\n> ")}"
            }
        }
    }

    suspend fun refineChapterContent(
        chapterId: String,
        selectedText: String,
        action: RefineAction,
        customInstruction: String? = null,
        userLevelOverride: String? = null,
        domainOverride: AcademicDomain? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val chapter = requireNotNull(repository.getChapter(chapterId)) { "Chapter not found" }
            val studyPath = repository.getStudyPathWithModules(chapter.pathId)?.studyPath
            val domain = domainOverride ?: AcademicDomainClassifier.resolveStudyPathDomain(studyPath)
            val effectiveUserLevel = userLevelOverride?.takeIf { it.isNotBlank() } ?: (studyPath?.userLevel ?: "BEGINNER")
            val prefs = preferencesRepository.userPreferencesFlow.first()
            val effectiveSystemInstruction = buildSystemInstruction(
                prefs = prefs,
                userLevel = effectiveUserLevel,
                domain = domain,
                customInstructionsOverride = studyPath?.customPrompt?.ifBlank { null }
            )

            val prompt = Prompts.inlineRefinePrompt(
                chapterContext = chapter.markdownContent,
                selectedText = selectedText,
                action = action,
                customInstruction = customInstruction,
                userLevel = effectiveUserLevel,
                domain = domain
            )

            var replacement = withAiUsageAttribution(AiUsageFeature.REFINE_QA, pathId = chapter.pathId) {
                multiAiClient.generateContent(
                    systemInstruction = effectiveSystemInstruction,
                    prompt = prompt,
                    isJson = false,
                    taskType = org.opened.app.core.ai.provider.AiTaskType.REFINEMENT_QA
                )
            }.trim()

            val allowCodeInNonCs = domain != AcademicDomain.SOFTWARE_AND_CS &&
                customPromptExplicitlyRequestsCode(studyPath?.customPrompt)
            if (domain != AcademicDomain.SOFTWARE_AND_CS && !allowCodeInNonCs) {
                replacement = sanitizeNonCsCodeBlocks(replacement)
            }

            // Save previous version to history
            val reasonLabel = when (action) {
                RefineAction.SIMPLIFY -> "Simplified explanation"
                RefineAction.ADD_CODE_MATH -> "Added code & math rigor"
                RefineAction.FACT_CHECK_CORRECT -> "Fact-checked & corrected"
                RefineAction.CUSTOM -> customInstruction?.take(50) ?: "Custom refinement"
            }
            repository.addChapterRevision(chapterId, chapter.markdownContent, reasonLabel)

            // Mutate content in place
            val updatedContent = if (selectedText.isNotBlank() && chapter.markdownContent.contains(selectedText)) {
                chapter.markdownContent.replace(selectedText, replacement)
            } else {
                replacement
            }

            repository.updateChapterContent(chapterId, updatedContent, ChapterStatus.COMPLETED)
            replacement
        }
    }

    suspend fun askSocraticQuestion(
        chapterId: String,
        question: String
    ): Result<ChapterQaEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val chapter = requireNotNull(repository.getChapter(chapterId)) { "Chapter not found" }
            val prefs = preferencesRepository.userPreferencesFlow.first()

            val studyPath = repository.getStudyPathWithModules(chapter.pathId)?.studyPath
            val domain = AcademicDomainClassifier.resolveStudyPathDomain(studyPath)
            val prompt = Prompts.socraticQaPrompt(
                chapterTitle = chapter.title,
                chapterContent = chapter.markdownContent,
                userQuestion = question,
                domain = domain
            )

            val effectiveSystemInstruction = buildSystemInstruction(
                prefs = prefs,
                userLevel = studyPath?.userLevel?.takeIf { it.isNotBlank() } ?: "INTERMEDIATE",
                domain = domain,
                customInstructionsOverride = studyPath?.customPrompt?.ifBlank { null }
            )

            val answer = withAiUsageAttribution(AiUsageFeature.REFINE_QA, pathId = chapter.pathId) {
                multiAiClient.generateContent(
                    systemInstruction = effectiveSystemInstruction,
                    prompt = prompt,
                    isJson = false,
                    taskType = org.opened.app.core.ai.provider.AiTaskType.REFINEMENT_QA
                )
            }.trim()
            repository.addChapterQa(chapterId, question, answer)
        }
    }

    suspend fun appendQaToChapter(chapterId: String, qa: ChapterQaEntity): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val chapter = requireNotNull(repository.getChapter(chapterId)) { "Chapter not found" }
            val calloutBlock = """

> [!NOTE] Deep-Dive Q&A: ${qa.userQuestion}
> 
> ${qa.aiAnswer.replace("\n", "\n> ")}
""".trimIndent()

            val updatedContent = "${chapter.markdownContent.trimEnd()}\n\n$calloutBlock\n"
            repository.addChapterRevision(chapterId, chapter.markdownContent, "Appended Socratic Q&A to chapter")
            repository.updateChapterContent(chapterId, updatedContent, ChapterStatus.COMPLETED)
            repository.markQaAsMerged(qa.id, true)
        }
    }

    private fun cleanJsonOutput(raw: String): String {
        return JsonRepairer.cleanAndRepairJson(raw)
    }

    // -------------------------------------------------------------------------
    // Feature 2: Adaptive Quiz
    // -------------------------------------------------------------------------

    suspend fun generateAdaptiveQuiz(chapterId: String): Result<AdaptiveQuizResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val chapter = requireNotNull(repository.getChapter(chapterId)) { "Chapter not found" }
            require(chapter.markdownContent.isNotBlank()) { "Chapter has no content yet." }
            val prefs = preferencesRepository.userPreferencesFlow.first()
            val studyPath = repository.getStudyPathWithModules(chapter.pathId)?.studyPath
            val effectiveSystemInstruction = buildSystemInstruction(
                prefs = prefs,
                userLevel = studyPath?.userLevel ?: "INTERMEDIATE",
                customInstructionsOverride = studyPath?.customPrompt?.ifBlank { null }
            )

            val prompt = Prompts.adaptiveQuizPrompt(chapter.title, chapter.markdownContent)
            val raw = withAiUsageAttribution(AiUsageFeature.MASTERY, pathId = chapter.pathId) {
                multiAiClient.generateContent(
                    systemInstruction = effectiveSystemInstruction,
                    prompt = prompt,
                    isJson = true,
                    taskType = org.opened.app.core.ai.provider.AiTaskType.FLASHCARDS_QUIZ
                )
            }
            val cleaned = cleanJsonOutput(raw)
            json.decodeFromString(AdaptiveQuizResponse.serializer(), cleaned)
        }
    }

    // -------------------------------------------------------------------------
    // Feature 2b: Feynman Evaluation
    // -------------------------------------------------------------------------

    suspend fun evaluateFeynmanExplanation(
        chapterId: String,
        userExplanation: String
    ): Result<FeynmanEvaluationResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val chapter = requireNotNull(repository.getChapter(chapterId)) { "Chapter not found" }
            val prefs = preferencesRepository.userPreferencesFlow.first()
            val studyPath = repository.getStudyPathWithModules(chapter.pathId)?.studyPath
            val effectiveSystemInstruction = buildSystemInstruction(
                prefs = prefs,
                userLevel = studyPath?.userLevel ?: "INTERMEDIATE",
                customInstructionsOverride = studyPath?.customPrompt?.ifBlank { null }
            )

            val prompt = Prompts.feynmanEvaluationPrompt(chapter.title, chapter.markdownContent, userExplanation)
            val raw = withAiUsageAttribution(AiUsageFeature.MASTERY, pathId = chapter.pathId) {
                multiAiClient.generateContent(
                    systemInstruction = effectiveSystemInstruction,
                    prompt = prompt,
                    isJson = true,
                    taskType = org.opened.app.core.ai.provider.AiTaskType.FLASHCARDS_QUIZ
                )
            }
            val cleaned = cleanJsonOutput(raw)
            json.decodeFromString(FeynmanEvaluationResponse.serializer(), cleaned)
        }
    }

    // -------------------------------------------------------------------------
    // AI System Instruction Prompt Architect
    // -------------------------------------------------------------------------

    suspend fun generateSystemInstruction(
        userNotes: String,
        targetSubject: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val prompt = Prompts.generateSystemInstructionPrompt(userNotes, targetSubject)
            val systemInstruction = """
You are an expert pedagogical prompt engineer. Generate an actionable, concise, and structured system instruction prompt for an AI personal tutor based on the user's requirements. Output ONLY the raw instruction text without commentary or markdown code fences.
            """.trimIndent()
            val rawOutput = withAiUsageAttribution(AiUsageFeature.PROMPT_ARCHITECT) {
                multiAiClient.generateContent(
                    systemInstruction = systemInstruction,
                    prompt = prompt,
                    isJson = false,
                    taskType = org.opened.app.core.ai.provider.AiTaskType.GENERAL
                )
            }
            rawOutput.trim()
                .removeSurrounding("```markdown", "```")
                .removeSurrounding("```", "```")
                .trim()
        }
    }

    // -------------------------------------------------------------------------
    // Exam Prep & Mock Test Generator
    // -------------------------------------------------------------------------

    data class ParsedMockTestBatch(
        val questions: List<MockTestQuestionItem>,
        val discardedTrailingOrInvalidCount: Int,
        val wasTruncated: Boolean
    )

    suspend fun generateMockTestBatch(
        courseTitle: String,
        courseTopic: String,
        examCategory: ExamCategory,
        targetExamName: String,
        batchTopicsSummary: String,
        batchNumber: Int,
        totalBatches: Int,
        questionCount: Int,
        startQuestionNumber: Int,
        customPrompt: String = "",
        previouslyTestedQuestionsSummary: String = ""
    ): Result<List<MockTestQuestionItem>> = generateMockTestBatchDetailed(
        courseTitle = courseTitle,
        courseTopic = courseTopic,
        examCategory = examCategory,
        targetExamName = targetExamName,
        batchTopicsSummary = batchTopicsSummary,
        batchNumber = batchNumber,
        totalBatches = totalBatches,
        questionCount = questionCount,
        startQuestionNumber = startQuestionNumber,
        customPrompt = customPrompt,
        previouslyTestedQuestionsSummary = previouslyTestedQuestionsSummary
    ).map { batch ->
        if (batch.questions.isEmpty()) {
            throw IllegalStateException("The AI response did not contain any valid multiple-choice questions.")
        }
        batch.questions
    }

    suspend fun generateMockTestBatchDetailed(
        courseTitle: String,
        courseTopic: String,
        examCategory: ExamCategory,
        targetExamName: String,
        batchTopicsSummary: String,
        batchNumber: Int,
        totalBatches: Int,
        questionCount: Int,
        startQuestionNumber: Int,
        customPrompt: String = "",
        previouslyTestedQuestionsSummary: String = "",
        sectionDistributionClause: String = "",
        markingSchemeClause: String = "",
        onPromptBuilt: (suspend (systemInstruction: String, promptText: String) -> Unit)? = null
    ): Result<ParsedMockTestBatch> = withContext(Dispatchers.IO) {
        runCatching {
            val prefs = preferencesRepository.userPreferencesFlow.first()
            val prompt = Prompts.examMockTestBatchPrompt(
                courseTitle = courseTitle,
                courseTopic = courseTopic,
                examCategory = examCategory.name,
                targetExamName = targetExamName,
                batchTopicsSummary = batchTopicsSummary,
                batchNumber = batchNumber,
                totalBatches = totalBatches,
                questionCount = questionCount,
                startQuestionNumber = startQuestionNumber,
                customPrompt = customPrompt,
                previouslyTestedQuestionsSummary = previouslyTestedQuestionsSummary,
                sectionDistributionClause = sectionDistributionClause,
                markingSchemeClause = markingSchemeClause
            )
            onPromptBuilt?.invoke(prefs.customSystemInstructions, prompt)
            val completion: AiCompletionResponse = multiAiClient.generateContentDetailed(
                systemInstruction = prefs.customSystemInstructions,
                prompt = prompt,
                isJson = true,
                taskType = org.opened.app.core.ai.provider.AiTaskType.FLASHCARDS_QUIZ
            )
            parseMockTestBatchDetailed(
                rawOutput = completion.text,
                wasTruncated = completion.wasTruncated
            )
        }
    }

    suspend fun generateMockTestCustomPrompt(
        topic: String,
        examCategory: ExamCategory,
        targetExamName: String,
        userNotes: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val prompt = Prompts.generateMockTestCustomPrompt(
                topic = topic,
                examCategory = examCategory.displayName,
                targetExamName = targetExamName,
                userNotes = userNotes
            )
            val systemInstruction = """
You are an expert psychometrician and high-stakes test design prompt architect. Generate an authoritative, high-yield system instruction prompt for generating mock exam questions based on the user's exam goals. Output ONLY the raw instruction text without commentary or markdown code fences.
            """.trimIndent()
            val rawOutput = withAiUsageAttribution(AiUsageFeature.PROMPT_ARCHITECT) {
                multiAiClient.generateContent(
                    systemInstruction = systemInstruction,
                    prompt = prompt,
                    isJson = false,
                    taskType = org.opened.app.core.ai.provider.AiTaskType.GENERAL
                )
            }
            rawOutput.trim()
                .removeSurrounding("```markdown", "```")
                .removeSurrounding("```", "```")
                .trim()
        }
    }

    suspend fun regenerateSingleQuestion(
        testId: String,
        questionId: String,
        reportReason: String
    ): Result<MockTestQuestionEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val test = requireNotNull(repository.getMockTestById(testId)) { "Mock test not found: $testId" }
            val allQuestions = repository.getQuestionsForTest(testId)
            val oldQuestion = requireNotNull(allQuestions.firstOrNull { it.id == questionId }) {
                "Question not found in test: $questionId"
            }
            val pathWithModules = repository.getStudyPathWithModules(test.pathId)
            val courseTitle = pathWithModules?.studyPath?.title ?: test.title
            val courseTopic = pathWithModules?.studyPath?.topic ?: test.targetExamName.ifBlank { test.title }
            val effectiveCustomPrompt = test.customPrompt.ifBlank { pathWithModules?.studyPath?.customPrompt.orEmpty() }
            val prefs = preferencesRepository.userPreferencesFlow.first()

            val otherQuestions = allQuestions.filter { it.id != questionId }
            val forbiddenStems = otherQuestions.mapNotNull { normalizeQuestionStem(it.questionText).takeIf(String::isNotBlank) }
                .toHashSet().apply {
                    val oldStem = normalizeQuestionStem(oldQuestion.questionText)
                    if (oldStem.isNotBlank()) add(oldStem)
                }
            val existingPreview = otherQuestions.map { "${it.questionIndex + 1}. ${it.questionText.take(100)}" }

            val prompt = Prompts.regenerateMockTestQuestionPrompt(
                courseTitle = courseTitle,
                courseTopic = courseTopic,
                examCategory = test.examCategory.name,
                targetExamName = test.targetExamName,
                sectionName = oldQuestion.sectionName,
                badQuestionTopic = oldQuestion.topic,
                badQuestionText = oldQuestion.questionText,
                reportReason = reportReason.ifBlank { "Quality / ambiguity issue" },
                existingOtherStems = existingPreview,
                customPrompt = effectiveCustomPrompt
            )

            var chosen: MockTestQuestionItem? = null
            var lastError: Exception? = null
            for (attempt in 1..2) {
                try {
                    val completion = withAiUsageAttribution(
                        feature = AiUsageFeature.QUESTION_REGEN,
                        testId = test.id,
                        pathId = test.pathId
                    ) {
                        multiAiClient.generateContentDetailed(
                            systemInstruction = prefs.customSystemInstructions,
                            prompt = prompt,
                            isJson = true,
                            taskType = org.opened.app.core.ai.provider.AiTaskType.FLASHCARDS_QUIZ
                        )
                    }
                    val parsed = parseMockTestBatchDetailed(completion.text, wasTruncated = completion.wasTruncated)
                    val unique = parsed.questions.firstOrNull { cand ->
                        val norm = normalizeQuestionStem(cand.question)
                        norm.isNotBlank() && norm !in forbiddenStems
                    } ?: parsed.questions.firstOrNull()

                    if (unique != null) {
                        chosen = unique
                        break
                    }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    lastError = e
                }
            }

            val pickedItem = chosen ?: throw (lastError
                ?: IllegalStateException("AI did not return a valid replacement question."))

            val isMulti = pickedItem.type.equals("MULTI_SELECT", ignoreCase = true) || pickedItem.correctAnswers.size > 1
            val sanitizedOptions = pickedItem.options.map { sanitizeMockTestText(it) }
            val safeCorrectIdx = pickedItem.correctIndex.coerceIn(0, (sanitizedOptions.size - 1).coerceAtLeast(0))
            val sanitizedCorrectAnswers = if (pickedItem.correctAnswers.isNotEmpty()) {
                pickedItem.correctAnswers.map { sanitizeMockTestText(it) }
            } else {
                listOfNotNull(sanitizedOptions.getOrNull(safeCorrectIdx))
            }

            val updatedQuestion = oldQuestion.copy(
                topic = pickedItem.topic.ifBlank { oldQuestion.topic.ifBlank { courseTopic } },
                questionText = sanitizeMockTestText(pickedItem.question),
                optionsJson = MockTestQuestionEntity.createOptionsJson(sanitizedOptions),
                correctOptionIndex = safeCorrectIdx,
                explanation = sanitizeMockTestText(pickedItem.explanation),
                userSelectedOption = -1,
                userSelectedAnswers = emptyList(),
                isFlagged = false,
                questionType = if (isMulti) QuestionType.MULTI_SELECT else QuestionType.SINGLE_CHOICE,
                correctAnswers = sanitizedCorrectAnswers,
                timeSpentSeconds = 0,
                regenerationCount = oldQuestion.regenerationCount + 1,
                reportReason = reportReason.trim()
            )

            repository.replaceMockTestQuestion(updatedQuestion)

            if (test.status == MockTestStatus.COMPLETED) {
                val updatedList = allQuestions.map { if (it.id == updatedQuestion.id) updatedQuestion else it }
                val evaluation = ExamPatternCatalog.evaluateScore(test, updatedList)
                repository.updateMockTest(
                    test.copy(
                        score = evaluation.percentage,
                        rawMarks = evaluation.rawMarks,
                        maxMarks = evaluation.maxMarks,
                        passedCutoffs = evaluation.passedCutoffs,
                        totalCorrect = evaluation.totalCorrect,
                        totalAnswered = updatedList.count { it.isAnswered }
                    )
                )
            }

            updatedQuestion
        }
    }

    private fun formatContinuitySummary(questions: List<MockTestQuestionEntity>): String {
        return buildRollingContinuitySummary(priorQuestions = questions, currentTestQuestions = emptyList())
    }

    suspend fun estimateMockTestBatchPlan(totalQuestions: Int): MockTestBatchPlanner.BatchPlan {
        val target = multiAiClient.resolveActiveGenerationTarget(
            taskType = org.opened.app.core.ai.provider.AiTaskType.FLASHCARDS_QUIZ
        )
        val concurrency = MockTestBatchPlanner.recommendedConcurrency(target.provider, target.model)
        return MockTestBatchPlanner.planBatches(
            totalQuestions = totalQuestions,
            maxOutputTokens = target.maxOutputTokens,
            concurrency = concurrency
        )
    }

    private fun isNonRetryableClientError(error: Throwable): Boolean {
        if (error is MissingApiKeyException) return true
        if (error is NonRetryableHttpException) return true
        if (error is GeminiApiException && error.statusCode in listOf(400, 401, 403)) return true
        val msg = error.message.orEmpty()
        return msg.contains("(400)") || msg.contains("(401)") || msg.contains("(403)")
    }

    private fun buildBatchTopicsSummary(
        topicList: List<String>,
        batchIdx: Int,
        totalBatches: Int,
        courseTitle: String,
        courseTopic: String
    ): String {
        return if (topicList.size <= 1) {
            val baseTopic = topicList.firstOrNull() ?: "$courseTitle ($courseTopic)"
            "- $baseTopic (Comprehensive High-Yield Focus - Part ${batchIdx + 1} of $totalBatches)"
        } else {
            val startTopicIdx = (batchIdx * topicList.size) / totalBatches
            val endTopicIdx = (((batchIdx + 1) * topicList.size) / totalBatches)
                .coerceAtLeast(startTopicIdx + 1)
                .coerceAtMost(topicList.size)
            topicList.subList(startTopicIdx, endTopicIdx).joinToString("\n- ", prefix = "- ")
        }
    }

    private fun toMockTestQuestionEntity(
        testId: String,
        questionIndex: Int,
        courseTopic: String,
        item: MockTestQuestionItem,
        sectionName: String = item.section,
        positiveMarks: Float = 1.0f,
        negativeMarks: Float = 0.0f
    ): MockTestQuestionEntity {
        val isMulti = item.type.equals("MULTI_SELECT", ignoreCase = true) || item.correctAnswers.size > 1
        val qType = if (isMulti) QuestionType.MULTI_SELECT else QuestionType.SINGLE_CHOICE
        val primaryCorrectIndex = item.correctIndex.coerceIn(0, item.options.size - 1)
        val finalCorrectAnswers = if (item.correctAnswers.isNotEmpty()) {
            item.correctAnswers
        } else {
            listOf(item.options[primaryCorrectIndex])
        }
        return MockTestQuestionEntity(
            id = UUID.randomUUID().toString(),
            testId = testId,
            questionIndex = questionIndex,
            topic = item.topic.ifBlank { "General $courseTopic" },
            questionText = item.question,
            optionsJson = MockTestQuestionEntity.createOptionsJson(item.options),
            correctOptionIndex = primaryCorrectIndex,
            explanation = item.explanation,
            userSelectedOption = -1,
            isFlagged = false,
            questionType = qType,
            correctAnswers = finalCorrectAnswers,
            userSelectedAnswers = emptyList(),
            sectionName = sectionName,
            positiveMarks = positiveMarks,
            negativeMarks = negativeMarks
        )
    }

    private suspend fun executePlannedMockTestBatches(
        testId: String,
        questionsToGenerate: Int,
        targetTotalCount: Int,
        courseTitle: String,
        courseTopic: String,
        examCategory: ExamCategory,
        targetExamName: String,
        topicList: List<String>,
        customPrompt: String,
        examPattern: ExamPatternConfig? = null,
        priorPathQuestions: List<MockTestQuestionEntity>,
        seenNormalizedStems: MutableSet<String>,
        allQuestions: MutableList<MockTestQuestionEntity>,
        onBatchQuestionsAdded: suspend (List<MockTestQuestionEntity>) -> Unit = {},
        promptBatchNumberOffset: Int = 0,
        onBatchPromptBuilt: suspend (MockTestPromptEntity) -> Unit = {},
        onProgress: suspend (currentBatch: Int, totalBatches: Int, questionsGenerated: Int) -> Unit
    ) {
        if (questionsToGenerate <= 0 || allQuestions.size >= targetTotalCount) return
        val targetPlan = estimateMockTestBatchPlan(questionsToGenerate)
        val plannedBatches = targetPlan.batchSizes
        val totalBatches = plannedBatches.size
        if (totalBatches == 0) return

        val workerCount = minOf(targetPlan.recommendedConcurrency.coerceIn(1, 2), totalBatches)
        val nextBatchIndex = java.util.concurrent.atomic.AtomicInteger(0)
        val stateMutex = Mutex()
        val persistMutex = Mutex()

        coroutineScope {
            val workers = (0 until workerCount).map {
                launch {
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val batchIdx = nextBatchIndex.getAndIncrement()
                        if (batchIdx >= totalBatches) break

                        val plannedCount = plannedBatches[batchIdx]
                        if (plannedCount <= 0) continue

                        val batchTopics = buildBatchTopicsSummary(
                            topicList, batchIdx, totalBatches, courseTitle, courseTopic
                        )
                        var collectedInBatch = 0
                        var attempt = 0
                        var askSizeCap = plannedCount
                        var lastError: Throwable? = null

                        while (collectedInBatch < plannedCount && attempt < MAX_BATCH_TOPUP_ATTEMPTS) {
                            currentCoroutineContext().ensureActive()

                            val (missingInBatch, startNumberSnapshot, rollingSummary, progressCountSnapshot) = stateMutex.withLock {
                                val remainingOverall = targetTotalCount - allQuestions.size
                                val missing = minOf(plannedCount - collectedInBatch, remainingOverall)
                                val summary = if (missing > 0) {
                                    buildRollingContinuitySummary(priorPathQuestions, allQuestions)
                                } else ""
                                listOf(missing, allQuestions.size + 1, summary, allQuestions.size)
                            }.let { arr ->
                                BatchRequestSnapshot(
                                    missingInBatch = arr[0] as Int,
                                    startQuestionNumber = arr[1] as Int,
                                    rollingSummary = arr[2] as String,
                                    progressCount = arr[3] as Int
                                )
                            }

                            if (missingInBatch <= 0) break

                            val askCount = minOf(missingInBatch, askSizeCap).coerceAtLeast(1)
                            attempt++
                            if (attempt > 1) {
                                delay(TOPUP_RETRY_DELAY_MS * (attempt - 1))
                            }

                            val attemptStatus = if (attempt == 1) {
                                "Generating batch ${batchIdx + 1} of $totalBatches..."
                            } else {
                                "Topping up batch ${batchIdx + 1} of $totalBatches (attempt $attempt)..."
                            }
                            _generationProgress.value = GenerationProgress(
                                done = progressCountSnapshot,
                                total = targetTotalCount,
                                attempt = attempt,
                                status = attemptStatus
                            )
                            onProgress(batchIdx + 1, totalBatches, progressCountSnapshot)

                            val (sectionClause, markingClause) = stateMutex.withLock {
                                val remainingSlots = buildRemainingSectionSlots(
                                    existingQuestions = allQuestions,
                                    targetTotalCount = targetTotalCount,
                                    pattern = examPattern
                                )
                                val sliceOffset = plannedBatches.take(batchIdx).sum() - collectedInBatch
                                buildBatchSectionDirectives(
                                    remainingSlots = remainingSlots,
                                    sliceStartOffset = sliceOffset.coerceAtLeast(0),
                                    count = askCount,
                                    pattern = examPattern
                                )
                            }

                            val batchSlotNumber = promptBatchNumberOffset + batchIdx + 1
                            val batchAttemptResult = generateMockTestBatchDetailed(
                                courseTitle = courseTitle,
                                courseTopic = courseTopic,
                                examCategory = examCategory,
                                targetExamName = targetExamName,
                                batchTopicsSummary = batchTopics,
                                batchNumber = batchIdx + 1,
                                totalBatches = totalBatches,
                                questionCount = askCount,
                                startQuestionNumber = startNumberSnapshot,
                                customPrompt = customPrompt,
                                previouslyTestedQuestionsSummary = rollingSummary,
                                sectionDistributionClause = sectionClause,
                                markingSchemeClause = markingClause,
                                onPromptBuilt = { sysInstr, promptText ->
                                    withContext(NonCancellable) {
                                        persistMutex.withLock {
                                            onBatchPromptBuilt(
                                                MockTestPromptEntity(
                                                    id = "$testId:b$batchSlotNumber",
                                                    testId = testId,
                                                    batchNumber = batchSlotNumber,
                                                    totalBatches = promptBatchNumberOffset + totalBatches,
                                                    systemInstruction = sysInstr,
                                                    promptText = promptText
                                                )
                                            )
                                        }
                                    }
                                }
                            )

                            val error = batchAttemptResult.exceptionOrNull()
                            if (error != null) {
                                if (error is kotlinx.coroutines.CancellationException) throw error
                                if (isNonRetryableClientError(error)) throw error
                                lastError = error
                                askSizeCap = maxOf(MockTestBatchPlanner.MIN_BATCH_SIZE, askCount / 2)
                                _generationProgress.update { prev ->
                                    prev.copy(
                                        attempt = attempt,
                                        status = "Retrying batch ${batchIdx + 1} of $totalBatches (attempt ${attempt + 1})..."
                                    )
                                }
                                continue
                            }
                            val parsed = batchAttemptResult.getOrNull() ?: continue

                            val (newlyAdded, totalSavedNow) = stateMutex.withLock {
                                val added = mutableListOf<MockTestQuestionEntity>()
                                for (item in parsed.questions) {
                                    if (collectedInBatch >= plannedCount || allQuestions.size >= targetTotalCount) break
                                    val normStem = normalizeQuestionStem(item.question)
                                    if (normStem.isNotBlank() && seenNormalizedStems.add(normStem)) {
                                        val (secName, posMarks, negMarks) = resolveSectionAndMarkingForItem(
                                            item = item,
                                            existingQuestions = allQuestions,
                                            targetTotalCount = targetTotalCount,
                                            pattern = examPattern
                                        )
                                        val entity = toMockTestQuestionEntity(
                                            testId = testId,
                                            questionIndex = allQuestions.size,
                                            courseTopic = courseTopic,
                                            item = item,
                                            sectionName = secName,
                                            positiveMarks = posMarks,
                                            negativeMarks = negMarks
                                        )
                                        allQuestions.add(entity)
                                        added.add(entity)
                                        collectedInBatch++
                                    }
                                }
                                added to allQuestions.size
                            }

                            if (newlyAdded.isNotEmpty()) {
                                withContext(NonCancellable) {
                                    persistMutex.withLock {
                                        onBatchQuestionsAdded(newlyAdded)
                                    }
                                }
                                val savedStatus = if (totalSavedNow >= targetTotalCount) {
                                    "Completed $totalSavedNow/$targetTotalCount questions"
                                } else {
                                    "Saved $totalSavedNow/$targetTotalCount questions"
                                }
                                _generationProgress.value = GenerationProgress(
                                    done = totalSavedNow,
                                    total = targetTotalCount,
                                    attempt = attempt,
                                    status = savedStatus
                                )
                                onProgress(batchIdx + 1, totalBatches, totalSavedNow)
                            }

                            if (collectedInBatch < plannedCount && parsed.wasTruncated) {
                                askSizeCap = maxOf(MockTestBatchPlanner.MIN_BATCH_SIZE, askCount / 2)
                            } else if (collectedInBatch < plannedCount && newlyAdded.isEmpty()) {
                                askSizeCap = maxOf(MockTestBatchPlanner.MIN_BATCH_SIZE, minOf(askSizeCap, missingInBatch))
                            }
                        }

                        if (collectedInBatch == 0 && lastError != null) {
                            throw lastError
                        }
                    }
                }
            }
            workers.forEach { it.join() }
        }
    }

    private data class BatchRequestSnapshot(
        val missingInBatch: Int,
        val startQuestionNumber: Int,
        val rollingSummary: String,
        val progressCount: Int
    )

    suspend fun generateFullMockTest(
        pathId: String,
        title: String,
        examCategory: ExamCategory,
        targetExamName: String,
        totalQuestions: Int,
        timeLimitMinutes: Int,
        customPrompt: String = "",
        examPattern: ExamPatternConfig? = null,
        onProgress: suspend (currentBatch: Int, totalBatches: Int, questionsGenerated: Int) -> Unit = { _, _, _ -> }
    ): Result<MockTestEntity> = withContext(Dispatchers.IO) {
        val result = runCatching {
            val pathWithModules = repository.getStudyPathWithModules(pathId)
            val courseTitle = pathWithModules?.studyPath?.title ?: title
            val courseTopic = pathWithModules?.studyPath?.topic ?: targetExamName.ifBlank { title }
            val effectiveCustomPrompt = customPrompt.ifBlank { pathWithModules?.studyPath?.customPrompt.orEmpty() }
            val modulesWithChapters = pathWithModules?.modules ?: emptyList()

            val previousQuestions = repository.getQuestionsForPath(pathId)

            val topicList = mutableListOf<String>()
            for (moduleWithChapters in modulesWithChapters) {
                val mod = moduleWithChapters.module
                val chapTitles = moduleWithChapters.chapters.joinToString(", ") { it.title }
                topicList.add("Module: ${mod.title} (Chapters: $chapTitles)")
            }
            if (topicList.isEmpty()) {
                topicList.add("Core Syllabus & Domain Topics: $courseTitle ($courseTopic)")
            }

            val targetTotal = totalQuestions.coerceIn(1, MockTestBatchPlanner.MAX_QUESTIONS_PER_TEST)
            val initialTimeLimit = if (timeLimitMinutes > 0) {
                timeLimitMinutes
            } else {
                (targetTotal * examCategory.defaultTimePerQuestionMinutes).toInt().coerceAtLeast(10)
            }
            val scaledPattern = examPattern?.let {
                ExamPatternCatalog.scaleToQuestionCount(it, targetTotal, initialTimeLimit)
            }
            val encodedPatternJson = scaledPattern?.let { ExamPatternCatalog.encodePattern(it) }.orEmpty()
            val finalTitle = title.ifBlank {
                if (targetExamName.isNotBlank()) "$targetExamName Mock Test" else "${examCategory.displayName} Mock Test"
            }

            val testId = UUID.randomUUID().toString()
            val headerTest = MockTestEntity(
                id = testId,
                pathId = pathId,
                title = finalTitle,
                examCategory = examCategory,
                targetExamName = targetExamName,
                totalQuestions = targetTotal,
                timeLimitMinutes = initialTimeLimit,
                status = MockTestStatus.GENERATING,
                score = 0,
                totalCorrect = 0,
                totalAnswered = 0,
                timeSpentSeconds = 0,
                completedAt = 0L,
                createdAt = System.currentTimeMillis(),
                patternId = scaledPattern?.patternId.orEmpty(),
                examPatternJson = encodedPatternJson,
                maxMarks = scaledPattern?.maxMarks ?: targetTotal.toFloat(),
                customPrompt = effectiveCustomPrompt
            )
            repository.upsertMockTestHeader(headerTest)
            _generationProgress.value = GenerationProgress(
                done = 0,
                total = targetTotal,
                attempt = 1,
                status = "Preparing outline ($targetTotal questions)..."
            )

            val allQuestions = mutableListOf<MockTestQuestionEntity>()
            val seenNormalizedStems = hashSetOf<String>()

            activeGeneratingTestIds.add(testId)
            try {
                withAiUsageAttribution(AiUsageFeature.MOCK_TEST_GEN, testId = testId, pathId = pathId) {
                    executePlannedMockTestBatches(
                        testId = testId,
                        questionsToGenerate = targetTotal,
                        targetTotalCount = targetTotal,
                        courseTitle = courseTitle,
                        courseTopic = courseTopic,
                        examCategory = examCategory,
                        targetExamName = targetExamName,
                        topicList = topicList,
                        customPrompt = effectiveCustomPrompt,
                        examPattern = scaledPattern,
                        priorPathQuestions = previousQuestions,
                        seenNormalizedStems = seenNormalizedStems,
                        allQuestions = allQuestions,
                        onBatchQuestionsAdded = { batchEntities ->
                            repository.appendMockTestQuestions(batchEntities)
                        },
                        onBatchPromptBuilt = { promptEntity ->
                            repository.saveMockTestPrompt(promptEntity)
                        },
                        onProgress = onProgress
                    )
                }
            } catch (t: Throwable) {
                withContext(NonCancellable) {
                    val savedStatus = when {
                        allQuestions.size >= targetTotal -> MockTestStatus.NOT_STARTED
                        allQuestions.isNotEmpty() -> MockTestStatus.PARTIAL
                        else -> null
                    }
                    if (savedStatus != null) {
                        val finalTimeLimit = if (timeLimitMinutes > 0) {
                            timeLimitMinutes
                        } else {
                            val baseCount = if (allQuestions.size >= targetTotal) allQuestions.size else targetTotal
                            (baseCount * examCategory.defaultTimePerQuestionMinutes).toInt().coerceAtLeast(10)
                        }
                        repository.upsertMockTestHeader(
                            headerTest.copy(
                                totalQuestions = if (allQuestions.size >= targetTotal) allQuestions.size else targetTotal,
                                timeLimitMinutes = finalTimeLimit,
                                status = savedStatus
                            )
                        )
                    } else {
                        repository.deleteMockTest(testId)
                    }
                    val statusMsg = if (t is kotlinx.coroutines.CancellationException) {
                        "Cancelled (${allQuestions.size}/$targetTotal saved)"
                    } else {
                        "Stopped: ${t.message ?: "Generation failed"}"
                    }
                    _generationProgress.value = GenerationProgress(
                        done = allQuestions.size,
                        total = targetTotal,
                        attempt = _generationProgress.value.attempt,
                        status = statusMsg
                    )
                }
                throw t
            } finally {
                activeGeneratingTestIds.remove(testId)
            }

            if (allQuestions.isEmpty()) {
                withContext(NonCancellable) {
                    repository.deleteMockTest(testId)
                }
                throw IllegalStateException("Failed to generate questions for this mock test. No questions could be created.")
            }

            val isComplete = allQuestions.size >= targetTotal
            val finalStatus = if (isComplete) MockTestStatus.NOT_STARTED else MockTestStatus.PARTIAL
            val finalTimeLimit = if (timeLimitMinutes > 0) {
                timeLimitMinutes
            } else {
                val baseCount = if (isComplete) allQuestions.size else targetTotal
                (baseCount * examCategory.defaultTimePerQuestionMinutes).toInt().coerceAtLeast(10)
            }

            val finalEval = ExamPatternCatalog.evaluateScore(headerTest, allQuestions, scaledPattern)
            val finalizedTest = headerTest.copy(
                totalQuestions = if (isComplete) allQuestions.size else targetTotal,
                timeLimitMinutes = finalTimeLimit,
                status = finalStatus,
                maxMarks = if (finalEval.maxMarks > 0f) finalEval.maxMarks else headerTest.maxMarks
            )
            repository.upsertMockTestHeader(finalizedTest)
            _generationProgress.value = GenerationProgress(
                done = allQuestions.size,
                total = finalizedTest.totalQuestions,
                attempt = _generationProgress.value.attempt,
                status = if (isComplete) "Completed" else "Saved partial (${allQuestions.size}/${finalizedTest.totalQuestions})"
            )
            finalizedTest
        }
        val err = result.exceptionOrNull()
        if (err is kotlinx.coroutines.CancellationException) throw err
        result
    }

    suspend fun generateQuestionsForExistingTest(
        testId: String,
        onProgress: suspend (currentBatch: Int, totalBatches: Int, questionsGenerated: Int) -> Unit = { _, _, _ -> }
    ): Result<List<MockTestQuestionEntity>> = resumeOrRegenerateExistingTest(
        testId = testId,
        resetExisting = false,
        onProgress = onProgress
    )

    suspend fun resumeOrRegenerateExistingTest(
        testId: String,
        resetExisting: Boolean = false,
        onProgress: suspend (currentBatch: Int, totalBatches: Int, questionsGenerated: Int) -> Unit = { _, _, _ -> }
    ): Result<List<MockTestQuestionEntity>> = withContext(Dispatchers.IO) {
        val result = runCatching {
            val test = requireNotNull(repository.getMockTestById(testId)) { "Mock test not found: $testId" }
            val pathWithModules = repository.getStudyPathWithModules(test.pathId)
            val courseTitle = pathWithModules?.studyPath?.title ?: test.title
            val courseTopic = pathWithModules?.studyPath?.topic ?: test.targetExamName.ifBlank { test.title }
            val effectiveCustomPrompt = test.customPrompt.ifBlank { pathWithModules?.studyPath?.customPrompt.orEmpty() }
            val modulesWithChapters = pathWithModules?.modules ?: emptyList()

            val previousQuestions = repository.getQuestionsForPath(test.pathId).filter { it.testId != testId }

            val topicList = mutableListOf<String>()
            for (moduleWithChapters in modulesWithChapters) {
                val mod = moduleWithChapters.module
                val chapTitles = moduleWithChapters.chapters.joinToString(", ") { it.title }
                topicList.add("Module: ${mod.title} (Chapters: $chapTitles)")
            }
            if (topicList.isEmpty()) {
                topicList.add("Core Syllabus & Domain Topics: $courseTitle ($courseTopic)")
            }

            val targetCount = (if (test.totalQuestions > 0) test.totalQuestions else 10)
                .coerceIn(1, MockTestBatchPlanner.MAX_QUESTIONS_PER_TEST)

            if (resetExisting) {
                repository.deleteQuestionsForTest(testId)
                repository.deletePromptsForTest(testId)
            }

            val existingQuestions = if (resetExisting) emptyList() else repository.getQuestionsForTest(testId)
            val promptBatchOffset = if (resetExisting) 0 else (repository.getPromptsForTest(testId).maxOfOrNull { it.batchNumber } ?: 0)
            val allQuestions = existingQuestions.toMutableList()
            val seenNormalizedStems = hashSetOf<String>()
            existingQuestions.forEach { existing ->
                val norm = normalizeQuestionStem(existing.questionText)
                if (norm.isNotBlank()) seenNormalizedStems.add(norm)
            }

            val generatingHeader = test.copy(
                totalQuestions = targetCount,
                status = MockTestStatus.GENERATING,
                customPrompt = effectiveCustomPrompt
            )
            repository.upsertMockTestHeader(generatingHeader)
            _generationProgress.value = GenerationProgress(
                done = allQuestions.size,
                total = targetCount,
                attempt = 1,
                status = if (resetExisting) {
                    "Regenerating exam (${allQuestions.size}/$targetCount)..."
                } else {
                    "Resuming from ${allQuestions.size}/$targetCount saved..."
                }
            )

            val remainingCount = (targetCount - allQuestions.size).coerceAtLeast(0)
            val resumePattern = ExamPatternCatalog.decodePattern(test.examPatternJson)
            activeGeneratingTestIds.add(testId)
            try {
                if (remainingCount > 0) {
                    withAiUsageAttribution(AiUsageFeature.MOCK_TEST_GEN, testId = test.id, pathId = test.pathId) {
                        executePlannedMockTestBatches(
                            testId = test.id,
                            questionsToGenerate = remainingCount,
                            targetTotalCount = targetCount,
                            courseTitle = courseTitle,
                            courseTopic = courseTopic,
                            examCategory = test.examCategory,
                            targetExamName = test.targetExamName,
                            topicList = topicList,
                            customPrompt = effectiveCustomPrompt,
                            examPattern = resumePattern,
                            priorPathQuestions = previousQuestions,
                            seenNormalizedStems = seenNormalizedStems,
                            allQuestions = allQuestions,
                            onBatchQuestionsAdded = { batchEntities ->
                                repository.appendMockTestQuestions(batchEntities)
                            },
                            promptBatchNumberOffset = promptBatchOffset,
                            onBatchPromptBuilt = { promptEntity ->
                                repository.saveMockTestPrompt(promptEntity)
                            },
                            onProgress = onProgress
                        )
                    }
                }
            } catch (t: Throwable) {
                withContext(NonCancellable) {
                    val savedStatus = when {
                        allQuestions.size >= targetCount -> if (!resetExisting && (test.totalAnswered > 0 || test.timeSpentSeconds > 0)) {
                            MockTestStatus.IN_PROGRESS
                        } else {
                            MockTestStatus.NOT_STARTED
                        }
                        allQuestions.isNotEmpty() -> MockTestStatus.PARTIAL
                        else -> MockTestStatus.NOT_STARTED
                    }
                    repository.upsertMockTestHeader(
                        generatingHeader.copy(
                            totalQuestions = if (allQuestions.size >= targetCount) allQuestions.size else targetCount,
                            status = savedStatus
                        )
                    )
                    val statusMsg = if (t is kotlinx.coroutines.CancellationException) {
                        "Cancelled (${allQuestions.size}/$targetCount saved)"
                    } else {
                        "Stopped: ${t.message ?: "Generation failed"}"
                    }
                    _generationProgress.value = GenerationProgress(
                        done = allQuestions.size,
                        total = targetCount,
                        attempt = _generationProgress.value.attempt,
                        status = statusMsg
                    )
                }
                throw t
            } finally {
                activeGeneratingTestIds.remove(testId)
            }

            if (allQuestions.isEmpty()) {
                withContext(NonCancellable) {
                    repository.upsertMockTestHeader(generatingHeader.copy(status = MockTestStatus.NOT_STARTED))
                }
                throw IllegalStateException("Failed to generate questions. Model returned no questions.")
            }

            val isComplete = allQuestions.size >= targetCount
            val resumeEval = ExamPatternCatalog.evaluateScore(generatingHeader, allQuestions, resumePattern)
            val resolvedFinalStatus = when {
                isComplete -> if (!resetExisting && (test.totalAnswered > 0 || test.timeSpentSeconds > 0)) {
                    MockTestStatus.IN_PROGRESS
                } else {
                    MockTestStatus.NOT_STARTED
                }
                else -> MockTestStatus.PARTIAL
            }
            val updatedTest = generatingHeader.copy(
                totalQuestions = if (isComplete) allQuestions.size else targetCount,
                status = resolvedFinalStatus,
                timeSpentSeconds = if (resetExisting) 0 else test.timeSpentSeconds,
                score = if (resetExisting) 0 else test.score,
                totalCorrect = if (resetExisting) 0 else test.totalCorrect,
                totalAnswered = if (resetExisting) 0 else test.totalAnswered,
                maxMarks = if (resumeEval.maxMarks > 0f) resumeEval.maxMarks else test.maxMarks
            )
            repository.upsertMockTestHeader(updatedTest)
            _generationProgress.value = GenerationProgress(
                done = allQuestions.size,
                total = updatedTest.totalQuestions,
                attempt = _generationProgress.value.attempt,
                status = if (isComplete) "Completed" else "Saved partial (${allQuestions.size}/${updatedTest.totalQuestions})"
            )
            allQuestions
        }
        val err = result.exceptionOrNull()
        if (err is kotlinx.coroutines.CancellationException) throw err
        result
    }

    companion object {
        const val MAX_BATCH_TOPUP_ATTEMPTS = 3
        private const val TOPUP_RETRY_DELAY_MS = 750L

        const val MAX_CONTINUITY_STEMS = 40

        private fun formatMarkShort(value: Float): String {
            return if (kotlin.math.abs(value - value.toInt()) < 0.01f) {
                value.toInt().toString()
            } else {
                String.format(java.util.Locale.US, "%.2f", value)
            }
        }

        fun buildRemainingSectionSlots(
            existingQuestions: List<MockTestQuestionEntity>,
            targetTotalCount: Int,
            pattern: ExamPatternConfig?
        ): List<ExamSectionConfig> {
            if (pattern == null || pattern.sections.isEmpty()) return emptyList()
            val remainingNeeded = (targetTotalCount - existingQuestions.size).coerceAtLeast(0)
            if (remainingNeeded == 0) return emptyList()

            val existingBySection = existingQuestions.groupingBy { it.sectionName.trim().lowercase() }.eachCount()
            val slots = mutableListOf<ExamSectionConfig>()
            for (sec in pattern.sections) {
                val alreadyHave = existingBySection[sec.name.trim().lowercase()] ?: 0
                val left = (sec.questionCount - alreadyHave).coerceAtLeast(0)
                repeat(left) { slots.add(sec) }
            }
            var padIdx = 0
            while (slots.size < remainingNeeded) {
                slots.add(pattern.sections[padIdx % pattern.sections.size])
                padIdx++
            }
            return if (slots.size > remainingNeeded) slots.take(remainingNeeded) else slots
        }

        fun buildBatchSectionDirectives(
            remainingSlots: List<ExamSectionConfig>,
            sliceStartOffset: Int,
            count: Int,
            pattern: ExamPatternConfig?
        ): Pair<String, String> {
            if (pattern == null) return "" to ""
            val markingClause = buildString {
                append("Exam Standard: ${pattern.examName}. ")
                append("Default marking: +${formatMarkShort(pattern.defaultPositiveMarks)} / -${formatMarkShort(pattern.defaultNegativeMarks)}.")
                if (pattern.overallCutoffPercent > 0f) {
                    append(" Passing cutoff: ${formatMarkShort(pattern.overallCutoffPercent)}%.")
                }
            }
            if (remainingSlots.isEmpty() || count <= 0) {
                return "" to markingClause
            }
            val start = sliceStartOffset.coerceIn(0, (remainingSlots.size - 1).coerceAtLeast(0))
            val slice = if (start < remainingSlots.size) {
                remainingSlots.subList(start, (start + count).coerceAtMost(remainingSlots.size))
            } else {
                remainingSlots.take(count)
            }
            if (slice.isEmpty()) return "" to markingClause
            val counts = linkedMapOf<String, Pair<Int, ExamSectionConfig>>()
            for (sec in slice) {
                val prev = counts[sec.name]
                counts[sec.name] = ((prev?.first ?: 0) + 1) to sec
            }
            val distSummary = counts.entries.joinToString("; ") { (name, pair) ->
                val sec = pair.second
                "${pair.first} in \"$name\" (+${formatMarkShort(sec.positiveMarks)} / -${formatMarkShort(sec.negativeMarks)})"
            }
            return "Generate exact section breakdown: $distSummary." to markingClause
        }

        fun resolveSectionAndMarkingForItem(
            item: MockTestQuestionItem,
            existingQuestions: List<MockTestQuestionEntity>,
            targetTotalCount: Int,
            pattern: ExamPatternConfig?
        ): Triple<String, Float, Float> {
            if (pattern == null) return Triple(item.section, 1.0f, 0.0f)
            if (pattern.sections.isEmpty()) {
                return Triple(item.section, pattern.defaultPositiveMarks, pattern.defaultNegativeMarks)
            }
            val existingBySection = existingQuestions.groupingBy { it.sectionName.trim().lowercase() }.eachCount()
            val openSections = pattern.sections.filter { sec ->
                (existingBySection[sec.name.trim().lowercase()] ?: 0) < sec.questionCount
            }.ifEmpty { pattern.sections }

            val matchedBySectionField = if (item.section.isNotBlank()) {
                openSections.firstOrNull {
                    it.name.equals(item.section, ignoreCase = true) ||
                        it.name.contains(item.section, ignoreCase = true) ||
                        item.section.contains(it.name, ignoreCase = true)
                }
            } else null

            val matchedByTopic = if (matchedBySectionField == null && item.topic.isNotBlank()) {
                openSections.firstOrNull { sec ->
                    sec.name.split(" ", "&", "/", ",").any { kw ->
                        kw.length >= 4 && item.topic.contains(kw, ignoreCase = true)
                    }
                }
            } else null

            val chosen = matchedBySectionField
                ?: matchedByTopic
                ?: openSections.firstOrNull()
                ?: pattern.sections[existingQuestions.size % pattern.sections.size]

            return Triple(chosen.name, chosen.positiveMarks, chosen.negativeMarks)
        }
        const val MAX_MISSED_CONTINUITY_STEMS = 10
        const val MAX_CONTINUITY_STEM_CHARS = 70
        const val MAX_CONTINUITY_TOPICS = 20
        const val MAX_CONTINUITY_SUMMARY_CHARS = 4500

        /**
         * Builds a strictly bounded rolling continuity summary across prior tests and
         * earlier batches of the active test: per-topic counts plus at most 40 recent/missed
         * stems truncated to ~70 chars, hard-capped under [MAX_CONTINUITY_SUMMARY_CHARS].
         */
        fun buildRollingContinuitySummary(
            priorQuestions: List<MockTestQuestionEntity>,
            currentTestQuestions: List<MockTestQuestionEntity> = emptyList()
        ): String {
            val combined = priorQuestions + currentTestQuestions
            if (combined.isEmpty()) return ""

            fun compactStem(text: String): String {
                val singleLine = sanitizeMockTestText(text)
                    .replace('\n', ' ')
                    .replace(WHITESPACE_REGEX, " ")
                    .trim()
                return if (singleLine.length <= MAX_CONTINUITY_STEM_CHARS) {
                    singleLine
                } else {
                    singleLine.take(MAX_CONTINUITY_STEM_CHARS - 3).trimEnd() + "..."
                }
            }

            val topicCounts = combined
                .groupingBy { it.topic.trim().ifBlank { "General" }.take(36) }
                .eachCount()
                .entries
                .sortedByDescending { it.value }

            val missed = priorQuestions
                .filter { it.isAnswered && !it.isCorrect }
                .take(MAX_MISSED_CONTINUITY_STEMS)

            val recentCapacity = (MAX_CONTINUITY_STEMS - missed.size).coerceAtLeast(0)
            // Keep the most recent questions first so newest stems are always preserved within character budget
            val recentPoolNewestFirst = (priorQuestions.filterNot { it.isAnswered && !it.isCorrect } + currentTestQuestions)
                .takeLast(recentCapacity)
                .asReversed()

            val sb = StringBuilder()
            fun tryAppendLine(line: String): Boolean {
                val needed = line.length + if (sb.isNotEmpty()) 1 else 0
                if (sb.length + needed > MAX_CONTINUITY_SUMMARY_CHARS) return false
                if (sb.isNotEmpty()) sb.append('\n')
                sb.append(line)
                return true
            }

            if (topicCounts.isNotEmpty()) {
                tryAppendLine("TOPIC COVERAGE COUNTS SO FAR (${combined.size} total):")
                topicCounts.take(MAX_CONTINUITY_TOPICS).forEach { (topic, count) ->
                    tryAppendLine("- $topic: $count")
                }
                if (topicCounts.size > MAX_CONTINUITY_TOPICS) {
                    tryAppendLine("- +${topicCounts.size - MAX_CONTINUITY_TOPICS} additional topics")
                }
            }
            if (missed.isNotEmpty()) {
                if (sb.isNotEmpty()) tryAppendLine("")
                tryAppendLine("PRIOR MISSED QUESTIONS (TEST COMPLEMENTARY ANGLES WITHOUT DUPLICATING):")
                for (q in missed) {
                    val line = "- [PREVIOUSLY MISSED - TEST COMPLEMENTARY ANGLE] (${q.topic.take(28)}): ${compactStem(q.questionText)}"
                    if (!tryAppendLine(line)) break
                }
            }
            if (recentPoolNewestFirst.isNotEmpty()) {
                if (sb.isNotEmpty()) tryAppendLine("")
                tryAppendLine("RECENT TESTED STEMS (DO NOT REPEAT):")
                for (q in recentPoolNewestFirst) {
                    val line = "- (${q.topic.take(28)}): ${compactStem(q.questionText)}"
                    if (!tryAppendLine(line)) break
                }
            }

            return sb.toString().trim()
        }

        private val LATEX_DELIM_REGEX = Regex("""\$\$|\$|\\\(|\\\)|\\\[|\\\]|`""")
        private val PUNCT_REGEX = Regex("""[^\p{L}\p{N}\s]""")
        private val WHITESPACE_REGEX = Regex("""\s+""")

        /**
         * Normalizes a question stem for near-duplicate detection across batches:
         * lowercase, strip LaTeX delimiters and punctuation, collapse whitespace.
         */
        fun normalizeQuestionStem(stem: String): String {
            val cleaned = sanitizeMockTestText(stem)
                .replace(LATEX_DELIM_REGEX, " ")
                .lowercase()
                .replace(PUNCT_REGEX, " ")
                .replace(WHITESPACE_REGEX, " ")
                .trim()
            return cleaned
        }
        /**
         * Sanitizes exam question text, options, and explanations by unescaping LaTeX percentages/symbols,
         * removing Obsidian wiki-link syntax [[...]], and stripping unwanted watermark symbols (✦, ★).
         */
        fun sanitizeMockTestText(raw: String): String {
            return raw
                .replace("\\%", "%")
                .replace("\\$", "$")
                .replace("\\&", "&")
                .replace("\\#", "#")
                .replace(Regex("""`?\[\[(.*?)\]\]`?""")) { it.groupValues[1] }
                .replace("✦", "")
                .replace("★", "")
                .trim()
        }

        /**
         * Parses and strictly validates raw LLM JSON output, handling optional truncation
         * by discarding the last element when [wasTruncated] is true (even if it parses).
         */
        fun parseMockTestBatchDetailed(
            rawOutput: String,
            wasTruncated: Boolean = false
        ): ParsedMockTestBatch {
            val cleanedJson = JsonRepairer.cleanAndRepairJson(rawOutput)
            val rootElement = try {
                JsonRepairer.lenientJson.parseToJsonElement(cleanedJson)
            } catch (e: Exception) {
                throw IllegalStateException("Failed to parse AI output as JSON: ${e.message}", e)
            }

            val questionsArray = findQuestionsArray(rootElement)
                ?: throw IllegalStateException("Could not find a list of questions in the AI response.")

            var discardedCount = 0
            val candidateElements = if (wasTruncated && questionsArray.isNotEmpty()) {
                discardedCount++
                questionsArray.dropLast(1)
            } else {
                questionsArray.toList()
            }

            val validQuestions = mutableListOf<MockTestQuestionItem>()
            for (itemElem in candidateElements) {
                if (itemElem !is JsonObject) {
                    discardedCount++
                    continue
                }
                val validated = parseAndValidateQuestion(itemElem)
                if (validated != null) {
                    validQuestions.add(validated)
                } else {
                    discardedCount++
                }
            }

            return ParsedMockTestBatch(
                questions = validQuestions,
                discardedTrailingOrInvalidCount = discardedCount,
                wasTruncated = wasTruncated
            )
        }

        /**
         * Resilient and flexible parser for LLM-generated mock test question batches.
         * Decodes and validates questions from diverse JSON formats; throws on empty result.
         */
        fun parseMockTestBatchFlexible(cleanedJson: String): List<MockTestQuestionItem> {
            val parsed = parseMockTestBatchDetailed(cleanedJson, wasTruncated = false)
            if (parsed.questions.isEmpty()) {
                throw IllegalStateException("The AI response did not contain any valid multiple-choice questions.")
            }
            return parsed.questions
        }

        private fun parseAndValidateQuestion(itemElem: JsonObject): MockTestQuestionItem? {
            val rawQuestionText = itemElem.findFirstString(
                "question", "questionText", "question_text", "text", "prompt", "problem", "stem", "title"
            )?.trim().orEmpty()
            val questionText = sanitizeMockTestText(rawQuestionText)
            if (questionText.isBlank() || normalizeQuestionStem(questionText).isBlank()) return null

            val rawTopic = itemElem.findFirstString(
                "topic", "subject", "category", "domain", "concept", "chapter", "section"
            )?.trim().orEmpty()
            val topic = sanitizeMockTestText(rawTopic)

            val options = extractOptionsStrict(itemElem) ?: return null
            if (options.any { it.isBlank() }) return null

            val rawType = itemElem.findFirstString("type", "questionType", "question_type", "kind")?.trim().orEmpty()
            val explicitAnswers = extractExplicitCorrectAnswers(itemElem, options)
            if (explicitAnswers.hasInvalidEntries) return null

            val isMulti = rawType.contains("MULTI", ignoreCase = true) || explicitAnswers.answers.size > 1
            val requiredMinOptions = if (isMulti) 2 else 4
            if (options.size < requiredMinOptions) return null

            val explicitCorrectIdx = extractExplicitCorrectIndex(itemElem, options)
            if (explicitCorrectIdx == INVALID_EXPLICIT_INDEX) return null

            val finalCorrectIndex: Int
            val finalCorrectAnswers: List<String>

            if (isMulti) {
                if (explicitAnswers.answers.isEmpty()) return null
                finalCorrectAnswers = explicitAnswers.answers
                finalCorrectIndex = if (explicitCorrectIdx != null) {
                    if (explicitCorrectIdx !in options.indices) return null
                    explicitCorrectIdx
                } else {
                    val firstIdx = options.indexOfFirst { it.equals(finalCorrectAnswers.first(), ignoreCase = true) }
                    if (firstIdx !in options.indices) return null
                    firstIdx
                }
            } else {
                finalCorrectIndex = when {
                    explicitCorrectIdx != null -> {
                        if (explicitCorrectIdx !in options.indices) return null
                        explicitCorrectIdx
                    }
                    explicitAnswers.answers.size == 1 -> {
                        val idx = options.indexOfFirst { it.equals(explicitAnswers.answers[0], ignoreCase = true) }
                        if (idx !in options.indices) return null
                        idx
                    }
                    else -> return null
                }
                finalCorrectAnswers = if (explicitAnswers.answers.isNotEmpty()) {
                    explicitAnswers.answers
                } else {
                    listOf(options[finalCorrectIndex])
                }
            }

            val rawExplanation = itemElem.findFirstString(
                "explanation", "rationale", "reason", "solution", "analysis", "detail"
            )?.trim().orEmpty()
            val explanation = sanitizeMockTestText(rawExplanation)
            if (explanation.isBlank()) return null

            val rawSection = itemElem.findFirstString(
                "section", "sectionName", "section_name", "part", "paperSection"
            )?.trim().orEmpty()
            val section = sanitizeMockTestText(rawSection)

            return MockTestQuestionItem(
                topic = topic,
                question = questionText,
                options = options,
                correctIndex = finalCorrectIndex,
                explanation = explanation,
                type = if (isMulti) "MULTI_SELECT" else "SINGLE_CHOICE",
                correctAnswers = finalCorrectAnswers,
                section = section
            )
        }

        private fun findQuestionsArray(element: JsonElement): JsonArray? {
            if (element is JsonArray) {
                return element
            }
            if (element is JsonObject) {
                val standardKeys = listOf(
                    "questions", "mockTest", "mock_test", "mockTests", "mock_tests",
                    "exam", "items", "mcqs", "quiz", "test", "data", "results", "list"
                )
                for (key in standardKeys) {
                    val candidate = element[key]
                    if (candidate is JsonArray && candidate.isNotEmpty()) {
                        return candidate
                    }
                }

                for ((_, value) in element) {
                    if (value is JsonArray && value.isNotEmpty() && value.firstOrNull() is JsonObject) {
                        return value
                    }
                }

                for ((_, value) in element) {
                    if (value is JsonObject) {
                        val nested = findQuestionsArray(value)
                        if (nested != null && nested.isNotEmpty()) return nested
                    }
                }
            }
            return null
        }

        private fun JsonObject.findFirstString(vararg keys: String): String? {
            for (key in keys) {
                val el = this[key]
                if (el is JsonPrimitive && el.isString) {
                    return el.content
                } else if (el is JsonPrimitive) {
                    return el.content
                }
            }
            for (key in keys) {
                val entry = this.entries.find { it.key.equals(key, ignoreCase = true) }
                if (entry != null && entry.value is JsonPrimitive) {
                    return entry.value.jsonPrimitive.content
                }
            }
            return null
        }

        private const val INVALID_EXPLICIT_INDEX = Int.MIN_VALUE

        private data class ExtractedAnswersResult(
            val answers: List<String>,
            val hasInvalidEntries: Boolean
        )

        private fun extractOptionsStrict(questionObj: JsonObject): List<String>? {
            val optionKeys = listOf(
                "options", "choices", "alternatives", "distractors", "optionsList", "options_list", "answers"
            )
            for (key in optionKeys) {
                // Skip ambiguous "answers" key when the object has explicit "options" missing unless used for choices
                if (key == "answers" && questionObj.keys.any {
                        it.equals("correctAnswers", true) || it.equals("correct_answers", true)
                    }
                ) {
                    continue
                }
                val candidate = questionObj[key]
                    ?: questionObj.entries.find { it.key.equals(key, ignoreCase = true) }?.value
                if (candidate is JsonArray) {
                    val list = mutableListOf<String>()
                    for (opt in candidate) {
                        when (opt) {
                            is JsonPrimitive -> list.add(sanitizeMockTestText(opt.content))
                            is JsonObject -> {
                                val text = opt.findFirstString("text", "option", "value", "content", "choice")
                                    ?: opt.values.filterIsInstance<JsonPrimitive>().firstOrNull()?.content
                                if (!text.isNullOrBlank()) list.add(sanitizeMockTestText(text))
                                else return null
                            }
                            else -> return null
                        }
                    }
                    if (list.isNotEmpty()) return list
                } else if (candidate is JsonObject) {
                    val sortedValues = candidate.entries
                        .sortedBy { it.key }
                        .mapNotNull {
                            val raw = (it.value as? JsonPrimitive)?.content?.trim()
                            if (!raw.isNullOrBlank()) sanitizeMockTestText(raw) else null
                        }
                    if (sortedValues.isNotEmpty()) return sortedValues
                }
            }
            return null
        }

        private fun extractExplicitCorrectIndex(questionObj: JsonObject, options: List<String>): Int? {
            val indexKeys = listOf(
                "correctIndex", "correct_index", "answerIndex", "answer_index",
                "correctAnswerIndex", "correctAnswer", "correct_answer", "correct", "answer", "key"
            )
            for (key in indexKeys) {
                val candidate = questionObj[key]
                    ?: questionObj.entries.find { it.key.equals(key, ignoreCase = true) }?.value
                if (candidate is JsonPrimitive) {
                    val intVal = candidate.intOrNull
                    if (intVal != null) {
                        return if (intVal in options.indices) intVal else INVALID_EXPLICIT_INDEX
                    }
                    val str = candidate.content.trim()
                    if (str.isBlank()) return INVALID_EXPLICIT_INDEX
                    val digitVal = str.toIntOrNull()
                    if (digitVal != null) {
                        return if (digitVal in options.indices) digitVal else INVALID_EXPLICIT_INDEX
                    }
                    if (str.length == 1 && str[0].uppercaseChar() in 'A'..'Z') {
                        val letterIdx = str[0].uppercaseChar() - 'A'
                        return if (letterIdx in options.indices) letterIdx else INVALID_EXPLICIT_INDEX
                    }
                    val matchIdx = options.indexOfFirst { opt ->
                        opt.trim().equals(str, ignoreCase = true)
                    }
                    return if (matchIdx >= 0) matchIdx else INVALID_EXPLICIT_INDEX
                }
            }
            return null
        }

        private fun resolveAnswerTokenInOptions(token: String, options: List<String>): String? {
            val trimmed = sanitizeMockTestText(token).trim()
            if (trimmed.isBlank()) return null
            val parsedInt = trimmed.toIntOrNull()
            if (parsedInt != null) {
                return if (parsedInt in options.indices) options[parsedInt] else null
            }
            if (trimmed.length == 1 && trimmed[0].uppercaseChar() in 'A'..'Z') {
                val letterIdx = trimmed[0].uppercaseChar() - 'A'
                return if (letterIdx in options.indices) options[letterIdx] else null
            }
            return options.firstOrNull { it.trim().equals(trimmed, ignoreCase = true) }
        }

        private fun extractExplicitCorrectAnswers(
            questionObj: JsonObject,
            options: List<String>
        ): ExtractedAnswersResult {
            val answerKeys = listOf(
                "correctAnswers", "correct_answers", "correctOptions", "correct_options", "correct_answer_list"
            )
            for (key in answerKeys) {
                val candidate = questionObj[key]
                    ?: questionObj.entries.find { it.key.equals(key, ignoreCase = true) }?.value
                if (candidate is JsonArray) {
                    val matched = mutableListOf<String>()
                    for (item in candidate) {
                        val rawToken = when (item) {
                            is JsonPrimitive -> item.content.trim()
                            is JsonObject -> item.findFirstString("text", "option", "value", "content", "choice").orEmpty()
                            else -> ""
                        }
                        val resolved = resolveAnswerTokenInOptions(rawToken, options)
                            ?: return ExtractedAnswersResult(emptyList(), hasInvalidEntries = true)
                        matched.add(resolved)
                    }
                    return ExtractedAnswersResult(matched.distinct(), hasInvalidEntries = false)
                } else if (candidate is JsonPrimitive) {
                    val str = candidate.content.trim()
                    if (str.isBlank()) return ExtractedAnswersResult(emptyList(), hasInvalidEntries = true)
                    val parts = if (str.contains(",")) str.split(",") else listOf(str)
                    val matched = mutableListOf<String>()
                    for (part in parts) {
                        val resolved = resolveAnswerTokenInOptions(part, options)
                            ?: return ExtractedAnswersResult(emptyList(), hasInvalidEntries = true)
                        matched.add(resolved)
                    }
                    return ExtractedAnswersResult(matched.distinct(), hasInvalidEntries = false)
                }
            }
            return ExtractedAnswersResult(emptyList(), hasInvalidEntries = false)
        }
    }
}
