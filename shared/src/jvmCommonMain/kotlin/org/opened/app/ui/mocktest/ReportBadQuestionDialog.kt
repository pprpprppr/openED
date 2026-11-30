package org.opened.app.ui.mocktest

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppTextField
import org.opened.app.ui.designsystem.SelectionChipOption
import org.opened.app.ui.designsystem.SelectionChips
import org.opened.app.ui.theme.AppTheme

@Composable
fun ReportBadQuestionDialog(
    questionNumber: Int,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val quickReasons = remember {
        listOf(
            "Wrong answer key",
            "Ambiguous wording",
            "Out of syllabus",
            "Broken formula / options",
            "Duplicate question"
        )
    }
    val reasonOptions = remember(quickReasons) {
        quickReasons.map { SelectionChipOption(it, it) }
    }
    var selectedPreset by remember { mutableStateOf(quickReasons.first()) }
    var customReason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.AutoFixHigh,
                contentDescription = null,
                tint = colors.primary
            )
        },
        title = {
            Text(
                text = "Report & Replace Q$questionNumber",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                Text(
                    text = "Only Q$questionNumber will be regenerated; the rest of the exam stays intact.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )

                SelectionChips(
                    options = reasonOptions,
                    isSelected = { it == selectedPreset },
                    onSelect = { selectedPreset = it }
                )

                Spacer(modifier = Modifier.height(2.dp))

                AppTextField(
                    value = customReason,
                    onValueChange = { customReason = it },
                    label = "Details (optional)",
                    placeholder = "e.g. option B and C are both valid",
                    singleLine = false,
                    minLines = 2,
                    maxLines = 3,
                    showClearButton = false,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            AppButton(
                text = "Regenerate Q$questionNumber",
                onClick = {
                    val combined = listOf(selectedPreset, customReason.trim())
                        .filter { it.isNotBlank() }
                        .joinToString(": ")
                    onConfirm(combined)
                },
                leadingIcon = Icons.Default.AutoFixHigh
            )
        },
        dismissButton = {
            AppButton(
                text = "Cancel",
                onClick = onDismiss,
                variant = AppButtonVariant.GHOST
            )
        }
    )
}
