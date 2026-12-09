package com.example.domain.model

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
    GIBBERISH("Lorem Scramble", "Lorem", listOf("lorem", "scramble", "gibberish"))
}

enum class PassageFontOption(
    val label: String,
    val subtitle: String
) {
    FREDOKA("Fredoka", "Playful Rounded"),
    LORA("Lora", "Editorial Serif"),
    CAVEAT("Caveat", "Handwritten")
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

data class LevelSpec(
    val levelNumber: Int,
    val targetWordCount: Int,
    val minWordLength: Int,
    val maxPassageWords: Int,
    val allowedClueKinds: List<WordClueKind>,
    val tierName: String,
    val isSimpleLanguagePreferred: Boolean
) {
    companion object {
        fun forJourneyLevel(level: Int): LevelSpec {
            val safeLevel = level.coerceAtLeast(1)
            return when {
                safeLevel <= 10 -> LevelSpec(
                    levelNumber = safeLevel,
                    targetWordCount = 4,
                    minWordLength = 5,
                    maxPassageWords = 320,
                    allowedClueKinds = listOf(WordClueKind.DIRECT, WordClueKind.DIRECT, WordClueKind.BLANKS),
                    tierName = "Warmup",
                    isSimpleLanguagePreferred = true
                )
                safeLevel <= 30 -> LevelSpec(
                    levelNumber = safeLevel,
                    targetWordCount = 5,
                    minWordLength = 5,
                    maxPassageWords = 380,
                    allowedClueKinds = listOf(
                        WordClueKind.DIRECT,
                        WordClueKind.BLANKS,
                        WordClueKind.JUMBLED,
                        WordClueKind.SYNONYM
                    ),
                    tierName = "Explorer",
                    isSimpleLanguagePreferred = safeLevel <= 18
                )
                safeLevel <= 100 -> LevelSpec(
                    levelNumber = safeLevel,
                    targetWordCount = 6,
                    minWordLength = 5,
                    maxPassageWords = 460,
                    allowedClueKinds = listOf(
                        WordClueKind.DIRECT,
                        WordClueKind.JUMBLED,
                        WordClueKind.BLANKS,
                        WordClueKind.SYNONYM,
                        WordClueKind.DEFINITION,
                        WordClueKind.RHYME
                    ),
                    tierName = "Reader",
                    isSimpleLanguagePreferred = false
                )
                safeLevel <= 250 -> LevelSpec(
                    levelNumber = safeLevel,
                    targetWordCount = 8,
                    minWordLength = 6,
                    maxPassageWords = 540,
                    allowedClueKinds = listOf(
                        WordClueKind.JUMBLED,
                        WordClueKind.SYNONYM,
                        WordClueKind.ANTONYM,
                        WordClueKind.DEFINITION,
                        WordClueKind.RHYME,
                        WordClueKind.BLANKS
                    ),
                    tierName = "Scholar",
                    isSimpleLanguagePreferred = false
                )
                else -> LevelSpec(
                    levelNumber = safeLevel,
                    targetWordCount = 10,
                    minWordLength = 6,
                    maxPassageWords = 650,
                    allowedClueKinds = listOf(
                        WordClueKind.SYNONYM,
                        WordClueKind.ANTONYM,
                        WordClueKind.DEFINITION,
                        WordClueKind.JUMBLED,
                        WordClueKind.RHYME,
                        WordClueKind.CONTEXT
                    ),
                    tierName = "Grandmaster",
                    isSimpleLanguagePreferred = false
                )
            }
        }

        fun forCustomDifficulty(customLevel: Int, displayMode: TargetDisplayMode): LevelSpec {
            val lvl = customLevel.coerceIn(1, 10)
            val wordCount = when {
                lvl <= 2 -> 4
                lvl <= 4 -> 5
                lvl <= 6 -> 6
                lvl <= 8 -> 8
                else -> 10
            }
            val maxPassageWords = when {
                lvl <= 2 -> 320
                lvl <= 5 -> 440
                lvl <= 8 -> 540
                else -> 650
            }
            val minLen = if (lvl >= 7) 6 else 5
            val allowedKinds = when (displayMode) {
                TargetDisplayMode.MIXED -> when {
                    lvl <= 2 -> listOf(WordClueKind.DIRECT, WordClueKind.BLANKS)
                    lvl <= 5 -> listOf(WordClueKind.DIRECT, WordClueKind.JUMBLED, WordClueKind.SYNONYM, WordClueKind.BLANKS)
                    lvl <= 8 -> listOf(WordClueKind.JUMBLED, WordClueKind.SYNONYM, WordClueKind.ANTONYM, WordClueKind.DEFINITION, WordClueKind.RHYME)
                    else -> listOf(WordClueKind.SYNONYM, WordClueKind.ANTONYM, WordClueKind.DEFINITION, WordClueKind.JUMBLED, WordClueKind.CONTEXT)
                }
                TargetDisplayMode.DIRECT -> listOf(WordClueKind.DIRECT)
                TargetDisplayMode.JUMBLED -> listOf(WordClueKind.JUMBLED)
                TargetDisplayMode.BLANKS -> listOf(WordClueKind.BLANKS)
                TargetDisplayMode.SYNONYM -> listOf(WordClueKind.SYNONYM)
                TargetDisplayMode.ANTONYM -> listOf(WordClueKind.ANTONYM)
                TargetDisplayMode.DEFINITION -> listOf(WordClueKind.DEFINITION)
            }
            val tier = when {
                lvl <= 2 -> "Casual"
                lvl <= 5 -> "Standard"
                lvl <= 8 -> "Scholar"
                else -> "Master"
            }
            return LevelSpec(
                levelNumber = lvl,
                targetWordCount = wordCount,
                minWordLength = minLen,
                maxPassageWords = maxPassageWords,
                allowedClueKinds = allowedKinds,
                tierName = tier,
                isSimpleLanguagePreferred = lvl <= 2
            )
        }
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
    val fullWordCount: Int,
    val visibleWordCount: Int
)

data class ReadingPreferences(
    val fontSizeSp: Float = 18f,
    val fontOption: PassageFontOption = PassageFontOption.LORA,
    val customLevel: Int = 4,
    val selectedTheme: PassageTheme = PassageTheme.MIXED,
    val displayMode: TargetDisplayMode = TargetDisplayMode.MIXED,
    val journeyLevel: Int = 1,
    val streakDays: Int = 0,
    val lastPlayedEpochDay: Long = -1L,
    val totalSolved: Int = 0
)
