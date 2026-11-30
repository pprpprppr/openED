package org.opened.app.ui.mocktest

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Rule
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.opened.app.core.database.entity.ExamCategory
import org.opened.app.core.database.model.ExamPatternCatalog
import org.opened.app.core.database.model.ExamPatternConfig

data class MockTestPatternDraft(
    val selectedPresetId: String? = null,
    val negativeMarkingEnabled: Boolean = false,
    val strictSectionTimers: Boolean = false,
    val enforceSectionCutoffs: Boolean = false,
    val useNtaPaletteStates: Boolean = true
)

fun draftFromExamPatternPreset(preset: ExamPatternConfig?): MockTestPatternDraft {
    if (preset == null) {
        return MockTestPatternDraft(
            selectedPresetId = null,
            negativeMarkingEnabled = false,
            strictSectionTimers = false,
            enforceSectionCutoffs = false,
            useNtaPaletteStates = true
        )
    }
    return MockTestPatternDraft(
        selectedPresetId = preset.patternId,
        negativeMarkingEnabled = preset.hasNegativeMarking(),
        strictSectionTimers = preset.strictSectionTimers,
        enforceSectionCutoffs = preset.enforceSectionCutoffs,
        useNtaPaletteStates = preset.useNtaPaletteStates
    )
}

fun resolveEffectiveExamPattern(
    draft: MockTestPatternDraft,
    category: ExamCategory,
    targetExamName: String,
    questionCount: Int,
    timeLimitMinutes: Int
): ExamPatternConfig? {
    val basePreset = ExamPatternCatalog.findById(draft.selectedPresetId)
    if (basePreset == null) {
        val needsCustomPattern = draft.negativeMarkingEnabled || !draft.useNtaPaletteStates
        return if (!needsCustomPattern) {
            null
        } else {
            ExamPatternConfig(
                patternId = "custom_${category.name.lowercase()}",
                examName = targetExamName.ifBlank { category.displayName.split(" ")[0] },
                examCategory = category,
                description = if (draft.negativeMarkingEnabled) "Custom marking (+1 / -0.25)" else "Standard (+1 / 0)",
                defaultPositiveMarks = 1.0f,
                defaultNegativeMarks = if (draft.negativeMarkingEnabled) 0.25f else 0.0f,
                strictSectionTimers = false,
                enforceSectionCutoffs = false,
                useNtaPaletteStates = draft.useNtaPaletteStates,
                recommendedTotalQuestions = questionCount.coerceAtLeast(1),
                recommendedDurationMinutes = timeLimitMinutes.coerceAtLeast(1)
            )
        }
    }

    val scaled = ExamPatternCatalog.scaleToQuestionCount(basePreset, questionCount, timeLimitMinutes)
    val adjustedSections = scaled.sections.map { sec ->
        val effectiveNeg = if (draft.negativeMarkingEnabled) {
            if (sec.negativeMarks > 0f) sec.negativeMarks else (scaled.defaultNegativeMarks.takeIf { it > 0f } ?: 0.25f)
        } else {
            0.0f
        }
        sec.copy(negativeMarks = effectiveNeg)
    }
    val effectiveDefaultNeg = if (draft.negativeMarkingEnabled) {
        if (scaled.defaultNegativeMarks > 0f) scaled.defaultNegativeMarks else 0.25f
    } else {
        0.0f
    }

    return scaled.copy(
        defaultNegativeMarks = effectiveDefaultNeg,
        strictSectionTimers = draft.strictSectionTimers && adjustedSections.size > 1,
        enforceSectionCutoffs = draft.enforceSectionCutoffs,
        useNtaPaletteStates = draft.useNtaPaletteStates,
        sections = adjustedSections
    )
}

fun formatExamMarksShort(value: Float): String {
    return if (kotlin.math.abs(value - value.toInt()) < 0.01f) {
        value.toInt().toString()
    } else {
        String.format(java.util.Locale.US, "%.2f", value)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExamPatternSelectorCard(
    selectedCategory: ExamCategory,
    targetExamName: String,
    questionCount: Int,
    timeLimitMinutes: Int,
    draft: MockTestPatternDraft,
    onDraftChange: (MockTestPatternDraft) -> Unit,
    onPresetApplied: (ExamPatternConfig?) -> Unit
) {
    var showAllPresets by remember { mutableStateOf(false) }
    val categoryPresets = remember(selectedCategory, showAllPresets) {
        if (showAllPresets) {
            ExamPatternCatalog.presets
        } else {
            ExamPatternCatalog.presetsForCategory(selectedCategory).ifEmpty { ExamPatternCatalog.presets }
        }
    }
    val previewPattern = remember(draft, selectedCategory, targetExamName, questionCount, timeLimitMinutes) {
        resolveEffectiveExamPattern(draft, selectedCategory, targetExamName, questionCount, timeLimitMinutes)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Rule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "REAL EXAM PATTERN & MARKING",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                TextButton(
                    onClick = { showAllPresets = !showAllPresets }
                ) {
                    Text(
                        text = if (showAllPresets) "Category Only" else "All ${ExamPatternCatalog.presets.size} Presets",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = draft.selectedPresetId == null,
                    onClick = {
                        onDraftChange(draftFromExamPatternPreset(null))
                        onPresetApplied(null)
                    },
                    label = { Text("Standard (+1 / 0)", fontSize = 11.sp) },
                    leadingIcon = if (draft.selectedPresetId == null) {
                        { Icon(Icons.Default.Check, null, modifier = Modifier.size(14.dp)) }
                    } else null
                )

                categoryPresets.forEach { preset ->
                    val selected = draft.selectedPresetId == preset.patternId
                    FilterChip(
                        selected = selected,
                        onClick = {
                            onDraftChange(draftFromExamPatternPreset(preset))
                            onPresetApplied(preset)
                        },
                        label = {
                            val negLabel = if (preset.hasNegativeMarking()) {
                                "-${formatExamMarksShort(preset.defaultNegativeMarks)}"
                            } else "0"
                            Text("${preset.examName} (+${formatExamMarksShort(preset.defaultPositiveMarks)}/$negLabel)", fontSize = 11.sp)
                        },
                        leadingIcon = if (selected) {
                            { Icon(Icons.Default.Check, null, modifier = Modifier.size(14.dp)) }
                        } else null
                    )
                }
            }

            if (previewPattern != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = previewPattern.description.ifBlank {
                            "Marking: +${formatExamMarksShort(previewPattern.defaultPositiveMarks)} / -${formatExamMarksShort(previewPattern.defaultNegativeMarks)} • Max ${formatExamMarksShort(previewPattern.maxMarks)} marks"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (previewPattern.sections.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            previewPattern.sections.forEach { sec ->
                                val negPart = if (sec.negativeMarks > 0f) "-${formatExamMarksShort(sec.negativeMarks)}" else "0"
                                val cutoffPart = if (draft.enforceSectionCutoffs && sec.cutoffPercent > 0f) {
                                    " • Cut ${formatExamMarksShort(sec.cutoffPercent)}%"
                                } else ""
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                ) {
                                    Text(
                                        text = "${sec.name}: ${sec.questionCount} Qs • ${sec.timeLimitMinutes}m (+${formatExamMarksShort(sec.positiveMarks)}/$negPart$cutoffPart)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            val hasMultipleSections = (previewPattern?.sections?.size ?: 0) > 1
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                PatternOptionToggle(
                    label = "Negative Marking",
                    checked = draft.negativeMarkingEnabled,
                    enabled = true,
                    onCheckedChange = { onDraftChange(draft.copy(negativeMarkingEnabled = it)) }
                )
                PatternOptionToggle(
                    label = "NTA 5-State Palette",
                    checked = draft.useNtaPaletteStates,
                    enabled = true,
                    onCheckedChange = { onDraftChange(draft.copy(useNtaPaletteStates = it)) }
                )
                if (hasMultipleSections) {
                    PatternOptionToggle(
                        label = "Strict Section Timers",
                        checked = draft.strictSectionTimers,
                        enabled = true,
                        onCheckedChange = { onDraftChange(draft.copy(strictSectionTimers = it)) }
                    )
                    PatternOptionToggle(
                        label = "Enforce Section Cutoffs",
                        checked = draft.enforceSectionCutoffs,
                        enabled = true,
                        onCheckedChange = { onDraftChange(draft.copy(enforceSectionCutoffs = it)) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PatternOptionToggle(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
