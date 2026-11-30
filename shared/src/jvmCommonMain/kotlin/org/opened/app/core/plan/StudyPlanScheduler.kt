package org.opened.app.core.plan

import org.opened.app.core.database.entity.ChapterEntity
import org.opened.app.core.database.entity.ExamPlanEntity
import org.opened.app.core.database.entity.PlanTaskType
import org.opened.app.core.database.entity.StudyPlanTaskEntity
import org.opened.app.core.database.model.ChapterStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.UUID

data class StreakEvaluation(
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val lastCompletedDateKey: String = ""
)

object StudyPlanScheduler {

    private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun toLocalDate(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalDate {
        return Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()
    }

    fun toDateMillis(date: LocalDate, zoneId: ZoneId = ZoneId.systemDefault()): Long {
        return date.atStartOfDay(zoneId).toInstant().toEpochMilli()
    }

    fun formatDateKey(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        return toLocalDate(millis, zoneId).format(DATE_FORMATTER)
    }

    fun formatDateKey(date: LocalDate): String = date.format(DATE_FORMATTER)

    fun daysRemaining(
        targetExamDateMillis: Long,
        referenceMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Int {
        val today = toLocalDate(referenceMillis, zoneId)
        val target = toLocalDate(targetExamDateMillis, zoneId)
        return ChronoUnit.DAYS.between(today, target).toInt().coerceAtLeast(0)
    }

    /**
     * Backward-schedules uncompleted chapters, targeted weak-topic revisions, and milestone mock tests
     * backward from [targetExamDateMillis] down to [startDateMillis].
     */
    fun generateBackwardSchedule(
        planId: String,
        examName: String,
        pathId: String?,
        targetExamDateMillis: Long,
        startDateMillis: Long = System.currentTimeMillis(),
        dailyMinutesTarget: Int = 60,
        chapters: List<ChapterEntity> = emptyList(),
        weakTopics: List<String> = emptyList(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<StudyPlanTaskEntity> {
        val startDay = toLocalDate(startDateMillis, zoneId)
        val rawTargetDay = toLocalDate(targetExamDateMillis, zoneId)
        val effectiveTargetDay = if (rawTargetDay.isAfter(startDay)) rawTargetDay else startDay.plusDays(1)
        val spanDays = ChronoUnit.DAYS.between(startDay, effectiveTargetDay).toInt().coerceAtLeast(1)

        val dayBuckets = linkedMapOf<LocalDate, MutableList<StudyPlanTaskEntity>>()
        fun bucketFor(date: LocalDate): MutableList<StudyPlanTaskEntity> =
            dayBuckets.getOrPut(date) { mutableListOf() }

        val dailyBudget = dailyMinutesTarget.coerceIn(15, 480)
        val candidateChapters = chapters.filter { it.status != ChapterStatus.COMPLETED }
            .ifEmpty { chapters }

        // 1. Place backward-scheduled Mock Test milestones (D-1 dress rehearsal + spaced intervals backward)
        val mockTestDays = mutableSetOf<LocalDate>()
        if (spanDays == 1) {
            mockTestDays.add(startDay)
        } else {
            // Final full-dress rehearsal 1 day before exam (or 2 days before if long runway)
            val finalMockOffset = if (spanDays >= 5) spanDays - 2 else spanDays - 1
            mockTestDays.add(startDay.plusDays(finalMockOffset.toLong()))

            if (spanDays >= 7) {
                val interval = when {
                    spanDays >= 28 -> 7
                    spanDays >= 14 -> 5
                    else -> 4
                }
                var cursorOffset = finalMockOffset - interval
                while (cursorOffset >= 1 && mockTestDays.size < 6) {
                    mockTestDays.add(startDay.plusDays(cursorOffset.toLong()))
                    cursorOffset -= interval
                }
            }
        }

        val sortedMockDays = mockTestDays.sorted()
        sortedMockDays.forEachIndexed { idx, mockDate ->
            val label = when {
                sortedMockDays.size == 1 -> "Full-Length Mock Exam: $examName"
                idx == sortedMockDays.lastIndex -> "Final Dress-Rehearsal Mock: $examName"
                else -> "Checkpoint Mock Exam #${idx + 1}: $examName"
            }
            bucketFor(mockDate).add(
                StudyPlanTaskEntity(
                    id = UUID.randomUUID().toString(),
                    planId = planId,
                    scheduledDateKey = formatDateKey(mockDate),
                    scheduledDateMillis = toDateMillis(mockDate, zoneId),
                    taskType = PlanTaskType.MOCK_TEST.name,
                    title = label,
                    description = "Timed exam simulation under $examName pattern & analytics review.",
                    targetId = pathId,
                    estimatedMinutes = dailyBudget.coerceIn(30, 180)
                )
            )
        }

        // 2. Reserve final countdown revision days (backward from day-1 to day-2/3)
        val revisionFocusPool = weakTopics.filter { it.isNotBlank() }.distinct()
            .ifEmpty { candidateChapters.map { it.title }.takeLast(4) }
            .ifEmpty { listOf("$examName Core Concepts") }

        val lastStudyDay = effectiveTargetDay.minusDays(1).let { if (it.isBefore(startDay)) startDay else it }
        val finalRevisionStart = when {
            spanDays >= 10 -> effectiveTargetDay.minusDays(3)
            spanDays >= 4 -> effectiveTargetDay.minusDays(2)
            else -> lastStudyDay
        }.let { if (it.isBefore(startDay)) startDay else it }

        var revCursor = lastStudyDay
        var revIdx = 0
        while (!revCursor.isBefore(finalRevisionStart)) {
            if (revCursor !in mockTestDays || spanDays <= 2) {
                val focus = revisionFocusPool[revIdx % revisionFocusPool.size]
                bucketFor(revCursor).add(
                    StudyPlanTaskEntity(
                        id = UUID.randomUUID().toString(),
                        planId = planId,
                        scheduledDateKey = formatDateKey(revCursor),
                        scheduledDateMillis = toDateMillis(revCursor, zoneId),
                        taskType = PlanTaskType.REVISION.name,
                        title = "Final Revision: $focus",
                        description = "Review mistakes, high-yield formulas, and fast-guess traps.",
                        targetId = pathId,
                        estimatedMinutes = (dailyBudget / 2).coerceIn(20, 90)
                    )
                )
                revIdx++
            }
            revCursor = revCursor.minusDays(1)
        }

        // 3. Allocate uncompleted chapters forward across study days before the final revision crunch
        val chapterWindowDays = generateSequence(startDay) { it.plusDays(1) }
            .takeWhile { it.isBefore(finalRevisionStart) || (spanDays <= 3 && !it.isAfter(lastStudyDay)) }
            .toList()
            .ifEmpty { listOf(startDay) }

        if (candidateChapters.isNotEmpty()) {
            val nonMockChapterDays = chapterWindowDays.filter { it !in mockTestDays }.ifEmpty { chapterWindowDays }
            val chaptersPerDay = kotlin.math.ceil(candidateChapters.size.toDouble() / nonMockChapterDays.size.toDouble())
                .toInt()
                .coerceAtLeast(1)

            var chapIdx = 0
            for (day in nonMockChapterDays) {
                if (chapIdx >= candidateChapters.size) break
                val existingMins = bucketFor(day).sumOf { it.estimatedMinutes }
                var remainingDayMins = (dailyBudget - existingMins).coerceAtLeast(30)
                var addedToday = 0
                while (chapIdx < candidateChapters.size && (addedToday < chaptersPerDay || day == nonMockChapterDays.last())) {
                    val ch = candidateChapters[chapIdx]
                    val est = if (ch.markdownContent.isNotBlank()) {
                        (ch.markdownContent.length / 800).coerceIn(20, 60)
                    } else {
                        25
                    }
                    if (addedToday > 0 && remainingDayMins < est && day != nonMockChapterDays.last()) {
                        break
                    }
                    bucketFor(day).add(
                        StudyPlanTaskEntity(
                            id = UUID.randomUUID().toString(),
                            planId = planId,
                            scheduledDateKey = formatDateKey(day),
                            scheduledDateMillis = toDateMillis(day, zoneId),
                            taskType = PlanTaskType.CHAPTER.name,
                            title = ch.title,
                            description = "Study chapter and complete inline checks (${est}m est.)",
                            targetId = ch.id,
                            estimatedMinutes = est
                        )
                    )
                    chapIdx++
                    addedToday++
                    remainingDayMins -= est
                }
            }
        }

        // 4. Fill any idle intermediate days (with no tasks yet) with targeted Revision practice
        var fillCursor = startDay
        var fillTopicIdx = 0
        while (fillCursor.isBefore(effectiveTargetDay)) {
            if (bucketFor(fillCursor).isEmpty()) {
                val focus = revisionFocusPool[fillTopicIdx % revisionFocusPool.size]
                bucketFor(fillCursor).add(
                    StudyPlanTaskEntity(
                        id = UUID.randomUUID().toString(),
                        planId = planId,
                        scheduledDateKey = formatDateKey(fillCursor),
                        scheduledDateMillis = toDateMillis(fillCursor, zoneId),
                        taskType = PlanTaskType.REVISION.name,
                        title = "Targeted Practice: $focus",
                        description = "Spaced repetition review and concept reinforcement.",
                        targetId = pathId,
                        estimatedMinutes = (dailyBudget * 2 / 3).coerceIn(20, 60)
                    )
                )
                fillTopicIdx++
            }
            fillCursor = fillCursor.plusDays(1)
        }

        return dayBuckets.entries
            .sortedBy { it.key }
            .flatMap { (_, list) ->
                list.mapIndexed { orderIdx, task -> task.copy(orderIndex = orderIdx) }
            }
    }

    /**
     * Evaluates contiguous study streaks cleanly from completed tasks across calendar days.
     */
    fun evaluateStreaks(
        tasks: List<StudyPlanTaskEntity>,
        existingLongestStreak: Int = 0,
        referenceMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): StreakEvaluation {
        val completedDates = tasks.asSequence()
            .filter { it.isCompleted }
            .map { task ->
                if (task.completedAt > 0L) toLocalDate(task.completedAt, zoneId)
                else runCatching { LocalDate.parse(task.scheduledDateKey, DATE_FORMATTER) }
                    .getOrElse { toLocalDate(task.scheduledDateMillis, zoneId) }
            }
            .distinct()
            .sorted()
            .toList()

        if (completedDates.isEmpty()) {
            return StreakEvaluation(
                currentStreakDays = 0,
                longestStreakDays = existingLongestStreak,
                lastCompletedDateKey = ""
            )
        }

        var maxRun = 1
        var run = 1
        for (i in 1 until completedDates.size) {
            if (ChronoUnit.DAYS.between(completedDates[i - 1], completedDates[i]) == 1L) {
                run++
                if (run > maxRun) maxRun = run
            } else {
                run = 1
            }
        }

        val today = toLocalDate(referenceMillis, zoneId)
        val lastActive = completedDates.last()
        val gapFromToday = ChronoUnit.DAYS.between(lastActive, today)

        val currentStreak = if (gapFromToday in 0L..1L) {
            var c = 1
            var idx = completedDates.lastIndex
            while (idx > 0 && ChronoUnit.DAYS.between(completedDates[idx - 1], completedDates[idx]) == 1L) {
                c++
                idx--
            }
            c
        } else {
            0
        }

        return StreakEvaluation(
            currentStreakDays = currentStreak,
            longestStreakDays = maxOf(existingLongestStreak, maxRun, currentStreak),
            lastCompletedDateKey = formatDateKey(lastActive)
        )
    }

    fun applyStreakToPlan(
        plan: ExamPlanEntity,
        tasksForPlan: List<StudyPlanTaskEntity>,
        referenceMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ExamPlanEntity {
        val eval = evaluateStreaks(
            tasks = tasksForPlan,
            existingLongestStreak = plan.longestStreakDays,
            referenceMillis = referenceMillis,
            zoneId = zoneId
        )
        return plan.copy(
            currentStreakDays = eval.currentStreakDays,
            longestStreakDays = eval.longestStreakDays,
            lastCompletedDateKey = eval.lastCompletedDateKey,
            updatedAt = referenceMillis
        )
    }
}
