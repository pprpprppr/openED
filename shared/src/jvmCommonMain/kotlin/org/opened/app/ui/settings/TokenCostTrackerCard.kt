package org.opened.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.opened.app.core.ai.provider.AiCostAggregator
import org.opened.app.core.ai.provider.ApiBudgetEvaluator
import org.opened.app.core.ai.provider.ApiBudgetStatus
import org.opened.app.core.ai.provider.TokenCostSummary
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppCard
import org.opened.app.ui.designsystem.AppIconButton
import org.opened.app.ui.designsystem.AppTextField
import org.opened.app.ui.designsystem.SectionHeader
import org.opened.app.ui.designsystem.SelectionChipOption
import org.opened.app.ui.designsystem.SelectionChips
import org.opened.app.ui.designsystem.StatusBanner
import org.opened.app.ui.designsystem.StatusSeverity
import org.opened.app.ui.theme.AppTheme

private enum class CostBreakdownTab(val label: String) {
    PROVIDER("By Provider"),
    FEATURE("By Feature"),
    TEST("By Exam")
}

@Composable
fun TokenCostTrackerSection(
    summary: TokenCostSummary,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
    monthlySpendUsd: Double = summary.totalEstimatedCostUsd,
    monthlyBudgetUsd: Double = 0.0,
    onUpdateMonthlyBudget: ((Double) -> Unit)? = null
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var selectedTab by remember { mutableStateOf(CostBreakdownTab.PROVIDER) }
    var budgetDraft by remember(monthlyBudgetUsd) {
        mutableStateOf(if (monthlyBudgetUsd > 0.0) monthlyBudgetUsd.toString() else "")
    }
    val budgetEval = remember(monthlySpendUsd, monthlyBudgetUsd) {
        ApiBudgetEvaluator.evaluate(monthlySpendUsd, monthlyBudgetUsd)
    }

    val tabOptions = remember {
        CostBreakdownTab.entries.map { SelectionChipOption(it, it.label) }
    }

    AppCard(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Token & Cost Usage",
            icon = Icons.Default.Paid,
            infoText = "Estimated BYOK API spend per provider, feature, and mock test based on logged input and output tokens.",
            action = if (summary.totalRequests > 0) {
                {
                    AppIconButton(
                        icon = Icons.Default.DeleteOutline,
                        contentDescription = "Clear usage logs",
                        onClick = onClearHistory,
                        tint = colors.textMuted
                    )
                }
            } else null
        )

        Spacer(modifier = Modifier.height(spacing.sm))

        if (budgetEval.status != ApiBudgetStatus.DISABLED) {
            StatusBanner(
                message = budgetEval.message,
                severity = when (budgetEval.status) {
                    ApiBudgetStatus.EXCEEDED -> StatusSeverity.ERROR
                    ApiBudgetStatus.APPROACHING -> StatusSeverity.WARNING
                    else -> StatusSeverity.INFO
                }
            )
            Spacer(modifier = Modifier.height(spacing.xs))
        }

        if (onUpdateMonthlyBudget != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                AppTextField(
                    value = budgetDraft,
                    onValueChange = { raw ->
                        if (raw.all { it.isDigit() || it == '.' }) budgetDraft = raw
                    },
                    label = "Monthly Budget Alert (USD)",
                    placeholder = "0 = disabled (e.g. 10.00)",
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                AppButton(
                    text = "Save",
                    onClick = {
                        onUpdateMonthlyBudget(budgetDraft.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0)
                    },
                    variant = AppButtonVariant.TONAL,
                    compactHeight = true
                )
            }
            Spacer(modifier = Modifier.height(spacing.sm))
        }

        AppCard(
            subtle = true,
            contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.sm),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "TOTAL EST. COST",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                    Text(
                        text = AiCostAggregator.formatUsd(summary.totalEstimatedCostUsd),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.primary
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${AiCostAggregator.formatTokens(summary.totalTokens)} tok (${summary.totalRequests} calls)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "${AiCostAggregator.formatTokens(summary.totalInputTokens)} in • ${AiCostAggregator.formatTokens(summary.totalOutputTokens)} out",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.sm))

        SelectionChips(
            options = tabOptions,
            isSelected = { it == selectedTab },
            onSelect = { selectedTab = it },
            scrollable = true
        )

        Spacer(modifier = Modifier.height(spacing.xs))
        HorizontalDivider(thickness = 1.dp, color = colors.border)
        Spacer(modifier = Modifier.height(spacing.sm))

        when (selectedTab) {
            CostBreakdownTab.PROVIDER -> {
                if (summary.byProvider.isEmpty()) {
                    EmptyUsageHint()
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        summary.byProvider.forEach { row ->
                            UsageBreakdownRow(
                                title = row.providerName,
                                subtitle = "${row.requests} calls • ${AiCostAggregator.formatTokens(row.inputTokens)} in / ${AiCostAggregator.formatTokens(row.outputTokens)} out",
                                costText = AiCostAggregator.formatUsd(row.estimatedCostUsd)
                            )
                        }
                    }
                }
            }
            CostBreakdownTab.FEATURE -> {
                if (summary.byFeature.isEmpty()) {
                    EmptyUsageHint()
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        summary.byFeature.forEach { row ->
                            UsageBreakdownRow(
                                title = row.feature.displayName,
                                subtitle = "${row.requests} calls • ${AiCostAggregator.formatTokens(row.totalTokens)} tok",
                                costText = AiCostAggregator.formatUsd(row.estimatedCostUsd)
                            )
                        }
                    }
                }
            }
            CostBreakdownTab.TEST -> {
                if (summary.byTest.isEmpty()) {
                    Text(
                        text = "Generate or refine a mock test to track per-test cost.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        summary.byTest.take(15).forEach { row ->
                            UsageBreakdownRow(
                                title = row.testTitle,
                                subtitle = "${row.requests} calls • ${AiCostAggregator.formatTokens(row.totalTokens)} tok",
                                costText = AiCostAggregator.formatUsd(row.estimatedCostUsd)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyUsageHint() {
    Text(
        text = "No API usage recorded yet.",
        style = MaterialTheme.typography.bodySmall,
        color = AppTheme.colors.textMuted
    )
}

@Composable
private fun UsageBreakdownRow(
    title: String,
    subtitle: String,
    costText: String
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    AppCard(
        subtle = true,
        contentPadding = PaddingValues(horizontal = spacing.sm, vertical = spacing.xs),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = spacing.sm)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = costText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = colors.primary
            )
        }
    }
}
