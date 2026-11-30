package org.opened.app.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import org.opened.app.core.database.entity.ExamPlanEntity

@Composable
actual fun rememberPlatformExamReminderSync(): (List<ExamPlanEntity>) -> Unit {
    val hostSync = LocalPlatformExamReminderSync.current
    return remember(hostSync) {
        { plans ->
            hostSync?.invoke(plans)
        }
    }
}
