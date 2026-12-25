package com.example.domain.engine

import com.example.domain.model.PassageTheme
import com.example.domain.model.PuzzleSession
import com.example.domain.model.TargetWord
import com.example.domain.model.WordClueKind

/**
 * Assist types supported in Hunt mode free quotas (and future rewarded Ad hook).
 */
enum class HuntAssistKind {
    HINT,
    CLUE_HELPER,
    REVEALER
}

/**
 * Pure-Kotlin progressive clue booster for the distinct Clue Helper assist.
 * Works deterministically across Meaningful Words, Topics, Lorem Ipsum, Gibberish,
 * Custom pasted paragraphs, and Campaign Levels without giving away the full answer.
 */
object ClueHelperEngine {

    /**
     * Only unfound, non-DIRECT clues that have not already been solved by Clue Helper are eligible.
     */
    fun isEligibleTarget(target: TargetWord, revealedIds: Set<String>): Boolean =
        !target.found && target.clueKind != WordClueKind.DIRECT && target.id !in revealedIds

    /**
     * Solved word text displayed when a player taps a clue in Clue Helper selection mode.
     */
    fun buildSolvedClueText(target: TargetWord): String = target.word.trim().uppercase()

    /**
     * Builds a short, fair, progressive clue boost string for [target] inside [session].
     * Always deterministic for the same target so resumed Hunt checkpoints display the exact same boost.
     */
    fun buildBoostHint(
        target: TargetWord,
        session: PuzzleSession
    ): String {
        val clean = target.word.trim()
        val len = clean.length
        if (len == 0) return "Look closely at the passage."

        val isSynthetic = session.document.theme == PassageTheme.LOREM_IPSUM ||
            session.document.theme == PassageTheme.GIBBERISH

        val pattern = buildProgressivePattern(clean, target.clueKind, isSynthetic)
        val contextSnippet = buildSafeContextSnippet(target, session)

        return if (isSynthetic) {
            if (contextSnippet != null) {
                "$pattern · $len letters · \"$contextSnippet\""
            } else {
                "$pattern · $len letters"
            }
        } else {
            when (target.clueKind) {
                WordClueKind.DIRECT -> {
                    if (contextSnippet != null) {
                        "$pattern · $len letters · \"$contextSnippet\""
                    } else {
                        "Starts with \"${clean.first().uppercaseChar()}\" · $pattern · $len letters"
                    }
                }
                WordClueKind.CONTEXT -> {
                    "Starts with \"${clean.first().uppercaseChar()}\" · $pattern · $len letters"
                }
                WordClueKind.JUMBLED -> {
                    val prefix = if (len >= 5) clean.take(2).uppercase() else clean.take(1).uppercase()
                    "Starts with \"$prefix…\" · $pattern · $len letters"
                }
                WordClueKind.BLANKS -> {
                    if (contextSnippet != null) {
                        "$pattern · $len letters · \"$contextSnippet\""
                    } else {
                        "$pattern · $len letters"
                    }
                }
                WordClueKind.SYNONYM,
                WordClueKind.ANTONYM,
                WordClueKind.DEFINITION,
                WordClueKind.RHYME -> {
                    if (contextSnippet != null) {
                        "$pattern · $len letters · \"$contextSnippet\""
                    } else {
                        "Starts with \"${clean.first().uppercaseChar()}\" · $pattern · $len letters"
                    }
                }
            }
        }
    }

    private fun buildProgressivePattern(
        word: String,
        clueKind: WordClueKind,
        isSynthetic: Boolean
    ): String {
        val upper = word.uppercase()
        val len = upper.length
        if (len <= 2) {
            return "${upper.first()} _"
        }

        // Reveal first letter + last letter (if len >= 4), and for longer words one extra interior anchor.
        val revealedIndices = LinkedHashSet<Int>()
        revealedIndices.add(0)
        if (isSynthetic && len >= 5) {
            revealedIndices.add(1)
        } else if (clueKind == WordClueKind.BLANKS && len >= 5) {
            revealedIndices.add(len / 2)
        } else if (clueKind == WordClueKind.JUMBLED && len >= 5) {
            revealedIndices.add(1)
        }
        if (len >= 4) {
            revealedIndices.add(len - 1)
        }
        if (len >= 8 && revealedIndices.size < 4) {
            revealedIndices.add(len / 2)
        }

        return upper.indices.joinToString(" ") { idx ->
            if (idx in revealedIndices) upper[idx].toString() else "_"
        }
    }

    private fun buildSafeContextSnippet(
        target: TargetWord,
        session: PuzzleSession
    ): String? {
        val sentence = session.visibleSentences.firstOrNull { it.index in target.sentenceIndices }
            ?: session.visibleSentences.firstOrNull { sent ->
                sent.tokens.any { tok ->
                    tok.isWord && PuzzleGenerator.matchesTarget(target.normalizedWord, tok.normalizedWord)
                }
            }
            ?: return null

        val words = sentence.tokens.filter { it.isWord }
        val matchIdx = words.indexOfFirst {
            PuzzleGenerator.matchesTarget(target.normalizedWord, it.normalizedWord)
        }
        if (matchIdx < 0) return null

        val start = (matchIdx - 2).coerceAtLeast(0)
        val end = (matchIdx + 2).coerceAtMost(words.lastIndex)
        if (start == end) return null

        val parts = (start..end).map { i ->
            if (i == matchIdx) "____" else words[i].text
        }
        val prefix = if (start > 0) "…" else ""
        val suffix = if (end < words.lastIndex) "…" else ""
        return "$prefix${parts.joinToString(" ")}$suffix"
    }
}
