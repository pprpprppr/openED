package org.opened.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PostAdd
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppIconButton
import org.opened.app.ui.designsystem.AppTextField
import org.opened.app.ui.theme.AppTheme

@Composable
fun SocraticQaSection(
    qas: List<ChapterQaEntity>,
    isAskingQuestion: Boolean,
    onAskQuestion: (String) -> Unit,
    onAppendToChapter: (ChapterQaEntity) -> Unit,
    onChapterClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    var questionInput by remember { mutableStateOf("") }
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors

    AppCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(spacing.cardPadding)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppTheme.sizes.minTouchTarget)
                .clickable { expanded = !expanded },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Chat,
                    contentDescription = "Socratic Q&A",
                    tint = colors.secondary,
                    modifier = Modifier.size(AppTheme.sizes.iconMd)
                )
                Text(
                    text = "In-Chapter Socratic Q&A",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                if (qas.isNotEmpty()) {
                    AppBadge(
                        text = qas.size.toString(),
                        color = colors.secondary
                    )
                }
            }

            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = colors.textMuted
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = spacing.sm)) {
                HorizontalDivider(color = colors.border)
                Spacer(modifier = Modifier.height(spacing.sm))

                if (qas.isEmpty()) {
                    Text(
                        text = "No questions asked yet for this chapter. Ask anything to clarify concepts or request examples.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted,
                        modifier = Modifier.padding(vertical = spacing.xs)
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        qas.forEach { qa ->
                            QaThreadCard(
                                qa = qa,
                                onAppendToChapter = { onAppendToChapter(qa) },
                                onChapterClick = onChapterClick
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(spacing.md))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    AppTextField(
                        value = questionInput,
                        onValueChange = { questionInput = it },
                        placeholder = "Ask a question about this chapter...",
                        modifier = Modifier.weight(1f),
                        singleLine = false,
                        maxLines = 3,
                        enabled = !isAskingQuestion
                    )

                    if (isAskingQuestion) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(spacing.sm)
                                .size(24.dp),
                            strokeWidth = 2.5.dp,
                            color = colors.secondary
                        )
                    } else {
                        AppIconButton(
                            icon = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send Question",
                            enabled = questionInput.isNotBlank(),
                            tint = if (questionInput.isNotBlank()) colors.secondary else colors.textMuted,
                            onClick = {
                                if (questionInput.isNotBlank()) {
                                    onAskQuestion(questionInput.trim())
                                    questionInput = ""
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QaThreadCard(
    qa: ChapterQaEntity,
    onAppendToChapter: () -> Unit,
    onChapterClick: (String) -> Unit
) {
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    AppCard(
        subtle = true,
        contentPadding = PaddingValues(spacing.md),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Text(
                text = "Q:",
                style = MaterialTheme.typography.labelLarge,
                color = colors.secondary,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.width(spacing.xs))
            Text(
                text = qa.userQuestion,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
        }

        Spacer(modifier = Modifier.height(spacing.xs))

        Row(verticalAlignment = Alignment.Top) {
            Text(
                text = "A:",
                style = MaterialTheme.typography.labelLarge,
                color = colors.primary,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.width(spacing.xs))
            Column(modifier = Modifier.weight(1f)) {
                RichMarkdownRenderer(
                    markdown = qa.aiAnswer,
                    onChapterClick = onChapterClick
                )
            }
        }

        Spacer(modifier = Modifier.height(spacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (qa.isMergedIntoContent) {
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
                        text = "Appended to Chapter",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.success,
                        fontWeight = FontWeight.Medium
                    )
                }
            } else {
                AppButton(
                    text = "Append as Callout",
                    onClick = onAppendToChapter,
                    leadingIcon = Icons.Default.PostAdd,
                    variant = AppButtonVariant.TONAL,
                    compactHeight = true
                )
            }
        }
    }
}
