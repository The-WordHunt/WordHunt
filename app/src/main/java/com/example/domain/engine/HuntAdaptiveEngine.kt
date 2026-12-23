package com.example.domain.engine

import com.example.domain.model.PassageSource
import com.example.domain.model.PassageTheme
import kotlin.math.roundToInt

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
    val netCoins: Int
)

object HuntAdaptiveEngine {
    const val MIN_HIDDEN_TIER = 0
    const val MAX_HIDDEN_TIER = 11
    const val DEFAULT_HIDDEN_TIER = 4
    const val MAX_ENGINE_LEVEL = 10

    const val MIN_BASE_COINS = 40
    const val MAX_BASE_COINS = 280
    const val FREE_MISS_TAP_SLIPS = 3
    const val MAX_PENALTY_PER_MISTAKE = 15

    const val MAX_SAVED_HUNTS = 5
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
     * Performance-based Hunt Coins with 3 free miss-tap slips.
     * Starting on mistake #4, deducts D per wrong tap where D < gross (for gross >= 2)
     * and floors net coins at 0. Custom pasted text always awards 0 coins.
     */
    fun calculateHuntReward(
        source: PassageSource,
        hiddenTier: Int,
        mood: HuntMood,
        accuracyPct: Int,
        assistsUsed: Int,
        mistakes: Int
    ): HuntRewardBreakdown {
        if (source == PassageSource.CUSTOM) {
            return HuntRewardBreakdown(
                baseCoins = 0,
                moodMultiplier = mood.coinMultiplier,
                accuracyMultiplier = 0.0,
                assistMultiplier = 0.0,
                grossCoins = 0,
                freeSlipsUsed = mistakes.coerceIn(0, FREE_MISS_TAP_SLIPS),
                penalizedMistakes = 0,
                penaltyPerMistake = 0,
                totalPenaltyCoins = 0,
                netCoins = 0
            )
        }

        val baseCoins = baseCoinsForTier(hiddenTier)
        val moodMult = mood.coinMultiplier
        val accMult = accuracyMultiplierFor(accuracyPct)
        val assistMult = assistMultiplierFor(assistsUsed)
        val grossCoins = (baseCoins * moodMult * accMult * assistMult).roundToInt().coerceAtLeast(1)

        val safeMistakes = mistakes.coerceAtLeast(0)
        val freeSlipsUsed = safeMistakes.coerceAtMost(FREE_MISS_TAP_SLIPS)
        val penalizedMistakes = (safeMistakes - FREE_MISS_TAP_SLIPS).coerceAtLeast(0)
        val penaltyPerMistake = if (grossCoins <= 1) {
            0
        } else {
            (grossCoins / 10)
                .coerceIn(1, MAX_PENALTY_PER_MISTAKE)
                .coerceAtMost(grossCoins - 1)
        }
        val totalPenalty = penalizedMistakes * penaltyPerMistake
        val netCoins = (grossCoins - totalPenalty).coerceAtLeast(0)

        return HuntRewardBreakdown(
            baseCoins = baseCoins,
            moodMultiplier = moodMult,
            accuracyMultiplier = accMult,
            assistMultiplier = assistMult,
            grossCoins = grossCoins,
            freeSlipsUsed = freeSlipsUsed,
            penalizedMistakes = penalizedMistakes,
            penaltyPerMistake = penaltyPerMistake,
            totalPenaltyCoins = totalPenalty,
            netCoins = netCoins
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
