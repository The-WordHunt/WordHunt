package com.example.domain.engine

import com.example.domain.model.PuzzleSession
import com.example.domain.model.SentenceChunk
import com.example.domain.model.ShrinkLevel
import com.example.domain.model.TargetWord
import kotlin.math.abs
import kotlin.math.roundToInt

object SmartShrinkEngine {

    private const val SHRINK_1_REMAIN_FRACTION = 7.0 / 9.0 // ~77.78% remaining (~22.22% cut)
    private const val SHRINK_2_REMAIN_FRACTION = 0.70      // 70.00% remaining (10% of 77.78% cut)

    /**
     * Progressively trims the passage while guaranteeing that every remaining
     * unfound target word stays inside the visible sentences:
     * - Shrink 1 (CONDENSED): ~77.78% of total words remain
     * - Shrink 2 (FOCUSED): 70.0% of total words remain (10% off the remaining 77.78%)
     */
    fun applyNextShrink(session: PuzzleSession): PuzzleSession {
        val nextLevel = when (session.shrinkLevel) {
            ShrinkLevel.FULL -> ShrinkLevel.CONDENSED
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

        val essentialIndices = mutableSetOf<Int>()
        for (sentence in allSentences) {
            if (sentence.containsAnyWord(activeTargetSet)) {
                essentialIndices.add(sentence.index)
            }
        }
        if (essentialIndices.isEmpty()) return allSentences

        val totalWords = allSentences.sumOf { it.wordCount }.coerceAtLeast(1)
        val targetFraction = when (shrinkLevel) {
            ShrinkLevel.FULL -> 1.0
            ShrinkLevel.CONDENSED -> SHRINK_1_REMAIN_FRACTION
            ShrinkLevel.FOCUSED -> SHRINK_2_REMAIN_FRACTION
        }
        val targetKeepWords = (totalWords * targetFraction).roundToInt().coerceAtLeast(1)

        val retainedIndices = essentialIndices.toMutableSet()
        var keptWords = allSentences
            .filter { it.index in retainedIndices }
            .sumOf { it.wordCount }

        if (keptWords < targetKeepWords) {
            val firstIdx = allSentences.first().index
            val nonEssentialSorted = allSentences
                .filter { it.index !in retainedIndices }
                .sortedWith(
                    compareBy<SentenceChunk> { sentence ->
                        if (sentence.index == firstIdx) -1
                        else essentialIndices.minOf { abs(it - sentence.index) }
                    }.thenBy { it.index }
                )

            for (candidate in nonEssentialSorted) {
                if (keptWords >= targetKeepWords) break
                val nextWords = keptWords + candidate.wordCount
                // Include if we haven't crossed target or adding gets closer than stopping short
                if (nextWords <= targetKeepWords || (targetKeepWords - keptWords) > (nextWords - targetKeepWords)) {
                    retainedIndices.add(candidate.index)
                    keptWords = nextWords
                } else {
                    break
                }
            }
        }

        val filtered = allSentences.filter { it.index in retainedIndices }
        val allRemainingPreserved = activeTargetSet.all { word ->
            filtered.any { it.containsAnyWord(setOf(word)) }
        }
        return if (allRemainingPreserved && filtered.isNotEmpty()) filtered else allSentences
    }

    /**
     * Collects a continuous highlight window of [windowWordCount] words (e.g., 50 / 100 / 150)
     * centered around the first visible occurrence of [targetNormalizedWord].
     * Includes punctuation/space tokens spanning between the boundary words for smooth highlighting.
     */
    fun buildHintWindowTokenIds(
        visibleSentences: List<SentenceChunk>,
        targetNormalizedWord: String,
        windowWordCount: Int
    ): Set<String> {
        if (visibleSentences.isEmpty() || windowWordCount <= 0) return emptySet()
        val allTokens = visibleSentences.flatMap { it.tokens }
        val wordIndices = mutableListOf<Int>()
        var targetWordListIdx = -1

        allTokens.forEachIndexed { idx, token ->
            if (token.isWord) {
                if (targetWordListIdx == -1 && PuzzleGenerator.matchesTarget(targetNormalizedWord, token.normalizedWord)) {
                    targetWordListIdx = wordIndices.size
                }
                wordIndices.add(idx)
            }
        }
        if (wordIndices.isEmpty()) return emptySet()
        if (targetWordListIdx == -1) targetWordListIdx = 0

        val clampedWindow = windowWordCount.coerceAtMost(wordIndices.size)
        val halfBefore = (clampedWindow - 1) / 2
        var startWordPos = (targetWordListIdx - halfBefore).coerceAtLeast(0)
        val maxStart = (wordIndices.size - clampedWindow).coerceAtLeast(0)
        if (startWordPos > maxStart) startWordPos = maxStart
        val endWordPos = (startWordPos + clampedWindow - 1).coerceAtMost(wordIndices.lastIndex)

        val firstTokenIdx = wordIndices[startWordPos]
        val lastTokenIdx = wordIndices[endWordPos]
        val highlighted = HashSet<String>(lastTokenIdx - firstTokenIdx + 1)
        for (i in firstTokenIdx..lastTokenIdx) {
            highlighted.add(allTokens[i].id)
        }
        return highlighted
    }
}
