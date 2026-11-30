package org.opened.app.core.analytics

import org.opened.app.core.database.entity.MockTestAttemptEntity
import org.opened.app.core.database.entity.MockTestEntity
import org.opened.app.core.database.entity.MockTestQuestionEntity
import org.opened.app.core.database.entity.MockTestStatus
import org.opened.app.core.database.entity.TopicAttemptStats
import org.opened.app.core.database.model.ExamScoreEvaluation
import java.util.UUID
import kotlin.math.roundToInt

data class GuessInsight(
    val questionId: String,
    val questionIndex: Int,
    val topic: String,
    val timeSpentSeconds: Int
)

data class QuestionTimingSummary(
    val trackedQuestionsCount: Int = 0,
    val avgSecondsPerQuestion: Int = 0,
    val avgSecondsCorrect: Int = 0,
    val avgSecondsIncorrect: Int = 0,
    val slowestQuestionIndex: Int? = null,
    val slowestSeconds: Int = 0,
    val fastestCorrectIndex: Int? = null,
    val fastestCorrectSeconds: Int = 0,
    val fastGuessCount: Int = 0,
    val guessInsights: List<GuessInsight> = emptyList()
)

data class ScoreTrendPoint(
    val attemptId: String,
    val testId: String,
    val title: String,
    val completedAt: Long,
    val scorePercentage: Int,
    val rawMarks: Float,
    val maxMarks: Float,
    val avgSecondsPerQuestion: Int,
    val guessCount: Int
)

data class TopicTrendPoint(
    val completedAt: Long,
    val testTitle: String,
    val accuracyPercent: Int,
    val correct: Int,
    val total: Int,
    val avgSecondsPerQuestion: Int,
    val guessCount: Int
)

data class TopicAccuracyTrend(
    val topic: String,
    val latestAccuracyPercent: Int,
    val overallAccuracyPercent: Int,
    val deltaPercent: Int,
    val totalQuestionsAttempted: Int,
    val totalGuesses: Int,
    val points: List<TopicTrendPoint>
)

object MockTestAnalyticsEngine {

    const val FAST_GUESS_THRESHOLD_SECONDS = 10

    fun isFastGuess(
        question: MockTestQuestionEntity,
        thresholdSeconds: Int = FAST_GUESS_THRESHOLD_SECONDS
    ): Boolean {
        return question.isAnswered &&
            !question.isCorrect &&
            question.timeSpentSeconds in 1..thresholdSeconds
    }

    fun analyzeQuestionTiming(
        questions: List<MockTestQuestionEntity>,
        guessThresholdSeconds: Int = FAST_GUESS_THRESHOLD_SECONDS
    ): QuestionTimingSummary {
        if (questions.isEmpty()) return QuestionTimingSummary()

        val tracked = questions.filter { it.timeSpentSeconds > 0 }
        val avgOverall = if (tracked.isNotEmpty()) {
            tracked.map { it.timeSpentSeconds }.average().roundToInt()
        } else 0

        val correctTracked = questions.filter { it.isAnswered && it.isCorrect && it.timeSpentSeconds > 0 }
        val incorrectTracked = questions.filter { it.isAnswered && !it.isCorrect && it.timeSpentSeconds > 0 }

        val avgCorrect = if (correctTracked.isNotEmpty()) {
            correctTracked.map { it.timeSpentSeconds }.average().roundToInt()
        } else 0
        val avgIncorrect = if (incorrectTracked.isNotEmpty()) {
            incorrectTracked.map { it.timeSpentSeconds }.average().roundToInt()
        } else 0

        val slowest = tracked.maxByOrNull { it.timeSpentSeconds }
        val fastestCorrect = correctTracked.minByOrNull { it.timeSpentSeconds }

        val guesses = questions.filter { isFastGuess(it, guessThresholdSeconds) }.map { q ->
            GuessInsight(
                questionId = q.id,
                questionIndex = q.questionIndex,
                topic = q.topic.ifBlank { q.sectionName.ifBlank { "General" } },
                timeSpentSeconds = q.timeSpentSeconds
            )
        }

        return QuestionTimingSummary(
            trackedQuestionsCount = tracked.size,
            avgSecondsPerQuestion = avgOverall,
            avgSecondsCorrect = avgCorrect,
            avgSecondsIncorrect = avgIncorrect,
            slowestQuestionIndex = slowest?.questionIndex,
            slowestSeconds = slowest?.timeSpentSeconds ?: 0,
            fastestCorrectIndex = fastestCorrect?.questionIndex,
            fastestCorrectSeconds = fastestCorrect?.timeSpentSeconds ?: 0,
            fastGuessCount = guesses.size,
            guessInsights = guesses
        )
    }

    fun buildAttemptEntity(
        test: MockTestEntity,
        questions: List<MockTestQuestionEntity>,
        evaluation: ExamScoreEvaluation,
        completedAtMillis: Long = System.currentTimeMillis(),
        guessThresholdSeconds: Int = FAST_GUESS_THRESHOLD_SECONDS
    ): MockTestAttemptEntity {
        val groupedByTopic = questions.groupBy { it.topic.trim().ifBlank { "General" } }
        val topicStats = groupedByTopic.map { (topicName, qs) ->
            TopicAttemptStats(
                topic = topicName,
                correct = qs.count { it.isCorrect },
                total = qs.size,
                timeSpentSeconds = qs.sumOf { it.timeSpentSeconds },
                guessCount = qs.count { isFastGuess(it, guessThresholdSeconds) }
            )
        }.sortedBy { it.topic }

        val totalGuesses = topicStats.sumOf { it.guessCount }
        return MockTestAttemptEntity(
            id = UUID.randomUUID().toString(),
            testId = test.id,
            pathId = test.pathId,
            title = test.title,
            examCategory = test.examCategory.name,
            scorePercentage = evaluation.percentage,
            rawMarks = evaluation.rawMarks,
            maxMarks = evaluation.maxMarks,
            totalQuestions = questions.size,
            totalCorrect = evaluation.totalCorrect,
            totalAnswered = evaluation.totalCorrect + evaluation.totalIncorrect,
            timeSpentSeconds = test.timeSpentSeconds,
            guessCount = totalGuesses,
            topicBreakdownJson = MockTestAttemptEntity.encodeTopicBreakdown(topicStats),
            completedAt = completedAtMillis
        )
    }

    fun buildScoreTrend(
        attempts: List<MockTestAttemptEntity>,
        completedTestsFallback: List<MockTestEntity> = emptyList()
    ): List<ScoreTrendPoint> {
        val seenTestTimestamps = attempts.map { it.testId to it.completedAt }.toSet()
        val points = attempts.map { att ->
            val qCount = att.totalQuestions.coerceAtLeast(1)
            ScoreTrendPoint(
                attemptId = att.id,
                testId = att.testId,
                title = att.title,
                completedAt = att.completedAt,
                scorePercentage = att.scorePercentage,
                rawMarks = att.rawMarks,
                maxMarks = att.maxMarks,
                avgSecondsPerQuestion = (att.timeSpentSeconds / qCount).coerceAtLeast(0),
                guessCount = att.guessCount
            )
        }.toMutableList()

        // Include historical completed tests created before attempt logging existed
        completedTestsFallback
            .filter { it.status == MockTestStatus.COMPLETED && it.completedAt > 0L }
            .forEach { test ->
                val alreadyRepresented = attempts.any { it.testId == test.id } ||
                    (test.id to test.completedAt) in seenTestTimestamps
                if (!alreadyRepresented) {
                    val qCount = test.totalQuestions.coerceAtLeast(1)
                    points.add(
                        ScoreTrendPoint(
                            attemptId = "legacy_${test.id}",
                            testId = test.id,
                            title = test.title,
                            completedAt = test.completedAt,
                            scorePercentage = test.score,
                            rawMarks = if (test.maxMarks > 0f) test.rawMarks else test.totalCorrect.toFloat(),
                            maxMarks = if (test.maxMarks > 0f) test.maxMarks else qCount.toFloat(),
                            avgSecondsPerQuestion = (test.timeSpentSeconds / qCount).coerceAtLeast(0),
                            guessCount = 0
                        )
                    )
                }
            }

        return points.sortedBy { it.completedAt }
    }

    fun buildTopicAccuracyTrends(
        attempts: List<MockTestAttemptEntity>,
        maxTopics: Int = 12
    ): List<TopicAccuracyTrend> {
        val sortedAttempts = attempts.sortedBy { it.completedAt }
        val topicSeriesMap = linkedMapOf<String, MutableList<TopicTrendPoint>>()

        for (attempt in sortedAttempts) {
            for (stat in attempt.parsedTopicBreakdown()) {
                val total = stat.total.coerceAtLeast(1)
                val accPct = ((stat.correct.toFloat() / total.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
                val avgSec = (stat.timeSpentSeconds / total).coerceAtLeast(0)
                topicSeriesMap.getOrPut(stat.topic.trim().ifBlank { "General" }) { mutableListOf() }.add(
                    TopicTrendPoint(
                        completedAt = attempt.completedAt,
                        testTitle = attempt.title,
                        accuracyPercent = accPct,
                        correct = stat.correct,
                        total = stat.total,
                        avgSecondsPerQuestion = avgSec,
                        guessCount = stat.guessCount
                    )
                )
            }
        }

        return topicSeriesMap.entries.map { (topic, pts) ->
            val totalCorrectAll = pts.sumOf { it.correct }
            val totalQsAll = pts.sumOf { it.total }.coerceAtLeast(1)
            val overallPct = ((totalCorrectAll.toFloat() / totalQsAll.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
            val latestPct = pts.last().accuracyPercent
            val delta = if (pts.size >= 2) latestPct - pts.first().accuracyPercent else 0
            TopicAccuracyTrend(
                topic = topic,
                latestAccuracyPercent = latestPct,
                overallAccuracyPercent = overallPct,
                deltaPercent = delta,
                totalQuestionsAttempted = pts.sumOf { it.total },
                totalGuesses = pts.sumOf { it.guessCount },
                points = pts
            )
        }.sortedWith(compareByDescending<TopicAccuracyTrend> { it.totalQuestionsAttempted }.thenBy { it.topic })
            .take(maxTopics)
    }
}
