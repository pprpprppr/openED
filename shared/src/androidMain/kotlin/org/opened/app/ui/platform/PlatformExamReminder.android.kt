package org.opened.app.ui.platform

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import org.opened.app.core.database.entity.ExamPlanEntity

@Composable
actual fun rememberPlatformExamReminderSync(): (List<ExamPlanEntity>) -> Unit {
    val context = LocalContext.current
    val hostSync = LocalPlatformExamReminderSync.current
    var pendingPlans by remember { mutableStateOf<List<ExamPlanEntity>?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        val plans = pendingPlans
        pendingPlans = null
        if (plans != null) {
            hostSync?.invoke(plans)
        }
    }

    return remember(context, hostSync) {
        { plans ->
            val wantsReminders = plans.any { it.reminderEnabled }
            if (wantsReminders && Build.VERSION.SDK_INT >= 33) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    pendingPlans = plans
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    hostSync?.invoke(plans)
                }
            } else {
                hostSync?.invoke(plans)
            }
        }
    }
}
