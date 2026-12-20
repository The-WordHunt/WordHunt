package com.example.domain.engine

import kotlin.math.roundToInt

/**
 * Computes 1..5 stars per level using 4 weighted factors (total 100 pts),
 * Option B anti-cheat/spam caps, and a smooth per-level curve across difficulty 0..100.
 */
object StarRatingEngine {

    const val MAX_LEVEL_HINTS = 1
    const val MAX_LEVEL_SHRINKS = 1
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

        if (safeAcc < 35) return 1

        val paidHints = (safeHints - MAX_LEVEL_HINTS).coerceAtLeast(0)
        val paidShrinks = (safeShrinks - MAX_LEVEL_SHRINKS).coerceAtLeast(0)
        val totalPaidUses = paidHints + paidShrinks
        if (totalPaidUses >= 2) return 1

        val accuracyPoints = computeAccuracyPoints(safeAcc)
        val hintPoints = if (safeHints == 0) 25 else 10
        val shrinkCountPoints = if (safeShrinks == 0) 10 else 0
        val shrinkAmountPoints = when {
            safeShrinkPct == 0 -> 15
            safeShrinkPct <= 15 -> 10
            safeShrinkPct <= 25 -> 7
            else -> 0
        }

        val performanceScore = (accuracyPoints + hintPoints + shrinkCountPoints + shrinkAmountPoints)
            .coerceIn(0, 100)

        // Smooth per-level cutoff curve from Lv 1 (d=0.0) to Lv 10,000 (d=1.0).
        val d = levelDifficultyScore.coerceIn(0, 100) / 100.0
        val fiveStarCutoff = (100.0 - d * 5.0).roundToInt()   // 100 -> 95
        val fourStarCutoff = (80.0 - d * 7.0).roundToInt()    // 80 -> 73
        val threeStarCutoff = (62.0 - d * 7.0).roundToInt()   // 62 -> 55
        val twoStarCutoff = (36.0 - d * 6.0).roundToInt()     // 36 -> 30

        val rawStars = when {
            performanceScore >= fiveStarCutoff -> 5
            performanceScore >= fourStarCutoff -> 4
            performanceScore >= threeStarCutoff -> 3
            performanceScore >= twoStarCutoff -> 2
            else -> 1
        }

        // Clean explicit caps matching the free quota (1 free hint, 1 free shrink):
        // - 0 hint, 0 shrink -> up to 5★
        // - 1 free hint OR 1 free shrink -> max 4★
        // - 1 free hint + 1 free shrink -> max 3★
        // - 1st paid use -> max 2★ (softens sunk-cost cliff)
        // - 2nd+ paid use -> hard 1★ (handled above)
        val cap = when {
            totalPaidUses == 1 -> 2
            safeHints == 1 && safeShrinks == 1 -> 3
            safeHints == 1 || safeShrinks == 1 -> 4
            else -> 5
        }
        return rawStars.coerceAtMost(cap)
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
