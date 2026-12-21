package org.opened.app.ui.mocktest

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.opened.app.core.database.model.ExamScoreEvaluation
import org.opened.app.core.database.model.QuestionPaletteState
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppChip
import org.opened.app.ui.theme.AppTheme
import java.util.Locale

data class PaletteVisualStyle(
    val containerColor: Color,
    val contentColor: Color,
    val borderColor: Color? = null,
    val showAnsweredDot: Boolean = false
)

@Composable
@ReadOnlyComposable
private fun markedReviewColor(): Color {
    return if (AppTheme.colors.isDark) Color(0xFFC084FC) else Color(0xFF7E22CE)
}

@Composable
@ReadOnlyComposable
fun paletteStateColor(state: QuestionPaletteState): Color {
    val colors = AppTheme.colors
    return when (state) {
        QuestionPaletteState.ANSWERED -> colors.success
        QuestionPaletteState.NOT_ANSWERED -> colors.danger
        QuestionPaletteState.MARKED_FOR_REVIEW -> markedReviewColor()
        QuestionPaletteState.ANSWERED_AND_MARKED -> colors.info
        QuestionPaletteState.NOT_VISITED -> colors.textMuted
    }
}

@Composable
fun paletteStateVisualStyle(
    state: QuestionPaletteState,
    useNtaStates: Boolean,
    isCurrent: Boolean
): PaletteVisualStyle {
    val colors = AppTheme.colors
    val markedColor = markedReviewColor()

    if (!useNtaStates) {
        return when (state) {
            QuestionPaletteState.MARKED_FOR_REVIEW, QuestionPaletteState.ANSWERED_AND_MARKED -> PaletteVisualStyle(
                containerColor = markedColor.copy(alpha = 0.16f),
                contentColor = markedColor,
                borderColor = if (isCurrent) colors.primary else null
            )
            QuestionPaletteState.ANSWERED -> PaletteVisualStyle(
                containerColor = colors.primarySoft,
                contentColor = colors.onPrimarySoft,
                borderColor = if (isCurrent) colors.primary else null
            )
            QuestionPaletteState.NOT_ANSWERED, QuestionPaletteState.NOT_VISITED -> PaletteVisualStyle(
                containerColor = colors.surfaceSubtle,
                contentColor = colors.textMuted,
                borderColor = if (isCurrent) colors.primary else null
            )
        }
    }

    return when (state) {
        QuestionPaletteState.ANSWERED -> PaletteVisualStyle(
            containerColor = colors.successSoft,
            contentColor = colors.success,
            borderColor = if (isCurrent) colors.primary else if (colors.isBorderless) null else colors.success.copy(alpha = 0.5f)
        )
        QuestionPaletteState.NOT_ANSWERED -> PaletteVisualStyle(
            containerColor = colors.dangerSoft,
            contentColor = colors.danger,
            borderColor = if (isCurrent) colors.primary else if (colors.isBorderless) null else colors.danger.copy(alpha = 0.45f)
        )
        QuestionPaletteState.MARKED_FOR_REVIEW -> PaletteVisualStyle(
            containerColor = markedColor.copy(alpha = if (colors.isDark) 0.22f else 0.14f),
            contentColor = markedColor,
            borderColor = if (isCurrent) colors.primary else if (colors.isBorderless) null else markedColor.copy(alpha = 0.5f)
        )
        QuestionPaletteState.ANSWERED_AND_MARKED -> PaletteVisualStyle(
            containerColor = colors.infoSoft,
            contentColor = colors.info,
            borderColor = if (isCurrent) colors.primary else markedColor.copy(alpha = if (colors.isBorderless) 0.55f else 0.7f),
            showAnsweredDot = true
        )
        QuestionPaletteState.NOT_VISITED -> PaletteVisualStyle(
            containerColor = colors.surfaceSubtle,
            contentColor = colors.textMuted,
            borderColor = if (isCurrent) colors.primary else null
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NtaPaletteLegendRow(
    useNtaStates: Boolean,
    counts: Map<QuestionPaletteState, Int>? = null
) {
    val colors = AppTheme.colors
    val entries = if (useNtaStates) {
        listOf(
            QuestionPaletteState.ANSWERED to "Answered",
            QuestionPaletteState.NOT_ANSWERED to "Not Answered",
            QuestionPaletteState.MARKED_FOR_REVIEW to "Marked",
            QuestionPaletteState.ANSWERED_AND_MARKED to "Ans & Marked",
            QuestionPaletteState.NOT_VISITED to "Not Visited"
        )
    } else {
        listOf(
            QuestionPaletteState.ANSWERED to "Answered",
            QuestionPaletteState.MARKED_FOR_REVIEW to "Flagged",
            QuestionPaletteState.NOT_VISITED to "Unanswered"
        )
    }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        entries.forEach { (state, label) ->
            val countSuffix = counts?.get(state)?.let { " ($it)" } ?: ""
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(paletteStateColor(state), CircleShape)
                )
                Text(
                    text = "$label$countSuffix",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.textMuted
                )
            }
        }
    }
}

@Composable
fun ExamSectionStripBar(
    sectionNames: List<String>,
    activeSectionIndex: Int,
    onSelectSection: (Int) -> Unit
) {
    if (sectionNames.isEmpty()) return
    val colors = AppTheme.colors

    Surface(
        color = colors.sidebar,
        modifier = Modifier.fillMaxWidth()
    ) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            itemsIndexed(sectionNames) { index, secName ->
                val isActive = index == activeSectionIndex
                AppChip(
                    label = secName,
                    selected = isActive,
                    onClick = { onSelectSection(index) },
                    enabled = true,
                    showCheckWhenSelected = false
                )
            }
        }
    }
}

@Composable
fun SectionEvaluationBreakdownCard(
    evaluation: ExamScoreEvaluation,
    patternName: String,
    enforceCutoffs: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    AppCard(
        modifier = modifier.fillMaxWidth(),
        subtle = true,
        contentPadding = PaddingValues(spacing.lg)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "EXAM PATTERN SCORING${if (patternName.isNotBlank()) " • ${patternName.uppercase()}" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.primary
                    )
                    Text(
                        text = "${formatExamMarksShort(evaluation.rawMarks)} / ${formatExamMarksShort(evaluation.maxMarks)} Marks",
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }

                if (evaluation.overallCutoffMarks > 0f || enforceCutoffs) {
                    val passed = evaluation.passedCutoffs
                    AppBadge(
                        text = if (passed) "Cutoff Cleared" else "Below Cutoff",
                        color = if (passed) colors.success else colors.danger,
                        containerColor = if (passed) colors.successSoft else colors.dangerSoft
                    )
                }
            }

            if (evaluation.overallCutoffMarks > 0f) {
                Text(
                    text = "Overall qualifying target: ${formatExamMarksShort(evaluation.overallCutoffMarks)} marks (${evaluation.totalCorrect} right, ${evaluation.totalIncorrect} wrong, ${evaluation.totalUnattempted} skipped)",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.textMuted
                )
            }

            if (evaluation.sectionSummaries.size > 1 || (evaluation.sectionSummaries.size == 1 && evaluation.sectionSummaries[0].sectionName != "General")) {
                if (!colors.isBorderless) {
                    HorizontalDivider(color = colors.border)
                }
                evaluation.sectionSummaries.forEach { sec ->
                    val ratio = if (sec.maxMarks > 0f) (sec.rawMarks.coerceAtLeast(0f) / sec.maxMarks).coerceIn(0f, 1f) else 0f
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = sec.sectionName,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${formatExamMarksShort(sec.rawMarks)} / ${formatExamMarksShort(sec.maxMarks)} (${sec.correctCount}/${sec.totalQuestions})",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = if (sec.passedCutoff) colors.success else colors.danger
                            )
                        }
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            color = if (sec.passedCutoff) colors.primary else colors.danger,
                            trackColor = colors.surfaceHover
                        )
                        if (sec.cutoffMarks > 0f) {
                            Text(
                                text = "Section cutoff: ${formatExamMarksShort(sec.cutoffMarks)} marks • ${if (sec.passedCutoff) "Cleared" else "Missed"}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = colors.textMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

fun formatExamClock(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    val s = safe % 60
    return if (h > 0) {
        String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

@Composable
fun ExamPausedOverlay(
    remainingSeconds: Int,
    answeredCount: Int,
    totalQuestions: Int,
    flaggedCount: Int,
    hideTimer: Boolean = false,
    onResume: () -> Unit,
    onSaveAndExit: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val timerMessage = if (hideTimer && remainingSeconds >= 120) {
        "Your timer is paused. Questions are hidden until you resume."
    } else {
        "Timer paused at ${formatExamClock(remainingSeconds)}. Questions are hidden until you resume."
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(spacing.lg),
        contentAlignment = Alignment.Center
    ) {
        AppCard(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp),
            contentPadding = PaddingValues(spacing.xl)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Surface(
                    shape = CircleShape,
                    color = colors.warningSoft,
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Pause,
                            contentDescription = "Exam Paused",
                            tint = colors.warning,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                Text(
                    text = "Exam Paused",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = timerMessage,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = colors.textMuted,
                    textAlign = TextAlign.Center
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppBadge(
                        text = "Answered $answeredCount / $totalQuestions",
                        color = colors.primary
                    )
                    if (flaggedCount > 0) {
                        AppBadge(
                            text = "$flaggedCount Flagged",
                            color = colors.warning
                        )
                    }
                }
                AppButton(
                    text = "Resume Exam",
                    onClick = onResume,
                    leadingIcon = Icons.Default.PlayArrow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = spacing.xs)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    AppButton(
                        text = "Save & Exit",
                        onClick = onSaveAndExit,
                        variant = AppButtonVariant.OUTLINED,
                        modifier = Modifier.weight(1f)
                    )
                    AppButton(
                        text = "Submit Exam",
                        onClick = onSubmit,
                        variant = AppButtonVariant.GHOST,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
