package org.opened.app.core.ai.provider

enum class ApiBudgetStatus {
    DISABLED,
    OK,
    APPROACHING,
    EXCEEDED
}

data class ApiBudgetEvaluation(
    val status: ApiBudgetStatus,
    val monthlySpendUsd: Double,
    val monthlyBudgetUsd: Double,
    val projectedSpendUsd: Double,
    val usagePercent: Int,
    val message: String
)

object ApiBudgetEvaluator {
    fun evaluate(
        monthlySpendUsd: Double,
        monthlyBudgetUsd: Double,
        estimatedUpcomingUsd: Double = 0.0
    ): ApiBudgetEvaluation {
        val safeSpend = monthlySpendUsd.coerceAtLeast(0.0)
        val safeBudget = monthlyBudgetUsd.coerceAtLeast(0.0)
        val safeUpcoming = estimatedUpcomingUsd.coerceAtLeast(0.0)
        val projected = safeSpend + safeUpcoming

        if (safeBudget <= 0.0) {
            return ApiBudgetEvaluation(
                status = ApiBudgetStatus.DISABLED,
                monthlySpendUsd = safeSpend,
                monthlyBudgetUsd = 0.0,
                projectedSpendUsd = projected,
                usagePercent = 0,
                message = ""
            )
        }

        val pct = ((projected / safeBudget) * 100.0).toInt().coerceAtLeast(0)
        val spendLabel = AiCostAggregator.formatUsd(safeSpend)
        val budgetLabel = AiCostAggregator.formatUsd(safeBudget)
        val projLabel = AiCostAggregator.formatUsd(projected)

        return when {
            projected >= safeBudget -> ApiBudgetEvaluation(
                status = ApiBudgetStatus.EXCEEDED,
                monthlySpendUsd = safeSpend,
                monthlyBudgetUsd = safeBudget,
                projectedSpendUsd = projected,
                usagePercent = pct,
                message = if (safeUpcoming > 0.0) {
                    "Monthly API budget ($budgetLabel) would be exceeded (current $spendLabel, est. $projLabel)."
                } else {
                    "Monthly API budget reached: $spendLabel spent of $budgetLabel limit ($pct%)."
                }
            )
            projected >= safeBudget * 0.8 -> ApiBudgetEvaluation(
                status = ApiBudgetStatus.APPROACHING,
                monthlySpendUsd = safeSpend,
                monthlyBudgetUsd = safeBudget,
                projectedSpendUsd = projected,
                usagePercent = pct,
                message = if (safeUpcoming > 0.0) {
                    "Approaching monthly API budget: $projLabel projected of $budgetLabel ($pct%)."
                } else {
                    "Approaching monthly API budget: $spendLabel of $budgetLabel ($pct%)."
                }
            )
            else -> ApiBudgetEvaluation(
                status = ApiBudgetStatus.OK,
                monthlySpendUsd = safeSpend,
                monthlyBudgetUsd = safeBudget,
                projectedSpendUsd = projected,
                usagePercent = pct,
                message = "$spendLabel of $budgetLabel monthly budget used ($pct%)."
            )
        }
    }
}
