package com.example.domain.model

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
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
        const val BATCH_UNLOCK_CLEAR_THRESHOLD = 80
        const val BATCH_UNLOCK_STARS_THRESHOLD = 400
        const val BATCH_MAX_STARS = BATCH_SIZE * 5
        const val MAX_CAMPAIGN_BATCHES = MAX_CAMPAIGN_LEVEL / BATCH_SIZE
        const val MIN_PASSAGE_WORDS = 1_000
        const val MAX_PASSAGE_WORDS = 20_000
        const val MIN_UNLOCK_ACCURACY_PCT = 75
        const val PURE_READ_ACCURACY_THRESHOLD = 90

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

object MultiplayerSpec {
    const val MIN_WORDS = 2_000
    const val MAX_WORDS = 30_000
    const val DEFAULT_WORDS = 5_000
    val WORD_COUNT_PRESETS: List<Int> = listOf(2_000, 5_000, 10_000, 15_000, 20_000, 30_000)

    const val MIN_DIFFICULTY_LEVEL = 0
    const val MAX_DIFFICULTY_LEVEL = 10

    const val PVP_1V1_STAKE_COINS = 0
    val TVT_STAKE_TIERS_COINS: List<Int> = listOf(50, 100, 200)
    const val MAX_REWARDED_FREE_DUELS_PER_DAY = 5

    const val INVITE_EXPIRY_MS = 5L * 60L * 1_000L
    const val RECONNECT_GRACE_MS = 90_000L

    fun clampWordCount(words: Int): Int = words.coerceIn(MIN_WORDS, MAX_WORDS)

    fun clampDifficultyLevel(level: Int): Int = level.coerceIn(MIN_DIFFICULTY_LEVEL, MAX_DIFFICULTY_LEVEL)

    fun isValidTvTStake(stakeCoins: Int): Boolean = stakeCoins in TVT_STAKE_TIERS_COINS

    fun tvtRakePercent(stakeCoins: Int): Int = if (stakeCoins <= 50) 0 else 5
}

@androidx.compose.runtime.Immutable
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

enum class DiamondBundle(
    val id: String,
    val diamonds: Int,
    val coinCost: Int,
    val discountPct: Int
) {
    PACK_1(id = "diamonds_1", diamonds = 1, coinCost = 1_000, discountPct = 0),
    PACK_5(id = "diamonds_5", diamonds = 5, coinCost = 5_000, discountPct = 0),
    PACK_10(id = "diamonds_10", diamonds = 10, coinCost = 9_000, discountPct = 10),
    PACK_20(id = "diamonds_20", diamonds = 20, coinCost = 17_000, discountPct = 15);

    companion object {
        fun fromId(id: String): DiamondBundle? = entries.firstOrNull { it.id == id }
    }
}

enum class ReadingPaperTheme(
    val id: String,
    val label: String,
    val subtitle: String,
    val coinCost: Int
) {
    WARM_CREAM(id = "warm_cream", label = "Warm Cream", subtitle = "Classic paper", coinCost = 0),
    VINTAGE_SEPIA(id = "vintage_sepia", label = "Vintage Sepia", subtitle = "Aged book", coinCost = 400),
    SAGE_MINT(id = "sage_mint", label = "Sage Mint", subtitle = "Calm focus", coinCost = 500),
    SOFT_LAVENDER(id = "soft_lavender", label = "Soft Lavender", subtitle = "Gentle tint", coinCost = 600),
    SKY_BREEZE(id = "sky_breeze", label = "Sky Breeze", subtitle = "Crisp daylight", coinCost = 650),
    MIDNIGHT_INK(id = "midnight_ink", label = "Midnight Ink", subtitle = "Night slate", coinCost = 900);

    val isFree: Boolean get() = coinCost == 0

    companion object {
        val DEFAULT: ReadingPaperTheme = WARM_CREAM
        fun fromId(id: String?): ReadingPaperTheme = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

enum class ReadingFontOption(
    val id: String,
    val label: String,
    val subtitle: String,
    val coinCost: Int,
    val sizeScale: Float = 1.0f
) {
    JAKARTA(id = "plus_jakarta_sans", label = "Clean Sans", subtitle = "Crisp default", coinCost = 0, sizeScale = 1.0f),
    NUNITO(id = "nunito", label = "Soft Round", subtitle = "Friendly curve", coinCost = 300, sizeScale = 1.02f),
    DM_SANS(id = "dm_sans", label = "Modern Sans", subtitle = "Tight editorial", coinCost = 350, sizeScale = 1.0f),
    LORA(id = "lora", label = "Book Serif", subtitle = "Warm literary", coinCost = 500, sizeScale = 0.99f),
    MERRIWEATHER(id = "merriweather", label = "Classic Press", subtitle = "Newspaper feel", coinCost = 600, sizeScale = 0.92f),
    PLAYFAIR(id = "playfair_display", label = "Editorial", subtitle = "High contrast", coinCost = 750, sizeScale = 1.0f),
    CAVEAT(id = "caveat", label = "Handwritten", subtitle = "Journal script", coinCost = 900, sizeScale = 1.18f);

    val isFree: Boolean get() = coinCost == 0

    companion object {
        val DEFAULT: ReadingFontOption = JAKARTA
        fun fromId(id: String?): ReadingFontOption = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

enum class CalendarDayState {
    CLAIMED,
    TODAY,
    MISSED_RECOVERABLE,
    UPCOMING
}

data class MonthlyDayReward(
    val day: Int,
    val coins: Int,
    val diamonds: Int,
    val isMilestone: Boolean,
    val label: String
)

data class MonthlyCalendarState(
    val cycleNumber: Int,
    val cycleStartEpochDay: Long,
    val effectiveEpochDay: Long,
    val currentDay: Int,
    val claimedDays: Set<Int>,
    val missedDays: Set<Int>,
    val canClaimToday: Boolean,
    val lastClaimEpochDay: Long
) {
    val claimedCount: Int get() = claimedDays.size
    val allDayRewards: List<MonthlyDayReward> get() = MonthlyCheckInSpec.ALL_DAY_REWARDS

    fun dayState(day: Int): CalendarDayState {
        return when {
            day in claimedDays -> CalendarDayState.CLAIMED
            day == currentDay -> CalendarDayState.TODAY
            day in missedDays -> CalendarDayState.MISSED_RECOVERABLE
            else -> CalendarDayState.UPCOMING
        }
    }
}

/**
 * Pure-Kotlin 30-day rolling reward calendar starting from install/upgrade day.
 * - Daily base: 100c / day (1 real UTC calendar day per claim).
 * - Mini-milestones: Day 7 (+100c bonus = 200c), Day 14 (+1💎 bonus), Day 21 (+200c bonus = 300c).
 * - Day 30 Grand Reward: +500c + 3💎 bonus (600c + 3💎 total), then rolls cleanly into next Cycle Day 1.
 * - Missed-day Ad recovery: uncapped player-choice list (claim requires verified rewarded ad).
 * - Clock-cheat guard: effective day never moves backward below lastClaimEpochDay or cycleStartEpochDay.
 */
object MonthlyCheckInSpec {
    const val MS_PER_DAY = 86_400_000L
    const val CYCLE_LENGTH_DAYS = 30
    const val DAILY_BASE_COINS = 100
    const val DAY_7_BONUS_COINS = 100
    const val DAY_14_BONUS_DIAMONDS = 1
    const val DAY_21_BONUS_COINS = 200
    const val DAY_30_BONUS_COINS = 500
    const val DAY_30_BONUS_DIAMONDS = 3

    val ALL_DAY_REWARDS: List<MonthlyDayReward> = (1..CYCLE_LENGTH_DAYS).map { rewardForDay(it) }

    fun epochDayFromMs(nowMs: Long): Long = (nowMs / MS_PER_DAY).coerceAtLeast(0L)

    fun rewardForDay(day: Int): MonthlyDayReward {
        val safeDay = day.coerceIn(1, CYCLE_LENGTH_DAYS)
        return when (safeDay) {
            7 -> MonthlyDayReward(
                day = 7,
                coins = DAILY_BASE_COINS + DAY_7_BONUS_COINS,
                diamonds = 0,
                isMilestone = true,
                label = "+200c"
            )
            14 -> MonthlyDayReward(
                day = 14,
                coins = DAILY_BASE_COINS,
                diamonds = DAY_14_BONUS_DIAMONDS,
                isMilestone = true,
                label = "+100c · 1💎"
            )
            21 -> MonthlyDayReward(
                day = 21,
                coins = DAILY_BASE_COINS + DAY_21_BONUS_COINS,
                diamonds = 0,
                isMilestone = true,
                label = "+300c"
            )
            30 -> MonthlyDayReward(
                day = 30,
                coins = DAILY_BASE_COINS + DAY_30_BONUS_COINS,
                diamonds = DAY_30_BONUS_DIAMONDS,
                isMilestone = true,
                label = "+600c · 3💎"
            )
            else -> MonthlyDayReward(
                day = safeDay,
                coins = DAILY_BASE_COINS,
                diamonds = 0,
                isMilestone = false,
                label = "+100c"
            )
        }
    }

    fun resolveState(
        storedCycleNumber: Int,
        storedCycleStartEpochDay: Long,
        storedClaimedDays: Set<Int>,
        lastClaimEpochDay: Long,
        todayEpochDay: Long
    ): MonthlyCalendarState {
        val safeToday = todayEpochDay.coerceAtLeast(0L)
        val safeLastClaim = lastClaimEpochDay.coerceAtLeast(-1L)
        var cycleNumber = storedCycleNumber.coerceAtLeast(1)
        var cycleStart = if (storedCycleStartEpochDay >= 0L) storedCycleStartEpochDay else safeToday
        var claimed = storedClaimedDays.filter { it in 1..CYCLE_LENGTH_DAYS }.toSet()

        // Clock-cheat guard: never allow effective time to move backward behind recorded state.
        val effectiveDay = maxOf(safeToday, safeLastClaim, cycleStart)
        val elapsed = (effectiveDay - cycleStart).coerceAtLeast(0L)

        if (elapsed >= CYCLE_LENGTH_DAYS.toLong()) {
            val cyclesAdvanced = (elapsed / CYCLE_LENGTH_DAYS.toLong()).toInt()
            cycleNumber += cyclesAdvanced
            cycleStart += cyclesAdvanced.toLong() * CYCLE_LENGTH_DAYS.toLong()
            claimed = emptySet()
        }

        val currentDay = ((effectiveDay - cycleStart).toInt() + 1).coerceIn(1, CYCLE_LENGTH_DAYS)
        val missed = (1 until currentDay).filter { it !in claimed }.toSet()
        return MonthlyCalendarState(
            cycleNumber = cycleNumber,
            cycleStartEpochDay = cycleStart,
            effectiveEpochDay = effectiveDay,
            currentDay = currentDay,
            claimedDays = claimed,
            missedDays = missed,
            canClaimToday = currentDay !in claimed,
            lastClaimEpochDay = safeLastClaim
        )
    }
}

object HuntCoinEconomy {
    const val WELCOME_BONUS_COINS = 100
    const val COINS_PER_DIAMOND = 1_000
    val DIAMOND_BUNDLES: List<DiamondBundle> = DiamondBundle.entries
    const val BATCH_EARLY_UNLOCK_COINS = 2_500
    const val EXACT_REVEAL_DIAMOND_COST = 1

    const val DAILY_CLAIM_COOLDOWN_MS = 24L * 60L * 60L * 1_000L
    const val DAILY_STREAK_RESET_MS = 48L * 60L * 60L * 1_000L

    /** 7-day check-in streak rewards (Day 7 also awards +1 Diamond). */
    val DAILY_CHECKIN_COINS: List<Int> = listOf(50, 75, 100, 125, 150, 200, 200)
    const val DAILY_CHECKIN_DAY7_DIAMONDS = 1

    const val PURE_READ_MILESTONE_INTERVAL = 25
    const val PURE_READ_MILESTONE_DIAMONDS = 2
    const val FULL_BATCH_CLEAR_DIAMONDS = 5
    const val MAX_WEEKLY_DIAMOND_CONVERSIONS = 1

    const val PAID_HINT_BASE_COINS = 25
    const val PAID_CLUE_HELPER_BASE_COINS = 40
    const val LEVELS_HINT_BASE_COINS = 20
    const val LEVELS_CLUE_HELPER_BASE_COINS = 40
    const val LEVELS_REVEALER_BASE_COINS = 60
    @Deprecated("Legacy pre-redesign Hunt reward floor; use HuntDifficultyCatalog.coinRangeFor(level).")
    const val MIN_REWARD_COINS = 50
    @Deprecated("Legacy pre-redesign Hunt reward ceiling; use HuntDifficultyCatalog.coinRangeFor(level).")
    const val MAX_REWARD_COINS = 280
    const val DAILY_EDITION_BASE_COINS = 120
    const val DAILY_STREAK_BONUS_PER_DAY = 20
    const val DAILY_STREAK_BONUS_CAP = 100

    /**
     * Direct Coins cost for each hint in a session (0 free hints):
     * 1st -> 25, 2nd -> 50, 3rd -> 100, 4th -> 200, ... (uncapped, overflow-safe).
     */
    fun nextHintCoinCost(hintsUsed: Int): Int {
        return doublingCost(PAID_HINT_BASE_COINS, hintsUsed.coerceAtLeast(0))
    }

    /**
     * Direct Coins cost for each Clue Helper boost in Daily:
     * 1st -> 40, 2nd -> 80, 3rd -> 160, ... (uncapped, overflow-safe).
     */
    fun nextClueHelperCoinCost(clueHelpersUsed: Int): Int {
        return doublingCost(PAID_CLUE_HELPER_BASE_COINS, clueHelpersUsed.coerceAtLeast(0))
    }

    /**
     * Campaign Levels independent uncapped doubling Coin costs (Coins only):
     * - Hint (Highlighter): 20 -> 40 -> 80 -> 160 -> ...
     * - Clue Helper:        40 -> 80 -> 160 -> 320 -> ...
     * - Revealer:           60 -> 120 -> 240 -> 480 -> ...
     */
    fun nextLevelsHintCoinCost(highlighterHintsUsed: Int): Int {
        return doublingCost(LEVELS_HINT_BASE_COINS, highlighterHintsUsed.coerceAtLeast(0))
    }

    fun nextLevelsClueHelperCoinCost(clueHelpersUsed: Int): Int {
        return doublingCost(LEVELS_CLUE_HELPER_BASE_COINS, clueHelpersUsed.coerceAtLeast(0))
    }

    fun nextLevelsRevealerCoinCost(revealersUsed: Int): Int {
        return doublingCost(LEVELS_REVEALER_BASE_COINS, revealersUsed.coerceAtLeast(0))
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
     * Returns the 1..7 day number for the next check-in claim.
     * Wraps to Day 1 after Day 7 or if more than 48 hours elapsed since the last claim.
     */
    fun nextCheckInDay(previousStreakDay: Int, lastClaimMs: Long, nowMs: Long): Int {
        if (lastClaimMs <= 0L) return 1
        if (nowMs - lastClaimMs > DAILY_STREAK_RESET_MS) return 1
        val next = previousStreakDay.coerceIn(0, 7) + 1
        return if (next > 7) 1 else next
    }

    fun checkInCoinsForDay(dayNumber: Int): Int {
        val idx = (dayNumber.coerceIn(1, 7)) - 1
        return DAILY_CHECKIN_COINS[idx]
    }

    fun checkInDiamondsForDay(dayNumber: Int): Int {
        return if (dayNumber == 7) DAILY_CHECKIN_DAY7_DIAMONDS else 0
    }

    /**
     * Legacy Hunt difficulty base reward across LV 0..10 (50 -> 280 coins).
     * Active Hunt mode uses [com.example.domain.engine.HuntDifficultyCatalog.calculateHuntReward].
     */
    @Deprecated("Legacy pre-redesign Hunt payout; use HuntDifficultyCatalog.calculateHuntReward.")
    @Suppress("DEPRECATION")
    fun rewardForHuntDifficulty(customLevel: Int): Int {
        val clamped = customLevel.coerceIn(0, 10)
        return (MIN_REWARD_COINS + ((MAX_REWARD_COINS - MIN_REWARD_COINS) * clamped) / 10)
            .coerceIn(MIN_REWARD_COINS, MAX_REWARD_COINS)
    }

    fun isPureRead(hintsUsed: Int, accuracyPct: Int): Boolean {
        return hintsUsed == 0 && accuracyPct >= LevelSpec.PURE_READ_ACCURACY_THRESHOLD
    }

    fun rewardMultiplier(accuracyPct: Int, hintsUsed: Int): Double {
        var mult = 1.0
        if (accuracyPct >= LevelSpec.PURE_READ_ACCURACY_THRESHOLD) mult *= 1.25
        if (hintsUsed == 0) mult *= 1.5
        return mult
    }

    fun rewardForCompletedSession(
        gameMode: GameMode,
        source: PassageSource,
        customLevel: Int,
        fullWordCount: Int = 1_000,
        hintsUsed: Int = 0,
        accuracyPct: Int = 100,
        dailyStreak: Int = 0,
        isReplayOfClearedLevel: Boolean = false
    ): Int {
        if (source == PassageSource.CUSTOM) return 0
        if (gameMode == GameMode.LEVELS) return 0 // Levels pay via LevelStarRating Option A/B mastery scaling
        val base = when (gameMode) {
            GameMode.HUNT -> rewardForHuntDifficulty(customLevel)
            GameMode.DAILY -> {
                val streakBonus = (dailyStreak.coerceAtLeast(0) * DAILY_STREAK_BONUS_PER_DAY)
                    .coerceAtMost(DAILY_STREAK_BONUS_CAP)
                DAILY_EDITION_BASE_COINS + streakBonus
            }
            GameMode.LEVELS -> return 0
        }
        return (base * rewardMultiplier(accuracyPct, hintsUsed)).roundToInt()
    }

    fun isoWeekKey(nowMs: Long): String {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US).apply {
            firstDayOfWeek = Calendar.MONDAY
            minimalDaysInFirstWeek = 4
            timeInMillis = nowMs
        }
        val week = cal.get(Calendar.WEEK_OF_YEAR)
        var year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH)
        if (month == Calendar.JANUARY && week >= 52) {
            year -= 1
        } else if (month == Calendar.DECEMBER && week == 1) {
            year += 1
        }
        return String.format(Locale.US, "%04d-W%02d", year, week)
    }
}

@androidx.compose.runtime.Immutable
data class ReadingPreferences(
    val fontSizeSp: Float = 18f,
    val customLevel: Int = 4,
    val huntMood: com.example.domain.engine.HuntMood = com.example.domain.engine.HuntMood.AUTO,
    val huntTopicTiers: Map<String, Int> = emptyMap(),
    val selectedTheme: PassageTheme = PassageTheme.MIXED,
    val displayMode: TargetDisplayMode = TargetDisplayMode.MIXED,
    val journeyLevel: Int = 1,
    val completedCampaignLevels: Set<Int> = emptySet(),
    val pureReadCampaignLevels: Set<Int> = emptySet(),
    val campaignLevelStars: Map<Int, Int> = emptyMap(),
    val campaignLevelMasteryTiers: Map<Int, com.example.domain.engine.LevelMasteryTier> = emptyMap(),
    val campaignLevelBestAccuracy: Map<Int, Int> = emptyMap(),
    val campaignLevelBestAssists: Map<Int, Int> = emptyMap(),
    val masteryDiamondLevels: Set<Int> = emptySet(),
    val campaignLevelAttempts: Map<Int, Int> = emptyMap(),
    val unlockedCampaignBatches: Int = 1,
    val coins: Int = 0,
    val diamonds: Int = 0,
    val lastDailyCoinsClaimMs: Long = 0L,
    val checkInStreakDay: Int = 0,
    val pureReadCount: Int = 0,
    val streakDays: Int = 0,
    val lastPlayedEpochDay: Long = -1L,
    val totalSolved: Int = 0,
    val dailySolvedDate: String = "",
    val dailyStreak: Int = 0,
    val dailyBestAccuracyPct: Int = 0,
    val dailyBestSeconds: Int = 0,
    val weeklyDiamondConversionsUsed: Int = 0,
    val diamondConversionWeekKey: String = "",
    val darkThemeEnabled: Boolean = false,
    val monthlyCycleNumber: Int = 1,
    val monthlyCycleStartEpochDay: Long = -1L,
    val monthlyClaimedDays: Set<Int> = emptySet(),
    val monthlyLastClaimEpochDay: Long = -1L,
    val ownedReadingThemes: Set<String> = setOf(ReadingPaperTheme.DEFAULT.id),
    val activeReadingThemeId: String = ReadingPaperTheme.DEFAULT.id,
    val ownedReadingFonts: Set<String> = setOf(ReadingFontOption.DEFAULT.id),
    val activeReadingFontId: String = ReadingFontOption.DEFAULT.id
) {
    val activeReadingTheme: ReadingPaperTheme
        get() {
            val chosen = ReadingPaperTheme.fromId(activeReadingThemeId)
            return if (chosen.isFree || chosen.id in ownedReadingThemes) chosen else ReadingPaperTheme.DEFAULT
        }

    val activeReadingFont: ReadingFontOption
        get() {
            val chosen = ReadingFontOption.fromId(activeReadingFontId)
            return if (chosen.isFree || chosen.id in ownedReadingFonts) chosen else ReadingFontOption.DEFAULT
        }

    fun isReadingThemeOwned(theme: ReadingPaperTheme): Boolean =
        theme.isFree || theme.id in ownedReadingThemes

    fun isReadingFontOwned(font: ReadingFontOption): Boolean =
        font.isFree || font.id in ownedReadingFonts

    fun monthlyCalendarState(nowMs: Long = System.currentTimeMillis()): MonthlyCalendarState =
        MonthlyCheckInSpec.resolveState(
            storedCycleNumber = monthlyCycleNumber,
            storedCycleStartEpochDay = monthlyCycleStartEpochDay,
            storedClaimedDays = monthlyClaimedDays,
            lastClaimEpochDay = monthlyLastClaimEpochDay,
            todayEpochDay = MonthlyCheckInSpec.epochDayFromMs(nowMs)
        )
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

    val pureReadsInActiveBatch: Int
        get() = pureReadCampaignLevels.count { it in activeBatchRange }

    val starsInActiveBatch: Int
        get() = com.example.domain.engine.LevelStarRating.starsInBatch(
            batchNumber = activeBatchNumber,
            storedStars = campaignLevelStars,
            completedLevels = completedCampaignLevels,
            pureReadLevels = pureReadCampaignLevels
        )

    fun bestStarsForLevel(level: Int): Int =
        com.example.domain.engine.LevelStarRating.effectiveStarsForLevel(
            levelNumber = level,
            storedStars = campaignLevelStars,
            completedLevels = completedCampaignLevels,
            pureReadLevels = pureReadCampaignLevels
        )

    fun bestMasteryTierForLevel(level: Int): com.example.domain.engine.LevelMasteryTier =
        com.example.domain.engine.LevelStarRating.effectiveMasteryTierForLevel(
            levelNumber = level,
            storedTiers = campaignLevelMasteryTiers,
            storedStars = campaignLevelStars,
            completedLevels = completedCampaignLevels,
            pureReadLevels = pureReadCampaignLevels,
            legacyMasteryDiamondLevels = masteryDiamondLevels
        )

    fun personalBestForLevel(level: Int): com.example.domain.engine.LevelPersonalBest =
        com.example.domain.engine.LevelPersonalBest(
            stars = bestStarsForLevel(level),
            masteryTier = bestMasteryTierForLevel(level),
            accuracyPct = campaignLevelBestAccuracy[level] ?: 0,
            assistsUsed = campaignLevelBestAssists[level] ?: Int.MAX_VALUE
        )

    fun hiddenTierForTopic(topicKey: String): Int {
        val explicit = huntTopicTiers[topicKey]
        return com.example.domain.engine.HuntAdaptiveEngine.clampTier(explicit ?: customLevel)
    }

    val overallHuntTier: Int
        get() = if (huntTopicTiers.isNotEmpty()) {
            com.example.domain.engine.HuntAdaptiveEngine.clampTier(
                huntTopicTiers.values.average().roundToInt()
            )
        } else {
            com.example.domain.engine.HuntAdaptiveEngine.clampTier(customLevel)
        }

    val overallHuntBadge: com.example.domain.engine.HuntMasteryBadge
        get() = com.example.domain.engine.HuntAdaptiveEngine.masteryBadgeFor(overallHuntTier)

    val nextRecommendedCampaignLevel: Int
        get() {
            val end = visibleCampaignLevelEnd
            return (1..end).firstOrNull { it !in completedCampaignLevels }
                ?: journeyLevel.coerceIn(1, end)
        }

    fun weeklyDiamondConversionsRemaining(nowMs: Long = System.currentTimeMillis()): Int {
        val currentWeek = HuntCoinEconomy.isoWeekKey(nowMs)
        val usedThisWeek = if (diamondConversionWeekKey == currentWeek) {
            weeklyDiamondConversionsUsed.coerceAtLeast(0)
        } else {
            0
        }
        return (HuntCoinEconomy.MAX_WEEKLY_DIAMOND_CONVERSIONS - usedThisWeek).coerceAtLeast(0)
    }
}
