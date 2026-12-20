package com.example.domain.engine

import kotlin.math.roundToInt

/**
 * Computes 1..5 stars per level using 4 weighted factors (total 100 pts),
 * Option B anti-cheat/spam caps, and a smooth per-level curve across difficulty 0..100.
 */
object StarRatingEngine {

    const val MAX_LEVEL_HINTS = 3
    const val MAX_LEVEL_SHRINKS = 2
    const val MAX_STARS_PER_LEVEL = 5

    fun computeStars(
        accuracyPct: Int,
        hintsUsed: Int,
        shrinkCount: Int,
        peakShrinkPct: Int,
        levelDifficultyScore: Int
    ): Int {
        val safeAcc = accuracyPct.coerceIn(0, 100)
        val safeHints = hintsUsed.coerceAtLeast(0)
        val safeShrinks = shrinkCount.coerceAtLeast(0)
        val safeShrinkPct = peakShrinkPct.coerceIn(0, 100)

        // Option B fairness caps: random spam-tapping, heavy shortcuts, or any paid extra hint/shrink cap at 1 star
        if (safeAcc < 35) return 1
        if (safeHints > MAX_LEVEL_HINTS || safeShrinks > MAX_LEVEL_SHRINKS) return 1
        if (safeHints >= MAX_LEVEL_HINTS && safeShrinks >= MAX_LEVEL_SHRINKS) return 1

        val accuracyPoints = computeAccuracyPoints(safeAcc)
        val hintPoints = when (safeHints) {
            0 -> 25
            1 -> 17
            2 -> 10
            else -> 0
        }
        val shrinkCountPoints = when (safeShrinks) {
            0 -> 10
            1 -> 5
            else -> 0
        }
        val shrinkAmountPoints = when {
            safeShrinkPct == 0 -> 15
            safeShrinkPct <= 15 -> 10
            safeShrinkPct <= 25 -> 7
            else -> 0
        }

        val performanceScore = (accuracyPoints + hintPoints + shrinkCountPoints + shrinkAmountPoints)
            .coerceIn(0, 100)

        // Smooth per-level cutoff curve from Lv 1 (d=0.0) to Lv 10,000 (d=1.0).
        // Note: any hint or shrink reduces max score to <= 92 (< 95), so 5 stars ALWAYS requires 0 hints & 0 shrink.
        val d = levelDifficultyScore.coerceIn(0, 100) / 100.0
        val fiveStarCutoff = (100.0 - d * 5.0).roundToInt()   // 100 -> 95
        val fourStarCutoff = (80.0 - d * 7.0).roundToInt()    // 80 -> 73
        val threeStarCutoff = (62.0 - d * 7.0).roundToInt()   // 62 -> 55
        val twoStarCutoff = (36.0 - d * 6.0).roundToInt()     // 36 -> 30

        return when {
            performanceScore >= fiveStarCutoff -> 5
            performanceScore >= fourStarCutoff -> 4
            performanceScore >= threeStarCutoff -> 3
            performanceScore >= twoStarCutoff -> 2
            else -> 1
        }
    }

    private fun computeAccuracyPoints(accuracyPct: Int): Int {
        return when {
            accuracyPct >= 100 -> 50
            accuracyPct >= 85 -> 39 + ((accuracyPct - 85) * 11) / 15
            accuracyPct >= 75 -> 28 + ((accuracyPct - 75) * 11) / 10
            accuracyPct >= 50 -> 15 + ((accuracyPct - 50) * 13) / 25
            accuracyPct >= 35 -> 6 + ((accuracyPct - 35) * 9) / 15
            else -> 0
        }
    }
}
