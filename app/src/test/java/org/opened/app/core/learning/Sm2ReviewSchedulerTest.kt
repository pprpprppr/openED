package org.opened.app.core.learning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Sm2ReviewSchedulerTest {

    @Test
    fun applyRatingProgressesIntervalsAndResetsOnAgain() {
        val now = 1_700_000_000_000L
        val initial = Sm2ReviewCardState(cardId = "m1")
        assertTrue(Sm2ReviewScheduler.isDue(null, now))

        val r1 = Sm2ReviewScheduler.applyRating(initial, Sm2Rating.GOOD, now)
        assertEquals(1, r1.repetitions)
        assertEquals(1, r1.intervalDays)
        assertFalse(Sm2ReviewScheduler.isDue(r1, now))
        assertTrue(Sm2ReviewScheduler.isDue(r1, now + 2L * 86_400_000L))

        val r2 = Sm2ReviewScheduler.applyRating(r1, Sm2Rating.GOOD, now)
        assertEquals(2, r2.repetitions)
        assertEquals(6, r2.intervalDays)

        val r3 = Sm2ReviewScheduler.applyRating(r2, Sm2Rating.EASY, now)
        assertTrue(r3.intervalDays > r2.intervalDays)

        val reset = Sm2ReviewScheduler.applyRating(r3, Sm2Rating.AGAIN, now)
        assertEquals(0, reset.repetitions)
        assertEquals(1, reset.intervalDays)
        assertTrue(reset.easeFactor >= 1.3)
    }
}
