package org.opened.app.core.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import org.opened.app.MainActivity
import org.opened.app.R
import org.opened.app.core.plan.StudyPlanScheduler
import org.opened.app.domain.repository.OpenEDRepository

@HiltWorker
class ExamReminderWorker @AssistedInject constructor(
    @Assisted private val appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val repository: OpenEDRepository
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val plans = repository.getAllExamPlans()
            val activeReminders = plans.filter { it.reminderEnabled }
            if (activeReminders.isEmpty()) {
                return Result.success()
            }

            if (Build.VERSION.SDK_INT >= 33) {
                val granted = ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return Result.success()
            }

            val todayKey = StudyPlanScheduler.formatDateKey(System.currentTimeMillis())
            val primaryPlan = activeReminders.minByOrNull { it.targetExamDateMillis } ?: return Result.success()
            val tasks = repository.getTasksForPlanFlow(primaryPlan.id).first()
            val pendingCount = tasks.count { !it.isCompleted && it.scheduledDateKey <= todayKey }
            val daysLeft = StudyPlanScheduler.daysRemaining(primaryPlan.targetExamDateMillis)

            if (pendingCount == 0 && daysLeft > 30) {
                return Result.success()
            }

            val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return Result.success()

            val channel = NotificationChannel(
                CHANNEL_ID,
                "Exam Countdown & Daily Study Plan",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Daily study plan reminders, mock test checkpoints, and streak alerts"
            }
            manager.createNotificationChannel(channel)

            val launchIntent = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                appContext,
                NOTIFICATION_ID,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val title = "${primaryPlan.examName}: $daysLeft day${if (daysLeft == 1) "" else "s"} remaining"
            val body = buildString {
                if (pendingCount > 0) {
                    append("$pendingCount study task${if (pendingCount == 1) "" else "s"} due today. ")
                } else {
                    append("Today's study plan is clear — keep your momentum going! ")
                }
                if (primaryPlan.currentStreakDays > 0) {
                    append("Current streak: ${primaryPlan.currentStreakDays}d.")
                }
            }.trim()

            val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()

            manager.notify(NOTIFICATION_ID, notification)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val WORK_NAME = "opened_exam_daily_reminder_work"
        const val CHANNEL_ID = "opened_exam_reminders"
        private const val NOTIFICATION_ID = 4107
    }
}
