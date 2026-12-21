package org.opened.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PostAdd
import androidx.compose.material.icons.filled.QuestionAnswer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.opened.app.core.database.entity.ChapterQaEntity
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppIconButton
import org.opened.app.ui.designsystem.AppTextField
import org.opened.app.ui.designsystem.EmptyState
import org.opened.app.ui.theme.AppTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SocraticQaBottomSheet(
    qas: List<ChapterQaEntity>,
    isAskingQuestion: Boolean,
    onAskQuestion: (String) -> Unit,
    onAppendToChapter: (ChapterQaEntity) -> Unit,
    onChapterClick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var questionInput by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AppTheme.colors.surface
    ) {
        val spacing = AppTheme.spacing
        val colors = AppTheme.colors
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = spacing.screenHorizontal)
                .padding(bottom = spacing.xl)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = "Socratic Assistant",
                        tint = colors.primary,
                        modifier = Modifier.size(AppTheme.sizes.iconMd)
                    )
                    Spacer(modifier = Modifier.width(spacing.sm))
                    Text(
                        text = "Socratic Assistant",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                }
                AppIconButton(
                    icon = Icons.Default.Close,
                    contentDescription = "Close",
                    onClick = onDismiss
                )
            }

            Spacer(modifier = Modifier.height(spacing.xs))
            Text(
                text = "Ask to clarify concepts, request derivations, or explore tangents grounded in this chapter.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted
            )

            Spacer(modifier = Modifier.height(spacing.md))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                AppTextField(
                    value = questionInput,
                    onValueChange = { questionInput = it },
                    placeholder = "What would you like clarified?",
                    modifier = Modifier.weight(1f),
                    singleLine = false,
                    maxLines = 3
                )

                AppButton(
                    text = if (isAskingQuestion) "..." else "Ask",
                    onClick = {
                        val q = questionInput.trim()
                        if (q.isNotBlank()) {
                            onAskQuestion(q)
                            questionInput = ""
                        }
                    },
                    enabled = !isAskingQuestion && questionInput.isNotBlank(),
                    loading = isAskingQuestion,
                    leadingIcon = if (isAskingQuestion) null else Icons.AutoMirrored.Filled.Send,
                    variant = AppButtonVariant.TONAL,
                    compactHeight = true
                )
            }

            Spacer(modifier = Modifier.height(spacing.md))

            if (qas.isEmpty()) {
                EmptyState(
                    icon = Icons.Default.QuestionAnswer,
                    title = "No questions yet",
                    description = "Type a question above to start a Socratic inquiry."
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    qas.forEach { qa ->
                        AppCard(
                            subtle = true,
                            contentPadding = PaddingValues(spacing.md),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Q: ${qa.userQuestion}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.primary
                            )
                            Spacer(modifier = Modifier.height(spacing.xs))
                            RichMarkdownRenderer(
                                markdown = qa.aiAnswer,
                                onChapterClick = onChapterClick
                            )

                            Spacer(modifier = Modifier.height(spacing.sm))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!qa.isMergedIntoContent) {
                                    AppButton(
                                        text = "Append to Lesson",
                                        onClick = { onAppendToChapter(qa) },
                                        leadingIcon = Icons.Default.PostAdd,
                                        variant = AppButtonVariant.TONAL,
                                        compactHeight = true
                                    )
                                } else {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.BookmarkAdded,
                                            contentDescription = null,
                                            tint = colors.success,
                                            modifier = Modifier.size(AppTheme.sizes.iconSm)
                                        )
                                        Text(
                                            text = "Appended to Lesson",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.success,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
