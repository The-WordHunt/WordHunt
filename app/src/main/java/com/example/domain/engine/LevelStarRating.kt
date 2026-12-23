package com.example.domain.engine

import com.example.domain.model.LevelSpec

data class LevelStarOutcome(
    val stars: Int,
    val masteryDiamonds: Int,
    val cappedByRevealer: Boolean,
    val accuracyPenalty: Int,
    val assistPenalty: Int
)

/**
 * Pure-math 5-star campaign rating & batch gate for Step 2C:
 * - Starts at 5★, floor 1★, no timer penalty.
 * - Accuracy: >=85% (0), 70-84% (-1), <70% (-2).
 * - Non-revealer assists (Highlighter / Clue Helper): 0-1 (0), 2 (-1), 3+ (-2).
 * - Revealer (Exact Reveal) used: max 1/level, caps rating at 2★.
 * - First-time-only mastery bonus:
 *   0 assists & >=95% (<10,000w) -> 5★ +1💎
 *   0 assists & (100% OR >=95% on >=10,000w) -> 5★ +2💎
 * - Non-buyable batch unlock gate: 400★ out of 500★ per 100-level batch.
 * - Highlighter window curve: Batch 1 (100w) -> Batch 100 (1,000w).
 */
object LevelStarRating {
    const val MAX_STARS = 5
    const val MIN_STARS = 1
    const val REVEALER_STAR_CAP = 2
    const val MAX_REVEALERS_PER_LEVEL = 1

    const val BATCH_SIZE = LevelSpec.BATCH_SIZE
    const val BATCH_MAX_STARS = BATCH_SIZE * MAX_STARS
    const val BATCH_UNLOCK_STARS_THRESHOLD = 400

    const val HIGHLIGHTER_MIN_WORDS = 100
    const val HIGHLIGHTER_MAX_WORDS = 1_000
    const val HIGH_WORDCOUNT_MASTER_THRESHOLD = 10_000

    fun calculate(
        accuracyPct: Int,
        nonRevealerAssistsUsed: Int,
        revealerUsed: Boolean,
        fullWordCount: Int
    ): LevelStarOutcome {
        val safeAcc = accuracyPct.coerceIn(0, 100)
        val safeAssists = nonRevealerAssistsUsed.coerceAtLeast(0)

        val accuracyPenalty = when {
            safeAcc >= 85 -> 0
            safeAcc >= 70 -> 1
            else -> 2
        }
        val assistPenalty = when {
            safeAssists <= 1 -> 0
            safeAssists == 2 -> 1
            else -> 2
        }

        val uncappedStars = (MAX_STARS - accuracyPenalty - assistPenalty)
            .coerceIn(MIN_STARS, MAX_STARS)
        val stars = if (revealerUsed) {
            uncappedStars.coerceAtMost(REVEALER_STAR_CAP)
        } else {
            uncappedStars
        }

        val masteryDiamonds = if (!revealerUsed && safeAssists == 0) {
            when {
                safeAcc >= 100 -> 2
                safeAcc >= 95 && fullWordCount >= HIGH_WORDCOUNT_MASTER_THRESHOLD -> 2
                safeAcc >= 95 -> 1
                else -> 0
            }
        } else {
            0
        }

        return LevelStarOutcome(
            stars = stars,
            masteryDiamonds = masteryDiamonds,
            cappedByRevealer = revealerUsed && uncappedStars > REVEALER_STAR_CAP,
            accuracyPenalty = accuracyPenalty,
            assistPenalty = assistPenalty
        )
    }

    /**
     * Smooth Highlighter window curve across campaign batches:
     * Batch 1 -> 100 words, Batch 100 -> 1,000 words.
     */
    fun highlighterWindowWordsForBatch(batchNumber: Int): Int {
        val safeBatch = batchNumber.coerceIn(1, LevelSpec.MAX_CAMPAIGN_BATCHES)
        return (HIGHLIGHTER_MIN_WORDS +
            (((safeBatch - 1) * (HIGHLIGHTER_MAX_WORDS - HIGHLIGHTER_MIN_WORDS)) /
                (LevelSpec.MAX_CAMPAIGN_BATCHES - 1)))
            .coerceIn(HIGHLIGHTER_MIN_WORDS, HIGHLIGHTER_MAX_WORDS)
    }

    fun highlighterWindowWordsForLevel(levelNumber: Int): Int {
        val safeLevel = levelNumber.coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
        val batch = ((safeLevel - 1) / BATCH_SIZE) + 1
        return highlighterWindowWordsForBatch(batch)
    }

    /**
     * Returns best stars for a level. For returning users who cleared a level before
     * star ratings existed, credits 5★ for Pure Read and 4★ otherwise so legacy progress
     * and batch unlocks are preserved seamlessly.
     */
    fun effectiveStarsForLevel(
        levelNumber: Int,
        storedStars: Map<Int, Int>,
        completedLevels: Set<Int>,
        pureReadLevels: Set<Int>
    ): Int {
        val explicit = storedStars[levelNumber]
        if (explicit != null) return explicit.coerceIn(MIN_STARS, MAX_STARS)
        if (levelNumber in completedLevels) {
            return if (levelNumber in pureReadLevels) MAX_STARS else 4
        }
        return 0
    }

    fun starsInBatch(
        batchNumber: Int,
        storedStars: Map<Int, Int>,
        completedLevels: Set<Int>,
        pureReadLevels: Set<Int>
    ): Int {
        val safeBatch = batchNumber.coerceIn(1, LevelSpec.MAX_CAMPAIGN_BATCHES)
        val batchStart = ((safeBatch - 1) * BATCH_SIZE) + 1
        val batchEnd = (safeBatch * BATCH_SIZE).coerceAtMost(LevelSpec.MAX_CAMPAIGN_LEVEL)
        var total = 0
        for (level in batchStart..batchEnd) {
            total += effectiveStarsForLevel(level, storedStars, completedLevels, pureReadLevels)
        }
        return total
    }

    fun shouldUnlockNextBatch(
        batchNumber: Int,
        storedStars: Map<Int, Int>,
        completedLevels: Set<Int>,
        pureReadLevels: Set<Int>
    ): Boolean {
        return starsInBatch(batchNumber, storedStars, completedLevels, pureReadLevels) >=
            BATCH_UNLOCK_STARS_THRESHOLD
    }

    /**
     * Guarantees first-time-only over-performance diamonds per level (anti Level-1 farming).
     */
    fun claimableMasteryDiamonds(
        levelNumber: Int,
        earnedMasteryDiamonds: Int,
        alreadyRewardedLevels: Set<Int>
    ): Int {
        if (earnedMasteryDiamonds <= 0) return 0
        return if (levelNumber in alreadyRewardedLevels) 0 else earnedMasteryDiamonds
    }
}
