package org.opened.app.core.worker

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import org.opened.app.core.database.entity.ExamPlanEntity
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

object ExamReminderScheduler {

    fun syncFromPlans(context: Context, plans: List<ExamPlanEntity>) {
        val enabledPlans = plans.filter { it.reminderEnabled }
        val workManager = WorkManager.getInstance(context)
        if (enabledPlans.isEmpty()) {
            workManager.cancelUniqueWork(ExamReminderWorker.WORK_NAME)
            return
        }

        val chosen = enabledPlans.minByOrNull { it.reminderHour * 60 + it.reminderMinute } ?: return
        val now = LocalDateTime.now()
        var nextTrigger = now
            .withHour(chosen.reminderHour.coerceIn(0, 23))
            .withMinute(chosen.reminderMinute.coerceIn(0, 59))
            .withSecond(0)
            .withNano(0)
        if (!nextTrigger.isAfter(now)) {
            nextTrigger = nextTrigger.plusDays(1)
        }
        val initialDelayMinutes = Duration.between(now, nextTrigger).toMinutes().coerceAtLeast(1)

        val request = PeriodicWorkRequestBuilder<ExamReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMinutes, TimeUnit.MINUTES)
            .build()

        workManager.enqueueUniquePeriodicWork(
            ExamReminderWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}
