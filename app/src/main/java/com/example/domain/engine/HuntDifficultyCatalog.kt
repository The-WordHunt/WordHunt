package com.example.domain.engine

import com.example.domain.model.CamouflageStrictness
import com.example.domain.model.DecoyPressure
import com.example.domain.model.FrequencyPreference
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageSource
import com.example.domain.model.PassageTheme
import com.example.domain.model.PreyDifficultyProfile
import com.example.domain.model.RarityPreference
import com.example.domain.model.TargetDisplayMode
import com.example.domain.model.WordClueKind
import kotlin.math.roundToInt

/**
 * Free assist counts granted per Hunt run at the player's selected LV (0..10).
 * Hint (1.0), Clue Helper (1.5), and Revealer (2.5) weights drive the 50% assist discipline score.
 */
data class HuntAssistQuota(
    val hints: Int,
    val clueHelpers: Int,
    val revealers: Int
) {
    val total: Int
        get() = hints + clueHelpers + revealers

    val maxWeightedCost: Double
        get() = hints * HuntDifficultyCatalog.HINT_WEIGHT +
            clueHelpers * HuntDifficultyCatalog.CLUE_HELPER_WEIGHT +
            revealers * HuntDifficultyCatalog.REVEALER_WEIGHT
}

/**
 * Complete breakdown of a Hunt completion payout under the locked 50/50 weighted formula:
 * - Accuracy: 0..50 pts (scaled from 50% -> 0 pts to 100% -> 50 pts)
 * - Assist discipline: 0..50 pts (1.0 - weightedUsed / weightedMax)
 * - Ad penalty: -30 pts per extra Ad assist (score floored at 0)
 * - Custom pasted paragraph: always 0 Coins (playground only)
 */
data class HuntRewardCalculation(
    val level: Int,
    val isCustomPlayground: Boolean,
    val worstCoins: Int,
    val bestCoins: Int,
    val accuracyPts: Double,
    val assistPts: Double,
    val adPenaltyPts: Double,
    val finalScore: Double,
    val freeHintsUsed: Int,
    val freeClueHelpersUsed: Int,
    val freeRevealersUsed: Int,
    val adAssistsUsed: Int,
    val netCoins: Int
)

enum class HuntDifficultyTrack {
    CUSTOM_PARAGRAPH,
    LOREM_OR_GIBBERISH,
    MEANINGFUL_FULL
}

/**
 * Per-point increasing difficulty curves for Hunt mode across Levels 0..10:
 * - Level 0: Baseline across every mode (4 Direct prey words, relaxed selection, 350w generated text).
 * - Level 1..10: Accelerating curve reaching 15 max prey words and 5,000 max passage words at Lv 10:
 *   - CUSTOM_PARAGRAPH: Never truncates the user's pasted text; 100% of difficulty comes from prey words.
 *   - LOREM_OR_GIBBERISH: Only DIRECT, BLANKS, and CONTEXT clues + paragraph length + P&C decoy twins.
 *   - MEANINGFUL_FULL (Meaningful Words & Topics): Full control over length, prey count, 8 clues, rarity & decoys.
 */
object HuntDifficultyCatalog {

    const val MIN_HUNT_LEVEL = 0
    const val MAX_HUNT_LEVEL = 10
    const val BASE_GENERATED_WORDS = 350
    const val MAX_GENERATED_WORDS = 5_000
    const val CUSTOM_PARAGRAPH_WORD_LIMIT = 20_000

    const val MIN_CUSTOM_BASE_WORDS = 80
    const val MIN_CUSTOM_STEP_WORDS = 72
    const val MIN_WORST_COINS = 20
    const val WORST_COINS_STEP = 8
    const val MIN_BEST_COINS = 60
    const val BEST_COINS_STEP = 24

    const val HINT_WEIGHT = 1.0
    const val CLUE_HELPER_WEIGHT = 1.5
    const val REVEALER_WEIGHT = 2.5
    const val AD_ASSIST_PENALTY_PTS = 30.0

    private val generatedWordCurve = intArrayOf(
        350,   // Lv 0 (Baseline)
        480,   // Lv 1
        650,   // Lv 2
        850,   // Lv 3
        1_150, // Lv 4
        1_550, // Lv 5
        2_050, // Lv 6
        2_650, // Lv 7
        3_350, // Lv 8
        4_150, // Lv 9
        5_000  // Lv 10 (Max)
    )

    private val standardTargetCurve = intArrayOf(
        4,  // Lv 0 (Baseline)
        4,  // Lv 1
        5,  // Lv 2
        6,  // Lv 3
        7,  // Lv 4
        8,  // Lv 5
        10, // Lv 6
        11, // Lv 7
        12, // Lv 8
        14, // Lv 9
        15  // Lv 10 (Max)
    )

    // Steeper prey-word count climb for Your Own Paragraph since length stays fixed to user's text
    private val customTargetCurve = intArrayOf(
        4,  // Lv 0 (Baseline)
        5,  // Lv 1
        6,  // Lv 2
        7,  // Lv 3
        8,  // Lv 4
        9,  // Lv 5
        10, // Lv 6
        11, // Lv 7
        13, // Lv 8
        14, // Lv 9
        15  // Lv 10 (Max)
    )

    // Locked free-assist quotas (Hints · Clue Helpers · Revealers) for LV 0..10
    private val freeAssistQuotaTable = arrayOf(
        HuntAssistQuota(hints = 1, clueHelpers = 0, revealers = 0), // Lv 0 (all Direct words; Clue Helper unlocks LV 1+)
        HuntAssistQuota(hints = 1, clueHelpers = 1, revealers = 0), // Lv 1
        HuntAssistQuota(hints = 2, clueHelpers = 1, revealers = 0), // Lv 2
        HuntAssistQuota(hints = 2, clueHelpers = 1, revealers = 0), // Lv 3
        HuntAssistQuota(hints = 2, clueHelpers = 2, revealers = 0), // Lv 4
        HuntAssistQuota(hints = 3, clueHelpers = 2, revealers = 1), // Lv 5
        HuntAssistQuota(hints = 3, clueHelpers = 2, revealers = 1), // Lv 6
        HuntAssistQuota(hints = 3, clueHelpers = 3, revealers = 1), // Lv 7
        HuntAssistQuota(hints = 4, clueHelpers = 3, revealers = 1), // Lv 8
        HuntAssistQuota(hints = 4, clueHelpers = 3, revealers = 2), // Lv 9
        HuntAssistQuota(hints = 5, clueHelpers = 4, revealers = 2)  // Lv 10
    )

    fun clampLevel(level: Int): Int = level.coerceIn(MIN_HUNT_LEVEL, MAX_HUNT_LEVEL)

    fun wordsFor(level: Int): Int = generatedWordCurve[clampLevel(level)]

    fun targetCountFor(level: Int): Int = standardTargetCurve[clampLevel(level)]

    fun freeAssistQuotaFor(level: Int): HuntAssistQuota = freeAssistQuotaTable[clampLevel(level)]

    fun coinRangeFor(level: Int): Pair<Int, Int> {
        val lv = clampLevel(level)
        val worst = MIN_WORST_COINS + (WORST_COINS_STEP * lv)
        val best = MIN_BEST_COINS + (BEST_COINS_STEP * lv)
        return worst to best
    }

    /**
     * Minimum word count required for Your Own Paragraph mode:
     * LV 0 = 80w -> LV 10 = 800w (`80 + 72 * LV`).
     */
    fun minCustomWordsFor(level: Int): Int =
        MIN_CUSTOM_BASE_WORDS + (MIN_CUSTOM_STEP_WORDS * clampLevel(level))

    /**
     * Completion-only Hunt reward formula (no timer penalty, no mood multiplier):
     * - accuracyPts = clamp((accuracyPct - 50) / 50 * 50, 0, 50)
     * - assistPts = 50 * (1 - clamp(usedWeighted / maxWeighted, 0, 1))
     * - score = clamp(accuracyPts + assistPts - adAssists * 30, 0, 100)
     * - coins = round(worstCoins + (bestCoins - worstCoins) * (score / 100))
     * Custom pasted text is a 0c playground only.
     */
    fun calculateHuntReward(
        source: PassageSource,
        level: Int,
        accuracyPct: Int,
        freeHintsUsed: Int = 0,
        freeClueHelpersUsed: Int = 0,
        freeRevealersUsed: Int = 0,
        adAssistsUsed: Int = 0
    ): HuntRewardCalculation {
        val lv = clampLevel(level)
        val quota = freeAssistQuotaFor(lv)
        val safeH = freeHintsUsed.coerceIn(0, quota.hints)
        val safeC = freeClueHelpersUsed.coerceIn(0, quota.clueHelpers)
        val safeR = freeRevealersUsed.coerceIn(0, quota.revealers)
        val safeAd = adAssistsUsed.coerceAtLeast(0)

        if (source == PassageSource.CUSTOM) {
            return HuntRewardCalculation(
                level = lv,
                isCustomPlayground = true,
                worstCoins = 0,
                bestCoins = 0,
                accuracyPts = 0.0,
                assistPts = 0.0,
                adPenaltyPts = 0.0,
                finalScore = 0.0,
                freeHintsUsed = safeH,
                freeClueHelpersUsed = safeC,
                freeRevealersUsed = safeR,
                adAssistsUsed = safeAd,
                netCoins = 0
            )
        }

        val (worstCoins, bestCoins) = coinRangeFor(lv)
        val safeAcc = accuracyPct.coerceIn(0, 100)
        val accuracyPts = (((safeAcc - 50.0) / 50.0) * 50.0).coerceIn(0.0, 50.0)
        val usedWeighted = (safeH * HINT_WEIGHT) +
            (safeC * CLUE_HELPER_WEIGHT) +
            (safeR * REVEALER_WEIGHT)
        val maxWeighted = quota.maxWeightedCost
        val assistRatio = if (maxWeighted <= 0.0) 0.0 else (usedWeighted / maxWeighted).coerceIn(0.0, 1.0)
        val assistPts = 50.0 * (1.0 - assistRatio)
        val adPenaltyPts = safeAd * AD_ASSIST_PENALTY_PTS
        val finalScore = (accuracyPts + assistPts - adPenaltyPts).coerceIn(0.0, 100.0)
        val netCoins = (worstCoins + (bestCoins - worstCoins) * (finalScore / 100.0))
            .roundToInt()
            .coerceIn(worstCoins, bestCoins)

        return HuntRewardCalculation(
            level = lv,
            isCustomPlayground = false,
            worstCoins = worstCoins,
            bestCoins = bestCoins,
            accuracyPts = accuracyPts,
            assistPts = assistPts,
            adPenaltyPts = adPenaltyPts,
            finalScore = finalScore,
            freeHintsUsed = safeH,
            freeClueHelpersUsed = safeC,
            freeRevealersUsed = safeR,
            adAssistsUsed = safeAd,
            netCoins = netCoins
        )
    }

    fun trackFor(theme: PassageTheme, isCustomParagraph: Boolean): HuntDifficultyTrack = when {
        isCustomParagraph -> HuntDifficultyTrack.CUSTOM_PARAGRAPH
        theme == PassageTheme.LOREM_IPSUM || theme == PassageTheme.GIBBERISH -> HuntDifficultyTrack.LOREM_OR_GIBBERISH
        else -> HuntDifficultyTrack.MEANINGFUL_FULL
    }

    fun labelFor(level: Int): String = when (clampLevel(level)) {
        0 -> "Baseline"
        1 -> "Very Easy"
        2 -> "Easy"
        3 -> "Casual"
        4 -> "Light"
        5 -> "Medium"
        6 -> "Standard"
        7 -> "Hard"
        8 -> "Tricky"
        9 -> "Very Hard"
        else -> "Extremely Hard"
    }

    fun specFor(
        customLevel: Int,
        displayMode: TargetDisplayMode = TargetDisplayMode.MIXED,
        theme: PassageTheme = PassageTheme.MIXED,
        isCustomParagraph: Boolean = false
    ): LevelSpec {
        val lvl = customLevel.coerceIn(MIN_HUNT_LEVEL, MAX_HUNT_LEVEL)
        val track = trackFor(theme, isCustomParagraph)

        val targetCount = if (track == HuntDifficultyTrack.CUSTOM_PARAGRAPH) {
            customTargetCurve[lvl]
        } else {
            standardTargetCurve[lvl]
        }

        val maxPassageWords = if (track == HuntDifficultyTrack.CUSTOM_PARAGRAPH) {
            CUSTOM_PARAGRAPH_WORD_LIMIT
        } else {
            generatedWordCurve[lvl]
        }

        val minLen = when (track) {
            HuntDifficultyTrack.LOREM_OR_GIBBERISH -> when {
                lvl <= 2 -> 4
                lvl <= 6 -> 5
                else -> 6
            }
            HuntDifficultyTrack.CUSTOM_PARAGRAPH -> when {
                lvl <= 1 -> 4
                lvl <= 5 -> 5
                lvl <= 8 -> 6
                else -> 7
            }
            HuntDifficultyTrack.MEANINGFUL_FULL -> when {
                lvl <= 2 -> 4
                lvl <= 6 -> 5
                else -> 6
            }
        }

        val blankRevealRatio = when (lvl) {
            0 -> 0.50f
            1 -> 0.48f
            2 -> 0.44f
            3 -> 0.39f
            4 -> 0.34f
            5 -> 0.29f
            6 -> 0.25f
            7 -> 0.21f
            8 -> 0.17f
            9 -> 0.14f
            else -> 0.12f
        }

        val contextRadius = when {
            lvl <= 2 -> 3
            lvl <= 6 -> 2
            else -> 1
        }
        val showContextLength = lvl <= 6

        val allowedKinds = resolveAllowedKinds(lvl, track, displayMode)

        val frequencyPref = when (track) {
            HuntDifficultyTrack.CUSTOM_PARAGRAPH -> when {
                lvl <= 1 -> FrequencyPreference.REPEAT_FRIENDLY
                lvl <= 4 -> FrequencyPreference.LOW_REPEAT
                else -> FrequencyPreference.STRICT_UNIQUE_ONE
            }
            HuntDifficultyTrack.LOREM_OR_GIBBERISH -> when {
                lvl <= 1 -> FrequencyPreference.REPEAT_FRIENDLY
                lvl <= 5 -> FrequencyPreference.LOW_REPEAT
                else -> FrequencyPreference.STRICT_UNIQUE_ONE
            }
            HuntDifficultyTrack.MEANINGFUL_FULL -> when {
                lvl <= 2 -> FrequencyPreference.REPEAT_FRIENDLY
                lvl <= 6 -> FrequencyPreference.LOW_REPEAT
                else -> FrequencyPreference.STRICT_UNIQUE_ONE
            }
        }

        val rarityPref = when (track) {
            HuntDifficultyTrack.CUSTOM_PARAGRAPH -> when {
                lvl <= 1 -> RarityPreference.COMMON
                lvl <= 4 -> RarityPreference.BALANCED
                else -> RarityPreference.RARE_LITERARY
            }
            HuntDifficultyTrack.LOREM_OR_GIBBERISH -> RarityPreference.BALANCED
            HuntDifficultyTrack.MEANINGFUL_FULL -> when {
                lvl <= 3 -> RarityPreference.COMMON
                lvl <= 6 -> RarityPreference.BALANCED
                else -> RarityPreference.RARE_LITERARY
            }
        }

        val camouflageStrictness = when (track) {
            HuntDifficultyTrack.CUSTOM_PARAGRAPH -> when {
                lvl <= 1 -> CamouflageStrictness.RELAXED
                lvl <= 4 -> CamouflageStrictness.STANDARD
                else -> CamouflageStrictness.STRICT_MID_SENTENCE
            }
            HuntDifficultyTrack.LOREM_OR_GIBBERISH -> when {
                lvl <= 2 -> CamouflageStrictness.RELAXED
                lvl <= 5 -> CamouflageStrictness.STANDARD
                else -> CamouflageStrictness.STRICT_MID_SENTENCE
            }
            HuntDifficultyTrack.MEANINGFUL_FULL -> when {
                lvl <= 2 -> CamouflageStrictness.RELAXED
                lvl <= 6 -> CamouflageStrictness.STANDARD
                else -> CamouflageStrictness.STRICT_MID_SENTENCE
            }
        }

        val decoyPressure = when (track) {
            HuntDifficultyTrack.CUSTOM_PARAGRAPH -> when {
                lvl <= 2 -> DecoyPressure.NONE
                lvl <= 6 -> DecoyPressure.MILD
                else -> DecoyPressure.HIGH
            }
            HuntDifficultyTrack.LOREM_OR_GIBBERISH -> when {
                lvl <= 3 -> DecoyPressure.NONE
                lvl <= 6 -> DecoyPressure.MILD
                else -> DecoyPressure.HIGH
            }
            HuntDifficultyTrack.MEANINGFUL_FULL -> when {
                lvl <= 3 -> DecoyPressure.NONE
                lvl <= 6 -> DecoyPressure.MILD
                else -> DecoyPressure.HIGH
            }
        }

        val difficultyScore = (lvl * 10).coerceIn(0, 100)
        val profile = PreyDifficultyProfile(
            stepBand = lvl,
            difficultyScore = difficultyScore,
            targetWordCount = targetCount,
            allowedClueKinds = allowedKinds,
            blankRevealRatio = blankRevealRatio,
            contextWindowRadius = contextRadius,
            showContextLength = showContextLength,
            frequencyPreference = frequencyPref,
            rarityPreference = rarityPref,
            camouflageStrictness = camouflageStrictness,
            decoyPressure = decoyPressure
        )

        val tierName = when {
            lvl == 0 -> "Baseline"
            lvl <= 2 -> "Starter"
            lvl <= 5 -> "Editorial"
            lvl <= 8 -> "Scholar"
            else -> "Master"
        }

        return LevelSpec(
            levelNumber = lvl,
            targetWordCount = targetCount,
            minWordLength = minLen,
            maxPassageWords = maxPassageWords,
            allowedClueKinds = allowedKinds,
            tierName = tierName,
            isSimpleLanguagePreferred = false,
            difficultyProfile = profile
        )
    }

    private fun resolveAllowedKinds(
        lvl: Int,
        track: HuntDifficultyTrack,
        displayMode: TargetDisplayMode
    ): List<WordClueKind> {
        if (lvl == 0) {
            return listOf(WordClueKind.DIRECT)
        }
        if (track == HuntDifficultyTrack.LOREM_OR_GIBBERISH) {
            return when (lvl) {
                1 -> listOf(WordClueKind.DIRECT, WordClueKind.DIRECT, WordClueKind.DIRECT, WordClueKind.BLANKS)
                2 -> listOf(WordClueKind.DIRECT, WordClueKind.DIRECT, WordClueKind.BLANKS, WordClueKind.CONTEXT)
                3 -> listOf(WordClueKind.DIRECT, WordClueKind.BLANKS, WordClueKind.BLANKS, WordClueKind.CONTEXT)
                4 -> listOf(WordClueKind.DIRECT, WordClueKind.BLANKS, WordClueKind.CONTEXT)
                5 -> listOf(WordClueKind.BLANKS, WordClueKind.BLANKS, WordClueKind.CONTEXT, WordClueKind.DIRECT)
                6 -> listOf(WordClueKind.BLANKS, WordClueKind.CONTEXT)
                7 -> listOf(WordClueKind.BLANKS, WordClueKind.BLANKS, WordClueKind.CONTEXT)
                8 -> listOf(WordClueKind.BLANKS, WordClueKind.CONTEXT, WordClueKind.CONTEXT)
                else -> listOf(WordClueKind.BLANKS, WordClueKind.CONTEXT)
            }
        }

        if (displayMode != TargetDisplayMode.MIXED) {
            return when (displayMode) {
                TargetDisplayMode.DIRECT -> listOf(WordClueKind.DIRECT)
                TargetDisplayMode.JUMBLED -> listOf(WordClueKind.JUMBLED)
                TargetDisplayMode.BLANKS -> listOf(WordClueKind.BLANKS)
                TargetDisplayMode.SYNONYM -> listOf(WordClueKind.SYNONYM)
                TargetDisplayMode.ANTONYM -> listOf(WordClueKind.ANTONYM)
                TargetDisplayMode.DEFINITION -> listOf(WordClueKind.DEFINITION)
                TargetDisplayMode.MIXED -> listOf(WordClueKind.DIRECT)
            }
        }

        if (track == HuntDifficultyTrack.CUSTOM_PARAGRAPH) {
            return when (lvl) {
                1 -> listOf(WordClueKind.DIRECT, WordClueKind.DIRECT, WordClueKind.BLANKS, WordClueKind.JUMBLED)
                2 -> listOf(WordClueKind.DIRECT, WordClueKind.BLANKS, WordClueKind.JUMBLED, WordClueKind.CONTEXT)
                3 -> listOf(WordClueKind.BLANKS, WordClueKind.JUMBLED, WordClueKind.SYNONYM, WordClueKind.CONTEXT)
                4 -> listOf(WordClueKind.BLANKS, WordClueKind.JUMBLED, WordClueKind.SYNONYM, WordClueKind.DEFINITION)
                5 -> listOf(WordClueKind.JUMBLED, WordClueKind.SYNONYM, WordClueKind.DEFINITION, WordClueKind.CONTEXT)
                6 -> listOf(WordClueKind.SYNONYM, WordClueKind.ANTONYM, WordClueKind.DEFINITION, WordClueKind.JUMBLED)
                7 -> listOf(WordClueKind.SYNONYM, WordClueKind.ANTONYM, WordClueKind.DEFINITION, WordClueKind.RHYME, WordClueKind.CONTEXT)
                8 -> listOf(WordClueKind.SYNONYM, WordClueKind.ANTONYM, WordClueKind.DEFINITION, WordClueKind.CONTEXT, WordClueKind.BLANKS)
                9 -> listOf(WordClueKind.SYNONYM, WordClueKind.ANTONYM, WordClueKind.DEFINITION, WordClueKind.CONTEXT)
                else -> listOf(WordClueKind.SYNONYM, WordClueKind.ANTONYM, WordClueKind.DEFINITION, WordClueKind.CONTEXT, WordClueKind.RHYME)
            }
        }

        // MEANINGFUL_FULL (Meaningful Words & Topics)
        return when (lvl) {
            1 -> listOf(WordClueKind.DIRECT, WordClueKind.DIRECT, WordClueKind.DIRECT, WordClueKind.BLANKS)
            2 -> listOf(WordClueKind.DIRECT, WordClueKind.DIRECT, WordClueKind.BLANKS, WordClueKind.JUMBLED)
            3 -> listOf(WordClueKind.DIRECT, WordClueKind.BLANKS, WordClueKind.JUMBLED, WordClueKind.CONTEXT)
            4 -> listOf(WordClueKind.DIRECT, WordClueKind.BLANKS, WordClueKind.JUMBLED, WordClueKind.SYNONYM, WordClueKind.CONTEXT)
            5 -> listOf(WordClueKind.BLANKS, WordClueKind.JUMBLED, WordClueKind.SYNONYM, WordClueKind.DEFINITION, WordClueKind.CONTEXT)
            6 -> listOf(WordClueKind.BLANKS, WordClueKind.JUMBLED, WordClueKind.SYNONYM, WordClueKind.ANTONYM, WordClueKind.DEFINITION)
            7 -> listOf(WordClueKind.JUMBLED, WordClueKind.SYNONYM, WordClueKind.ANTONYM, WordClueKind.DEFINITION, WordClueKind.RHYME)
            8 -> listOf(WordClueKind.SYNONYM, WordClueKind.ANTONYM, WordClueKind.DEFINITION, WordClueKind.RHYME, WordClueKind.CONTEXT)
            9 -> listOf(WordClueKind.SYNONYM, WordClueKind.ANTONYM, WordClueKind.DEFINITION, WordClueKind.CONTEXT, WordClueKind.BLANKS)
            else -> listOf(WordClueKind.SYNONYM, WordClueKind.ANTONYM, WordClueKind.DEFINITION, WordClueKind.CONTEXT, WordClueKind.RHYME)
        }
    }
}
