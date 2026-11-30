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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.opened.app.core.database.model.ExamScoreEvaluation
import org.opened.app.core.database.model.QuestionPaletteState
import java.util.Locale

data class PaletteVisualStyle(
    val containerColor: Color,
    val contentColor: Color,
    val borderColor: Color? = null,
    val showAnsweredDot: Boolean = false
)

fun paletteStateColor(state: QuestionPaletteState): Color = when (state) {
    QuestionPaletteState.ANSWERED -> Color(0xFF16A34A)
    QuestionPaletteState.NOT_ANSWERED -> Color(0xFFDC2626)
    QuestionPaletteState.MARKED_FOR_REVIEW -> Color(0xFF9333EA)
    QuestionPaletteState.ANSWERED_AND_MARKED -> Color(0xFF2563EB)
    QuestionPaletteState.NOT_VISITED -> Color(0xFF64748B)
}

@Composable
fun paletteStateVisualStyle(
    state: QuestionPaletteState,
    useNtaStates: Boolean,
    isCurrent: Boolean,
    isLockedOtherSection: Boolean = false
): PaletteVisualStyle {
    val alpha = if (isLockedOtherSection) 0.35f else 1f
    if (!useNtaStates) {
        return when (state) {
            QuestionPaletteState.MARKED_FOR_REVIEW, QuestionPaletteState.ANSWERED_AND_MARKED -> PaletteVisualStyle(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = alpha),
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = alpha),
                borderColor = if (isCurrent) MaterialTheme.colorScheme.primary else null
            )
            QuestionPaletteState.ANSWERED -> PaletteVisualStyle(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = alpha),
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = alpha),
                borderColor = if (isCurrent) MaterialTheme.colorScheme.primary else null
            )
            QuestionPaletteState.NOT_ANSWERED, QuestionPaletteState.NOT_VISITED -> PaletteVisualStyle(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f * alpha),
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                borderColor = if (isCurrent) MaterialTheme.colorScheme.primary else null
            )
        }
    }

    return when (state) {
        QuestionPaletteState.ANSWERED -> PaletteVisualStyle(
            containerColor = Color(0xFF16A34A).copy(alpha = 0.22f * alpha),
            contentColor = Color(0xFF16A34A).copy(alpha = alpha),
            borderColor = if (isCurrent) MaterialTheme.colorScheme.primary else Color(0xFF16A34A).copy(alpha = 0.55f * alpha)
        )
        QuestionPaletteState.NOT_ANSWERED -> PaletteVisualStyle(
            containerColor = Color(0xFFDC2626).copy(alpha = 0.18f * alpha),
            contentColor = Color(0xFFDC2626).copy(alpha = alpha),
            borderColor = if (isCurrent) MaterialTheme.colorScheme.primary else Color(0xFFDC2626).copy(alpha = 0.5f * alpha)
        )
        QuestionPaletteState.MARKED_FOR_REVIEW -> PaletteVisualStyle(
            containerColor = Color(0xFF9333EA).copy(alpha = 0.22f * alpha),
            contentColor = Color(0xFF9333EA).copy(alpha = alpha),
            borderColor = if (isCurrent) MaterialTheme.colorScheme.primary else Color(0xFF9333EA).copy(alpha = 0.55f * alpha)
        )
        QuestionPaletteState.ANSWERED_AND_MARKED -> PaletteVisualStyle(
            containerColor = Color(0xFF2563EB).copy(alpha = 0.22f * alpha),
            contentColor = Color(0xFF2563EB).copy(alpha = alpha),
            borderColor = if (isCurrent) MaterialTheme.colorScheme.primary else Color(0xFF9333EA).copy(alpha = 0.7f * alpha),
            showAnsweredDot = true
        )
        QuestionPaletteState.NOT_VISITED -> PaletteVisualStyle(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f * alpha),
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
            borderColor = if (isCurrent) MaterialTheme.colorScheme.primary else null
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NtaPaletteLegendRow(
    useNtaStates: Boolean,
    counts: Map<QuestionPaletteState, Int>? = null
) {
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
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun ExamSectionStripBar(
    sectionNames: List<String>,
    activeSectionIndex: Int,
    lockedSections: Set<String>,
    strictSectionTimers: Boolean,
    activeSectionRemainingSec: Int?,
    hasNextUnlockedSection: Boolean,
    onSelectSection: (Int) -> Unit,
    onAdvanceSection: () -> Unit
) {
    if (sectionNames.isEmpty()) return

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    itemsIndexed(sectionNames) { index, secName ->
                        val isActive = index == activeSectionIndex
                        val isLocked = secName in lockedSections || (strictSectionTimers && !isActive)
                        FilterChip(
                            selected = isActive,
                            onClick = { onSelectSection(index) },
                            enabled = !strictSectionTimers || isActive,
                            leadingIcon = if (isLocked) {
                                { Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(13.dp)) }
                            } else null,
                            label = {
                                Text(
                                    text = secName,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }

                if (strictSectionTimers) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        activeSectionRemainingSec?.let { secRem ->
                            val mm = secRem / 60
                            val ss = secRem % 60
                            val urgent = secRem <= 60
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (urgent) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Timer,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                        tint = if (urgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = String.format(Locale.US, "%02d:%02d", mm, ss),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        if (hasNextUnlockedSection) {
                            OutlinedButton(
                                onClick = onAdvanceSection,
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text("Next Sec", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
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
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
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
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${formatExamMarksShort(evaluation.rawMarks)} / ${formatExamMarksShort(evaluation.maxMarks)} Marks",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (evaluation.overallCutoffMarks > 0f || enforceCutoffs) {
                    val passed = evaluation.passedCutoffs
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (passed) Color(0xFF16A34A).copy(alpha = 0.16f) else MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = if (passed) "Cutoff Cleared" else "Below Cutoff",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (passed) Color(0xFF16A34A) else MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (evaluation.overallCutoffMarks > 0f) {
                Text(
                    text = "Overall qualifying target: ${formatExamMarksShort(evaluation.overallCutoffMarks)} marks (${evaluation.totalCorrect} right, ${evaluation.totalIncorrect} wrong, ${evaluation.totalUnattempted} skipped)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (evaluation.sectionSummaries.size > 1 || (evaluation.sectionSummaries.size == 1 && evaluation.sectionSummaries[0].sectionName != "General")) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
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
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${formatExamMarksShort(sec.rawMarks)} / ${formatExamMarksShort(sec.maxMarks)} (${sec.correctCount}/${sec.totalQuestions})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (sec.passedCutoff) Color(0xFF16A34A) else MaterialTheme.colorScheme.error
                            )
                        }
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            color = if (sec.passedCutoff) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                        if (sec.cutoffMarks > 0f) {
                            Text(
                                text = "Section cutoff: ${formatExamMarksShort(sec.cutoffMarks)} marks • ${if (sec.passedCutoff) "Cleared" else "Missed"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
