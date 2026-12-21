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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import org.opened.app.core.ai.AcademicDomain
import org.opened.app.core.ai.RefineAction
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppChip
import org.opened.app.ui.designsystem.AppIconButton
import org.opened.app.ui.designsystem.AppTextField
import org.opened.app.ui.designsystem.SectionHeader
import org.opened.app.ui.theme.AppTheme

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InlineRefineBottomSheet(
    selectedSnippet: String,
    isRefining: Boolean,
    onDismiss: () -> Unit,
    onApplyRefinement: (String, RefineAction, String?) -> Unit,
    domain: AcademicDomain = AcademicDomain.SOFTWARE_AND_CS
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedAction by remember { mutableStateOf(RefineAction.SIMPLIFY) }
    var customPrompt by remember { mutableStateOf("") }
    var snippetText by remember { mutableStateOf(selectedSnippet) }

    val isCsDomain = domain == AcademicDomain.SOFTWARE_AND_CS
    val addCodeMathLabel = when (domain) {
        AcademicDomain.SOFTWARE_AND_CS -> "Add Code/Math Example"
        AcademicDomain.MATH_AND_PHYSICAL_SCIENCES -> "Add Math Formulation"
        else -> "Add Case Study / Example"
    }
    val customPlaceholder = if (isCsDomain) {
        "e.g. Rewrite with async/await coroutines in Kotlin..."
    } else {
        "e.g. Add a real-world case study or historical context..."
    }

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
                .padding(horizontal = spacing.screenHorizontal, vertical = spacing.xs)
                .imePadding()
                .verticalScroll(rememberScrollState())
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
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(AppTheme.sizes.iconMd)
                    )
                    Spacer(modifier = Modifier.width(spacing.sm))
                    Text(
                        text = "Refine & Correct Passage",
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

            Spacer(modifier = Modifier.height(spacing.sm))

            SectionHeader(
                title = "Depth Presets",
                infoTitle = "Depth Level Switcher",
                infoText = "Rewrite the entire chapter at a beginner, practical, or deep academic/technical level in one tap."
            )
            Spacer(modifier = Modifier.height(spacing.xs))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                if (isCsDomain) {
                    DepthPresetCard(
                        icon = Icons.Default.School,
                        title = "Explain for Beginners",
                        description = "Real-world analogies, progressive code walkthroughs, diagram, and pitfalls table.",
                        isEnabled = !isRefining,
                        onClick = {
                            onApplyRefinement(
                                "",
                                RefineAction.CUSTOM,
                                "Rewrite this entire chapter from zero assumptions for a beginner. Strictly forbid obscure compiler/C-struct internals. Start with a clear everyday real-world analogy. Include a simple ```diagram flowchart, 3 to 4 progressive well-commented code walkthroughs with inputs and outputs, and a common pitfalls section with a markdown table. Only use LaTeX math if it is a pure math topic."
                            )
                        }
                    )

                    DepthPresetCard(
                        icon = Icons.Default.Build,
                        title = "Practical & Hands-On",
                        description = "Idiomatic patterns, realistic architectures, and production debugging scenarios.",
                        isEnabled = !isRefining,
                        onClick = {
                            onApplyRefinement(
                                "",
                                RefineAction.CUSTOM,
                                "Rewrite this chapter with a practical, hands-on focus. Include idiomatic patterns, real-world architecture, multiple concrete code examples solving realistic problems, and common production debugging scenarios."
                            )
                        }
                    )

                    DepthPresetCard(
                        icon = Icons.Default.Science,
                        title = "Deep Technical Dive",
                        description = "Systems internals, memory layout, complexity proofs, and scaling optimizations.",
                        isEnabled = !isRefining,
                        onClick = {
                            onApplyRefinement(
                                "",
                                RefineAction.CUSTOM,
                                "Rewrite this chapter as a deep technical dive. Explore under-the-hood systems architecture, memory layout, algorithmic complexity proofs, and advanced edge-case performance optimizations."
                            )
                        }
                    )
                } else {
                    DepthPresetCard(
                        icon = Icons.Default.School,
                        title = "Explain for Beginners",
                        description = "Clear analogies, zero unexplained jargon, step-by-step walkthroughs, and diagram.",
                        isEnabled = !isRefining,
                        onClick = {
                            onApplyRefinement(
                                "",
                                RefineAction.CUSTOM,
                                "Rewrite this entire chapter from zero assumptions for a beginner in ${domain.displayName}. Strictly forbid any programming code or pseudocode. Start with a clear everyday real-world analogy, structured visual flowchart, and concrete real-world examples."
                            )
                        }
                    )

                    DepthPresetCard(
                        icon = Icons.Default.Build,
                        title = "Practical & Applied",
                        description = "Applied case studies, real-world mechanisms, and concrete worked examples.",
                        isEnabled = !isRefining,
                        onClick = {
                            onApplyRefinement(
                                "",
                                RefineAction.CUSTOM,
                                "Rewrite this chapter with an applied, practical focus in ${domain.displayName}. Provide realistic case studies, practical mechanisms, and concrete worked examples. Strictly forbid any programming code or pseudocode."
                            )
                        }
                    )

                    DepthPresetCard(
                        icon = Icons.Default.Science,
                        title = "Deep Academic Dive",
                        description = "Scholarly rigor, primary literature, theoretical models, and boundary analysis.",
                        isEnabled = !isRefining,
                        onClick = {
                            onApplyRefinement(
                                "",
                                RefineAction.CUSTOM,
                                "Rewrite this chapter as a deep academic dive in ${domain.displayName}. Explore advanced theoretical models, nuanced historical/scientific frameworks, and boundary conditions. Strictly forbid any programming code or pseudocode."
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(spacing.md))
            HorizontalDivider(color = colors.border)
            Spacer(modifier = Modifier.height(spacing.md))

            SectionHeader(title = "Selected Passage")
            Spacer(modifier = Modifier.height(spacing.xs))
            AppTextField(
                value = snippetText,
                onValueChange = { snippetText = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = false,
                minLines = 2,
                maxLines = 4,
                placeholder = "Paste or type passage from chapter..."
            )

            Spacer(modifier = Modifier.height(spacing.md))

            SectionHeader(title = "Transformation Action")
            Spacer(modifier = Modifier.height(spacing.xs))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                AppChip(
                    label = "Simplify",
                    selected = selectedAction == RefineAction.SIMPLIFY,
                    onClick = { selectedAction = RefineAction.SIMPLIFY },
                    leadingIcon = Icons.Default.Psychology
                )

                AppChip(
                    label = addCodeMathLabel,
                    selected = selectedAction == RefineAction.ADD_CODE_MATH,
                    onClick = { selectedAction = RefineAction.ADD_CODE_MATH },
                    leadingIcon = if (isCsDomain) Icons.Default.Code else Icons.Default.AutoAwesome
                )

                AppChip(
                    label = "Fact-Check & Correct",
                    selected = selectedAction == RefineAction.FACT_CHECK_CORRECT,
                    onClick = { selectedAction = RefineAction.FACT_CHECK_CORRECT },
                    leadingIcon = Icons.AutoMirrored.Filled.FactCheck
                )

                AppChip(
                    label = "Custom Prompt",
                    selected = selectedAction == RefineAction.CUSTOM,
                    onClick = { selectedAction = RefineAction.CUSTOM },
                    leadingIcon = Icons.Default.EditNote
                )
            }

            if (selectedAction == RefineAction.CUSTOM) {
                Spacer(modifier = Modifier.height(spacing.sm))
                AppTextField(
                    value = customPrompt,
                    onValueChange = { customPrompt = it },
                    label = "Custom Instruction",
                    placeholder = customPlaceholder,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(spacing.lg))

            AppButton(
                text = if (isRefining) "Refining Chapter..." else "Apply & Update Chapter",
                onClick = {
                    onApplyRefinement(
                        snippetText,
                        selectedAction,
                        if (selectedAction == RefineAction.CUSTOM) customPrompt else null
                    )
                },
                enabled = !isRefining && snippetText.isNotBlank(),
                loading = isRefining,
                leadingIcon = Icons.Default.AutoAwesome,
                variant = AppButtonVariant.PRIMARY,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun DepthPresetCard(
    icon: ImageVector,
    title: String,
    description: String,
    isEnabled: Boolean,
    onClick: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    AppCard(
        onClick = if (isEnabled) onClick else null,
        selected = isEnabled,
        containerColor = colors.primarySoft.copy(alpha = if (isEnabled) 0.35f else 0.18f),
        borderColor = colors.primary.copy(alpha = if (isEnabled) 0.35f else 0.15f),
        contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.sm),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(AppTheme.sizes.iconMd)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
            }
        }
    }
}
