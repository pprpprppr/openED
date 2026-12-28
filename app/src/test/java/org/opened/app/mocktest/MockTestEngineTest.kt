package org.opened.app.mocktest

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.opened.app.ui.mocktest.MockTestPatternDraft
import org.opened.app.ui.mocktest.NegativePenaltyMode
import org.opened.app.ui.mocktest.SectionMarkingOverride
import org.opened.app.ui.mocktest.computeBreakEvenGuessPercent
import org.opened.app.ui.mocktest.detectPenaltyMode
import org.opened.app.ui.mocktest.draftFromExamPatternPreset
import org.opened.app.ui.mocktest.filterDecimalMarkInput
import org.opened.app.ui.mocktest.formatBreakEvenGuessRule
import org.opened.app.ui.mocktest.formatExamMarksShort
import org.opened.app.ui.mocktest.formatPatternDraftSummary
import org.opened.app.ui.mocktest.parseNonNegativeMarkInput
import org.opened.app.ui.mocktest.parsePositiveMarkInput
import org.opened.app.ui.mocktest.resolveEffectiveExamPattern
import org.opened.app.ui.mocktest.resolveNegativeMarks
import org.junit.Test
import org.opened.app.core.ai.AiLearningEngine
import org.opened.app.core.ai.AiProvider
import org.opened.app.core.ai.GeminiApiException
import org.opened.app.core.ai.GenerationProgress
import org.opened.app.core.ai.JsonRepairer
import org.opened.app.core.ai.MockTestBatchPlanner
import org.opened.app.core.ai.MockTestBatchResponse
import org.opened.app.core.ai.MockTestQuestionItem
import org.opened.app.core.ai.MultiAiClient
import org.opened.app.core.ai.Prompts
import org.opened.app.core.ai.SyllabusChapterItem
import org.opened.app.core.ai.SyllabusModuleItem
import org.opened.app.core.ai.SyllabusResponse
import org.opened.app.core.ai.provider.AiCapabilityRegistry
import org.opened.app.core.ai.provider.AiCompletionResponse
import org.opened.app.core.ai.provider.AiProviderAdapter
import org.opened.app.core.ai.provider.BackoffRetry
import org.opened.app.core.ai.provider.ConnectionTestResult
import org.opened.app.core.ai.provider.ModelCapability
import org.opened.app.core.ai.provider.NonRetryableHttpException
import org.opened.app.core.ai.provider.OllamaCompatibleProvider
import org.opened.app.core.ai.provider.TokenUsageTracker
import org.opened.app.ui.mocktest.MockTestListViewModel
import org.opened.app.core.database.entity.ChapterEntity
import org.opened.app.core.database.entity.ChapterQaEntity
import org.opened.app.core.database.entity.ChapterRevisionEntity
import org.opened.app.core.database.entity.DocumentChunkEntity
import org.opened.app.core.database.entity.DocumentEntity
import org.opened.app.core.database.entity.ExamCategory
import org.opened.app.core.database.entity.LearningObjectiveEntity
import org.opened.app.core.database.entity.MasteryQuizEntity
import org.opened.app.core.database.entity.MistakeRecordEntity
import org.opened.app.core.database.entity.MockTestEntity
import org.opened.app.core.database.entity.MockTestQuestionEntity
import org.opened.app.core.database.entity.MockTestStatus
import org.opened.app.core.database.entity.ModuleEntity
import org.opened.app.core.database.entity.RemedialLessonEntity
import org.opened.app.core.database.entity.StudyPathEntity
import org.opened.app.core.database.entity.SyncTombstoneEntity
import org.opened.app.core.database.model.ChapterLinkNode
import org.opened.app.core.database.model.ChapterStatus
import org.opened.app.core.database.model.ChapterWithDetails
import org.opened.app.core.database.model.MockTestWithQuestions
import org.opened.app.core.database.model.ModuleWithChapters
import org.opened.app.core.database.model.SearchResultItem
import org.opened.app.core.database.model.StudyPathSummary
import org.opened.app.core.database.model.StudyPathWithModules
import org.opened.app.core.database.model.findMatchingPath
import org.opened.app.core.database.model.resolvePromotedCourseLevel
import org.opened.app.core.database.model.toSummary
import org.opened.app.core.datastore.UserPreferences
import org.opened.app.core.drive.BackupBundle
import org.opened.app.core.platform.ApiKeyStore
import org.opened.app.core.platform.UserPreferencesStore
import org.opened.app.domain.repository.OpenEDRepository
import org.opened.app.ui.home.HomeViewModel
import org.opened.app.ui.mocktest.MockTestResultUiState
import org.opened.app.ui.mocktest.ResultFilter
import org.opened.app.ui.mocktest.TakeMockTestViewModel
import org.opened.app.core.database.Converters

class MockTestEngineTest {

    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        allowTrailingComma = true
        coerceInputValues = true
    }

    @Test
    fun testExamCategories_haveValidProperties() {
        val entrance = ExamCategory.ENTRANCE
        assertTrue(entrance.displayName.contains("Entrance"))
        assertEquals(2.0f, entrance.defaultTimePerQuestionMinutes)

        val competitive = ExamCategory.COMPETITIVE
        assertTrue(competitive.displayName.contains("Competitive"))
        assertEquals(1.5f, competitive.defaultTimePerQuestionMinutes)

        val certification = ExamCategory.CERTIFICATION
        assertTrue(certification.displayName.contains("Certification"))
        assertEquals(1.5f, certification.defaultTimePerQuestionMinutes)

        val university = ExamCategory.UNIVERSITY
        assertTrue(university.displayName.contains("University"))
        assertEquals(2.0f, university.defaultTimePerQuestionMinutes)

        val general = ExamCategory.GENERAL
        assertEquals(1.5f, general.defaultTimePerQuestionMinutes)
    }

    @Test
    fun testMockTestBatchPrompt_containsCategoryGuidelines() {
        // Entrance Exam
        val entrancePrompt = Prompts.examMockTestBatchPrompt(
            courseTitle = "Classical Mechanics",
            courseTopic = "Physics",
            examCategory = "ENTRANCE",
            targetExamName = "JEE Advanced",
            batchTopicsSummary = "Module 1: Rotational Dynamics",
            batchNumber = 1,
            totalBatches = 3,
            questionCount = 10,
            startQuestionNumber = 1
        )
        assertTrue(entrancePrompt.contains("ENTRANCE EXAM RIGOR"))
        assertTrue(entrancePrompt.contains("JEE Advanced"))
        assertTrue(entrancePrompt.contains("LaTeX"))
        assertTrue(entrancePrompt.contains("BATCH 1 OF 3"))
        assertTrue(entrancePrompt.contains("Question 1 to 10"))

        // Competitive Exam
        val competitivePrompt = Prompts.examMockTestBatchPrompt(
            courseTitle = "Indian Polity",
            courseTopic = "Constitutional Law",
            examCategory = "COMPETITIVE",
            targetExamName = "UPSC Prelims Paper 1",
            batchTopicsSummary = "Module 2: Fundamental Rights",
            batchNumber = 2,
            totalBatches = 5,
            questionCount = 10,
            startQuestionNumber = 11
        )
        assertTrue(competitivePrompt.contains("COMPETITIVE CIVIL SERVICES"))
        assertTrue(competitivePrompt.contains("multi-statement"))
        assertTrue(competitivePrompt.contains("Assertion-Reason"))
        assertTrue(competitivePrompt.contains("Question 11 to 20"))

        // Certification Exam
        val certPrompt = Prompts.examMockTestBatchPrompt(
            courseTitle = "AWS Cloud Architecture",
            courseTopic = "Cloud Computing",
            examCategory = "CERTIFICATION",
            targetExamName = "AWS Solutions Architect Associate",
            batchTopicsSummary = "Module 3: VPC Networking & IAM",
            batchNumber = 3,
            totalBatches = 3,
            questionCount = 5,
            startQuestionNumber = 21
        )
        assertTrue(certPrompt.contains("INDUSTRY PROFESSIONAL CERTIFICATION"))
        assertTrue(certPrompt.contains("enterprise production scenarios"))
        assertTrue(certPrompt.contains("Question 21 to 25"))
    }

    @Test
    fun testBatchCalculationLogic_handlesVariousQuestionCounts() {
        fun calculateBatches(totalQuestions: Int, batchSize: Int = 10): List<Int> {
            val totalBatches = ((totalQuestions + batchSize - 1) / batchSize).coerceAtLeast(1)
            val batches = mutableListOf<Int>()
            var remaining = totalQuestions
            for (i in 0 until totalBatches) {
                val count = if (remaining >= batchSize) batchSize else remaining
                if (count > 0) batches.add(count)
                remaining -= count
            }
            return batches
        }

        assertEquals(listOf(10), calculateBatches(10))
        assertEquals(listOf(10, 10, 5), calculateBatches(25))
        assertEquals(listOf(10, 10, 10, 10, 10), calculateBatches(50))
        assertEquals(10, calculateBatches(100).size)
        assertEquals(100, calculateBatches(100).sum())
    }

    @Test
    fun testDynamicBatchCalculation_speedsUpGeneration() {
        fun calculateDynamicBatches(totalQuestions: Int): List<Int> {
            val batchSize = when {
                totalQuestions <= 15 -> totalQuestions
                totalQuestions <= 30 -> 15
                else -> 20
            }
            val totalBatches = ((totalQuestions + batchSize - 1) / batchSize).coerceAtLeast(1)
            val batches = mutableListOf<Int>()
            var remaining = totalQuestions
            for (i in 0 until totalBatches) {
                val count = if (remaining >= batchSize) batchSize else remaining
                if (count > 0) batches.add(count)
                remaining -= count
            }
            return batches
        }

        // <= 15: single batch (1 round trip instead of 2)
        assertEquals(listOf(5), calculateDynamicBatches(5))
        assertEquals(listOf(10), calculateDynamicBatches(10))
        assertEquals(listOf(15), calculateDynamicBatches(15))

        // <= 30: 15-question batches (2 round trips for 20/25/30 instead of 3)
        assertEquals(listOf(15, 5), calculateDynamicBatches(20))
        assertEquals(listOf(15, 10), calculateDynamicBatches(25))
        assertEquals(listOf(15, 15), calculateDynamicBatches(30))

        // > 30: 20-question batches (e.g. 50 questions is 3 batches: 20, 20, 10 instead of 5 batches)
        assertEquals(listOf(20, 20, 10), calculateDynamicBatches(50))
        assertEquals(5, calculateDynamicBatches(100).size) // 5 batches instead of 10
    }

    @Test
    fun testMockTestBatchResponse_serializationAndCleanJson() {
        val rawJson = """
        ```json
        {
          "questions": [
            {
              "topic": "Newtonian Gravity",
              "question": "What is the gravitational force between two masses at distance ${'$'}r${'$'}?",
              "options": [
                "${'$'}G \\frac{m_1 m_2}{r^2}${'$'}",
                "${'$'}G \\frac{m_1 m_2}{r}${'$'}",
                "${'$'}G \\frac{m_1 + m_2}{r^2}${'$'}",
                "Zero"
              ],
              "correctIndex": 0,
              "explanation": "Newton's law states ${'$'}F = G \\frac{m_1 m_2}{r^2}${'$'}. The inverse-square dependence is fundamental."
            }
          ]
        }
        ```
        """.trimIndent()

        val cleaned = JsonRepairer.cleanAndRepairJson(rawJson)
        val response = json.decodeFromString(MockTestBatchResponse.serializer(), cleaned)

        assertEquals(1, response.questions.size)
        val q = response.questions[0]
        assertEquals("Newtonian Gravity", q.topic)
        assertEquals(4, q.options.size)
        assertEquals(0, q.correctIndex)
        assertTrue(q.explanation.contains("Newton's law"))
    }

    @Test
    fun testMockTestQuestionEntity_optionsList_lazyParsing() {
        val options = listOf("Option 1", "Option 2", "Option 3", "Option 4")
        val optionsJson = MockTestQuestionEntity.createOptionsJson(options)

        val entity = MockTestQuestionEntity(
            id = "q-1",
            testId = "test-1",
            questionIndex = 0,
            topic = "Database Sharding",
            questionText = "Which sharding strategy prevents hot spots?",
            optionsJson = optionsJson,
            correctOptionIndex = 2,
            explanation = "Consistent hashing distributes keys evenly across virtual nodes."
        )

        assertEquals(4, entity.optionsList.size)
        assertEquals("Option 1", entity.optionsList[0])
        assertEquals("Option 3", entity.optionsList[2])
    }

    @Test
    fun testMockTestResultUiState_filteringAndTopicMastery() {
        val testEntity = MockTestEntity(
            id = "t1",
            pathId = "p1",
            title = "AWS Mock Test",
            examCategory = ExamCategory.CERTIFICATION,
            targetExamName = "AWS SAA-C03",
            totalQuestions = 4,
            timeLimitMinutes = 10,
            status = MockTestStatus.COMPLETED,
            score = 75,
            totalCorrect = 3,
            totalAnswered = 4
        )

        val questions = listOf(
            MockTestQuestionEntity("q1", "t1", 0, "Networking", "Q1?", "[]", 0, "exp1", userSelectedOption = 0), // Correct
            MockTestQuestionEntity("q2", "t1", 1, "Networking", "Q2?", "[]", 1, "exp2", userSelectedOption = 1), // Correct
            MockTestQuestionEntity("q3", "t1", 2, "Security", "Q3?", "[]", 2, "exp3", userSelectedOption = 0, isFlagged = true), // Incorrect, Flagged
            MockTestQuestionEntity("q4", "t1", 3, "Storage", "Q4?", "[]", 3, "exp4", userSelectedOption = 3) // Correct
        )

        val state = MockTestResultUiState(
            testId = "t1",
            testWithQuestions = MockTestWithQuestions(testEntity, questions),
            selectedFilter = ResultFilter.ALL
        )

        assertEquals(4, state.filteredQuestions.size)

        // Filter INCORRECT
        val incorrectState = state.copy(selectedFilter = ResultFilter.INCORRECT)
        assertEquals(1, incorrectState.filteredQuestions.size)
        assertEquals("q3", incorrectState.filteredQuestions[0].id)

        // Filter CORRECT
        val correctState = state.copy(selectedFilter = ResultFilter.CORRECT)
        assertEquals(3, correctState.filteredQuestions.size)

        // Filter FLAGGED
        val flaggedState = state.copy(selectedFilter = ResultFilter.FLAGGED)
        assertEquals(1, flaggedState.filteredQuestions.size)
        assertEquals("q3", flaggedState.filteredQuestions[0].id)

        // Topic Mastery
        val mastery = state.topicMasteryList
        assertEquals(3, mastery.size) // Networking, Security, Storage
        val securityTopic = mastery.firstOrNull { it.topic == "Security" }
        assertNotNull(securityTopic)
        assertEquals(0, securityTopic?.accuracyPercentage) // 0/1 correct

        val networkingTopic = mastery.firstOrNull { it.topic == "Networking" }
        assertNotNull(networkingTopic)
        assertEquals(100, networkingTopic?.accuracyPercentage) // 2/2 correct
    }

    @Test
    fun testParseMockTestBatchFlexible_handlesAlternateKeysAndShapes() {
        // AI returns "mockTest" key with "choices" and letter answer "B"
        val rawJson = """
            {
              "mockTest": [
                {
                  "stem": "What is the primary difference between TCP and UDP?",
                  "choices": [
                    "TCP is connectionless",
                    "TCP provides reliable delivery while UDP is best-effort",
                    "UDP uses a 3-way handshake",
                    "TCP has no flow control"
                  ],
                  "answer": "B",
                  "rationale": "TCP provides reliable, ordered byte streams via ACKs and retransmissions."
                }
              ]
            }
        """.trimIndent()

        val questions = AiLearningEngine.parseMockTestBatchFlexible(rawJson)
        assertEquals(1, questions.size)
        val q = questions[0]
        assertEquals("What is the primary difference between TCP and UDP?", q.question)
        assertEquals(4, q.options.size)
        assertEquals(1, q.correctIndex) // 'B' -> index 1
        assertTrue(q.explanation.contains("TCP provides reliable"))
    }

    @Test
    fun testParseMockTestBatchFlexible_handlesRootArray() {
        val rawJson = """
            [
              {
                "question": "Which AWS service is a managed NoSQL database?",
                "options": ["RDS", "DynamoDB", "Aurora", "Redshift"],
                "correctIndex": 1,
                "explanation": "Amazon DynamoDB is a fully managed NoSQL database service."
              }
            ]
        """.trimIndent()

        val questions = AiLearningEngine.parseMockTestBatchFlexible(rawJson)
        assertEquals(1, questions.size)
        assertEquals("DynamoDB", questions[0].options[1])
        assertEquals(1, questions[0].correctIndex)
    }

    @Test(expected = IllegalStateException::class)
    fun testParseMockTestBatchFlexible_emptyThrows() {
        val rawJson = """{ "questions": [] }"""
        AiLearningEngine.parseMockTestBatchFlexible(rawJson)
    }

    @Test
    fun testParseMockTestBatchFlexible_multiSelectWithArrayAnswers() {
        val rawJson = """
            {
              "questions": [
                {
                  "type": "MULTI_SELECT",
                  "question": "Which of the following are ACID properties in database management systems?",
                  "options": [
                    "Atomicity",
                    "Consistency",
                    "Throughput",
                    "Durability"
                  ],
                  "correctAnswers": ["Atomicity", "Consistency", "Durability"],
                  "explanation": "ACID stands for Atomicity, Consistency, Isolation, and Durability."
                },
                {
                  "type": "SINGLE_CHOICE",
                  "question": "Which protocol operates at Layer 4 of the OSI model?",
                  "options": ["IP", "TCP", "HTTP", "Ethernet"],
                  "correctIndex": 1,
                  "explanation": "TCP is a transport layer (Layer 4) protocol."
                }
              ]
            }
        """.trimIndent()

        val questions = AiLearningEngine.parseMockTestBatchFlexible(rawJson)
        assertEquals(2, questions.size)

        // Question 1: MULTI_SELECT
        val q1 = questions[0]
        assertEquals("MULTI_SELECT", q1.type)
        assertEquals(3, q1.correctAnswers.size)
        assertTrue(q1.correctAnswers.contains("Atomicity"))
        assertTrue(q1.correctAnswers.contains("Consistency"))
        assertTrue(q1.correctAnswers.contains("Durability"))

        // Question 2: SINGLE_CHOICE
        val q2 = questions[1]
        assertEquals("SINGLE_CHOICE", q2.type)
        assertEquals(1, q2.correctIndex)
    }

    @Test
    fun testMockTestQuestionEntity_exactSetEqualityGrading_multiSelect() {
        val options = listOf("Option A", "Option B", "Option C", "Option D")
        val entity = MockTestQuestionEntity(
            id = "q-1",
            testId = "test-1",
            questionIndex = 0,
            topic = "Databases",
            questionText = "Select all true statements",
            optionsJson = MockTestQuestionEntity.createOptionsJson(options),
            correctOptionIndex = 0,
            explanation = "A and C are correct.",
            questionType = org.opened.app.core.database.entity.QuestionType.MULTI_SELECT,
            correctAnswers = listOf("Option A", "Option C"),
            userSelectedAnswers = emptyList()
        )

        // Unanswered
        assertFalse(entity.isAnswered)
        assertFalse(entity.isCorrect)

        // Partial selection: only Option A selected -> incorrect
        val partialAnswer = entity.copy(userSelectedAnswers = listOf("Option A"))
        assertTrue(partialAnswer.isAnswered)
        assertFalse(partialAnswer.isCorrect)

        // Over-selection: Option A, B, and C selected -> incorrect (Option B is wrong)
        val overAnswer = entity.copy(userSelectedAnswers = listOf("Option A", "Option B", "Option C"))
        assertTrue(overAnswer.isAnswered)
        assertFalse(overAnswer.isCorrect)

        // Exact match: Option A and Option C selected -> correct!
        val exactAnswer = entity.copy(userSelectedAnswers = listOf("Option C", "Option A"))
        assertTrue(exactAnswer.isAnswered)
        assertTrue(exactAnswer.isCorrect)
        assertEquals(listOf(0, 2), exactAnswer.effectiveCorrectIndices)
        assertEquals(listOf(0, 2), exactAnswer.effectiveSelectedIndices)
    }

    @Test
    fun testMockTestQuestionEntity_exactSetEqualityGrading_singleChoice() {
        val options = listOf("Paris", "London", "Berlin", "Madrid")
        val entity = MockTestQuestionEntity(
            id = "q-2",
            testId = "test-2",
            questionIndex = 0,
            topic = "Geography",
            questionText = "Capital of France?",
            optionsJson = MockTestQuestionEntity.createOptionsJson(options),
            correctOptionIndex = 0,
            explanation = "Paris is the capital of France.",
            questionType = org.opened.app.core.database.entity.QuestionType.SINGLE_CHOICE,
            correctAnswers = listOf("Paris"),
            userSelectedAnswers = listOf("Paris")
        )

        assertTrue(entity.isAnswered)
        assertTrue(entity.isCorrect)
        assertEquals(listOf(0), entity.effectiveCorrectIndices)
        assertEquals(listOf(0), entity.effectiveSelectedIndices)

        // Wrong single choice
        val wrongAnswer = entity.copy(userSelectedAnswers = listOf("London"))
        assertTrue(wrongAnswer.isAnswered)
        assertFalse(wrongAnswer.isCorrect)

        // Exact userSelectedOption index wins for SINGLE_CHOICE even if options have case variants
        val caseVariantEntity = MockTestQuestionEntity(
            id = "q-3",
            testId = "test-3",
            questionIndex = 0,
            topic = "Logic",
            questionText = "Pick second option",
            optionsJson = MockTestQuestionEntity.createOptionsJson(listOf("True", "true")),
            correctOptionIndex = 1,
            explanation = "Second option",
            userSelectedOption = 1,
            questionType = org.opened.app.core.database.entity.QuestionType.SINGLE_CHOICE,
            correctAnswers = listOf("true"),
            userSelectedAnswers = listOf("true")
        )
        assertEquals(listOf(1), caseVariantEntity.effectiveSelectedIndices)
    }

    @Test
    fun testGenerateMockTestCustomPrompt_containsTopicCategoryAndDirectives() {
        val prompt = Prompts.generateMockTestCustomPrompt(
            topic = "Quantum Chromatography",
            examCategory = ExamCategory.ENTRANCE.displayName,
            targetExamName = "JEE Advanced",
            userNotes = "Focus on column efficiency equations and retention factors."
        )

        assertTrue(prompt.contains("Quantum Chromatography"))
        assertTrue(prompt.contains(ExamCategory.ENTRANCE.displayName))
        assertTrue(prompt.contains("TARGET OFFICIAL EXAM STANDARD: JEE Advanced"))
        assertTrue(prompt.contains("Focus on column efficiency equations and retention factors."))
        assertTrue(prompt.contains("REQUIREMENTS FOR THE GENERATED CUSTOM INSTRUCTION"))
    }

    @Test
    fun testExamMockTestBatchPrompt_withContextRetention() {
        val summary = """
PRIOR MISSED QUESTIONS (Learner scored wrong on these concepts):
- [PREVIOUSLY MISSED - TEST COMPLEMENTARY ANGLE] (Chromatography): What is the Van Deemter equation parameter A?

PRIOR TESTED QUESTIONS & TOPICS (DO NOT REPEAT):
- (Retention Theory): How does temperature alter the capacity factor k?
        """.trimIndent()

        val prompt = Prompts.examMockTestBatchPrompt(
            courseTitle = "Quantum Chromatography",
            courseTopic = "Analytical Chemistry",
            examCategory = "ENTRANCE",
            targetExamName = "JEE Advanced",
            batchTopicsSummary = "Module 2: Quantum Retention",
            batchNumber = 1,
            totalBatches = 1,
            questionCount = 10,
            startQuestionNumber = 1,
            previouslyTestedQuestionsSummary = summary
        )

        assertTrue(prompt.contains("PREVIOUSLY TESTED QUESTIONS & CONTINUITY CONTEXT"))
        assertTrue(prompt.contains("ZERO DUPLICATION"))
        assertTrue(prompt.contains("TARGET WEAK SPOTS"))
        assertTrue(prompt.contains("PROGRESSIVE COVERAGE"))
        assertTrue(prompt.contains("[PREVIOUSLY MISSED - TEST COMPLEMENTARY ANGLE]"))
        assertTrue(prompt.contains("Van Deemter"))
    }

    @Test
    fun testTopicGroupingLogic() {
        val test1 = MockTestEntity(
            id = "t1",
            pathId = "path-quantum",
            title = "Test 1",
            examCategory = ExamCategory.ENTRANCE,
            targetExamName = "JEE Advanced",
            totalQuestions = 10,
            timeLimitMinutes = 20,
            status = MockTestStatus.COMPLETED,
            score = 80
        )
        val test2 = MockTestEntity(
            id = "t2",
            pathId = "path-quantum",
            title = "Test 2",
            examCategory = ExamCategory.ENTRANCE,
            targetExamName = "JEE Advanced",
            totalQuestions = 10,
            timeLimitMinutes = 20,
            status = MockTestStatus.COMPLETED,
            score = 60
        )
        val test3 = MockTestEntity(
            id = "t3",
            pathId = "path-python",
            title = "Python Test 1",
            examCategory = ExamCategory.CERTIFICATION,
            targetExamName = "PCAP",
            totalQuestions = 15,
            timeLimitMinutes = 25,
            status = MockTestStatus.NOT_STARTED,
            score = 0
        )

        val tests = listOf(test1, test2, test3)
        val pathNames = mapOf("path-quantum" to "Quantum Chromatography", "path-python" to "Python for Data Science")

        val grouped = tests.groupBy { pathNames[it.pathId] ?: "General Practice" }

        assertEquals(2, grouped.size)
        assertEquals(2, grouped["Quantum Chromatography"]?.size)
        assertEquals(1, grouped["Python for Data Science"]?.size)

        val quantumTests = grouped["Quantum Chromatography"] ?: emptyList()
        val avgScore = quantumTests.map { it.score }.average().toInt()
        assertEquals(70, avgScore)
    }

    @Test
    fun testBatchPlanner_4096TokenCap_acrossTotals() {
        assertEquals(8, MockTestBatchPlanner.maxBatchSizeForOutputTokens(4096))

        val p10 = MockTestBatchPlanner.planBatches(10, 4096)
        assertEquals(listOf(8, 2), p10.batchSizes)
        assertEquals(10, p10.batchSizes.sum())

        val p50 = MockTestBatchPlanner.planBatches(50, 4096)
        assertEquals(listOf(8, 8, 8, 8, 8, 8, 2), p50.batchSizes)
        assertEquals(50, p50.batchSizes.sum())

        val p100 = MockTestBatchPlanner.planBatches(100, 4096)
        assertEquals(13, p100.estimatedCalls)
        assertEquals(100, p100.batchSizes.sum())
        assertTrue(p100.batchSizes.all { it <= 8 })

        val p200 = MockTestBatchPlanner.planBatches(200, 4096)
        assertEquals(25, p200.estimatedCalls)
        assertEquals(200, p200.batchSizes.sum())
        assertTrue(p200.batchSizes.all { it <= 8 })
    }

    @Test
    fun testBatchPlanner_8192TokenCap_acrossTotals() {
        assertEquals(16, MockTestBatchPlanner.maxBatchSizeForOutputTokens(8192))

        val p10 = MockTestBatchPlanner.planBatches(10, 8192)
        assertEquals(listOf(10), p10.batchSizes)

        val p50 = MockTestBatchPlanner.planBatches(50, 8192)
        assertEquals(listOf(16, 16, 16, 2), p50.batchSizes)
        assertEquals(50, p50.batchSizes.sum())

        val p100 = MockTestBatchPlanner.planBatches(100, 8192)
        assertEquals(7, p100.estimatedCalls)
        assertEquals(100, p100.batchSizes.sum())
        assertTrue(p100.batchSizes.all { it <= 16 })

        val p200 = MockTestBatchPlanner.planBatches(200, 8192)
        assertEquals(13, p200.estimatedCalls)
        assertEquals(200, p200.batchSizes.sum())
        assertTrue(p200.batchSizes.all { it <= 16 })
    }

    @Test
    fun testBatchPlanner_65536TokenCap_acrossTotals() {
        assertEquals(20, MockTestBatchPlanner.maxBatchSizeForOutputTokens(65536))

        val p10 = MockTestBatchPlanner.planBatches(10, 65536)
        assertEquals(listOf(10), p10.batchSizes)

        val p50 = MockTestBatchPlanner.planBatches(50, 65536)
        assertEquals(listOf(20, 20, 10), p50.batchSizes)

        val p100 = MockTestBatchPlanner.planBatches(100, 65536)
        assertEquals(listOf(20, 20, 20, 20, 20), p100.batchSizes)

        val p200 = MockTestBatchPlanner.planBatches(200, 65536)
        assertEquals(10, p200.estimatedCalls)
        assertEquals(200, p200.batchSizes.sum())
        assertTrue(p200.batchSizes.all { it == 20 })
    }

    @Test
    fun testBatchPlanner_unknownModelFallbackAndSettingsOverride() {
        // Unknown models fall back to conservative 8192
        val unknownResolved = MockTestBatchPlanner.resolveMaxOutputTokens(
            provider = AiProvider.OPENAI,
            model = "some-future-unknown-model"
        )
        assertEquals(8192, unknownResolved)
        assertEquals(16, MockTestBatchPlanner.maxBatchSizeForOutputTokens(unknownResolved))

        // Settings override takes precedence over reported and table limits
        val overridden = MockTestBatchPlanner.resolveMaxOutputTokens(
            provider = AiProvider.CUSTOM,
            model = "custom-llama",
            reportedMaxOutputTokens = 4096,
            userOverrideMaxOutputTokens = 16384
        )
        assertEquals(16384, overridden)
    }

    @Test
    fun testBatchPlanner_openRouterMaxCompletionTokensExtractionAndOpenAiReasoning() {
        val openRouterModel = json.parseToJsonElement(
            """{"id":"meta-llama/llama-3.3-70b","top_provider":{"max_completion_tokens":4096}}"""
        ).jsonObject
        assertEquals(4096, OllamaCompatibleProvider.extractReportedMaxOutputTokens(openRouterModel))

        val noLimitModel = json.parseToJsonElement(
            """{"id":"local-ollama-model"}"""
        ).jsonObject
        assertEquals(null, OllamaCompatibleProvider.extractReportedMaxOutputTokens(noLimitModel))

        assertTrue(MockTestBatchPlanner.isOpenAiReasoningModel("o3-mini"))
        assertTrue(MockTestBatchPlanner.isOpenAiReasoningModel("o1"))
        assertTrue(MockTestBatchPlanner.isOpenAiReasoningModel("openai/o4-mini"))
        assertFalse(MockTestBatchPlanner.isOpenAiReasoningModel("gpt-4o"))
        assertFalse(MockTestBatchPlanner.isOpenAiReasoningModel("gpt-4.1"))
    }

    @Test
    fun testTruncatedStopReason_alwaysDiscardsLastQuestionEvenIfParsed() {
        assertTrue(AiCompletionResponse.isTruncatedStopReason("MAX_TOKENS"))
        assertTrue(AiCompletionResponse.isTruncatedStopReason("max_tokens"))
        assertTrue(AiCompletionResponse.isTruncatedStopReason("length"))
        assertFalse(AiCompletionResponse.isTruncatedStopReason("STOP"))
        assertFalse(AiCompletionResponse.isTruncatedStopReason("end_turn"))

        val threeValidJson = """
            {
              "questions": [
                {
                  "topic": "T1",
                  "question": "Question one stem?",
                  "options": ["A1", "B1", "C1", "D1"],
                  "correctIndex": 0,
                  "explanation": "A1 is right."
                },
                {
                  "topic": "T2",
                  "question": "Question two stem?",
                  "options": ["A2", "B2", "C2", "D2"],
                  "correctIndex": 1,
                  "explanation": "B2 is right."
                },
                {
                  "topic": "T3",
                  "question": "Question three cut mid-thought?",
                  "options": ["A3", "B3", "C3", "D3"],
                  "correctIndex": 2,
                  "explanation": "Partially truncated explanation"
                }
              ]
            }
        """.trimIndent()

        // When stop reason indicates truncation, Q3 must be discarded even though all 3 parse cleanly
        val truncatedParsed = AiLearningEngine.parseMockTestBatchDetailed(threeValidJson, wasTruncated = true)
        assertEquals(2, truncatedParsed.questions.size)
        assertEquals("Question one stem?", truncatedParsed.questions[0].question)
        assertEquals("Question two stem?", truncatedParsed.questions[1].question)

        // When EOF truncated mid-object JSON and finishReason=length, trailing item is repaired & discarded
        val rawTruncatedJson = """
            {
              "questions": [
                {
                  "topic": "T1",
                  "question": "Complete first question?",
                  "options": ["Opt A", "Opt B", "Opt C", "Opt D"],
                  "correctIndex": 0,
                  "explanation": "Opt A is correct."
                },
                {
                  "topic": "T2",
                  "question": "Cut second question?",
                  "options": ["Partial A", "Partial B"
        """.trimIndent()
        val repairedParsed = AiLearningEngine.parseMockTestBatchDetailed(rawTruncatedJson, wasTruncated = true)
        assertEquals(1, repairedParsed.questions.size)
        assertEquals("Complete first question?", repairedParsed.questions[0].question)
    }

    @Test
    fun testValidation_rejectsMalformedQuestionsAndCountsShortfall() {
        val mixedJson = """
            {
              "questions": [
                {
                  "topic": "Valid",
                  "question": "   ",
                  "options": ["A", "B", "C", "D"],
                  "correctIndex": 0,
                  "explanation": "Blank question."
                },
                {
                  "topic": "Valid",
                  "question": "Single choice with only 3 options?",
                  "type": "SINGLE_CHOICE",
                  "options": ["A", "B", "C"],
                  "correctIndex": 0,
                  "explanation": "Needs 4 options."
                },
                {
                  "topic": "Valid",
                  "question": "Single choice with out of range index?",
                  "options": ["A", "B", "C", "D"],
                  "correctIndex": 5,
                  "explanation": "Bad index."
                },
                {
                  "topic": "Valid",
                  "question": "Multi-select answer missing from options?",
                  "type": "MULTI_SELECT",
                  "options": ["A", "B", "C", "D"],
                  "correctAnswers": ["A", "NonExistentOption"],
                  "explanation": "Bad answer text."
                },
                {
                  "topic": "Valid",
                  "question": "Missing explanation question?",
                  "options": ["A", "B", "C", "D"],
                  "correctIndex": 1,
                  "explanation": "   "
                },
                {
                  "topic": "Networking",
                  "question": "Valid single choice question?",
                  "options": ["TCP", "UDP", "ICMP", "ARP"],
                  "correctIndex": 0,
                  "explanation": "TCP provides reliable ordered delivery."
                },
                {
                  "topic": "Security",
                  "question": "Valid two-option multi-select question?",
                  "type": "MULTI_SELECT",
                  "options": ["TLS 1.3", "HTTPS"],
                  "correctAnswers": ["TLS 1.3", "HTTPS"],
                  "explanation": "Both enforce encrypted transport."
                }
              ]
            }
        """.trimIndent()

        val parsed = AiLearningEngine.parseMockTestBatchDetailed(mixedJson, wasTruncated = false)
        assertEquals(2, parsed.questions.size)
        assertEquals(5, parsed.discardedTrailingOrInvalidCount)
        assertEquals("Valid single choice question?", parsed.questions[0].question)
        assertEquals("Valid two-option multi-select question?", parsed.questions[1].question)
    }

    @Test
    fun testNormalizeQuestionStem_deduplicatesCasePunctuationAndLatex() {
        val a = AiLearningEngine.normalizeQuestionStem("What is Newton's formula ${'$'}F = ma${'$'}?")
        val b = AiLearningEngine.normalizeQuestionStem("  what IS newtons   formula  $$ F = ma $$ ! ")
        // Wait: "Newton's" -> "newton s" vs "newtons"; check punctuation/LaTeX on matching words:
        assertEquals(
            AiLearningEngine.normalizeQuestionStem("What is the formula ${'$'}F = ma${'$'}?"),
            AiLearningEngine.normalizeQuestionStem("  WHAT is the FORMULA  $$ F = ma $$ ! ")
        )
        assertEquals(a.replace("newton s", "newtons"), b)
    }

    @Test
    fun testShortfallTopUpHalvingAndAttemptBound_endToEnd() = runBlocking {
        // Case A: 16 requested at 8192 cap (1 batch of 16).
        // Call 1 returns 10 with finishReason="length" -> trailing dropped (9 kept), halves cap 16 -> 8, missing 7 -> asks 7.
        // Call 2 asks 7 -> returns 5 valid + 1 LaTeX/punct duplicate of Q1 + 1 invalid (blank explanation) -> +5 net (14 total).
        // Call 3 asks remaining 2 -> returns 2 valid -> 16/16 total.
        val askedCounts = mutableListOf<Int>()
        val responses = ArrayDeque<AiCompletionResponse>()

        fun makeQuestionJson(idx: Int, stemOverride: String? = null, badExplanation: Boolean = false): String {
            val stem = stemOverride ?: "Unique question number $idx about physics"
            val exp = if (badExplanation) "" else "Brief explanation for question $idx."
            return """{"topic":"Physics","question":"$stem","options":["O1_$idx","O2_$idx","O3_$idx","O4_$idx"],"correctIndex":0,"explanation":"$exp"}"""
        }

        // Response 1: 10 questions + truncated ("length") -> #10 dropped => 1..9 kept (9 total)
        responses.addLast(
            AiCompletionResponse(
                text = """{"questions":[${(1..10).joinToString(",") { makeQuestionJson(it) }}]}""",
                finishReason = "length"
            )
        )
        // Response 2: asks 7 -> 5 valid (10..14), 1 duplicate of #1 with LaTeX/punct variation, 1 blank explanation => 14 total
        val r2Items = listOf(
            makeQuestionJson(1, stemOverride = "  UNIQUE QUESTION NUMBER 1 ABOUT PHYSICS?! "),
            makeQuestionJson(999, badExplanation = true)
        ) + (10..14).map { makeQuestionJson(it) }
        responses.addLast(
            AiCompletionResponse(
                text = """{"questions":[${r2Items.joinToString(",")}]}""",
                finishReason = "stop"
            )
        )
        // Response 3: asks remaining 2 -> 15, 16 => 16 total
        responses.addLast(
            AiCompletionResponse(
                text = """{"questions":[${(15..16).joinToString(",") { makeQuestionJson(it) }}]}""",
                finishReason = "stop"
            )
        )

        val repo = InMemoryMockTestRepository()
        val adapter = FakeBatchMockAdapter(AiProvider.OPENAI) { prompt ->
            val match = Regex("""EXACTLY (\d+) multiple-choice""").find(prompt)
            askedCounts.add(match?.groupValues?.get(1)?.toInt() ?: -1)
            responses.removeFirst()
        }
        val engine = createEngineWithAdapter(adapter, repo, AiProvider.OPENAI, "unknown-8k-model")

        val result = engine.generateFullMockTest(
            pathId = "path-1",
            title = "Shortfall Test",
            examCategory = ExamCategory.ENTRANCE,
            targetExamName = "JEE",
            totalQuestions = 16,
            timeLimitMinutes = 30
        ).getOrThrow()

        assertEquals(listOf(16, 7, 2), askedCounts)
        assertEquals(16, result.totalQuestions)
        assertEquals(16, repo.getQuestionsForTest(result.id).size)

        // Case B: Perpetual truncation on 20-question test must halt at max 3 attempts and respect min floor 5.
        val askedCapTest = mutableListOf<Int>()
        val perpetualTruncAdapter = FakeBatchMockAdapter(AiProvider.GEMINI) { prompt ->
            val match = Regex("""EXACTLY (\d+) multiple-choice""").find(prompt)
            val n = match?.groupValues?.get(1)?.toInt() ?: -1
            askedCapTest.add(n)
            // Always return 2 items with truncation -> drops 2nd, keeps 1st unique
            val seq = askedCapTest.size
            AiCompletionResponse(
                text = """{"questions":[${makeQuestionJson(seq * 100)},${makeQuestionJson(seq * 100 + 1)}]}""",
                finishReason = "MAX_TOKENS"
            )
        }
        val repoB = InMemoryMockTestRepository()
        val engineB = createEngineWithAdapter(perpetualTruncAdapter, repoB, AiProvider.GEMINI, "gemini-3.8-flash")
        val resB = engineB.generateFullMockTest(
            pathId = "path-2",
            title = "Attempt Bound Test",
            examCategory = ExamCategory.GENERAL,
            targetExamName = "General",
            totalQuestions = 10,
            timeLimitMinutes = 20
        ).getOrThrow()

        // Planned batch = [10]; Attempt 1 asks 10 (keeps 1, halves 10->5); Attempt 2 asks min(9,5)=5 (keeps 1, halves->floor 5); Attempt 3 asks min(8,5)=5 (keeps 1); stops!
        assertEquals(listOf(10, 5, 5), askedCapTest)
        assertEquals(MockTestStatus.PARTIAL, resB.status)
        assertEquals(10, resB.totalQuestions)
        assertEquals(3, repoB.getQuestionsForTest(resB.id).size)
    }

    @Test
    fun testMockTestStatusConverters_roundTripGeneratingAndPartial() {
        val converters = Converters()
        assertEquals("GENERATING", converters.fromMockTestStatus(MockTestStatus.GENERATING))
        assertEquals(MockTestStatus.GENERATING, converters.toMockTestStatus("GENERATING"))
        assertEquals("PARTIAL", converters.fromMockTestStatus(MockTestStatus.PARTIAL))
        assertEquals(MockTestStatus.PARTIAL, converters.toMockTestStatus("PARTIAL"))
    }

    @Test
    fun testIncrementalPersistence_savesEachBatchAndMarksPartialOnLaterFailure() = runBlocking {
        fun makeQ(idx: Int): String =
            """{"topic":"Distributed","question":"Consensus question number $idx","options":["A$idx","B$idx","C$idx","D$idx"],"correctIndex":0,"explanation":"Exp $idx."}"""

        // 8192 cap => maxBatch = 16; 24 questions => batches [16, 8].
        // Use CUSTOM (concurrency=1) so Batch 1 deterministically saves before Batch 2 fails with 401.
        var callCount = 0
        val repo = InMemoryMockTestRepository()
        val adapter = FakeBatchMockAdapter(AiProvider.CUSTOM) { _ ->
            callCount++
            if (callCount == 1) {
                AiCompletionResponse(
                    text = """{"questions":[${(1..16).joinToString(",") { makeQ(it) }}]}""",
                    finishReason = "stop"
                )
            } else {
                throw java.io.IOException("Custom API error (401): unauthorized")
            }
        }
        val engine = createEngineWithAdapter(adapter, repo, AiProvider.CUSTOM, "unknown-8k")

        val genResult = engine.generateFullMockTest(
            pathId = "path-inc",
            title = "Incremental Exam",
            examCategory = ExamCategory.CERTIFICATION,
            targetExamName = "CKA",
            totalQuestions = 24,
            timeLimitMinutes = 40
        )

        assertTrue("Generation should fail on 401 batch 2", genResult.isFailure)
        val savedTest = repo.tests.values.single()
        assertEquals(MockTestStatus.PARTIAL, savedTest.status)
        assertEquals(24, savedTest.totalQuestions)
        assertEquals(16, repo.getQuestionsForTest(savedTest.id).size)
    }

    @Test
    fun testResumePartialTest_countsSavedQuestionsDedupsAndGeneratesOnlyRemainder() = runBlocking {
        fun makeQ(idx: Int, stemOverride: String? = null): String {
            val stem = stemOverride ?: "Resumed cloud question $idx"
            return """{"topic":"Cloud","question":"$stem","options":["A$idx","B$idx","C$idx","D$idx"],"correctIndex":0,"explanation":"Exp $idx."}"""
        }

        val repo = InMemoryMockTestRepository()
        val testId = "partial-test-1"
        val partialTest = MockTestEntity(
            id = testId,
            pathId = "path-res",
            title = "Partial Exam",
            examCategory = ExamCategory.CERTIFICATION,
            targetExamName = "AWS",
            totalQuestions = 16,
            timeLimitMinutes = 30,
            status = MockTestStatus.PARTIAL
        )
        val savedQuestions = (1..10).map { i ->
            MockTestQuestionEntity(
                id = "saved-$i",
                testId = testId,
                questionIndex = i - 1,
                topic = "Cloud",
                questionText = "Saved cloud question $i?",
                optionsJson = """["A","B","C","D"]""",
                correctOptionIndex = 0,
                explanation = "Saved explanation $i."
            )
        }
        repo.upsertMockTestHeader(partialTest)
        repo.appendMockTestQuestions(savedQuestions)

        val askedCounts = mutableListOf<Int>()
        var responseCall = 0
        val adapter = FakeBatchMockAdapter(AiProvider.OPENAI) { prompt ->
            val match = Regex("""EXACTLY (\d+) multiple-choice""").find(prompt)
            askedCounts.add(match?.groupValues?.get(1)?.toInt() ?: -1)
            responseCall++
            if (responseCall == 1) {
                // Attempt 1 asks for remainder 6 -> includes 1 duplicate of saved Q1 + 5 new (11..15)
                val items = listOf(makeQ(1, "  saved cloud question 1 ")) + (11..15).map { makeQ(it) }
                AiCompletionResponse(text = """{"questions":[${items.joinToString(",")}]}""", finishReason = "stop")
            } else {
                // Top-up asks for 1 missing -> 16
                AiCompletionResponse(text = """{"questions":[${makeQ(16)}]}""", finishReason = "stop")
            }
        }
        val engine = createEngineWithAdapter(adapter, repo, AiProvider.OPENAI, "unknown-8k")

        val resumedList = engine.resumeOrRegenerateExistingTest(testId, resetExisting = false).getOrThrow()

        assertEquals(listOf(6, 1), askedCounts)
        assertEquals(16, resumedList.size)
        assertEquals(16, repo.getQuestionsForTest(testId).size)
        val updatedHeader = repo.getMockTestById(testId)!!
        assertEquals(MockTestStatus.NOT_STARTED, updatedHeader.status)
        assertEquals(16, updatedHeader.totalQuestions)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun testTakeMockTestViewModel_blocksPartialOrGeneratingTestFromStarting() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            val repo = InMemoryMockTestRepository()
            val testId = "partial-vm-1"
            val partialTest = MockTestEntity(
                id = testId,
                pathId = "path-vm",
                title = "Blocked Partial Exam",
                examCategory = ExamCategory.GENERAL,
                targetExamName = "Exam",
                totalQuestions = 10,
                timeLimitMinutes = 20,
                status = MockTestStatus.PARTIAL
            )
            val partialQuestions = (1..4).map { i ->
                MockTestQuestionEntity(
                    id = "pv-$i",
                    testId = testId,
                    questionIndex = i - 1,
                    topic = "Topic",
                    questionText = "Question $i?",
                    optionsJson = """["A","B","C","D"]""",
                    correctOptionIndex = 0,
                    explanation = "Exp $i."
                )
            }
            repo.upsertMockTestHeader(partialTest)
            repo.appendMockTestQuestions(partialQuestions)

            val engine = createEngineWithAdapter(
                adapter = FakeBatchMockAdapter(AiProvider.OPENAI) { AiCompletionResponse("""{"questions":[]}""") },
                repo = repo,
                provider = AiProvider.OPENAI,
                model = "unknown-8k"
            )
            val vm = TakeMockTestViewModel(repo, engine)
            vm.loadTest(testId)

            var tries = 0
            while (vm.uiState.value.isLoading && tries < 30) {
                kotlinx.coroutines.delay(25)
                tries++
            }

            val state = vm.uiState.value
            assertTrue("Partial test must report isIncompleteGeneration", state.isIncompleteGeneration)
            assertFalse("Partial test must NOT start exam timer", state.isTimerRunning)
            assertEquals(MockTestStatus.PARTIAL, repo.getMockTestById(testId)?.status)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun testConcurrencyDefaults_geminiFreeAndCustomUse1_openAiAndClaudeUse2() {
        assertEquals(1, MockTestBatchPlanner.recommendedConcurrency(AiProvider.GEMINI, "gemini-3.8-flash", isGeminiFreeTier = true))
        assertEquals(1, MockTestBatchPlanner.recommendedConcurrency(AiProvider.GEMINI, "gemini-3.5-flash-lite", isGeminiFreeTier = true))
        assertEquals(1, MockTestBatchPlanner.recommendedConcurrency(AiProvider.CUSTOM, "ollama/llama3"))
        assertEquals(2, MockTestBatchPlanner.recommendedConcurrency(AiProvider.OPENAI, "gpt-4o"))
        assertEquals(2, MockTestBatchPlanner.recommendedConcurrency(AiProvider.CLAUDE, "claude-sonnet-4-6"))
        assertEquals(2, MockTestBatchPlanner.recommendedConcurrency(AiProvider.GEMINI, "gemini-3.1-pro-preview", isGeminiFreeTier = false))
    }

    @Test
    fun testBackoffRetry_retries429And5xxWithRetryAfterAndJitter_neverRetries400_401_403() = runBlocking {
        val retryDelays = mutableListOf<Long>()
        val retryableCodes = listOf(429, 500, 502, 503, 504, 529)

        for (code in retryableCodes) {
            retryDelays.clear()
            var attempts = 0
            val result = BackoffRetry.executeWithBackoff(
                maxRetries = 2,
                initialDelayMs = 100L,
                maxDelayMs = 1000L,
                jitterMaxMs = 20L,
                delayFn = { ms -> retryDelays.add(ms) }
            ) {
                attempts++
                if (attempts == 1) {
                    val req = okhttp3.Request.Builder().url("https://example.test").build()
                    val respBuilder = okhttp3.Response.Builder()
                        .request(req)
                        .protocol(okhttp3.Protocol.HTTP_1_1)
                        .code(code)
                        .message("err")
                    if (code == 429) respBuilder.header("Retry-After", "2")
                    val resp = respBuilder.build()
                    BackoffRetry.checkRateLimitOrUnavailable(resp, "transient")
                }
                "ok-$code"
            }
            assertEquals("ok-$code", result)
            assertEquals(2, attempts)
            assertEquals(1, retryDelays.size)
            if (code == 429) {
                assertTrue("Expected Retry-After >= 2000ms, got ${retryDelays[0]}", retryDelays[0] >= 2000L)
            }
        }

        // GeminiApiException with 429 / 503 retries too
        retryDelays.clear()
        var gemAttempts = 0
        val gemOk = BackoffRetry.executeWithBackoff(
            maxRetries = 2,
            initialDelayMs = 50L,
            maxDelayMs = 500L,
            jitterMaxMs = 0L,
            delayFn = { retryDelays.add(it) }
        ) {
            gemAttempts++
            if (gemAttempts == 1) throw GeminiApiException(503, "unavailable", retryAfterSeconds = 1)
            "gem-ok"
        }
        assertEquals("gem-ok", gemOk)
        assertEquals(2, gemAttempts)
        assertEquals(listOf(1000L), retryDelays)

        // 400, 401, 403 MUST NOT retry (attempts == 1)
        for (fatalCode in listOf(400, 401, 403)) {
            var fatalAttempts = 0
            var caught: Throwable? = null
            try {
                BackoffRetry.executeWithBackoff(
                    maxRetries = 3,
                    delayFn = { error("Should not sleep on HTTP $fatalCode") }
                ) {
                    fatalAttempts++
                    val req = okhttp3.Request.Builder().url("https://example.test").build()
                    val resp = okhttp3.Response.Builder()
                        .request(req)
                        .protocol(okhttp3.Protocol.HTTP_1_1)
                        .code(fatalCode)
                        .message("fatal")
                        .build()
                    BackoffRetry.checkRateLimitOrUnavailable(resp, """{"error":"quota or auth"}""")
                }
            } catch (t: Throwable) {
                caught = t
            }
            assertTrue("Expected NonRetryableHttpException for $fatalCode", caught is NonRetryableHttpException)
            assertEquals("HTTP $fatalCode must never retry", 1, fatalAttempts)
        }
    }

    @Test
    fun testBoundedConcurrencyAndCancellation_preservesSavedQuestions() = runBlocking {
        fun makeQ(idx: Int): String =
            """{"topic":"Conc","question":"Concurrent test question $idx","options":["A$idx","B$idx","C$idx","D$idx"],"correctIndex":0,"explanation":"Exp $idx."}"""

        // OpenAI (concurrency = 2): 60 questions @ 65k cap => 3 batches of 20.
        // First 2 batches overlap cleanly with max in-flight == 2; cancel during batch 3 keeps batches 1..2 saved as PARTIAL.
        val inFlight = java.util.concurrent.atomic.AtomicInteger(0)
        val maxObservedInFlight = java.util.concurrent.atomic.AtomicInteger(0)
        val completedCalls = java.util.concurrent.atomic.AtomicInteger(0)
        val firstBatchSaved = kotlinx.coroutines.CompletableDeferred<Unit>()

        val repo = InMemoryMockTestRepository()
        val adapter = FakeBatchMockAdapter(AiProvider.OPENAI) { prompt ->
            val current = inFlight.incrementAndGet()
            maxObservedInFlight.updateAndGet { prev -> maxOf(prev, current) }
            try {
                val match = Regex("""Question (\d+) to (\d+)""").find(prompt)
                val start = match?.groupValues?.get(1)?.toInt() ?: 1
                val count = Regex("""EXACTLY (\d+) multiple-choice""").find(prompt)?.groupValues?.get(1)?.toInt() ?: 20
                val callNum = completedCalls.incrementAndGet()
                if (callNum >= 3) {
                    kotlinx.coroutines.delay(5_000L)
                } else {
                    kotlinx.coroutines.delay(80L)
                }
                val qs = (start until start + count).joinToString(",") { makeQ(it) }
                AiCompletionResponse("""{"questions":[$qs]}""", finishReason = "stop")
            } finally {
                inFlight.decrementAndGet()
            }
        }
        val engine = createEngineWithAdapter(adapter, repo, AiProvider.OPENAI, "gpt-4.1")

        val job = launch {
            engine.generateFullMockTest(
                pathId = "path-conc",
                title = "Concurrency Exam",
                examCategory = ExamCategory.CERTIFICATION,
                targetExamName = "AWS",
                totalQuestions = 60,
                timeLimitMinutes = 90,
                onProgress = { _, _, generated ->
                    if (generated >= 20 && !firstBatchSaved.isCompleted) {
                        firstBatchSaved.complete(Unit)
                    }
                }
            )
        }

        kotlinx.coroutines.withTimeout(3000L) {
            firstBatchSaved.await()
        }
        kotlinx.coroutines.delay(150L)
        job.cancel()
        job.join()

        assertEquals(2, maxObservedInFlight.get())
        val savedTest = repo.tests.values.single()
        assertEquals(MockTestStatus.PARTIAL, savedTest.status)
        assertEquals(60, savedTest.totalQuestions)
        assertTrue("Expected at least 20 questions saved before cancellation", repo.getQuestionsForTest(savedTest.id).size >= 20)
    }

    @Test
    fun testRollingContinuitySummary_staysBoundedAt200QuestionsWithTopicCounts() {
        val generated200 = (1..200).map { i ->
            val topicNum = (i % 25) + 1
            MockTestQuestionEntity(
                id = "q-$i",
                testId = "test-200",
                questionIndex = i - 1,
                topic = "Topic $topicNum Domain Architecture and Numerical Methods",
                questionText = "This is a deliberately long stem for question number $i testing detailed distributed consensus invariants and multi-region failover latency under packet loss conditions.",
                optionsJson = """["A","B","C","D"]""",
                correctOptionIndex = 0,
                explanation = "Detailed answer $i."
            )
        }
        val missed = listOf(
            MockTestQuestionEntity(
                id = "m-1",
                testId = "old-test",
                questionIndex = 0,
                topic = "Topic 1",
                questionText = "Old missed question testing Byzantine Fault Tolerance assumptions and quorum intersection?",
                optionsJson = """["A","B","C","D"]""",
                correctOptionIndex = 0,
                explanation = "Quorum requires > 2/3.",
                userSelectedOption = 1
            )
        )

        val summary = AiLearningEngine.buildRollingContinuitySummary(
            priorQuestions = missed,
            currentTestQuestions = generated200
        )

        assertTrue("Summary must be non-blank", summary.isNotBlank())
        assertTrue(
            "Summary length (${summary.length}) must stay under fixed cap ${AiLearningEngine.MAX_CONTINUITY_SUMMARY_CHARS}",
            summary.length <= AiLearningEngine.MAX_CONTINUITY_SUMMARY_CHARS
        )
        assertTrue("Must include topic counts header", summary.contains("TOPIC COVERAGE COUNTS SO FAR (201 total)"))
        assertTrue("Must cap total topic rows", summary.contains("additional topics"))
        // Should contain most recent stems (e.g. #200) and NOT ancient early stem (#2)
        assertTrue("Must contain recent question 200", summary.contains("question number 200"))
        assertFalse("Old stem #2 should have rolled out of 40-stem window", summary.contains("question number 2 testing"))
        // Stems in RECENT/PRIOR sections must be truncated to <= 70 chars (check stem line length)
        val stemLines = summary.lines().filter { it.startsWith("- (") || it.startsWith("- [PREVIOUSLY MISSED") }
        assertTrue("Total stems must be <= 40, was ${stemLines.size}", stemLines.size <= 40)
        assertTrue(stemLines.all { line -> line.substringAfter("): ").length <= AiLearningEngine.MAX_CONTINUITY_STEM_CHARS })
    }

    @Test
    fun testExamMockTestBatchPrompt_enforcesConciseExplanationsWhileKeepingAssertedStrings() {
        val prompt = Prompts.examMockTestBatchPrompt(
            courseTitle = "Quantum Chemistry",
            courseTopic = "Spectroscopy",
            examCategory = ExamCategory.ENTRANCE.name,
            targetExamName = "JEE Advanced",
            batchTopicsSummary = "UV-Vis & IR",
            batchNumber = 1,
            totalBatches = 3,
            questionCount = 10,
            startQuestionNumber = 1,
            customPrompt = "",
            previouslyTestedQuestionsSummary = ""
        )
        assertTrue("Should instruct short explanation sentence cap", prompt.contains("maximum 2 short sentences"))
        assertTrue("Should instruct word budget cap", prompt.contains("under 40 words total"))
        assertTrue(prompt.contains("ENTRANCE EXAM RIGOR"))
        assertTrue(prompt.contains("LaTeX"))
        assertTrue(prompt.contains("BATCH 1 OF 3"))
        assertTrue(prompt.contains("EXACTLY 10 multiple-choice"))
        assertTrue(prompt.contains("Question 1 to 10"))
    }

    @Test
    fun testGenerationProgressStateFlow_emitsDoneTotalAttemptAndStatusTransitions() = runBlocking {
        fun makeQ(idx: Int): String =
            """{"topic":"Networking","question":"Transport question $idx with unique premise","options":["A$idx","B$idx","C$idx","D$idx"],"correctIndex":0,"explanation":"Short explanation $idx."}"""

        var batch1Calls = 0
        val repo = InMemoryMockTestRepository()
        val adapter = FakeBatchMockAdapter(AiProvider.CUSTOM) { prompt ->
            kotlinx.coroutines.delay(30L)
            val batchNum = Regex("""BATCH (\d+) OF (\d+)""").find(prompt)?.groupValues?.get(1)?.toInt() ?: 1
            if (batchNum == 1) {
                batch1Calls++
                if (batch1Calls == 1) {
                    // Truncated on attempt 1: 11 returned -> drop trailing 11th -> keep 10, forcing attempt 2
                    AiCompletionResponse(
                        text = """{"questions":[${(1..11).joinToString(",") { makeQ(it) }}]}""",
                        finishReason = "length"
                    )
                } else {
                    // Top-up returns remaining 6
                    AiCompletionResponse(
                        text = """{"questions":[${(11..16).joinToString(",") { makeQ(it) }}]}""",
                        finishReason = "stop"
                    )
                }
            } else {
                // Batch 2 (4 remaining for total 20)
                AiCompletionResponse(
                    text = """{"questions":[${(17..20).joinToString(",") { makeQ(it) }}]}""",
                    finishReason = "stop"
                )
            }
        }
        val engine = createEngineWithAdapter(adapter, repo, AiProvider.CUSTOM, "unknown-8k")
        val observed = mutableListOf<GenerationProgress>()
        val collector = launch {
            engine.generationProgress.collect { p ->
                observed.add(p)
            }
        }

        val testEntity = engine.generateFullMockTest(
            pathId = "path-prog",
            title = "Progress Test",
            examCategory = ExamCategory.CERTIFICATION,
            targetExamName = "CCNA",
            totalQuestions = 20,
            timeLimitMinutes = 30
        ).getOrThrow()

        kotlinx.coroutines.delay(50L)
        collector.cancel()

        assertEquals(20, testEntity.totalQuestions)
        assertTrue("Expected multiple progress emissions", observed.size >= 4)
        assertTrue("Expected total=20 emission", observed.any { it.total == 20 })
        assertTrue("Expected intermediate done count (10) after truncated batch", observed.any { it.done == 10 && it.total == 20 })
        assertTrue("Expected attempt >= 2 on top-up", observed.any { it.attempt >= 2 && it.status.isNotBlank() })
        val finalProgress = observed.last()
        val (done, total, _, status) = finalProgress
        assertEquals(20, done)
        assertEquals(20, total)
        assertEquals("Completed", status)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun testStaleGeneratingMockTest_flippedToPartialOnRelaunchWhileSparingActiveIds() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            val repo = InMemoryMockTestRepository()
            repo.upsertMockTestHeader(
                MockTestEntity(
                    id = "stale-gen",
                    pathId = "p1",
                    title = "Killed Test",
                    examCategory = ExamCategory.GENERAL,
                    targetExamName = "General",
                    totalQuestions = 50,
                    timeLimitMinutes = 50,
                    status = MockTestStatus.GENERATING
                )
            )
            repo.upsertMockTestHeader(
                MockTestEntity(
                    id = "active-gen",
                    pathId = "p1",
                    title = "Active Test",
                    examCategory = ExamCategory.GENERAL,
                    targetExamName = "General",
                    totalQuestions = 50,
                    timeLimitMinutes = 50,
                    status = MockTestStatus.GENERATING
                )
            )

            // Active test ID spared when reconciling directly
            repo.markStaleGeneratingMockTestsPartial(activeTestIds = setOf("active-gen"))
            assertEquals(MockTestStatus.PARTIAL, repo.getMockTestById("stale-gen")?.status)
            assertEquals(MockTestStatus.GENERATING, repo.getMockTestById("active-gen")?.status)

            // Launching MockTestListViewModel with no active engine jobs flips remaining GENERATING -> PARTIAL
            val engine = createEngineWithAdapter(FakeBatchMockAdapter(AiProvider.GEMINI) { AiCompletionResponse("") }, repo, AiProvider.GEMINI, "gemini-3.8-flash")
            val vm = MockTestListViewModel(repo, engine)
            vm.loadMockTests()
            kotlinx.coroutines.delay(50L)
            assertEquals(MockTestStatus.PARTIAL, repo.getMockTestById("active-gen")?.status)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun testResumeMockTest_reportsIncompleteWarningInsteadOfSilentSuccess() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            val repo = InMemoryMockTestRepository()
            val testId = "partial-warn-1"
            repo.saveStudyPath(StudyPathEntity("p-warn", "AWS", "AWS", "EXAM_PREP", "[]"))
            repo.upsertMockTestHeader(
                MockTestEntity(
                    id = testId,
                    pathId = "p-warn",
                    title = "AWS Partial",
                    examCategory = ExamCategory.CERTIFICATION,
                    targetExamName = "AWS",
                    totalQuestions = 5,
                    timeLimitMinutes = 10,
                    status = MockTestStatus.PARTIAL
                )
            )
            repo.appendMockTestQuestions(
                (1..3).map { i ->
                    MockTestQuestionEntity("pw-$i", testId, i - 1, "T", "Existing question $i?", """["A","B","C","D"]""", 0, "Exp")
                }
            )
            // Always returns only 1 unique question (short of remaining 2)
            val adapter = FakeBatchMockAdapter(AiProvider.OPENAI) {
                AiCompletionResponse(
                    text = """{"questions":[{"topic":"T","question":"Unique extra question 4?","options":["A","B","C","D"],"correctIndex":0,"explanation":"E"}]}""",
                    finishReason = "stop"
                )
            }
            val engine = createEngineWithAdapter(adapter, repo, AiProvider.OPENAI, "unknown-8k")
            val vm = MockTestListViewModel(repo, engine)
            vm.loadMockTests()
            vm.resumeMockTest(testId)

            var tries = 0
            while ((vm.uiState.value.isGenerating || tries == 0) && tries < 120) {
                kotlinx.coroutines.delay(50L)
                tries++
            }
            assertFalse("resumeMockTest should have finished", vm.uiState.value.isGenerating)

            assertEquals(MockTestStatus.PARTIAL, repo.getMockTestById(testId)?.status)
            assertEquals(4, repo.getQuestionsForTest(testId).size)
            val msg = vm.uiState.value.errorMessage.orEmpty()
            assertTrue("Expected incomplete warning message, got '$msg'", msg.contains("4/5") && msg.contains("incomplete"))
        } finally {
            Dispatchers.resetMain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun testExamPrepAnchorFiltering_hidesEmptyAnchorsAndSplitsMockTestHub() = runBlocking {
        // 1. Direct helper behavior (case-insensitive + chapterCount == 0)
        val anchorPath = StudyPathEntity("anchor-k8s", "Kubernetes", "Kubernetes", "exam_prep", "[]")
        val expandedAnchor = StudyPathEntity("anchor-aws", "AWS", "AWS", "EXAM_PREP", "[]")
        val normalCourse = StudyPathEntity("course-go", "Go Concurrency", "Golang", "BEGINNER", "[]")

        assertTrue(anchorPath.isExamPrepAnchor(0))
        assertFalse(anchorPath.isExamPrepAnchor(1))
        assertTrue(expandedAnchor.isExamPrepAnchor(0))
        assertFalse(expandedAnchor.isExamPrepAnchor(2))
        assertFalse(normalCourse.isExamPrepAnchor(0))
        assertFalse(normalCourse.isExamPrepAnchor(5))

        // 2. Repository visible flows & ViewModel filtering
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            val repo = InMemoryMockTestRepository()
            repo.saveStudyPath(anchorPath)
            repo.saveStudyPathWithModules(
                expandedAnchor,
                listOf(
                    ModuleEntity("m-aws", "anchor-aws", "IAM", 0, "Identity") to listOf(
                        ChapterEntity("c-aws-1", "m-aws", "anchor-aws", "Policies", 0)
                    )
                )
            )
            repo.saveStudyPath(normalCourse)

            // Orphan anchor (0 chapters, 0 mock tests) vs anchor WITH a mock test
            val usedAnchor = StudyPathEntity("anchor-rust", "Rust Async", "Rust", "EXAM_PREP", "[]")
            repo.saveStudyPath(usedAnchor)
            repo.upsertMockTestHeader(
                MockTestEntity(
                    id = "mt-rust",
                    pathId = "anchor-rust",
                    title = "Rust Practice",
                    examCategory = ExamCategory.CERTIFICATION,
                    targetExamName = "Rust",
                    totalQuestions = 10,
                    timeLimitMinutes = 20
                )
            )

            val visibleSummaries = repo.getVisibleCoursesFlow().first().map { it.studyPath.id }.toSet()
            assertEquals(setOf("anchor-aws", "course-go"), visibleSummaries)
            val visibleFull = repo.getVisibleStudyPathsFlow().first().map { it.studyPath.id }.toSet()
            assertEquals(setOf("anchor-aws", "course-go"), visibleFull)

            val prefs = FakePrefsStore(UserPreferences())
            val keyStore = FakeKeyStore("gemini-3.8-flash")
            val homeVm = HomeViewModel(repo, keyStore, prefs)
            val engine = createEngineWithAdapter(FakeBatchMockAdapter(AiProvider.GEMINI) { AiCompletionResponse("") }, repo, AiProvider.GEMINI, "gemini-3.8-flash")
            val mockVm = MockTestListViewModel(repo, engine)
            mockVm.loadMockTests()
            kotlinx.coroutines.delay(50L)

            assertEquals(setOf("anchor-aws", "course-go"), homeVm.uiState.value.studyPaths.map { it.studyPath.id }.toSet())
            assertEquals(setOf("anchor-aws", "course-go"), mockVm.uiState.value.enrolledCourses.map { it.studyPath.id }.toSet())
            // groupingPaths keeps non-anchors + anchors owning tests, and hides orphaned 0-test anchors
            assertEquals(setOf("anchor-aws", "course-go", "anchor-rust"), mockVm.uiState.value.groupingPaths.map { it.studyPath.id }.toSet())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun testFindMatchingPath_prioritizesRealCoursesMatchesTitleAndTopicAndTrimsWhitespace() {
        val anchorK8s = StudyPathSummary(
            studyPath = StudyPathEntity("anchor-k8s", "Kubernetes", "Kubernetes", "EXAM_PREP", "[]"),
            totalChapters = 0
        )
        val realCourse = StudyPathSummary(
            studyPath = StudyPathEntity("course-k8s", "Cloud Orchestration", "Kubernetes", "ADVANCED", "[]"),
            totalChapters = 4
        )
        val titleCourse = StudyPathSummary(
            studyPath = StudyPathEntity("course-ml", "Applied Deep Learning", "PyTorch", "BEGINNER", "[]"),
            totalChapters = 3
        )

        // Real course must win over EXAM_PREP anchor when both match topic/title
        val preferred = findMatchingPath("  kubernetes  ", listOf(anchorK8s, realCourse, titleCourse))
        assertEquals("course-k8s", preferred?.studyPath?.id)

        // Matches by course title as well as topic (case-insensitive, trimmed)
        assertEquals("course-ml", findMatchingPath(" applied deep learning ", listOf(anchorK8s, realCourse, titleCourse))?.studyPath?.id)
        assertEquals("course-ml", findMatchingPath("PYTORCH", listOf(anchorK8s, realCourse, titleCourse))?.studyPath?.id)

        // Falls back to existing anchor only if no real course matches
        assertEquals("anchor-k8s", findMatchingPath("Kubernetes", listOf(anchorK8s, titleCourse))?.studyPath?.id)
        assertEquals(null, findMatchingPath("Nonexistent", listOf(anchorK8s, titleCourse)))
        assertEquals(null, findMatchingPath("   ", listOf(anchorK8s, realCourse)))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun testMockTestListViewModel_reusesMatchingCourseAndDeduplicatesAnchors() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            fun makeQ(idx: Int): String =
                """{"topic":"K8s","question":"Pod scheduling question $idx","options":["A$idx","B$idx","C$idx","D$idx"],"correctIndex":0,"explanation":"Short exp."}"""

            val repo = InMemoryMockTestRepository()
            val realCourse = StudyPathEntity("course-k8s", "Container Systems", "Kubernetes", "INTERMEDIATE", "[]")
            repo.saveStudyPathWithModules(
                realCourse,
                listOf(ModuleEntity("m1", "course-k8s", "Scheduling", 0, "") to listOf(ChapterEntity("c1", "m1", "course-k8s", "Pods", 0)))
            )

            val adapter = FakeBatchMockAdapter(AiProvider.GEMINI) { _ ->
                AiCompletionResponse(text = """{"questions":[${(1..5).joinToString(",") { makeQ(it) }}]}""", finishReason = "stop")
            }
            val engine = createEngineWithAdapter(adapter, repo, AiProvider.GEMINI, "gemini-3.8-flash")
            val vm = MockTestListViewModel(repo, engine)
            vm.loadMockTests()
            kotlinx.coroutines.delay(40L)

            // Match existing real course by title (case/whitespace variation) -> no phantom anchor created!
            vm.createMockTest(
                examCategory = ExamCategory.CERTIFICATION,
                targetExamName = "CKA",
                questionCount = 5,
                timeLimitMinutes = 10,
                customTitle = "K8s Test 1",
                targetPathId = null,
                customCourseName = "  container systems  "
            )
            kotlinx.coroutines.delay(80L)
            assertEquals(1, repo.studyPaths.size)
            assertEquals("course-k8s", repo.tests.values.single().pathId)

            // Create brand-new custom topic -> creates 1 EXAM_PREP anchor; resolveOrCreate twice reuses it!
            vm.createMockTest(
                examCategory = ExamCategory.GENERAL,
                targetExamName = "Raft",
                questionCount = 5,
                timeLimitMinutes = 10,
                customTitle = "Raft Test 1",
                targetPathId = null,
                customCourseName = "  Raft Consensus  "
            )
            kotlinx.coroutines.delay(80L)
            assertEquals(2, repo.studyPaths.size)
            val anchorId = repo.tests.values.first { it.title == "Raft Test 1" }.pathId
            assertEquals(anchorId, repo.resolveOrCreateExamPrepPath("RAFT CONSENSUS"))
            assertEquals(2, repo.studyPaths.size)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun testPromoteAnchorAndResolveLevel_promotesInPlaceWithoutHardcodingIntermediate() = runBlocking {
        // Resolve level preserves wizard choice when valid and defaults away from EXAM_PREP using wizard default (BEGINNER)
        assertEquals("ADVANCED", resolvePromotedCourseLevel("ADVANCED", "BEGINNER"))
        assertEquals("INTERMEDIATE", resolvePromotedCourseLevel("INTERMEDIATE", "ADVANCED"))
        assertEquals("ADVANCED", resolvePromotedCourseLevel("EXAM_PREP", "advanced"))
        assertEquals(StudyPathEntity.DEFAULT_USER_LEVEL, resolvePromotedCourseLevel("EXAM_PREP", ""))

        val repo = InMemoryMockTestRepository()
        val anchor = StudyPathEntity("p-promote", "Rust", "Rust", "EXAM_PREP", "[]")
        repo.saveStudyPath(anchor)
        repo.upsertMockTestHeader(
            MockTestEntity("mt-keep", "p-promote", "Ownership Quiz", ExamCategory.GENERAL, "Rust", 10, 15)
        )
        assertTrue(repo.getVisibleCoursesFlow().first().isEmpty())

        val engine = createEngineWithAdapter(FakeBatchMockAdapter(AiProvider.GEMINI) { AiCompletionResponse("") }, repo, AiProvider.GEMINI, "gemini-3.8-flash")
        val syllabus = SyllabusResponse(
            title = "Rust",
            topic = "Rust",
            userLevel = "",
            modules = listOf(
                SyllabusModuleItem(
                    title = "Ownership & Borrowing",
                    summary = "Memory safety",
                    chapters = listOf(SyllabusChapterItem("Borrow Checker", 20, "Lifetimes"))
                )
            )
        )
        engine.populateExistingCourseFromSyllabus("p-promote", syllabus)

        val promoted = repo.getStudyPathWithModules("p-promote")!!
        assertEquals(StudyPathEntity.DEFAULT_USER_LEVEL, promoted.studyPath.userLevel)
        assertFalse(promoted.isExamPrepAnchor)
        assertEquals(1, promoted.totalChaptersCount)
        assertEquals(setOf("p-promote"), repo.getVisibleCoursesFlow().first().map { it.studyPath.id }.toSet())
        assertEquals("p-promote", repo.getMockTestById("mt-keep")?.pathId)
    }

    @Test
    fun testOrphanCleanup_deletesEmptyAnchorOnLastTestDeleteAndSparesRealCourses() = runBlocking {
        val repo = InMemoryMockTestRepository()
        val anchor = StudyPathEntity("anchor-tmp", "Docker", "Docker", "EXAM_PREP", "[]")
        val realCourse = StudyPathEntity("real-empty", "Algebra", "Math", "BEGINNER", "[]")
        val expandedAnchor = StudyPathEntity("anchor-full", "Go", "Go", "EXAM_PREP", "[]")

        repo.saveStudyPath(anchor)
        repo.saveStudyPath(realCourse)
        repo.saveStudyPathWithModules(
            expandedAnchor,
            listOf(ModuleEntity("m-go", "anchor-full", "Intro", 0, "") to listOf(ChapterEntity("c-go", "m-go", "anchor-full", "Types", 0)))
        )

        repo.upsertMockTestHeader(MockTestEntity("a1", "anchor-tmp", "T1", ExamCategory.GENERAL, "Docker", 5, 10))
        repo.upsertMockTestHeader(MockTestEntity("a2", "anchor-tmp", "T2", ExamCategory.GENERAL, "Docker", 5, 10))
        repo.upsertMockTestHeader(MockTestEntity("r1", "real-empty", "R1", ExamCategory.GENERAL, "Math", 5, 10))
        repo.upsertMockTestHeader(MockTestEntity("e1", "anchor-full", "E1", ExamCategory.GENERAL, "Go", 5, 10))

        // Deleting 1 of 2 tests keeps anchor
        repo.deleteMockTest("a1")
        assertNotNull(repo.studyPaths["anchor-tmp"])

        // Deleting last test removes anchor
        repo.deleteMockTest("a2")
        assertEquals(null, repo.studyPaths["anchor-tmp"])

        // Deleting last test on real course or anchor-with-chapters spares the path
        repo.deleteMockTest("r1")
        repo.deleteMockTest("e1")
        assertNotNull(repo.studyPaths["real-empty"])
        assertNotNull(repo.studyPaths["anchor-full"])
    }

    @Test
    fun testReportAndRegenerateSingleQuestionReplacesSlotAndRecomputesCompletedScore() = runBlocking {
        val repo = InMemoryMockTestRepository()
        repo.saveStudyPath(StudyPathEntity("p-1", "Systems", "OS", "INTERMEDIATE", "[]"))
        val test = MockTestEntity(
            id = "t-regen",
            pathId = "p-1",
            title = "OS Exam",
            examCategory = ExamCategory.ENTRANCE,
            targetExamName = "GATE CSE",
            totalQuestions = 2,
            timeLimitMinutes = 10,
            status = MockTestStatus.COMPLETED,
            score = 50,
            totalCorrect = 1,
            totalAnswered = 2
        )
        val q0 = MockTestQuestionEntity(
            id = "q0",
            testId = "t-regen",
            questionIndex = 0,
            topic = "Scheduling",
            questionText = "Keep Q0 intact?",
            optionsJson = MockTestQuestionEntity.createOptionsJson(listOf("Yes", "No", "Maybe", "None")),
            correctOptionIndex = 0,
            explanation = "Q0 explanation.",
            userSelectedOption = 0,
            correctAnswers = listOf("Yes"),
            userSelectedAnswers = listOf("Yes"),
            sectionName = "Core CS",
            positiveMarks = 2.0f,
            negativeMarks = 0.67f
        )
        val q1Bad = MockTestQuestionEntity(
            id = "q1",
            testId = "t-regen",
            questionIndex = 1,
            topic = "Deadlocks",
            questionText = "Ambiguous broken question text",
            optionsJson = MockTestQuestionEntity.createOptionsJson(listOf("A", "B", "C", "D")),
            correctOptionIndex = 0,
            explanation = "Broken.",
            userSelectedOption = 1,
            correctAnswers = listOf("A"),
            userSelectedAnswers = listOf("B"),
            sectionName = "Core CS",
            positiveMarks = 2.0f,
            negativeMarks = 0.67f
        )
        repo.saveMockTestWithQuestions(test, listOf(q0, q1Bad))

        val adapter = FakeBatchMockAdapter(AiProvider.GEMINI) { prompt ->
            assertTrue(prompt.contains("Wrong answer key"))
            assertTrue(prompt.contains("Ambiguous broken question text"))
            assertTrue(prompt.contains("Keep Q0 intact?"))
            AiCompletionResponse(
                text = """
                {
                  "questions": [
                    {
                      "topic": "Deadlocks",
                      "question": "Which condition is sufficient when paired with others in Coffman deadlock characterization?",
                      "type": "SINGLE_CHOICE",
                      "options": ["Circular Wait", "Spooling", "Paging", "TLB Flush"],
                      "correctIndex": 0,
                      "correctAnswers": ["Circular Wait"],
                      "explanation": "Coffman requires mutual exclusion, hold and wait, no preemption, and circular wait."
                    }
                  ]
                }
                """.trimIndent(),
                finishReason = "STOP"
            )
        }
        val engine = createEngineWithAdapter(adapter, repo, AiProvider.GEMINI, "gemini-3.8-flash")
        val updated = engine.regenerateSingleQuestion("t-regen", "q1", "Wrong answer key").getOrThrow()

        assertEquals("q1", updated.id)
        assertEquals(1, updated.questionIndex)
        assertEquals("Core CS", updated.sectionName)
        assertEquals(2.0f, updated.positiveMarks, 0.001f)
        assertEquals(-1, updated.userSelectedOption)
        assertEquals(1, updated.regenerationCount)
        assertEquals("Wrong answer key", updated.reportReason)
        assertTrue(updated.questionText.contains("Coffman deadlock"))

        // Q0 remained untouched and test score recomputed cleanly (Q0=+2, Q1=unattempted out of 4 max = 50%)
        val savedQuestions = repo.getQuestionsForTest("t-regen")
        assertEquals("Keep Q0 intact?", savedQuestions[0].questionText)
        assertEquals(50, repo.getMockTestById("t-regen")!!.score)
        assertEquals(1, repo.getMockTestById("t-regen")!!.totalAnswered)
    }

    @Test
    fun testExamPatternScalingNegativeMarkingCutoffsAndNtaPaletteStates() {
        val jee = org.opened.app.core.database.model.ExamPatternCatalog.findPreset("JEE Advanced")!!
        val scaled = org.opened.app.core.database.model.ExamPatternCatalog.scaleToQuestionCount(jee, 15, 45)
        assertEquals(15, scaled.sections.sumOf { it.questionCount })
        assertEquals(45, scaled.sections.sumOf { it.timeLimitMinutes })
        assertEquals(3, scaled.sections.size)

        val patternWithCutoffs = scaled.copy(
            enforceSectionCutoffs = true,
            sections = scaled.sections.map { it.copy(cutoffPercent = 50f) }
        )

        val test = MockTestEntity(
            id = "t-jee",
            pathId = "p1",
            title = "JEE Pattern Exam",
            examCategory = ExamCategory.ENTRANCE,
            patternId = patternWithCutoffs.patternId,
            examPatternJson = patternWithCutoffs.encode(),
            totalQuestions = 15,
            maxMarks = patternWithCutoffs.maxMarks
        )

        val questions = (0 until 15).map { idx ->
            val sec = patternWithCutoffs.sections[idx / 5]
            val isCorrect = idx < 10 // Physics: 5/5 (+20), Chemistry: 5/5 (+20), Mathematics: 0/5
            val isWrong = idx in 10..11 // Mathematics: 2 wrong (-2), 3 unattempted (Q12 visited-not-answered, Q13 marked, Q14 not-visited)
            MockTestQuestionEntity(
                id = "q-$idx",
                testId = "t-jee",
                questionIndex = idx,
                topic = sec.name,
                questionText = "Question $idx",
                optionsJson = MockTestQuestionEntity.createOptionsJson(listOf("A", "B", "C", "D")),
                correctOptionIndex = 0,
                explanation = "Explanation $idx",
                userSelectedOption = when {
                    isCorrect -> 0
                    isWrong -> 1
                    else -> -1
                },
                userSelectedAnswers = when {
                    isCorrect -> listOf("A")
                    isWrong -> listOf("B")
                    else -> emptyList()
                },
                correctAnswers = listOf("A"),
                sectionName = sec.name,
                positiveMarks = sec.positiveMarks,
                negativeMarks = sec.negativeMarks,
                isVisited = idx != 14,
                isFlagged = idx in listOf(2, 13)
            )
        }

        val eval = org.opened.app.core.database.model.ExamPatternCatalog.evaluateScore(test, questions, patternWithCutoffs)
        assertEquals(38f, eval.rawMarks, 0.01f)
        assertEquals(60f, eval.maxMarks, 0.01f)
        assertFalse("Mathematics section scored -2 so section cutoff must fail", eval.passedCutoffs)
        assertFalse(eval.passedSectionCutoffs)

        // NTA 5-state palette check
        assertEquals(
            org.opened.app.core.database.model.QuestionPaletteState.ANSWERED_AND_MARKED,
            org.opened.app.core.database.model.ExamPatternCatalog.resolvePaletteState(questions[2])
        )
        assertEquals(
            org.opened.app.core.database.model.QuestionPaletteState.ANSWERED,
            org.opened.app.core.database.model.ExamPatternCatalog.resolvePaletteState(questions[0])
        )
        assertEquals(
            org.opened.app.core.database.model.QuestionPaletteState.NOT_ANSWERED,
            org.opened.app.core.database.model.ExamPatternCatalog.resolvePaletteState(questions[12])
        )
        assertEquals(
            org.opened.app.core.database.model.QuestionPaletteState.MARKED_FOR_REVIEW,
            org.opened.app.core.database.model.ExamPatternCatalog.resolvePaletteState(questions[13])
        )
        assertEquals(
            org.opened.app.core.database.model.QuestionPaletteState.NOT_VISITED,
            org.opened.app.core.database.model.ExamPatternCatalog.resolvePaletteState(questions[14])
        )
    }

    @Test
    fun testGenerateFullMockTestWithExamPatternStampsSectionsAndMarking() = runBlocking {
        val repo = InMemoryMockTestRepository()
        repo.saveStudyPath(
            StudyPathEntity(
                id = "p-jee",
                title = "JEE Course",
                topic = "Physics, Chemistry, Mathematics",
                userLevel = StudyPathEntity.LEVEL_EXAM_PREP,
                learningGoalsJson = "[]"
            )
        )
        val basePattern = org.opened.app.core.database.model.ExamPatternCatalog.findPreset("JEE Advanced")!!
        val seenPrompts = mutableListOf<String>()

        val adapter = FakeBatchMockAdapter(AiProvider.GEMINI) { prompt ->
            seenPrompts.add(prompt)
            val jsonItems = (1..6).joinToString(",") { i ->
                val sec = when ((i - 1) / 2) {
                    0 -> "Physics"
                    1 -> "Chemistry"
                    else -> "Mathematics"
                }
                """
                {
                  "section": "$sec",
                  "topic": "$sec Topic $i",
                  "question": "Unique JEE problem number $i regarding $sec equilibrium?",
                  "type": "SINGLE_CHOICE",
                  "options": ["Option 1", "Option 2", "Option 3", "Option 4"],
                  "correctIndex": 0,
                  "correctAnswers": ["Option 1"],
                  "explanation": "Option 1 satisfies conservation laws."
                }
                """.trimIndent()
            }
            AiCompletionResponse(text = """{"questions": [$jsonItems]}""", finishReason = "STOP")
        }

        val engine = createEngineWithAdapter(adapter, repo, AiProvider.GEMINI, "gemini-3.8-flash")
        val created = engine.generateFullMockTest(
            pathId = "p-jee",
            title = "JEE Scaled 6Q",
            examCategory = ExamCategory.ENTRANCE,
            targetExamName = "JEE Advanced",
            totalQuestions = 6,
            timeLimitMinutes = 18,
            examPattern = basePattern
        ).getOrThrow()

        assertEquals("jee_advanced", created.patternId)
        assertEquals(24f, created.maxMarks, 0.01f)
        assertTrue(seenPrompts.any { it.contains("SECTION ALLOCATION FOR THIS BATCH") && it.contains("+4 / -1") })

        val savedQs = repo.getQuestionsForTest(created.id)
        assertEquals(6, savedQs.size)
        assertEquals(2, savedQs.count { it.sectionName == "Physics" })
        assertEquals(2, savedQs.count { it.sectionName == "Chemistry" })
        assertEquals(2, savedQs.count { it.sectionName == "Mathematics" })
        assertTrue(savedQs.all { it.positiveMarks == 4.0f && it.negativeMarks == 1.0f })
    }

    @Test
    fun testCustomPositiveAndFractionNegativeMarkingDraftResolution() {
        val defaultDraft = MockTestPatternDraft()
        assertNull(
            resolveEffectiveExamPattern(
                draft = defaultDraft,
                category = ExamCategory.GENERAL,
                targetExamName = "",
                questionCount = 20,
                timeLimitMinutes = 30
            )
        )
        assertEquals(
            "+1 / -0 • Max 20 marks",
            formatPatternDraftSummary(defaultDraft, ExamCategory.GENERAL, "", 20, 30)
        )

        // Custom positive marks without negative penalty (+4 / -0) must still create pattern
        val posOnlyDraft = MockTestPatternDraft(
            positiveMarks = 4.0f,
            penaltyMode = NegativePenaltyMode.NONE,
            hasCustomPositiveOverride = true
        )
        val posOnlyPattern = resolveEffectiveExamPattern(
            draft = posOnlyDraft,
            category = ExamCategory.UNIVERSITY,
            targetExamName = "Custom Midterm",
            questionCount = 25,
            timeLimitMinutes = 60
        )!!
        assertEquals(4.0f, posOnlyPattern.defaultPositiveMarks, 0.01f)
        assertEquals(0.0f, posOnlyPattern.defaultNegativeMarks, 0.01f)
        assertEquals(100f, posOnlyPattern.maxMarks, 0.01f)
        assertEquals("+4 / -0 • Max 100 marks", formatPatternDraftSummary(posOnlyDraft, ExamCategory.UNIVERSITY, "Custom Midterm", 25, 60))
        assertNull(computeBreakEvenGuessPercent(4.0f, 0.0f))

        // Fraction ratio computation (+2 with 1/3 penalty -> -0.67, break-even 25%)
        assertEquals(0.67f, resolveNegativeMarks(2.0f, NegativePenaltyMode.THIRD), 0.01f)
        assertEquals(1.0f, resolveNegativeMarks(4.0f, NegativePenaltyMode.QUARTER), 0.01f)
        assertEquals(20, computeBreakEvenGuessPercent(4.0f, 1.0f))
        assertEquals(25, computeBreakEvenGuessPercent(2.0f, 0.67f))
        assertEquals("Unattempted: 0 • Guess break-even: >20% chance", formatBreakEvenGuessRule(4.0f, 1.0f))

        // Preset penalty detection (UPSC 2 / 0.66 -> THIRD while preserving exact 0.66 until overridden)
        val upsc = org.opened.app.core.database.model.ExamPatternCatalog.findPreset("UPSC Prelims Paper 1")!!
        val upscDraft = draftFromExamPatternPreset(upsc)
        assertEquals(NegativePenaltyMode.THIRD, upscDraft.penaltyMode)
        val upscResolved = resolveEffectiveExamPattern(upscDraft, ExamCategory.COMPETITIVE, "UPSC Prelims Paper 1", 20, 40)!!
        assertEquals(0.66f, upscResolved.defaultNegativeMarks, 0.01f)

        // GATE CSE mixed section marks (+1.5 and +2) scale proportionally when changing penalty ratio,
        // and allow single-section override cleanly
        val gate = org.opened.app.core.database.model.ExamPatternCatalog.findPreset("GATE CSE")!!
        val gateDraft = draftFromExamPatternPreset(gate)
        val gateHalfDraft = gateDraft.copy(
            penaltyMode = NegativePenaltyMode.HALF,
            hasCustomPenaltyOverride = true
        )
        val gateHalfResolved = resolveEffectiveExamPattern(gateHalfDraft, ExamCategory.ENTRANCE, "GATE CSE", 20, 60)!!
        assertEquals(0.75f, gateHalfResolved.sections.first { it.positiveMarks == 1.5f }.negativeMarks, 0.005f)
        assertEquals(1.0f, gateHalfResolved.sections.first { it.positiveMarks == 2.0f }.negativeMarks, 0.005f)

        val secOverrideDraft = gateDraft.copy(
            sectionOverrides = mapOf("General Aptitude" to SectionMarkingOverride(positiveMarks = 5.0f, negativeMarks = 1.25f))
        )
        val secOverrideResolved = resolveEffectiveExamPattern(secOverrideDraft, ExamCategory.ENTRANCE, "GATE CSE", 20, 60)!!
        val ga = secOverrideResolved.sections.first { it.name == "General Aptitude" }
        assertEquals(5.0f, ga.positiveMarks, 0.01f)
        assertEquals(1.25f, ga.negativeMarks, 0.01f)

        // Input filtering & formatting helpers
        assertEquals("1.25", filterDecimalMarkInput("1.2.5abc"))
        assertEquals(1.5f, parsePositiveMarkInput("1.50")!!, 0.01f)
        assertNull(parsePositiveMarkInput("0"))
        assertEquals(0.0f, parseNonNegativeMarkInput("0")!!, 0.01f)
        assertEquals("1.5", formatExamMarksShort(1.50f))
        assertEquals("0.25", formatExamMarksShort(0.25f))
        assertEquals("4", formatExamMarksShort(4.00f))
        assertEquals(NegativePenaltyMode.CUSTOM, detectPenaltyMode(4.0f, 1.5f))
    }

    @Test
    fun testGenerateFullMockTestWithCustomDecimalMarkingStampsQuestions() = runBlocking {
        val repo = InMemoryMockTestRepository()
        repo.saveStudyPath(
            StudyPathEntity(
                id = "p-custom-marks",
                title = "Signals & Systems",
                topic = "Fourier & Laplace Transforms",
                userLevel = StudyPathEntity.LEVEL_EXAM_PREP,
                learningGoalsJson = "[]"
            )
        )
        val customDraft = MockTestPatternDraft(
            positiveMarks = 2.5f,
            penaltyMode = NegativePenaltyMode.QUARTER,
            hasCustomPositiveOverride = true
        )
        val pattern = resolveEffectiveExamPattern(
            draft = customDraft,
            category = ExamCategory.ENTRANCE,
            targetExamName = "Custom Signals Quiz",
            questionCount = 4,
            timeLimitMinutes = 15
        )!!
        assertEquals(2.5f, pattern.defaultPositiveMarks, 0.01f)
        assertEquals(0.63f, pattern.defaultNegativeMarks, 0.01f)

        val seenPrompts = mutableListOf<String>()
        val adapter = FakeBatchMockAdapter(AiProvider.GEMINI) { prompt ->
            seenPrompts.add(prompt)
            val jsonItems = (1..4).joinToString(",") { i ->
                """
                {
                  "section": "Core",
                  "topic": "Transforms $i",
                  "question": "Unique transform evaluation problem number $i?",
                  "type": "SINGLE_CHOICE",
                  "options": ["Opt A", "Opt B", "Opt C", "Opt D"],
                  "correctIndex": 0,
                  "correctAnswers": ["Opt A"],
                  "explanation": "Derived from definition."
                }
                """.trimIndent()
            }
            AiCompletionResponse(text = """{"questions": [$jsonItems]}""", finishReason = "STOP")
        }

        val engine = createEngineWithAdapter(adapter, repo, AiProvider.GEMINI, "gemini-3.8-flash")
        val created = engine.generateFullMockTest(
            pathId = "p-custom-marks",
            title = "Custom Marks Signals",
            examCategory = ExamCategory.ENTRANCE,
            targetExamName = "Custom Signals Quiz",
            totalQuestions = 4,
            timeLimitMinutes = 15,
            examPattern = pattern
        ).getOrThrow()

        assertEquals(10.0f, created.maxMarks, 0.01f)
        assertTrue(seenPrompts.any { it.contains("+2.50 / -0.63") || it.contains("+2.5 / -0.63") })
        val savedQs = repo.getQuestionsForTest(created.id)
        assertEquals(4, savedQs.size)
        assertTrue(savedQs.all { it.positiveMarks == 2.5f && kotlin.math.abs(it.negativeMarks - 0.63f) < 0.01f })
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun testTakeMockTestViewModel_allowsFreeNavigationAcrossAllQuestionsAndSectionsEvenWithLegacyStrictPattern() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            val repo = InMemoryMockTestRepository()
            val catBase = org.opened.app.core.database.model.ExamPatternCatalog.findPreset("CAT")!!
            // Verify presets and pattern resolution never enable section locks
            assertTrue(org.opened.app.core.database.model.ExamPatternCatalog.presets.none { it.strictSectionTimers })
            val catDraft = draftFromExamPatternPreset(catBase)
            val resolvedPattern = resolveEffectiveExamPattern(catDraft, ExamCategory.ENTRANCE, "CAT", 4, 20)!!
            assertFalse(resolvedPattern.strictSectionTimers)

            // Simulate a legacy saved exam whose pattern JSON had strictSectionTimers = true
            // AND whose first question belongs to a later section (e.g., concurrent batch ordering).
            val legacyStrictPattern = resolvedPattern.copy(
                strictSectionTimers = true,
                sections = listOf(
                    org.opened.app.core.database.model.ExamSectionConfig("VARC", 2, 10, 3.0f, 1.0f),
                    org.opened.app.core.database.model.ExamSectionConfig("DILR", 1, 5, 3.0f, 1.0f),
                    org.opened.app.core.database.model.ExamSectionConfig("Quantitative Ability", 1, 5, 3.0f, 1.0f)
                )
            )
            val testId = "legacy-strict-nav-test"
            val test = MockTestEntity(
                id = testId,
                pathId = "p-cat",
                title = "Unlocked Multi-Section Exam",
                examCategory = ExamCategory.ENTRANCE,
                targetExamName = "CAT",
                totalQuestions = 4,
                timeLimitMinutes = 20,
                status = MockTestStatus.NOT_STARTED,
                patternId = legacyStrictPattern.patternId,
                examPatternJson = legacyStrictPattern.encode()
            )
            val questions = listOf(
                MockTestQuestionEntity(
                    id = "q0", testId = testId, questionIndex = 0,
                    topic = "Arithmetic", sectionName = "Quantitative Ability",
                    questionText = "Q1 Quantitative?", optionsJson = """["1","2","3","4"]""",
                    correctOptionIndex = 0, explanation = "Exp 0"
                ),
                MockTestQuestionEntity(
                    id = "q1", testId = testId, questionIndex = 1,
                    topic = "Reading", sectionName = "VARC",
                    questionText = "Q2 VARC?", optionsJson = """["1","2","3","4"]""",
                    correctOptionIndex = 0, explanation = "Exp 1"
                ),
                MockTestQuestionEntity(
                    id = "q2", testId = testId, questionIndex = 2,
                    topic = "Puzzles", sectionName = "DILR",
                    questionText = "Q3 DILR?", optionsJson = """["1","2","3","4"]""",
                    correctOptionIndex = 0, explanation = "Exp 2"
                ),
                MockTestQuestionEntity(
                    id = "q3", testId = testId, questionIndex = 3,
                    topic = "Grammar", sectionName = "VARC",
                    questionText = "Q4 VARC?", optionsJson = """["1","2","3","4"]""",
                    correctOptionIndex = 0, explanation = "Exp 3"
                )
            )
            repo.saveMockTestWithQuestions(test, questions)

            val engine = createEngineWithAdapter(
                adapter = FakeBatchMockAdapter(AiProvider.GEMINI) { AiCompletionResponse("""{"questions":[]}""") },
                repo = repo,
                provider = AiProvider.GEMINI,
                model = "gemini-3.8-flash"
            )
            val vm = TakeMockTestViewModel(repo, engine)
            vm.loadTest(testId)

            var tries = 0
            while ((vm.uiState.value.isLoading || vm.uiState.value.totalQuestions < 4) && tries < 50) {
                kotlinx.coroutines.delay(20)
                tries++
            }

            val startState = vm.uiState.value
            assertEquals(0, startState.currentQuestionIndex)
            assertFalse(startState.strictSectionTimers)
            assertTrue(startState.lockedSections.isEmpty())
            assertFalse(startState.hasNextUnlockedSection)
            assertTrue((0 until 4).all { startState.isQuestionAccessible(it) })
            assertEquals(null, startState.prevAccessibleIndex)
            assertEquals(1, startState.nextAccessibleIndex)

            // Navigate forward through every question across sections, then all the way back to Q0
            vm.nextQuestion()
            assertEquals(1, vm.uiState.value.currentQuestionIndex)
            assertEquals(0, vm.uiState.value.prevAccessibleIndex)
            vm.nextQuestion()
            assertEquals(2, vm.uiState.value.currentQuestionIndex)
            assertEquals(1, vm.uiState.value.prevAccessibleIndex)
            vm.nextQuestion()
            assertEquals(3, vm.uiState.value.currentQuestionIndex)
            assertEquals(2, vm.uiState.value.prevAccessibleIndex)

            vm.prevQuestion()
            assertEquals(2, vm.uiState.value.currentQuestionIndex)
            vm.prevQuestion()
            assertEquals(1, vm.uiState.value.currentQuestionIndex)
            vm.prevQuestion()
            assertEquals(0, vm.uiState.value.currentQuestionIndex)

            // Jump to any section and advance without locking previous sections
            vm.selectSection(1) // DILR -> index 2
            assertEquals(2, vm.uiState.value.currentQuestionIndex)
            vm.advanceToNextSection() // Quantitative Ability -> index 0
            assertTrue(vm.uiState.value.lockedSections.isEmpty())
            vm.selectQuestion(3)
            assertEquals(3, vm.uiState.value.currentQuestionIndex)
            vm.selectQuestion(0)
            assertEquals(0, vm.uiState.value.currentQuestionIndex)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun testTakeMockTestViewModel_pauseAndResumeStopsTimerPersistsElapsedTimeAndBlocksMutations() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            val repo = InMemoryMockTestRepository()
            val testId = "pause-resume-test"
            val test = MockTestEntity(
                id = testId,
                pathId = "p-pause",
                title = "Pauseable Mock Exam",
                examCategory = ExamCategory.GENERAL,
                targetExamName = "Practice",
                totalQuestions = 2,
                timeLimitMinutes = 10,
                status = MockTestStatus.NOT_STARTED
            )
            val questions = listOf(
                MockTestQuestionEntity(
                    id = "pq0",
                    testId = testId,
                    questionIndex = 0,
                    topic = "Networking",
                    questionText = "Q1?",
                    optionsJson = """["A","B","C","D"]""",
                    correctOptionIndex = 0,
                    explanation = "Exp 0"
                ),
                MockTestQuestionEntity(
                    id = "pq1",
                    testId = testId,
                    questionIndex = 1,
                    topic = "Security",
                    questionText = "Q2?",
                    optionsJson = """["A","B","C","D"]""",
                    correctOptionIndex = 1,
                    explanation = "Exp 1"
                )
            )
            repo.saveMockTestWithQuestions(test, questions)

            val engine = createEngineWithAdapter(
                adapter = FakeBatchMockAdapter(AiProvider.GEMINI) { AiCompletionResponse("""{"questions":[]}""") },
                repo = repo,
                provider = AiProvider.GEMINI,
                model = "gemini-3.8-flash"
            )
            val vm = TakeMockTestViewModel(repo, engine)
            vm.loadTest(testId)

            var tries = 0
            while ((vm.uiState.value.isLoading || vm.uiState.value.totalQuestions < 2) && tries < 50) {
                kotlinx.coroutines.delay(20)
                tries++
            }
            assertTrue(vm.uiState.value.isTimerRunning)
            assertFalse(vm.uiState.value.isPaused)
            assertEquals(600, vm.uiState.value.remainingSeconds)

            // Wait for at least one timer tick
            tries = 0
            while (vm.uiState.value.remainingSeconds >= 600 && tries < 100) {
                kotlinx.coroutines.delay(25)
                tries++
            }
            assertTrue("Expected timer to tick below 600s", vm.uiState.value.remainingSeconds < 600)

            vm.openPalette()
            assertTrue(vm.uiState.value.showPalette)

            // Pause exam
            vm.pauseTest()
            val pausedRemaining = vm.uiState.value.remainingSeconds
            assertTrue(vm.uiState.value.isPaused)
            assertFalse(vm.uiState.value.isTimerRunning)
            assertFalse(vm.uiState.value.showPalette)

            // Wait for DB persistence of elapsed time
            tries = 0
            while ((repo.getMockTestById(testId)?.timeSpentSeconds ?: 0) != (600 - pausedRemaining) && tries < 50) {
                kotlinx.coroutines.delay(20)
                tries++
            }
            val savedPaused = repo.getMockTestById(testId)
            assertEquals(MockTestStatus.IN_PROGRESS, savedPaused?.status)
            assertEquals(600 - pausedRemaining, savedPaused?.timeSpentSeconds)
            assertEquals(
                600 - pausedRemaining,
                repo.getQuestionsForTest(testId).firstOrNull { it.id == "pq0" }?.timeSpentSeconds
            )

            // Mutations and navigation are blocked while paused
            vm.selectOption(1)
            vm.toggleFlag()
            vm.nextQuestion()
            vm.openPalette()
            assertEquals(0, vm.uiState.value.currentQuestionIndex)
            assertEquals(0, vm.uiState.value.answeredCount)
            assertEquals(0, vm.uiState.value.flaggedCount)
            assertFalse(vm.uiState.value.showPalette)

            // Timer stays stopped across > 1s while paused
            kotlinx.coroutines.delay(1200)
            assertTrue(vm.uiState.value.isPaused)
            assertFalse(vm.uiState.value.isTimerRunning)
            assertEquals(pausedRemaining, vm.uiState.value.remainingSeconds)

            // Resume exam and confirm timer ticks again
            vm.resumeTest()
            assertFalse(vm.uiState.value.isPaused)
            assertTrue(vm.uiState.value.isTimerRunning)

            tries = 0
            while (vm.uiState.value.remainingSeconds >= pausedRemaining && tries < 100) {
                kotlinx.coroutines.delay(25)
                tries++
            }
            assertTrue("Expected timer to resume ticking", vm.uiState.value.remainingSeconds < pausedRemaining)

            // Non-pausing checkpoint saves elapsed time without stopping the timer
            val remainingBeforeCheckpoint = vm.uiState.value.remainingSeconds
            vm.checkpointProgress()
            assertFalse(vm.uiState.value.isPaused)
            assertTrue(vm.uiState.value.isTimerRunning)
            tries = 0
            while ((repo.getMockTestById(testId)?.timeSpentSeconds ?: 0) != (600 - remainingBeforeCheckpoint) && tries < 50) {
                kotlinx.coroutines.delay(20)
                tries++
            }
            assertEquals(600 - remainingBeforeCheckpoint, repo.getMockTestById(testId)?.timeSpentSeconds)

            // Save & exit persists updated elapsed time and invokes callback
            val remainingAtExit = vm.uiState.value.remainingSeconds
            var exited = false
            vm.pauseAndExit { exited = true }
            tries = 0
            while (!exited && tries < 50) {
                kotlinx.coroutines.delay(20)
                tries++
            }
            assertTrue(exited)
            assertEquals(600 - remainingAtExit, repo.getMockTestById(testId)?.timeSpentSeconds)
            assertEquals(
                600 - remainingAtExit,
                repo.getQuestionsForTest(testId).firstOrNull { it.id == "pq0" }?.timeSpentSeconds
            )

            // Fresh ViewModel resumes from saved remaining time
            val vm2 = TakeMockTestViewModel(repo, engine)
            vm2.loadTest(testId)
            tries = 0
            while ((vm2.uiState.value.isLoading || vm2.uiState.value.totalQuestions < 2) && tries < 50) {
                kotlinx.coroutines.delay(20)
                tries++
            }
            assertFalse(vm2.uiState.value.isPaused)
            assertEquals(remainingAtExit, vm2.uiState.value.remainingSeconds)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun testCourseDomainFallbackPersistsAndDrivesChapterStreamingWithoutChapterOverride() = runBlocking {
        val repo = InMemoryMockTestRepository()
        var capturedSystem = ""
        var capturedPrompt = ""
        val adapter = object : AiProviderAdapter {
            override val provider = AiProvider.GEMINI
            override suspend fun generateContent(model: String, systemInstruction: String, prompt: String, isJson: Boolean): String =
                generateContentDetailed(model, systemInstruction, prompt, isJson, null).text
            override suspend fun generateContentWithMaxTokens(model: String, systemInstruction: String, prompt: String, isJson: Boolean, maxOutputTokens: Int?): String =
                generateContentDetailed(model, systemInstruction, prompt, isJson, maxOutputTokens).text
            override suspend fun generateContentDetailed(model: String, systemInstruction: String, prompt: String, isJson: Boolean, maxOutputTokens: Int?): AiCompletionResponse {
                return AiCompletionResponse(
                    """
                    {
                      "title": "Flake Mastery",
                      "topic": "NixOS Flakes",
                      "domain": "SOFTWARE_AND_CS",
                      "userLevel": "BEGINNER",
                      "targetAudience": "Engineers",
                      "estimatedTotalHours": 4.0,
                      "prerequisites": [],
                      "modules": [
                        {
                          "title": "Module 1: Pure Builds",
                          "summary": "Core ideas",
                          "chapters": [
                            {
                              "title": "The Philosophy & Epistemology of Pure Functions",
                              "estimatedMinutes": 20,
                              "summary": "Pure functional configuration",
                              "keyConcepts": ["Purity"]
                            }
                          ]
                        }
                      ]
                    }
                    """.trimIndent()
                )
            }
            override fun streamGenerateContent(model: String, systemInstruction: String, prompt: String): Flow<String> {
                capturedSystem = systemInstruction
                capturedPrompt = prompt
                return flowOf("# Pure Builds\n```nix\n{}\n```")
            }
            override suspend fun testConnection() = ConnectionTestResult(true, "OK")
            override suspend fun fetchLiveModels(): Result<List<String>> = Result.success(emptyList())
            override fun getCapabilities(model: String) = ModelCapability(
                modelId = model,
                displayName = model,
                maxOutputTokens = MockTestBatchPlanner.defaultMaxOutputTokensFor(provider, model)
            )
        }
        val engine = createEngineWithAdapter(adapter, repo, AiProvider.GEMINI, "gemini-3.8-flash")
        val syllabus = engine.generateSyllabus(
            topic = "NixOS Flakes",
            userLevel = "BEGINNER",
            answers = emptyMap()
        ).getOrThrow()

        assertEquals("SOFTWARE_AND_CS", syllabus.domain)
        val pathId = engine.persistGeneratedSyllabus(syllabus)
        val savedPath = repo.getStudyPathWithModules(pathId)!!
        assertEquals("SOFTWARE_AND_CS", savedPath.studyPath.domain)

        val chapterId = savedPath.allChapters.single().id
        val chunks = mutableListOf<String>()
        engine.streamChapterContent(chapterId).collect { chunks.add(it) }

        assertFalse("Persisted SOFTWARE_AND_CS domain must avoid non-code system rule", capturedSystem.contains("DISCIPLINE INTEGRITY & NON-PROGRAMMING RULE"))
        assertTrue("Persisted SOFTWARE_AND_CS must include TECHNICAL COURSE RULE", capturedSystem.contains("TECHNICAL COURSE RULE:"))
        assertFalse("Humanities chapter title must not inject humanities prompt blueprint", capturedPrompt.contains("## 🧠 The Central Question & Human Intuition"))
        assertTrue("CS beginner chapter prompt should be used", capturedPrompt.contains("## 💻 Step-by-Step Examples (From Zero to Working Code)"))
    }

    @Test
    fun testGetEffectiveSystemInstructionTechnicalRuleAndNormalizeLevel() {
        val repo = InMemoryMockTestRepository()
        val engine = createEngineWithAdapter(
            adapter = FakeBatchMockAdapter(AiProvider.GEMINI) { AiCompletionResponse("") },
            repo = repo,
            provider = AiProvider.GEMINI,
            model = "gemini-3.8-flash"
        )
        val prefs = UserPreferences()

        val masterCsSystem = engine.buildSystemInstruction(
            prefs = prefs,
            userLevel = "MASTER",
            domain = org.opened.app.core.ai.AcademicDomain.SOFTWARE_AND_CS
        )
        assertTrue(masterCsSystem.contains("TECHNICAL COURSE RULE:"))
        assertTrue(masterCsSystem.contains("No everyday-life analogies (rooms, kitchens, libraries) for intermediate/advanced learners."))
        assertTrue(masterCsSystem.contains("Code blocks are required and expected in this course."))
        assertTrue(masterCsSystem.contains("senior practitioner's handbook or official documentation"))
        assertFalse("MASTER must not trigger COMPLETE BEGINNER rule", masterCsSystem.contains("COMPLETE BEGINNER"))

        val unknownCsSystem = engine.buildSystemInstruction(
            prefs = prefs,
            userLevel = "CUSTOM_UNKNOWN",
            domain = org.opened.app.core.ai.AcademicDomain.SOFTWARE_AND_CS
        )
        assertTrue(unknownCsSystem.contains("TECHNICAL COURSE RULE:"))
        assertFalse("Unknown level must not trigger COMPLETE BEGINNER rule", unknownCsSystem.contains("COMPLETE BEGINNER"))

        val introCsSystem = engine.buildSystemInstruction(
            prefs = prefs,
            userLevel = "Introductory",
            domain = org.opened.app.core.ai.AcademicDomain.SOFTWARE_AND_CS
        )
        assertTrue(introCsSystem.contains("TECHNICAL COURSE RULE:"))
        assertTrue(introCsSystem.contains("COMPLETE BEGINNER"))

        val humanitiesSystem = engine.buildSystemInstruction(
            prefs = prefs,
            userLevel = "INTERMEDIATE",
            domain = org.opened.app.core.ai.AcademicDomain.PHILOSOPHY_PSYCHOLOGY_AND_HUMANITIES
        )
        assertFalse("Non-CS domain must not include TECHNICAL COURSE RULE", humanitiesSystem.contains("TECHNICAL COURSE RULE:"))
        assertTrue(humanitiesSystem.contains("DISCIPLINE INTEGRITY & NON-PROGRAMMING RULE:"))
    }

    @Test
    fun testBuildSystemInstructionLayeringAndTutorPersonaOverride() {
        val repo = InMemoryMockTestRepository()
        val engine = createEngineWithAdapter(
            adapter = FakeBatchMockAdapter(AiProvider.GEMINI) { AiCompletionResponse("") },
            repo = repo,
            provider = AiProvider.GEMINI,
            model = "gemini-3.8-flash"
        )
        val prefs = UserPreferences(
            customSystemInstructions = "Global rule: end each section with a summary table.",
            learningLanguage = "Spanish",
            bilingualTerminologyEnabled = true
        )
        val layered = engine.buildSystemInstruction(
            prefs = prefs,
            userLevel = "INTERMEDIATE",
            domain = org.opened.app.core.ai.AcademicDomain.LIFE_SCIENCES_AND_MEDICINE,
            tutorPersonaOverride = "BIOLOGY",
            customInstructionsOverride = "Course rule: emphasize clinical case correlations."
        )
        val baseIdx = layered.indexOf(UserPreferences.DEFAULT_SYSTEM_INSTRUCTIONS)
        val personaIdx = layered.indexOf(org.opened.app.core.ai.TutorPersonaRegistry.BIOLOGY.instruction)
        val globalIdx = layered.indexOf("Global rule: end each section with a summary table.")
        val courseIdx = layered.indexOf("Course rule: emphasize clinical case correlations.")

        assertTrue("Base identity must be present", baseIdx >= 0)
        assertTrue("TutorPersona must follow base", personaIdx > baseIdx)
        assertTrue("Global instructions must follow persona", globalIdx > personaIdx)
        assertTrue("Course instructions must follow global", courseIdx > globalIdx)
        assertTrue(layered.contains("takes precedence over global custom instructions"))
        assertTrue("Bilingual typo must be fixed", layered.contains("'Termino (English Term)'"))
        assertFalse("Must not contain stray escaped dollar-quote", layered.contains("\\$'"))

        val customPersona = engine.buildSystemInstruction(
            prefs = UserPreferences(),
            userLevel = "INTERMEDIATE",
            domain = org.opened.app.core.ai.AcademicDomain.SOFTWARE_AND_CS,
            tutorPersonaOverride = "CUSTOM"
        )
        assertFalse(customPersona.contains("TUTOR PERSONA:"))

        val literalPersona = engine.buildSystemInstruction(
            prefs = UserPreferences(),
            userLevel = "INTERMEDIATE",
            domain = org.opened.app.core.ai.AcademicDomain.SOFTWARE_AND_CS,
            tutorPersonaOverride = "Teach strictly via RFC walkthroughs."
        )
        assertTrue(literalPersona.contains("TUTOR PERSONA:\nTeach strictly via RFC walkthroughs."))
    }

    @Test
    fun testSanitizeNonCsCodeBlocksAndExplicitCodeDetection() {
        val repo = InMemoryMockTestRepository()
        val engine = createEngineWithAdapter(
            adapter = FakeBatchMockAdapter(AiProvider.GEMINI) { AiCompletionResponse("") },
            repo = repo,
            provider = AiProvider.GEMINI,
            model = "gemini-3.8-flash"
        )
        val markdown = """
            ```python
            print("hello")
            ```
            ```mermaid
            flowchart TD
                A --> B
            ```
            ```diagram
            flowchart LR
                X --> Y
            ```
            ```math
            E = mc^2
            ```
            ```chart
            bar: A=10, B=20
            ```
        """.trimIndent()
        val sanitized = engine.sanitizeNonCsCodeBlocks(markdown)
        assertFalse("python block must be sanitized", sanitized.contains("```python"))
        assertTrue(sanitized.contains("> [!NOTE] Conceptual Model"))
        assertTrue("mermaid must be preserved", sanitized.contains("```mermaid"))
        assertTrue("diagram must be preserved", sanitized.contains("```diagram"))
        assertTrue("math must be preserved", sanitized.contains("```math"))
        assertTrue("chart must be preserved", sanitized.contains("```chart"))

        assertTrue(engine.customPromptExplicitlyRequestsCode("Include Python code snippets to verify integrals."))
        assertTrue(engine.customPromptExplicitlyRequestsCode("Do not use jargon. Include Python code examples."))
        assertFalse(engine.customPromptExplicitlyRequestsCode("Do not include code or programming scripts."))
        assertFalse(engine.customPromptExplicitlyRequestsCode("No code examples please."))
    }

    @Test
    fun testExpandCourseSyllabusRetainsCustomPromptAndSocraticPropagatesUserLevel() = kotlinx.coroutines.test.runTest {
        val repo = InMemoryMockTestRepository()
        var capturedSystem = ""
        val adapter = FakeBatchMockAdapter(AiProvider.GEMINI) { _, sys ->
            capturedSystem = sys
            AiCompletionResponse(
                """{"modules":[{"title":"Module 2: Next","summary":"More","chapters":[{"title":"Ch 2","estimatedMinutes":20,"summary":"S","keyConcepts":["K"]}]}]}"""
            )
        }
        val engine = createEngineWithAdapter(
            adapter = adapter,
            repo = repo,
            provider = AiProvider.GEMINI,
            model = "gemini-3.8-flash"
        )
        val pathId = "path-prompt-test"
        val chId = "ch-1"
        repo.saveStudyPathWithModules(
            StudyPathEntity(
                id = pathId,
                title = "Cloud Ops",
                topic = "Kubernetes",
                userLevel = "BEGINNER",
                learningGoalsJson = "[]",
                customPrompt = "Always ground explanations in post-mortem incident reviews."
            ),
            listOf(
                ModuleEntity(id = "mod-1", pathId = pathId, title = "Module 1", orderIndex = 0, summary = "Basics") to listOf(
                    ChapterEntity(id = chId, moduleId = "mod-1", pathId = pathId, title = "Pods", orderIndex = 0, markdownContent = "Pod content", summary = "Intro")
                )
            )
        )

        engine.expandCourseSyllabus(pathId).getOrThrow()
        assertTrue("expandCourseSyllabus must retain studyPath.customPrompt", capturedSystem.contains("Always ground explanations in post-mortem incident reviews."))

        capturedSystem = ""
        engine.askSocraticQuestion(chId, "Why use a Pod?").getOrThrow()
        assertTrue("askSocraticQuestion must propagate BEGINNER userLevel", capturedSystem.contains("COMPLETE BEGINNER"))

        repo.saveStudyPath(repo.studyPaths[pathId]!!.copy(userLevel = "ADVANCED"))
        capturedSystem = ""
        engine.askSocraticQuestion(chId, "How does kubelet sync Pod status?").getOrThrow()
        assertFalse("askSocraticQuestion must propagate ADVANCED userLevel", capturedSystem.contains("COMPLETE BEGINNER"))
    }

    @Test
    fun testMockTestPromptPersistenceAndPerTestCustomPromptReuse() = kotlinx.coroutines.test.runTest {
        val repo = InMemoryMockTestRepository()
        val pathId = "path-prompt-test"
        repo.saveStudyPath(
            StudyPathEntity(
                id = pathId,
                title = "Cloud Networking",
                topic = "AWS VPC & Routing",
                userLevel = "INTERMEDIATE",
                learningGoalsJson = "[]",
                customPrompt = "COURSE_DEFAULT_DIRECTIVE"
            )
        )

        var callCounter = 0
        val seenPrompts = mutableListOf<String>()
        val prefs = FakePrefsStore(
            UserPreferences(
                selectedProvider = AiProvider.GEMINI.id,
                selectedModel = "gemini-2.5-flash",
                selectionMode = "manual",
                customSystemInstructions = "SYSTEM_STRICT_REVIEWER"
            )
        )
        val keyStore = FakeKeyStore("gemini-2.5-flash")
        val adapter = FakeBatchMockAdapter(AiProvider.GEMINI) { prompt, _ ->
            seenPrompts += prompt
            callCounter++
            val json = """{"questions":[{"topic":"VPC","question":"Generated VPC question $callCounter?","type":"SINGLE_CHOICE","options":["A","B","C","D"],"correctIndex":0,"correctAnswers":["A"],"explanation":"Valid."}]}"""
            AiCompletionResponse(text = json, wasTruncated = false)
        }
        val registry = AiCapabilityRegistry(
            geminiProvider = adapter,
            anthropicProvider = null,
            openAiProvider = null,
            ollamaCompatibleProvider = null,
            tokenUsageTracker = TokenUsageTracker()
        )
        val engine = AiLearningEngine(MultiAiClient(registry, keyStore, prefs), repo, prefs)

        // 1. Fresh generation persists per-test customPrompt + exact rendered batch prompt & system instruction
        val test = engine.generateFullMockTest(
            pathId = pathId,
            title = "VPC Drill",
            examCategory = ExamCategory.CERTIFICATION,
            targetExamName = "AWS SAA-C03",
            totalQuestions = 1,
            timeLimitMinutes = 10,
            customPrompt = "PER_TEST_DIRECTIVE_ONLY"
        ).getOrThrow()

        assertEquals("PER_TEST_DIRECTIVE_ONLY", test.customPrompt)
        val initialPrompts = repo.getPromptsForTest(test.id)
        assertEquals(1, initialPrompts.size)
        assertEquals(1, initialPrompts.first().batchNumber)
        assertEquals("SYSTEM_STRICT_REVIEWER", initialPrompts.first().systemInstruction)
        assertTrue(initialPrompts.first().promptText.contains("PER_TEST_DIRECTIVE_ONLY"))
        assertFalse(initialPrompts.first().promptText.contains("COURSE_DEFAULT_DIRECTIVE"))
        assertEquals(seenPrompts.last(), initialPrompts.first().promptText)

        // 2. Resume appends batch prompt with offset while reusing test.customPrompt (not course default)
        repo.upsertMockTestHeader(test.copy(totalQuestions = 2, status = MockTestStatus.PARTIAL))
        engine.resumeOrRegenerateExistingTest(test.id, resetExisting = false).getOrThrow()
        val afterResumePrompts = repo.getPromptsForTest(test.id)
        assertEquals(2, afterResumePrompts.size)
        assertEquals(listOf(1, 2), afterResumePrompts.map { it.batchNumber })
        assertTrue(afterResumePrompts[1].promptText.contains("PER_TEST_DIRECTIVE_ONLY"))
        assertFalse(afterResumePrompts[1].promptText.contains("COURSE_DEFAULT_DIRECTIVE"))

        // 3. Single-question regeneration also reuses test.customPrompt
        val qId = repo.getQuestionsForTest(test.id).first().id
        val seenBeforeRegen = seenPrompts.size
        engine.regenerateSingleQuestion(test.id, qId, "Too vague").getOrThrow()
        assertTrue(seenPrompts.size > seenBeforeRegen)
        assertTrue(seenPrompts.last().contains("PER_TEST_DIRECTIVE_ONLY"))
        assertFalse(seenPrompts.last().contains("COURSE_DEFAULT_DIRECTIVE"))

        // 4. Full regeneration (resetExisting = true) replaces prior prompt rows cleanly starting at batch 1
        engine.resumeOrRegenerateExistingTest(test.id, resetExisting = true).getOrThrow()
        val afterResetPrompts = repo.getPromptsForTest(test.id)
        assertEquals(1, afterResetPrompts.size)
        assertEquals(1, afterResetPrompts.first().batchNumber)
        assertTrue(afterResetPrompts.first().promptText.contains("PER_TEST_DIRECTIVE_ONLY"))

        // 5. Deleting mock test cascades to saved prompts
        repo.deleteMockTest(test.id)
        assertTrue(repo.getPromptsForTest(test.id).isEmpty())
    }

    private fun createEngineWithAdapter(
        adapter: AiProviderAdapter,
        repo: OpenEDRepository,
        provider: AiProvider,
        model: String
    ): AiLearningEngine {
        val prefs = FakePrefsStore(UserPreferences(selectedProvider = provider.id, selectedModel = model, selectionMode = "manual"))
        val keyStore = FakeKeyStore(model)
        val tracker = TokenUsageTracker()
        val registry = AiCapabilityRegistry(
            geminiProvider = if (provider == AiProvider.GEMINI) adapter else null,
            anthropicProvider = if (provider == AiProvider.CLAUDE) adapter else null,
            openAiProvider = if (provider == AiProvider.OPENAI) adapter else null,
            ollamaCompatibleProvider = if (provider == AiProvider.CUSTOM) adapter else null,
            tokenUsageTracker = tracker
        )
        val client = MultiAiClient(registry, keyStore, prefs)
        return AiLearningEngine(client, repo, prefs)
    }

    private class FakeBatchMockAdapter(
        override val provider: AiProvider,
        private val onPromptWithSystem: suspend (String, String) -> AiCompletionResponse
    ) : AiProviderAdapter {
        constructor(
            provider: AiProvider,
            onPrompt: suspend (String) -> AiCompletionResponse
        ) : this(provider, { prompt, _ -> onPrompt(prompt) })

        override suspend fun generateContent(model: String, systemInstruction: String, prompt: String, isJson: Boolean): String =
            generateContentDetailed(model, systemInstruction, prompt, isJson, null).text

        override suspend fun generateContentWithMaxTokens(model: String, systemInstruction: String, prompt: String, isJson: Boolean, maxOutputTokens: Int?): String =
            generateContentDetailed(model, systemInstruction, prompt, isJson, maxOutputTokens).text

        override suspend fun generateContentDetailed(model: String, systemInstruction: String, prompt: String, isJson: Boolean, maxOutputTokens: Int?): AiCompletionResponse =
            onPromptWithSystem(prompt, systemInstruction)

        override fun streamGenerateContent(model: String, systemInstruction: String, prompt: String): Flow<String> = emptyFlow()
        override suspend fun testConnection() = ConnectionTestResult(true, "OK")
        override suspend fun fetchLiveModels(): Result<List<String>> = Result.success(emptyList())
        override fun getCapabilities(model: String) = ModelCapability(
            modelId = model,
            displayName = model,
            maxOutputTokens = MockTestBatchPlanner.defaultMaxOutputTokensFor(provider, model)
        )
    }

    private class FakePrefsStore(initial: UserPreferences) : UserPreferencesStore {
        override val userPreferencesFlow: Flow<UserPreferences> = flowOf(initial)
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

    private class FakeKeyStore(private val model: String) : ApiKeyStore {
        override val activeApiKey: StateFlow<String?> = MutableStateFlow("test-key")
        override val activeModel: StateFlow<String> = MutableStateFlow(model)
        override fun warmUp() {}
        override fun getApiKeyForProvider(provider: AiProvider): String = "test-key"
        override fun saveApiKeyForProvider(provider: AiProvider, apiKey: String) {}
        override fun clearApiKeyForProvider(provider: AiProvider) {}
        override fun hasApiKeyForProvider(provider: AiProvider): Boolean = true
        override fun getModelForProvider(provider: AiProvider): String = model
        override fun saveModelForProvider(provider: AiProvider, model: String) {}
        override fun getCustomBaseUrl(): String = ""
        override fun saveCustomBaseUrl(url: String) {}
        override fun getApiKey(): String = "test-key"
        override fun saveApiKey(apiKey: String) {}
        override fun clearApiKey() {}
        override fun hasApiKey(): Boolean = true
    }

    private class InMemoryMockTestRepository : OpenEDRepository {
        val studyPaths = linkedMapOf<String, StudyPathEntity>()
        val studyPathModules = linkedMapOf<String, List<ModuleWithChapters>>()
        val tests = linkedMapOf<String, MockTestEntity>()
        val questions = linkedMapOf<String, MockTestQuestionEntity>()
        val prompts = linkedMapOf<String, org.opened.app.core.database.entity.MockTestPromptEntity>()
        private val changeTick = MutableStateFlow(0)

        private fun bump() { changeTick.value += 1 }

        private fun allPathsSnapshot(): List<StudyPathWithModules> =
            studyPaths.values.map { p -> StudyPathWithModules(p, studyPathModules[p.id].orEmpty()) }

        override fun getAllStudyPathsFlow(): Flow<List<StudyPathWithModules>> = changeTick.map { allPathsSnapshot() }
        override fun getVisibleStudyPathsFlow(): Flow<List<StudyPathWithModules>> =
            getAllStudyPathsFlow().map { paths -> paths.filterNot { it.isExamPrepAnchor } }
        override fun getStudyPathSummariesFlow(): Flow<List<StudyPathSummary>> =
            changeTick.map { allPathsSnapshot().map { it.toSummary() } }
        override fun getVisibleCoursesFlow(): Flow<List<StudyPathSummary>> =
            getStudyPathSummariesFlow().map { paths -> paths.filterNot { it.isExamPrepAnchor } }
        override fun getStudyPathWithModulesFlow(pathId: String): Flow<StudyPathWithModules?> =
            changeTick.map { studyPaths[pathId]?.let { StudyPathWithModules(it, studyPathModules[pathId].orEmpty()) } }
        override suspend fun getStudyPathWithModules(pathId: String): StudyPathWithModules? =
            studyPaths[pathId]?.let { StudyPathWithModules(it, studyPathModules[pathId].orEmpty()) }
        override suspend fun saveStudyPath(path: StudyPathEntity) {
            studyPaths[path.id] = path
            bump()
        }
        override suspend fun saveStudyPathWithModules(path: StudyPathEntity, modulesWithChapters: List<Pair<ModuleEntity, List<ChapterEntity>>>) {
            studyPaths[path.id] = path
            studyPathModules[path.id] = modulesWithChapters.map { (m, chs) -> ModuleWithChapters(m, chs) }
            bump()
        }
        override suspend fun appendModulesWithChapters(pathId: String, modulesWithChapters: List<Pair<ModuleEntity, List<ChapterEntity>>>) {
            val existing = studyPathModules[pathId].orEmpty().toMutableList()
            existing.addAll(modulesWithChapters.map { (m, chs) -> ModuleWithChapters(m, chs) })
            studyPathModules[pathId] = existing
            bump()
        }
        override suspend fun resolveOrCreateExamPrepPath(courseName: String): String {
            val trimmed = courseName.trim()
            val existing = findMatchingPath(trimmed, allPathsSnapshot().map { it.toSummary() })
            if (existing != null) return existing.studyPath.id
            val newId = "anchor-${studyPaths.size + 1}-${trimmed.lowercase().replace(' ', '_')}"
            studyPaths[newId] = StudyPathEntity(
                id = newId,
                title = trimmed,
                topic = trimmed,
                userLevel = StudyPathEntity.LEVEL_EXAM_PREP,
                learningGoalsJson = "[]"
            )
            bump()
            return newId
        }
        override suspend fun promoteStudyPathWithModules(
            pathId: String,
            promotedUserLevel: String,
            learningGoalsJson: String,
            modulesWithChapters: List<Pair<ModuleEntity, List<ChapterEntity>>>,
            promotedDomain: String?
        ) {
            val existing = studyPaths[pathId]
            if (existing != null) {
                studyPaths[pathId] = existing.copy(
                    userLevel = promotedUserLevel,
                    learningGoalsJson = learningGoalsJson,
                    domain = promotedDomain?.takeIf { it.isNotBlank() } ?: existing.domain
                )
            }
            val current = studyPathModules[pathId].orEmpty().toMutableList()
            current.addAll(modulesWithChapters.map { (m, chs) -> ModuleWithChapters(m, chs) })
            studyPathModules[pathId] = current
            bump()
        }
        override suspend fun deleteStudyPath(pathId: String) {
            studyPaths.remove(pathId)
            studyPathModules.remove(pathId)
            bump()
        }
        override fun getChapterWithDetailsFlow(chapterId: String): Flow<ChapterWithDetails?> = flowOf(null)
        override suspend fun getChapterWithDetails(chapterId: String): ChapterWithDetails? = null
        override suspend fun getChapter(chapterId: String): ChapterEntity? =
            studyPathModules.values.flatten().flatMap { it.chapters }.firstOrNull { it.id == chapterId }
        override suspend fun updateChapterContent(chapterId: String, content: String, status: ChapterStatus) {
            for ((pid, mods) in studyPathModules) {
                var changed = false
                val updated = mods.map { mw ->
                    if (mw.chapters.any { it.id == chapterId }) {
                        changed = true
                        mw.copy(chapters = mw.chapters.map { ch ->
                            if (ch.id == chapterId) ch.copy(markdownContent = content, status = status) else ch
                        })
                    } else mw
                }
                if (changed) studyPathModules[pid] = updated
            }
        }
        override suspend fun updateChapterStatus(chapterId: String, status: ChapterStatus) {}
        override suspend fun addChapterRevision(chapterId: String, previousMarkdown: String, changeReason: String): ChapterRevisionEntity =
            throw UnsupportedOperationException()
        override suspend fun addChapterQa(chapterId: String, userQuestion: String, aiAnswer: String): ChapterQaEntity =
            ChapterQaEntity(
                id = "qa-${System.nanoTime()}",
                chapterId = chapterId,
                userQuestion = userQuestion,
                aiAnswer = aiAnswer
            )
        override suspend fun markQaAsMerged(qaId: String, isMerged: Boolean) {}
        override suspend fun syncChapterLinks(chapterId: String, content: String) {}
        override suspend fun findChapterByTitle(title: String): ChapterEntity? = null
        override suspend fun createTangentChapter(sourceChapterId: String, tangentTitle: String): ChapterEntity =
            throw UnsupportedOperationException()
        override suspend fun recalculatePathProgress(pathId: String) {}
        override suspend fun search(query: String): List<SearchResultItem> = emptyList()
        override fun getMasteryQuizzesFlow(chapterId: String): Flow<List<MasteryQuizEntity>> = emptyFlow()
        override suspend fun saveMasteryQuiz(quiz: MasteryQuizEntity) {}
        override suspend fun getAllQuizzes(): List<MasteryQuizEntity> = emptyList()
        override fun getObjectivesForChapterFlow(chapterId: String): Flow<List<LearningObjectiveEntity>> = emptyFlow()
        override suspend fun saveObjectives(objectives: List<LearningObjectiveEntity>) {}
        override suspend fun updateObjective(objective: LearningObjectiveEntity) {}
        override fun getWeakObjectivesFlow(): Flow<List<LearningObjectiveEntity>> = emptyFlow()
        override suspend fun recordMistake(mistake: MistakeRecordEntity) {}
        override suspend fun getMistakesForChapter(chapterId: String): List<MistakeRecordEntity> = emptyList()
        override fun getMistakesForPathFlow(pathId: String): Flow<List<MistakeRecordEntity>> = emptyFlow()
        override suspend fun saveRemedialLesson(lesson: RemedialLessonEntity) {}
        override fun getRemedialLessonsForChapterFlow(chapterId: String): Flow<List<RemedialLessonEntity>> = emptyFlow()
        override fun getPendingRemedialLessonsFlow(): Flow<List<RemedialLessonEntity>> = emptyFlow()
        override suspend fun markRemedialLessonCompleted(lessonId: String) {}
        override fun getAllDocumentsFlow(): Flow<List<DocumentEntity>> = emptyFlow()
        override suspend fun getDocumentById(id: String): DocumentEntity? = null
        override suspend fun saveDocumentWithChunks(doc: DocumentEntity, chunks: List<DocumentChunkEntity>) {}
        override suspend fun getChunksForDocument(documentId: String): List<DocumentChunkEntity> = emptyList()
        override suspend fun getChunksForDocuments(documentIds: List<String>): List<DocumentChunkEntity> = emptyList()
        override suspend fun searchDocumentChunks(query: String, limit: Int): List<DocumentChunkEntity> = emptyList()
        override suspend fun deleteDocument(documentId: String) {}
        override suspend fun getAllTombstones(): List<SyncTombstoneEntity> = emptyList()
        override suspend fun recordTombstone(entityType: String, entityId: String) {}
        override suspend fun getAllChapterLinkNodes(): List<ChapterLinkNode> = emptyList()
        override fun getAllMockTestsFlow(): Flow<List<MockTestEntity>> = changeTick.map { tests.values.toList() }
        override fun getMockTestsForPathFlow(pathId: String): Flow<List<MockTestEntity>> =
            changeTick.map { tests.values.filter { it.pathId == pathId } }
        override suspend fun getMockTestById(id: String): MockTestEntity? = tests[id]
        override suspend fun getQuestionsForTest(testId: String): List<MockTestQuestionEntity> =
            questions.values.filter { it.testId == testId }.sortedBy { it.questionIndex }
        override suspend fun getQuestionsForPath(pathId: String): List<MockTestQuestionEntity> {
            val testIds = tests.values.filter { it.pathId == pathId }.map { it.id }.toSet()
            return questions.values.filter { it.testId in testIds }.sortedBy { it.questionIndex }
        }
        override suspend fun getMockTestWithQuestions(id: String): MockTestWithQuestions? =
            tests[id]?.let { MockTestWithQuestions(it, getQuestionsForTest(id)) }
        override fun getMockTestWithQuestionsFlow(id: String): Flow<MockTestWithQuestions?> =
            changeTick.map { tests[id]?.let { MockTestWithQuestions(it, getQuestionsForTest(id)) } }
        override fun getMockTestQuestionCountsFlow(): Flow<Map<String, Int>> =
            changeTick.map { questions.values.groupingBy { it.testId }.eachCount() }
        override suspend fun upsertMockTestHeader(test: MockTestEntity) { tests[test.id] = test; bump() }
        override suspend fun markStaleGeneratingMockTestsPartial(activeTestIds: Set<String>) {
            var changed = false
            tests.replaceAll { id, entity ->
                if (id in activeTestIds) return@replaceAll entity
                val savedCount = questions.values.count { it.testId == id }
                when {
                    (entity.status == MockTestStatus.GENERATING || entity.status == MockTestStatus.PARTIAL) &&
                        entity.totalQuestions > 0 && savedCount >= entity.totalQuestions -> {
                        changed = true
                        val healed = if (entity.totalAnswered > 0 || entity.timeSpentSeconds > 0) {
                            MockTestStatus.IN_PROGRESS
                        } else {
                            MockTestStatus.NOT_STARTED
                        }
                        entity.copy(status = healed)
                    }
                    entity.status == MockTestStatus.GENERATING -> {
                        changed = true
                        entity.copy(status = MockTestStatus.PARTIAL)
                    }
                    else -> entity
                }
            }
            if (changed) bump()
        }
        override suspend fun appendMockTestQuestions(questions: List<MockTestQuestionEntity>) {
            for (q in questions) this.questions.putIfAbsent(q.id, q)
            bump()
        }
        override suspend fun deleteQuestionsForTest(testId: String) {
            this.questions.entries.removeIf { it.value.testId == testId }
            bump()
        }
        override suspend fun saveMockTestWithQuestions(test: MockTestEntity, questions: List<MockTestQuestionEntity>) {
            tests[test.id] = test
            for (q in questions) this.questions.putIfAbsent(q.id, q)
            bump()
        }
        override suspend fun updateMockTest(test: MockTestEntity) { tests[test.id] = test; bump() }
        override suspend fun answerMockTestQuestion(questionId: String, selectedOptionIndex: Int, userSelectedAnswers: List<String>) {}
        override suspend fun resetMockTestQuestions(testId: String) {}
        override suspend fun toggleQuestionFlag(questionId: String, isFlagged: Boolean) {}
        override suspend fun updateQuestionTimingAndVisit(questionId: String, timeSpentSeconds: Int, isVisited: Boolean) {
            questions[questionId]?.let { questions[questionId] = it.copy(timeSpentSeconds = timeSpentSeconds, isVisited = isVisited) }
        }
        override suspend fun replaceMockTestQuestion(question: MockTestQuestionEntity) {
            questions[question.id] = question
            bump()
        }
        override suspend fun saveMockTestPrompt(prompt: org.opened.app.core.database.entity.MockTestPromptEntity) {
            prompts.entries.removeIf { it.value.testId == prompt.testId && it.value.batchNumber == prompt.batchNumber && it.key != prompt.id }
            prompts[prompt.id] = prompt
        }
        override suspend fun getPromptsForTest(testId: String): List<org.opened.app.core.database.entity.MockTestPromptEntity> =
            prompts.values.filter { it.testId == testId }.sortedBy { it.batchNumber }
        override suspend fun deletePromptsForTest(testId: String) {
            prompts.entries.removeIf { it.value.testId == testId }
        }
        private val attempts = java.util.concurrent.ConcurrentHashMap<String, org.opened.app.core.database.entity.MockTestAttemptEntity>()
        private val aiUsageLogs = java.util.concurrent.ConcurrentHashMap<String, org.opened.app.core.database.entity.AiUsageLogEntity>()
        private val examPlans = java.util.concurrent.ConcurrentHashMap<String, org.opened.app.core.database.entity.ExamPlanEntity>()
        private val planTasks = java.util.concurrent.ConcurrentHashMap<String, org.opened.app.core.database.entity.StudyPlanTaskEntity>()
        override suspend fun recordMockTestAttempt(attempt: org.opened.app.core.database.entity.MockTestAttemptEntity) { attempts[attempt.id] = attempt; bump() }
        override fun getAllMockTestAttemptsFlow(): Flow<List<org.opened.app.core.database.entity.MockTestAttemptEntity>> =
            changeTick.map { attempts.values.sortedByDescending { it.completedAt } }
        override fun getMockTestAttemptsForPathFlow(pathId: String): Flow<List<org.opened.app.core.database.entity.MockTestAttemptEntity>> =
            changeTick.map { attempts.values.filter { it.pathId == pathId }.sortedByDescending { it.completedAt } }
        override fun getMockTestAttemptsForTestFlow(testId: String): Flow<List<org.opened.app.core.database.entity.MockTestAttemptEntity>> =
            changeTick.map { attempts.values.filter { it.testId == testId }.sortedByDescending { it.completedAt } }
        override suspend fun recordAiUsageLog(log: org.opened.app.core.database.entity.AiUsageLogEntity) { aiUsageLogs[log.id] = log; bump() }
        override fun getAllAiUsageLogsFlow(): Flow<List<org.opened.app.core.database.entity.AiUsageLogEntity>> =
            changeTick.map { aiUsageLogs.values.sortedByDescending { it.timestamp } }
        override fun getAiUsageLogsForTestFlow(testId: String): Flow<List<org.opened.app.core.database.entity.AiUsageLogEntity>> =
            changeTick.map { aiUsageLogs.values.filter { it.testId == testId }.sortedByDescending { it.timestamp } }
        override suspend fun clearAiUsageLogs() { aiUsageLogs.clear(); bump() }
        override fun getAllExamPlansFlow(): Flow<List<org.opened.app.core.database.entity.ExamPlanEntity>> =
            changeTick.map { examPlans.values.sortedBy { it.targetExamDateMillis } }
        override suspend fun getAllExamPlans(): List<org.opened.app.core.database.entity.ExamPlanEntity> =
            examPlans.values.sortedBy { it.targetExamDateMillis }
        override suspend fun getExamPlanById(id: String): org.opened.app.core.database.entity.ExamPlanEntity? = examPlans[id]
        override suspend fun saveExamPlanWithTasks(
            plan: org.opened.app.core.database.entity.ExamPlanEntity,
            tasks: List<org.opened.app.core.database.entity.StudyPlanTaskEntity>
        ) {
            examPlans[plan.id] = plan
            planTasks.entries.removeIf { it.value.planId == plan.id }
            for (t in tasks) planTasks[t.id] = t
            bump()
        }
        override suspend fun updateExamPlan(plan: org.opened.app.core.database.entity.ExamPlanEntity) { examPlans[plan.id] = plan; bump() }
        override suspend fun deleteExamPlan(planId: String) {
            examPlans.remove(planId)
            planTasks.entries.removeIf { it.value.planId == planId }
            bump()
        }
        override fun getTasksForPlanFlow(planId: String): Flow<List<org.opened.app.core.database.entity.StudyPlanTaskEntity>> =
            changeTick.map { planTasks.values.filter { it.planId == planId }.sortedWith(compareBy({ it.scheduledDateMillis }, { it.orderIndex })) }
        override fun getAllStudyPlanTasksFlow(): Flow<List<org.opened.app.core.database.entity.StudyPlanTaskEntity>> =
            changeTick.map { planTasks.values.sortedWith(compareBy({ it.scheduledDateMillis }, { it.orderIndex })) }
        override suspend fun toggleStudyPlanTaskCompleted(taskId: String, isCompleted: Boolean) {
            planTasks[taskId]?.let {
                planTasks[taskId] = it.copy(isCompleted = isCompleted, completedAt = if (isCompleted) System.currentTimeMillis() else 0L)
                bump()
            }
        }
        override suspend fun deleteMockTest(id: String) {
            val existing = tests.remove(id)
            questions.entries.removeIf { it.value.testId == id }
            prompts.entries.removeIf { it.value.testId == id }
            if (existing != null) {
                val path = studyPaths[existing.pathId]
                val chaptersCount = studyPathModules[existing.pathId]?.sumOf { it.chapters.size } ?: 0
                val remaining = tests.values.count { it.pathId == existing.pathId }
                if (path != null && path.isExamPrepAnchor(chaptersCount) && remaining == 0) {
                    studyPaths.remove(path.id)
                    studyPathModules.remove(path.id)
                }
            }
            bump()
        }
        override suspend fun exportDatabase(): BackupBundle = throw UnsupportedOperationException()
        override suspend fun importDatabase(bundle: BackupBundle, overwrite: Boolean) {}
    }
}
