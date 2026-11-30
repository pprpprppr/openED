package org.opened.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Hub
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
import org.opened.app.core.database.entity.ChapterEntity
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppChip
import org.opened.app.ui.designsystem.AppTextField
import org.opened.app.ui.designsystem.SectionHeader
import org.opened.app.ui.theme.AppTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OutgoingBacklinksSection(
    outgoingChapters: List<ChapterEntity>,
    backlinkChapters: List<ChapterEntity>,
    onChapterClick: (String) -> Unit,
    onGenerateTangent: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var tangentInput by remember { mutableStateOf("") }
    var showTangentInput by remember { mutableStateOf(false) }
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors

    AppCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(spacing.cardPadding)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Icon(
                imageVector = Icons.Default.Hub,
                contentDescription = "Linked Chapters",
                tint = colors.primary,
                modifier = Modifier.size(AppTheme.sizes.iconMd)
            )
            Text(
                text = "Linked Chapters & Backlinks",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
        }

        Spacer(modifier = Modifier.height(spacing.sm))
        HorizontalDivider(color = colors.border)
        Spacer(modifier = Modifier.height(spacing.sm))

        SectionHeader(
            title = "Referenced Here",
            count = outgoingChapters.size
        )
        Spacer(modifier = Modifier.height(spacing.xs))

        if (outgoingChapters.isEmpty()) {
            Text(
                text = "No outgoing chapter references detected.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                outgoingChapters.forEach { target ->
                    AppChip(
                        label = target.title,
                        selected = true,
                        onClick = { onChapterClick(target.title) },
                        leadingIcon = Icons.AutoMirrored.Filled.ArrowForward,
                        showCheckWhenSelected = false
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.md))

        SectionHeader(
            title = "Backlinks",
            count = backlinkChapters.size
        )
        Spacer(modifier = Modifier.height(spacing.xs))

        if (backlinkChapters.isEmpty()) {
            Text(
                text = "No incoming backlinks to this chapter yet.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                backlinkChapters.forEach { source ->
                    AppChip(
                        label = source.title,
                        selected = false,
                        onClick = { onChapterClick(source.title) },
                        leadingIcon = Icons.AutoMirrored.Filled.ArrowBack,
                        showCheckWhenSelected = false
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.md))
        HorizontalDivider(color = colors.border)
        Spacer(modifier = Modifier.height(spacing.sm))

        if (!showTangentInput) {
            AppButton(
                text = "Branch Tangent Sub-Chapter",
                onClick = { showTangentInput = true },
                leadingIcon = Icons.Default.AddCircleOutline,
                variant = AppButtonVariant.TONAL,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                Text(
                    text = "Branch a New Sub-Chapter",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                AppTextField(
                    value = tangentInput,
                    onValueChange = { tangentInput = it },
                    label = "Tangent Concept",
                    placeholder = "e.g. Memory Alignment in eBPF Verifier",
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppButton(
                        text = "Cancel",
                        onClick = {
                            showTangentInput = false
                            tangentInput = ""
                        },
                        variant = AppButtonVariant.GHOST,
                        compactHeight = true
                    )
                    Spacer(modifier = Modifier.size(spacing.xs))
                    AppButton(
                        text = "Generate & Link",
                        onClick = {
                            if (tangentInput.isNotBlank()) {
                                onGenerateTangent(tangentInput.trim())
                                tangentInput = ""
                                showTangentInput = false
                            }
                        },
                        enabled = tangentInput.isNotBlank(),
                        variant = AppButtonVariant.PRIMARY,
                        compactHeight = true
                    )
                }
            }
        }
    }
}
