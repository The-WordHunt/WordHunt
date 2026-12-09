package com.example.domain.model

enum class PassageSource(
    val label: String,
    val badge: String,
    val description: String
) {
    CURATED("Curated", "Library", "Handpicked stories, novels, news & essays"),
    WIKIPEDIA("Wikipedia", "Wiki", "Full-length encyclopedia articles by topic or random"),
    LITERATURE("Novels", "Classic", "Public-domain literature excerpts via Gutendex"),
    RESEARCH("Research", "arXiv", "Real scientific paper abstracts across disciplines"),
    NEWS("Newsroom", "Wikinews", "Open-licensed news & current affairs dispatches"),
    CUSTOM("Your Text", "Custom", "Turn any pasted article, story, or notes into a puzzle")
}

enum class Difficulty(val label: String, val targetCount: Int, val minWordLength: Int) {
    EASY("Casual", 5, 5),
    STANDARD("Editorial", 7, 5),
    SCHOLAR("Scholar", 10, 6)
}

enum class TargetDisplayMode(val label: String, val subtitle: String) {
    DIRECT("Direct Words", "Spot the exact words shown above"),
    BLANKS("Missing Letters", "Decode masked letters inside the text"),
    CLUES("Context Clues", "Use crossword-style hints to hunt words")
}

enum class ShrinkLevel(val label: String) {
    FULL("Full Passage"),
    CONDENSED("Condensed"),
    FOCUSED("Focused")
}

data class PassageDocument(
    val id: String,
    val title: String,
    val subtitle: String,
    val source: PassageSource,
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
    val contextClue: String,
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
    val difficulty: Difficulty = Difficulty.STANDARD,
    val displayMode: TargetDisplayMode = TargetDisplayMode.DIRECT,
    val fullWordCount: Int,
    val visibleWordCount: Int
)

data class ReadingPreferences(
    val fontSizeSp: Float = 18f,
    val useSerif: Boolean = true,
    val difficulty: Difficulty = Difficulty.STANDARD,
    val displayMode: TargetDisplayMode = TargetDisplayMode.DIRECT
)
