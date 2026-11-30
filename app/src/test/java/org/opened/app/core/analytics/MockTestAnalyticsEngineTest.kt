package org.opened.app.core.analytics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opened.app.core.database.entity.ExamCategory
import org.opened.app.core.database.entity.MockTestAttemptEntity
import org.opened.app.core.database.entity.MockTestEntity
import org.opened.app.core.database.entity.MockTestQuestionEntity
import org.opened.app.core.database.entity.MockTestStatus
import org.opened.app.core.database.entity.TopicAttemptStats
import org.opened.app.core.database.model.ExamPatternCatalog

class MockTestAnalyticsEngineTest {

    private fun q(
        idx: Int,
        topic: String,
        correct: Boolean,
        answered: Boolean = true,
        timeSec: Int
    ): MockTestQuestionEntity {
        return MockTestQuestionEntity(
            id = "q_$idx",
            testId = "t1",
            questionIndex = idx,
            topic = topic,
            questionText = "Question $idx",
            optionsJson = MockTestQuestionEntity.createOptionsJson(listOf("A", "B", "C", "D")),
            correctOptionIndex = 0,
            explanation = "Because A.",
            userSelectedOption = if (!answered) -1 else if (correct) 0 else 1,
            correctAnswers = listOf("A"),
            userSelectedAnswers = if (!answered) emptyList() else if (correct) listOf("A") else listOf("B"),
            timeSpentSeconds = timeSec,
            isVisited = timeSec > 0
        )
    }

    @Test
    fun isFastGuessEnforcesTimeBoundsAndAnswerOutcome() {
        assertFalse(MockTestAnalyticsEngine.isFastGuess(q(0, "Optics", correct = false, timeSec = 0)))
        assertTrue(MockTestAnalyticsEngine.isFastGuess(q(1, "Optics", correct = false, timeSec = 1)))
        assertTrue(MockTestAnalyticsEngine.isFastGuess(q(2, "Optics", correct = false, timeSec = 10)))
        assertFalse(MockTestAnalyticsEngine.isFastGuess(q(3, "Optics", correct = false, timeSec = 11)))
        assertFalse(MockTestAnalyticsEngine.isFastGuess(q(4, "Optics", correct = true, timeSec = 4)))
        assertFalse(MockTestAnalyticsEngine.isFastGuess(q(5, "Optics", correct = false, answered = false, timeSec = 5)))
    }

    @Test
    fun analyzeQuestionTimingAndBuildAttemptComputesAccurateStats() {
        val questions = listOf(
            q(0, "Thermodynamics", correct = true, timeSec = 20),
            q(1, "Thermodynamics", correct = false, timeSec = 6),  // fast guess
            q(2, "Electrostatics", correct = true, timeSec = 8),    // fast but RIGHT -> not a guess
            q(3, "Electrostatics", correct = false, timeSec = 46),  // slowest wrong
            q(4, "Electrostatics", correct = false, answered = false, timeSec = 5) // skipped
        )

        val timing = MockTestAnalyticsEngine.analyzeQuestionTiming(questions)
        assertEquals(5, timing.trackedQuestionsCount)
        assertEquals(17, timing.avgSecondsPerQuestion) // (20+6+8+46+5)/5 = 17
        assertEquals(14, timing.avgSecondsCorrect)     // (20+8)/2 = 14
        assertEquals(26, timing.avgSecondsIncorrect)   // (6+46)/2 = 26
        assertEquals(3, timing.slowestQuestionIndex)
        assertEquals(46, timing.slowestSeconds)
        assertEquals(2, timing.fastestCorrectIndex)
        assertEquals(8, timing.fastestCorrectSeconds)
        assertEquals(1, timing.fastGuessCount)
        assertEquals(1, timing.guessInsights.single().questionIndex)

        val test = MockTestEntity(
            id = "t1",
            pathId = "p1",
            title = "Physics Midterm",
            examCategory = ExamCategory.ENTRANCE,
            totalQuestions = 5,
            timeLimitMinutes = 15,
            timeSpentSeconds = 85,
            status = MockTestStatus.COMPLETED,
            completedAt = 2_000L
        )
        val eval = ExamPatternCatalog.evaluateScore(test, questions, null)
        val attempt = MockTestAnalyticsEngine.buildAttemptEntity(test, questions, eval, completedAtMillis = 2_000L)

        assertEquals(1, attempt.guessCount)
        assertEquals(40, attempt.scorePercentage) // 2 / 5 = 40%
        val parsedTopics = attempt.parsedTopicBreakdown().associateBy { it.topic }
        assertEquals(1, parsedTopics["Thermodynamics"]?.correct)
        assertEquals(1, parsedTopics["Thermodynamics"]?.guessCount)
        assertEquals(26, parsedTopics["Thermodynamics"]?.timeSpentSeconds)
        assertEquals(3, parsedTopics["Electrostatics"]?.total)
    }

    @Test
    fun scoreTrendAndTopicAccuracyTrendsAggregateChronologicallyWithoutDuplicates() {
        val a1 = MockTestAttemptEntity(
            id = "att1",
            testId = "t1",
            pathId = "p1",
            title = "Mock 1",
            examCategory = ExamCategory.ENTRANCE.name,
            scorePercentage = 50,
            rawMarks = 10f,
            maxMarks = 20f,
            totalQuestions = 10,
            totalCorrect = 5,
            totalAnswered = 10,
            timeSpentSeconds = 200,
            guessCount = 2,
            topicBreakdownJson = MockTestAttemptEntity.encodeTopicBreakdown(
                listOf(
                    TopicAttemptStats("Calculus", correct = 2, total = 5, timeSpentSeconds = 90, guessCount = 2),
                    TopicAttemptStats("Algebra", correct = 3, total = 5, timeSpentSeconds = 110, guessCount = 0)
                )
            ),
            completedAt = 1_000L
        )
        val a2 = MockTestAttemptEntity(
            id = "att2",
            testId = "t2",
            pathId = "p1",
            title = "Mock 2",
            examCategory = ExamCategory.ENTRANCE.name,
            scorePercentage = 80,
            rawMarks = 16f,
            maxMarks = 20f,
            totalQuestions = 10,
            totalCorrect = 8,
            totalAnswered = 10,
            timeSpentSeconds = 180,
            guessCount = 0,
            topicBreakdownJson = MockTestAttemptEntity.encodeTopicBreakdown(
                listOf(
                    TopicAttemptStats("Calculus", correct = 5, total = 5, timeSpentSeconds = 85, guessCount = 0),
                    TopicAttemptStats("Algebra", correct = 3, total = 5, timeSpentSeconds = 95, guessCount = 0)
                )
            ),
            completedAt = 3_000L
        )
        val legacyTestAlreadyLogged = MockTestEntity(
            id = "t1",
            pathId = "p1",
            title = "Mock 1",
            totalQuestions = 10,
            totalCorrect = 5,
            score = 50,
            status = MockTestStatus.COMPLETED,
            completedAt = 1_000L
        )
        val legacyTestUnlogged = MockTestEntity(
            id = "t0",
            pathId = "p1",
            title = "Baseline Mock 0",
            totalQuestions = 10,
            totalCorrect = 4,
            score = 40,
            status = MockTestStatus.COMPLETED,
            completedAt = 500L
        )

        val trend = MockTestAnalyticsEngine.buildScoreTrend(
            attempts = listOf(a2, a1),
            completedTestsFallback = listOf(legacyTestAlreadyLogged, legacyTestUnlogged)
        )
        assertEquals(3, trend.size)
        assertEquals("t0", trend[0].testId)
        assertEquals("t1", trend[1].testId)
        assertEquals("t2", trend[2].testId)
        assertEquals(40, trend[0].scorePercentage)
        assertEquals(80, trend[2].scorePercentage)

        val topicTrends = MockTestAnalyticsEngine.buildTopicAccuracyTrends(listOf(a2, a1))
        val calcTrend = topicTrends.first { it.topic == "Calculus" }
        assertEquals(100, calcTrend.latestAccuracyPercent)
        assertEquals(70, calcTrend.overallAccuracyPercent) // 7 / 10
        assertEquals(60, calcTrend.deltaPercent) // 100 - 40
        assertEquals(2, calcTrend.totalGuesses)
    }
}
