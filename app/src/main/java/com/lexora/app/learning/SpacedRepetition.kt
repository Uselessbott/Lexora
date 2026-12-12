package com.lexora.app.learning

import com.lexora.app.domain.model.LearningStatus
import com.lexora.app.domain.model.ReviewQuality
import com.lexora.app.domain.model.VocabEntry
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Simple SM-2-inspired spaced repetition.
 *
 * Initial intervals (per product spec):
 * - Forgot: 1 day
 * - Difficult: 1 day
 * - Remembered: 3 days
 * - Easy: 7 days
 *
 * Subsequent intervals grow based on ease factor and quality.
 * Ease factor is clamped to [1.3, 3.0].
 */
object SpacedRepetition {

    data class ReviewResult(
        val status: LearningStatus,
        val nextReviewAt: Long,
        val intervalDays: Int,
        val easeFactor: Float,
        val lastReviewedAt: Long
    )

    fun apply(entry: VocabEntry, quality: ReviewQuality, now: Long = System.currentTimeMillis()): ReviewResult {
        val currentEase = entry.easeFactor.coerceIn(1.3f, 3.0f)
        val newEase = (currentEase + easeDelta(quality)).coerceIn(1.3f, 3.0f)

        val intervalDays = if (entry.reviewCount == 0 || entry.status == LearningStatus.NEW) {
            // First review uses the fixed initial intervals from the spec
            when (quality) {
                ReviewQuality.FORGOT -> 1
                ReviewQuality.DIFFICULT -> 1
                ReviewQuality.REMEMBERED -> 3
                ReviewQuality.EASY -> 7
            }
        } else {
            when (quality) {
                ReviewQuality.FORGOT -> 1
                ReviewQuality.DIFFICULT -> max(1, (entry.intervalDays * 1.2f).roundToInt())
                ReviewQuality.REMEMBERED -> max(2, (entry.intervalDays * newEase).roundToInt())
                ReviewQuality.EASY -> max(4, (entry.intervalDays * newEase * 1.3f).roundToInt())
            }
        }

        val nextReviewAt = now + intervalDays * DAY_MS

        val status = when (quality) {
            ReviewQuality.FORGOT, ReviewQuality.DIFFICULT -> LearningStatus.LEARNING
            ReviewQuality.REMEMBERED -> if (intervalDays >= 7) LearningStatus.LEARNED else LearningStatus.LEARNING
            ReviewQuality.EASY -> LearningStatus.LEARNED
        }

        return ReviewResult(
            status = status,
            nextReviewAt = nextReviewAt,
            intervalDays = intervalDays,
            easeFactor = newEase,
            lastReviewedAt = now
        )
    }

    private fun easeDelta(quality: ReviewQuality): Float = when (quality) {
        ReviewQuality.FORGOT -> -0.30f
        ReviewQuality.DIFFICULT -> -0.15f
        ReviewQuality.REMEMBERED -> 0.0f
        ReviewQuality.EASY -> 0.15f
    }

    const val DAY_MS: Long = 24L * 60L * 60L * 1000L
}
