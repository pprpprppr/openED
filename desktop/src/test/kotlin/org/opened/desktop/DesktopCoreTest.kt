package org.opened.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.platform.PlatformContext
import androidx.compose.ui.scene.CanvasLayersComposeScene
import androidx.compose.ui.scene.ComposeSceneContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.WindowPlacement
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.formdev.flatlaf.util.SystemFileChooser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.opened.app.core.ai.AiLearningEngine
import org.opened.app.core.ai.AiProvider
import org.opened.app.core.ai.MultiAiClient
import org.opened.app.core.ai.provider.AiCapabilityRegistry
import org.opened.app.core.ai.provider.TokenUsageTracker
import org.opened.app.core.database.entity.ChapterEntity
import org.opened.app.core.database.entity.ExamCategory
import org.opened.app.core.database.entity.MockTestAttemptEntity
import org.opened.app.core.database.entity.MockTestEntity
import org.opened.app.core.database.entity.MockTestQuestionEntity
import org.opened.app.core.database.entity.MockTestStatus
import org.opened.app.core.database.entity.ModuleEntity
import org.opened.app.core.database.entity.QuestionType
import org.opened.app.core.database.entity.StudyPathEntity
import org.opened.app.core.database.entity.SyncTombstoneEntity
import org.opened.app.core.database.model.ChapterStatus
import org.opened.app.core.datastore.UserPreferences
import org.opened.app.core.drive.BackupBundle
import org.opened.app.core.drive.SyncConflictResolution
import org.opened.app.core.platform.ApiKeyStore
import org.opened.app.core.platform.UserPreferencesStore
import org.opened.app.ui.mocktest.MockTestListViewModel
import org.opened.app.ui.mocktest.MockTestResultViewModel
import org.opened.app.ui.mocktest.TakeMockTestViewModel
import org.opened.app.ui.navigation.Screen
import org.opened.app.ui.platform.LocalOpenEdViewModelFactory
import org.opened.app.ui.theme.AppThemePreset
import org.opened.app.ui.theme.ExamWidthPreset
import org.opened.app.ui.theme.ReaderWidthPreset
import org.opened.app.ui.wizard.DiagnosticWizardViewModel
import org.opened.app.ui.workspace.CourseWorkspaceViewModel
import org.opened.desktop.ui.DESKTOP_EXTENDED_TEXT_SCALE_OPTIONS
import org.opened.desktop.ui.DESKTOP_TEXT_SCALE_OPTIONS
import org.opened.desktop.ui.DesktopFullscreenMode
import org.opened.desktop.ui.DesktopLayoutController
import org.opened.desktop.ui.DesktopWindowFullscreenCoordinator
import org.opened.desktop.ui.LocalDesktopLayoutController
import org.opened.desktop.ui.formatTextScalePercent
import org.opened.desktop.ui.screens.DesktopMockTestListScreen
import org.opened.desktop.ui.screens.DesktopMockTestResultScreen
import org.opened.desktop.ui.screens.DesktopTakeMockTestScreen
import org.opened.desktop.ui.stepDesktopFontScale
import org.opened.desktop.ui.theme.DesktopOpenEDTheme
import org.opened.desktop.ui.theme.toAppThemePreset
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.sql.DriverManager
import java.util.concurrent.CompletableFuture
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.swing.SwingUtilities
import kotlin.reflect.KClass

class DesktopCoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `sqlite repository persists study paths modules chapters and mock tests`() = runTest {
        val dbFile = File(tempFolder.root, "test_opened.db")
        val repo = DesktopOpenEDRepository(dbFile.absolutePath)

        val path = StudyPathEntity(
            id = "path-1",
            title = "Quantum Mechanics",
            topic = "Physics",
            userLevel = "INTERMEDIATE",
            learningGoalsJson = "[\"Understand wavefunctions\"]",
            customPrompt = "Use Dirac bra-ket notation."
        )
        val module = ModuleEntity(
            id = "mod-1",
            pathId = "path-1",
            title = "Wave Equations",
            orderIndex = 0,
            summary = "Schrodinger equation"
        )
        val chapter = ChapterEntity(
            id = "chap-1",
            moduleId = "mod-1",
            pathId = "path-1",
            title = "Time-Independent Equation",
            orderIndex = 0
        )

        repo.saveStudyPathWithModules(path, listOf(module to listOf(chapter)))
        repo.updateChapterContent("chap-1", "# Time-Independent Equation\n\n\$\$\\hat{H}\\psi = E\\psi\$\$", ChapterStatus.COMPLETED)

        val loaded = repo.getStudyPathWithModules("path-1")
        assertNotNull(loaded)
        assertEquals("Quantum Mechanics", loaded!!.studyPath.title)
        assertEquals("Use Dirac bra-ket notation.", loaded.studyPath.customPrompt)
        assertEquals(1, loaded.modules.size)
        assertEquals(ChapterStatus.COMPLETED, loaded.allChapters.first().status)
        assertEquals(1.0f, loaded.studyPath.progress, 0.01f)

        val test = MockTestEntity(
            id = "test-1",
            pathId = "path-1",
            title = "Quantum Midterm",
            examCategory = ExamCategory.UNIVERSITY,
            targetExamName = "PHYS 301",
            totalQuestions = 1,
            timeLimitMinutes = 15
        )
        val q = MockTestQuestionEntity(
            id = "q-1",
            testId = "test-1",
            questionIndex = 0,
            topic = "Operators",
            questionText = "Which operators are Hermitian?",
            optionsJson = MockTestQuestionEntity.createOptionsJson(listOf("Hamiltonian", "Momentum", "Non-Hermitian A", "Position")),
            correctOptionIndex = 0,
            explanation = "Observables correspond to Hermitian operators.",
            questionType = QuestionType.MULTI_SELECT,
            correctAnswers = listOf("Hamiltonian", "Momentum", "Position")
        )
        repo.saveMockTestWithQuestions(test, listOf(q))
        repo.answerMockTestQuestion("q-1", 0, listOf("Hamiltonian", "Momentum", "Position"))

        val withQ = repo.getMockTestWithQuestions("test-1")
        assertNotNull(withQ)
        assertTrue(withQ!!.questions.first().isCorrect)

        // Incremental header update & append must preserve existing questions under FK CASCADE
        repo.upsertMockTestHeader(test.copy(status = MockTestStatus.PARTIAL))
        repo.appendMockTestQuestions(
            listOf(
                MockTestQuestionEntity(
                    id = "q-inc-2",
                    testId = "test-1",
                    questionIndex = 1,
                    topic = "Operators",
                    questionText = "Second?",
                    optionsJson = """["A","B","C","D"]""",
                    correctOptionIndex = 0,
                    explanation = "Exp."
                )
            )
        )
        assertEquals(2, repo.getQuestionsForTest("test-1").size)
        // Reset back to 1 question so subsequent export assertions stay exact
        repo.deleteQuestionsForTest("test-1")
        repo.appendMockTestQuestions(listOf(q))
        repo.answerMockTestQuestion("q-1", 0, listOf("Hamiltonian", "Momentum", "Position"))

        val bundle = repo.exportDatabase()
        assertEquals(1, bundle.studyPaths.size)
        assertEquals(1, bundle.mockTests.size)

        val dbFile2 = File(tempFolder.root, "test_opened_restored.db")
        val repo2 = DesktopOpenEDRepository(dbFile2.absolutePath)
        repo2.importDatabase(bundle, overwrite = true)

        val restoredPaths = repo2.getAllStudyPathsFlow().first()
        assertEquals(1, restoredPaths.size)
        assertEquals("Quantum Mechanics", restoredPaths.first().studyPath.title)
        assertFalse(restoredPaths.first().allChapters.first().markdownContent.isBlank())

        // Verify mock test customPrompt and mock_test_prompts round-trip + ON DELETE CASCADE
        val promptTest = test.copy(id = "test-prompt", customPrompt = "Focus on eigenvalue proofs")
        repo.upsertMockTestHeader(promptTest)
        val p1 = org.opened.app.core.database.entity.MockTestPromptEntity(
            id = "test-prompt:b1",
            testId = "test-prompt",
            batchNumber = 1,
            totalBatches = 2,
            systemInstruction = "Be rigorous",
            promptText = "Batch 1 prompt body"
        )
        val p2 = org.opened.app.core.database.entity.MockTestPromptEntity(
            id = "test-prompt:b2",
            testId = "test-prompt",
            batchNumber = 2,
            totalBatches = 2,
            systemInstruction = "Be rigorous",
            promptText = "Batch 2 prompt body"
        )
        repo.saveMockTestPrompt(p1)
        repo.saveMockTestPrompt(p2)
        // Updating same batch slot replaces instead of duplicating
        repo.saveMockTestPrompt(p1.copy(promptText = "Batch 1 updated prompt"))

        val storedPrompts = repo.getPromptsForTest("test-prompt")
        assertEquals(2, storedPrompts.size)
        assertEquals("Batch 1 updated prompt", storedPrompts[0].promptText)
        assertEquals("Batch 2 prompt body", storedPrompts[1].promptText)

        val promptBundle = repo.exportDatabase()
        assertEquals(2, promptBundle.mockTestPrompts.size)
        repo2.importDatabase(promptBundle, overwrite = false)
        assertEquals("Focus on eigenvalue proofs", repo2.getMockTestById("test-prompt")?.customPrompt)
        assertEquals(2, repo2.getPromptsForTest("test-prompt").size)

        // Merging an older stale PARTIAL backup row must not downgrade finalized local test or wipe customPrompt
        repo2.upsertMockTestHeader(promptTest.copy(status = MockTestStatus.COMPLETED, completedAt = 5000L))
        val staleBundle = promptBundle.copy(
            mockTests = listOf(promptTest.copy(status = MockTestStatus.PARTIAL, customPrompt = ""))
        )
        repo2.importDatabase(staleBundle, overwrite = false)
        val mergedTest = repo2.getMockTestById("test-prompt")
        assertEquals(MockTestStatus.COMPLETED, mergedTest?.status)
        assertEquals("Focus on eigenvalue proofs", mergedTest?.customPrompt)

        repo.deleteMockTest("test-prompt")
        assertTrue(repo.getPromptsForTest("test-prompt").isEmpty())
    }

    @Test
    fun `desktop theme mode parses dark white existing and defaults safely`() {
        assertEquals(DesktopThemeMode.MODERN_DARK, DesktopThemeMode.fromId("dark"))
        assertEquals(DesktopThemeMode.MODERN_WHITE, DesktopThemeMode.fromId("WHITE"))
        assertEquals(DesktopThemeMode.ZEN_DARK, DesktopThemeMode.fromId("zen_dark"))
        assertEquals(DesktopThemeMode.NORDIC_DARK, DesktopThemeMode.fromId("nordic_dark"))
        assertEquals(DesktopThemeMode.LINEN_LIGHT, DesktopThemeMode.fromId("linen_light"))
        assertEquals(DesktopThemeMode.SEPIA_LIGHT, DesktopThemeMode.fromId("sepia_light"))
        assertEquals(DesktopThemeMode.EXISTING, DesktopThemeMode.fromId("existing"))
        assertEquals(DesktopThemeMode.MODERN_DARK, DesktopThemeMode.fromId(null))
        assertEquals(DesktopThemeMode.MODERN_DARK, DesktopThemeMode.fromId("unknown"))

        assertTrue(DesktopThemeMode.ZEN_DARK.isBorderless)
        assertTrue(DesktopThemeMode.ZEN_DARK.isDark)
        assertTrue(DesktopThemeMode.LINEN_LIGHT.isBorderless)
        assertFalse(DesktopThemeMode.LINEN_LIGHT.isDark)
        assertFalse(DesktopThemeMode.MODERN_DARK.isBorderless)

        assertEquals(AppThemePreset.ZEN_DARK, DesktopThemeMode.ZEN_DARK.toAppThemePreset())
        assertEquals(AppThemePreset.NORDIC_DARK, DesktopThemeMode.NORDIC_DARK.toAppThemePreset())
        assertEquals(AppThemePreset.LINEN_LIGHT, DesktopThemeMode.LINEN_LIGHT.toAppThemePreset())
        assertEquals(AppThemePreset.SEPIA_LIGHT, DesktopThemeMode.SEPIA_LIGHT.toAppThemePreset())
        assertEquals(AppThemePreset.CLASSIC, DesktopThemeMode.EXISTING.toAppThemePreset())
    }

    @Test
    fun `fullscreen coordinator preserves prior placement, exits on exam leave, and exits fullscreen before minimize`() {
        val coordinator = DesktopWindowFullscreenCoordinator(mode = DesktopFullscreenMode.NATIVE_EXCLUSIVE)

        // Manual fullscreen while maximized must return to Maximized on exit or route leave
        var placement = coordinator.toggleFullscreen(WindowPlacement.Maximized)
        assertEquals(WindowPlacement.Fullscreen, placement)
        assertTrue(coordinator.isFullscreen)
        assertFalse(coordinator.usesBorderlessWindow)
        placement = coordinator.setFullscreen(enabled = false, currentPlacement = placement)
        assertEquals(WindowPlacement.Maximized, placement)
        assertFalse(coordinator.isFullscreen)

        // Manual fullscreen during exam exits automatically when leaving the exam route
        placement = coordinator.onExamRouteStateChanged(
            isTakingExam = true,
            examDefaultFullscreen = false,
            currentPlacement = WindowPlacement.Floating
        )
        assertEquals(WindowPlacement.Floating, placement)
        placement = coordinator.toggleFullscreen(placement)
        assertEquals(WindowPlacement.Fullscreen, placement)
        assertTrue(coordinator.isFullscreen)
        placement = coordinator.onExamRouteStateChanged(
            isTakingExam = false,
            examDefaultFullscreen = false,
            currentPlacement = placement
        )
        assertEquals(WindowPlacement.Floating, placement)
        assertFalse(coordinator.isFullscreen)

        // Minimizing while in fullscreen releases fullscreen first so OS taskbar minimize works
        val maximizedCoord = DesktopWindowFullscreenCoordinator(mode = DesktopFullscreenMode.NATIVE_EXCLUSIVE)
        placement = maximizedCoord.onExamRouteStateChanged(
            isTakingExam = true,
            examDefaultFullscreen = true,
            currentPlacement = WindowPlacement.Maximized
        )
        assertEquals(WindowPlacement.Fullscreen, placement)
        assertTrue(maximizedCoord.isFullscreen)

        val (targetBeforeMin, exitedFirst) = maximizedCoord.prepareForMinimize(placement)
        assertTrue(exitedFirst)
        assertFalse(maximizedCoord.isFullscreen)
        assertEquals(WindowPlacement.Maximized, targetBeforeMin)

        // Stay in restored placement while still on exam route (no auto-re-trap into fullscreen)
        placement = maximizedCoord.onExamRouteStateChanged(
            isTakingExam = true,
            examDefaultFullscreen = true,
            currentPlacement = targetBeforeMin
        )
        assertEquals(WindowPlacement.Maximized, placement)

        // When non-fullscreen already, minimize does not modify placement
        val (samePlacement, exitedFromWindowed) = maximizedCoord.prepareForMinimize(placement)
        assertFalse(exitedFromWindowed)
        assertEquals(WindowPlacement.Maximized, samePlacement)
    }

    @Test
    fun `borderless fullscreen mode on Linux and Windows swaps window host without exclusive placement lock`() {
        assertEquals(DesktopFullscreenMode.BORDERLESS_WINDOW, DesktopFullscreenMode.defaultForOs("Linux"))
        assertEquals(DesktopFullscreenMode.BORDERLESS_WINDOW, DesktopFullscreenMode.defaultForOs("Windows 11"))
        assertEquals(DesktopFullscreenMode.BORDERLESS_WINDOW, DesktopFullscreenMode.defaultForOs("Windows 10"))
        assertEquals(DesktopFullscreenMode.NATIVE_EXCLUSIVE, DesktopFullscreenMode.defaultForOs("Mac OS X"))
        assertEquals(DesktopFullscreenMode.NATIVE_EXCLUSIVE, DesktopFullscreenMode.defaultForOs("Darwin"))
        assertFalse(DesktopLayoutController().isWindowHostTransitioning())

        val borderlessCoord = DesktopWindowFullscreenCoordinator(mode = DesktopFullscreenMode.BORDERLESS_WINDOW)

        // Entering fullscreen on Linux/Windows activates undecorated borderless host while leaving regular placement intact
        var placement = borderlessCoord.toggleFullscreen(WindowPlacement.Floating)
        assertEquals(WindowPlacement.Floating, placement)
        assertTrue(borderlessCoord.isFullscreen)
        assertTrue(borderlessCoord.usesBorderlessWindow)

        // Minimizing exits borderless host back to the standard decorated OS window before iconifying
        val (minPlacement, exitedFirst) = borderlessCoord.prepareForMinimize(placement)
        assertTrue(exitedFirst)
        assertEquals(WindowPlacement.Floating, minPlacement)
        assertFalse(borderlessCoord.isFullscreen)
        assertFalse(borderlessCoord.usesBorderlessWindow)

        // Entering fullscreen from Maximized regular window preserves Maximized placement on exit
        placement = borderlessCoord.toggleFullscreen(WindowPlacement.Maximized)
        assertTrue(borderlessCoord.isFullscreen)
        assertTrue(borderlessCoord.usesBorderlessWindow)
        assertEquals(WindowPlacement.Maximized, borderlessCoord.preFullscreenPlacement)
        placement = borderlessCoord.toggleFullscreen(placement)
        assertEquals(WindowPlacement.Maximized, placement)
        assertFalse(borderlessCoord.isFullscreen)
        assertFalse(borderlessCoord.usesBorderlessWindow)

        // Auto fullscreen on exam start and leaving exam transitions borderless host cleanly
        placement = borderlessCoord.onExamRouteStateChanged(
            isTakingExam = true,
            examDefaultFullscreen = true,
            currentPlacement = WindowPlacement.Floating
        )
        assertEquals(WindowPlacement.Floating, placement)
        assertTrue(borderlessCoord.isFullscreen)
        assertTrue(borderlessCoord.usesBorderlessWindow)

        placement = borderlessCoord.onExamRouteStateChanged(
            isTakingExam = false,
            examDefaultFullscreen = true,
            currentPlacement = placement
        )
        assertEquals(WindowPlacement.Floating, placement)
        assertFalse(borderlessCoord.isFullscreen)
        assertFalse(borderlessCoord.usesBorderlessWindow)
    }

    @Test
    fun `theme presets and reader exam width presets parse with safe defaults`() {
        assertEquals(AppThemePreset.SYSTEM, AppThemePreset.fromId(null))
        assertEquals(AppThemePreset.ZEN_DARK, AppThemePreset.fromId("ZEN_DARK"))
        assertEquals(AppThemePreset.SEPIA_LIGHT, AppThemePreset.fromId("sepia_light"))
        assertEquals(AppThemePreset.SYSTEM, AppThemePreset.fromId("does-not-exist"))

        assertEquals(ReaderWidthPreset.BALANCED, ReaderWidthPreset.fromId(null))
        assertEquals(ReaderWidthPreset.FOCUSED, ReaderWidthPreset.fromId("focused"))
        assertEquals(ReaderWidthPreset.WIDE, ReaderWidthPreset.fromId("wide"))
        assertEquals(ReaderWidthPreset.FULL, ReaderWidthPreset.fromId("full"))
        assertEquals(null, ReaderWidthPreset.FULL.maxWidthDp)

        assertEquals(ExamWidthPreset.BALANCED, ExamWidthPreset.fromId(null))
        assertEquals(ExamWidthPreset.FOCUSED, ExamWidthPreset.fromId("focused"))
        assertEquals(ExamWidthPreset.FULL, ExamWidthPreset.fromId("full"))
        assertEquals(null, ExamWidthPreset.FULL.maxWidthDp)

        assertEquals(listOf(0.80f, 0.90f, 1.00f, 1.15f, 1.30f, 1.50f), DESKTOP_TEXT_SCALE_OPTIONS.map { it.value })
        assertEquals(listOf("80%", "90%", "100%", "115%", "130%", "150%"), DESKTOP_TEXT_SCALE_OPTIONS.map { it.label })
        assertEquals(listOf(0.80f, 0.90f, 1.00f, 1.15f, 1.30f, 1.50f, 1.75f, 2.00f), DESKTOP_EXTENDED_TEXT_SCALE_OPTIONS.map { it.value })
        assertEquals("100%", formatTextScalePercent(1.00f))
        assertEquals("175%", formatTextScalePercent(1.75f))
        assertEquals(1.15f, stepDesktopFontScale(1.00f, +1), 0.001f)
        assertEquals(1.75f, stepDesktopFontScale(1.50f, +1), 0.001f)
        assertEquals(2.00f, stepDesktopFontScale(2.00f, +1), 0.001f)
        assertEquals(0.80f, stepDesktopFontScale(0.80f, -1), 0.001f)
    }

    @Test
    fun `updateMockTest preserves questions and single and multi answers in sqlite`() = runTest {
        val dbFile = File(tempFolder.root, "test_cascade_fix.db")
        val repo = DesktopOpenEDRepository(dbFile.absolutePath)

        val path = StudyPathEntity(
            id = "path-c1",
            title = "Distributed Systems",
            topic = "CS",
            userLevel = "ADVANCED",
            learningGoalsJson = "[]"
        )
        val module = ModuleEntity("mod-c1", "path-c1", "Consensus", 0, "Paxos & Raft")
        val chapter = ChapterEntity("chap-c1", "mod-c1", "path-c1", "Raft", 0)
        repo.saveStudyPathWithModules(path, listOf(module to listOf(chapter)))

        val test = MockTestEntity(
            id = "test-c1",
            pathId = "path-c1",
            title = "Raft Exam",
            examCategory = ExamCategory.UNIVERSITY,
            targetExamName = "CS 410",
            totalQuestions = 2,
            timeLimitMinutes = 20,
            status = MockTestStatus.NOT_STARTED
        )
        val qSingle = MockTestQuestionEntity(
            id = "q-single",
            testId = "test-c1",
            questionIndex = 0,
            topic = "Leader Election",
            questionText = "Which timeout triggers candidate state?",
            optionsJson = MockTestQuestionEntity.createOptionsJson(listOf("Election timeout", "Heartbeat", "Commit index", "Snapshot")),
            correctOptionIndex = 0,
            explanation = "Election timeout starts a new term.",
            questionType = QuestionType.SINGLE_CHOICE,
            correctAnswers = listOf("Election timeout")
        )
        val qMulti = MockTestQuestionEntity(
            id = "q-multi",
            testId = "test-c1",
            questionIndex = 1,
            topic = "Safety",
            questionText = "Select all Raft safety properties",
            optionsJson = MockTestQuestionEntity.createOptionsJson(listOf("Election Safety", "Log Matching", "Byzantine Tolerance", "Leader Completeness")),
            correctOptionIndex = 0,
            explanation = "Raft ensures Election Safety, Log Matching, and Leader Completeness.",
            questionType = QuestionType.MULTI_SELECT,
            correctAnswers = listOf("Election Safety", "Log Matching", "Leader Completeness")
        )
        repo.saveMockTestWithQuestions(test, listOf(qSingle, qMulti))

        // Regression: updating test status must NOT cascade-delete mock_test_questions
        repo.updateMockTest(test.copy(status = MockTestStatus.IN_PROGRESS))
        val afterStatusUpdate = repo.getMockTestWithQuestions("test-c1")
        assertNotNull(afterStatusUpdate)
        assertEquals(2, afterStatusUpdate!!.questions.size)

        // Regression: answering single-choice & multi-select then updating test metadata must keep both
        repo.answerMockTestQuestion("q-single", 0, listOf("Election timeout"))
        repo.answerMockTestQuestion("q-multi", 0, listOf("Election Safety", "Log Matching", "Leader Completeness"))
        repo.updateMockTest(test.copy(status = MockTestStatus.IN_PROGRESS, totalAnswered = 2))

        val afterAnswers = repo.getMockTestWithQuestionsFlow("test-c1").first()
        assertNotNull(afterAnswers)
        assertEquals(2, afterAnswers!!.questions.size)
        assertEquals(listOf(0), afterAnswers.questions[0].effectiveSelectedIndices)
        assertEquals(listOf(0, 1, 3), afterAnswers.questions[1].effectiveSelectedIndices)
        assertTrue(afterAnswers.questions[0].isCorrect)
        assertTrue(afterAnswers.questions[1].isCorrect)

        // Updating parent study path must also preserve modules, chapters, and mock tests
        repo.saveStudyPath(path.copy(title = "Distributed Systems v2"))
        val afterPathSave = repo.getStudyPathWithModules("path-c1")
        assertNotNull(afterPathSave)
        assertEquals(1, afterPathSave!!.allChapters.size)
        assertEquals(2, repo.getQuestionsForTest("test-c1").size)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `TakeMockTestViewModel selects and persists single and multi options with sqlite repo`() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            val dbFile = File(tempFolder.root, "test_vm_select.db")
            val repo = DesktopOpenEDRepository(dbFile.absolutePath)
            val engine = createTestAiEngine(repo)

            val path = StudyPathEntity("path-vm", "OS", "Kernel", "INTERMEDIATE", "[]")
            val mod = ModuleEntity("mod-vm", "path-vm", "Memory", 0, "Virtual memory")
            val chap = ChapterEntity("chap-vm", "mod-vm", "path-vm", "Paging", 0)
            repo.saveStudyPathWithModules(path, listOf(mod to listOf(chap)))

            val test = MockTestEntity(
                id = "test-vm",
                pathId = "path-vm",
                title = "OS Exam",
                examCategory = ExamCategory.UNIVERSITY,
                targetExamName = "CS 320",
                totalQuestions = 2,
                timeLimitMinutes = 15,
                status = MockTestStatus.NOT_STARTED
            )
            val q1 = MockTestQuestionEntity(
                id = "vm-q1",
                testId = "test-vm",
                questionIndex = 0,
                topic = "Paging",
                questionText = "Which structure caches page table translations?",
                optionsJson = MockTestQuestionEntity.createOptionsJson(listOf("MMU", "TLB", "L1d", "DMA")),
                correctOptionIndex = 1,
                explanation = "TLB caches virtual-to-physical translations.",
                questionType = QuestionType.SINGLE_CHOICE,
                correctAnswers = listOf("TLB")
            )
            val q2 = MockTestQuestionEntity(
                id = "vm-q2",
                testId = "test-vm",
                questionIndex = 1,
                topic = "Paging",
                questionText = "Select all valid page replacement algorithms",
                optionsJson = MockTestQuestionEntity.createOptionsJson(listOf("LRU", "FIFO", "Round Robin CPU", "Clock")),
                correctOptionIndex = 0,
                explanation = "LRU, FIFO, and Clock are page replacement policies.",
                questionType = QuestionType.MULTI_SELECT,
                correctAnswers = listOf("LRU", "FIFO", "Clock")
            )
            repo.saveMockTestWithQuestions(test, listOf(q1, q2))

            val vm = TakeMockTestViewModel(repo, engine)
            vm.loadTest("test-vm")

            withTimeout(5000L) {
                while (vm.uiState.value.isLoading || vm.uiState.value.totalQuestions < 2) {
                    delay(10L)
                }
            }

            // Select single choice option (index 1 -> "TLB")
            vm.selectOption(1)
            assertEquals(listOf(1), vm.uiState.value.currentQuestion?.effectiveSelectedIndices)
            assertEquals(1, vm.uiState.value.answeredCount)

            // Wait for DB persistence and reactive flow emissions, verify selection sticks!
            withTimeout(5000L) {
                while (repo.getMockTestWithQuestions("test-vm")?.questions?.getOrNull(0)?.effectiveSelectedIndices != listOf(1)) {
                    delay(10L)
                }
            }
            delay(60L)
            assertEquals(listOf(1), vm.uiState.value.currentQuestion?.effectiveSelectedIndices)

            // Switch single choice option to index 2, then back to index 1
            vm.selectOption(2)
            assertEquals(listOf(2), vm.uiState.value.currentQuestion?.effectiveSelectedIndices)
            vm.selectOption(1)
            assertEquals(listOf(1), vm.uiState.value.currentQuestion?.effectiveSelectedIndices)

            // Move to multi-select question and rapidly select multiple options (0, 1, 3)
            vm.nextQuestion()
            assertEquals(1, vm.uiState.value.currentQuestionIndex)
            vm.selectOption(0)
            vm.selectOption(1)
            vm.selectOption(3)
            assertEquals(listOf(0, 1, 3), vm.uiState.value.currentQuestion?.effectiveSelectedIndices)

            withTimeout(5000L) {
                while (repo.getMockTestWithQuestions("test-vm")?.questions?.getOrNull(1)?.effectiveSelectedIndices != listOf(0, 1, 3)) {
                    delay(10L)
                }
            }
            delay(60L)
            assertEquals(listOf(0, 1, 3), vm.uiState.value.currentQuestion?.effectiveSelectedIndices)

            // Toggle option 1 off and back on
            vm.selectOption(1)
            assertEquals(listOf(0, 3), vm.uiState.value.currentQuestion?.effectiveSelectedIndices)
            vm.selectOption(1)
            assertEquals(listOf(0, 1, 3), vm.uiState.value.currentQuestion?.effectiveSelectedIndices)

            // Submit and verify score
            val completedId = CompletableFuture<String>()
            vm.submitTest { id -> completedId.complete(id) }
            withTimeout(5000L) {
                while (!completedId.isDone) {
                    delay(10L)
                }
            }
            assertEquals("test-vm", completedId.get())

            val graded = repo.getMockTestWithQuestions("test-vm")
            assertNotNull(graded)
            assertEquals(MockTestStatus.COMPLETED, graded!!.test.status)
            assertEquals(100, graded.test.score)
            assertEquals(2, graded.test.totalCorrect)
            assertEquals(2, graded.test.totalAnswered)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `DiagnosticWizardViewModel supports single and multi option selection`() {
        val dbFile = File(tempFolder.root, "test_wizard.db")
        val repo = DesktopOpenEDRepository(dbFile.absolutePath)
        val engine = createTestAiEngine(repo)
        val prefs = InMemoryPrefsStore()
        val vm = DiagnosticWizardViewModel(engine, prefs)

        // Single select replaces selection
        vm.toggleAnswerOption("q1", "Beginner", isMultiSelect = false)
        assertEquals(listOf("Beginner"), vm.uiState.value.selectedAnswers["q1"])
        vm.toggleAnswerOption("q1", "Intermediate", isMultiSelect = false)
        assertEquals(listOf("Intermediate"), vm.uiState.value.selectedAnswers["q1"])

        // Multi-select toggles multiple options independently
        vm.toggleAnswerOption("q2", "Theory", isMultiSelect = true)
        vm.toggleAnswerOption("q2", "Labs", isMultiSelect = true)
        assertEquals(listOf("Theory", "Labs"), vm.uiState.value.selectedAnswers["q2"])
        vm.toggleAnswerOption("q2", "Theory", isMultiSelect = true)
        assertEquals(listOf("Labs"), vm.uiState.value.selectedAnswers["q2"])
    }

    @Test
    fun `markStaleGeneratingMockTestsPartial flips killed GENERATING rows in sqlite`() = runBlocking {
        val dbFile = File(tempFolder.root, "test_stale_gen.db")
        val repo = DesktopOpenEDRepository(dbFile.absolutePath)
        val path = StudyPathEntity("p-stale", "Cloud", "AWS", "EXAM_PREP", "[]")
        repo.saveStudyPath(path)

        val stale = MockTestEntity(
            id = "m-stale",
            pathId = "p-stale",
            title = "Interrupted Exam",
            examCategory = ExamCategory.CERTIFICATION,
            targetExamName = "AWS",
            totalQuestions = 100,
            timeLimitMinutes = 90,
            status = MockTestStatus.GENERATING
        )
        val active = stale.copy(id = "m-active", title = "Running Exam")
        val completeGenerating = stale.copy(id = "m-complete-gen", title = "Finished Before Exit", totalQuestions = 2)
        val completePartial = stale.copy(
            id = "m-complete-partial",
            title = "Stuck Partial With All Questions",
            totalQuestions = 2,
            totalAnswered = 1,
            timeSpentSeconds = 45,
            status = MockTestStatus.PARTIAL
        )
        repo.upsertMockTestHeader(stale)
        repo.upsertMockTestHeader(active)
        repo.upsertMockTestHeader(completeGenerating)
        repo.upsertMockTestHeader(completePartial)
        repo.appendMockTestQuestions(
            listOf(
                MockTestQuestionEntity("q-cg-1", "m-complete-gen", 0, "T", "Q1?", "[\"A\",\"B\",\"C\",\"D\"]", 0, "E"),
                MockTestQuestionEntity("q-cg-2", "m-complete-gen", 1, "T", "Q2?", "[\"A\",\"B\",\"C\",\"D\"]", 0, "E"),
                MockTestQuestionEntity("q-cp-1", "m-complete-partial", 0, "T", "Q1?", "[\"A\",\"B\",\"C\",\"D\"]", 0, "E"),
                MockTestQuestionEntity("q-cp-2", "m-complete-partial", 1, "T", "Q2?", "[\"A\",\"B\",\"C\",\"D\"]", 0, "E")
            )
        )

        repo.markStaleGeneratingMockTestsPartial(activeTestIds = setOf("m-active"))

        assertEquals(MockTestStatus.PARTIAL, repo.getMockTestById("m-stale")?.status)
        assertEquals(MockTestStatus.GENERATING, repo.getMockTestById("m-active")?.status)
        assertEquals(MockTestStatus.NOT_STARTED, repo.getMockTestById("m-complete-gen")?.status)
        assertEquals(MockTestStatus.IN_PROGRESS, repo.getMockTestById("m-complete-partial")?.status)
    }

    @Test
    fun `visible courses query aggregates chapter counts cleanly and hides empty EXAM_PREP anchors`() = runBlocking {
        val dbFile = File(tempFolder.root, "test_visible_courses.db")
        val repo = DesktopOpenEDRepository(dbFile.absolutePath)

        val anchor = StudyPathEntity("p-anchor", "CKAD", "Kubernetes", "EXAM_PREP", "[]")
        val expandedAnchor = StudyPathEntity("p-expanded", "AWS Solutions Architect", "AWS", "EXAM_PREP", "[]")
        val normalCourse = StudyPathEntity("p-course", "Compilers", "LLVM", "BEGINNER", "[]")

        repo.saveStudyPath(anchor)
        repo.saveStudyPathWithModules(
            expandedAnchor,
            listOf(
                ModuleEntity("m-exp", "p-expanded", "VPC", 0, "Networking") to listOf(
                    ChapterEntity("c-exp-1", "m-exp", "p-expanded", "Subnets", 0, status = ChapterStatus.COMPLETED),
                    ChapterEntity("c-exp-2", "m-exp", "p-expanded", "NAT", 1, status = ChapterStatus.PENDING)
                )
            )
        )
        repo.saveStudyPathWithModules(
            normalCourse,
            listOf(
                ModuleEntity("m-norm", "p-course", "SSA", 0, "IR") to listOf(
                    ChapterEntity("c-norm-1", "m-norm", "p-course", "Phi Nodes", 0, status = ChapterStatus.PENDING)
                )
            )
        )

        val allSummaries = repo.getStudyPathSummariesFlow().first().associateBy { it.studyPath.id }
        assertEquals(0, allSummaries["p-anchor"]?.totalChapters)
        assertEquals(1, allSummaries["p-expanded"]?.totalModules)
        assertEquals(2, allSummaries["p-expanded"]?.totalChapters)
        assertEquals(1, allSummaries["p-expanded"]?.completedChapters)
        assertEquals(1, allSummaries["p-course"]?.totalChapters)
        assertEquals(0, allSummaries["p-course"]?.completedChapters)

        val visibleIds = repo.getVisibleCoursesFlow().first().map { it.studyPath.id }.toSet()
        assertEquals(setOf("p-expanded", "p-course"), visibleIds)
    }

    @Test
    fun `sqlite resolve promote and orphan cleanup handle EXAM_PREP anchors safely`() = runBlocking {
        val dbFile = File(tempFolder.root, "test_anchor_lifecycle.db")
        val repo = DesktopOpenEDRepository(dbFile.absolutePath)

        val realCourse = StudyPathEntity("real-k8s", "Cloud Kubernetes", "Kubernetes", "INTERMEDIATE", "[]")
        repo.saveStudyPathWithModules(
            realCourse,
            listOf(ModuleEntity("m-r", "real-k8s", "Cluster", 0, "") to listOf(ChapterEntity("c-r", "m-r", "real-k8s", "Control Plane", 0)))
        )

        // Matching by title/topic prioritizes real course
        assertEquals("real-k8s", repo.resolveOrCreateExamPrepPath("  cloud kubernetes  "))
        assertEquals("real-k8s", repo.resolveOrCreateExamPrepPath("KUBERNETES"))

        // Unmatched creates 1 EXAM_PREP anchor; repeat resolves same ID cleanly
        val anchorId = repo.resolveOrCreateExamPrepPath("  Terraform  ")
        assertEquals(anchorId, repo.resolveOrCreateExamPrepPath("terraform"))
        assertTrue(repo.getVisibleCoursesFlow().first().none { it.studyPath.id == anchorId })

        // Attach 2 tests, delete 1st (anchor survives), delete 2nd (orphan anchor deleted + tombstoned)
        repo.upsertMockTestHeader(MockTestEntity("t1", anchorId, "TF 1", ExamCategory.CERTIFICATION, "Terraform", 10, 15))
        repo.upsertMockTestHeader(MockTestEntity("t2", anchorId, "TF 2", ExamCategory.CERTIFICATION, "Terraform", 10, 15))
        repo.deleteMockTest("t1")
        assertNotNull(repo.getStudyPathWithModules(anchorId))
        repo.deleteMockTest("t2")
        assertEquals(null, repo.getStudyPathWithModules(anchorId))
        assertTrue(repo.getAllTombstones().any { it.entityType == "STUDY_PATH" && it.entityId == anchorId })

        // Promote a new EXAM_PREP anchor in place -> becomes visible course and retains mock test
        val promoId = repo.resolveOrCreateExamPrepPath("eBPF Tracing")
        repo.upsertMockTestHeader(MockTestEntity("t-ebpf", promoId, "eBPF Quiz", ExamCategory.GENERAL, "eBPF", 5, 10))
        repo.promoteStudyPathWithModules(
            pathId = promoId,
            promotedUserLevel = StudyPathEntity.DEFAULT_USER_LEVEL,
            learningGoalsJson = """["Verifier"]""",
            modulesWithChapters = listOf(
                ModuleEntity("m-ebpf", promoId, "Probes", 0, "Kprobes") to listOf(ChapterEntity("c-ebpf", "m-ebpf", promoId, "Maps", 0))
            )
        )
        val promoted = repo.getStudyPathWithModules(promoId)!!
        assertEquals(StudyPathEntity.DEFAULT_USER_LEVEL, promoted.studyPath.userLevel)
        assertFalse(promoted.isExamPrepAnchor)
        assertTrue(repo.getVisibleCoursesFlow().first().any { it.studyPath.id == promoId })

        // Deleting last test on promoted course or real course spares the course
        repo.deleteMockTest("t-ebpf")
        assertNotNull(repo.getStudyPathWithModules(promoId))
        repo.upsertMockTestHeader(MockTestEntity("t-real", "real-k8s", "K8s Exam", ExamCategory.CERTIFICATION, "CKA", 5, 10))
        repo.deleteMockTest("t-real")
        assertNotNull(repo.getStudyPathWithModules("real-k8s"))
    }

    @Test
    fun `native system file chooser configures save and open dialogs and enforces extensions`() {
        val backupDir = File(tempFolder.root, "backups")
        val saveChooser = createSystemFileChooser(
            dialogTitle = "Save openED Backup",
            initialDirectory = backupDir,
            filterDescription = "ZIP Archives (*.zip)",
            extension = "zip",
            defaultFileName = "opened_backup_v1.zip"
        )
        assertTrue(backupDir.exists())
        assertEquals("Save openED Backup", saveChooser.dialogTitle)
        assertEquals(backupDir, saveChooser.currentDirectory)
        assertEquals(File(backupDir, "opened_backup_v1.zip"), saveChooser.selectedFile)
        assertEquals("zip", saveChooser.getPlatformProperty(SystemFileChooser.WINDOWS_DEFAULT_EXTENSION))
        assertTrue(saveChooser.fileFilter is SystemFileChooser.FileNameExtensionFilter)

        val openChooser = createSystemFileChooser(
            dialogTitle = "Select openED Backup (.zip)",
            initialDirectory = backupDir,
            filterDescription = "ZIP Archives (*.zip)",
            extension = "zip"
        )
        assertEquals("Select openED Backup (.zip)", openChooser.dialogTitle)
        assertEquals(null, openChooser.selectedFile)
        assertEquals(null, openChooser.getPlatformProperty<String>(SystemFileChooser.WINDOWS_DEFAULT_EXTENSION))

        assertEquals(
            File(backupDir, "my_backup.zip"),
            ensureFileExtension(File(backupDir, "my_backup"), backupDir, "zip")
        )
        assertEquals(
            File(backupDir, "my_backup.ZIP"),
            ensureFileExtension(File(backupDir, "my_backup.ZIP"), backupDir, "zip")
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `backup gateway roundtrip and workspace viewmodel preserve course and revision functionality`() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            val dbFile = File(tempFolder.root, "test_backup_ws.db")
            val repo = DesktopOpenEDRepository(dbFile.absolutePath)
            val prefs = InMemoryPrefsStore()
            val gateway = DesktopBackupGateway(repo, prefs)
            val engine = createTestAiEngine(repo)

            val path = StudyPathEntity("path-b", "Systems", "Linux", "INTERMEDIATE", "[]")
            val mod = ModuleEntity("mod-b", "path-b", "Kernel", 0, "Core")
            val chap = ChapterEntity("chap-b", "mod-b", "path-b", "Syscalls", 0)
            repo.saveStudyPathWithModules(path, listOf(mod to listOf(chap)))
            repo.updateChapterContent("chap-b", "# Syscalls\nInitial body", ChapterStatus.COMPLETED)
            repo.addChapterRevision("chap-b", "# Syscalls\nEarlier body", "Initial draft")

            val zipBytes = gateway.createBackupZipBytes()
            val dbFile2 = File(tempFolder.root, "test_backup_ws_restored.db")
            val repo2 = DesktopOpenEDRepository(dbFile2.absolutePath)
            val gateway2 = DesktopBackupGateway(repo2, prefs)
            gateway2.restoreFromZipBytes(zipBytes, SyncConflictResolution.OVERWRITE_LOCAL)

            val restored = repo2.getStudyPathWithModules("path-b")
            assertNotNull(restored)
            assertEquals("Systems", restored!!.studyPath.title)

            val wsVm = CourseWorkspaceViewModel(repo2, engine, prefs)
            wsVm.initWorkspace("path-b", "chap-b")
            withTimeout(5000L) {
                while (wsVm.uiState.value.chapterDetails?.revisions.isNullOrEmpty()) {
                    delay(10L)
                }
            }
            val rev = wsVm.uiState.value.chapterDetails!!.revisions.first()
            wsVm.restoreRevision(rev)
            withTimeout(5000L) {
                while (wsVm.uiState.value.statusMessage == null) {
                    delay(10L)
                }
            }
            assertTrue(wsVm.uiState.value.statusMessage!!.contains("Restored previous revision"))
            wsVm.clearStatusMessage()
            assertEquals(null, wsVm.uiState.value.statusMessage)
            assertEquals("# Syscalls\nEarlier body", repo2.getChapter("chap-b")?.markdownContent)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `legacy pre-versioned sqlite db migrates to v7 drops flashcards and preserves existing rows`() = runBlocking {
        val dbFile = File(tempFolder.root, "legacy_desktop_v6.db")
        DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
            conn.createStatement().use { st ->
                st.executeUpdate("""CREATE TABLE `study_paths` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `topic` TEXT NOT NULL, `userLevel` TEXT NOT NULL, `learningGoalsJson` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `progress` REAL NOT NULL, `customPrompt` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`id`))""")
                st.executeUpdate("""CREATE TABLE `modules` (`id` TEXT NOT NULL, `pathId` TEXT NOT NULL, `title` TEXT NOT NULL, `orderIndex` INTEGER NOT NULL, `summary` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`pathId`) REFERENCES `study_paths`(`id`) ON DELETE CASCADE)""")
                st.executeUpdate("""CREATE TABLE `chapters` (`id` TEXT NOT NULL, `moduleId` TEXT NOT NULL, `pathId` TEXT NOT NULL, `title` TEXT NOT NULL, `orderIndex` INTEGER NOT NULL, `markdownContent` TEXT NOT NULL, `summary` TEXT NOT NULL, `status` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`moduleId`) REFERENCES `modules`(`id`) ON DELETE CASCADE, FOREIGN KEY(`pathId`) REFERENCES `study_paths`(`id`) ON DELETE CASCADE)""")
                st.executeUpdate("""CREATE TABLE `flashcards` (`id` TEXT NOT NULL, `chapterId` TEXT NOT NULL, `pathId` TEXT NOT NULL, `front` TEXT NOT NULL, `back` TEXT NOT NULL, `intervalDays` INTEGER NOT NULL, `easeFactor` REAL NOT NULL, `repetitions` INTEGER NOT NULL, `nextReviewTimestamp` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `stability` REAL NOT NULL, `difficulty` REAL NOT NULL, `state` INTEGER NOT NULL, `elapsedDays` INTEGER NOT NULL, `lastReviewTimestamp` INTEGER NOT NULL, PRIMARY KEY(`id`))""")
                st.executeUpdate("CREATE INDEX `index_flashcards_chapterId` ON `flashcards` (`chapterId`)")
                st.executeUpdate("CREATE INDEX `index_flashcards_pathId` ON `flashcards` (`pathId`)")
                st.executeUpdate("CREATE INDEX `index_flashcards_nextReviewTimestamp` ON `flashcards` (`nextReviewTimestamp`)")
                st.executeUpdate("CREATE INDEX `index_flashcards_state` ON `flashcards` (`state`)")
                st.executeUpdate("""CREATE TABLE `mock_tests` (`id` TEXT NOT NULL, `pathId` TEXT NOT NULL, `title` TEXT NOT NULL, `examCategory` TEXT NOT NULL, `targetExamName` TEXT NOT NULL, `totalQuestions` INTEGER NOT NULL, `timeLimitMinutes` INTEGER NOT NULL, `status` TEXT NOT NULL, `score` INTEGER NOT NULL, `totalCorrect` INTEGER NOT NULL, `totalAnswered` INTEGER NOT NULL, `timeSpentSeconds` INTEGER NOT NULL, `completedAt` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))""")
                st.executeUpdate("""CREATE TABLE `mock_test_questions` (`id` TEXT NOT NULL, `testId` TEXT NOT NULL, `questionIndex` INTEGER NOT NULL, `topic` TEXT NOT NULL, `questionText` TEXT NOT NULL, `optionsJson` TEXT NOT NULL, `correctOptionIndex` INTEGER NOT NULL, `explanation` TEXT NOT NULL, `userSelectedOption` INTEGER NOT NULL, `isFlagged` INTEGER NOT NULL, `questionType` TEXT NOT NULL DEFAULT 'SINGLE_CHOICE', `correctAnswers` TEXT NOT NULL DEFAULT '[]', `userSelectedAnswers` TEXT NOT NULL DEFAULT '[]', PRIMARY KEY(`id`))""")

                st.executeUpdate("""INSERT INTO `study_paths` VALUES ('p-old', 'Compiler Design', 'Compilers', 'ADVANCED', '[]', 1000, 2000, 0.5, 'LLVM')""")
                st.executeUpdate("""INSERT INTO `modules` VALUES ('m-old', 'p-old', 'Parsing', 0, 'LR parsers')""")
                st.executeUpdate("""INSERT INTO `chapters` VALUES ('c-old', 'm-old', 'p-old', 'LR(1) Items', 0, '# LR(1)\nShift/reduce states.', 'Parser tables', 'COMPLETED', 1000, 2000)""")
                st.executeUpdate("""INSERT INTO `flashcards` VALUES ('f-old', 'c-old', 'p-old', 'Q', 'A', 1, 2.5, 0, 1000, 1000, 1.0, 5.0, 0, 0, 0)""")
                st.executeUpdate("""INSERT INTO `mock_tests` VALUES ('t-old', 'p-old', 'Compiler Quiz', 'UNIVERSITY', 'CS412', 5, 15, 'COMPLETED', 80, 4, 5, 300, 2500, 1500)""")
                st.executeUpdate("""INSERT INTO `mock_test_questions` VALUES ('q-old', 't-old', 0, 'Parsing', 'Which conflict occurs in shift/reduce?', '["Shift-Reduce","Type Error","Overflow","Deadlock"]', 0, 'Shift vs reduce ambiguity', 0, 0, 'SINGLE_CHOICE', '["Shift-Reduce"]', '["Shift-Reduce"]')""")
            }
        }

        val repo = DesktopOpenEDRepository(dbFile.absolutePath)

        DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
            conn.createStatement().use { st ->
                st.executeQuery("SELECT version FROM schema_version WHERE id = 1").use { rs ->
                    assertTrue(rs.next())
                    assertEquals(DesktopOpenEDRepository.DESKTOP_SCHEMA_VERSION, rs.getInt(1))
                }
                st.executeQuery("PRAGMA user_version").use { rs ->
                    assertTrue(rs.next())
                    assertEquals(DesktopOpenEDRepository.DESKTOP_SCHEMA_VERSION, rs.getInt(1))
                }
                st.executeQuery("SELECT name FROM sqlite_master WHERE type='table' AND name='flashcards'").use { rs ->
                    assertFalse("flashcards table must be dropped", rs.next())
                }
                st.executeQuery("SELECT name FROM sqlite_master WHERE type='index' AND name LIKE '%flashcards%'").use { rs ->
                    assertFalse("flashcard indexes must be dropped", rs.next())
                }
            }
        }

        val path = repo.getStudyPathWithModules("p-old")
        assertNotNull(path)
        assertEquals("Compiler Design", path!!.studyPath.title)
        assertEquals("LR(1) Items", path.allChapters.single().title)
        val mockTest = repo.getMockTestWithQuestions("t-old")
        assertNotNull(mockTest)
        assertEquals(80, mockTest!!.test.score)
        assertEquals("Which conflict occurs in shift/reduce?", mockTest.questions.single().questionText)

        DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
            conn.createStatement().use { st ->
                for (tbl in listOf("ai_usage_logs", "mock_test_attempts", "exam_plans", "study_plan_tasks")) {
                    st.executeQuery("SELECT name FROM sqlite_master WHERE type='table' AND name='$tbl'").use { rs ->
                        assertTrue("Expected v8 table $tbl", rs.next())
                    }
                }
                st.executeQuery("SELECT `domain` FROM `study_paths` WHERE id = 'p-old'").use { rs ->
                    assertTrue("Expected study_paths.domain column after migration", rs.next())
                    assertEquals("", rs.getString(1))
                }
            }
        }
    }

    @Test
    fun `desktop repository persists course domain through save and v9 to v10 migration`() = runBlocking {
        val dbFile = File(tempFolder.root, "desktop_domain_migration.db")
        DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
            conn.createStatement().use { st ->
                st.executeUpdate("CREATE TABLE `schema_version` (`id` INTEGER NOT NULL PRIMARY KEY CHECK (`id` = 1), `version` INTEGER NOT NULL)")
                st.executeUpdate("INSERT INTO `schema_version` (`id`, `version`) VALUES (1, 9)")
                st.executeUpdate(
                    """CREATE TABLE `study_paths` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `topic` TEXT NOT NULL, `userLevel` TEXT NOT NULL, `learningGoalsJson` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `progress` REAL NOT NULL, `customPrompt` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`id`))"""
                )
                st.executeUpdate(
                    """INSERT INTO `study_paths` VALUES ('legacy-v9', 'Terraform Cloud', 'Mastering Terraform HCL Configurations for AWS and GCP', 'BEGINNER', '[]', 1000, 2000, 0.0, '')"""
                )
            }
        }

        val repo = DesktopOpenEDRepository(dbFile.absolutePath)
        val migratedLegacy = repo.getStudyPathWithModules("legacy-v9")!!
        assertEquals("", migratedLegacy.studyPath.domain)
        assertEquals(
            org.opened.app.core.ai.AcademicDomain.SOFTWARE_AND_CS,
            org.opened.app.core.ai.AcademicDomainClassifier.resolveStudyPathDomain(migratedLegacy.studyPath)
        )

        val tfPath = StudyPathEntity(
            id = "path-tf-stored",
            title = "Terraform AWS & GCP",
            topic = "Mastering Terraform HCL Configurations for AWS and GCP",
            userLevel = "BEGINNER",
            learningGoalsJson = "[]",
            domain = "SOFTWARE_AND_CS"
        )
        repo.saveStudyPath(tfPath)
        val loaded = repo.getStudyPathWithModules("path-tf-stored")!!
        assertEquals("SOFTWARE_AND_CS", loaded.studyPath.domain)
    }

    @Test
    fun `new backup export excludes flashcards and restores courses chapters mock tests and questions exactly`() = runBlocking {
        val prefs = InMemoryPrefsStore()
        val sourceRepo = DesktopOpenEDRepository(File(tempFolder.root, "export_source.db").absolutePath)
        val targetRepo = DesktopOpenEDRepository(File(tempFolder.root, "export_target.db").absolutePath)

        val course = StudyPathEntity(
            id = "path-rt",
            title = "Distributed Systems",
            topic = "Computer Science",
            userLevel = "ADVANCED",
            learningGoalsJson = """["Consensus","Raft"]""",
            createdAt = 1000L,
            updatedAt = 2000L,
            progress = 0.5f,
            customPrompt = "Include Paxos comparison"
        )
        val module = ModuleEntity(
            id = "mod-rt",
            pathId = "path-rt",
            title = "Consensus Protocols",
            orderIndex = 0,
            summary = "Replicated state machines"
        )
        val chapter = ChapterEntity(
            id = "ch-rt",
            moduleId = "mod-rt",
            pathId = "path-rt",
            title = "Raft Leader Election",
            orderIndex = 0,
            markdownContent = "# Raft Leader Election\nRandomized timeouts prevent split votes.",
            summary = "Randomized election timers",
            status = ChapterStatus.COMPLETED,
            createdAt = 1000L,
            updatedAt = 2000L
        )
        sourceRepo.saveStudyPathWithModules(course, listOf(module to listOf(chapter)))
        sourceRepo.recordTombstone("FLASHCARD", "fc-legacy")
        sourceRepo.recordTombstone("CHAPTER", "ch-deleted")

        val test = MockTestEntity(
            id = "mt-rt",
            pathId = "path-rt",
            title = "Distributed Systems Final",
            examCategory = ExamCategory.CERTIFICATION,
            targetExamName = "Systems Architect",
            totalQuestions = 1,
            timeLimitMinutes = 45,
            status = MockTestStatus.COMPLETED,
            score = 100,
            totalCorrect = 1,
            totalAnswered = 1,
            timeSpentSeconds = 420,
            completedAt = 5000L,
            createdAt = 4000L
        )
        val question = MockTestQuestionEntity(
            id = "mtq-rt",
            testId = "mt-rt",
            questionIndex = 0,
            topic = "Raft",
            questionText = "What prevents split votes in Raft?",
            optionsJson = """["Randomized timeouts","Fixed leases","Paxos ballots","Vector clocks"]""",
            correctOptionIndex = 0,
            explanation = "Randomized election timeouts break symmetry.",
            userSelectedOption = 0,
            isFlagged = true,
            questionType = QuestionType.SINGLE_CHOICE,
            correctAnswers = listOf("Randomized timeouts"),
            userSelectedAnswers = listOf("Randomized timeouts")
        )
        sourceRepo.saveMockTestWithQuestions(test, listOf(question))

        val sourceGateway = DesktopBackupGateway(sourceRepo, prefs)
        val zipBytes = sourceGateway.createBackupZipBytes()

        var manifestJson = ""
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zipIn ->
            var entry = zipIn.nextEntry
            while (entry != null) {
                if (entry.name == "opened_manifest.json") {
                    manifestJson = zipIn.readBytes().toString(Charsets.UTF_8)
                    break
                }
                entry = zipIn.nextEntry
            }
        }
        assertTrue(manifestJson.contains("\"formatVersion\":${BackupBundle.CURRENT_FORMAT_VERSION}"))
        assertFalse(manifestJson.contains("\"flashcards\""))
        assertFalse(manifestJson.contains("\"FLASHCARD\""))

        val targetGateway = DesktopBackupGateway(targetRepo, prefs)
        targetGateway.restoreFromZipBytes(zipBytes, SyncConflictResolution.OVERWRITE_LOCAL)

        val restoredPath = targetRepo.getStudyPathWithModules("path-rt")
        assertNotNull(restoredPath)
        assertEquals(course.title, restoredPath!!.studyPath.title)
        assertEquals(course.topic, restoredPath.studyPath.topic)
        assertEquals(course.userLevel, restoredPath.studyPath.userLevel)
        assertEquals(course.customPrompt, restoredPath.studyPath.customPrompt)
        assertEquals(1, restoredPath.modules.size)
        assertEquals(module.title, restoredPath.modules.single().module.title)
        val restoredChapter = restoredPath.allChapters.single()
        assertEquals(chapter.id, restoredChapter.id)
        assertEquals(chapter.title, restoredChapter.title)
        assertEquals(chapter.markdownContent, restoredChapter.markdownContent)
        assertEquals(chapter.status, restoredChapter.status)

        val restoredTest = targetRepo.getMockTestWithQuestions("mt-rt")
        assertNotNull(restoredTest)
        assertEquals(test.title, restoredTest!!.test.title)
        assertEquals(test.score, restoredTest.test.score)
        assertEquals(test.totalCorrect, restoredTest.test.totalCorrect)
        val restoredQuestion = restoredTest.questions.single()
        assertEquals(question.id, restoredQuestion.id)
        assertEquals(question.questionText, restoredQuestion.questionText)
        assertEquals(question.correctAnswers, restoredQuestion.correctAnswers)
        assertEquals(question.userSelectedAnswers, restoredQuestion.userSelectedAnswers)
        assertTrue(restoredQuestion.isFlagged)

        val tombstones = targetRepo.getAllTombstones()
        assertTrue(tombstones.none { it.entityType == "FLASHCARD" })
        assertTrue(tombstones.any { it.entityType == "CHAPTER" && it.entityId == "ch-deleted" })
    }

    @Test
    fun `restoring unversioned or older formatVersion zip rejects cleanly without modifying existing data`() = runBlocking {
        val prefs = InMemoryPrefsStore()
        val repo = DesktopOpenEDRepository(File(tempFolder.root, "reject_old.db").absolutePath)
        repo.saveStudyPathWithModules(
            StudyPathEntity(
                id = "keep-me",
                title = "Existing Course",
                topic = "Math",
                userLevel = "BEGINNER",
                learningGoalsJson = "[]"
            ),
            emptyList()
        )
        val gateway = DesktopBackupGateway(repo, prefs)

        fun zipWithManifest(jsonText: String): ByteArray {
            val bos = ByteArrayOutputStream()
            ZipOutputStream(bos).use { zip ->
                zip.putNextEntry(ZipEntry("opened_manifest.json"))
                zip.write(jsonText.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            return bos.toByteArray()
        }

        val unversionedZip = zipWithManifest("""{"version":2,"studyPaths":[],"modules":[],"chapters":[]}""")
        val err = runCatching {
            gateway.restoreFromZipBytes(unversionedZip, SyncConflictResolution.OVERWRITE_LOCAL)
        }.exceptionOrNull()

        assertNotNull(err)
        assertEquals(BackupBundle.UNSUPPORTED_FORMAT_MESSAGE, err?.message)
        assertNotNull("Existing data must not be wiped when rejecting old backup", repo.getStudyPathWithModules("keep-me"))
    }

    @Test
    fun `window host swap without hoisted lifecycle destroys NavBackStackEntry and DesktopRootHostState prevents crash`() {
        fun buildNavContent(
            navRef: AtomicReference<NavHostController?>,
            includeSavedCounter: Boolean = false
        ): @androidx.compose.runtime.Composable () -> Unit = {
            val controller = rememberNavController().also { navRef.set(it) }
            NavHost(navController = controller, startDestination = "home") {
                composable("home") { Text("Home Screen") }
                composable("take_mock_test/{testId}") { entry ->
                    val count by rememberSaveable { mutableStateOf(42) }
                    Text(
                        if (includeSavedCounter) {
                            "Exam ${entry.arguments?.getString("testId")} saved=$count"
                        } else {
                            "Exam ${entry.arguments?.getString("testId")}"
                        }
                    )
                }
            }
        }

        // Phase A: Reproducing v1.15.7 crash when each Window provides its own LifecycleOwner
        val leakingNavRef = AtomicReference<NavHostController?>(null)
        val unhoistedStore = ViewModelStore()
        val unhoistedStoreOwner = object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = unhoistedStore
        }
        var unhoistedSaveable = SaveableStateRegistry(restoredValues = null) { true }

        val win1LifecycleOwner = runOnSwingEdt {
            object : LifecycleOwner {
                val registry = LifecycleRegistry(this).apply { currentState = Lifecycle.State.RESUMED }
                override val lifecycle: Lifecycle = registry
            }
        }
        val scene1 = runOnSwingEdt {
            HeadlessComposeHost(1024, 720) {
                CompositionLocalProvider(
                    LocalSaveableStateRegistry provides unhoistedSaveable,
                    LocalLifecycleOwner provides win1LifecycleOwner,
                    LocalViewModelStoreOwner provides unhoistedStoreOwner
                ) {
                    buildNavContent(leakingNavRef)()
                }
            }.also { it.render(0L) }
        }
        runOnSwingEdt {
            leakingNavRef.get()!!.navigate("take_mock_test/t1")
            scene1.render(16_000_000L)
            scene1.render(32_000_000L)
            scene1.close()
            win1LifecycleOwner.registry.currentState = Lifecycle.State.DESTROYED
            unhoistedSaveable = SaveableStateRegistry(restoredValues = unhoistedSaveable.performSave()) { true }
        }

        val win2LifecycleOwner = runOnSwingEdt {
            object : LifecycleOwner {
                val registry = LifecycleRegistry(this).apply { currentState = Lifecycle.State.RESUMED }
                override val lifecycle: Lifecycle = registry
            }
        }
        val crash = runCatching {
            val scene2 = runOnSwingEdt {
                HeadlessComposeHost(1024, 720) {
                    CompositionLocalProvider(
                        LocalSaveableStateRegistry provides unhoistedSaveable,
                        LocalLifecycleOwner provides win2LifecycleOwner,
                        LocalViewModelStoreOwner provides unhoistedStoreOwner
                    ) {
                        NavHost(navController = leakingNavRef.get()!!, startDestination = "home") {
                            composable("home") { Text("Home Screen") }
                            composable("take_mock_test/{testId}") { Text("Exam") }
                        }
                    }
                }.also { it.render(0L) }
            }
            runOnSwingEdt { scene2.close() }
        }.exceptionOrNull()

        runOnSwingEdt { unhoistedStore.clear() }
        assertNotNull("Swapping windows with per-window LocalLifecycleOwner must reproduce NavBackStackEntry destruction crash", crash)
        assertTrue(
            "Expected NavBackStackEntry ViewModels destroyed error, got: ${crash?.message}",
            crash!!.message.orEmpty().contains("NavBackStackEntry is destroyed")
        )

        // Phase B: With DesktopRootHostState hoisting LocalLifecycleOwner, LocalViewModelStoreOwner, and SaveableStateRegistry
        val rootHostState = runOnSwingEdt { DesktopRootHostState() }
        val fixedNavRef = AtomicReference<NavHostController?>(null)
        val firstWinLifecycleOwner = runOnSwingEdt {
            object : LifecycleOwner {
                val registry = LifecycleRegistry(this).apply { currentState = Lifecycle.State.RESUMED }
                override val lifecycle: Lifecycle = registry
            }
        }
        val fixedScene1 = runOnSwingEdt {
            HeadlessComposeHost(1024, 720) {
                CompositionLocalProvider(
                    LocalSaveableStateRegistry provides rootHostState.activeSaveableRegistry,
                    LocalLifecycleOwner provides rootHostState,
                    LocalViewModelStoreOwner provides rootHostState
                ) {
                    buildNavContent(fixedNavRef, includeSavedCounter = true)()
                }
            }.also { it.render(0L) }
        }
        runOnSwingEdt {
            fixedNavRef.get()!!.navigate("take_mock_test/t1")
            fixedScene1.render(16_000_000L)
            fixedScene1.render(32_000_000L)
            rootHostState.snapshotSaveableState()
            fixedScene1.close()
            // Underlying native Window/ComposeContainer transitions to DESTROYED during host swap
            firstWinLifecycleOwner.registry.currentState = Lifecycle.State.DESTROYED
        }

        val fixedScene2 = runOnSwingEdt {
            HeadlessComposeHost(1024, 720) {
                CompositionLocalProvider(
                    LocalSaveableStateRegistry provides rootHostState.activeSaveableRegistry,
                    LocalLifecycleOwner provides rootHostState,
                    LocalViewModelStoreOwner provides rootHostState
                ) {
                    val controller = fixedNavRef.get()!!
                    NavHost(navController = controller, startDestination = "home") {
                        composable("home") { Text("Home Screen") }
                        composable("take_mock_test/{testId}") { entry ->
                            val count by rememberSaveable { mutableStateOf(42) }
                            Text("Exam ${entry.arguments?.getString("testId")} saved=$count")
                        }
                    }
                }
            }.also {
                it.render(48_000_000L)
                it.render(64_000_000L)
            }
        }
        try {
            val texts = runOnSwingEdt { collectSemanticsTexts(fixedScene2) }
            assertTrue("Expected restored exam destination after window host swap, got $texts", texts.any { it.contains("Exam t1 saved=42") })
            assertEquals(
                Lifecycle.State.RESUMED,
                runOnSwingEdt { fixedNavRef.get()!!.currentBackStackEntry?.lifecycle?.currentState }
            )
        } finally {
            runOnSwingEdt {
                fixedScene2.close()
                rootHostState.dispose()
            }
        }
    }

    @Test
    fun `mock test list Start Exam Resume Exam and View Solutions survive borderless window swaps without crashing`() = runBlocking {
        val dbFile = File(tempFolder.root, "mock_test_ui_flow.db")
        val repo = DesktopOpenEDRepository(dbFile.absolutePath)
        val engine = createTestAiEngine(repo)

        val path = StudyPathEntity(
            id = "path-ui",
            title = "Cloud DevOps",
            topic = "Cloud DevOps",
            userLevel = "INTERMEDIATE",
            learningGoalsJson = "[]"
        )
        val module = ModuleEntity("mod-ui", "path-ui", "Reliability", 0, "SLIs & SLOs")
        val chapter = ChapterEntity("chap-ui", "mod-ui", "path-ui", "SLI Formulas", 0)
        repo.saveStudyPathWithModules(path, listOf(module to listOf(chapter)))

        suspend fun seedTest(id: String, title: String, status: MockTestStatus, score: Int = 0, answered: Int = 0) {
            val test = MockTestEntity(
                id = id,
                pathId = "path-ui",
                title = title,
                examCategory = ExamCategory.CERTIFICATION,
                targetExamName = "DevOps Cert",
                totalQuestions = 2,
                timeLimitMinutes = 15,
                status = status,
                score = score,
                totalCorrect = if (status == MockTestStatus.COMPLETED) 1 else 0,
                totalAnswered = answered,
                timeSpentSeconds = if (status == MockTestStatus.NOT_STARTED) 0 else 45,
                completedAt = if (status == MockTestStatus.COMPLETED) System.currentTimeMillis() else 0L
            )
            val q1 = MockTestQuestionEntity(
                id = "$id-q1",
                testId = id,
                questionIndex = 0,
                topic = "SLIs",
                questionText = "Which formula computes availability SLI?",
                optionsJson = MockTestQuestionEntity.createOptionsJson(listOf("Non-5xx / Total valid", "200 / Total", "100 / Total", "Errors / 200")),
                correctOptionIndex = 0,
                userSelectedOption = if (status == MockTestStatus.NOT_STARTED) -1 else 0,
                userSelectedAnswers = if (status == MockTestStatus.NOT_STARTED) emptyList() else listOf("Non-5xx / Total valid"),
                explanation = "Standard availability excludes 5xx server failures.",
                questionType = QuestionType.SINGLE_CHOICE,
                correctAnswers = listOf("Non-5xx / Total valid")
            )
            val q2 = MockTestQuestionEntity(
                id = "$id-q2",
                testId = id,
                questionIndex = 1,
                topic = "SLOs",
                questionText = "What backs error budgets?",
                optionsJson = MockTestQuestionEntity.createOptionsJson(listOf("100% minus SLO", "0%", "Latency p50", "None")),
                correctOptionIndex = 0,
                userSelectedOption = if (status == MockTestStatus.COMPLETED) 1 else -1,
                userSelectedAnswers = if (status == MockTestStatus.COMPLETED) listOf("0%") else emptyList(),
                explanation = "Error budget equals 100% minus the SLO target.",
                questionType = QuestionType.SINGLE_CHOICE,
                correctAnswers = listOf("100% minus SLO")
            )
            repo.saveMockTestWithQuestions(test, listOf(q1, q2))
        }

        seedTest("mt-done", "Completed Exam", MockTestStatus.COMPLETED, score = 50, answered = 2)
        seedTest("mt-resume", "In Progress Exam", MockTestStatus.IN_PROGRESS, answered = 1)
        seedTest("mt-start", "Fresh Exam", MockTestStatus.NOT_STARTED, answered = 0)
        repo.recordMockTestAttempt(
            MockTestAttemptEntity(
                id = "att-0",
                testId = "mt-done",
                pathId = "path-ui",
                title = "Baseline Exam",
                examCategory = ExamCategory.CERTIFICATION.name,
                scorePercentage = 40,
                rawMarks = 0.8f,
                maxMarks = 2f,
                totalQuestions = 2,
                totalCorrect = 1,
                totalAnswered = 2,
                timeSpentSeconds = 60,
                topicBreakdownJson = MockTestAttemptEntity.encodeTopicBreakdown(
                    listOf(
                        org.opened.app.core.database.entity.TopicAttemptStats("SLIs", 1, 1, 30, 0),
                        org.opened.app.core.database.entity.TopicAttemptStats("SLOs", 0, 1, 30, 0)
                    )
                ),
                completedAt = System.currentTimeMillis() - 3_600_000L
            )
        )
        repo.recordMockTestAttempt(
            MockTestAttemptEntity(
                id = "att-1",
                testId = "mt-done",
                pathId = "path-ui",
                title = "Completed Exam",
                examCategory = ExamCategory.CERTIFICATION.name,
                scorePercentage = 50,
                rawMarks = 1f,
                maxMarks = 2f,
                totalQuestions = 2,
                totalCorrect = 1,
                totalAnswered = 2,
                timeSpentSeconds = 45,
                topicBreakdownJson = MockTestAttemptEntity.encodeTopicBreakdown(
                    listOf(
                        org.opened.app.core.database.entity.TopicAttemptStats("SLIs", 1, 1, 20, 0),
                        org.opened.app.core.database.entity.TopicAttemptStats("SLOs", 0, 1, 25, 0)
                    )
                ),
                completedAt = System.currentTimeMillis()
            )
        )

        val testVmFactory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: KClass<T>, extras: CreationExtras): T {
                return when (modelClass) {
                    MockTestListViewModel::class -> MockTestListViewModel(repo, engine) as T
                    TakeMockTestViewModel::class -> TakeMockTestViewModel(repo, engine) as T
                    MockTestResultViewModel::class -> MockTestResultViewModel(repo, engine) as T
                    else -> throw IllegalArgumentException("Unexpected ViewModel class: ${modelClass.qualifiedName}")
                }
            }
        }

        val rootHostState = runOnSwingEdt { DesktopRootHostState() }
        val fullscreenCoordinator = DesktopWindowFullscreenCoordinator(mode = DesktopFullscreenMode.BORDERLESS_WINDOW)
        var navController: NavHostController? = null
        var transitioning = false
        var activeScene: HeadlessComposeHost? = null
        var frameClockNanos = 0L

        fun renderHostScene(isBorderlessHost: Boolean): HeadlessComposeHost {
            val layoutController = DesktopLayoutController(
                examDefaultFullscreen = true,
                isWindowFullscreen = isBorderlessHost,
                isWindowHostTransitioning = { transitioning },
                onSetWindowFullscreen = {}
            )
            return HeadlessComposeHost(1280, 820) {
                DesktopOpenEDTheme(
                    themeMode = if (isBorderlessHost) DesktopThemeMode.ZEN_DARK else DesktopThemeMode.MODERN_DARK,
                    borderlessOverride = isBorderlessHost
                ) {
                    CompositionLocalProvider(
                        LocalSaveableStateRegistry provides rootHostState.activeSaveableRegistry,
                        LocalLifecycleOwner provides rootHostState,
                        LocalViewModelStoreOwner provides rootHostState,
                        LocalDesktopLayoutController provides layoutController,
                        LocalOpenEdViewModelFactory provides testVmFactory
                    ) {
                        val controller = navController ?: rememberNavController().also { navController = it }
                        Box(modifier = Modifier.fillMaxSize()) {
                            NavHost(navController = controller, startDestination = "mock_tests/") {
                                composable("mock_tests/") {
                                    DesktopMockTestListScreen(
                                        pathId = "",
                                        onNavigateBack = null,
                                        onTakeTest = { testId ->
                                            controller.navigate(Screen.TakeMockTest.createRoute(testId))
                                        },
                                        onViewResult = { testId ->
                                            controller.navigate(Screen.MockTestResult.createRoute(testId))
                                        }
                                    )
                                }
                                composable(
                                    route = Screen.TakeMockTest.route,
                                    arguments = listOf(navArgument("testId") { type = NavType.StringType })
                                ) { entry ->
                                    val testId = entry.arguments?.getString("testId").orEmpty()
                                    DesktopTakeMockTestScreen(
                                        testId = testId,
                                        onNavigateBack = { controller.popBackStack() },
                                        onTestSubmitted = { completedId ->
                                            controller.navigate(Screen.MockTestResult.createRoute(completedId)) {
                                                popUpTo(Screen.TakeMockTest.route) { inclusive = true }
                                            }
                                        }
                                    )
                                }
                                composable(
                                    route = Screen.MockTestResult.route,
                                    arguments = listOf(navArgument("testId") { type = NavType.StringType })
                                ) { entry ->
                                    val testId = entry.arguments?.getString("testId").orEmpty()
                                    DesktopMockTestResultScreen(
                                        testId = testId,
                                        onNavigateBack = { controller.popBackStack() },
                                        onRetakeTest = { retakeId ->
                                            controller.navigate(Screen.TakeMockTest.createRoute(retakeId)) {
                                                popUpTo(Screen.MockTestResult.route) { inclusive = true }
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

        fun pumpUntil(maxFrames: Int = 50, predicate: (List<String>) -> Boolean) {
            repeat(maxFrames) {
                var matched = false
                runOnSwingEdt {
                    frameClockNanos += 16_000_000L
                    activeScene!!.render(frameClockNanos)
                    matched = predicate(collectSemanticsTexts(activeScene!!))
                }
                if (matched) return
                Thread.sleep(20)
            }
            val finalTexts = runOnSwingEdt { collectSemanticsTexts(activeScene!!) }
            throw AssertionError("Timed out waiting for UI state. Visible semantics texts: $finalTexts")
        }

        fun swapWindowHost(enteringExam: Boolean) {
            fullscreenCoordinator.onExamRouteStateChanged(
                isTakingExam = enteringExam,
                examDefaultFullscreen = true,
                currentPlacement = WindowPlacement.Floating
            )
            val borderless = fullscreenCoordinator.usesBorderlessWindow
            runOnSwingEdt {
                transitioning = true
                rootHostState.snapshotSaveableState()
                activeScene?.close()
                activeScene = renderHostScene(isBorderlessHost = borderless)
                frameClockNanos += 16_000_000L
                activeScene!!.render(frameClockNanos)
                transitioning = false
            }
        }

        try {
            runOnSwingEdt {
                activeScene = renderHostScene(isBorderlessHost = false)
            }
            pumpUntil { texts -> texts.any { it.contains("Cloud DevOps") } }
            runOnSwingEdt { clickSemanticsNode(activeScene!!) { it == "Cloud DevOps" } }
            pumpUntil { texts ->
                texts.contains("View Solutions") && texts.contains("Start Exam") && texts.contains("Resume Exam")
            }

            // 1. Click "View Solutions" on completed exam (regular window, no swap)
            runOnSwingEdt { clickSemanticsNode(activeScene!!) { it == "View Solutions" } }
            pumpUntil { texts -> texts.contains("Exam Results") && texts.contains("FINAL SCORE") && texts.contains("50%") }

            // Return to Exam Prep list and expand group again
            runOnSwingEdt { navController!!.popBackStack() }
            pumpUntil { texts -> texts.any { it.contains("Cloud DevOps") } }
            if (!runOnSwingEdt { collectSemanticsTexts(activeScene!!).contains("Start Exam") }) {
                runOnSwingEdt { clickSemanticsNode(activeScene!!) { it == "Cloud DevOps" } }
                pumpUntil { texts -> texts.contains("Start Exam") && texts.contains("Resume Exam") }
            }

            // 2. Click "Start Exam" -> triggers decorated -> borderless window swap
            runOnSwingEdt { clickSemanticsNode(activeScene!!) { it == "Start Exam" } }
            pumpUntil { navController?.currentBackStackEntry?.destination?.route?.startsWith("take_mock_test") == true }
            swapWindowHost(enteringExam = true)
            pumpUntil { texts -> texts.contains("Finish & Submit") && texts.any { it.startsWith("Q1 / 2") } }
            assertEquals(Lifecycle.State.RESUMED, runOnSwingEdt { navController!!.currentBackStackEntry?.lifecycle?.currentState })

            // Exit back -> triggers borderless -> decorated window swap
            runOnSwingEdt { navController!!.popBackStack() }
            swapWindowHost(enteringExam = false)
            pumpUntil { texts -> texts.any { it.contains("Cloud DevOps") } }
            if (!runOnSwingEdt { collectSemanticsTexts(activeScene!!).contains("Resume Exam") }) {
                runOnSwingEdt { clickSemanticsNode(activeScene!!) { it == "Cloud DevOps" } }
                pumpUntil { texts -> texts.contains("Resume Exam") }
            }

            // 3. Click "Resume Exam" -> triggers decorated -> borderless window swap, then submit -> results swap back
            runOnSwingEdt { clickSemanticsNode(activeScene!!) { it == "Resume Exam" } }
            pumpUntil { navController?.currentBackStackEntry?.destination?.route?.startsWith("take_mock_test") == true }
            swapWindowHost(enteringExam = true)
            pumpUntil { texts -> texts.contains("Finish & Submit") && texts.any { it.startsWith("Q1 / 2") } }

            runOnSwingEdt { clickSemanticsNode(activeScene!!) { it == "Finish & Submit" } }
            pumpUntil { texts -> texts.contains("Submit Mock Exam?") }
            runOnSwingEdt { clickLastSemanticsNode(activeScene!!) { it == "Submit" } }
            pumpUntil { navController?.currentBackStackEntry?.destination?.route?.startsWith("mock_test_result") == true }
            swapWindowHost(enteringExam = false)
            pumpUntil { texts -> texts.contains("Exam Results") && texts.contains("FINAL SCORE") }
        } finally {
            runOnSwingEdt {
                activeScene?.close()
                rootHostState.dispose()
            }
        }
    }

    @Test
    fun `mock test exam and result screens provide working text size increase and reset controls`() = runBlocking {
        val dbFile = File(tempFolder.root, "mock_test_font_scale.db")
        val repo = DesktopOpenEDRepository(dbFile.absolutePath)
        val engine = createTestAiEngine(repo)

        val path = StudyPathEntity("path-zoom", "Networking", "TCP/IP", "INTERMEDIATE", "[]")
        repo.saveStudyPath(path)

        val exam = MockTestEntity(
            id = "test-zoom",
            pathId = "path-zoom",
            title = "TCP Exam",
            examCategory = ExamCategory.UNIVERSITY,
            targetExamName = "CS 441",
            totalQuestions = 1,
            timeLimitMinutes = 10,
            status = MockTestStatus.NOT_STARTED
        )
        val q = MockTestQuestionEntity(
            id = "qz-1",
            testId = "test-zoom",
            questionIndex = 0,
            topic = "TCP",
            questionText = "Which flag initiates a TCP handshake?",
            optionsJson = MockTestQuestionEntity.createOptionsJson(listOf("SYN", "FIN", "RST", "PSH")),
            correctOptionIndex = 0,
            explanation = "SYN initiates the three-way handshake."
        )
        repo.saveMockTestWithQuestions(exam, listOf(q))

        val vmFactory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: KClass<T>, extras: CreationExtras): T {
                return when (modelClass) {
                    TakeMockTestViewModel::class -> TakeMockTestViewModel(repo, engine) as T
                    MockTestResultViewModel::class -> MockTestResultViewModel(repo, engine) as T
                    else -> throw IllegalArgumentException("Unexpected ViewModel: ${modelClass.qualifiedName}")
                }
            }
        }

        val rootHostState = runOnSwingEdt { DesktopRootHostState() }
        var frameClock = 0L
        var navController: NavHostController? = null
        var examScaleState = androidx.compose.runtime.mutableStateOf(1.0f)
        lateinit var scene: HeadlessComposeHost

        fun pumpUntil(maxFrames: Int = 50, predicate: (List<String>) -> Boolean) {
            repeat(maxFrames) {
                var ok = false
                runOnSwingEdt {
                    frameClock += 16_000_000L
                    scene.render(frameClock)
                    ok = predicate(collectSemanticsTexts(scene))
                }
                if (ok) return
                Thread.sleep(20)
            }
            val visible = runOnSwingEdt { collectSemanticsTexts(scene) }
            throw AssertionError("Timed out waiting for mock test font scale UI; visible=$visible")
        }

        runOnSwingEdt {
            scene = HeadlessComposeHost(1280, 820) {
                val scale by examScaleState
                val controllerLayout = DesktopLayoutController(
                    examFontScale = scale,
                    onSetExamFontScale = { examScaleState.value = it }
                )
                DesktopOpenEDTheme(themeMode = DesktopThemeMode.MODERN_DARK) {
                    CompositionLocalProvider(
                        LocalSaveableStateRegistry provides rootHostState.activeSaveableRegistry,
                        LocalLifecycleOwner provides rootHostState,
                        LocalViewModelStoreOwner provides rootHostState,
                        LocalDesktopLayoutController provides controllerLayout,
                        LocalOpenEdViewModelFactory provides vmFactory
                    ) {
                        val nav = rememberNavController().also { navController = it }
                        NavHost(navController = nav, startDestination = Screen.TakeMockTest.createRoute("test-zoom")) {
                            composable(Screen.TakeMockTest.route) { entry ->
                                DesktopTakeMockTestScreen(
                                    testId = entry.arguments?.getString("testId").orEmpty(),
                                    onNavigateBack = {},
                                    onTestSubmitted = { id ->
                                        nav.navigate(Screen.MockTestResult.createRoute(id)) {
                                            popUpTo(Screen.TakeMockTest.route) { inclusive = true }
                                        }
                                    }
                                )
                            }
                            composable(Screen.MockTestResult.route) { entry ->
                                DesktopMockTestResultScreen(
                                    testId = entry.arguments?.getString("testId").orEmpty(),
                                    onNavigateBack = {},
                                    onRetakeTest = {}
                                )
                            }
                        }
                    }
                }
            }
        }

        try {
            pumpUntil { texts -> texts.contains("Aa 100%") && texts.any { it.contains("TCP handshake") } }
            runOnSwingEdt { clickSemanticsNode(scene) { it == "Aa 100%" } }
            pumpUntil { texts -> texts.contains("Exam Text Size") && texts.contains("A+") && texts.contains("200%") }

            runOnSwingEdt { clickSemanticsNode(scene) { it == "A+" } }
            pumpUntil { texts -> texts.contains("Aa 115%") }
            assertEquals(1.15f, examScaleState.value, 0.001f)

            runOnSwingEdt { clickSemanticsNode(scene) { it == "175%" } }
            pumpUntil { texts -> texts.contains("Aa 175%") }
            assertEquals(1.75f, examScaleState.value, 0.001f)

            // Submit exam and verify results screen also displays and updates text size control
            runOnSwingEdt { clickSemanticsNode(scene) { it == "Finish & Submit" } }
            pumpUntil { texts -> texts.contains("Submit Mock Exam?") }
            runOnSwingEdt { clickLastSemanticsNode(scene) { it == "Submit" } }
            pumpUntil { texts -> texts.contains("Exam Results") && texts.contains("Aa 175%") }

            runOnSwingEdt { clickSemanticsNode(scene) { it == "Aa 175%" } }
            pumpUntil { texts -> texts.contains("Exam Text Size") && texts.contains("Reset") }
            runOnSwingEdt { clickSemanticsNode(scene) { it == "Reset" } }
            pumpUntil { texts -> texts.contains("Aa 100%") }
            assertEquals(1.0f, examScaleState.value, 0.001f)
        } finally {
            runOnSwingEdt {
                scene.close()
                rootHostState.dispose()
            }
        }
    }

    @Test
    fun `mock test screen pause button pauses timer hides question and resumes cleanly`() = runBlocking {
        val dbFile = File(tempFolder.root, "mock_test_pause_ui.db")
        val repo = DesktopOpenEDRepository(dbFile.absolutePath)
        val engine = createTestAiEngine(repo)

        val path = StudyPathEntity("path-pause", "Networking", "OSI", "INTERMEDIATE", "[]")
        repo.saveStudyPath(path)

        val exam = MockTestEntity(
            id = "test-pause",
            pathId = "path-pause",
            title = "OSI Layers Exam",
            examCategory = ExamCategory.UNIVERSITY,
            targetExamName = "CS 441",
            totalQuestions = 1,
            timeLimitMinutes = 10,
            status = MockTestStatus.NOT_STARTED
        )
        val q = MockTestQuestionEntity(
            id = "qp-1",
            testId = "test-pause",
            questionIndex = 0,
            topic = "Transport",
            questionText = "Which protocol operates at Layer 4?",
            optionsJson = MockTestQuestionEntity.createOptionsJson(listOf("TCP", "IP", "ARP", "HTTP")),
            correctOptionIndex = 0,
            explanation = "TCP operates at the Transport layer (Layer 4)."
        )
        repo.saveMockTestWithQuestions(exam, listOf(q))

        val vmFactory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: KClass<T>, extras: CreationExtras): T {
                return when (modelClass) {
                    TakeMockTestViewModel::class -> TakeMockTestViewModel(repo, engine) as T
                    else -> throw IllegalArgumentException("Unexpected ViewModel: ${modelClass.qualifiedName}")
                }
            }
        }

        val rootHostState = runOnSwingEdt { DesktopRootHostState() }
        var frameClock = 0L
        var navigatedBack = false
        lateinit var scene: HeadlessComposeHost

        fun pumpUntil(maxFrames: Int = 50, predicate: (List<String>) -> Boolean) {
            repeat(maxFrames) {
                var ok = false
                runOnSwingEdt {
                    frameClock += 16_000_000L
                    scene.render(frameClock)
                    ok = predicate(collectSemanticsTexts(scene))
                }
                if (ok) return
                Thread.sleep(20)
            }
            val visible = runOnSwingEdt { collectSemanticsTexts(scene) }
            throw AssertionError("Timed out waiting for mock test pause UI; visible=$visible")
        }

        runOnSwingEdt {
            scene = HeadlessComposeHost(1280, 820) {
                val controllerLayout = DesktopLayoutController()
                DesktopOpenEDTheme(themeMode = DesktopThemeMode.MODERN_DARK) {
                    CompositionLocalProvider(
                        LocalSaveableStateRegistry provides rootHostState.activeSaveableRegistry,
                        LocalLifecycleOwner provides rootHostState,
                        LocalViewModelStoreOwner provides rootHostState,
                        LocalDesktopLayoutController provides controllerLayout,
                        LocalOpenEdViewModelFactory provides vmFactory
                    ) {
                        val nav = rememberNavController()
                        NavHost(navController = nav, startDestination = Screen.TakeMockTest.createRoute("test-pause")) {
                            composable(Screen.TakeMockTest.route) { entry ->
                                DesktopTakeMockTestScreen(
                                    testId = entry.arguments?.getString("testId").orEmpty(),
                                    onNavigateBack = { navigatedBack = true },
                                    onTestSubmitted = {}
                                )
                            }
                        }
                    }
                }
            }
        }

        try {
            pumpUntil { texts ->
                texts.contains("Pause") && texts.any { it.contains("Which protocol operates at Layer 4?") }
            }

            // Click Pause button in top bar
            runOnSwingEdt { clickSemanticsNode(scene) { it == "Pause" } }
            pumpUntil { texts ->
                texts.contains("Exam Paused") &&
                    texts.contains("Resume Exam") &&
                    texts.contains("Save & Exit") &&
                    texts.contains("Resume") &&
                    texts.any { it.startsWith("Paused • ") } &&
                    texts.none { it.contains("Which protocol operates at Layer 4?") }
            }

            // Resume via the overlay primary action
            runOnSwingEdt { clickSemanticsNode(scene) { it == "Resume Exam" } }
            pumpUntil { texts ->
                texts.contains("Pause") &&
                    texts.none { it.contains("Exam Paused") } &&
                    texts.any { it.contains("Which protocol operates at Layer 4?") }
            }

            // Pause again and click Save & Exit
            runOnSwingEdt { clickSemanticsNode(scene) { it == "Pause" } }
            pumpUntil { texts -> texts.contains("Save & Exit") }
            runOnSwingEdt { clickSemanticsNode(scene) { it == "Save & Exit" } }

            withTimeout(5000L) {
                while (!navigatedBack) {
                    delay(20L)
                }
            }
            assertEquals(MockTestStatus.IN_PROGRESS, repo.getMockTestById("test-pause")?.status)
        } finally {
            runOnSwingEdt {
                scene.close()
                rootHostState.dispose()
            }
        }
    }

    @OptIn(InternalComposeUiApi::class)
    private class HeadlessComposeHost(
        width: Int = 1280,
        height: Int = 820,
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

    private fun clickLastSemanticsNode(scene: HeadlessComposeHost, predicate: (String) -> Boolean) {
        val target = findClickableSemanticsNodes(scene, predicate).lastOrNull()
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
                    node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { predicate(it.text) }
            }
        }
    }

    private fun createTestAiEngine(repo: DesktopOpenEDRepository): AiLearningEngine {
        val prefs = InMemoryPrefsStore()
        val keyStore = InMemoryApiKeyStore()
        val registry = AiCapabilityRegistry(null, null, null, null, TokenUsageTracker())
        val client = MultiAiClient(registry, keyStore, prefs)
        return AiLearningEngine(client, repo, prefs)
    }

    private class InMemoryPrefsStore : UserPreferencesStore {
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

    private class InMemoryApiKeyStore : ApiKeyStore {
        override val activeApiKey: StateFlow<String?> = MutableStateFlow(null)
        override val activeModel: StateFlow<String> = MutableStateFlow("gemini-3.8-flash")
        override fun warmUp() {}
        override fun getApiKeyForProvider(provider: AiProvider): String? = null
        override fun saveApiKeyForProvider(provider: AiProvider, apiKey: String) {}
        override fun clearApiKeyForProvider(provider: AiProvider) {}
        override fun hasApiKeyForProvider(provider: AiProvider): Boolean = false
        override fun getModelForProvider(provider: AiProvider): String = ""
        override fun saveModelForProvider(provider: AiProvider, model: String) {}
        override fun getCustomBaseUrl(): String = ""
        override fun saveCustomBaseUrl(url: String) {}
        override fun getApiKey(): String? = null
        override fun saveApiKey(apiKey: String) {}
        override fun clearApiKey() {}
        override fun hasApiKey(): Boolean = false
    }
}
