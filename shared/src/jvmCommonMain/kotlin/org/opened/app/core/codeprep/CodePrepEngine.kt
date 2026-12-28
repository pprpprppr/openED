package org.opened.app.core.codeprep

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import org.opened.app.core.ai.GenerationProgress
import org.opened.app.core.ai.JsonRepairer
import org.opened.app.core.ai.MultiAiClient
import org.opened.app.core.ai.provider.AiTaskType
import org.opened.app.core.ai.provider.withAiUsageAttribution
import org.opened.app.core.database.entity.AiUsageFeature
import org.opened.app.core.database.entity.CodePrepCategory
import org.opened.app.core.database.entity.CodePrepChallengeMode
import org.opened.app.core.database.entity.CodePrepModeMix
import org.opened.app.core.database.entity.CodePrepQuestionEntity
import org.opened.app.core.database.entity.CodePrepSessionStatus
import org.opened.app.core.database.entity.CodePrepSetEntity
import org.opened.app.core.database.entity.CodePrepValidationFeedback
import org.opened.app.core.database.entity.CodePrepValidationSpec
import org.opened.app.core.database.entity.CodePrepValidationStatus
import org.opened.app.core.platform.UserPreferencesStore
import org.opened.app.domain.repository.OpenEDRepository
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class GeneratedCodePrepBatchDto(
    val questions: List<GeneratedCodePrepQuestionDto> = emptyList()
)

@Serializable
private data class GeneratedCodePrepQuestionDto(
    val title: String = "",
    val topic: String = "",
    val language: String = "",
    val challengeMode: String = "WRITE_FROM_SCRATCH",
    val promptMarkdown: String = "",
    val starterCode: String = "",
    val referenceSolution: String = "",
    val shortExplanation: String = "",
    val hintText: String = "",
    val validationSpec: CodePrepValidationSpec = CodePrepValidationSpec()
)

@Serializable
private data class AiValidationVerdictDto(
    val isPassed: Boolean = false,
    val score: Int = 0,
    val verdictTitle: String = "",
    val diagnostics: List<String> = emptyList(),
    val shortExplanation: String = ""
)

@Singleton
class CodePrepEngine(
    private val multiAiClient: MultiAiClient,
    private val openEdRepository: OpenEDRepository,
    private val codePrepRepository: CodePrepRepository,
    private val preferencesStore: UserPreferencesStore,
    private val sqlSandbox: CodePrepSqlSandbox = PlatformCodePrepSandboxes.defaultSqlSandbox,
    private val toolchainRunner: CodePrepToolchainRunner = PlatformCodePrepSandboxes.defaultToolchainRunner
) {
    @Inject
    constructor(
        multiAiClient: MultiAiClient,
        openEdRepository: OpenEDRepository,
        codePrepRepository: CodePrepRepository,
        preferencesStore: UserPreferencesStore
    ) : this(
        multiAiClient = multiAiClient,
        openEdRepository = openEdRepository,
        codePrepRepository = codePrepRepository,
        preferencesStore = preferencesStore,
        sqlSandbox = PlatformCodePrepSandboxes.defaultSqlSandbox,
        toolchainRunner = PlatformCodePrepSandboxes.defaultToolchainRunner
    )

    companion object {
        const val MIN_QUESTIONS_PER_SET = 1
        const val MAX_QUESTIONS_PER_SET = 20
        const val BATCH_SIZE = 4
    }

    private val _generationProgress = MutableStateFlow(GenerationProgress())
    val generationProgress: StateFlow<GenerationProgress> = _generationProgress.asStateFlow()

    private val activeGeneratingSetIds = ConcurrentHashMap.newKeySet<String>()
    private val json = JsonRepairer.lenientJson

    fun activeGeneratingSetIdsSnapshot(): Set<String> = activeGeneratingSetIds.toSet()

    suspend fun generateCodePrepSet(
        pathId: String?,
        title: String,
        category: CodePrepCategory,
        topicLabel: String,
        language: String,
        difficulty: String,
        modeMix: CodePrepModeMix,
        totalQuestions: Int,
        customFocusPrompt: String = ""
    ): Result<CodePrepSetEntity> = withContext(Dispatchers.IO) {
        val result = runCatching {
            val targetTotal = totalQuestions.coerceIn(MIN_QUESTIONS_PER_SET, MAX_QUESTIONS_PER_SET)
            val normalizedLang = CodePrepCatalog.normalizeLanguageId(language)
            val cleanTopic = topicLabel.trim().ifBlank { category.displayName }
            val finalTitle = title.trim().ifBlank { "$cleanTopic Code Prep" }
            val setId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()

            val header = CodePrepSetEntity(
                id = setId,
                pathId = pathId?.takeIf { it.isNotBlank() },
                title = finalTitle,
                category = category,
                topicLabel = cleanTopic,
                language = normalizedLang,
                difficulty = difficulty.trim().ifBlank { "INTERMEDIATE" },
                modeMix = modeMix,
                totalQuestions = targetTotal,
                status = CodePrepSessionStatus.GENERATING,
                createdAt = now,
                updatedAt = now
            )
            codePrepRepository.upsertCodePrepSetHeader(header)
            _generationProgress.value = GenerationProgress(
                done = 0,
                total = targetTotal,
                attempt = 1,
                status = "Preparing $cleanTopic challenges..."
            )

            val allQuestions = mutableListOf<CodePrepQuestionEntity>()
            val courseContext = loadCourseContext(pathId)
            val priorQuestions = pathId?.takeIf { it.isNotBlank() }?.let {
                codePrepRepository.getQuestionsForCodePrepPath(it)
            }.orEmpty()

            activeGeneratingSetIds.add(setId)
            try {
                withAiUsageAttribution(AiUsageFeature.CODE_PREP, testId = setId, pathId = pathId) {
                    executeBatchedGeneration(
                        setId = setId,
                        header = header,
                        courseContext = courseContext,
                        priorTitles = priorQuestions.map { it.title },
                        customFocusPrompt = customFocusPrompt,
                        existingQuestions = allQuestions
                    )
                }
            } catch (t: Throwable) {
                withContext(NonCancellable) {
                    if (allQuestions.isNotEmpty()) {
                        codePrepRepository.upsertCodePrepSetHeader(
                            header.copy(status = CodePrepSessionStatus.PARTIAL, updatedAt = System.currentTimeMillis())
                        )
                    } else {
                        codePrepRepository.deleteCodePrepSet(setId)
                    }
                    _generationProgress.value = GenerationProgress(
                        done = allQuestions.size,
                        total = targetTotal,
                        attempt = 1,
                        status = if (t is kotlinx.coroutines.CancellationException) {
                            "Cancelled (${allQuestions.size}/$targetTotal saved)"
                        } else {
                            "Stopped: ${t.message ?: "Generation failed"}"
                        }
                    )
                }
                throw t
            } finally {
                activeGeneratingSetIds.remove(setId)
            }

            val finalHeader = header.copy(
                totalQuestions = allQuestions.size,
                status = CodePrepSessionStatus.NOT_STARTED,
                updatedAt = System.currentTimeMillis()
            )
            codePrepRepository.upsertCodePrepSetHeader(finalHeader)
            _generationProgress.value = GenerationProgress(
                done = allQuestions.size,
                total = allQuestions.size,
                attempt = 1,
                status = "Ready (${allQuestions.size} challenges)"
            )
            finalHeader
        }
        val err = result.exceptionOrNull()
        if (err is kotlinx.coroutines.CancellationException) throw err
        result
    }

    suspend fun resumeCodePrepSet(setId: String): Result<CodePrepSetEntity> = withContext(Dispatchers.IO) {
        val result = runCatching {
            val existing = codePrepRepository.getCodePrepSetWithQuestions(setId)
                ?: throw IllegalArgumentException("Code Prep session not found.")
            val currentHeader = existing.set
            val existingQuestions = existing.questions.sortedBy { it.questionIndex }.toMutableList()
            if (existingQuestions.size >= currentHeader.totalQuestions) {
                val readyStatus = if (existingQuestions.any { it.hasAttemptedValidation }) {
                    CodePrepSessionStatus.IN_PROGRESS
                } else {
                    CodePrepSessionStatus.NOT_STARTED
                }
                val updated = currentHeader.copy(
                    status = readyStatus,
                    updatedAt = System.currentTimeMillis()
                )
                codePrepRepository.upsertCodePrepSetHeader(updated)
                return@runCatching updated
            }

            val resumingHeader = currentHeader.copy(
                status = CodePrepSessionStatus.GENERATING,
                updatedAt = System.currentTimeMillis()
            )
            codePrepRepository.upsertCodePrepSetHeader(resumingHeader)
            _generationProgress.value = GenerationProgress(
                done = existingQuestions.size,
                total = currentHeader.totalQuestions,
                attempt = 1,
                status = "Resuming from ${existingQuestions.size}/${currentHeader.totalQuestions}..."
            )

            val courseContext = loadCourseContext(currentHeader.pathId)
            activeGeneratingSetIds.add(setId)
            try {
                withAiUsageAttribution(AiUsageFeature.CODE_PREP, testId = setId, pathId = currentHeader.pathId) {
                    executeBatchedGeneration(
                        setId = setId,
                        header = resumingHeader,
                        courseContext = courseContext,
                        priorTitles = existingQuestions.map { it.title },
                        customFocusPrompt = "",
                        existingQuestions = existingQuestions
                    )
                }
            } catch (t: Throwable) {
                withContext(NonCancellable) {
                    val fallbackStatus = if (existingQuestions.isNotEmpty()) {
                        CodePrepSessionStatus.PARTIAL
                    } else {
                        CodePrepSessionStatus.NOT_STARTED
                    }
                    codePrepRepository.upsertCodePrepSetHeader(
                        resumingHeader.copy(status = fallbackStatus, updatedAt = System.currentTimeMillis())
                    )
                }
                throw t
            } finally {
                activeGeneratingSetIds.remove(setId)
            }

            val finalStatus = if (existingQuestions.any { it.hasAttemptedValidation }) {
                CodePrepSessionStatus.IN_PROGRESS
            } else {
                CodePrepSessionStatus.NOT_STARTED
            }
            val finishedHeader = resumingHeader.copy(
                totalQuestions = existingQuestions.size,
                status = finalStatus,
                updatedAt = System.currentTimeMillis()
            )
            codePrepRepository.upsertCodePrepSetHeader(finishedHeader)
            finishedHeader
        }
        val err = result.exceptionOrNull()
        if (err is kotlinx.coroutines.CancellationException) throw err
        result
    }

    suspend fun regenerateSingleQuestion(
        set: CodePrepSetEntity,
        question: CodePrepQuestionEntity
    ): Result<CodePrepQuestionEntity> = withContext(Dispatchers.IO) {
        runCatching {
            withAiUsageAttribution(AiUsageFeature.CODE_PREP, testId = set.id, pathId = set.pathId) {
                val systemInstruction = buildGenerationSystemInstruction(set.difficulty)
                val prompt = buildGenerationBatchPrompt(
                    set = set,
                    batchSize = 1,
                    startNumber = question.questionIndex + 1,
                    plannedModes = listOf(question.challengeMode),
                    courseContext = loadCourseContext(set.pathId),
                    avoidTitles = listOf(question.title),
                    customFocusPrompt = "Generate a fresh alternative replacement for '${question.title}' on topic '${question.topic}'."
                )
                val raw = multiAiClient.generateContent(
                    systemInstruction = systemInstruction,
                    prompt = prompt,
                    isJson = true,
                    taskType = AiTaskType.FLASHCARDS_QUIZ
                )
                val decoded = decodeBatchResponse(raw)
                val item = decoded.questions.firstOrNull()
                    ?: throw IllegalStateException("AI returned no replacement challenge.")
                val replacement = mapGeneratedQuestion(
                    item = item,
                    setId = set.id,
                    questionIndex = question.questionIndex,
                    defaultLanguage = set.language,
                    defaultTopic = set.topicLabel,
                    fallbackMode = question.challengeMode
                ).copy(id = question.id)
                codePrepRepository.replaceCodePrepQuestion(replacement)
                recomputeAndUpdateSetMetrics(set.id)
                replacement
            }
        }
    }

    suspend fun validateQuestionAnswer(
        set: CodePrepSetEntity,
        question: CodePrepQuestionEntity,
        userCode: String,
        useLocalSandbox: Boolean
    ): CodePrepValidationFeedback = withContext(Dispatchers.IO) {
        val spec = CodePrepValidators.parseSpec(question.validationSpecJson)
        val localReport = CodePrepValidators.runValidationPipeline(
            language = question.language,
            challengeMode = question.challengeMode,
            starterCode = question.starterCode,
            userCode = userCode,
            spec = spec,
            useLocalSandbox = useLocalSandbox,
            sqlSandbox = sqlSandbox,
            toolchainRunner = toolchainRunner
        )

        // Fail fast locally when editor is empty or starter TODOs are still uncompleted
        val hasPlaceholderIssue = localReport.diagnostics.any {
            it.contains("empty", ignoreCase = true) ||
                it.contains("unchanged", ignoreCase = true) ||
                it.contains("placeholder", ignoreCase = true)
        }
        val feedback = if (hasPlaceholderIssue) {
            CodePrepValidationFeedback(
                isPassed = false,
                score = 0,
                verdictTitle = "Incomplete Code",
                diagnostics = localReport.diagnostics,
                runtimeOutput = localReport.runtimeOutput,
                shortExplanation = question.shortExplanation.ifBlank {
                    "Complete all missing parts in the starter code and try validating again."
                },
                usedLocalSandbox = localReport.usedLocalSandbox
            )
        } else {
            runSemanticAiValidationOrFallback(
                set = set,
                question = question,
                userCode = userCode,
                localReport = localReport
            )
        }

        val latestQuestion = codePrepRepository.getCodePrepSetWithQuestions(set.id)
            ?.questions
            ?.firstOrNull { it.id == question.id }
        val wasRevealed = question.solutionRevealed || (latestQuestion?.solutionRevealed == true)
        val nextAttempts = maxOf(question.attemptsCount, latestQuestion?.attemptsCount ?: 0) + 1
        val nextStatus = when {
            feedback.isPassed && wasRevealed -> CodePrepValidationStatus.ASSISTED
            feedback.isPassed -> CodePrepValidationStatus.PASSED
            else -> CodePrepValidationStatus.FAILED
        }
        val feedbackJson = json.encodeToString(feedback)
        codePrepRepository.saveCodePrepValidationResult(
            questionId = question.id,
            userCode = userCode,
            validationStatus = nextStatus,
            feedbackJson = feedbackJson,
            attemptsCount = nextAttempts,
            solutionRevealed = wasRevealed
        )
        recomputeAndUpdateSetMetrics(set.id)
        feedback
    }

    suspend fun recomputeAndUpdateSetMetrics(setId: String): CodePrepSetEntity? {
        val withQuestions = codePrepRepository.getCodePrepSetWithQuestions(setId) ?: return null
        val questions = withQuestions.questions
        val passedCount = questions.count {
            it.validationStatus == CodePrepValidationStatus.PASSED ||
                it.validationStatus == CodePrepValidationStatus.ASSISTED
        }
        val total = questions.size.coerceAtLeast(1)
        val scorePct = ((passedCount.toFloat() / total.toFloat()) * 100f).toInt()
        val hasAnyActivity = questions.any {
            it.attemptsCount > 0 || it.validationStatus != CodePrepValidationStatus.UNANSWERED || it.userCode.isNotBlank()
        }
        val nextStatus = when (withQuestions.set.status) {
            CodePrepSessionStatus.GENERATING, CodePrepSessionStatus.PARTIAL -> withQuestions.set.status
            CodePrepSessionStatus.COMPLETED -> CodePrepSessionStatus.COMPLETED
            else -> if (hasAnyActivity) CodePrepSessionStatus.IN_PROGRESS else CodePrepSessionStatus.NOT_STARTED
        }
        val updated = withQuestions.set.copy(
            passedCount = passedCount,
            scorePercentage = scorePct,
            status = nextStatus,
            updatedAt = System.currentTimeMillis()
        )
        codePrepRepository.updateCodePrepSet(updated)
        return updated
    }

    private suspend fun executeBatchedGeneration(
        setId: String,
        header: CodePrepSetEntity,
        courseContext: String,
        priorTitles: List<String>,
        customFocusPrompt: String,
        existingQuestions: MutableList<CodePrepQuestionEntity>
    ) {
        val targetTotal = header.totalQuestions
        val seenTitles = priorTitles.map { it.trim().lowercase() }.toHashSet()
        existingQuestions.forEach { seenTitles.add(it.title.trim().lowercase()) }
        val avoidList = priorTitles.toMutableList()
        existingQuestions.forEach { avoidList.add(it.title) }

        val fullPlan = planModesForSet(targetTotal, header.modeMix)
        val totalBatches = ((targetTotal + BATCH_SIZE - 1) / BATCH_SIZE).coerceAtLeast(1)

        while (existingQuestions.size < targetTotal) {
            val remaining = targetTotal - existingQuestions.size
            val batchSize = minOf(BATCH_SIZE, remaining)
            val startIdx = existingQuestions.size
            val batchModes = fullPlan.subList(startIdx, minOf(startIdx + batchSize, fullPlan.size))
            val currentBatchNum = (startIdx / BATCH_SIZE) + 1

            _generationProgress.value = GenerationProgress(
                done = existingQuestions.size,
                total = targetTotal,
                attempt = currentBatchNum,
                status = "Generating batch $currentBatchNum/$totalBatches (${existingQuestions.size}/$targetTotal ready)..."
            )

            val raw = multiAiClient.generateContent(
                systemInstruction = buildGenerationSystemInstruction(header.difficulty),
                prompt = buildGenerationBatchPrompt(
                    set = header,
                    batchSize = batchSize,
                    startNumber = startIdx + 1,
                    plannedModes = batchModes,
                    courseContext = courseContext,
                    avoidTitles = avoidList.takeLast(12),
                    customFocusPrompt = customFocusPrompt
                ),
                isJson = true,
                taskType = AiTaskType.FLASHCARDS_QUIZ
            )

            val decoded = decodeBatchResponse(raw)
            if (decoded.questions.isEmpty()) {
                throw IllegalStateException("AI returned empty Code Prep batch ($currentBatchNum/$totalBatches).")
            }

            val batchEntities = mutableListOf<CodePrepQuestionEntity>()
            for ((offset, dto) in decoded.questions.take(batchSize).withIndex()) {
                val plannedMode = batchModes.getOrElse(offset) { CodePrepChallengeMode.COMPLETE_CODE }
                val mapped = mapGeneratedQuestion(
                    item = dto,
                    setId = setId,
                    questionIndex = existingQuestions.size + batchEntities.size,
                    defaultLanguage = header.language,
                    defaultTopic = header.topicLabel,
                    fallbackMode = plannedMode
                )
                val normalizedTitle = mapped.title.trim().lowercase()
                if (normalizedTitle !in seenTitles || batchEntities.isEmpty()) {
                    seenTitles.add(normalizedTitle)
                    avoidList.add(mapped.title)
                    batchEntities.add(mapped)
                }
            }

            if (batchEntities.isEmpty()) {
                throw IllegalStateException("AI did not produce usable unique challenges in batch $currentBatchNum.")
            }

            codePrepRepository.appendCodePrepQuestions(batchEntities)
            existingQuestions.addAll(batchEntities)

            _generationProgress.value = GenerationProgress(
                done = existingQuestions.size,
                total = targetTotal,
                attempt = currentBatchNum,
                status = "Saved ${existingQuestions.size}/$targetTotal challenges"
            )
        }
    }

    private suspend fun runSemanticAiValidationOrFallback(
        set: CodePrepSetEntity,
        question: CodePrepQuestionEntity,
        userCode: String,
        localReport: LocalValidatorReport
    ): CodePrepValidationFeedback {
        return try {
            withAiUsageAttribution(AiUsageFeature.CODE_PREP, testId = set.id, pathId = set.pathId) {
                val raw = multiAiClient.generateContent(
                    systemInstruction = buildValidationSystemInstruction(),
                    prompt = buildValidationPrompt(question, userCode, localReport),
                    isJson = true,
                    taskType = AiTaskType.REFINEMENT_QA
                )
                val cleaned = JsonRepairer.cleanAndRepairJson(raw)
                val parsed = json.decodeFromString(AiValidationVerdictDto.serializer(), cleaned)
                val effectivePassed = parsed.isPassed && !localReport.hardFailure
                val mergedDiagnostics = buildList {
                    addAll(localReport.diagnostics)
                    parsed.diagnostics.forEach { d ->
                        if (d.isNotBlank() && none { it.equals(d, ignoreCase = true) }) add(d)
                    }
                }
                CodePrepValidationFeedback(
                    isPassed = effectivePassed,
                    score = if (effectivePassed) parsed.score.coerceIn(70, 100) else parsed.score.coerceIn(0, 69),
                    verdictTitle = parsed.verdictTitle.ifBlank { if (effectivePassed) "Passed" else "Needs Work" },
                    diagnostics = mergedDiagnostics,
                    runtimeOutput = localReport.runtimeOutput,
                    shortExplanation = parsed.shortExplanation.ifBlank { question.shortExplanation },
                    usedLocalSandbox = localReport.usedLocalSandbox
                )
            }
        } catch (_: Exception) {
            val offlinePassed = localReport.passedAllLocalChecks && !localReport.hardFailure
            val fallbackDiagnostics = localReport.diagnostics.ifEmpty {
                listOf("Validated offline via built-in structural checks (AI grader unavailable).")
            }
            CodePrepValidationFeedback(
                isPassed = offlinePassed,
                score = if (offlinePassed) 100 else 25,
                verdictTitle = if (offlinePassed) "Local Checks Passed" else "Validation Failed",
                diagnostics = fallbackDiagnostics,
                runtimeOutput = localReport.runtimeOutput,
                shortExplanation = question.shortExplanation.ifBlank {
                    if (offlinePassed) "Your code passed all offline structural checks."
                    else "Review the structural diagnostics above and retry."
                },
                usedLocalSandbox = localReport.usedLocalSandbox
            )
        }
    }

    private fun planModesForSet(total: Int, mix: CodePrepModeMix): List<CodePrepChallengeMode> {
        return List(total) { index ->
            when (mix) {
                CodePrepModeMix.COMPLETE_ONLY -> CodePrepChallengeMode.COMPLETE_CODE
                CodePrepModeMix.FIX_ONLY -> CodePrepChallengeMode.FIX_BUG
                CodePrepModeMix.WRITE_ONLY -> CodePrepChallengeMode.WRITE_FROM_SCRATCH
                CodePrepModeMix.MIXED -> when (index % 5) {
                    0, 2 -> CodePrepChallengeMode.COMPLETE_CODE
                    1, 4 -> CodePrepChallengeMode.FIX_BUG
                    else -> CodePrepChallengeMode.WRITE_FROM_SCRATCH
                }
            }
        }
    }

    private fun decodeBatchResponse(raw: String): GeneratedCodePrepBatchDto {
        val cleaned = JsonRepairer.cleanAndRepairJson(raw)
        return json.decodeFromString(GeneratedCodePrepBatchDto.serializer(), cleaned)
    }

    private fun mapGeneratedQuestion(
        item: GeneratedCodePrepQuestionDto,
        setId: String,
        questionIndex: Int,
        defaultLanguage: String,
        defaultTopic: String,
        fallbackMode: CodePrepChallengeMode
    ): CodePrepQuestionEntity {
        val normalizedLang = CodePrepCatalog.normalizeLanguageId(item.language.ifBlank { defaultLanguage })
        val mode = CodePrepChallengeMode.entries.firstOrNull {
            it.name.equals(item.challengeMode, ignoreCase = true)
        } ?: fallbackMode
        val starter = ensureStarterUsableForMode(
            rawStarter = item.starterCode,
            solution = item.referenceSolution,
            mode = mode,
            language = normalizedLang
        )
        val normalizedSpec = item.validationSpec.copy(
            kubernetesChecks = item.validationSpec.kubernetesChecks || normalizedLang == "kubernetes",
            strictPlaceholderCheck = mode == CodePrepChallengeMode.COMPLETE_CODE || item.validationSpec.strictPlaceholderCheck
        )
        return CodePrepQuestionEntity(
            id = UUID.randomUUID().toString(),
            setId = setId,
            questionIndex = questionIndex,
            topic = item.topic.ifBlank { defaultTopic },
            language = normalizedLang,
            challengeMode = mode,
            title = item.title.ifBlank { "Challenge ${questionIndex + 1}" },
            promptMarkdown = item.promptMarkdown.ifBlank { "Complete this $normalizedLang coding task." },
            starterCode = starter,
            referenceSolution = item.referenceSolution.ifBlank { starter },
            shortExplanation = item.shortExplanation.ifBlank {
                "Verify syntax, required fields/types, and edge cases cleanly."
            },
            hintText = item.hintText,
            validationSpecJson = json.encodeToString(normalizedSpec)
        )
    }

    private fun ensureStarterUsableForMode(
        rawStarter: String,
        solution: String,
        mode: CodePrepChallengeMode,
        language: String
    ): String {
        val trimmed = rawStarter.trimEnd()
        if (mode != CodePrepChallengeMode.COMPLETE_CODE) return trimmed
        if (trimmed.isNotBlank() && (CodePrepValidators.findPlaceholderLines(trimmed).isNotEmpty() || trimmed != solution.trimEnd())) {
            return trimmed
        }
        val prefix = CodePrepCatalog.commentPrefix(language)
        return if (trimmed.isBlank()) {
            "${prefix}TODO: Complete the full $language solution here\n"
        } else {
            "$trimmed\n${prefix}TODO: Complete the missing configuration or logic\n"
        }
    }

    private suspend fun loadCourseContext(pathId: String?): String {
        val cleanId = pathId?.takeIf { it.isNotBlank() } ?: return ""
        val path = openEdRepository.getStudyPathWithModules(cleanId) ?: return ""
        val modules = path.modules.take(6).joinToString("; ") { mod ->
            val chaps = mod.chapters.take(5).joinToString(", ") { it.title }
            "${mod.module.title} [$chaps]"
        }
        return "Linked Course: ${path.studyPath.title} (${path.studyPath.topic}). Modules: $modules"
    }

    private fun buildGenerationSystemInstruction(difficulty: String): String = """
        You are an expert senior software engineer, DevOps architect, and technical interviewer creating hands-on Code Prep challenges for openED.
        Difficulty target: $difficulty.
        Respond strictly with valid JSON matching the requested schema. Never wrap outside JSON.
        Every challenge MUST be solvable cleanly inside a self-contained single-file editor without external proprietary secrets or missing files.
        For COMPLETE_CODE challenges: provide realistic partial code/YAML/Kubernetes/Terraform with clear `# TODO: ...`, `// TODO: ...`, `-- TODO: ...`, or `___` gaps that the learner completes into full valid code.
        For FIX_BUG challenges: provide realistic subtly broken code/config (wrong selector labels, bad indent, missing resource rule, off-by-one, wrong SQL join/filter) for the learner to diagnose and repair.
        For SQL challenges: provide SQLite-compatible DDL + seed INSERTs in `validationSpec.sqlSetupSql` so the learner's query can run directly in an in-memory SQLite database.
        Always include a crisp 2-4 sentence `shortExplanation` explaining the solution and why common mistakes fail.
    """.trimIndent()

    private fun buildGenerationBatchPrompt(
        set: CodePrepSetEntity,
        batchSize: Int,
        startNumber: Int,
        plannedModes: List<CodePrepChallengeMode>,
        courseContext: String,
        avoidTitles: List<String>,
        customFocusPrompt: String
    ): String {
        val modePlanText = plannedModes.mapIndexed { idx, mode ->
            "Question ${startNumber + idx}: challengeMode=${mode.name}"
        }.joinToString("\n")

        return """
            Generate EXACTLY $batchSize practical Code Prep challenges in JSON:
            {
              "questions": [
                {
                  "title": "Short descriptive title",
                  "topic": "Specific subtopic (e.g., K8s Probes, Terraform IAM, Python Async, SQL CTEs)",
                  "language": "${set.language}",
                  "challengeMode": "COMPLETE_CODE | FIX_BUG | WRITE_FROM_SCRATCH",
                  "promptMarkdown": "Clear problem description + numbered acceptance criteria.",
                  "starterCode": "Partial/buggy/stub code shown in playground editor.",
                  "referenceSolution": "Complete valid reference code.",
                  "shortExplanation": "Concise 2-4 sentence explanation of the key concept & solution.",
                  "hintText": "Optional concise hint without giving away full code.",
                  "validationSpec": {
                    "requiredTokens": ["optional essential keyword/symbol tokens"],
                    "forbiddenTokens": ["optional forbidden strings like TODO"],
                    "requiredYamlPaths": ["for yaml/kubernetes e.g. spec.template.spec.containers"],
                    "kubernetesChecks": ${set.language == "kubernetes"},
                    "sqlSetupSql": "for sql: CREATE TABLE ...; INSERT INTO ...;",
                    "sqlAssertionQuery": "optional verification SELECT after user DML",
                    "expectedOutputContains": ["optional substrings in SQL/runtime output"],
                    "stdinInput": "",
                    "strictPlaceholderCheck": true
                  }
                }
              ]
            }

            Track Category: ${set.category.displayName}
            Topic: ${set.topicLabel}
            Primary Language/Format: ${set.language}
            Difficulty: ${set.difficulty}
            $courseContext
            ${if (customFocusPrompt.isNotBlank()) "Additional User Focus: $customFocusPrompt" else ""}
            ${if (avoidTitles.isNotEmpty()) "Do NOT repeat previous challenge titles: ${avoidTitles.joinToString("; ")}" else ""}

            Required challengeMode plan for this batch:
            $modePlanText
        """.trimIndent()
    }

    private fun buildValidationSystemInstruction(): String = """
        You are an automated strict code & configuration validator for openED Code Prep.
        Return ONLY valid JSON:
        {
          "isPassed": true or false,
          "score": 0..100,
          "verdictTitle": "Short 2-4 word status (e.g., Passed, Selector Mismatch, Logic Bug, Syntax Error)",
          "diagnostics": ["1-4 concise actionable bullet items referencing exact issues or verified requirements"],
          "shortExplanation": "Concise 2-4 sentence explanation reinforcing WHY the answer works or what needs fixing."
        }
        Rules:
        - Accept valid alternative implementations/formatting/variable ordering that satisfy ALL prompt acceptance criteria.
        - Respect local syntax, SQLite execution, or CLI sandbox errors if provided below—never mark code as passed when syntax/runtime checks failed.
        - Never spoil the entire copy-paste solution in diagnostics when failing; guide clearly and keep `shortExplanation` concise (2-4 sentences).
    """.trimIndent()

    private fun buildValidationPrompt(
        question: CodePrepQuestionEntity,
        userCode: String,
        localReport: LocalValidatorReport
    ): String {
        val localDiagText = if (localReport.diagnostics.isEmpty()) {
            "All local structural/syntax checks passed."
        } else {
            localReport.diagnostics.joinToString("\n- ", prefix = "- ")
        }
        return """
            Challenge Title: ${question.title}
            Language/Format: ${question.language}
            Mode: ${question.challengeMode.name}

            Problem Specification:
            ${question.promptMarkdown}

            Starter Code:
            ```${question.language}
            ${question.starterCode}
            ```

            Reference Solution (for semantic equivalence comparison):
            ```${question.language}
            ${question.referenceSolution}
            ```

            Learner's Submitted Code:
            ```${question.language}
            $userCode
            ```

            Local Structural / Runtime Diagnostics (hardFailure=${localReport.hardFailure}, usedLocalSandbox=${localReport.usedLocalSandbox}):
            $localDiagText
            ${if (localReport.runtimeOutput.isNotBlank()) "Captured Runtime/SQL Output:\n${localReport.runtimeOutput}" else ""}
        """.trimIndent()
    }
}
