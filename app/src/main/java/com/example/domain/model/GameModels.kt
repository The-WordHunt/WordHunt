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
    WORD_SWARM("Real Words", "Real", listOf("vocabulary", "words", "lexicon")),
    LOREM_IPSUM("Pseudo", "Pseudo", listOf("pseudo", "syllables", "latin")),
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
        const val HIGH_ACCURACY_BONUS_THRESHOLD = 90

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
            val lv4Spec = com.example.domain.engine.HuntDifficultyCatalog.specFor(
                customLevel = com.example.domain.engine.GlobalChallengeSpec.CLUE_DIFFICULTY_LEVEL,
                displayMode = TargetDisplayMode.MIXED,
                theme = PassageTheme.MIXED,
                isCustomParagraph = false
            )
            val profile = lv4Spec.difficultyProfile.copy(
                targetWordCount = com.example.domain.engine.GlobalChallengeSpec.CLUE_COUNT
            )
            return lv4Spec.copy(
                levelNumber = dayNumber,
                targetWordCount = com.example.domain.engine.GlobalChallengeSpec.CLUE_COUNT,
                maxPassageWords = com.example.domain.engine.GlobalChallengeSpec.TARGET_WORDS,
                tierName = "Global Challenge",
                difficultyProfile = profile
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

/**
 * Centralized locked tuning constants for unified PvP (1v1) & TvT (2v2) Vs-Mode.
 * Kept in sync with `firestore.rules` bounds (grace `0..15s`, rounds `0..60`, segmentIds `<= 50`,
 * per-round points `0..5000`, `onlineRewardWinsToday <= 20`).
 */
object VsModeConstants {
    const val MIN_DIFFICULTY_LEVEL = 0
    const val MAX_DIFFICULTY_LEVEL = 10

    // Mistake-to-Rival Bonus Time (self-balancing anti-spam grace window)
    const val BASE_GRACE_SECONDS = 5
    const val BONUS_SECONDS_PER_WRONG_TAP = 2
    const val MAX_COUNTED_WRONG_TAPS = 5
    const val MAX_GRACE_SECONDS = 15

    // Per-clue hard AFK auto-advance timer
    const val MAX_ROUND_SECONDS_LOW_LV = 60
    const val MAX_ROUND_SECONDS_HIGH_LV = 90

    // Per-clue scoring tuning
    const val BASE_CLUE_POINTS = 100
    const val DIFFICULTY_POINT_BONUS_PER_LEVEL = 10
    const val CLEAN_FIRST_FIND_BONUS = 20
    const val MIN_ACCURACY_FACTOR = 0.25
    const val EXTRA_ASSIST_POINT_PENALTY = 15
    const val MAX_ROUND_POINTS = 5_000

    // Assists (Diamond Sink): Revealer OFF in Vs mode; Hint & Clue Helper double in Diamonds
    const val REVEALER_ENABLED_IN_VS_MODE = false
    const val EXTRA_ASSIST_BASE_DIAMOND_COST = 1
    const val MAX_EXTRA_ASSIST_DOUBLING_EXPONENT = 10

    // Anti-farm Online reward caps & genuine-play guardrails
    const val MAX_REWARDED_WINS_PER_DAY = 5
    const val MAX_REWARDED_WINS_PER_OPPONENT_PER_DAY = 2
    const val MIN_GENUINE_PLAY_ROUNDS = 2
    const val MIN_GENUINE_PLAY_ELAPSED_MS = 15_000L

    // Separate higher Online Coins + Diamonds reward pool
    const val BASE_WIN_COINS_LV0 = 80
    const val WIN_COINS_STEP_PER_LV = 32
    const val TVT_BONUS_COINS = 20
    const val WIN_DIAMONDS_LOW_LV = 1   // LV 0..4
    const val WIN_DIAMONDS_MID_LV = 2   // LV 5..8
    const val WIN_DIAMONDS_HIGH_LV = 3  // LV 9..10
    const val DRAW_CONSOLATION_COINS_FACTOR = 0.35

    // Lean sync & passage bounds (aligned with firestore.rules)
    const val IDLE_HEARTBEAT_INTERVAL_MS = 60_000L
    const val INVITE_EXPIRY_MS = 5L * 60L * 1_000L
    const val RECONNECT_GRACE_MS = 120_000L
    const val MAX_TOTAL_ROUNDS = 60
    const val MAX_PASSAGE_SEGMENT_IDS = 50
    const val MAX_SHARED_CLUES = 60
    const val DEFAULT_TOPIC_ID = "surprise_mix"
    const val MIN_CUSTOM_WORDS = 500
    const val DEFAULT_CUSTOM_WORDS = 2_000
    const val MIN_CUSTOM_CLUES = 4
    const val MAX_CUSTOM_CLUES = 30
    const val DEFAULT_CUSTOM_CLUES = 5
    val CUSTOM_WORD_COUNT_PRESETS: List<Int> = listOf(
        500, 1_000, 2_000, 3_000, 4_000, 5_000,
        6_000, 7_000, 8_000, 9_000, 10_000, 15_000
    )
    val CUSTOM_CLUE_COUNT_PRESETS: List<Int> = listOf(4, 8, 12, 16, 20, 25, 30)
    val INDIVIDUAL_CLUE_TYPES: List<String> = listOf(
        "DIRECT",
        "SYNONYM",
        "ANTONYM",
        "DEFINITION",
        "CONTEXT",
        "BLANKS",
        "JUMBLED"
    )
    val VALID_CLUE_TYPES: Set<String> = (listOf("MIXED") + INDIVIDUAL_CLUE_TYPES).toSet()

    fun formatWordCountChipLabel(words: Int): String =
        if (words >= 6_000 && words % 1_000 == 0) "${words / 1_000}k" else words.toString()

    fun clampCustomWordCount(words: Int): Int =
        words.coerceIn(MIN_CUSTOM_WORDS, MultiplayerSpec.MAX_WORDS)

    fun clampCustomClueCount(clues: Int): Int =
        clues.coerceIn(MIN_CUSTOM_CLUES, MAX_CUSTOM_CLUES)

    fun sanitizeClueTypes(raw: List<String>?): List<String> {
        val cleaned = raw.orEmpty()
            .map { it.trim().uppercase() }
            .filter { it in VALID_CLUE_TYPES }
            .distinct()
            .take(8)
        return when {
            cleaned.isEmpty() -> listOf("MIXED")
            "MIXED" in cleaned -> listOf("MIXED")
            else -> cleaned
        }
    }

    fun formatClueTypeLabel(code: String): String = when (code.trim().uppercase()) {
        "MIXED" -> "Mixed"
        "DIRECT" -> "Direct"
        "SYNONYM" -> "Synonym"
        "ANTONYM" -> "Antonym"
        "DEFINITION" -> "Definition"
        "CONTEXT" -> "Context"
        "BLANKS" -> "Blanks"
        "JUMBLED" -> "Jumbled"
        else -> code
    }

    fun formatClueTypesSummary(types: List<String>): String {
        val safe = sanitizeClueTypes(types)
        return safe.joinToString(", ") { formatClueTypeLabel(it) }
    }

    fun clampDifficultyLevel(level: Int): Int = level.coerceIn(MIN_DIFFICULTY_LEVEL, MAX_DIFFICULTY_LEVEL)

    fun graceSecondsFor(teamWrongTaps: Int): Int =
        (BASE_GRACE_SECONDS +
            teamWrongTaps.coerceIn(0, MAX_COUNTED_WRONG_TAPS) * BONUS_SECONDS_PER_WRONG_TAP)
            .coerceIn(BASE_GRACE_SECONDS, MAX_GRACE_SECONDS)

    fun maxRoundSecondsFor(difficultyLevel: Int): Int =
        if (clampDifficultyLevel(difficultyLevel) <= 5) {
            MAX_ROUND_SECONDS_LOW_LV
        } else {
            MAX_ROUND_SECONDS_HIGH_LV
        }

    fun winCoinsFor(difficultyLevel: Int, isTvT: Boolean = false): Int {
        val lv = clampDifficultyLevel(difficultyLevel)
        return BASE_WIN_COINS_LV0 + (WIN_COINS_STEP_PER_LV * lv) + if (isTvT) TVT_BONUS_COINS else 0
    }

    fun winDiamondsFor(difficultyLevel: Int): Int {
        val lv = clampDifficultyLevel(difficultyLevel)
        return when {
            lv <= 4 -> WIN_DIAMONDS_LOW_LV
            lv <= 8 -> WIN_DIAMONDS_MID_LV
            else -> WIN_DIAMONDS_HIGH_LV
        }
    }
}

object MultiplayerSpec {
    const val MIN_WORDS = 2_000
    const val MAX_WORDS = 30_000
    const val DEFAULT_WORDS = 5_000
    val WORD_COUNT_PRESETS: List<Int> = listOf(2_000, 5_000, 10_000, 15_000, 20_000, 30_000)

    const val MIN_DIFFICULTY_LEVEL = VsModeConstants.MIN_DIFFICULTY_LEVEL
    const val MAX_DIFFICULTY_LEVEL = VsModeConstants.MAX_DIFFICULTY_LEVEL

    @Deprecated("Legacy pre-sticky-buzzer stake constant; removed in Steps 5–6.")
    const val PVP_1V1_STAKE_COINS = 0
    @Deprecated("Legacy pre-sticky-buzzer stake tiers; removed in Steps 5–6.")
    val TVT_STAKE_TIERS_COINS: List<Int> = listOf(50, 100, 200)
    const val MAX_REWARDED_FREE_DUELS_PER_DAY = VsModeConstants.MAX_REWARDED_WINS_PER_DAY

    const val INVITE_EXPIRY_MS = VsModeConstants.INVITE_EXPIRY_MS
    const val RECONNECT_GRACE_MS = VsModeConstants.RECONNECT_GRACE_MS

    fun clampWordCount(words: Int): Int = words.coerceIn(MIN_WORDS, MAX_WORDS)

    fun clampDifficultyLevel(level: Int): Int = VsModeConstants.clampDifficultyLevel(level)

    @Deprecated("Legacy pre-sticky-buzzer TvT stake validator; removed in Steps 5–6.")
    fun isValidTvTStake(stakeCoins: Int): Boolean = stakeCoins in TVT_STAKE_TIERS_COINS

    @Deprecated("Legacy pre-sticky-buzzer TvT rake helper; removed in Steps 5–6.")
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
    val coinCost: Int = 0
) {
    WARM_CREAM(id = "warm_cream", label = "Warm Cream", subtitle = "Classic paper"),
    PARCHMENT_GOLD(id = "parchment_gold", label = "Parchment Gold", subtitle = "Antique scroll"),
    VINTAGE_SEPIA(id = "vintage_sepia", label = "Vintage Sepia", subtitle = "Aged book"),
    PEACH_LINEN(id = "peach_linen", label = "Peach Linen", subtitle = "Warm apricot"),
    ROSE_QUARTZ(id = "rose_quartz", label = "Rose Quartz", subtitle = "Dusty blush"),
    SAGE_MINT(id = "sage_mint", label = "Sage Mint", subtitle = "Calm focus"),
    MATCHA_LEAF(id = "matcha_leaf", label = "Matcha Leaf", subtitle = "Earthy olive"),
    SKY_BREEZE(id = "sky_breeze", label = "Sky Breeze", subtitle = "Crisp daylight"),
    SOFT_LAVENDER(id = "soft_lavender", label = "Soft Lavender", subtitle = "Gentle tint"),
    NEWSPRINT(id = "newsprint", label = "Broadsheet", subtitle = "Matte newsprint"),
    SOLARIZED_SAND(id = "solarized_sand", label = "Solarized Sand", subtitle = "Amber eye-care"),
    MIDNIGHT_INK(id = "midnight_ink", label = "Midnight Ink", subtitle = "Night slate"),
    COFFEE_ROAST(id = "coffee_roast", label = "Espresso", subtitle = "Cozy dark roast"),
    AMOLED_BLACK(id = "amoled_black", label = "Pure OLED", subtitle = "True pitch black");

    val isFree: Boolean get() = true

    companion object {
        val DEFAULT: ReadingPaperTheme = WARM_CREAM
        fun fromId(id: String?): ReadingPaperTheme = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

enum class HighlighterColorPreset(
    val id: String,
    val label: String,
    val lightFillHex: Long,
    val darkFillHex: Long,
    val lightBorderHex: Long,
    val darkBorderHex: Long
) {
    SUN_YELLOW(
        id = "sun_yellow",
        label = "Gold",
        lightFillHex = 0xFFFFD600,
        darkFillHex = 0xFFFFC400,
        lightBorderHex = 0xFFC79100,
        darkBorderHex = 0xFFFFE57F
    ),
    TANGERINE(
        id = "tangerine",
        label = "Orange",
        lightFillHex = 0xFFFF8F00,
        darkFillHex = 0xFFFF9100,
        lightBorderHex = 0xFFC56000,
        darkBorderHex = 0xFFFFD180
    ),
    CORAL_PINK(
        id = "coral_pink",
        label = "Coral",
        lightFillHex = 0xFFFF4081,
        darkFillHex = 0xFFFF4081,
        lightBorderHex = 0xFFC51162,
        darkBorderHex = 0xFFFF80AB
    ),
    CRIMSON_RED(
        id = "crimson_red",
        label = "Red",
        lightFillHex = 0xFFFF5252,
        darkFillHex = 0xFFFF5252,
        lightBorderHex = 0xFFC50E29,
        darkBorderHex = 0xFFFF8A80
    ),
    NEON_MINT(
        id = "neon_mint",
        label = "Mint",
        lightFillHex = 0xFF00E676,
        darkFillHex = 0xFF00E676,
        lightBorderHex = 0xFF00A152,
        darkBorderHex = 0xFF69F0AE
    ),
    ELECTRIC_CYAN(
        id = "electric_cyan",
        label = "Cyan",
        lightFillHex = 0xFF00B8D4,
        darkFillHex = 0xFF18FFFF,
        lightBorderHex = 0xFF007C91,
        darkBorderHex = 0xFF84FFFF
    ),
    ROYAL_BLUE(
        id = "royal_blue",
        label = "Blue",
        lightFillHex = 0xFF448AFF,
        darkFillHex = 0xFF448AFF,
        lightBorderHex = 0xFF1565C0,
        darkBorderHex = 0xFF82B1FF
    ),
    VIOLET_GLOW(
        id = "violet_glow",
        label = "Violet",
        lightFillHex = 0xFFB388FF,
        darkFillHex = 0xFFAA00FF,
        lightBorderHex = 0xFF651FFF,
        darkBorderHex = 0xFFEA80FC
    );

    companion object {
        val DEFAULT_HINT: HighlighterColorPreset = SUN_YELLOW
        val DEFAULT_REVEALER: HighlighterColorPreset = CORAL_PINK
        fun fromId(id: String?, fallback: HighlighterColorPreset = DEFAULT_HINT): HighlighterColorPreset =
            entries.firstOrNull { it.id == id } ?: fallback
    }
}

/**
 * Device-local highlighter appearance settings for Hint (paragraph zone) and Revealer (exact word).
 * Intentionally NOT synced to Firebase cloud backup.
 */
data class HighlighterPreferences(
    val hintColorId: String = HighlighterColorPreset.DEFAULT_HINT.id,
    val hintHue: Float = DEFAULT_HINT_HUE,
    val hintTint: Float = DEFAULT_HINT_TINT,
    val hintTone: Float = 0.0f,
    val hintShade: Float = 0.0f,
    val hintIntensity: Float = DEFAULT_HINT_INTENSITY,
    val hintContrast: Float = DEFAULT_HINT_CONTRAST,
    val revealerColorId: String = HighlighterColorPreset.DEFAULT_REVEALER.id,
    val revealerHue: Float = DEFAULT_REVEALER_HUE,
    val revealerTint: Float = DEFAULT_REVEALER_TINT,
    val revealerTone: Float = 0.0f,
    val revealerShade: Float = 0.0f,
    val revealerIntensity: Float = DEFAULT_REVEALER_INTENSITY,
    val revealerContrast: Float = DEFAULT_REVEALER_CONTRAST
) {
    val hintColor: HighlighterColorPreset
        get() = HighlighterColorPreset.fromId(hintColorId, HighlighterColorPreset.DEFAULT_HINT)

    val revealerColor: HighlighterColorPreset
        get() = HighlighterColorPreset.fromId(revealerColorId, HighlighterColorPreset.DEFAULT_REVEALER)

    fun sanitized(): HighlighterPreferences = copy(
        hintColorId = hintColor.id,
        hintHue = normalizeHue(hintHue),
        hintTint = hintTint.coerceIn(0.0f, 1.0f),
        hintTone = hintTone.coerceIn(0.0f, 1.0f),
        hintShade = hintShade.coerceIn(0.0f, 1.0f),
        hintIntensity = hintIntensity.coerceIn(MIN_HINT_INTENSITY, 1.0f),
        hintContrast = hintContrast.coerceIn(0.0f, 1.0f),
        revealerColorId = revealerColor.id,
        revealerHue = normalizeHue(revealerHue),
        revealerTint = revealerTint.coerceIn(0.0f, 1.0f),
        revealerTone = revealerTone.coerceIn(0.0f, 1.0f),
        revealerShade = revealerShade.coerceIn(0.0f, 1.0f),
        revealerIntensity = revealerIntensity.coerceIn(MIN_REVEALER_INTENSITY, 1.0f),
        revealerContrast = revealerContrast.coerceIn(0.0f, 1.0f)
    )

    companion object {
        const val MIN_HINT_INTENSITY = 0.25f
        const val MIN_REVEALER_INTENSITY = 0.35f
        const val DEFAULT_HINT_HUE = 48f
        const val DEFAULT_HINT_TINT = 0.10f
        const val DEFAULT_HINT_INTENSITY = 0.72f
        const val DEFAULT_HINT_CONTRAST = 0.75f
        const val DEFAULT_REVEALER_HUE = 342f
        const val DEFAULT_REVEALER_TINT = 0.14f
        const val DEFAULT_REVEALER_INTENSITY = 0.90f
        const val DEFAULT_REVEALER_CONTRAST = 0.90f
        val DEFAULT = HighlighterPreferences()

        fun normalizeHue(hue: Float): Float {
            if (hue.isNaN() || hue.isInfinite()) return 0f
            val wrapped = hue % 360f
            return if (wrapped < 0f) wrapped + 360f else wrapped
        }

        /** Approximate HSV (hue degrees, tint = 1 - saturation) for migrating legacy preset IDs. */
        fun legacyPresetToHueTint(preset: HighlighterColorPreset): Pair<Float, Float> {
            val rgb = preset.lightFillHex.toInt()
            val r = ((rgb shr 16) and 0xFF) / 255f
            val g = ((rgb shr 8) and 0xFF) / 255f
            val b = (rgb and 0xFF) / 255f
            val max = maxOf(r, g, b)
            val min = minOf(r, g, b)
            val delta = max - min
            val hue = when {
                delta <= 0.0001f -> 0f
                max == r -> 60f * (((g - b) / delta) % 6f)
                max == g -> 60f * (((b - r) / delta) + 2f)
                else -> 60f * (((r - g) / delta) + 4f)
            }
            val saturation = if (max <= 0.0001f) 0f else delta / max
            return normalizeHue(hue) to (1f - saturation).coerceIn(0f, 1f)
        }
    }
}

enum class ReadingFontOption(
    val id: String,
    val label: String,
    val subtitle: String,
    val coinCost: Int = 0,
    val sizeScale: Float = 1.0f
) {
    JAKARTA(id = "plus_jakarta_sans", label = "Clean Sans", subtitle = "Crisp default", sizeScale = 1.0f),
    LEXEND(id = "lexend", label = "Focus Sans", subtitle = "Effortless flow", sizeScale = 0.96f),
    ATKINSON(id = "atkinson_hyperlegible", label = "Clear Print", subtitle = "Max legibility", sizeScale = 0.98f),
    NUNITO(id = "nunito", label = "Soft Round", subtitle = "Friendly curve", sizeScale = 1.02f),
    DM_SANS(id = "dm_sans", label = "Modern Sans", subtitle = "Tight editorial", sizeScale = 1.0f),
    LORA(id = "lora", label = "Book Serif", subtitle = "Warm literary", sizeScale = 0.99f),
    LITERATA(id = "literata", label = "E-Reader", subtitle = "Novel standard", sizeScale = 0.98f),
    MERRIWEATHER(id = "merriweather", label = "Classic Press", subtitle = "Newspaper feel", sizeScale = 0.92f),
    CORMORANT(id = "cormorant_garamond", label = "Royal Serif", subtitle = "Fine elegance", sizeScale = 1.08f),
    PLAYFAIR(id = "playfair_display", label = "Editorial", subtitle = "High contrast", sizeScale = 1.0f),
    JETBRAINS_MONO(id = "jetbrains_mono", label = "Code Mono", subtitle = "Fixed-width", sizeScale = 0.90f),
    SPACE_MONO(id = "space_mono", label = "Typewriter", subtitle = "Retro drafting", sizeScale = 0.89f),
    PATRICK_HAND(id = "patrick_hand", label = "Ink Pen", subtitle = "Neat notebook", sizeScale = 1.08f),
    CAVEAT(id = "caveat", label = "Handwritten", subtitle = "Journal script", sizeScale = 1.18f);

    val isFree: Boolean get() = true

    companion object {
        val DEFAULT: ReadingFontOption = JAKARTA
        fun fromId(id: String?): ReadingFontOption = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/**
 * Bundled in-app profile avatar catalog (zero Firebase Storage uploads).
 * All IDs strictly satisfy Firestore rule regex `^[a-z0-9_]{1,40}$`.
 */
data class AvatarOption(
    val id: String,
    val label: String,
    val accentHex: Long,
    val bgTintHex: Long
)

object AvatarCatalog {
    const val DEFAULT_ID: String = "avatar_cat_neutral"
    const val DEFAULT_RANK_TIER: String = "Novice"
    const val MAX_DISPLAY_NAME_LENGTH: Int = 24
    const val MAX_RANK_TIER_LENGTH: Int = 32
    const val MAX_ONLINE_REWARD_WINS_PER_DAY: Int = 20
    const val MAX_ONLINE_REWARD_OPPONENTS: Int = 50

    private val VALID_ID_REGEX = Regex("^[a-z0-9_]{1,40}$")

    val ALL: List<AvatarOption> = listOf(
        AvatarOption(id = "avatar_cat_neutral", label = "Classic Cat", accentHex = 0xFF3E5F8AL, bgTintHex = 0xFFD7E6F9L),
        // 10 core showcase avatars matching the pastel circular badge sheet
        AvatarOption(id = "avatar_consultant", label = "Consultant", accentHex = 0xFF45505CL, bgTintHex = 0xFFA2BDCDL),
        AvatarOption(id = "avatar_doctor", label = "Doctor", accentHex = 0xFF4D7C5DL, bgTintHex = 0xFFB4C7A9L),
        AvatarOption(id = "avatar_gamer", label = "Gamer", accentHex = 0xFFB8533DL, bgTintHex = 0xFFE6A791L),
        AvatarOption(id = "avatar_chef", label = "Chef", accentHex = 0xFF6F5580L, bgTintHex = 0xFFC2B3CAL),
        AvatarOption(id = "avatar_teacher", label = "Professor", accentHex = 0xFF8C6526L, bgTintHex = 0xFFE8C581L),
        AvatarOption(id = "avatar_scientist", label = "Scientist", accentHex = 0xFFB35D3EL, bgTintHex = 0xFFF5CCB6L),
        AvatarOption(id = "avatar_civil_engineer", label = "Civil Eng", accentHex = 0xFFB86E24L, bgTintHex = 0xFFF0B885L),
        AvatarOption(id = "avatar_animator", label = "Illustrator", accentHex = 0xFF356B66L, bgTintHex = 0xFFA2C6C2L),
        AvatarOption(id = "avatar_astronaut", label = "Astronaut", accentHex = 0xFF525285L, bgTintHex = 0xFFB7B7CFL),
        AvatarOption(id = "avatar_customer_support", label = "Support", accentHex = 0xFF3D6A80L, bgTintHex = 0xFFCADBE3L),
        // Remaining 45 requested professions
        AvatarOption(id = "avatar_software_engineer", label = "Dev", accentHex = 0xFF3B5978L, bgTintHex = 0xFFB8CBE0L),
        AvatarOption(id = "avatar_data_scientist", label = "Data Sci", accentHex = 0xFF356670L, bgTintHex = 0xFFBDD3D8L),
        AvatarOption(id = "avatar_product_manager", label = "PM", accentHex = 0xFF6B5080L, bgTintHex = 0xFFD4C6DFL),
        AvatarOption(id = "avatar_ui_ux_designer", label = "UI/UX", accentHex = 0xFFBA5641L, bgTintHex = 0xFFF2C6BAL),
        AvatarOption(id = "avatar_accountant", label = "CA / Acct", accentHex = 0xFF3D6648L, bgTintHex = 0xFFC4D6C8L),
        AvatarOption(id = "avatar_lawyer", label = "Lawyer", accentHex = 0xFF5C4738L, bgTintHex = 0xFFCFC2B4L),
        AvatarOption(id = "avatar_hr_manager", label = "HR Mgr", accentHex = 0xFF9C4E5DL, bgTintHex = 0xFFE8C6CCL),
        AvatarOption(id = "avatar_entrepreneur", label = "Founder", accentHex = 0xFFA86D24L, bgTintHex = 0xFFF0D8B4L),
        AvatarOption(id = "avatar_banker", label = "Banker", accentHex = 0xFF2E5E4FL, bgTintHex = 0xFFBDD4CCL),
        AvatarOption(id = "avatar_surgeon", label = "Surgeon", accentHex = 0xFF2E7585L, bgTintHex = 0xFFB8D9DEL),
        AvatarOption(id = "avatar_nurse", label = "Nurse", accentHex = 0xFFB84747L, bgTintHex = 0xFFCCE3EDL),
        AvatarOption(id = "avatar_pharmacist", label = "Pharma", accentHex = 0xFF3E7A4AL, bgTintHex = 0xFFC6DFC8L),
        AvatarOption(id = "avatar_dentist", label = "Dentist", accentHex = 0xFF2B7A8CL, bgTintHex = 0xFFC2E3E8L),
        AvatarOption(id = "avatar_lab_technician", label = "Lab Tech", accentHex = 0xFF2E7860L, bgTintHex = 0xFFBFE0D4L),
        AvatarOption(id = "avatar_psychologist", label = "Therapist", accentHex = 0xFF8C5D4BL, bgTintHex = 0xFFE4CFC5L),
        AvatarOption(id = "avatar_veterinarian", label = "Vet", accentHex = 0xFF517A30L, bgTintHex = 0xFFCFE0BAL),
        AvatarOption(id = "avatar_nutritionist", label = "Dietitian", accentHex = 0xFF487A35L, bgTintHex = 0xFFC8DFB8L),
        AvatarOption(id = "avatar_electrician", label = "Electric", accentHex = 0xFFB3801AL, bgTintHex = 0xFFF5DFADL),
        AvatarOption(id = "avatar_mechanic", label = "Mechanic", accentHex = 0xFF3D556BL, bgTintHex = 0xFFC5CFD6L),
        AvatarOption(id = "avatar_architect", label = "Architect", accentHex = 0xFF59534CL, bgTintHex = 0xFFD1CECAL),
        AvatarOption(id = "avatar_construction_worker", label = "Builder", accentHex = 0xFFB85E1EL, bgTintHex = 0xFFF2C69FL),
        AvatarOption(id = "avatar_pilot", label = "Pilot", accentHex = 0xFF24344DL, bgTintHex = 0xFFB8C7D9L),
        AvatarOption(id = "avatar_train_driver", label = "Loco Pilot", accentHex = 0xFF344C63L, bgTintHex = 0xFFBFCFD9L),
        AvatarOption(id = "avatar_firefighter", label = "Firefight", accentHex = 0xFFB3372CL, bgTintHex = 0xFFEDB8ADL),
        AvatarOption(id = "avatar_police_officer", label = "Officer", accentHex = 0xFF2B4570L, bgTintHex = 0xFFB6C9E0L),
        AvatarOption(id = "avatar_farmer", label = "Farmer", accentHex = 0xFF6B8035L, bgTintHex = 0xFFD4DFB4L),
        AvatarOption(id = "avatar_student", label = "Student", accentHex = 0xFF4F3F5CL, bgTintHex = 0xFFD6C5DEL),
        AvatarOption(id = "avatar_journalist", label = "Reporter", accentHex = 0xFF6B573EL, bgTintHex = 0xFFE3D6C3L),
        AvatarOption(id = "avatar_writer", label = "Author", accentHex = 0xFF5C6345L, bgTintHex = 0xFFDCD8C5L),
        AvatarOption(id = "avatar_graphic_designer", label = "Designer", accentHex = 0xFF724C80L, bgTintHex = 0xFFDAC6E0L),
        AvatarOption(id = "avatar_photographer", label = "Photo", accentHex = 0xFF3D5944L, bgTintHex = 0xFFC5D4C8L),
        AvatarOption(id = "avatar_filmmaker", label = "Film", accentHex = 0xFF3E3E4AL, bgTintHex = 0xFFCFCFD6L),
        AvatarOption(id = "avatar_musician", label = "Musician", accentHex = 0xFF8F3D4BL, bgTintHex = 0xFFE8BFC6L),
        AvatarOption(id = "avatar_delivery_partner", label = "Delivery", accentHex = 0xFFB35E24L, bgTintHex = 0xFFF2CEAEL),
        AvatarOption(id = "avatar_shopkeeper", label = "Merchant", accentHex = 0xFF436B4DL, bgTintHex = 0xFFD6E3CEL),
        AvatarOption(id = "avatar_librarian", label = "Librarian", accentHex = 0xFF73464CL, bgTintHex = 0xFFDFC6C9L),
        AvatarOption(id = "avatar_event_planner", label = "Events", accentHex = 0xFF824F7AL, bgTintHex = 0xFFE3CBE0L),
        AvatarOption(id = "avatar_athlete", label = "Athlete", accentHex = 0xFF346499L, bgTintHex = 0xFFBBD3EDL),
        AvatarOption(id = "avatar_fitness_coach", label = "Coach", accentHex = 0xFF2D5C53L, bgTintHex = 0xFFB9DBD4L),
        AvatarOption(id = "avatar_tour_guide", label = "Guide", accentHex = 0xFF6B5E3AL, bgTintHex = 0xFFE6DEC3L),
        AvatarOption(id = "avatar_social_worker", label = "Care", accentHex = 0xFF427A66L, bgTintHex = 0xFFC7E0D6L),
        AvatarOption(id = "avatar_gardener", label = "Gardener", accentHex = 0xFF4A7A3AL, bgTintHex = 0xFFCCE0BDL),
        AvatarOption(id = "avatar_reader", label = "Bookworm", accentHex = 0xFF8A5636L, bgTintHex = 0xFFE8D5BCL),
        AvatarOption(id = "avatar_traveler", label = "Traveler", accentHex = 0xFF9C6724L, bgTintHex = 0xFFD4DFC7L),
        AvatarOption(id = "avatar_diy_maker", label = "DIY Maker", accentHex = 0xFF8F5A2EL, bgTintHex = 0xFFE8D2B5L)
    )

    // Backward-compatible legacy animal IDs retained for pre-existing Firestore profiles & tests.
    private val LEGACY: List<AvatarOption> = listOf(
        AvatarOption(id = "avatar_owl", label = "Wise Owl", accentHex = 0xFFD97706L, bgTintHex = 0xFFFFF1D6L),
        AvatarOption(id = "avatar_fox", label = "Swift Fox", accentHex = 0xFFEA580CL, bgTintHex = 0xFFFFE8DBL),
        AvatarOption(id = "avatar_cat", label = "Cozy Cat", accentHex = 0xFF475569L, bgTintHex = 0xFFE6EAFAL),
        AvatarOption(id = "avatar_bear", label = "Book Bear", accentHex = 0xFFB45309L, bgTintHex = 0xFFFDECC8L),
        AvatarOption(id = "avatar_rabbit", label = "Ink Rabbit", accentHex = 0xFFEC4899L, bgTintHex = 0xFFE3F2E8L),
        AvatarOption(id = "avatar_bird", label = "Quill Jay", accentHex = 0xFF0284C7L, bgTintHex = 0xFFDFF2FEL),
        AvatarOption(id = "avatar_turtle", label = "Sage Turtle", accentHex = 0xFF059669L, bgTintHex = 0xFFECFDF5L),
        AvatarOption(id = "avatar_panda", label = "Calm Panda", accentHex = 0xFF1E293BL, bgTintHex = 0xFFECFEFFL)
    )

    private val BY_ID: Map<String, AvatarOption> = ALL.associateBy { it.id }
    private val ALL_KNOWN_BY_ID: Map<String, AvatarOption> = (ALL + LEGACY).associateBy { it.id }

    fun sanitizeId(raw: String?): String {
        val candidate = raw?.trim()?.lowercase().orEmpty()
        return if (candidate in ALL_KNOWN_BY_ID && VALID_ID_REGEX.matches(candidate)) candidate else DEFAULT_ID
    }

    fun fromId(raw: String?): AvatarOption = ALL_KNOWN_BY_ID[sanitizeId(raw)] ?: BY_ID[DEFAULT_ID] ?: ALL.first()

    fun sanitizeDisplayName(raw: String?): String =
        raw?.trim()?.replace(Regex("\\s+"), " ")?.take(MAX_DISPLAY_NAME_LENGTH).orEmpty()

    fun sanitizeRankTier(raw: String?): String =
        raw?.trim()?.ifBlank { DEFAULT_RANK_TIER }?.take(MAX_RANK_TIER_LENGTH) ?: DEFAULT_RANK_TIER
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
    const val MAX_AD_RECOVERIES_PER_DAY = 3
    const val MAX_AD_RECOVERIES_PER_CYCLE = 15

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

    fun evaluateAdRecoveryEligibility(
        storedDateKey: String,
        currentLocalDateKey: String,
        storedTodayCount: Int,
        storedCycleCount: Int,
        cycleRolledOver: Boolean = false
    ): MonthlyAdRecoveryStatus {
        val safeCycleUsed = if (cycleRolledOver) 0 else storedCycleCount.coerceIn(0, MAX_AD_RECOVERIES_PER_CYCLE)
        val safeTodayUsed = if (storedDateKey == currentLocalDateKey) {
            storedTodayCount.coerceIn(0, MAX_AD_RECOVERIES_PER_DAY)
        } else {
            0
        }
        val cycleRemaining = (MAX_AD_RECOVERIES_PER_CYCLE - safeCycleUsed).coerceAtLeast(0)
        val todayRemaining = (MAX_AD_RECOVERIES_PER_DAY - safeTodayUsed).coerceAtLeast(0)
        val canRecover = cycleRemaining > 0 && todayRemaining > 0
        val blockReason = when {
            cycleRemaining <= 0 -> "Cycle cap reached (${MAX_AD_RECOVERIES_PER_CYCLE}/${MAX_AD_RECOVERIES_PER_CYCLE} ad recoveries used)."
            todayRemaining <= 0 -> "Daily cap reached (${MAX_AD_RECOVERIES_PER_DAY}/${MAX_AD_RECOVERIES_PER_DAY} ads used today). Come back tomorrow!"
            else -> null
        }
        return MonthlyAdRecoveryStatus(
            todayUsed = safeTodayUsed,
            todayRemaining = todayRemaining,
            dailyCap = MAX_AD_RECOVERIES_PER_DAY,
            cycleUsed = safeCycleUsed,
            cycleRemaining = cycleRemaining,
            cycleCap = MAX_AD_RECOVERIES_PER_CYCLE,
            canRecover = canRecover,
            blockReason = blockReason
        )
    }
}

data class MonthlyAdRecoveryStatus(
    val todayUsed: Int = 0,
    val todayRemaining: Int = MonthlyCheckInSpec.MAX_AD_RECOVERIES_PER_DAY,
    val dailyCap: Int = MonthlyCheckInSpec.MAX_AD_RECOVERIES_PER_DAY,
    val cycleUsed: Int = 0,
    val cycleRemaining: Int = MonthlyCheckInSpec.MAX_AD_RECOVERIES_PER_CYCLE,
    val cycleCap: Int = MonthlyCheckInSpec.MAX_AD_RECOVERIES_PER_CYCLE,
    val canRecover: Boolean = true,
    val blockReason: String? = null
)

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

    const val FULL_BATCH_CLEAR_DIAMONDS = 5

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

    fun rewardMultiplier(accuracyPct: Int, hintsUsed: Int): Double {
        var mult = 1.0
        if (accuracyPct >= LevelSpec.HIGH_ACCURACY_BONUS_THRESHOLD) mult *= 1.25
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
    val streakDays: Int = 0,
    val lastPlayedEpochDay: Long = -1L,
    val totalSolved: Int = 0,
    val dailySolvedDate: String = "",
    val dailyStreak: Int = 0,
    val dailyBestAccuracyPct: Int = 0,
    val dailyBestSeconds: Int = 0,
    // Retained solely for backward-compatible DataStore/Firestore schema reads (DiamondBundle purchases are uncapped).
    val weeklyDiamondConversionsUsed: Int = 0,
    val diamondConversionWeekKey: String = "",
    val darkThemeEnabled: Boolean = false,
    val monthlyCycleNumber: Int = 1,
    val monthlyCycleStartEpochDay: Long = -1L,
    val monthlyClaimedDays: Set<Int> = emptySet(),
    val monthlyLastClaimEpochDay: Long = -1L,
    val monthlyAdRecoveryDate: String = "",
    val monthlyAdRecoveryTodayCount: Int = 0,
    val monthlyAdRecoveryCycleCount: Int = 0,
    val ownedReadingThemes: Set<String> = setOf(ReadingPaperTheme.DEFAULT.id),
    val activeReadingThemeId: String = ReadingPaperTheme.DEFAULT.id,
    val ownedReadingFonts: Set<String> = setOf(ReadingFontOption.DEFAULT.id),
    val activeReadingFontId: String = ReadingFontOption.DEFAULT.id,
    val highlighterPreferences: HighlighterPreferences = HighlighterPreferences.DEFAULT,
    val displayName: String = "",
    val avatarId: String = AvatarCatalog.DEFAULT_ID,
    val rankTier: String = AvatarCatalog.DEFAULT_RANK_TIER,
    val onlinePoints: Int = 0,
    val wins: Int = 0,
    val losses: Int = 0,
    val draws: Int = 0,
    val onlineRewardDate: String = "",
    val onlineRewardWinsToday: Int = 0,
    val onlineRewardOpponentsToday: Map<String, Int> = emptyMap(),
    val globalChallengeDate: String = "",
    val globalChallengeAttempts: Int = 0,
    val globalChallengeCompleted: Boolean = false,
    val globalChallengeBestScore: Int = 0
) {
    val activeReadingTheme: ReadingPaperTheme
        get() = ReadingPaperTheme.fromId(activeReadingThemeId)

    val activeReadingFont: ReadingFontOption
        get() = ReadingFontOption.fromId(activeReadingFontId)

    fun isReadingThemeOwned(theme: ReadingPaperTheme): Boolean = true

    fun isReadingFontOwned(font: ReadingFontOption): Boolean = true

    fun monthlyCalendarState(nowMs: Long = System.currentTimeMillis()): MonthlyCalendarState =
        MonthlyCheckInSpec.resolveState(
            storedCycleNumber = monthlyCycleNumber,
            storedCycleStartEpochDay = monthlyCycleStartEpochDay,
            storedClaimedDays = monthlyClaimedDays,
            lastClaimEpochDay = monthlyLastClaimEpochDay,
            todayEpochDay = MonthlyCheckInSpec.epochDayFromMs(nowMs)
        )

    fun monthlyAdRecoveryStatus(
        nowMs: Long = System.currentTimeMillis(),
        currentLocalDateKey: String = com.example.domain.engine.GlobalChallengeSpec.localDateKey(nowMs)
    ): MonthlyAdRecoveryStatus {
        val resolved = monthlyCalendarState(nowMs)
        return MonthlyCheckInSpec.evaluateAdRecoveryEligibility(
            storedDateKey = monthlyAdRecoveryDate,
            currentLocalDateKey = currentLocalDateKey,
            storedTodayCount = monthlyAdRecoveryTodayCount,
            storedCycleCount = monthlyAdRecoveryCycleCount,
            cycleRolledOver = resolved.cycleNumber > monthlyCycleNumber
        )
    }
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

    val starsInActiveBatch: Int
        get() = com.example.domain.engine.LevelStarRating.starsInBatch(
            batchNumber = activeBatchNumber,
            storedStars = campaignLevelStars,
            completedLevels = completedCampaignLevels
        )

    fun bestStarsForLevel(level: Int): Int =
        com.example.domain.engine.LevelStarRating.effectiveStarsForLevel(
            levelNumber = level,
            storedStars = campaignLevelStars,
            completedLevels = completedCampaignLevels
        )

    fun bestMasteryTierForLevel(level: Int): com.example.domain.engine.LevelMasteryTier =
        com.example.domain.engine.LevelStarRating.effectiveMasteryTierForLevel(
            levelNumber = level,
            storedTiers = campaignLevelMasteryTiers,
            storedStars = campaignLevelStars,
            completedLevels = completedCampaignLevels,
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
}
