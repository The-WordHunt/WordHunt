package com.example.domain.engine

import com.example.domain.model.PuzzleSession
import com.example.domain.model.SentenceChunk
import com.example.domain.model.ShrinkLevel
import com.example.domain.model.TargetWord

object SmartShrinkEngine {

    /**
     * Condenses a full-length passage while guaranteeing that every remaining
     * unfound target word stays inside the visible sentences.
     */
    fun applyNextShrink(session: PuzzleSession): PuzzleSession {
        val nextLevel = when (session.shrinkLevel) {
            ShrinkLevel.FULL -> {
                val condensed = buildVisibleSentences(session.allSentences, session.targetWords, ShrinkLevel.CONDENSED)
                // If condensed didn't remove any sentences (short text), jump straight to FOCUSED or keep condensed
                if (condensed.size == session.allSentences.size) ShrinkLevel.FOCUSED else ShrinkLevel.CONDENSED
            }
            ShrinkLevel.CONDENSED -> ShrinkLevel.FOCUSED
            ShrinkLevel.FOCUSED -> ShrinkLevel.FOCUSED
        }
        return applyShrinkLevel(session, nextLevel)
    }

    fun applyShrinkLevel(session: PuzzleSession, targetLevel: ShrinkLevel): PuzzleSession {
        val visible = buildVisibleSentences(
            allSentences = session.allSentences,
            targetWords = session.targetWords,
            shrinkLevel = targetLevel
        )
        val visibleWords = visible.sumOf { it.wordCount }
        return session.copy(
            visibleSentences = visible,
            shrinkLevel = targetLevel,
            visibleWordCount = visibleWords
        )
    }

    fun buildVisibleSentences(
        allSentences: List<SentenceChunk>,
        targetWords: List<TargetWord>,
        shrinkLevel: ShrinkLevel
    ): List<SentenceChunk> {
        if (shrinkLevel == ShrinkLevel.FULL || allSentences.size <= 2) {
            return allSentences
        }

        val remainingTargets = targetWords.filter { !it.found }
        val activeTargetSet = if (remainingTargets.isNotEmpty()) {
            remainingTargets.map { it.normalizedWord }.toSet()
        } else {
            targetWords.map { it.normalizedWord }.toSet()
        }

        // Map each remaining target word to all sentence indices containing it
        val essentialIndices = mutableSetOf<Int>()
        for (sentence in allSentences) {
            if (sentence.containsAnyWord(activeTargetSet)) {
                essentialIndices.add(sentence.index)
            }
        }

        // Safety fallback: if somehow no essential sentence matched, return all sentences
        if (essentialIndices.isEmpty()) return allSentences

        val retainedIndices = when (shrinkLevel) {
            ShrinkLevel.FULL -> allSentences.map { it.index }.toSet()
            ShrinkLevel.CONDENSED -> {
                // Keep all essential sentences + 1st sentence (lead) or immediate neighbors up to ~55% of sentences
                val expanded = essentialIndices.toMutableSet()
                expanded.add(allSentences.first().index)
                val targetCap = (allSentences.size * 0.6).toInt().coerceAtLeast(essentialIndices.size)
                for (idx in essentialIndices.sorted()) {
                    if (expanded.size >= targetCap) break
                    if (idx + 1 < allSentences.size) expanded.add(idx + 1)
                }
                expanded
            }
            ShrinkLevel.FOCUSED -> essentialIndices
        }

        val filtered = allSentences.filter { it.index in retainedIndices }
        // Hard invariant check: guarantee every remaining target word is still present
        val allRemainingPreserved = activeTargetSet.all { word ->
            filtered.any { it.containsAnyWord(setOf(word)) }
        }
        return if (allRemainingPreserved && filtered.isNotEmpty()) filtered else allSentences
    }
}
