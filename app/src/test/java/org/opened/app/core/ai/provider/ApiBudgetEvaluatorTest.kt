package org.opened.app.core.ai.provider

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiBudgetEvaluatorTest {

    @Test
    fun evaluatesDisabledOkApproachingAndExceededStates() {
        assertEquals(ApiBudgetStatus.DISABLED, ApiBudgetEvaluator.evaluate(5.0, 0.0).status)
        assertEquals(ApiBudgetStatus.OK, ApiBudgetEvaluator.evaluate(2.0, 10.0).status)
        val approaching = ApiBudgetEvaluator.evaluate(8.5, 10.0)
        assertEquals(ApiBudgetStatus.APPROACHING, approaching.status)
        assertEquals(85, approaching.usagePercent)

        val exceeded = ApiBudgetEvaluator.evaluate(9.0, 10.0, estimatedUpcomingUsd = 1.5)
        assertEquals(ApiBudgetStatus.EXCEEDED, exceeded.status)
        assertTrue(exceeded.message.contains("exceeded"))
    }
}
