package org.opened.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.PlatformContext
import androidx.compose.ui.scene.CanvasLayersComposeScene
import androidx.compose.ui.scene.ComposeSceneContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.opened.app.core.ai.AiProvider
import org.opened.app.core.ai.JsonRepairer
import org.opened.app.core.ai.MultiAiClient
import org.opened.app.core.ai.provider.AiCapabilityRegistry
import org.opened.app.core.ai.provider.AiProviderAdapter
import org.opened.app.core.ai.provider.ConnectionTestResult
import org.opened.app.core.ai.provider.ModelCapability
import org.opened.app.core.ai.provider.TokenUsageTracker
import org.opened.app.core.codeprep.CodePrepEngine
import org.opened.app.core.codeprep.CodePrepValidators
import org.opened.app.core.database.entity.CodePrepCategory
import org.opened.app.core.database.entity.CodePrepChallengeMode
import org.opened.app.core.database.entity.CodePrepModeMix
import org.opened.app.core.database.entity.CodePrepQuestionEntity
import org.opened.app.core.database.entity.CodePrepSessionStatus
import org.opened.app.core.database.entity.CodePrepSetEntity
import org.opened.app.core.database.entity.CodePrepValidationFeedback
import org.opened.app.core.database.entity.CodePrepValidationSpec
import org.opened.app.core.database.entity.CodePrepValidationStatus
import org.opened.app.core.datastore.UserPreferences
import org.opened.app.core.drive.BackupBundle
import org.opened.app.core.drive.SyncConflictResolution
import org.opened.app.core.platform.ApiKeyStore
import org.opened.app.core.platform.UserPreferencesStore
import org.opened.app.ui.codeprep.CodePrepHubScreen
import org.opened.app.ui.codeprep.CodePrepHubViewModel
import org.opened.app.ui.codeprep.CodePrepPlaygroundScreen
import org.opened.app.ui.codeprep.CodePrepPlaygroundViewModel
import org.opened.app.ui.codeprep.CodePrepResultScreen
import org.opened.app.ui.codeprep.CodePrepResultViewModel
import org.opened.app.ui.codeprep.CodePrepSyntaxHighlighter
import org.opened.app.ui.platform.LocalOpenEdViewModelFactory
import org.opened.desktop.ui.DesktopLayoutController
import org.opened.desktop.ui.LocalDesktopLayoutController
import org.opened.desktop.ui.ROUTE_CODE_PREP_HUB
import org.opened.desktop.ui.ROUTE_CODE_PREP_RESULT
import org.opened.desktop.ui.ROUTE_CODE_PREP_SESSION
import org.opened.desktop.ui.screens.DesktopCodePrepHubScreen
import org.opened.desktop.ui.screens.DesktopCodePrepPlaygroundScreen
import org.opened.desktop.ui.screens.DesktopCodePrepResultScreen
import org.opened.desktop.ui.theme.DesktopOpenEDTheme
import java.io.File
import java.sql.DriverManager
import javax.swing.SwingUtilities
import kotlin.reflect.KClass

class CodePrepTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `validators catch incomplete TODOs bad YAML K8s selector mismatch and HCL labels cleanly`() = runBlocking {
        // 1. Unchanged partial starter / TODO marker rejected locally
        val starter = """
            def sum_even(nums):
                # TODO: filter even ints and return sum
                return 0
        """.trimIndent()
        val unchangedReport = CodePrepValidators.runValidationPipeline(
            language = "python",
            challengeMode = CodePrepChallengeMode.COMPLETE_CODE,
            starterCode = starter,
            userCode = starter,
            spec = CodePrepValidationSpec(),
            useLocalSandbox = false
        )
        assertTrue(unchangedReport.hardFailure)
        assertTrue(unchangedReport.diagnostics.any { it.contains("unchanged", ignoreCase = true) })

        val todoLeftReport = CodePrepValidators.runValidationPipeline(
            language = "python",
            challengeMode = CodePrepChallengeMode.COMPLETE_CODE,
            starterCode = starter,
            userCode = "def sum_even(nums):\n    # TODO: still blank\n    return sum(nums)",
            spec = CodePrepValidationSpec(),
            useLocalSandbox = false
        )
        assertTrue(todoLeftReport.hardFailure)
        assertTrue(todoLeftReport.diagnostics.any { it.contains("placeholder", ignoreCase = true) })

        // 2. Python triple-quoted docstrings with apostrophes do not falsely trip quote balancer
        val validPython = """
            def greet(name: str) -> str:
                ""${'"'}Returns the learner's greeting cleanly.""${'"'}
                return f"Hello, {name}"
        """.trimIndent()
        val pyReport = CodePrepValidators.runValidationPipeline(
            language = "python",
            challengeMode = CodePrepChallengeMode.WRITE_FROM_SCRATCH,
            starterCode = "",
            userCode = validPython,
            spec = CodePrepValidationSpec(),
            useLocalSandbox = false
        )
        assertFalse(pyReport.hardFailure)
        assertTrue(pyReport.passedAllLocalChecks)

        // 3. YAML tabs and K8s selector mismatch detected cleanly
        val badK8s = """
            apiVersion: apps/v1
            kind: Deployment
            metadata:
              name: web-app
            spec:
              selector:
                matchLabels:
                  app: web
              template:
                metadata:
                  labels:
                    app: api
                spec:
                  containers:
                    - name: nginx
                      image: nginx:1.25
        """.trimIndent()
        val k8sErrors = CodePrepValidators.validateYamlStructure(badK8s, requireK8sKeys = true)
        assertTrue("Expected K8s selector mismatch, got $k8sErrors", k8sErrors.any { it.contains("selector mismatch") })

        val tabYamlErrors = CodePrepValidators.validateYamlStructure("apiVersion: v1\n\tkind: Pod")
        assertTrue(tabYamlErrors.any { it.contains("Tab indentation") })

        val goodK8s = badK8s.replace("app: api", "app: web")
        assertTrue(CodePrepValidators.validateYamlStructure(goodK8s, requiredPaths = listOf("spec.template.spec.containers"), requireK8sKeys = true).isEmpty())

        // 4. Terraform HCL validation catches invalid label counts and passes valid resource/variable blocks
        val badHcl = """
            resource "aws_s3_bucket" {
              bucket = "my-bucket"
            }
        """.trimIndent()
        val badHclErrors = CodePrepValidators.validateTerraformHclStructure(badHcl)
        assertTrue(badHclErrors.any { it.contains("2 quoted labels") })

        val goodHcl = """
            variable "bucket_name" {
              type = string
            }

            resource "aws_s3_bucket" "logs" {
              bucket = var.bucket_name
            }
        """.trimIndent()
        assertTrue(CodePrepValidators.validateTerraformHclStructure(goodHcl).isEmpty())
    }

    @Test
    fun `sql in-memory sqlite sandbox validates real queries and captures output`() = runBlocking {
        val spec = CodePrepValidationSpec(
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
            spec = spec,
            useLocalSandbox = false
        )
        assertFalse(passReport.hardFailure)
        assertTrue(passReport.passedAllLocalChecks)
        assertTrue(passReport.runtimeOutput.contains("prod | 3"))

        val failReport = CodePrepValidators.runValidationPipeline(
            language = "sql",
            challengeMode = CodePrepChallengeMode.WRITE_FROM_SCRATCH,
            starterCode = "",
            userCode = "SELECT env, replicas FROM missing_table;",
            spec = spec,
            useLocalSandbox = false
        )
        assertTrue(failReport.hardFailure)
        assertTrue(failReport.diagnostics.any { it.contains("SQLite error") })
    }

    @Test
    fun `syntax highlighter preserves exact string length for YAML HCL and Python`() {
        val samples = listOf(
            "yaml" to "apiVersion: apps/v1\nkind: Deployment # TODO: finish replicas\nreplicas: ___",
            "terraform" to "resource \"aws_s3_bucket\" \"data\" {\n  bucket = \"openED\"\n}",
            "python" to "def solve(x):\n    # TODO: implement\n    return x * 2"
        )
        for ((lang, code) in samples) {
            val annotated = CodePrepSyntaxHighlighter.highlight(code, lang)
            assertEquals("Length must stay 1:1 for OffsetMapping.Identity ($lang)", code.length, annotated.text.length)
        }
    }

    @Test
    fun `sqlite migrates v8 to v9 and round-trips Code Prep data and tombstones in zip backups`() = runBlocking {
        val dbFile = File(tempFolder.root, "legacy_v8.db")
        // Seed a legacy v8 schema DB cleanly before opening DesktopOpenEDRepository
        DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
            conn.createStatement().use { st ->
                st.executeUpdate("CREATE TABLE `schema_version` (`id` INTEGER NOT NULL PRIMARY KEY CHECK (`id` = 1), `version` INTEGER NOT NULL)")
                st.executeUpdate("INSERT INTO `schema_version` (`id`, `version`) VALUES (1, 8)")
            }
        }

        val repo = DesktopOpenEDRepository(dbFile.absolutePath)
        val set = CodePrepSetEntity(
            id = "cp-set-1",
            title = "K8s & Terraform Mastery",
            category = CodePrepCategory.KUBERNETES,
            topicLabel = "K8s Deployments",
            language = "kubernetes",
            difficulty = "INTERMEDIATE",
            modeMix = CodePrepModeMix.MIXED,
            totalQuestions = 2,
            status = CodePrepSessionStatus.IN_PROGRESS,
            passedCount = 1,
            scorePercentage = 50
        )
        val q1 = CodePrepQuestionEntity(
            id = "cp-q1",
            setId = "cp-set-1",
            questionIndex = 0,
            topic = "Deployments",
            language = "kubernetes",
            challengeMode = CodePrepChallengeMode.COMPLETE_CODE,
            title = "Complete Liveness Probe",
            promptMarkdown = "Add `httpGet` probe on `/healthz` port `8080`.",
            starterCode = "livenessProbe:\n  # TODO: httpGet",
            referenceSolution = "livenessProbe:\n  httpGet:\n    path: /healthz\n    port: 8080",
            shortExplanation = "HTTP liveness probes restart unhealthy containers cleanly.",
            userCode = "livenessProbe:\n  httpGet:\n    path: /healthz\n    port: 8080",
            validationStatus = CodePrepValidationStatus.PASSED,
            attemptsCount = 1
        )
        val q2 = CodePrepQuestionEntity(
            id = "cp-q2",
            setId = "cp-set-1",
            questionIndex = 1,
            topic = "Services",
            language = "kubernetes",
            challengeMode = CodePrepChallengeMode.FIX_BUG,
            title = "Fix Selector Label",
            promptMarkdown = "Match `selector.app` with Deployment label `web`.",
            starterCode = "selector:\n  app: api",
            referenceSolution = "selector:\n  app: web",
            shortExplanation = "Service selectors must match Pod labels."
        )
        repo.saveCodePrepSetWithQuestions(set, listOf(q1, q2))

        val loaded = repo.getCodePrepSetWithQuestions("cp-set-1")
        assertNotNull(loaded)
        assertEquals(2, loaded!!.questions.size)
        assertEquals(CodePrepValidationStatus.PASSED, loaded.questions[0].validationStatus)

        // Export and restore into a brand new PC repository via DesktopBackupGateway
        val prefs = TestPrefsStore()
        val sourceGateway = DesktopBackupGateway(repo, prefs)
        val zipBytes = sourceGateway.createBackupZipBytes()

        val restoreDb = File(tempFolder.root, "restored.db")
        val targetRepo = DesktopOpenEDRepository(restoreDb.absolutePath)
        val targetGateway = DesktopBackupGateway(targetRepo, prefs)
        targetGateway.restoreFromZipBytes(zipBytes, SyncConflictResolution.OVERWRITE_LOCAL)

        val restored = targetRepo.getCodePrepSetWithQuestions("cp-set-1")
        assertNotNull(restored)
        assertEquals("K8s & Terraform Mastery", restored!!.set.title)
        assertEquals(2, restored.questions.size)
        assertEquals("livenessProbe:\n  httpGet:\n    path: /healthz\n    port: 8080", restored.questions[0].userCode)

        // Old backup JSON lacking codePrep fields still deserializes cleanly
        val legacyJson = """{"formatVersion":2,"version":3,"exportedAt":1700000000000,"studyPaths":[]}"""
        val decodedLegacy = BackupBundle.decodeValidatedJson(JsonRepairer.lenientJson, legacyJson)
        assertTrue(decodedLegacy.codePrepSets.isEmpty())
        assertTrue(decodedLegacy.codePrepQuestions.isEmpty())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `engine generation and playground viewModel support unrestricted switching retry reveal and opt-in sandbox`() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            val repo = DesktopOpenEDRepository(File(tempFolder.root, "vm_codeprep.db").absolutePath)
            val prefs = TestPrefsStore()
            val keyStore = TestApiKeyStore()
            val fakeAdapter = FakeCodePrepAiAdapter(
                batchResponse = """
                    {
                      "questions": [
                        {
                          "title": "Complete Python Filter",
                          "topic": "Python Comprehensions",
                          "language": "python",
                          "challengeMode": "COMPLETE_CODE",
                          "promptMarkdown": "Complete `evens` to keep even positive ints.",
                          "starterCode": "def evens(nums):\n    # TODO: filter nums\n    return []",
                          "referenceSolution": "def evens(nums):\n    return [n for n in nums if n > 0 and n % 2 == 0]",
                          "shortExplanation": "List comprehensions filter elements concisely without mutating the input list.",
                          "hintText": "Use modulo `% 2 == 0`.",
                          "validationSpec": { "requiredTokens": ["def evens"], "strictPlaceholderCheck": true }
                        },
                        {
                          "title": "Fix YAML GitHub Action",
                          "topic": "GitHub Actions",
                          "language": "yaml",
                          "challengeMode": "FIX_BUG",
                          "promptMarkdown": "Ensure valid YAML indentation on steps.",
                          "starterCode": "on: [push]\njobs:\n  test:\n    runs-on: ubuntu-latest\n    steps:\n      - run: echo ok",
                          "referenceSolution": "on: [push]\njobs:\n  test:\n    runs-on: ubuntu-latest\n    steps:\n      - run: echo ok",
                          "shortExplanation": "Valid YAML steps align dashes cleanly under the sequence key.",
                          "hintText": "Check indentation spaces.",
                          "validationSpec": { "requiredYamlPaths": ["jobs.test.steps"] }
                        },
                        {
                          "title": "Query Active Users",
                          "topic": "SQL Filtering",
                          "language": "sql",
                          "challengeMode": "WRITE_FROM_SCRATCH",
                          "promptMarkdown": "Select `name` from `users` where `active = 1`.",
                          "starterCode": "SELECT name FROM users;",
                          "referenceSolution": "SELECT name FROM users WHERE active = 1;",
                          "shortExplanation": "Filtering rows via WHERE avoids pulling inactive rows.",
                          "hintText": "Filter active = 1.",
                          "validationSpec": {
                            "sqlSetupSql": "CREATE TABLE users (id INT, name TEXT, active INT); INSERT INTO users VALUES (1, 'Ada', 1), (2, 'Bob', 0);",
                            "expectedOutputContains": ["Ada"]
                          }
                        }
                      ]
                    }
                """.trimIndent(),
                validationResponse = """
                    {
                      "isPassed": true,
                      "score": 100,
                      "verdictTitle": "All Checks Passed",
                      "diagnostics": ["Code matches specification cleanly."],
                      "shortExplanation": "List comprehension returns only positive even values cleanly."
                    }
                """.trimIndent()
            )
            val registry = AiCapabilityRegistry(fakeAdapter, null, null, null, TokenUsageTracker())
            val multiAiClient = MultiAiClient(registry, keyStore, prefs)
            val engine = CodePrepEngine(multiAiClient, repo, repo, prefs)

            val generatedSet = engine.generateCodePrepSet(
                pathId = null,
                title = "Mixed Polyglot Set",
                category = CodePrepCategory.LANGUAGES,
                topicLabel = "Polyglot",
                language = "python",
                difficulty = "INTERMEDIATE",
                modeMix = CodePrepModeMix.MIXED,
                totalQuestions = 3
            ).getOrThrow()

            val vm = CodePrepPlaygroundViewModel(repo, engine)
            try {
                vm.loadSession(generatedSet.id)
                val loadedState = kotlinx.coroutines.withTimeout(10_000L) {
                    vm.uiState.first { !it.isLoading && it.totalQuestions == 3 }
                }

                // Opt-in local runtime sandbox MUST start false by default
                assertFalse(loadedState.useLocalSandbox)

                // Unrestricted jumping across questions without validation lock: Q1 -> Q3 -> Q2 -> Q1
                vm.selectQuestion(2)
                assertEquals("Query Active Users", vm.uiState.value.currentQuestion?.title)
                vm.selectQuestion(1)
                assertEquals("Fix YAML GitHub Action", vm.uiState.value.currentQuestion?.title)
                vm.selectQuestion(0)
                assertEquals("Complete Python Filter", vm.uiState.value.currentQuestion?.title)

                // Validating unchanged starter fails cleanly with explanation, allowing retry
                vm.validateCurrentQuestion()
                val afterIncomplete = kotlinx.coroutines.withTimeout(10_000L) {
                    vm.uiState.first { !it.isValidating && it.currentFeedback != null }
                }
                assertFalse(afterIncomplete.currentFeedback!!.isPassed)
                assertEquals("Incomplete Code", afterIncomplete.currentFeedback!!.verdictTitle)
                assertTrue(afterIncomplete.currentFeedback!!.shortExplanation.isNotBlank())

                // Reveal solution + load into editor + validate -> marks ASSISTED
                vm.revealSolution()
                vm.loadSolutionIntoEditor()
                vm.validateCurrentQuestion()
                val afterValid = kotlinx.coroutines.withTimeout(10_000L) {
                    vm.uiState.first {
                        !it.isValidating && it.currentQuestion?.validationStatus == CodePrepValidationStatus.ASSISTED
                    }
                }
                assertTrue(afterValid.currentFeedback!!.isPassed)

                // Toggle opt-in sandbox checkbox on cleanly
                vm.setUseLocalSandbox(true)
                assertTrue(vm.uiState.value.useLocalSandbox)

                var completedId: String? = null
                vm.finishSession { completedId = it }
                kotlinx.coroutines.withTimeout(10_000L) {
                    while (completedId == null) {
                        kotlinx.coroutines.delay(15L)
                    }
                }
                assertEquals(generatedSet.id, completedId)
                val finalPersisted = repo.getCodePrepSetWithQuestions(generatedSet.id)
                assertEquals(CodePrepSessionStatus.COMPLETED, finalPersisted?.set?.status)
                assertEquals(1, finalPersisted?.set?.passedCount)
            } finally {
                vm.stopBackgroundJobs()
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `desktop Code Prep Hub Playground and Summary render and navigate freely without question locking`() = runBlocking {
        val dbFile = File(tempFolder.root, "ui_codeprep.db")
        val repo = DesktopOpenEDRepository(dbFile.absolutePath)
        val prefs = TestPrefsStore()
        val keyStore = TestApiKeyStore()
        val fakeAdapter = FakeCodePrepAiAdapter(
            batchResponse = """{"questions":[]}""",
            validationResponse = """
                {
                  "isPassed": true,
                  "score": 100,
                  "verdictTitle": "Passed",
                  "diagnostics": ["Verified cleanly."],
                  "shortExplanation": "Matches all K8s deployment selector and SQL rules cleanly."
                }
            """.trimIndent()
        )
        val registry = AiCapabilityRegistry(fakeAdapter, null, null, null, TokenUsageTracker())
        val multiAiClient = MultiAiClient(registry, keyStore, prefs)
        val engine = CodePrepEngine(multiAiClient, repo, repo, prefs)

        val set = CodePrepSetEntity(
            id = "cp-ui-1",
            title = "DevOps IaC Sprint",
            category = CodePrepCategory.KUBERNETES,
            topicLabel = "K8s & SQL",
            language = "kubernetes",
            difficulty = "INTERMEDIATE",
            modeMix = CodePrepModeMix.MIXED,
            totalQuestions = 2,
            status = CodePrepSessionStatus.NOT_STARTED
        )
        val q1 = CodePrepQuestionEntity(
            id = "cp-ui-q1",
            setId = "cp-ui-1",
            questionIndex = 0,
            topic = "Kubernetes Deployment",
            language = "kubernetes",
            challengeMode = CodePrepChallengeMode.COMPLETE_CODE,
            title = "Complete K8s Replicas",
            promptMarkdown = "Set `replicas: 3` cleanly.",
            starterCode = "apiVersion: apps/v1\nkind: Deployment\nmetadata:\n  name: api\nspec:\n  # TODO: replicas\n  replicas: 1",
            referenceSolution = "apiVersion: apps/v1\nkind: Deployment\nmetadata:\n  name: api\nspec:\n  replicas: 3",
            shortExplanation = "Setting `replicas: 3` keeps three pod replicas active.",
            hintText = "Replace the TODO line and set replicas to 3."
        )
        val q2 = CodePrepQuestionEntity(
            id = "cp-ui-q2",
            setId = "cp-ui-1",
            questionIndex = 1,
            topic = "SQL Query",
            language = "sql",
            challengeMode = CodePrepChallengeMode.WRITE_FROM_SCRATCH,
            title = "List Pod Services",
            promptMarkdown = "Query `services` table for `ClusterIP`.",
            starterCode = "SELECT name FROM services WHERE kind = 'ClusterIP';",
            referenceSolution = "SELECT name FROM services WHERE kind = 'ClusterIP';",
            shortExplanation = "Filter by `kind` to isolate ClusterIP services cleanly.",
            validationSpecJson = Json.encodeToString(
                CodePrepValidationSpec(
                    sqlSetupSql = "CREATE TABLE services (name TEXT, kind TEXT); INSERT INTO services VALUES ('web', 'ClusterIP');",
                    expectedOutputContains = listOf("web")
                )
            )
        )
        repo.saveCodePrepSetWithQuestions(set, listOf(q1, q2))

        val vmFactory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: KClass<T>, extras: CreationExtras): T {
                return when (modelClass) {
                    CodePrepHubViewModel::class -> CodePrepHubViewModel(repo, repo, engine) as T
                    CodePrepPlaygroundViewModel::class -> CodePrepPlaygroundViewModel(repo, engine) as T
                    CodePrepResultViewModel::class -> CodePrepResultViewModel(repo) as T
                    else -> throw IllegalArgumentException("Unexpected ViewModel: ${modelClass.qualifiedName}")
                }
            }
        }

        val rootHostState = runOnSwingEdt { DesktopRootHostState() }
        var copiedFromClipboard: AnnotatedString? = null
        val testClipboard = object : ClipboardManager {
            override fun setText(annotatedString: AnnotatedString) {
                copiedFromClipboard = annotatedString
            }

            override fun getText(): AnnotatedString? = copiedFromClipboard
        }
        var navController: NavHostController? = null
        var frameClock = 0L
        lateinit var host: HeadlessComposeHost

        fun pumpUntil(maxFrames: Int = 50, predicate: (List<String>) -> Boolean) {
            repeat(maxFrames) {
                var ok = false
                runOnSwingEdt {
                    frameClock += 16_000_000L
                    host.render(frameClock)
                    ok = predicate(collectSemanticsTexts(host))
                }
                if (ok) return
                Thread.sleep(20)
            }
            val visible = runOnSwingEdt { collectSemanticsTexts(host) }
            throw AssertionError("Timed out waiting for Code Prep UI state; visible=$visible")
        }

        runOnSwingEdt {
            host = HeadlessComposeHost(1360, 860) {
                DesktopOpenEDTheme(themeMode = DesktopThemeMode.MODERN_DARK) {
                    CompositionLocalProvider(
                        LocalSaveableStateRegistry provides rootHostState.activeSaveableRegistry,
                        LocalLifecycleOwner provides rootHostState,
                        LocalViewModelStoreOwner provides rootHostState,
                        LocalClipboardManager provides testClipboard,
                        LocalDesktopLayoutController provides DesktopLayoutController(),
                        LocalOpenEdViewModelFactory provides vmFactory
                    ) {
                        val controller = rememberNavController().also { navController = it }
                        Box(modifier = Modifier.fillMaxSize()) {
                            NavHost(navController = controller, startDestination = ROUTE_CODE_PREP_HUB) {
                                composable(ROUTE_CODE_PREP_HUB) {
                                    DesktopCodePrepHubScreen(
                                        onStartOrResumeSession = { id -> controller.navigate("code_prep_session/$id") },
                                        onViewResults = { id -> controller.navigate("code_prep_result/$id") }
                                    )
                                }
                                composable(
                                    route = ROUTE_CODE_PREP_SESSION,
                                    arguments = listOf(navArgument("setId") { type = NavType.StringType })
                                ) { entry ->
                                    DesktopCodePrepPlaygroundScreen(
                                        setId = entry.arguments?.getString("setId").orEmpty(),
                                        onNavigateBack = { controller.popBackStack() },
                                        onSessionFinished = { id ->
                                            controller.navigate("code_prep_result/$id") {
                                                popUpTo(ROUTE_CODE_PREP_SESSION) { inclusive = true }
                                            }
                                        }
                                    )
                                }
                                composable(
                                    route = ROUTE_CODE_PREP_RESULT,
                                    arguments = listOf(navArgument("setId") { type = NavType.StringType })
                                ) { entry ->
                                    DesktopCodePrepResultScreen(
                                        setId = entry.arguments?.getString("setId").orEmpty(),
                                        onNavigateBack = { controller.popBackStack() },
                                        onReopenPlayground = { id ->
                                            controller.navigate("code_prep_session/$id") {
                                                popUpTo(ROUTE_CODE_PREP_RESULT) { inclusive = true }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        try {
            pumpUntil { texts -> texts.contains("Code Prep") && texts.contains("DevOps IaC Sprint") && texts.contains("Start Prep") }
            runOnSwingEdt { clickSemanticsNode(host) { it == "Start Prep" } }

            pumpUntil { texts ->
                texts.any { it.contains("Complete K8s Replicas") } &&
                    texts.contains("Validate Answer") &&
                    texts.contains("Next Question") &&
                    texts.contains("Local Runtime Sandbox (Opt-in)")
            }

            // Can jump directly to Q2 without validating Q1 first (no question locking)
            runOnSwingEdt { clickSemanticsNode(host) { it == "Next Question" } }
            pumpUntil { texts ->
                texts.any { it.contains("List Pod Services") } &&
                    texts.contains("Validate Answer")
            }

            // Validate Q2 -> SQLite sandbox + AI passes and shows Short Explanation
            runOnSwingEdt { clickSemanticsNode(host) { it == "Validate Answer" } }
            pumpUntil { texts ->
                texts.contains("Passed") && texts.any { it.contains("SHORT EXPLANATION", ignoreCase = true) }
            }

            // Jump back to Q1 via Navigator palette, reveal solution, load into editor, validate, then finish
            runOnSwingEdt { clickSemanticsNode(host) { it == "1" } }
            pumpUntil { texts ->
                texts.any { it.contains("Complete K8s Replicas") } &&
                    texts.contains("Reveal Solution")
            }
            runOnSwingEdt { clickSemanticsNode(host) { it == "Reveal Solution" } }
            pumpUntil { texts -> texts.contains("Load into Editor") }
            runOnSwingEdt {
                val solutionNode = host.semanticsOwners
                    .flatMap { it.getAllSemanticsNodes(mergingEnabled = false) }
                    .first { node ->
                        node.config.getOrNull(SemanticsProperties.Text)
                            .orEmpty()
                            .any { it.text.contains("replicas: 3") }
                    }
                val bounds = solutionNode.boundsInRoot
                host.dragAndCopy(
                    start = Offset(bounds.left + 4f, bounds.top + 6f),
                    end = Offset(bounds.right - 4f, bounds.bottom - 6f)
                )
                frameClock += 16_000_000L
                host.render(frameClock)
            }
            val selectedSolutionText = copiedFromClipboard?.text.orEmpty()
            assertTrue(
                "Expected Reference Solution text to be selectable & copyable, got='$selectedSolutionText'",
                selectedSolutionText.contains("replicas: 3")
            )
            assertFalse(
                "Selected code should not include line-number gutter digits at start, got='$selectedSolutionText'",
                selectedSolutionText.trimStart().startsWith("1\n")
            )
            runOnSwingEdt { clickSemanticsNode(host) { it == "Load into Editor" } }
            pumpUntil { texts -> texts.contains("Validate Answer") }
            runOnSwingEdt { clickSemanticsNode(host) { it == "Validate Answer" } }
            pumpUntil { texts -> texts.contains("Passed") && texts.contains("Finish Session") }

            runOnSwingEdt { clickSemanticsNode(host) { it == "Finish Session" } }
            pumpUntil { texts ->
                texts.contains("Code Prep Summary") &&
                    texts.contains("Practice Again") &&
                    texts.contains("100%")
            }
            assertEquals("code_prep_result/{setId}", runOnSwingEdt { navController!!.currentBackStackEntry?.destination?.route })
        } finally {
            runOnSwingEdt {
                host.close()
                rootHostState.dispose()
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `refined Code Prep hub filters search cleanly and empty state quick-start opens progressive modal`() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val dbFile = File(tempFolder.root, "hub_refined_codeprep.db")
        val repo = DesktopOpenEDRepository(dbFile.absolutePath)
        val prefs = TestPrefsStore()
        val keyStore = TestApiKeyStore()
        val fakeAdapter = FakeCodePrepAiAdapter(batchResponse = """{"questions":[]}""", validationResponse = """{"isPassed":true}""")
        val registry = AiCapabilityRegistry(fakeAdapter, null, null, null, TokenUsageTracker())
        val multiAiClient = MultiAiClient(registry, keyStore, prefs)
        val engine = CodePrepEngine(multiAiClient, repo, repo, prefs)
        val hubVm = CodePrepHubViewModel(repo, repo, engine)

        val rootHostState = runOnSwingEdt { DesktopRootHostState() }
        var frameClock = 0L
        lateinit var host: HeadlessComposeHost

        fun pumpUntil(maxFrames: Int = 50, predicate: (List<String>) -> Boolean) {
            repeat(maxFrames) {
                var ok = false
                runOnSwingEdt {
                    frameClock += 16_000_000L
                    host.render(frameClock)
                    ok = predicate(collectSemanticsTexts(host))
                }
                if (ok) return
                Thread.sleep(20)
            }
            val visible = runOnSwingEdt { collectSemanticsTexts(host) }
            throw AssertionError("Timed out waiting for refined Hub UI state; visible=$visible")
        }

        val vmFactory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: KClass<T>, extras: CreationExtras): T {
                return when (modelClass) {
                    CodePrepHubViewModel::class -> hubVm as T
                    else -> throw IllegalArgumentException("Unexpected ViewModel: ${modelClass.qualifiedName}")
                }
            }
        }

        runOnSwingEdt {
            host = HeadlessComposeHost(1360, 860) {
                DesktopOpenEDTheme(themeMode = DesktopThemeMode.MODERN_DARK) {
                    CompositionLocalProvider(
                        LocalSaveableStateRegistry provides rootHostState.activeSaveableRegistry,
                        LocalLifecycleOwner provides rootHostState,
                        LocalViewModelStoreOwner provides rootHostState,
                        LocalDesktopLayoutController provides DesktopLayoutController(),
                        LocalOpenEdViewModelFactory provides vmFactory
                    ) {
                        DesktopCodePrepHubScreen(
                            onStartOrResumeSession = {},
                            onViewResults = {}
                        )
                    }
                }
            }
        }

        try {
            // Empty state renders minimal quick-start studio without noisy filter strips
            pumpUntil { texts ->
                texts.contains("Practice code & configs") &&
                    texts.contains("GitHub Actions") &&
                    !texts.contains("Local CLI: none detected")
            }

            // Clicking a quick-start pill pre-fills the progressive modal with advanced drawer collapsed initially
            runOnSwingEdt { clickSemanticsNode(host) { it == "GitHub Actions" } }
            pumpUntil { texts ->
                texts.contains("New Code Prep") &&
                    texts.contains("Customize title, syntax, course & focus") &&
                    !texts.contains("Session Title (Optional)")
            }

            // Question count - and + stepper adjusts arbitrary counts cleanly (even on rapid clicks)
            runOnSwingEdt { clickSemanticsNode(host) { it == "Increase questions" } }
            pumpUntil { texts -> texts.any { it.contains("7 Qs") } }
            runOnSwingEdt { clickSemanticsNode(host) { it == "Decrease questions" } }
            pumpUntil { texts -> texts.any { it.contains("6 Qs") } }
            runOnSwingEdt {
                clickSemanticsNode(host) { it == "15" }
                clickSemanticsNode(host) { it == "Increase questions" }
            }
            pumpUntil { texts -> texts.any { it.contains("16 Qs") } }

            // Expanding advanced drawer reveals optional fields
            runOnSwingEdt { clickSemanticsNode(host) { it == "Customize title, syntax, course & focus" } }
            pumpUntil { texts -> texts.contains("Session Title (Optional)") }

            runOnSwingEdt { clickSemanticsNode(host) { it == "Cancel" } }
            pumpUntil { texts -> !texts.contains("New Code Prep") || texts.contains("Practice code & configs") }

            // Verify search + category filtering in Hub ViewModel
            repo.saveCodePrepSetWithQuestions(
                CodePrepSetEntity(
                    id = "cp-hub-py",
                    title = "Python Async Drills",
                    category = CodePrepCategory.LANGUAGES,
                    topicLabel = "Python",
                    language = "python"
                ),
                emptyList()
            )
            repo.saveCodePrepSetWithQuestions(
                CodePrepSetEntity(
                    id = "cp-hub-tf",
                    title = "Terraform VPC Lab",
                    category = CodePrepCategory.TERRAFORM_IAC,
                    topicLabel = "Terraform AWS",
                    language = "terraform"
                ),
                emptyList()
            )

            val populated = kotlinx.coroutines.withTimeout(10_000L) {
                hubVm.uiState.first { it.allSets.size == 2 }
            }
            assertEquals(2, populated.filteredSets.size)

            hubVm.updateSearchQuery("terraform")
            assertEquals(listOf("cp-hub-tf"), hubVm.uiState.value.filteredSets.map { it.id })

            hubVm.updateSearchQuery("")
            hubVm.selectCategory(CodePrepCategory.LANGUAGES)
            assertEquals(listOf("cp-hub-py"), hubVm.uiState.value.filteredSets.map { it.id })
        } finally {
            runOnSwingEdt {
                host.close()
                rootHostState.dispose()
            }
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `code prep playground and result screens provide working text size increase and reset controls`() = runBlocking {
        val dbFile = File(tempFolder.root, "codeprep_font_scale.db")
        val repo = DesktopOpenEDRepository(dbFile.absolutePath)
        val prefs = TestPrefsStore()
        val keyStore = TestApiKeyStore()
        val fakeAdapter = FakeCodePrepAiAdapter(
            batchResponse = """{"questions":[]}""",
            validationResponse = """{"isPassed":true,"score":100,"verdictTitle":"Passed"}"""
        )
        val registry = AiCapabilityRegistry(fakeAdapter, null, null, null, TokenUsageTracker())
        val multiAiClient = MultiAiClient(registry, keyStore, prefs)
        val engine = CodePrepEngine(multiAiClient, repo, repo, prefs)

        val set = CodePrepSetEntity(
            id = "cp-zoom-set",
            title = "Python Zoom Drill",
            category = CodePrepCategory.LANGUAGES,
            topicLabel = "Python",
            language = "python",
            totalQuestions = 1,
            status = CodePrepSessionStatus.NOT_STARTED
        )
        val q = CodePrepQuestionEntity(
            id = "cp-zoom-q1",
            setId = "cp-zoom-set",
            questionIndex = 0,
            topic = "Functions",
            language = "python",
            challengeMode = CodePrepChallengeMode.WRITE_FROM_SCRATCH,
            title = "Sum Even Numbers",
            promptMarkdown = "Return the sum of even integers.",
            starterCode = "def sum_even(nums):\n    return 0\n",
            referenceSolution = "def sum_even(nums):\n    return sum(n for n in nums if n % 2 == 0)\n",
            shortExplanation = "Filter even numbers and sum them."
        )
        repo.saveCodePrepSetWithQuestions(set, listOf(q))

        val vmFactory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: KClass<T>, extras: CreationExtras): T {
                return when (modelClass) {
                    CodePrepPlaygroundViewModel::class -> CodePrepPlaygroundViewModel(repo, engine) as T
                    CodePrepResultViewModel::class -> CodePrepResultViewModel(repo) as T
                    else -> throw IllegalArgumentException("Unexpected ViewModel: ${modelClass.qualifiedName}")
                }
            }
        }

        val rootHostState = runOnSwingEdt { DesktopRootHostState() }
        val scaleState = mutableStateOf(1.0f)
        var frameClock = 0L
        lateinit var host: HeadlessComposeHost

        fun pumpUntil(maxFrames: Int = 50, predicate: (List<String>) -> Boolean) {
            repeat(maxFrames) {
                var ok = false
                runOnSwingEdt {
                    frameClock += 16_000_000L
                    host.render(frameClock)
                    ok = predicate(collectSemanticsTexts(host))
                }
                if (ok) return
                Thread.sleep(20)
            }
            val visible = runOnSwingEdt { collectSemanticsTexts(host) }
            throw AssertionError("Timed out waiting for Code Prep text size UI; visible=$visible")
        }

        runOnSwingEdt {
            host = HeadlessComposeHost(1360, 860) {
                val scale by scaleState
                val layoutController = DesktopLayoutController(
                    codePrepFontScale = scale,
                    onSetCodePrepFontScale = { scaleState.value = it }
                )
                DesktopOpenEDTheme(themeMode = DesktopThemeMode.MODERN_DARK) {
                    CompositionLocalProvider(
                        LocalSaveableStateRegistry provides rootHostState.activeSaveableRegistry,
                        LocalLifecycleOwner provides rootHostState,
                        LocalViewModelStoreOwner provides rootHostState,
                        LocalDesktopLayoutController provides layoutController,
                        LocalOpenEdViewModelFactory provides vmFactory
                    ) {
                        val controller = rememberNavController()
                        NavHost(navController = controller, startDestination = ROUTE_CODE_PREP_SESSION) {
                            composable(
                                route = ROUTE_CODE_PREP_SESSION,
                                arguments = listOf(navArgument("setId") { defaultValue = "cp-zoom-set" })
                            ) {
                                DesktopCodePrepPlaygroundScreen(
                                    setId = "cp-zoom-set",
                                    onNavigateBack = {},
                                    onSessionFinished = { id ->
                                        controller.navigate("code_prep_result/$id")
                                    }
                                )
                            }
                            composable(
                                route = ROUTE_CODE_PREP_RESULT,
                                arguments = listOf(navArgument("setId") { type = NavType.StringType })
                            ) { entry ->
                                DesktopCodePrepResultScreen(
                                    setId = entry.arguments?.getString("setId").orEmpty(),
                                    onNavigateBack = {},
                                    onReopenPlayground = {}
                                )
                            }
                        }
                    }
                }
            }
        }

        try {
            pumpUntil { texts -> texts.contains("Aa 100%") && texts.any { it.contains("Sum Even Numbers") } }
            runOnSwingEdt { clickSemanticsNode(host) { it == "Aa 100%" } }
            pumpUntil { texts -> texts.contains("Code Prep Text Size") && texts.contains("A+") && texts.contains("200%") }

            runOnSwingEdt { clickSemanticsNode(host) { it == "A+" } }
            pumpUntil { texts -> texts.contains("Aa 115%") }
            assertEquals(1.15f, scaleState.value, 0.001f)

            runOnSwingEdt { clickSemanticsNode(host) { it == "200%" } }
            pumpUntil { texts -> texts.contains("Aa 200%") }
            assertEquals(2.00f, scaleState.value, 0.001f)

            runOnSwingEdt { clickSemanticsNode(host) { it == "Finish Session" } }
            pumpUntil { texts -> texts.contains("Code Prep Summary") && texts.contains("Aa 200%") }

            runOnSwingEdt { clickSemanticsNode(host) { it == "Aa 200%" } }
            pumpUntil { texts -> texts.contains("Code Prep Text Size") && texts.contains("Reset") }
            runOnSwingEdt { clickSemanticsNode(host) { it == "Reset" } }
            pumpUntil { texts -> texts.contains("Aa 100%") }
            assertEquals(1.0f, scaleState.value, 0.001f)
        } finally {
            runOnSwingEdt {
                host.close()
                rootHostState.dispose()
            }
        }
    }

    @Test
    fun `shared mobile Code Prep tabbed playground renders Problem Editor with symbol bar Feedback and Summary`() = runBlocking {
        val dbFile = File(tempFolder.root, "mobile_ui_codeprep.db")
        val repo = DesktopOpenEDRepository(dbFile.absolutePath)
        val prefs = TestPrefsStore()
        val keyStore = TestApiKeyStore()
        val fakeAdapter = FakeCodePrepAiAdapter(
            batchResponse = """{"questions":[]}""",
            validationResponse = """
                {
                  "isPassed": true,
                  "score": 100,
                  "verdictTitle": "Passed",
                  "diagnostics": ["Verified cleanly."],
                  "shortExplanation": "SQL WHERE clause filters ClusterIP services accurately."
                }
            """.trimIndent()
        )
        val registry = AiCapabilityRegistry(fakeAdapter, null, null, null, TokenUsageTracker())
        val multiAiClient = MultiAiClient(registry, keyStore, prefs)
        val engine = CodePrepEngine(multiAiClient, repo, repo, prefs)

        val set = CodePrepSetEntity(
            id = "cp-mob-1",
            title = "Mobile SQL Sprint",
            category = CodePrepCategory.SQL_DATA,
            topicLabel = "SQL",
            language = "sql",
            difficulty = "BEGINNER",
            modeMix = CodePrepModeMix.WRITE_ONLY,
            totalQuestions = 1,
            status = CodePrepSessionStatus.NOT_STARTED
        )
        val q1 = CodePrepQuestionEntity(
            id = "cp-mob-q1",
            setId = "cp-mob-1",
            questionIndex = 0,
            topic = "SQL Query",
            language = "sql",
            challengeMode = CodePrepChallengeMode.WRITE_FROM_SCRATCH,
            title = "Query ClusterIP Services",
            promptMarkdown = "Select `name` from `services` where `kind = 'ClusterIP'`.",
            starterCode = "SELECT name FROM services WHERE kind = 'ClusterIP';",
            referenceSolution = "SELECT name FROM services WHERE kind = 'ClusterIP';",
            shortExplanation = "Filter by kind.",
            validationSpecJson = Json.encodeToString(
                CodePrepValidationSpec(
                    sqlSetupSql = "CREATE TABLE services (name TEXT, kind TEXT); INSERT INTO services VALUES ('web', 'ClusterIP');",
                    expectedOutputContains = listOf("web")
                )
            )
        )
        repo.saveCodePrepSetWithQuestions(set, listOf(q1))

        val vmFactory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: KClass<T>, extras: CreationExtras): T {
                return when (modelClass) {
                    CodePrepHubViewModel::class -> CodePrepHubViewModel(repo, repo, engine) as T
                    CodePrepPlaygroundViewModel::class -> CodePrepPlaygroundViewModel(repo, engine) as T
                    CodePrepResultViewModel::class -> CodePrepResultViewModel(repo) as T
                    else -> throw IllegalArgumentException("Unexpected ViewModel: ${modelClass.qualifiedName}")
                }
            }
        }

        val rootHostState = runOnSwingEdt { DesktopRootHostState() }
        var navController: NavHostController? = null
        var frameClock = 0L
        lateinit var host: HeadlessComposeHost

        fun pumpUntil(maxFrames: Int = 50, predicate: (List<String>) -> Boolean) {
            repeat(maxFrames) {
                var ok = false
                runOnSwingEdt {
                    frameClock += 16_000_000L
                    host.render(frameClock)
                    ok = predicate(collectSemanticsTexts(host))
                }
                if (ok) return
                Thread.sleep(20)
            }
            val visible = runOnSwingEdt { collectSemanticsTexts(host) }
            throw AssertionError("Timed out waiting for Mobile Code Prep UI state; visible=$visible")
        }

        runOnSwingEdt {
            host = HeadlessComposeHost(412, 892) {
                DesktopOpenEDTheme(themeMode = DesktopThemeMode.MODERN_DARK) {
                    CompositionLocalProvider(
                        LocalSaveableStateRegistry provides rootHostState.activeSaveableRegistry,
                        LocalLifecycleOwner provides rootHostState,
                        LocalViewModelStoreOwner provides rootHostState,
                        LocalDesktopLayoutController provides DesktopLayoutController(),
                        LocalOpenEdViewModelFactory provides vmFactory
                    ) {
                        val controller = rememberNavController().also { navController = it }
                        Box(modifier = Modifier.fillMaxSize()) {
                            NavHost(navController = controller, startDestination = ROUTE_CODE_PREP_HUB) {
                                composable(ROUTE_CODE_PREP_HUB) {
                                    CodePrepHubScreen(
                                        isTab = true,
                                        onStartOrResumeSession = { id -> controller.navigate("code_prep_session/$id") },
                                        onViewResults = { id -> controller.navigate("code_prep_result/$id") }
                                    )
                                }
                                composable(
                                    route = ROUTE_CODE_PREP_SESSION,
                                    arguments = listOf(navArgument("setId") { type = NavType.StringType })
                                ) { entry ->
                                    CodePrepPlaygroundScreen(
                                        setId = entry.arguments?.getString("setId").orEmpty(),
                                        onNavigateBack = { controller.popBackStack() },
                                        onSessionFinished = { id ->
                                            controller.navigate("code_prep_result/$id") {
                                                popUpTo(ROUTE_CODE_PREP_SESSION) { inclusive = true }
                                            }
                                        }
                                    )
                                }
                                composable(
                                    route = ROUTE_CODE_PREP_RESULT,
                                    arguments = listOf(navArgument("setId") { type = NavType.StringType })
                                ) { entry ->
                                    CodePrepResultScreen(
                                        setId = entry.arguments?.getString("setId").orEmpty(),
                                        onNavigateBack = { controller.popBackStack() },
                                        onReopenPlayground = { id ->
                                            controller.navigate("code_prep_session/$id") {
                                                popUpTo(ROUTE_CODE_PREP_RESULT) { inclusive = true }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        try {
            pumpUntil { texts -> texts.contains("Mobile SQL Sprint") && texts.contains("Start Prep") }
            runOnSwingEdt { clickSemanticsNode(host) { it == "Start Prep" } }

            // Starts on Problem tab
            pumpUntil { texts ->
                texts.any { it.contains("Query ClusterIP Services") } &&
                    texts.contains("Problem") &&
                    texts.contains("Editor") &&
                    texts.contains("Feedback") &&
                    texts.contains("Open Code Editor")
            }

            // Switch to Editor tab -> quick symbol keys bar & SQLite badge appear
            runOnSwingEdt { clickSemanticsNode(host) { it == "Editor" } }
            pumpUntil { texts ->
                texts.contains("SQLite Sandbox") &&
                    texts.contains("{") &&
                    texts.contains("}") &&
                    texts.contains("_") &&
                    texts.contains("Validate")
            }

            // Validate -> auto-switches to Feedback tab showing Passed + Short Explanation
            runOnSwingEdt { clickSemanticsNode(host) { it == "Validate" } }
            pumpUntil { texts ->
                texts.contains("Passed") && texts.any { it.contains("SHORT EXPLANATION", ignoreCase = true) }
            }

            // Finish -> navigates to CodePrepResultScreen summary
            runOnSwingEdt { clickSemanticsNode(host) { it == "Finish" } }
            pumpUntil { texts ->
                texts.contains("Code Prep Summary") &&
                    texts.contains("Practice Again") &&
                    texts.contains("100%")
            }
            assertEquals("code_prep_result/{setId}", runOnSwingEdt { navController!!.currentBackStackEntry?.destination?.route })
        } finally {
            runOnSwingEdt {
                host.close()
                rootHostState.dispose()
            }
        }
    }

    @OptIn(InternalComposeUiApi::class)
    private class HeadlessComposeHost(
        width: Int = 1360,
        height: Int = 860,
        content: @androidx.compose.runtime.Composable () -> Unit
    ) {
        private val surface = org.jetbrains.skia.Surface.makeRasterN32Premul(width, height)
        private val composeCanvas = surface.canvas.asComposeCanvas()
        val semanticsOwners = mutableListOf<SemanticsOwner>()

        private val hostPlatformContext = object : PlatformContext by PlatformContext.Empty {
            override val semanticsOwnerListener = object : PlatformContext.SemanticsOwnerListener {
                override fun onSemanticsOwnerAppended(semanticsOwner: SemanticsOwner) {
                    semanticsOwners.add(semanticsOwner)
                }

                override fun onSemanticsOwnerRemoved(semanticsOwner: SemanticsOwner) {
                    semanticsOwners.remove(semanticsOwner)
                }

                override fun onSemanticsChange(semanticsOwner: SemanticsOwner) {}
                override fun onLayoutChange(semanticsOwner: SemanticsOwner, semanticsNodeId: Int) {}
            }
        }

        private val scene = CanvasLayersComposeScene(
            density = Density(1f),
            size = IntSize(width, height),
            coroutineContext = Dispatchers.Main,
            composeSceneContext = object : ComposeSceneContext {
                override val platformContext: PlatformContext = hostPlatformContext
            }
        ).apply {
            setContent(content)
        }

        fun dragAndCopy(start: Offset, end: Offset) {
            scene.sendPointerEvent(
                eventType = PointerEventType.Press,
                position = start,
                buttons = PointerButtons(isPrimaryPressed = true),
                button = PointerButton.Primary
            )
            scene.sendPointerEvent(
                eventType = PointerEventType.Move,
                position = end,
                buttons = PointerButtons(isPrimaryPressed = true)
            )
            scene.sendPointerEvent(
                eventType = PointerEventType.Release,
                position = end,
                buttons = PointerButtons(isPrimaryPressed = false),
                button = PointerButton.Primary
            )
            scene.sendKeyEvent(KeyEvent(key = Key.C, type = KeyEventType.KeyDown, isCtrlPressed = true))
        }

        fun render(nanoTime: Long) {
            scene.render(composeCanvas, nanoTime)
        }

        fun close() {
            scene.close()
            surface.close()
        }
    }

    private fun <T> runOnSwingEdt(block: () -> T): T {
        if (SwingUtilities.isEventDispatchThread()) return block()
        var result: T? = null
        var error: Throwable? = null
        SwingUtilities.invokeAndWait {
            try {
                result = block()
            } catch (t: Throwable) {
                error = t
            }
        }
        error?.let { throw it }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    private fun collectSemanticsTexts(scene: HeadlessComposeHost): List<String> {
        return scene.semanticsOwners.flatMap { owner ->
            owner.getAllSemanticsNodes(mergingEnabled = false).flatMap { node ->
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
            }
        }
    }

    private fun clickSemanticsNode(scene: HeadlessComposeHost, predicate: (String) -> Boolean) {
        val target = findClickableSemanticsNodes(scene, predicate).firstOrNull()
            ?: error("Could not find clickable node matching predicate; visible=${collectSemanticsTexts(scene)}")
        target.config.getOrNull(SemanticsActions.OnClick)?.action?.invoke()
    }

    private fun findClickableSemanticsNodes(
        scene: HeadlessComposeHost,
        predicate: (String) -> Boolean
    ): List<SemanticsNode> {
        return scene.semanticsOwners.flatMap { owner ->
            owner.getAllSemanticsNodes(mergingEnabled = true).filter { node ->
                node.config.getOrNull(SemanticsActions.OnClick) != null &&
                    (
                        node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { predicate(it.text) } ||
                            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { predicate(it) }
                        )
            }
        }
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
