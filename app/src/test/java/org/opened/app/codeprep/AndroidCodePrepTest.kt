package org.opened.app.codeprep

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.opened.app.core.ai.AiProvider
import org.opened.app.core.ai.MultiAiClient
import org.opened.app.core.ai.provider.AiCapabilityRegistry
import org.opened.app.core.ai.provider.AiProviderAdapter
import org.opened.app.core.ai.provider.ConnectionTestResult
import org.opened.app.core.ai.provider.ModelCapability
import org.opened.app.core.ai.provider.TokenUsageTracker
import org.opened.app.core.codeprep.CodePrepEngine
import org.opened.app.core.codeprep.CodePrepValidators
import org.opened.app.core.codeprep.PlatformCodePrepSandboxes
import org.opened.app.core.database.OpenEDDatabase
import org.opened.app.core.database.entity.CodePrepCategory
import org.opened.app.core.database.entity.CodePrepChallengeMode
import org.opened.app.core.database.entity.CodePrepModeMix
import org.opened.app.core.database.entity.CodePrepQuestionEntity
import org.opened.app.core.database.entity.CodePrepSessionStatus
import org.opened.app.core.database.entity.CodePrepSetEntity
import org.opened.app.core.database.entity.CodePrepValidationSpec
import org.opened.app.core.database.entity.CodePrepValidationStatus
import org.opened.app.core.datastore.UserPreferences
import org.opened.app.core.platform.ApiKeyStore
import org.opened.app.core.platform.UserPreferencesStore
import org.opened.app.domain.repository.OpenEDRepositoryImpl
import org.opened.app.ui.codeprep.CodePrepHubViewModel
import org.opened.app.ui.codeprep.CodePrepPlaygroundViewModel
import org.opened.app.ui.codeprep.CodePrepSyntaxHighlighter
import org.opened.app.ui.codeprep.applyAutoIndentOnSoftNewline
import org.opened.app.ui.codeprep.insertEditorSnippet
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AndroidCodePrepTest {

    private lateinit var database: OpenEDDatabase
    private lateinit var repository: OpenEDRepositoryImpl

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        database = Room.inMemoryDatabaseBuilder(context, OpenEDDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = OpenEDRepositoryImpl(
            database = database,
            studyPathDao = database.studyPathDao(),
            moduleDao = database.moduleDao(),
            chapterDao = database.chapterDao(),
            revisionDao = database.chapterRevisionDao(),
            linkDao = database.chapterLinkDao(),
            qaDao = database.chapterQaDao(),
            masteryQuizDao = database.masteryQuizDao(),
            adaptiveLearningDao = database.adaptiveLearningDao(),
            documentDao = database.documentDao(),
            syncTombstoneDao = database.syncTombstoneDao(),
            mockTestDao = database.mockTestDao(),
            aiUsageDao = database.aiUsageDao(),
            examPlanDao = database.examPlanDao(),
            codePrepDao = database.codePrepDao()
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun androidSqlSandbox_executesQueriesDmlAssertionsAndBlocksUnsafeStatements() = runBlocking {
        assertFalse(PlatformCodePrepSandboxes.defaultToolchainRunner.supportsLocalCliExecution)

        val selectSpec = CodePrepValidationSpec(
            sqlSetupSql = """
                CREATE TABLE deployments (id INTEGER PRIMARY KEY, env TEXT, replicas INTEGER);
                INSERT INTO deployments (id, env, replicas) VALUES (1, 'prod', 3), (2, 'staging', 1);
            """.trimIndent(),
            expectedOutputContains = listOf("prod | 3")
        )
        val passReport = CodePrepValidators.runValidationPipeline(
            language = "sql",
            challengeMode = CodePrepChallengeMode.WRITE_FROM_SCRATCH,
            starterCode = "",
            userCode = "SELECT env, replicas FROM deployments WHERE replicas >= 2;",
            spec = selectSpec,
            useLocalSandbox = true // safely ignored on Android
        )
        assertFalse(passReport.hardFailure)
        assertTrue(passReport.passedAllLocalChecks)
        assertFalse(passReport.usedLocalSandbox)
        assertTrue(passReport.runtimeOutput.contains("prod | 3"))

        // DML mutation + assertion query
        val dmlSpec = CodePrepValidationSpec(
            sqlSetupSql = "CREATE TABLE tasks (id INTEGER PRIMARY KEY, done INTEGER); INSERT INTO tasks VALUES (1, 0);",
            sqlAssertionQuery = "SELECT id, done FROM tasks WHERE id = 1;",
            expectedOutputContains = listOf("1 | 1")
        )
        val dmlReport = CodePrepValidators.runValidationPipeline(
            language = "sql",
            challengeMode = CodePrepChallengeMode.COMPLETE_CODE,
            starterCode = "UPDATE tasks SET done = 0;",
            userCode = "UPDATE tasks SET done = 1 WHERE id = 1;",
            spec = dmlSpec,
            useLocalSandbox = false
        )
        assertFalse(dmlReport.hardFailure)
        assertTrue(dmlReport.passedAllLocalChecks)
        assertTrue(dmlReport.runtimeOutput.contains("-- Assertion Query Output --"))
        assertTrue(dmlReport.runtimeOutput.contains("1 | 1"))

        // Blocked statements
        val blockedReport = CodePrepValidators.runValidationPipeline(
            language = "sql",
            challengeMode = CodePrepChallengeMode.WRITE_FROM_SCRATCH,
            starterCode = "",
            userCode = "ATTACH DATABASE ':memory:' AS extra;",
            spec = selectSpec,
            useLocalSandbox = false
        )
        assertTrue(blockedReport.hardFailure)
        assertTrue(blockedReport.diagnostics.any { it.contains("ATTACH DATABASE") })

        // Missing table error
        val missingTableReport = CodePrepValidators.runValidationPipeline(
            language = "sql",
            challengeMode = CodePrepChallengeMode.WRITE_FROM_SCRATCH,
            starterCode = "",
            userCode = "SELECT * FROM nonexistent_tbl;",
            spec = selectSpec,
            useLocalSandbox = false
        )
        assertTrue(missingTableReport.hardFailure)
        assertTrue(missingTableReport.diagnostics.any { it.contains("SQLite error") })
    }

    @Test
    fun roomPersistenceAndBackupRoundTrip_preserveCodePrepAndRespectTombstones() = runBlocking {
        val set = CodePrepSetEntity(
            id = "and-set-1",
            title = "Android K8s & SQL",
            category = CodePrepCategory.KUBERNETES,
            topicLabel = "Deployments",
            language = "kubernetes",
            difficulty = "INTERMEDIATE",
            modeMix = CodePrepModeMix.MIXED,
            totalQuestions = 2,
            status = CodePrepSessionStatus.IN_PROGRESS,
            passedCount = 1,
            scorePercentage = 50,
            updatedAt = 1000L
        )
        val q1 = CodePrepQuestionEntity(
            id = "and-q1",
            setId = "and-set-1",
            questionIndex = 0,
            topic = "Probes",
            language = "kubernetes",
            challengeMode = CodePrepChallengeMode.COMPLETE_CODE,
            title = "Add Readiness Probe",
            promptMarkdown = "Set path `/readyz`.",
            starterCode = "readinessProbe:\n  # TODO: httpGet",
            referenceSolution = "readinessProbe:\n  httpGet:\n    path: /readyz\n    port: 8080",
            shortExplanation = "Readiness probes control traffic routing.",
            userCode = "readinessProbe:\n  httpGet:\n    path: /readyz\n    port: 8080",
            validationStatus = CodePrepValidationStatus.PASSED,
            attemptsCount = 1
        )
        val q2 = CodePrepQuestionEntity(
            id = "and-q2",
            setId = "and-set-1",
            questionIndex = 1,
            topic = "SQL",
            language = "sql",
            challengeMode = CodePrepChallengeMode.WRITE_FROM_SCRATCH,
            title = "Count Active Pods",
            promptMarkdown = "Count pods with `ready = 1`.",
            starterCode = "SELECT COUNT(*) FROM pods;"
        )
        repository.saveCodePrepSetWithQuestions(set, listOf(q1, q2))

        // Upserting set header must never cascade-delete child questions
        repository.upsertCodePrepSetHeader(set.copy(title = "Android K8s & SQL Updated", updatedAt = 2000L))
        val loaded = repository.getCodePrepSetWithQuestions("and-set-1")
        assertNotNull(loaded)
        assertEquals("Android K8s & SQL Updated", loaded!!.set.title)
        assertEquals(2, loaded.questions.size)

        // Draft and solution revealed persistence
        repository.saveCodePrepDraft("and-q2", "SELECT COUNT(*) FROM pods WHERE ready = 1;")
        repository.markCodePrepSolutionRevealed("and-q2")
        val afterDraft = repository.getCodePrepSetWithQuestions("and-set-1")!!
        assertEquals("SELECT COUNT(*) FROM pods WHERE ready = 1;", afterDraft.questions[1].userCode)
        assertTrue(afterDraft.questions[1].solutionRevealed)

        // Export backup bundle -> delete set (creates CODE_PREP_SET tombstone) -> merge import does NOT resurrect older set
        val bundle = repository.exportDatabase()
        assertEquals(1, bundle.codePrepSets.size)
        assertEquals(2, bundle.codePrepQuestions.size)

        repository.deleteCodePrepSet("and-set-1")
        assertNull(repository.getCodePrepSetWithQuestions("and-set-1"))

        repository.importDatabase(bundle, overwrite = false)
        assertNull("Deleted set with newer tombstone must stay deleted on merge", repository.getCodePrepSetWithQuestions("and-set-1"))

        // Overwrite restore brings set back cleanly
        repository.importDatabase(bundle, overwrite = true)
        val restored = repository.getCodePrepSetWithQuestions("and-set-1")
        assertNotNull(restored)
        assertEquals(2, restored!!.questions.size)
        assertEquals("SELECT COUNT(*) FROM pods WHERE ready = 1;", restored.questions[1].userCode)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun androidEngineAndViewModels_validateAndPersistWithLocalSandboxDisabled() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            val prefs = TestPrefsStore()
            val keyStore = TestApiKeyStore()
            val fakeAdapter = FakeCodePrepAiAdapter(
                batchResponse = """
                    {
                      "questions": [
                        {
                          "title": "Fix Python Filter",
                          "topic": "Comprehensions",
                          "language": "python",
                          "challengeMode": "COMPLETE_CODE",
                          "promptMarkdown": "Return positive even numbers.",
                          "starterCode": "def evens(nums):\n    # TODO: filter\n    return []",
                          "referenceSolution": "def evens(nums):\n    return [n for n in nums if n > 0 and n % 2 == 0]",
                          "shortExplanation": "List comprehensions filter cleanly.",
                          "hintText": "Check n % 2 == 0.",
                          "validationSpec": { "requiredTokens": ["def evens"], "strictPlaceholderCheck": true }
                        },
                        {
                          "title": "SQL Filter",
                          "topic": "SQL",
                          "language": "sql",
                          "challengeMode": "WRITE_FROM_SCRATCH",
                          "promptMarkdown": "Select active names.",
                          "starterCode": "SELECT name FROM users;",
                          "referenceSolution": "SELECT name FROM users WHERE active = 1;",
                          "shortExplanation": "Use WHERE active = 1.",
                          "validationSpec": {
                            "sqlSetupSql": "CREATE TABLE users (name TEXT, active INT); INSERT INTO users VALUES ('Ada', 1), ('Bob', 0);",
                            "expectedOutputContains": ["Ada"]
                          }
                        }
                      ]
                    }
                """.trimIndent(),
                validationResponse = """
                    {
                      "isPassed": true,
                      "score": 98,
                      "verdictTitle": "Passed",
                      "diagnostics": ["Verified cleanly."],
                      "shortExplanation": "All requirements met."
                    }
                """.trimIndent()
            )
            val registry = AiCapabilityRegistry(fakeAdapter, null, null, null, TokenUsageTracker())
            val multiAiClient = MultiAiClient(registry, keyStore, prefs)
            val engine = CodePrepEngine(multiAiClient, repository, repository, prefs)

            val created = engine.generateCodePrepSet(
                pathId = null,
                title = "Mobile Sprint",
                category = CodePrepCategory.LANGUAGES,
                topicLabel = "Python & SQL",
                language = "python",
                difficulty = "INTERMEDIATE",
                modeMix = CodePrepModeMix.MIXED,
                totalQuestions = 2
            ).getOrThrow()

            val hubVm = CodePrepHubViewModel(repository, repository, engine)
            hubVm.loadHub()
            val hubState = hubVm.uiState.first { !it.isLoading && it.allSets.size == 1 }
            assertFalse(hubState.supportsLocalSandbox)

            val pgVm = CodePrepPlaygroundViewModel(repository, engine)
            try {
                pgVm.loadSession(created.id)
                val loaded = pgVm.uiState.first { !it.isLoading && it.totalQuestions == 2 }
                assertFalse(loaded.supportsLocalSandbox)
                assertFalse(loaded.useLocalSandbox)

                // Jump to Q2 SQL and validate directly
                pgVm.selectQuestion(1)
                pgVm.updateEditorCode("SELECT name FROM users WHERE active = 1;")
                pgVm.validateCurrentQuestion()
                val afterSql = pgVm.uiState.first { !it.isValidating && it.currentFeedback != null }
                assertTrue(afterSql.currentFeedback!!.isPassed)
                assertTrue(afterSql.currentFeedback!!.runtimeOutput.contains("Ada"))

                // Jump to Q1, reveal & load solution, validate -> ASSISTED
                pgVm.selectQuestion(0)
                pgVm.revealSolution()
                pgVm.loadSolutionIntoEditor()
                pgVm.validateCurrentQuestion()
                val afterQ1 = pgVm.uiState.first {
                    !it.isValidating && it.currentQuestion?.validationStatus == CodePrepValidationStatus.ASSISTED
                }
                assertTrue(afterQ1.currentFeedback!!.isPassed)

                var completedId: String? = null
                pgVm.finishSession { completedId = it }
                kotlinx.coroutines.withTimeout(5_000L) {
                    while (completedId == null) kotlinx.coroutines.delay(10L)
                }
                assertEquals(created.id, completedId)
                val finalSet = repository.getCodePrepSetWithQuestions(created.id)
                assertEquals(CodePrepSessionStatus.COMPLETED, finalSet?.set?.status)
                assertEquals(100, finalSet?.set?.scorePercentage)
            } finally {
                pgVm.stopBackgroundJobs()
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun mobileEditorHelpersAndHighlighter_insertSymbolsAndAutoIndentCleanly() {
        val initial = TextFieldValue("def f():\n", TextRange(9))
        val inserted = insertEditorSnippet(initial, "{}")
        assertEquals("def f():\n{}", inserted.text)
        assertEquals(11, inserted.selection.start)

        // Soft Enter after ':' increases indent
        val prev = TextFieldValue("  if ok:", TextRange(8))
        val afterEnter = TextFieldValue("  if ok:\n", TextRange(9))
        val indented = applyAutoIndentOnSoftNewline(prev, afterEnter, indentSize = 4)
        assertEquals("  if ok:\n      ", indented.text)
        assertEquals(15, indented.selection.start)

        // Multi-char paste with newline does not trigger auto-indent
        val pasted = TextFieldValue("  if ok:\nreturn 1", TextRange(17))
        val unchanged = applyAutoIndentOnSoftNewline(prev, pasted, indentSize = 4)
        assertEquals(pasted, unchanged)

        // Syntax highlighter keeps 1:1 length
        val code = "apiVersion: apps/v1\nkind: Deployment\nreplicas: ___"
        assertEquals(code.length, CodePrepSyntaxHighlighter.highlight(code, "kubernetes").text.length)
    }

    private class FakeCodePrepAiAdapter(
        private val batchResponse: String,
        private val validationResponse: String
    ) : AiProviderAdapter {
        override val provider: AiProvider = AiProvider.GEMINI

        override suspend fun generateContent(
            model: String,
            systemInstruction: String,
            prompt: String,
            isJson: Boolean
        ): String {
            return if (systemInstruction.contains("validator", ignoreCase = true)) {
                validationResponse
            } else {
                batchResponse
            }
        }

        override fun streamGenerateContent(model: String, systemInstruction: String, prompt: String): Flow<String> = emptyFlow()
        override suspend fun testConnection(): ConnectionTestResult = ConnectionTestResult(true, "ok")
        override suspend fun fetchLiveModels(): Result<List<String>> = Result.success(listOf("gemini-3.8-flash"))
        override fun getCapabilities(model: String): ModelCapability = ModelCapability(modelId = model, displayName = model)
    }

    private class TestPrefsStore : UserPreferencesStore {
        private val flow = MutableStateFlow(UserPreferences())
        override val userPreferencesFlow: Flow<UserPreferences> = flow
        override suspend fun setSelectedProvider(provider: String) {}
        override suspend fun setSelectedModel(model: String) {}
        override suspend fun setSelectionMode(mode: String) {}
        override suspend fun setCustomBaseUrl(url: String) {}
        override suspend fun setCustomSystemInstructions(instructions: String) {}
        override suspend fun setAutoBackupEnabled(enabled: Boolean) {}
        override suspend fun setLastBackupTimestamp(timestamp: Long) {}
        override suspend fun setBackupAccountEmail(email: String?) {}
        override suspend fun setBackupDriveFileId(fileId: String?) {}
        override suspend fun setLearningLanguage(language: String) {}
        override suspend fun setBilingualTerminologyEnabled(enabled: Boolean) {}
        override suspend fun setHighContrastEnabled(enabled: Boolean) {}
        override suspend fun setReducedMotionEnabled(enabled: Boolean) {}
        override suspend fun setSyncProviderId(providerId: String) {}
        override suspend fun setWebDavConfig(url: String, username: String) {}
        override suspend fun setLinkedBackupUri(uri: String?) {}
        override suspend fun setMaxOutputTokensOverride(maxTokens: Int) {}
    }

    private class TestApiKeyStore : ApiKeyStore {
        override val activeApiKey: StateFlow<String?> = MutableStateFlow("test-key")
        override val activeModel: StateFlow<String> = MutableStateFlow("gemini-3.8-flash")
        override fun warmUp() {}
        override fun getApiKeyForProvider(provider: AiProvider): String? = "test-key"
        override fun saveApiKeyForProvider(provider: AiProvider, apiKey: String) {}
        override fun clearApiKeyForProvider(provider: AiProvider) {}
        override fun hasApiKeyForProvider(provider: AiProvider): Boolean = true
        override fun getModelForProvider(provider: AiProvider): String = "gemini-3.8-flash"
        override fun saveModelForProvider(provider: AiProvider, model: String) {}
        override fun getCustomBaseUrl(): String = ""
        override fun saveCustomBaseUrl(url: String) {}
        override fun getApiKey(): String? = "test-key"
        override fun saveApiKey(apiKey: String) {}
        override fun clearApiKey() {}
        override fun hasApiKey(): Boolean = true
    }
}
