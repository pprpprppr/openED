package org.opened.app.core.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opened.app.core.database.entity.ChapterEntity
import org.opened.app.core.database.entity.ExamPlanEntity
import org.opened.app.core.database.entity.PlanTaskType
import org.opened.app.core.database.entity.StudyPlanTaskEntity
import org.opened.app.core.database.model.ChapterStatus
import java.time.LocalDate
import java.time.ZoneOffset

class StudyPlanSchedulerTest {

    private val utc = ZoneOffset.UTC

    private fun chapter(id: String, idx: Int, done: Boolean = false, bodyLen: Int = 2000): ChapterEntity {
        return ChapterEntity(
            id = id,
            moduleId = "mod1",
            pathId = "path1",
            title = "Chapter $idx: Core Topic $idx",
            orderIndex = idx,
            markdownContent = "x".repeat(bodyLen),
            status = if (done) ChapterStatus.COMPLETED else ChapterStatus.PENDING
        )
    }

    @Test
    fun daysRemainingComputesCalendarDeltaAndClampsPastDates() {
        val today = LocalDate.of(2026, 6, 1)
        val todayMs = StudyPlanScheduler.toDateMillis(today, utc)
        val examMs = StudyPlanScheduler.toDateMillis(LocalDate.of(2026, 6, 15), utc)
        val pastMs = StudyPlanScheduler.toDateMillis(LocalDate.of(2026, 5, 25), utc)

        assertEquals(14, StudyPlanScheduler.daysRemaining(examMs, todayMs, utc))
        assertEquals(0, StudyPlanScheduler.daysRemaining(todayMs, todayMs, utc))
        assertEquals(0, StudyPlanScheduler.daysRemaining(pastMs, todayMs, utc))
    }

    @Test
    fun generateBackwardSchedulePlacesChaptersThenRevisionAndCheckpointMocks() {
        val start = LocalDate.of(2026, 6, 1)
        val exam = LocalDate.of(2026, 6, 15) // 14-day runway
        val startMs = StudyPlanScheduler.toDateMillis(start, utc)
        val examMs = StudyPlanScheduler.toDateMillis(exam, utc)

        val chapters = listOf(
            chapter("c0", 0, done = true),
            chapter("c1", 1, done = false),
            chapter("c2", 2, done = false),
            chapter("c3", 3, done = false),
            chapter("c4", 4, done = false),
            chapter("c5", 5, done = false),
            chapter("c6", 6, done = false)
        )

        val tasks = StudyPlanScheduler.generateBackwardSchedule(
            planId = "plan_1",
            examName = "GATE CSE",
            pathId = "path1",
            targetExamDateMillis = examMs,
            startDateMillis = startMs,
            dailyMinutesTarget = 60,
            chapters = chapters,
            weakTopics = listOf("Dynamic Programming", "CPU Pipelining"),
            zoneId = utc
        )

        assertTrue(tasks.isNotEmpty())
        val chapterTasks = tasks.filter { it.resolvedType == PlanTaskType.CHAPTER }
        val mockTasks = tasks.filter { it.resolvedType == PlanTaskType.MOCK_TEST }
        val revisionTasks = tasks.filter { it.resolvedType == PlanTaskType.REVISION }

        // Already completed chapter c0 must be skipped in favor of uncompleted chapters c1..c6
        assertEquals(6, chapterTasks.size)
        assertFalse(chapterTasks.any { it.targetId == "c0" })

        // Checkpoint & final rehearsal mocks should be scheduled backward before exam day
        assertTrue(mockTasks.size >= 2)
        assertTrue(mockTasks.all { it.scheduledDateMillis < examMs })

        // Weak topics appear in final revision countdown
        assertTrue(revisionTasks.isNotEmpty())
        assertTrue(revisionTasks.any { it.title.contains("Dynamic Programming") || it.title.contains("CPU Pipelining") })

        // All tasks strictly scheduled within [start, exam)
        assertTrue(tasks.all { it.scheduledDateMillis >= startMs && it.scheduledDateMillis < examMs })
    }

    @Test
    fun evaluateStreaksDetectsActiveBestAndBrokenStreaks() {
        val day10 = LocalDate.of(2026, 6, 10)
        val refMs = StudyPlanScheduler.toDateMillis(day10, utc) + 3600_000L

        fun doneTask(id: String, date: LocalDate): StudyPlanTaskEntity {
            val ms = StudyPlanScheduler.toDateMillis(date, utc) + 1800_000L
            return StudyPlanTaskEntity(
                id = id,
                planId = "plan_1",
                scheduledDateKey = StudyPlanScheduler.formatDateKey(date),
                scheduledDateMillis = ms,
                taskType = PlanTaskType.CHAPTER.name,
                title = "Task $id",
                isCompleted = true,
                completedAt = ms
            )
        }

        // Longest streak earlier: Jun 1..4 (4 days), Current active streak: Jun 8..10 (3 days)
        val tasks = listOf(
            doneTask("1", LocalDate.of(2026, 6, 1)),
            doneTask("2", LocalDate.of(2026, 6, 2)),
            doneTask("3", LocalDate.of(2026, 6, 3)),
            doneTask("4", LocalDate.of(2026, 6, 4)),
            doneTask("5", LocalDate.of(2026, 6, 8)),
            doneTask("6", LocalDate.of(2026, 6, 9)),
            doneTask("7", LocalDate.of(2026, 6, 10))
        )

        val evalActive = StudyPlanScheduler.evaluateStreaks(tasks, existingLongestStreak = 0, referenceMillis = refMs, zoneId = utc)
        assertEquals(3, evalActive.currentStreakDays)
        assertEquals(4, evalActive.longestStreakDays)
        assertEquals("2026-06-10", evalActive.lastCompletedDateKey)

        // If today (Jun 13) is 3 days after Jun 10, current streak resets to 0 while longest remains 4
        val brokenRefMs = StudyPlanScheduler.toDateMillis(LocalDate.of(2026, 6, 13), utc)
        val plan = ExamPlanEntity(
            id = "plan_1",
            examName = "GRE",
            targetExamDateMillis = StudyPlanScheduler.toDateMillis(LocalDate.of(2026, 7, 1), utc)
        )
        val updatedPlan = StudyPlanScheduler.applyStreakToPlan(plan, tasks, referenceMillis = brokenRefMs, zoneId = utc)
        assertEquals(0, updatedPlan.currentStreakDays)
        assertEquals(4, updatedPlan.longestStreakDays)
    }
}
