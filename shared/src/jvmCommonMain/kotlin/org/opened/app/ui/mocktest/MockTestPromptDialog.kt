package org.opened.app.ui.mocktest

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.opened.app.core.database.entity.MockTestEntity
import org.opened.app.core.database.entity.MockTestPromptEntity
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppIconButton
import org.opened.app.ui.platform.rememberPlatformCopyFeedback
import org.opened.app.ui.theme.AppTheme

private enum class PromptViewerTab(val label: String) {
    CUSTOM("Custom Prompt"),
    SYSTEM("System"),
    FULL("Full Prompt")
}

internal fun formatMockTestPromptBundle(
    test: MockTestEntity,
    prompts: List<MockTestPromptEntity>,
    coursePromptFallback: String
): String = buildString {
    appendLine("# Mock Test Prompt: ${test.title}")
    appendLine("Category: ${test.examCategory.name}")
    if (test.targetExamName.isNotBlank()) {
        appendLine("Target Exam: ${test.targetExamName}")
    }
    appendLine()

    val effectiveCustom = test.customPrompt.ifBlank { "" }
    if (effectiveCustom.isNotBlank()) {
        appendLine("## Custom Prompt")
        appendLine(effectiveCustom)
        appendLine()
    } else if (coursePromptFallback.isNotBlank()) {
        appendLine("## Current Course Custom Prompt (Fallback — may differ from generation time)")
        appendLine(coursePromptFallback)
        appendLine()
    }

    if (prompts.isNotEmpty()) {
        val sorted = prompts.sortedBy { it.batchNumber }
        val distinctSys = sorted.map { it.systemInstruction.trim() }.filter { it.isNotEmpty() }.distinct()
        if (distinctSys.isNotEmpty()) {
            appendLine("## System Instruction")
            distinctSys.forEachIndexed { idx, sys ->
                if (distinctSys.size > 1) appendLine("### Variant ${idx + 1}")
                appendLine(sys)
                appendLine()
            }
        }
        sorted.forEach { batch ->
            appendLine("## Generation Prompt — Batch ${batch.batchNumber}")
            appendLine(batch.promptText)
            appendLine()
        }
    }
}.trimEnd()

@Composable
fun MockTestPromptDialog(
    test: MockTestEntity,
    prompts: List<MockTestPromptEntity>,
    coursePromptFallback: String,
    isLoading: Boolean,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val copyFeedback = rememberPlatformCopyFeedback()

    val sortedPrompts = remember(prompts) { prompts.sortedBy { it.batchNumber } }
    var selectedTab by remember(test.id) { mutableStateOf(PromptViewerTab.FULL) }
    var selectedBatchIdx by remember(test.id) { mutableIntStateOf(0) }
    var initializedTabForTest by remember(test.id) { mutableStateOf(false) }

    LaunchedEffect(test.id, isLoading, sortedPrompts.size) {
        if (!isLoading && !initializedTabForTest) {
            selectedTab = when {
                sortedPrompts.isNotEmpty() -> PromptViewerTab.FULL
                test.customPrompt.isNotBlank() || coursePromptFallback.isNotBlank() -> PromptViewerTab.CUSTOM
                else -> PromptViewerTab.FULL
            }
            initializedTabForTest = true
        }
    }

    val safeBatchIdx = selectedBatchIdx.coerceIn(0, (sortedPrompts.size - 1).coerceAtLeast(0))
    val activeBatch = sortedPrompts.getOrNull(safeBatchIdx)

    val activeSectionText = when (selectedTab) {
        PromptViewerTab.CUSTOM -> test.customPrompt.ifBlank { coursePromptFallback }
        PromptViewerTab.SYSTEM -> activeBatch?.systemInstruction.orEmpty()
        PromptViewerTab.FULL -> activeBatch?.promptText.orEmpty()
    }
    val hasAnyCopyableContent = test.customPrompt.isNotBlank() ||
        coursePromptFallback.isNotBlank() ||
        sortedPrompts.isNotEmpty()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 760.dp)
                .padding(vertical = spacing.lg),
            shape = RoundedCornerShape(16.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(spacing.lg)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Generation Prompt",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = test.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    AppIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = "Close prompt viewer",
                        onClick = onDismiss,
                        tint = colors.textMuted
                    )
                }

                Spacer(modifier = Modifier.height(spacing.sm))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    PromptViewerTab.entries.forEach { tab ->
                        val isSelected = selectedTab == tab
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) colors.primary.copy(alpha = 0.14f) else colors.surfaceSubtle,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) colors.primary.copy(alpha = 0.55f) else colors.border
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedTab = tab }
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) colors.primary else colors.textMuted,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                if ((selectedTab == PromptViewerTab.FULL || selectedTab == PromptViewerTab.SYSTEM) && sortedPrompts.size > 1) {
                    Spacer(modifier = Modifier.height(spacing.xs))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Batches:",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                        sortedPrompts.forEachIndexed { index, batch ->
                            val isBatchSelected = index == safeBatchIdx
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isBatchSelected) colors.secondary.copy(alpha = 0.14f) else colors.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isBatchSelected) colors.secondary.copy(alpha = 0.55f) else colors.border
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { selectedBatchIdx = index }
                            ) {
                                Text(
                                    text = "Batch ${batch.batchNumber}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isBatchSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isBatchSelected) colors.secondary else colors.textMuted,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(spacing.sm))

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 400.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = colors.surfaceSubtle,
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    when {
                        isLoading -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    color = colors.primary,
                                    strokeWidth = 2.5.dp
                                )
                            }
                        }
                        else -> {
                            val scrollState = rememberScrollState()
                            LaunchedEffect(selectedTab, safeBatchIdx) {
                                scrollState.scrollTo(0)
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(scrollState)
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                when (selectedTab) {
                                    PromptViewerTab.CUSTOM -> {
                                        when {
                                            test.customPrompt.isNotBlank() -> {
                                                SelectionContainer {
                                                    Text(
                                                        text = test.customPrompt,
                                                        style = MaterialTheme.typography.bodySmall.copy(
                                                            fontFamily = FontFamily.Monospace,
                                                            lineHeight = 18.sp
                                                        ),
                                                        color = colors.textPrimary
                                                    )
                                                }
                                            }
                                            coursePromptFallback.isNotBlank() -> {
                                                Text(
                                                    text = "No per-test custom prompt was saved for this test. Showing the current course custom prompt (may differ from generation time):",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.warning
                                                )
                                                SelectionContainer {
                                                    Text(
                                                        text = coursePromptFallback,
                                                        style = MaterialTheme.typography.bodySmall.copy(
                                                            fontFamily = FontFamily.Monospace,
                                                            lineHeight = 18.sp
                                                        ),
                                                        color = colors.textPrimary
                                                    )
                                                }
                                            }
                                            else -> {
                                                Text(
                                                    text = "No custom prompt was provided for this mock test.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.textMuted
                                                )
                                            }
                                        }
                                    }
                                    PromptViewerTab.SYSTEM -> {
                                        when {
                                            sortedPrompts.isEmpty() -> {
                                                Text(
                                                    text = "System instruction wasn't saved for this older mock test. Newly generated or regenerated tests will store it here.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.textMuted
                                                )
                                            }
                                            activeBatch?.systemInstruction.isNullOrBlank() -> {
                                                Text(
                                                    text = "No custom system instruction was configured during generation.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.textMuted
                                                )
                                            }
                                            else -> {
                                                SelectionContainer {
                                                    Text(
                                                        text = activeBatch!!.systemInstruction,
                                                        style = MaterialTheme.typography.bodySmall.copy(
                                                            fontFamily = FontFamily.Monospace,
                                                            lineHeight = 18.sp
                                                        ),
                                                        color = colors.textPrimary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    PromptViewerTab.FULL -> {
                                        if (activeBatch == null) {
                                            Text(
                                                text = "Full generation prompt wasn't saved for this older mock test. Newly generated or regenerated mock tests will save every batch's exact prompt here.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textMuted
                                            )
                                        } else {
                                            Text(
                                                text = "Batch ${activeBatch.batchNumber} of ${sortedPrompts.size} • ${activeBatch.promptText.length} chars",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                color = colors.textMuted
                                            )
                                            SelectionContainer {
                                                Text(
                                                    text = activeBatch.promptText,
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontFamily = FontFamily.Monospace,
                                                        lineHeight = 18.sp
                                                    ),
                                                    color = colors.textPrimary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(spacing.sm))
                HorizontalDivider(color = colors.border)
                Spacer(modifier = Modifier.height(spacing.sm))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppButton(
                        text = "Copy Tab",
                        onClick = {
                            copyFeedback(
                                "Mock Test ${selectedTab.label}",
                                activeSectionText,
                                "${selectedTab.label} copied"
                            )
                        },
                        enabled = !isLoading && activeSectionText.isNotBlank(),
                        variant = AppButtonVariant.OUTLINED,
                        leadingIcon = Icons.Default.ContentCopy,
                        compactHeight = true
                    )
                    AppButton(
                        text = "Copy All",
                        onClick = {
                            val fullText = formatMockTestPromptBundle(test, sortedPrompts, coursePromptFallback)
                            copyFeedback("Mock Test Prompts", fullText, "Full prompt copied")
                        },
                        enabled = !isLoading && hasAnyCopyableContent,
                        variant = AppButtonVariant.PRIMARY,
                        leadingIcon = Icons.Default.ContentCopy,
                        compactHeight = true
                    )
                }
            }
        }
    }
}
