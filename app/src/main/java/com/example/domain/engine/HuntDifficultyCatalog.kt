package com.example.domain.engine

import com.example.domain.model.CamouflageStrictness
import com.example.domain.model.DecoyPressure
import com.example.domain.model.FrequencyPreference
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageTheme
import com.example.domain.model.PreyDifficultyProfile
import com.example.domain.model.RarityPreference
import com.example.domain.model.TargetDisplayMode
import com.example.domain.model.WordClueKind
import kotlin.math.roundToInt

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

    fun trackFor(theme: PassageTheme, isCustomParagraph: Boolean): HuntDifficultyTrack = when {
        isCustomParagraph -> HuntDifficultyTrack.CUSTOM_PARAGRAPH
        theme == PassageTheme.LOREM_IPSUM || theme == PassageTheme.GIBBERISH -> HuntDifficultyTrack.LOREM_OR_GIBBERISH
        else -> HuntDifficultyTrack.MEANINGFUL_FULL
    }

    fun labelFor(level: Int): String = when (level.coerceIn(MIN_HUNT_LEVEL, MAX_HUNT_LEVEL)) {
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
