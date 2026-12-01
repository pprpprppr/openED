package org.opened.app.ui.mocktest

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Rule
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.opened.app.core.database.entity.ExamCategory
import org.opened.app.core.database.model.ExamPatternCatalog
import org.opened.app.core.database.model.ExamPatternConfig
import org.opened.app.core.database.model.ExamSectionConfig
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppTextField
import org.opened.app.ui.designsystem.SectionHeader
import org.opened.app.ui.designsystem.SelectionChipOption
import org.opened.app.ui.designsystem.SelectionChips
import org.opened.app.ui.theme.AppTheme
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.roundToInt

private val POSITIVE_MARK_PRESETS = listOf(1.0f, 2.0f, 3.0f, 4.0f, 5.0f)

/**
 * Defines how negative marking deductions are computed relative to positive marks.
 */
enum class NegativePenaltyMode(
    val label: String,
    val ratio: Float?
) {
    NONE("0 (None)", 0f),
    QUARTER("1/4", 0.25f),
    THIRD("1/3", 1f / 3f),
    HALF("1/2", 0.5f),
    EQUAL("1/1", 1f),
    CUSTOM("Custom", null)
}

/**
 * User-defined positive and negative marks for a specific section override.
 */
data class SectionMarkingOverride(
    val positiveMarks: Float,
    val negativeMarks: Float
)

data class MockTestPatternDraft(
    val selectedPresetId: String? = null,
    val positiveMarks: Float = 1.0f,
    val penaltyMode: NegativePenaltyMode = NegativePenaltyMode.NONE,
    val customNegativeMarks: Float = 0.0f,
    val hasCustomPositiveOverride: Boolean = false,
    val hasCustomPenaltyOverride: Boolean = false,
    val sectionOverrides: Map<String, SectionMarkingOverride> = emptyMap(),
    val strictSectionTimers: Boolean = false,
    val enforceSectionCutoffs: Boolean = false,
    val useNtaPaletteStates: Boolean = true
) {
    val negativeMarkingEnabled: Boolean
        get() = effectiveNegativeMarks() > 0f

    fun effectivePositiveMarks(): Float =
        positiveMarks.takeIf { it.isFinite() && it > 0f } ?: 1.0f

    fun effectiveNegativeMarks(): Float = resolveNegativeMarks(
        positiveMarks = effectivePositiveMarks(),
        penaltyMode = penaltyMode,
        customNegativeMarks = customNegativeMarks
    )
}

internal fun roundMarksTwoDecimals(value: Float): Float {
    if (!value.isFinite()) return 0f
    return BigDecimal.valueOf(value.coerceAtLeast(0f).toDouble())
        .setScale(2, RoundingMode.HALF_UP)
        .toFloat()
}

fun resolveNegativeMarks(
    positiveMarks: Float,
    penaltyMode: NegativePenaltyMode,
    customNegativeMarks: Float = 0f
): Float {
    val safePos = positiveMarks.takeIf { it.isFinite() && it > 0f } ?: 1.0f
    return when (penaltyMode) {
        NegativePenaltyMode.NONE -> 0.0f
        NegativePenaltyMode.CUSTOM -> roundMarksTwoDecimals(customNegativeMarks)
        else -> roundMarksTwoDecimals(safePos * (penaltyMode.ratio ?: 0f))
    }
}

fun detectPenaltyMode(positiveMarks: Float, negativeMarks: Float): NegativePenaltyMode {
    if (!negativeMarks.isFinite() || negativeMarks <= 0.005f) return NegativePenaltyMode.NONE
    if (!positiveMarks.isFinite() || positiveMarks <= 0f) return NegativePenaltyMode.CUSTOM
    val ratio = negativeMarks / positiveMarks
    return NegativePenaltyMode.entries
        .filter { it.ratio != null && it != NegativePenaltyMode.NONE }
        .firstOrNull { mode -> abs(ratio - (mode.ratio ?: 0f)) <= 0.015f }
        ?: NegativePenaltyMode.CUSTOM
}

fun computeBreakEvenGuessPercent(positiveMarks: Float, negativeMarks: Float): Int? {
    if (!positiveMarks.isFinite() || !negativeMarks.isFinite()) return null
    if (positiveMarks <= 0f || negativeMarks <= 0.001f) return null
    return ((negativeMarks / (positiveMarks + negativeMarks)) * 100f)
        .roundToInt()
        .coerceIn(1, 99)
}

fun formatBreakEvenGuessRule(positiveMarks: Float, negativeMarks: Float): String {
    val pct = computeBreakEvenGuessPercent(positiveMarks, negativeMarks)
    return if (pct == null) {
        "Unattempted: 0 • No wrong-answer penalty"
    } else {
        "Unattempted: 0 • Guess break-even: >$pct% chance"
    }
}

fun filterDecimalMarkInput(raw: String): String {
    val out = StringBuilder(raw.length)
    var seenDot = false
    for (ch in raw) {
        if (ch.isDigit()) {
            out.append(ch)
        } else if (ch == '.' && !seenDot) {
            seenDot = true
            out.append(ch)
        }
        if (out.length >= 6) break
    }
    return out.toString()
}

fun parsePositiveMarkInput(raw: String): Float? {
    val parsed = raw.trim().toFloatOrNull() ?: return null
    if (!parsed.isFinite() || parsed <= 0f || parsed > 1000f) return null
    return roundMarksTwoDecimals(parsed).takeIf { it > 0f }
}

fun parseNonNegativeMarkInput(raw: String): Float? {
    val parsed = raw.trim().toFloatOrNull() ?: return null
    if (!parsed.isFinite() || parsed < 0f || parsed > 1000f) return null
    return roundMarksTwoDecimals(parsed)
}

fun draftFromExamPatternPreset(preset: ExamPatternConfig?): MockTestPatternDraft {
    if (preset == null) {
        return MockTestPatternDraft()
    }
    val detectedPenalty = detectPenaltyMode(preset.defaultPositiveMarks, preset.defaultNegativeMarks)
    return MockTestPatternDraft(
        selectedPresetId = preset.patternId,
        positiveMarks = preset.defaultPositiveMarks.takeIf { it > 0f } ?: 1.0f,
        penaltyMode = detectedPenalty,
        customNegativeMarks = roundMarksTwoDecimals(preset.defaultNegativeMarks),
        hasCustomPositiveOverride = false,
        hasCustomPenaltyOverride = false,
        sectionOverrides = emptyMap(),
        strictSectionTimers = preset.strictSectionTimers,
        enforceSectionCutoffs = preset.enforceSectionCutoffs,
        useNtaPaletteStates = preset.useNtaPaletteStates
    )
}

private fun resolveSectionMarks(
    section: ExamSectionConfig,
    draft: MockTestPatternDraft
): Pair<Float, Float> {
    draft.sectionOverrides[section.name]?.let { override ->
        return override.positiveMarks.coerceAtLeast(0.01f) to override.negativeMarks.coerceAtLeast(0f)
    }
    val effPos = if (draft.hasCustomPositiveOverride) {
        draft.effectivePositiveMarks()
    } else {
        section.positiveMarks.takeIf { it > 0f } ?: draft.effectivePositiveMarks()
    }
    val effNeg = when {
        draft.hasCustomPenaltyOverride -> resolveNegativeMarks(
            positiveMarks = effPos,
            penaltyMode = draft.penaltyMode,
            customNegativeMarks = draft.customNegativeMarks
        )
        draft.hasCustomPositiveOverride -> resolveNegativeMarks(
            positiveMarks = effPos,
            penaltyMode = draft.penaltyMode,
            customNegativeMarks = draft.customNegativeMarks
        )
        else -> section.negativeMarks.coerceAtLeast(0f)
    }
    return effPos to effNeg
}

fun resolveEffectiveExamPattern(
    draft: MockTestPatternDraft,
    category: ExamCategory,
    targetExamName: String,
    questionCount: Int,
    timeLimitMinutes: Int
): ExamPatternConfig? {
    val draftPos = draft.effectivePositiveMarks()
    val draftNeg = draft.effectiveNegativeMarks()
    val basePreset = ExamPatternCatalog.findById(draft.selectedPresetId)
    if (basePreset == null) {
        val needsCustomPattern = abs(draftPos - 1.0f) >= 0.005f ||
            draftNeg > 0.005f ||
            !draft.useNtaPaletteStates ||
            draft.sectionOverrides.isNotEmpty()
        if (!needsCustomPattern) return null

        val customLabel = "+${formatExamMarksShort(draftPos)} / -${formatExamMarksShort(draftNeg)}"
        return ExamPatternConfig(
            patternId = "custom_${category.name.lowercase()}",
            examName = targetExamName.ifBlank { category.displayName.split(" ")[0] },
            examCategory = category,
            description = "Custom marking ($customLabel) • Unattempted: 0",
            defaultPositiveMarks = draftPos,
            defaultNegativeMarks = draftNeg,
            strictSectionTimers = false,
            enforceSectionCutoffs = false,
            useNtaPaletteStates = draft.useNtaPaletteStates,
            recommendedTotalQuestions = questionCount.coerceAtLeast(1),
            recommendedDurationMinutes = timeLimitMinutes.coerceAtLeast(1)
        )
    }

    val scaled = ExamPatternCatalog.scaleToQuestionCount(basePreset, questionCount, timeLimitMinutes)
    val adjustedSections = scaled.sections.map { sec ->
        val (secPos, secNeg) = resolveSectionMarks(sec, draft)
        sec.copy(positiveMarks = secPos, negativeMarks = secNeg)
    }

    val hasAnyOverride = draft.hasCustomPositiveOverride ||
        draft.hasCustomPenaltyOverride ||
        draft.sectionOverrides.isNotEmpty()

    val resolvedDefaultPos = when {
        adjustedSections.isNotEmpty() &&
            adjustedSections.all { abs(it.positiveMarks - adjustedSections.first().positiveMarks) < 0.005f } ->
            adjustedSections.first().positiveMarks
        draft.hasCustomPositiveOverride -> draftPos
        else -> scaled.defaultPositiveMarks
    }

    val resolvedDefaultNeg = when {
        adjustedSections.isNotEmpty() &&
            adjustedSections.all { abs(it.negativeMarks - adjustedSections.first().negativeMarks) < 0.005f } ->
            adjustedSections.first().negativeMarks
        draft.hasCustomPenaltyOverride || draft.hasCustomPositiveOverride -> draftNeg
        else -> scaled.defaultNegativeMarks
    }

    val updatedDescription = if (hasAnyOverride) {
        val markText = "+${formatExamMarksShort(resolvedDefaultPos)} / -${formatExamMarksShort(resolvedDefaultNeg)}"
        "${scaled.examName} custom marking ($markText) • Unattempted: 0"
    } else {
        scaled.description
    }

    return scaled.copy(
        description = updatedDescription,
        defaultPositiveMarks = resolvedDefaultPos,
        defaultNegativeMarks = resolvedDefaultNeg,
        strictSectionTimers = draft.strictSectionTimers && adjustedSections.size > 1,
        enforceSectionCutoffs = draft.enforceSectionCutoffs,
        useNtaPaletteStates = draft.useNtaPaletteStates,
        sections = adjustedSections
    )
}

fun formatExamMarksShort(value: Float): String {
    if (!value.isFinite()) return "0"
    val rounded = BigDecimal.valueOf(value.toDouble())
        .setScale(2, RoundingMode.HALF_UP)
    if (rounded.abs() < BigDecimal("0.005")) return "0"
    return rounded.stripTrailingZeros().toPlainString()
}

fun formatPatternDraftSummary(
    draft: MockTestPatternDraft,
    category: ExamCategory,
    targetExamName: String,
    questionCount: Int,
    timeLimitMinutes: Int
): String {
    val pattern = resolveEffectiveExamPattern(
        draft = draft,
        category = category,
        targetExamName = targetExamName,
        questionCount = questionCount,
        timeLimitMinutes = timeLimitMinutes
    )
    if (pattern == null) {
        return "+1 / -0 • Max ${questionCount.coerceAtLeast(1)} marks"
    }
    val secs = pattern.sections
    val posMin = secs.minOfOrNull { it.positiveMarks } ?: pattern.defaultPositiveMarks
    val posMax = secs.maxOfOrNull { it.positiveMarks } ?: pattern.defaultPositiveMarks
    val negMin = secs.minOfOrNull { it.negativeMarks } ?: pattern.defaultNegativeMarks
    val negMax = secs.maxOfOrNull { it.negativeMarks } ?: pattern.defaultNegativeMarks
    val hasMixedSections = secs.size > 1 && (
        abs(posMax - posMin) >= 0.01f || abs(negMax - negMin) >= 0.01f
        )
    val markLabel = if (hasMixedSections) {
        "+${formatExamMarksShort(posMin)}..+${formatExamMarksShort(posMax)} / -${formatExamMarksShort(negMin)}..-${formatExamMarksShort(negMax)}"
    } else {
        val negStr = formatExamMarksShort(pattern.defaultNegativeMarks)
        "+${formatExamMarksShort(pattern.defaultPositiveMarks)} / -$negStr"
    }
    val sectionPart = if (secs.size > 1) " • ${secs.size} sections" else ""
    return "$markLabel$sectionPart • Max ${formatExamMarksShort(pattern.maxMarks)} marks"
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
    var isCustomPositiveExpanded by remember { mutableStateOf(false) }
    var customPositiveText by remember { mutableStateOf(formatExamMarksShort(draft.effectivePositiveMarks())) }
    var customNegativeText by remember { mutableStateOf(formatExamMarksShort(draft.customNegativeMarks)) }
    var showSectionEditor by remember { mutableStateOf(false) }

    val activePositive = draft.effectivePositiveMarks()
    val matchesPresetPositive = POSITIVE_MARK_PRESETS.any { abs(it - activePositive) < 0.005f }

    LaunchedEffect(draft.selectedPresetId, draft.positiveMarks, draft.hasCustomPositiveOverride) {
        val currentParsed = parsePositiveMarkInput(customPositiveText)
        if (currentParsed == null || abs(currentParsed - activePositive) >= 0.005f) {
            customPositiveText = formatExamMarksShort(activePositive)
        }
        if (!matchesPresetPositive) {
            isCustomPositiveExpanded = true
        }
    }

    LaunchedEffect(draft.selectedPresetId, draft.penaltyMode, draft.customNegativeMarks) {
        if (draft.penaltyMode == NegativePenaltyMode.CUSTOM) {
            val currentParsed = parseNonNegativeMarkInput(customNegativeText)
            val targetNeg = roundMarksTwoDecimals(draft.customNegativeMarks)
            if (currentParsed == null || abs(currentParsed - targetNeg) >= 0.005f) {
                customNegativeText = formatExamMarksShort(targetNeg)
            }
        }
    }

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

    val displayedDefaultPos = previewPattern?.defaultPositiveMarks ?: draft.effectivePositiveMarks()
    val displayedDefaultNeg = previewPattern?.defaultNegativeMarks ?: draft.effectiveNegativeMarks()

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
                    val nextDraft = draftFromExamPatternPreset(preset)
                    isCustomPositiveExpanded = !POSITIVE_MARK_PRESETS.any { abs(it - nextDraft.positiveMarks) < 0.005f }
                    customPositiveText = formatExamMarksShort(nextDraft.effectivePositiveMarks())
                    customNegativeText = formatExamMarksShort(nextDraft.customNegativeMarks)
                    onDraftChange(nextDraft)
                    onPresetApplied(preset)
                },
                scrollable = true
            )

            PositiveMarksSelectorRow(
                activePositive = activePositive,
                isCustomExpanded = isCustomPositiveExpanded,
                customPositiveText = customPositiveText,
                onSelectPreset = { pos ->
                    isCustomPositiveExpanded = false
                    customPositiveText = formatExamMarksShort(pos)
                    onDraftChange(
                        draft.copy(
                            positiveMarks = pos,
                            hasCustomPositiveOverride = true,
                            sectionOverrides = emptyMap()
                        )
                    )
                },
                onEnableCustom = {
                    isCustomPositiveExpanded = true
                    customPositiveText = formatExamMarksShort(activePositive)
                },
                onCustomTextChange = { raw ->
                    val filtered = filterDecimalMarkInput(raw)
                    customPositiveText = filtered
                    parsePositiveMarkInput(filtered)?.let { parsed ->
                        onDraftChange(
                            draft.copy(
                                positiveMarks = parsed,
                                hasCustomPositiveOverride = true,
                                sectionOverrides = emptyMap()
                            )
                        )
                    }
                }
            )

            NegativePenaltySelectorRow(
                activePositive = activePositive,
                activePenaltyMode = draft.penaltyMode,
                customNegativeText = customNegativeText,
                onSelectMode = { mode ->
                    if (mode == NegativePenaltyMode.CUSTOM) {
                        val seeded = if (draft.penaltyMode == NegativePenaltyMode.CUSTOM) {
                            roundMarksTwoDecimals(draft.customNegativeMarks)
                        } else {
                            draft.effectiveNegativeMarks()
                        }
                        customNegativeText = formatExamMarksShort(seeded)
                        onDraftChange(
                            draft.copy(
                                penaltyMode = NegativePenaltyMode.CUSTOM,
                                customNegativeMarks = seeded,
                                hasCustomPenaltyOverride = true,
                                sectionOverrides = emptyMap()
                            )
                        )
                    } else {
                        val computed = resolveNegativeMarks(activePositive, mode, 0f)
                        onDraftChange(
                            draft.copy(
                                penaltyMode = mode,
                                customNegativeMarks = computed,
                                hasCustomPenaltyOverride = true,
                                sectionOverrides = emptyMap()
                            )
                        )
                    }
                },
                onCustomTextChange = { raw ->
                    val filtered = filterDecimalMarkInput(raw)
                    customNegativeText = filtered
                    parseNonNegativeMarkInput(filtered)?.let { parsed ->
                        onDraftChange(
                            draft.copy(
                                penaltyMode = NegativePenaltyMode.CUSTOM,
                                customNegativeMarks = parsed,
                                hasCustomPenaltyOverride = true,
                                sectionOverrides = emptyMap()
                            )
                        )
                    }
                }
            )

            val maxPreview = previewPattern?.maxMarks ?: (questionCount.coerceAtLeast(1) * displayedDefaultPos)
            Text(
                text = "${formatBreakEvenGuessRule(displayedDefaultPos, displayedDefaultNeg)} • Max ${formatExamMarksShort(maxPreview)}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted
            )

            if (previewPattern != null && previewPattern.sections.isNotEmpty()) {
                SectionsPreviewAndOverrideBlock(
                    sections = previewPattern.sections,
                    draft = draft,
                    showSectionEditor = showSectionEditor,
                    onToggleSectionEditor = { showSectionEditor = !showSectionEditor },
                    onResetSections = {
                        onDraftChange(
                            draft.copy(
                                hasCustomPositiveOverride = false,
                                hasCustomPenaltyOverride = false,
                                sectionOverrides = emptyMap()
                            )
                        )
                    },
                    onUpdateSection = { secName, newPos, newNeg ->
                        val updated = draft.sectionOverrides.toMutableMap().apply {
                            this[secName] = SectionMarkingOverride(
                                positiveMarks = newPos,
                                negativeMarks = newNeg
                            )
                        }
                        onDraftChange(draft.copy(sectionOverrides = updated))
                    }
                )
            }

            HorizontalDivider(thickness = 1.dp, color = colors.border)

            val hasMultipleSections = (previewPattern?.sections?.size ?: 0) > 1
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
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
private fun PositiveMarksSelectorRow(
    activePositive: Float,
    isCustomExpanded: Boolean,
    customPositiveText: String,
    onSelectPreset: (Float) -> Unit,
    onEnableCustom: () -> Unit,
    onCustomTextChange: (String) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val options = remember {
        POSITIVE_MARK_PRESETS.map { value ->
            SelectionChipOption<Float?>(value, "+${formatExamMarksShort(value)}")
        } + SelectionChipOption<Float?>(null, "Custom")
    }
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Text(
            text = "Marks per Correct Answer (+)",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        SelectionChips(
            options = options,
            isSelected = { opt ->
                if (opt == null) isCustomExpanded
                else !isCustomExpanded && abs(opt - activePositive) < 0.005f
            },
            onSelect = { opt ->
                if (opt == null) onEnableCustom() else onSelectPreset(opt)
            },
            scrollable = true
        )
        AnimatedVisibility(visible = isCustomExpanded) {
            val isValid = parsePositiveMarkInput(customPositiveText) != null
            AppTextField(
                value = customPositiveText,
                onValueChange = onCustomTextChange,
                label = "Custom Positive Marks (+)",
                placeholder = "e.g. 1.5, 2.5, 10",
                errorText = if (!isValid) "Enter a value > 0" else null,
                showClearButton = false,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun NegativePenaltySelectorRow(
    activePositive: Float,
    activePenaltyMode: NegativePenaltyMode,
    customNegativeText: String,
    onSelectMode: (NegativePenaltyMode) -> Unit,
    onCustomTextChange: (String) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val options = remember(activePositive) {
        NegativePenaltyMode.entries.map { mode ->
            val label = when (mode) {
                NegativePenaltyMode.NONE -> mode.label
                NegativePenaltyMode.CUSTOM -> mode.label
                else -> {
                    val amt = resolveNegativeMarks(activePositive, mode, 0f)
                    "${mode.label} (-${formatExamMarksShort(amt)})"
                }
            }
            SelectionChipOption(mode, label)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Text(
            text = "Negative Marking Penalty (-)",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        SelectionChips(
            options = options,
            isSelected = { it == activePenaltyMode },
            onSelect = onSelectMode,
            scrollable = true
        )
        AnimatedVisibility(visible = activePenaltyMode == NegativePenaltyMode.CUSTOM) {
            val isValid = parseNonNegativeMarkInput(customNegativeText) != null
            AppTextField(
                value = customNegativeText,
                onValueChange = onCustomTextChange,
                label = "Custom Wrong-Answer Deduction (-)",
                placeholder = "e.g. 0.25, 0.67, 1.5",
                errorText = if (!isValid) "Enter a value >= 0" else null,
                showClearButton = false,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SectionsPreviewAndOverrideBlock(
    sections: List<ExamSectionConfig>,
    draft: MockTestPatternDraft,
    showSectionEditor: Boolean,
    onToggleSectionEditor: () -> Unit,
    onResetSections: () -> Unit,
    onUpdateSection: (sectionName: String, positiveMarks: Float, negativeMarks: Float) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val hasOverrides = draft.hasCustomPositiveOverride ||
        draft.hasCustomPenaltyOverride ||
        draft.sectionOverrides.isNotEmpty()

    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Sections (${sections.size})",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                if (hasOverrides && draft.selectedPresetId != null) {
                    AppButton(
                        text = "Reset",
                        onClick = onResetSections,
                        leadingIcon = Icons.Default.RestartAlt,
                        variant = AppButtonVariant.GHOST,
                        compactHeight = true
                    )
                }
                AppButton(
                    text = if (showSectionEditor) "Hide Edit" else "Edit Marks",
                    onClick = onToggleSectionEditor,
                    leadingIcon = Icons.Default.Edit,
                    variant = AppButtonVariant.GHOST,
                    compactHeight = true
                )
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            sections.forEach { sec ->
                val negPart = if (sec.negativeMarks > 0f) "-${formatExamMarksShort(sec.negativeMarks)}" else "0"
                val cutoffPart = if (draft.enforceSectionCutoffs && sec.cutoffPercent > 0f) {
                    " • Cut ${formatExamMarksShort(sec.cutoffPercent)}%"
                } else ""
                AppBadge(
                    text = "${sec.name}: ${sec.questionCount}Q • ${sec.timeLimitMinutes}m (+${formatExamMarksShort(sec.positiveMarks)}/$negPart$cutoffPart)"
                )
            }
        }

        AnimatedVisibility(visible = showSectionEditor) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                sections.forEach { sec ->
                    SectionMarkOverrideRow(
                        section = sec,
                        onUpdate = { pos, neg -> onUpdateSection(sec.name, pos, neg) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionMarkOverrideRow(
    section: ExamSectionConfig,
    onUpdate: (positiveMarks: Float, negativeMarks: Float) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var posInput by remember(section.name) { mutableStateOf(formatExamMarksShort(section.positiveMarks)) }
    var negInput by remember(section.name) { mutableStateOf(formatExamMarksShort(section.negativeMarks)) }

    LaunchedEffect(section.positiveMarks, section.negativeMarks) {
        val curPos = parsePositiveMarkInput(posInput)
        if (curPos == null || abs(curPos - section.positiveMarks) >= 0.005f) {
            posInput = formatExamMarksShort(section.positiveMarks)
        }
        val curNeg = parseNonNegativeMarkInput(negInput)
        if (curNeg == null || abs(curNeg - section.negativeMarks) >= 0.005f) {
            negInput = formatExamMarksShort(section.negativeMarks)
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1.2f)) {
            Text(
                text = section.name,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${section.questionCount}Q • ${section.timeLimitMinutes}m",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted
            )
        }
        AppTextField(
            value = posInput,
            onValueChange = { raw ->
                val filtered = filterDecimalMarkInput(raw)
                posInput = filtered
                parsePositiveMarkInput(filtered)?.let { parsedPos ->
                    onUpdate(parsedPos, parseNonNegativeMarkInput(negInput) ?: section.negativeMarks)
                }
            },
            label = "+Marks",
            isError = parsePositiveMarkInput(posInput) == null,
            showClearButton = false,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier
                .weight(0.75f)
                .widthIn(min = 72.dp)
        )
        AppTextField(
            value = negInput,
            onValueChange = { raw ->
                val filtered = filterDecimalMarkInput(raw)
                negInput = filtered
                parseNonNegativeMarkInput(filtered)?.let { parsedNeg ->
                    onUpdate(parsePositiveMarkInput(posInput) ?: section.positiveMarks, parsedNeg)
                }
            },
            label = "-Marks",
            isError = parseNonNegativeMarkInput(negInput) == null,
            showClearButton = false,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier
                .weight(0.75f)
                .widthIn(min = 72.dp)
        )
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
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
