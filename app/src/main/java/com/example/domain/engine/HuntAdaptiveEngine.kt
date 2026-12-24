package com.example.domain.engine

import com.example.domain.model.PassageSource
import com.example.domain.model.PassageTheme

enum class HuntMood(
    val label: String,
    val shortDescription: String,
    val coinMultiplier: Double
) {
    RELAX("Relax", "Calmer words", 0.75),
    AUTO("Auto", "Matches your pace", 1.0),
    INTENSE("Intense", "Peak challenge", 1.20);

    companion object {
        fun fromStored(raw: String?): HuntMood = entries.firstOrNull {
            it.name.equals(raw, ignoreCase = true)
        } ?: AUTO
    }
}

enum class HuntMasteryBadge(val label: String) {
    BRONZE("Bronze"),
    SILVER("Silver"),
    GOLD("Gold")
}

data class HuntRewardBreakdown(
    val baseCoins: Int,
    val moodMultiplier: Double,
    val accuracyMultiplier: Double,
    val assistMultiplier: Double,
    val grossCoins: Int,
    val freeSlipsUsed: Int,
    val penalizedMistakes: Int,
    val penaltyPerMistake: Int,
    val totalPenaltyCoins: Int,
    val netCoins: Int,
    val level: Int = 0,
    val worstCoins: Int = 0,
    val bestCoins: Int = 0,
    val accuracyPts: Double = 0.0,
    val assistPts: Double = 0.0,
    val adPenaltyPts: Double = 0.0,
    val finalScore: Double = 0.0,
    val freeHintsUsed: Int = 0,
    val freeClueHelpersUsed: Int = 0,
    val freeRevealersUsed: Int = 0,
    val adAssistsUsed: Int = 0
)

object HuntAdaptiveEngine {
    const val MIN_HIDDEN_TIER = 0
    const val MAX_HIDDEN_TIER = 11
    const val DEFAULT_HIDDEN_TIER = 4
    const val MAX_ENGINE_LEVEL = 10

    const val MIN_BASE_COINS = 20
    const val MAX_BASE_COINS = 300
    const val FREE_MISS_TAP_SLIPS = 3
    const val MAX_PENALTY_PER_MISTAKE = 15

    const val MAX_SAVED_HUNTS = 10
    const val MAX_RECENT_IDS = 160
    const val MAX_STORED_TOPICS = 80

    fun clampTier(tier: Int): Int = tier.coerceIn(MIN_HIDDEN_TIER, MAX_HIDDEN_TIER)

    /**
     * Maps a hidden adaptive tier (0..11) and selected mood to the underlying
     * Hunt difficulty engine level (0..10). Tier 11 freezes difficulty at LV 10
     * while continuing to serve fresh seeded passages.
     */
    fun resolveEffectiveLevel(hiddenTier: Int, mood: HuntMood): Int {
        val safeTier = clampTier(hiddenTier)
        return when (mood) {
            HuntMood.RELAX -> safeTier.coerceIn(0, 3)
            HuntMood.AUTO -> safeTier.coerceIn(0, MAX_ENGINE_LEVEL)
            HuntMood.INTENSE -> safeTier.coerceIn(8, MAX_ENGINE_LEVEL)
        }
    }

    /**
     * Adjusts hidden tier ONLY after a completed run or an intentional Give Up.
     * Never invoke on OS process kill, phone calls, or Save & Exit.
     */
    fun adjustTier(
        currentTier: Int,
        accuracyPct: Int,
        assistsUsed: Int,
        gaveUp: Boolean = false
    ): Int {
        val safeTier = clampTier(currentTier)
        val delta = when {
            gaveUp || accuracyPct < 50 -> -1
            accuracyPct >= 95 && assistsUsed <= 0 -> 2
            accuracyPct >= 85 -> 1
            else -> 0
        }
        return clampTier(safeTier + delta)
    }

    fun masteryBadgeFor(hiddenTier: Int): HuntMasteryBadge {
        return when (clampTier(hiddenTier)) {
            in 0..3 -> HuntMasteryBadge.BRONZE
            in 4..7 -> HuntMasteryBadge.SILVER
            else -> HuntMasteryBadge.GOLD
        }
    }

    fun baseCoinsForTier(hiddenTier: Int): Int {
        val safeTier = clampTier(hiddenTier)
        return (MIN_BASE_COINS + ((MAX_BASE_COINS - MIN_BASE_COINS) * safeTier) / MAX_HIDDEN_TIER)
            .coerceIn(MIN_BASE_COINS, MAX_BASE_COINS)
    }

    fun accuracyMultiplierFor(accuracyPct: Int): Double {
        val safeAcc = accuracyPct.coerceIn(0, 100)
        return when {
            safeAcc >= 95 -> 1.25
            safeAcc >= 85 -> 1.10
            safeAcc >= 70 -> 0.90
            safeAcc >= 50 -> 0.75
            else -> 0.55
        }
    }

    fun assistMultiplierFor(assistsUsed: Int): Double {
        val safeAssists = assistsUsed.coerceAtLeast(0)
        return if (safeAssists == 0) {
            1.45
        } else {
            (1.25 - (0.12 * safeAssists)).coerceAtLeast(0.65)
        }
    }

    /**
     * New LV 0..10 Hunt reward entry point delegating to HuntDifficultyCatalog's locked
     * 50/50 weighted formula (no mood multiplier, no timer penalty, 0c for custom text).
     */
    fun calculateHuntReward(
        source: PassageSource,
        level: Int,
        accuracyPct: Int,
        freeHintsUsed: Int = 0,
        freeClueHelpersUsed: Int = 0,
        freeRevealersUsed: Int = 0,
        adAssistsUsed: Int = 0
    ): HuntRewardBreakdown {
        val calc = HuntDifficultyCatalog.calculateHuntReward(
            source = source,
            level = level,
            accuracyPct = accuracyPct,
            freeHintsUsed = freeHintsUsed,
            freeClueHelpersUsed = freeClueHelpersUsed,
            freeRevealersUsed = freeRevealersUsed,
            adAssistsUsed = adAssistsUsed
        )
        return HuntRewardBreakdown(
            baseCoins = calc.worstCoins,
            moodMultiplier = 1.0,
            accuracyMultiplier = if (calc.isCustomPlayground) 0.0 else calc.accuracyPts / 50.0,
            assistMultiplier = if (calc.isCustomPlayground) 0.0 else calc.assistPts / 50.0,
            grossCoins = calc.netCoins,
            freeSlipsUsed = 0,
            penalizedMistakes = 0,
            penaltyPerMistake = 0,
            totalPenaltyCoins = 0,
            netCoins = calc.netCoins,
            level = calc.level,
            worstCoins = calc.worstCoins,
            bestCoins = calc.bestCoins,
            accuracyPts = calc.accuracyPts,
            assistPts = calc.assistPts,
            adPenaltyPts = calc.adPenaltyPts,
            finalScore = calc.finalScore,
            freeHintsUsed = calc.freeHintsUsed,
            freeClueHelpersUsed = calc.freeClueHelpersUsed,
            freeRevealersUsed = calc.freeRevealersUsed,
            adAssistsUsed = calc.adAssistsUsed
        )
    }

    /**
     * Legacy compatibility overload decoupled from hidden tier mood multipliers & slip penalties.
     * Routes directly to HuntDifficultyCatalog's locked LV 0..10 50/50 formula.
     */
    fun calculateHuntReward(
        source: PassageSource,
        hiddenTier: Int,
        mood: HuntMood,
        accuracyPct: Int,
        assistsUsed: Int,
        mistakes: Int
    ): HuntRewardBreakdown {
        val lv = hiddenTier.coerceIn(HuntDifficultyCatalog.MIN_HUNT_LEVEL, HuntDifficultyCatalog.MAX_HUNT_LEVEL)
        val quota = HuntDifficultyCatalog.freeAssistQuotaFor(lv)
        val safeUsed = assistsUsed.coerceAtLeast(0)
        val freeHints = safeUsed.coerceAtMost(quota.hints)
        val remAfterHints = (safeUsed - freeHints).coerceAtLeast(0)
        val freeClues = remAfterHints.coerceAtMost(quota.clueHelpers)
        val remAfterClues = (remAfterHints - freeClues).coerceAtLeast(0)
        val freeRevealers = remAfterClues.coerceAtMost(quota.revealers)
        return calculateHuntReward(
            source = source,
            level = lv,
            accuracyPct = accuracyPct,
            freeHintsUsed = freeHints,
            freeClueHelpersUsed = freeClues,
            freeRevealersUsed = freeRevealers,
            adAssistsUsed = 0
        )
    }

    fun topicKeyFor(
        source: PassageSource,
        theme: PassageTheme,
        specificKey: String? = null
    ): String {
        val cleanedSpecific = specificKey
            ?.trim()
            ?.lowercase()
            ?.replace(Regex("[^a-z0-9_-]"), "_")
            ?.take(48)
        return when {
            !cleanedSpecific.isNullOrEmpty() -> cleanedSpecific
            source == PassageSource.NEWS -> "news_${theme.name.lowercase()}"
            source == PassageSource.CUSTOM -> "custom"
            else -> "hunt_${theme.name.lowercase()}"
        }
    }

    fun capRecentIds(
        existing: List<String>,
        newId: String,
        maxSize: Int = MAX_RECENT_IDS
    ): List<String> {
        val safeMax = maxSize.coerceAtLeast(1)
        val cleaned = newId.trim()
        if (cleaned.isEmpty()) return existing.takeLast(safeMax)
        return (existing.filter { it != cleaned } + cleaned).takeLast(safeMax)
    }

    fun <T> pruneSavedHunts(
        items: List<T>,
        savedAtMs: (T) -> Long,
        maxSaved: Int = MAX_SAVED_HUNTS
    ): List<T> {
        val safeMax = maxSaved.coerceAtLeast(1)
        return items.sortedByDescending(savedAtMs).take(safeMax)
    }
}
