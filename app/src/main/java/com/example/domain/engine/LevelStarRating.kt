package com.example.domain.engine

import com.example.domain.model.LevelSpec

/**
 * Ordered 5★+ mastery sub-tiers for Campaign Levels (Option A anti-farm progression).
 *
 * - 1★..4★ map to [NONE] (0c, 0💎).
 * - Reaching a strictly higher sub-tier awards that new tier's full reward and
 *   permanently locks all lower sub-tiers on that level.
 */
enum class LevelMasteryTier(
    val level: Int,
    val label: String,
    val rewardCoins: Int,
    val rewardDiamonds: Int
) {
    NONE(level = 0, label = "", rewardCoins = 0, rewardDiamonds = 0),
    BASE(level = 1, label = "5★ Base", rewardCoins = 20, rewardDiamonds = 0),
    SHARP(level = 2, label = "5★ Sharp", rewardCoins = 30, rewardDiamonds = 1),
    CLEAN(level = 3, label = "5★ Clean", rewardCoins = 40, rewardDiamonds = 2),
    PERFECT(level = 4, label = "5★ Perfect", rewardCoins = 50, rewardDiamonds = 3);

    companion object {
        fun fromStored(value: Int?): LevelMasteryTier {
            val safe = value ?: return NONE
            return entries.firstOrNull { it.level == safe } ?: NONE
        }

        fun max(a: LevelMasteryTier, b: LevelMasteryTier): LevelMasteryTier {
            return if (a.ordinal >= b.ordinal) a else b
        }
    }
}

data class LevelStarOutcome(
    val stars: Int,
    val masteryTier: LevelMasteryTier,
    val masteryCoins: Int,
    val masteryDiamonds: Int,
    val cappedByRevealer: Boolean,
    val accuracyPenalty: Int,
    val assistPenalty: Int
)

data class LevelMasteryPayout(
    val coinsAwarded: Int,
    val diamondsAwarded: Int,
    val isNewSubTier: Boolean,
    val newHighestTier: LevelMasteryTier
)

data class LevelPersonalBest(
    val stars: Int = 0,
    val masteryTier: LevelMasteryTier = LevelMasteryTier.NONE,
    val accuracyPct: Int = 0,
    val assistsUsed: Int = Int.MAX_VALUE
)

/**
 * Pure-math Campaign Levels rating, 5★+ sub-tier mastery & Option A Personal Best engine.
 *
 * No timer penalty:
 * - 1★: <60% acc OR 4+ assists (0c, 0💎)
 * - 2★: >=60% acc & <=3 assists, OR Revealer used caps at 2★ (0c, 0💎)
 * - 3★: >=70% acc & <=2 assists (0c, 0💎)
 * - 4★: >=80% acc & <=1 assist (0c, 0💎)
 * - 5★ Base: (>=85% acc & 0 assists) OR (>=90% acc & <=1 assist) -> 20c, 0💎
 * - 5★ Sharp: >=90% acc & 0 assists -> 30c, +1💎
 * - 5★ Clean: >=95% acc & 0 assists -> 40c, +2💎
 * - 5★ Perfect: (100% acc & 0 assists) OR (>=95% acc & 0 assists on >=10,000w) -> 50c, +3💎
 *
 * Batch unlock gate: 400★ out of 500★ per 100-level batch (non-buyable).
 * Highlighter window curve: Batch 1 (100w) -> Batch 100 (1,000w).
 */
object LevelStarRating {
    const val MAX_STARS = 5
    const val MIN_STARS = 1
    const val REVEALER_STAR_CAP = 2

    const val BATCH_SIZE = LevelSpec.BATCH_SIZE
    const val BATCH_MAX_STARS = BATCH_SIZE * MAX_STARS
    const val BATCH_UNLOCK_STARS_THRESHOLD = 400

    const val HIGHLIGHTER_MIN_WORDS = 100
    const val HIGHLIGHTER_MAX_WORDS = 1_000
    const val HIGH_WORDCOUNT_MASTER_THRESHOLD = 10_000

    fun batchNumberForLevel(levelNumber: Int): Int {
        val safeLevel = levelNumber.coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
        return ((safeLevel - 1) / BATCH_SIZE) + 1
    }

    /**
     * Option A gentle square-root Coin multiplier across Campaign batches and passage length:
     * `1.0 + 0.02 * (batch - 1) + 0.65 * sqrt((words - 1000) / 19000)`
     * Scales smoothly from 1.0x (Batch 1, 1,000w) to ~3.63x (Batch 100, 20,000w).
     */
    fun coinMultiplier(batchNumber: Int, fullWordCount: Int): Double {
        val safeBatch = batchNumber.coerceIn(1, LevelSpec.MAX_CAMPAIGN_BATCHES)
        val safeWords = fullWordCount.coerceIn(LevelSpec.MIN_PASSAGE_WORDS, LevelSpec.MAX_PASSAGE_WORDS)
        val span = (LevelSpec.MAX_PASSAGE_WORDS - LevelSpec.MIN_PASSAGE_WORDS).toDouble()
        val wordProgress = ((safeWords - LevelSpec.MIN_PASSAGE_WORDS).toDouble() / span).coerceIn(0.0, 1.0)
        return 1.0 + 0.02 * (safeBatch - 1) + 0.65 * kotlin.math.sqrt(wordProgress)
    }

    /**
     * Option A scaled Coin reward for a 5★+ sub-tier, rounded to the nearest 5 Coins.
     */
    fun scaledCoinsForTier(
        tier: LevelMasteryTier,
        batchNumber: Int = 1,
        fullWordCount: Int = LevelSpec.MIN_PASSAGE_WORDS
    ): Int {
        if (tier == LevelMasteryTier.NONE || tier.rewardCoins <= 0) return 0
        val raw = tier.rewardCoins * coinMultiplier(batchNumber, fullWordCount)
        return (kotlin.math.round(raw / 5.0).toInt() * 5).coerceAtLeast(5)
    }

    /**
     * Option B stepped prestige Diamond reward brackets (Base = 0💎):
     * - B1–B25:  Sharp 1 · Clean 2 · Perfect 3
     * - B26–B50: Sharp 2 · Clean 3 · Perfect 4
     * - B51–B75: Sharp 2 · Clean 4 · Perfect 5
     * - B76–B100: Sharp 3 · Clean 5 · Perfect 7
     */
    fun scaledDiamondsForTier(
        tier: LevelMasteryTier,
        batchNumber: Int = 1
    ): Int {
        val safeBatch = batchNumber.coerceIn(1, LevelSpec.MAX_CAMPAIGN_BATCHES)
        return when (tier) {
            LevelMasteryTier.NONE, LevelMasteryTier.BASE -> 0
            LevelMasteryTier.SHARP -> when {
                safeBatch <= 25 -> 1
                safeBatch <= 50 -> 2
                safeBatch <= 75 -> 2
                else -> 3
            }
            LevelMasteryTier.CLEAN -> when {
                safeBatch <= 25 -> 2
                safeBatch <= 50 -> 3
                safeBatch <= 75 -> 4
                else -> 5
            }
            LevelMasteryTier.PERFECT -> when {
                safeBatch <= 25 -> 3
                safeBatch <= 50 -> 4
                safeBatch <= 75 -> 5
                else -> 7
            }
        }
    }

    fun calculate(
        accuracyPct: Int,
        nonRevealerAssistsUsed: Int,
        revealerUsed: Boolean,
        fullWordCount: Int,
        revealerCount: Int = if (revealerUsed) 1 else 0,
        batchNumber: Int = 1
    ): LevelStarOutcome {
        val safeAcc = accuracyPct.coerceIn(0, 100)
        val safeNonRevealer = nonRevealerAssistsUsed.coerceAtLeast(0)
        val safeRevealers = revealerCount.coerceAtLeast(if (revealerUsed) 1 else 0)
        val anyRevealer = revealerUsed || safeRevealers > 0
        val totalAssists = safeNonRevealer + safeRevealers

        val uncappedTier = computeUncappedTier(
            accuracyPct = safeAcc,
            assistsUsed = safeNonRevealer,
            fullWordCount = fullWordCount
        )
        val uncappedStars = computeUncappedStars(
            accuracyPct = safeAcc,
            assistsUsed = safeNonRevealer,
            tier = uncappedTier
        )

        val (stars, masteryTier) = if (anyRevealer) {
            val cappedByTotal = when {
                safeAcc < 60 || totalAssists >= 4 -> 1
                else -> uncappedStars.coerceAtMost(REVEALER_STAR_CAP)
            }
            cappedByTotal to LevelMasteryTier.NONE
        } else {
            uncappedStars to uncappedTier
        }

        val accuracyPenalty = when {
            safeAcc >= 85 -> 0
            safeAcc >= 70 -> 1
            else -> 2
        }
        val assistPenalty = when {
            totalAssists <= 1 -> 0
            totalAssists == 2 -> 1
            else -> 2
        }

        return LevelStarOutcome(
            stars = stars.coerceIn(MIN_STARS, MAX_STARS),
            masteryTier = masteryTier,
            masteryCoins = scaledCoinsForTier(masteryTier, batchNumber, fullWordCount),
            masteryDiamonds = scaledDiamondsForTier(masteryTier, batchNumber),
            cappedByRevealer = anyRevealer && uncappedStars > REVEALER_STAR_CAP && stars <= REVEALER_STAR_CAP,
            accuracyPenalty = accuracyPenalty,
            assistPenalty = assistPenalty
        )
    }

    private fun computeUncappedTier(
        accuracyPct: Int,
        assistsUsed: Int,
        fullWordCount: Int
    ): LevelMasteryTier {
        return when {
            assistsUsed == 0 && (
                accuracyPct >= 100 ||
                    (accuracyPct >= 95 && fullWordCount >= HIGH_WORDCOUNT_MASTER_THRESHOLD)
                ) -> LevelMasteryTier.PERFECT
            assistsUsed == 0 && accuracyPct >= 95 -> LevelMasteryTier.CLEAN
            assistsUsed == 0 && accuracyPct >= 90 -> LevelMasteryTier.SHARP
            (assistsUsed == 0 && accuracyPct >= 85) ||
                (assistsUsed <= 1 && accuracyPct >= 90) -> LevelMasteryTier.BASE
            else -> LevelMasteryTier.NONE
        }
    }

    private fun computeUncappedStars(
        accuracyPct: Int,
        assistsUsed: Int,
        tier: LevelMasteryTier
    ): Int {
        if (tier != LevelMasteryTier.NONE) return MAX_STARS
        return when {
            accuracyPct >= 80 && assistsUsed <= 1 -> 4
            accuracyPct >= 70 && assistsUsed <= 2 -> 3
            accuracyPct >= 60 && assistsUsed <= 3 -> 2
            else -> 1
        }
    }

    /**
     * Option A sub-tier payout helper with Option A Coin scaling & Option B Diamond brackets:
     * Awards the full scaled reward of [newTier] only when it strictly surpasses [savedBestTier].
     * Jumping straight to [LevelMasteryTier.PERFECT] pays its full scaled reward and locks lower tiers.
     */
    fun evaluateMasteryPayout(
        newTier: LevelMasteryTier,
        savedBestTier: LevelMasteryTier,
        batchNumber: Int = 1,
        fullWordCount: Int = LevelSpec.MIN_PASSAGE_WORDS
    ): LevelMasteryPayout {
        if (newTier.ordinal > savedBestTier.ordinal) {
            return LevelMasteryPayout(
                coinsAwarded = scaledCoinsForTier(newTier, batchNumber, fullWordCount),
                diamondsAwarded = scaledDiamondsForTier(newTier, batchNumber),
                isNewSubTier = true,
                newHighestTier = newTier
            )
        }
        return LevelMasteryPayout(
            coinsAwarded = 0,
            diamondsAwarded = 0,
            isNewSubTier = false,
            newHighestTier = savedBestTier
        )
    }

    /**
     * Personal Best comparison order (no timer):
     * Stars -> 5★+ sub-tier -> Accuracy % -> fewer Assists.
     */
    fun isNewPersonalBest(
        candidate: LevelPersonalBest,
        saved: LevelPersonalBest
    ): Boolean {
        if (saved.stars <= 0) return candidate.stars > 0
        if (candidate.stars != saved.stars) return candidate.stars > saved.stars
        if (candidate.masteryTier.ordinal != saved.masteryTier.ordinal) {
            return candidate.masteryTier.ordinal > saved.masteryTier.ordinal
        }
        if (candidate.accuracyPct != saved.accuracyPct) {
            return candidate.accuracyPct > saved.accuracyPct
        }
        return candidate.assistsUsed < saved.assistsUsed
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

    /**
     * Backward-compatible effective 5★+ sub-tier lookup for a level:
     * - Explicit stored tier takes priority.
     * - Legacy [masteryDiamondLevels] map to [LevelMasteryTier.CLEAN] (>=95% & 0 assists).
     * - Legacy 5★ clears map to [LevelMasteryTier.BASE].
     */
    fun effectiveMasteryTierForLevel(
        levelNumber: Int,
        storedTiers: Map<Int, LevelMasteryTier>,
        storedStars: Map<Int, Int>,
        completedLevels: Set<Int>,
        pureReadLevels: Set<Int>,
        legacyMasteryDiamondLevels: Set<Int>
    ): LevelMasteryTier {
        val explicit = storedTiers[levelNumber]
        if (explicit != null) return explicit
        if (levelNumber in legacyMasteryDiamondLevels) return LevelMasteryTier.CLEAN
        val stars = effectiveStarsForLevel(levelNumber, storedStars, completedLevels, pureReadLevels)
        return if (stars >= MAX_STARS) LevelMasteryTier.BASE else LevelMasteryTier.NONE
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
     * Legacy helper kept for compatibility with existing callers/tests.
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
