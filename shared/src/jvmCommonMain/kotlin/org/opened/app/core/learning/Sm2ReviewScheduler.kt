package org.opened.app.core.learning

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

enum class Sm2Rating(val quality: Int, val label: String) {
    AGAIN(1, "Again"),
    HARD(3, "Hard"),
    GOOD(4, "Good"),
    EASY(5, "Easy")
}

@Serializable
data class Sm2ReviewCardState(
    val cardId: String,
    val repetitions: Int = 0,
    val intervalDays: Int = 0,
    val easeFactor: Double = 2.5,
    val dueAtMillis: Long = 0L,
    val lastReviewedAtMillis: Long = 0L
)

object Sm2ReviewScheduler {
    private const val DAY_MS = 24L * 60L * 60L * 1000L

    fun applyRating(
        current: Sm2ReviewCardState,
        rating: Sm2Rating,
        nowMillis: Long = System.currentTimeMillis()
    ): Sm2ReviewCardState {
        val q = rating.quality
        val nextEase = (current.easeFactor + (0.1 - (5 - q) * (0.08 + (5 - q) * 0.02)))
            .coerceAtLeast(1.3)

        val (nextReps, nextInterval) = if (q < 3) {
            0 to 1
        } else {
            val reps = current.repetitions + 1
            val interval = when {
                reps == 1 -> if (rating == Sm2Rating.EASY) 4 else 1
                reps == 2 -> if (rating == Sm2Rating.HARD) 4 else 6
                else -> {
                    val base = (current.intervalDays.coerceAtLeast(1) * nextEase)
                    val adjusted = when (rating) {
                        Sm2Rating.HARD -> base * 0.8
                        Sm2Rating.EASY -> base * 1.3
                        else -> base
                    }
                    adjusted.roundToInt().coerceAtLeast(current.intervalDays + 1)
                }
            }
            reps to interval
        }

        return current.copy(
            repetitions = nextReps,
            intervalDays = nextInterval,
            easeFactor = nextEase,
            dueAtMillis = nowMillis + nextInterval * DAY_MS,
            lastReviewedAtMillis = nowMillis
        )
    }

    fun isDue(state: Sm2ReviewCardState?, nowMillis: Long = System.currentTimeMillis()): Boolean {
        return state == null || state.dueAtMillis <= nowMillis
    }
}
