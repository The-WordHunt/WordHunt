package com.example.domain.model

import kotlin.math.pow
import kotlin.math.roundToInt

enum class GameMode {
    HUNT,
    LEVELS,
    DAILY
}

enum class PassageSource(
    val label: String,
    val badge: String,
    val description: String
) {
    CURATED("Curated", "Editorial", "Handpicked reading passages"),
    WIKIPEDIA("Encyclopedia", "Article", "Knowledge articles"),
    LITERATURE("Literature", "Classic", "Public-domain fiction"),
    RESEARCH("Research", "Paper", "Open-access science abstracts"),
    NEWS("Dispatches", "Report", "Current events & culture"),
    OFFLINE_LEVEL("Offline Folio", "Edition", "Built-in offline level text"),
    CUSTOM("Your Text", "Custom", "Your pasted passage")
}

enum class PassageTheme(
    val label: String,
    val shortLabel: String,
    val keywords: List<String>
) {
    MIXED("Surprise Mix", "Mixed", listOf("science", "history", "cosmos", "literature", "nature", "invention")),
    ASTRONOMY("Astronomy & Space", "Astronomy", listOf("exoplanet", "nebula", "supernova", "galaxy", "telescope", "mars")),
    BIOLOGY("Biology & Nature", "Biology", listOf("marine biology", "bioluminescence", "photosynthesis", "genetics", "coral reef", "migration")),
    HISTORY("History & Artifacts", "History", listOf("ancient civilization", "archaeology", "silk road", "printing press", "maritime")),
    LITERATURE("Stories & Novels", "Literature", listOf("detective", "voyage", "library", "adventure", "mystery")),
    TECHNOLOGY("Technology & AI", "Tech", listOf("neural network", "cryptography", "typography", "robotics", "quantum")),
    WORLD("Culture & Earth", "World", listOf("architecture", "geology", "glacier", "typography", "urban transit")),
    WORD_SWARM("Meaningful Words", "Swarm", listOf("vocabulary", "words", "lexicon")),
    LOREM_IPSUM("Lorem Ipsum", "Lorem", listOf("lorem", "ipsum", "latin")),
    GIBBERISH("Gibberish", "Gibberish", listOf("scramble", "gibberish", "cipher"))
}

enum class WordClueKind(val tag: String, val fullName: String) {
    DIRECT("WORD", "Exact Word"),
    BLANKS("BLANK", "Missing Letters"),
    JUMBLED("JUMBLE", "Scrambled"),
    SYNONYM("SYN", "Synonym"),
    ANTONYM("ANT", "Opposite"),
    DEFINITION("DEF", "Definition"),
    RHYME("RHYME", "Rhymes With"),
    CONTEXT("CLUE", "Context Clue")
}

enum class TargetDisplayMode(val label: String) {
    MIXED("Mixed"),
    DIRECT("Words"),
    JUMBLED("Jumbled"),
    BLANKS("Blanks"),
    SYNONYM("Synonyms"),
    ANTONYM("Antonyms"),
    DEFINITION("Definitions")
}

enum class ShrinkLevel(val label: String) {
    FULL("Full"),
    CONDENSED("Condensed"),
    FOCUSED("Focused")
}

enum class FrequencyPreference {
    REPEAT_FRIENDLY,
    LOW_REPEAT,
    STRICT_UNIQUE_ONE
}

enum class RarityPreference {
    COMMON,
    BALANCED,
    RARE_LITERARY
}

enum class CamouflageStrictness {
    RELAXED,
    STANDARD,
    STRICT_MID_SENTENCE
}

enum class DecoyPressure {
    NONE,
    MILD,
    HIGH
}

data class PreyDifficultyProfile(
    val stepBand: Int = 0,
    val difficultyScore: Int = 0,
    val targetWordCount: Int = 5,
    val allowedClueKinds: List<WordClueKind> = listOf(WordClueKind.DIRECT, WordClueKind.BLANKS),
    val blankRevealRatio: Float = 0.45f,
    val contextWindowRadius: Int = 3,
    val showContextLength: Boolean = true,
    val frequencyPreference: FrequencyPreference = FrequencyPreference.LOW_REPEAT,
    val rarityPreference: RarityPreference = RarityPreference.BALANCED,
    val camouflageStrictness: CamouflageStrictness = CamouflageStrictness.STANDARD,
    val decoyPressure: DecoyPressure = DecoyPressure.NONE
)

data class LevelSpec(
    val levelNumber: Int,
    val targetWordCount: Int,
    val minWordLength: Int,
    val maxPassageWords: Int,
    val allowedClueKinds: List<WordClueKind>,
    val tierName: String,
    val isSimpleLanguagePreferred: Boolean,
    val difficultyProfile: PreyDifficultyProfile = PreyDifficultyProfile(
        targetWordCount = targetWordCount,
        allowedClueKinds = allowedClueKinds
    )
) {
    companion object {
        const val MAX_CAMPAIGN_LEVEL = 10_000
        const val BATCH_SIZE = 100
        const val BATCH_UNLOCK_CLEAR_THRESHOLD = 90
        const val BATCH_UNLOCK_STARS_THRESHOLD = 450
        const val MAX_CAMPAIGN_BATCHES = MAX_CAMPAIGN_LEVEL / BATCH_SIZE
        const val MIN_PASSAGE_WORDS = 1_000
        const val MAX_PASSAGE_WORDS = 20_000
        const val MIN_UNLOCK_ACCURACY_PCT = 75
        const val MAX_UNLOCK_HINTS = 3

        /**
         * Smooth power curve (p = 3) from 1,000 words at Level 1 up to 20,000 words at Level 10,000.
         */
        fun offlineCampaignWordCount(level: Int): Int {
            val safeLevel = level.coerceIn(1, MAX_CAMPAIGN_LEVEL)
            if (safeLevel == 1) return MIN_PASSAGE_WORDS
            if (safeLevel == MAX_CAMPAIGN_LEVEL) return MAX_PASSAGE_WORDS
            val progress = (safeLevel - 1).toDouble() / (MAX_CAMPAIGN_LEVEL - 1).toDouble()
            return (MIN_PASSAGE_WORDS + (MAX_PASSAGE_WORDS - MIN_PASSAGE_WORDS) * progress.pow(3.0))
                .roundToInt()
                .coerceIn(MIN_PASSAGE_WORDS, MAX_PASSAGE_WORDS)
        }

        fun forCampaignLevel(level: Int): LevelSpec {
            val safeLevel = level.coerceIn(1, MAX_CAMPAIGN_LEVEL)
            val wordLengthGoal = offlineCampaignWordCount(safeLevel)
            val (minLen, profile) = com.example.domain.engine.PreyDifficultyCatalog.profileForCampaignLevel(safeLevel)
            val tierName = when {
                safeLevel < 50 -> "Desk I"
                safeLevel < 200 -> "Reporter"
                safeLevel < 1_500 -> "Columnist"
                safeLevel < 5_000 -> "Senior Editor"
                else -> "Chief Folio"
            }
            return LevelSpec(
                levelNumber = safeLevel,
                targetWordCount = profile.targetWordCount,
                minWordLength = minLen,
                maxPassageWords = wordLengthGoal,
                allowedClueKinds = profile.allowedClueKinds,
                tierName = tierName,
                isSimpleLanguagePreferred = false,
                difficultyProfile = profile
            )
        }

        fun forJourneyLevel(level: Int): LevelSpec = forCampaignLevel(level)

        fun forDailyChallenge(dayNumber: Int = 1): LevelSpec {
            return LevelSpec(
                levelNumber = dayNumber,
                targetWordCount = 6,
                minWordLength = 5,
                maxPassageWords = 1_200,
                allowedClueKinds = listOf(
                    WordClueKind.DIRECT,
                    WordClueKind.JUMBLED,
                    WordClueKind.SYNONYM,
                    WordClueKind.DEFINITION,
                    WordClueKind.BLANKS
                ),
                tierName = "Daily Edition",
                isSimpleLanguagePreferred = false
            )
        }

        fun forCustomDifficulty(
            customLevel: Int,
            displayMode: TargetDisplayMode = TargetDisplayMode.MIXED,
            theme: PassageTheme = PassageTheme.MIXED,
            isCustomParagraph: Boolean = false
        ): LevelSpec = com.example.domain.engine.HuntDifficultyCatalog.specFor(
            customLevel = customLevel,
            displayMode = displayMode,
            theme = theme,
            isCustomParagraph = isCustomParagraph
        )
    }
}

data class PassageDocument(
    val id: String,
    val title: String,
    val subtitle: String,
    val source: PassageSource,
    val theme: PassageTheme = PassageTheme.MIXED,
    val cleanedBody: String,
    val wordCount: Int,
    val sourceUrl: String? = null,
    val handcraftedClues: Map<String, String> = emptyMap()
)

data class PassageToken(
    val id: String,
    val text: String,
    val normalizedWord: String,
    val isWord: Boolean,
    val sentenceIndex: Int,
    val paragraphIndex: Int
)

data class SentenceChunk(
    val index: Int,
    val paragraphIndex: Int,
    val tokens: List<PassageToken>
) {
    val wordCount: Int
        get() = tokens.count { it.isWord }

    fun containsAnyWord(normalizedWords: Set<String>): Boolean {
        return tokens.any { it.isWord && it.normalizedWord in normalizedWords }
    }
}

data class TargetWord(
    val id: String,
    val word: String,
    val normalizedWord: String,
    val blankedDisplay: String,
    val jumbledDisplay: String,
    val contextClue: String,
    val clueKind: WordClueKind = WordClueKind.DIRECT,
    val clueDisplay: String = word,
    val sentenceIndices: Set<Int>,
    val found: Boolean = false,
    val foundTokenId: String? = null
)

data class PuzzleSession(
    val document: PassageDocument,
    val allSentences: List<SentenceChunk>,
    val visibleSentences: List<SentenceChunk>,
    val targetWords: List<TargetWord>,
    val shrinkLevel: ShrinkLevel = ShrinkLevel.FULL,
    val levelSpec: LevelSpec,
    val isJourneyMode: Boolean = true,
    val gameMode: GameMode = if (isJourneyMode) GameMode.LEVELS else GameMode.HUNT,
    val fullWordCount: Int,
    val visibleWordCount: Int
)

object HuntCoinEconomy {
    const val COINS_PER_STAR = 100
    const val COINS_PER_DIAMOND = 1_000
    const val DAILY_FREE_COINS = 200
    const val DAILY_CLAIM_COOLDOWN_MS = 24L * 60L * 60L * 1_000L
    const val MIN_REWARD_COINS = 25
    const val MAX_REWARD_COINS = 150
    const val DAILY_EDITION_BASE_COINS = 80
    const val PAID_HINT_BASE_COINS = 20
    const val PAID_SHRINK_SMALL_BASE_COINS = 40   // < 2,500 words
    const val PAID_SHRINK_MEDIUM_BASE_COINS = 70  // 2,500..7,499 words
    const val PAID_SHRINK_LARGE_BASE_COINS = 120  // 7,500+ words

    fun nextHintCoinCost(hintsUsed: Int): Int {
        val paidIndex = hintsUsed - com.example.domain.engine.StarRatingEngine.MAX_LEVEL_HINTS
        if (paidIndex < 0) return 0
        return doublingCost(PAID_HINT_BASE_COINS, paidIndex)
    }

    fun paidShrinkBaseCoins(fullWordCount: Int): Int {
        return when {
            fullWordCount >= 7_500 -> PAID_SHRINK_LARGE_BASE_COINS
            fullWordCount >= 2_500 -> PAID_SHRINK_MEDIUM_BASE_COINS
            else -> PAID_SHRINK_SMALL_BASE_COINS
        }
    }

    fun nextShrinkCoinCost(shrinkCount: Int, fullWordCount: Int = 1_000): Int {
        val paidIndex = shrinkCount - com.example.domain.engine.StarRatingEngine.MAX_LEVEL_SHRINKS
        if (paidIndex < 0) return 0
        return doublingCost(paidShrinkBaseCoins(fullWordCount), paidIndex)
    }

    private fun doublingCost(base: Int, exponent: Int): Int {
        var value = base.toLong()
        repeat(exponent.coerceAtLeast(0)) {
            if (value > Int.MAX_VALUE / 2L) return Int.MAX_VALUE
            value *= 2L
        }
        return value.toInt()
    }

    fun remainingDailyClaimCooldownMs(lastClaimMs: Long, nowMs: Long): Long {
        if (lastClaimMs <= 0L) return 0L
        return ((lastClaimMs + DAILY_CLAIM_COOLDOWN_MS) - nowMs).coerceIn(0L, DAILY_CLAIM_COOLDOWN_MS)
    }

    fun canClaimDailyCoins(lastClaimMs: Long, nowMs: Long): Boolean {
        return remainingDailyClaimCooldownMs(lastClaimMs, nowMs) == 0L
    }

    /**
     * Difficulty-based Hunt reward across LV 0..10: 25 -> 150 coins (smooth linear step of 12.5 coins/level).
     */
    fun rewardForHuntDifficulty(customLevel: Int): Int {
        val clamped = customLevel.coerceIn(0, 10)
        return (MIN_REWARD_COINS + ((MAX_REWARD_COINS - MIN_REWARD_COINS) * clamped) / 10)
            .coerceIn(MIN_REWARD_COINS, MAX_REWARD_COINS)
    }

    /**
     * Smooth campaign level reward scaled by word count (1,000w -> 30, 5,000w -> 90, 20,000w -> 250).
     */
    fun rewardForCampaignWordCount(wordCount: Int): Int {
        val clamped = wordCount.coerceIn(1_000, LevelSpec.MAX_PASSAGE_WORDS)
        return if (clamped <= 5_000) {
            30 + (((clamped - 1_000) * 60L) / 4_000L).toInt()
        } else {
            90 + (((clamped - 5_000) * 160L) / 15_000L).toInt()
        }
    }

    fun applyCleanBonus(baseCoins: Int, hintsUsed: Int, shrinkCount: Int): Int {
        if (baseCoins <= 0) return 0
        return if (hintsUsed == 0 && shrinkCount == 0) {
            (baseCoins * 1.5).roundToInt()
        } else {
            baseCoins
        }
    }

    fun rewardForCompletedSession(
        gameMode: GameMode,
        source: PassageSource,
        customLevel: Int,
        fullWordCount: Int = 1_000,
        hintsUsed: Int = 0,
        shrinkCount: Int = 0
    ): Int {
        if (source == PassageSource.CUSTOM) return 0
        val base = when (gameMode) {
            GameMode.HUNT -> rewardForHuntDifficulty(customLevel)
            GameMode.LEVELS -> rewardForCampaignWordCount(fullWordCount)
            GameMode.DAILY -> DAILY_EDITION_BASE_COINS
        }
        return applyCleanBonus(base, hintsUsed, shrinkCount)
    }
}

data class ReadingPreferences(
    val fontSizeSp: Float = 18f,
    val customLevel: Int = 4,
    val selectedTheme: PassageTheme = PassageTheme.MIXED,
    val displayMode: TargetDisplayMode = TargetDisplayMode.MIXED,
    val journeyLevel: Int = 1,
    val completedCampaignLevels: Set<Int> = emptySet(),
    val campaignLevelStars: Map<Int, Int> = emptyMap(),
    val campaignLevelAttempts: Map<Int, Int> = emptyMap(),
    val unlockedCampaignBatches: Int = 1,
    val coins: Int = 0,
    val diamonds: Int = 0,
    val lastDailyCoinsClaimMs: Long = 0L,
    val bonusBatchStars: Map<Int, Int> = emptyMap(),
    val streakDays: Int = 0,
    val lastPlayedEpochDay: Long = -1L,
    val totalSolved: Int = 0,
    val dailySolvedDate: String = "",
    val dailyStreak: Int = 0,
    val dailyBestAccuracyPct: Int = 0,
    val dailyBestSeconds: Int = 0
) {
    val visibleCampaignLevelEnd: Int
        get() = (unlockedCampaignBatches.coerceIn(1, LevelSpec.MAX_CAMPAIGN_BATCHES) * LevelSpec.BATCH_SIZE)
            .coerceAtMost(LevelSpec.MAX_CAMPAIGN_LEVEL)

    val activeBatchRange: IntRange
        get() {
            val end = visibleCampaignLevelEnd
            val start = (end - LevelSpec.BATCH_SIZE + 1).coerceAtLeast(1)
            return start..end
        }

    val activeBatchNumber: Int
        get() = (((visibleCampaignLevelEnd - 1) / LevelSpec.BATCH_SIZE) + 1)
            .coerceIn(1, LevelSpec.MAX_CAMPAIGN_BATCHES)

    val clearedInActiveBatch: Int
        get() = completedCampaignLevels.count { it in activeBatchRange }

    val bonusStarsInActiveBatch: Int
        get() = (bonusBatchStars[activeBatchNumber] ?: 0).coerceAtLeast(0)

    val starsInActiveBatch: Int
        get() = activeBatchRange.sumOf { campaignLevelStars[it] ?: 0 } + bonusStarsInActiveBatch

    val nextRecommendedCampaignLevel: Int
        get() {
            val end = visibleCampaignLevelEnd
            return (1..end).firstOrNull { it !in completedCampaignLevels }
                ?: journeyLevel.coerceIn(1, end)
        }
}
