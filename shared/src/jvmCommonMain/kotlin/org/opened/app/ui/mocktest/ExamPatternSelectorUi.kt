package org.opened.app.ui.mocktest

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Rule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.opened.app.core.database.entity.ExamCategory
import org.opened.app.core.database.model.ExamPatternCatalog
import org.opened.app.core.database.model.ExamPatternConfig
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.SectionHeader
import org.opened.app.ui.designsystem.SelectionChipOption
import org.opened.app.ui.designsystem.SelectionChips
import org.opened.app.ui.theme.AppTheme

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
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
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
    val presetOptions = remember(categoryPresets) {
        listOf(SelectionChipOption<ExamPatternConfig?>(null, "Standard (+1 / 0)")) +
            categoryPresets.map { preset ->
                val negLabel = if (preset.hasNegativeMarking()) {
                    "-${formatExamMarksShort(preset.defaultNegativeMarks)}"
                } else "0"
                SelectionChipOption<ExamPatternConfig?>(
                    preset,
                    "${preset.examName} (+${formatExamMarksShort(preset.defaultPositiveMarks)}/$negLabel)"
                )
            }
    }

    AppCard(
        subtle = true,
        contentPadding = PaddingValues(spacing.md),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            SectionHeader(
                title = "Exam Pattern & Marking",
                icon = Icons.AutoMirrored.Filled.Rule,
                action = {
                    AppButton(
                        text = if (showAllPresets) "Category" else "All (${ExamPatternCatalog.presets.size})",
                        onClick = { showAllPresets = !showAllPresets },
                        variant = AppButtonVariant.GHOST,
                        compactHeight = true
                    )
                }
            )

            SelectionChips(
                options = presetOptions,
                isSelected = { preset ->
                    if (preset == null) draft.selectedPresetId == null
                    else draft.selectedPresetId == preset.patternId
                },
                onSelect = { preset ->
                    onDraftChange(draftFromExamPatternPreset(preset))
                    onPresetApplied(preset)
                },
                scrollable = true
            )

            if (previewPattern != null) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Text(
                        text = previewPattern.description.ifBlank {
                            "Marking: +${formatExamMarksShort(previewPattern.defaultPositiveMarks)} / -${formatExamMarksShort(previewPattern.defaultNegativeMarks)} • Max ${formatExamMarksShort(previewPattern.maxMarks)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                    if (previewPattern.sections.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            previewPattern.sections.forEach { sec ->
                                val negPart = if (sec.negativeMarks > 0f) "-${formatExamMarksShort(sec.negativeMarks)}" else "0"
                                val cutoffPart = if (draft.enforceSectionCutoffs && sec.cutoffPercent > 0f) {
                                    " • Cut ${formatExamMarksShort(sec.cutoffPercent)}%"
                                } else ""
                                AppBadge(
                                    text = "${sec.name}: ${sec.questionCount}Q • ${sec.timeLimitMinutes}m (+${formatExamMarksShort(sec.positiveMarks)}/$negPart$cutoffPart)"
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.border)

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
