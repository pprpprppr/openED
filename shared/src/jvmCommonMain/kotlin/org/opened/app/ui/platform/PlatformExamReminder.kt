package org.opened.app.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import org.opened.app.core.database.entity.ExamPlanEntity

val LocalPlatformExamReminderSync = staticCompositionLocalOf<((List<ExamPlanEntity>) -> Unit)?> {
    null
}

@Composable
expect fun rememberPlatformExamReminderSync(): (List<ExamPlanEntity>) -> Unit
