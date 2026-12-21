package org.opened.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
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
import org.opened.app.core.database.entity.MistakeRecordEntity
import org.opened.app.core.learning.Sm2Rating
import org.opened.app.core.learning.Sm2ReviewCardState
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppIconButton
import org.opened.app.ui.theme.AppTheme

@Composable
fun DailyMistakeReviewBanner(
    dueCount: Int,
    totalCount: Int,
    onStartReview: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (totalCount <= 0) return
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    AppCard(
        modifier = modifier.fillMaxWidth(),
        subtle = true,
        contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.sm)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.Psychology,
                    contentDescription = null,
                    tint = if (dueCount > 0) colors.warning else colors.success,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = "Daily Mistake Review",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (dueCount > 0) {
                            "$dueCount due card${if (dueCount == 1) "" else "s"} • SM-2 spaced repetition"
                        } else {
                            "All caught up ($totalCount tracked)"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.textMuted
                    )
                }
            }
            AppButton(
                text = if (dueCount > 0) "Review ($dueCount)" else "Practice",
                onClick = onStartReview,
                variant = if (dueCount > 0) AppButtonVariant.PRIMARY else AppButtonVariant.TONAL,
                compactHeight = true
            )
        }
    }
}

@Composable
fun MistakeReviewDialog(
    cards: List<MistakeRecordEntity>,
    cardStates: Map<String, Sm2ReviewCardState>,
    onRateCard: (MistakeRecordEntity, Sm2Rating) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var currentIndex by remember(cards.size) { mutableStateOf(0) }
    var showAnswer by remember(currentIndex) { mutableStateOf(false) }

    val card = cards.getOrNull(currentIndex)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (card != null) "Mistake Review (${currentIndex + 1}/${cards.size})" else "Review Complete",
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold
                )
                AppIconButton(
                    icon = Icons.Default.Close,
                    contentDescription = "Close review",
                    onClick = onDismiss
                )
            }
        },
        text = {
            if (card == null) {
                Text(
                    text = "Nice work! You finished all queued mistake flashcards for today.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted
                )
            } else {
                val meta = cardStates[card.id]
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        if (card.conceptKey.isNotBlank()) {
                            AppBadge(text = card.conceptKey, color = colors.secondary)
                        }
                        AppBadge(
                            text = if (meta != null && meta.intervalDays > 0) "Interval ${meta.intervalDays}d" else "New card",
                            color = colors.primary
                        )
                    }
                    AppCard(subtle = true, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = card.questionPrompt,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = colors.textPrimary
                        )
                    }

                    if (!showAnswer) {
                        AppButton(
                            text = "Show Answer",
                            onClick = { showAnswer = true },
                            leadingIcon = Icons.Default.Visibility,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        if (!colors.isBorderless) {
                            HorizontalDivider(color = colors.border)
                        }
                        if (card.userSelectedAnswer.isNotBlank()) {
                            Text(
                                text = "Your previous answer: ${card.userSelectedAnswer}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.danger
                            )
                        }
                        AppCard(
                            containerColor = colors.successSoft,
                            borderColor = if (colors.isBorderless) null else colors.success.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Correct: ${card.correctAnswer}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.success
                            )
                            if (card.explanation.isNotBlank()) {
                                Spacer(modifier = Modifier.height(spacing.xs))
                                Text(
                                    text = card.explanation,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textPrimary
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = spacing.xs),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            Sm2Rating.entries.forEach { rating ->
                                val variant = when (rating) {
                                    Sm2Rating.AGAIN -> AppButtonVariant.DESTRUCTIVE
                                    Sm2Rating.HARD -> AppButtonVariant.OUTLINED
                                    Sm2Rating.GOOD -> AppButtonVariant.TONAL
                                    Sm2Rating.EASY -> AppButtonVariant.PRIMARY
                                }
                                AppButton(
                                    text = rating.label,
                                    onClick = {
                                        onRateCard(card, rating)
                                        showAnswer = false
                                        currentIndex++
                                    },
                                    variant = variant,
                                    compactHeight = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (card == null) {
                AppButton(text = "Done", onClick = onDismiss)
            }
        }
    )
}
