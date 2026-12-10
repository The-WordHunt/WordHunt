package com.example.domain.engine

import com.example.domain.model.CamouflageStrictness
import com.example.domain.model.DecoyPressure
import com.example.domain.model.FrequencyPreference
import com.example.domain.model.LevelSpec
import com.example.domain.model.PreyDifficultyProfile
import com.example.domain.model.RarityPreference
import com.example.domain.model.WordClueKind
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Generates deterministic Permutations & Combinations (P&C) across all 7 prey-word factors,
 * mapped to a fast-start inverse curve (progress^0.28) that steps up every 10th campaign level.
 */
object PreyDifficultyCatalog {

    private data class CountTier(val count: Int, val weight: Int, val minLen: Int)
    private data class MixTier(val id: Int, val kinds: List<WordClueKind>, val weight: Int)
    private data class HardnessTier(
        val id: Int,
        val blankRevealRatio: Float,
        val contextRadius: Int,
        val showContextLength: Boolean,
        val weight: Int
    )

    private val countTiers = listOf(
        CountTier(4, 0, 5),
        CountTier(5, 4, 5),
        CountTier(6, 8, 5),
        CountTier(7, 12, 5),
        CountTier(8, 16, 6),
        CountTier(9, 20, 6),
        CountTier(10, 23, 6),
        CountTier(12, 26, 6)
    )

    private val mixTiers = listOf(
        MixTier(0, listOf(WordClueKind.DIRECT, WordClueKind.DIRECT, WordClueKind.DIRECT, WordClueKind.BLANKS), 0),
        MixTier(1, listOf(WordClueKind.DIRECT, WordClueKind.DIRECT, WordClueKind.BLANKS, WordClueKind.JUMBLED), 6),
        MixTier(2, listOf(WordClueKind.DIRECT, WordClueKind.BLANKS, WordClueKind.JUMBLED, WordClueKind.CONTEXT), 11),
        MixTier(3, listOf(WordClueKind.DIRECT, WordClueKind.BLANKS, WordClueKind.JUMBLED, WordClueKind.SYNONYM, WordClueKind.CONTEXT), 15),
        MixTier(4, listOf(WordClueKind.BLANKS, WordClueKind.JUMBLED, WordClueKind.SYNONYM, WordClueKind.DEFINITION), 19),
        MixTier(5, listOf(WordClueKind.JUMBLED, WordClueKind.SYNONYM, WordClueKind.ANTONYM, WordClueKind.DEFINITION, WordClueKind.CONTEXT), 23),
        MixTier(6, listOf(WordClueKind.SYNONYM, WordClueKind.ANTONYM, WordClueKind.DEFINITION, WordClueKind.RHYME, WordClueKind.JUMBLED), 26),
        MixTier(7, listOf(WordClueKind.SYNONYM, WordClueKind.ANTONYM, WordClueKind.DEFINITION, WordClueKind.CONTEXT, WordClueKind.RHYME), 28)
    )

    private val hardnessTiers = listOf(
        HardnessTier(0, 0.48f, 4, true, 0),
        HardnessTier(1, 0.34f, 3, true, 5),
        HardnessTier(2, 0.22f, 2, true, 10),
        HardnessTier(3, 0.12f, 1, false, 14)
    )

    private val freqTiers = listOf(
        FrequencyPreference.REPEAT_FRIENDLY to 0,
        FrequencyPreference.LOW_REPEAT to 5,
        FrequencyPreference.STRICT_UNIQUE_ONE to 10
    )

    private val rarityTiers = listOf(
        RarityPreference.COMMON to 0,
        RarityPreference.BALANCED to 4,
        RarityPreference.RARE_LITERARY to 9
    )

    private val camoTiers = listOf(
        CamouflageStrictness.RELAXED to 0,
        CamouflageStrictness.STANDARD to 3,
        CamouflageStrictness.STRICT_MID_SENTENCE to 7
    )

    private val decoyTiers = listOf(
        DecoyPressure.NONE to 0,
        DecoyPressure.MILD to 3,
        DecoyPressure.HIGH to 6
    )

    private data class RecipeEntry(
        val signature: String,
        val minWordLength: Int,
        val profile: PreyDifficultyProfile
    )

    private val catalog: List<RecipeEntry> by lazy { buildCatalog() }

    private fun buildCatalog(): List<RecipeEntry> {
        val list = ArrayList<RecipeEntry>(4096)
        for (c in countTiers) {
            for (m in mixTiers) {
                for (h in hardnessTiers) {
                    // Keep clue mix and clue hardness coherent
                    if (m.id == 0 && h.id >= 2) continue
                    if (m.id <= 1 && h.id == 3) continue
                    for ((freq, fw) in freqTiers) {
                        for ((rarity, rw) in rarityTiers) {
                            if (m.id >= 6 && rarity == RarityPreference.COMMON && c.count >= 9) continue
                            for ((camo, cw) in camoTiers) {
                                for ((decoy, dw) in decoyTiers) {
                                    val score = (c.weight + m.weight + h.weight + fw + rw + cw + dw).coerceIn(0, 100)
                                    val sig = "${c.count}_${m.id}_${h.id}_${freq.ordinal}_${rarity.ordinal}_${camo.ordinal}_${decoy.ordinal}"
                                    list.add(
                                        RecipeEntry(
                                            signature = sig,
                                            minWordLength = c.minLen,
                                            profile = PreyDifficultyProfile(
                                                stepBand = 0,
                                                difficultyScore = score,
                                                targetWordCount = c.count,
                                                allowedClueKinds = m.kinds,
                                                blankRevealRatio = h.blankRevealRatio,
                                                contextWindowRadius = h.contextRadius,
                                                showContextLength = h.showContextLength,
                                                frequencyPreference = freq,
                                                rarityPreference = rarity,
                                                camouflageStrictness = camo,
                                                decoyPressure = decoy
                                            )
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        return list.sortedBy { it.profile.difficultyScore }
    }

    /**
     * Fast-start inverse curve (progress^0.28) stepped every 10th level (10, 20, 30...).
     * Levels 1..9 start at warmup band 0 (score 0); Level 10 jumps to ~14, Level 100 to ~28,
     * Level 500 to ~43, Level 1,000 to ~52, and Level 10,000 to 100.
     */
    fun targetScoreForBand(band: Int): Int {
        val safeBand = band.coerceIn(0, LevelSpec.MAX_CAMPAIGN_LEVEL / 10)
        if (safeBand == 0) return 0
        if (safeBand >= LevelSpec.MAX_CAMPAIGN_LEVEL / 10) return 100
        val anchorLevel = safeBand * 10
        val progress = (anchorLevel - 1).toDouble() / (LevelSpec.MAX_CAMPAIGN_LEVEL - 1).toDouble()
        return (100.0 * progress.pow(0.28)).roundToInt().coerceIn(12, 100)
    }

    fun profileForCampaignLevel(level: Int): Pair<Int, PreyDifficultyProfile> {
        val safeLevel = level.coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
        val band = safeLevel / 10
        if (band == 0) {
            return 5 to PreyDifficultyProfile(
                stepBand = 0,
                difficultyScore = 0,
                targetWordCount = 4,
                allowedClueKinds = mixTiers[0].kinds,
                blankRevealRatio = 0.48f,
                contextWindowRadius = 4,
                showContextLength = true,
                frequencyPreference = FrequencyPreference.REPEAT_FRIENDLY,
                rarityPreference = RarityPreference.COMMON,
                camouflageStrictness = CamouflageStrictness.RELAXED,
                decoyPressure = DecoyPressure.NONE
            )
        }

        val targetScore = targetScoreForBand(band)
        val prevBandProfile = if (band > 1) selectEntryForBand(band - 1, targetScoreForBand(band - 1), null) else null
        val chosen = selectEntryForBand(band, targetScore, prevBandProfile?.signature)
        return chosen.minWordLength to chosen.profile.copy(stepBand = band)
    }

    private fun selectEntryForBand(
        band: Int,
        targetScore: Int,
        avoidSignature: String?
    ): RecipeEntry {
        val exactOrNear = catalog.filter { entry ->
            abs(entry.profile.difficultyScore - targetScore) <= 1
        }.ifEmpty {
            catalog.filter { abs(it.profile.difficultyScore - targetScore) <= 4 }
        }.ifEmpty {
            listOf(catalog.minBy { abs(it.profile.difficultyScore - targetScore) })
        }

        // Enforce progressive feel in early bands: ensure clue mix/count doesn't stay stuck at trivial M0
        val bandFiltered = exactOrNear.filter { entry ->
            when {
                band >= 500 -> entry.profile.targetWordCount >= 10 && entry.profile.rarityPreference == RarityPreference.RARE_LITERARY
                band >= 100 -> entry.profile.targetWordCount >= 8 && entry.profile.frequencyPreference == FrequencyPreference.STRICT_UNIQUE_ONE
                band >= 30 -> entry.profile.targetWordCount >= 7 && entry.profile.frequencyPreference != FrequencyPreference.REPEAT_FRIENDLY
                band >= 15 -> entry.profile.targetWordCount >= 6 && WordClueKind.DIRECT !in entry.profile.allowedClueKinds
                band >= 10 -> entry.profile.targetWordCount >= 5
                band in 2..9 -> entry.profile.targetWordCount >= 4 && !entry.signature.contains("_0_0_0_")
                band == 1 -> entry.profile.allowedClueKinds.contains(WordClueKind.JUMBLED)
                else -> true
            }
        }.ifEmpty { exactOrNear }

        val nonRepeating = if (avoidSignature != null && bandFiltered.size > 1) {
            bandFiltered.filter { it.signature != avoidSignature }.ifEmpty { bandFiltered }
        } else {
            bandFiltered
        }

        val hash = ((band.toLong() * 2654435761L) ushr 4) and 0x7FFFFFFFL
        val index = (hash % nonRepeating.size.toLong()).toInt()
        return nonRepeating[index]
    }
}
