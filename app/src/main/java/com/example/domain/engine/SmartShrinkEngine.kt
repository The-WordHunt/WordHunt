package com.example.domain.engine

import com.example.domain.model.PuzzleSession
import com.example.domain.model.SentenceChunk
import com.example.domain.model.ShrinkLevel
import com.example.domain.model.TargetWord
import java.util.Random
import kotlin.math.abs
import kotlin.math.roundToInt

object SmartShrinkEngine {

    const val HINT_WINDOW_WORDS = 75
    const val HINT_WINDOW_MAX_WORDS = 150
    const val FREE_SHRINK_REMAIN_FRACTION = 0.80 // 20% cut on free shrink
    const val PAID_SHRINK_REMAIN_FRACTION = 0.90 // 10% cut per paid shrink

    /**
     * Scales hint highlight window gently with passage size (~6%), clamped to 75..150 words
     * so short levels stay challenging and very long levels stay readable.
     */
    fun hintWindowWordsForPassage(fullWordCount: Int): Int {
        return (fullWordCount.coerceAtLeast(0) * 0.06).roundToInt()
            .coerceIn(HINT_WINDOW_WORDS, HINT_WINDOW_MAX_WORDS)
    }

    /**
     * Campaign Levels Highlighter window curve (Step 2C):
     * Batch 1 -> 100 words, scaling smoothly to Batch 100 -> 1,000 words.
     */
    fun hintWindowWordsForCampaignBatch(batchNumber: Int): Int {
        return LevelStarRating.highlighterWindowWordsForBatch(batchNumber)
    }

    /**
     * Returns true when [session.visibleSentences] still contains at least one
     * non-essential sentence (no unfound target word) that can safely be trimmed.
     */
    fun canShrinkMore(session: PuzzleSession): Boolean {
        val visible = session.visibleSentences
        if (visible.size <= 1) return false
        val activeTargetSet = activeTargetWords(session.targetWords)
        if (activeTargetSet.isEmpty()) return false
        val essentialCount = visible.count { it.containsAnyWord(activeTargetSet) }
        return essentialCount > 0 && visible.size > essentialCount
    }

    /**
     * Progressively trims sentences from the CURRENT visible passage while guaranteeing
     * every remaining unfound target word stays visible:
     * - Free shrink (1st): cut 20% of current visible words (0.80 remaining)
     * - Paid shrinks (2nd+): cut 10% of current visible words (0.90 remaining each)
     */
    fun applyNextShrink(
        session: PuzzleSession,
        shrinkCountUsed: Int = 0
    ): PuzzleSession {
        if (!canShrinkMore(session)) return session

        val remainFraction = if (shrinkCountUsed < 1) {
            FREE_SHRINK_REMAIN_FRACTION
        } else {
            PAID_SHRINK_REMAIN_FRACTION
        }
        val nextLevel = if (shrinkCountUsed <= 0) ShrinkLevel.CONDENSED else ShrinkLevel.FOCUSED
        val shrunk = buildShrunkSentences(
            sourceSentences = session.visibleSentences,
            targetWords = session.targetWords,
            remainFraction = remainFraction
        )
        if (shrunk.size >= session.visibleSentences.size) {
            return session
        }
        return session.copy(
            visibleSentences = shrunk,
            shrinkLevel = nextLevel,
            visibleWordCount = shrunk.sumOf { it.wordCount }
        )
    }

    fun applyShrinkLevel(session: PuzzleSession, targetLevel: ShrinkLevel): PuzzleSession {
        if (targetLevel == ShrinkLevel.FULL) {
            return session.copy(
                visibleSentences = session.allSentences,
                shrinkLevel = ShrinkLevel.FULL,
                visibleWordCount = session.allSentences.sumOf { it.wordCount }
            )
        }
        val visible = buildVisibleSentences(
            allSentences = session.allSentences,
            targetWords = session.targetWords,
            shrinkLevel = targetLevel
        )
        return session.copy(
            visibleSentences = visible,
            shrinkLevel = targetLevel,
            visibleWordCount = visible.sumOf { it.wordCount }
        )
    }

    fun buildVisibleSentences(
        allSentences: List<SentenceChunk>,
        targetWords: List<TargetWord>,
        shrinkLevel: ShrinkLevel
    ): List<SentenceChunk> {
        return when (shrinkLevel) {
            ShrinkLevel.FULL -> allSentences
            ShrinkLevel.CONDENSED -> buildShrunkSentences(allSentences, targetWords, FREE_SHRINK_REMAIN_FRACTION)
            ShrinkLevel.FOCUSED -> {
                val afterFirst = buildShrunkSentences(allSentences, targetWords, FREE_SHRINK_REMAIN_FRACTION)
                buildShrunkSentences(afterFirst, targetWords, FREE_SHRINK_REMAIN_FRACTION)
            }
        }
    }

    private fun activeTargetWords(targetWords: List<TargetWord>): Set<String> {
        val remainingTargets = targetWords.filter { !it.found }
        return if (remainingTargets.isNotEmpty()) {
            remainingTargets.map { it.normalizedWord }.toSet()
        } else {
            emptySet()
        }
    }

    private fun buildShrunkSentences(
        sourceSentences: List<SentenceChunk>,
        targetWords: List<TargetWord>,
        remainFraction: Double
    ): List<SentenceChunk> {
        if (sourceSentences.size <= 1) return sourceSentences

        val activeTargetSet = activeTargetWords(targetWords)
        if (activeTargetSet.isEmpty()) return sourceSentences

        val essentialIndices = mutableSetOf<Int>()
        for (sentence in sourceSentences) {
            if (sentence.containsAnyWord(activeTargetSet)) {
                essentialIndices.add(sentence.index)
            }
        }
        if (essentialIndices.isEmpty() || essentialIndices.size >= sourceSentences.size) {
            return sourceSentences
        }

        val totalWords = sourceSentences.sumOf { it.wordCount }.coerceAtLeast(1)
        val targetKeepWords = (totalWords * remainFraction).roundToInt().coerceAtLeast(1)

        val retainedIndices = essentialIndices.toMutableSet()
        var keptWords = sourceSentences
            .filter { it.index in retainedIndices }
            .sumOf { it.wordCount }

        val firstIdx = sourceSentences.first().index
        val nonEssentialSorted = sourceSentences
            .filter { it.index !in retainedIndices }
            .sortedWith(
                compareBy<SentenceChunk> { sentence ->
                    if (sentence.index == firstIdx) -1
                    else essentialIndices.minOf { abs(it - sentence.index) }
                }.thenBy { it.index }
            )

        if (keptWords < targetKeepWords) {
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

        // Guarantee forward progress when rounding would otherwise drop 0 non-essential sentences.
        if (retainedIndices.size >= sourceSentences.size && nonEssentialSorted.isNotEmpty()) {
            retainedIndices.remove(nonEssentialSorted.last().index)
        }

        val filtered = sourceSentences.filter { it.index in retainedIndices }
        val allRemainingPreserved = activeTargetSet.all { word ->
            filtered.any { it.containsAnyWord(setOf(word)) }
        }
        return if (allRemainingPreserved && filtered.isNotEmpty() && filtered.size < sourceSentences.size) {
            filtered
        } else {
            sourceSentences
        }
    }

    /**
     * Collects a continuous highlight window of [windowWordCount] words (default 75)
     * containing the first visible occurrence of [targetNormalizedWord], placed at a
     * deterministic off-center position so the prey word does not predictably sit in the middle.
     * Includes punctuation/space tokens spanning between the boundary words for smooth highlighting.
     */
    fun buildHintWindowTokenIds(
        visibleSentences: List<SentenceChunk>,
        targetNormalizedWord: String,
        windowWordCount: Int = HINT_WINDOW_WORDS,
        seedKey: String = targetNormalizedWord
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
        val maxWindowStart = (wordIndices.size - clampedWindow).coerceAtLeast(0)
        val minStart = (targetWordListIdx - clampedWindow + 1).coerceIn(0, maxWindowStart)
        val maxStart = targetWordListIdx.coerceIn(minStart, maxWindowStart)

        val startWordPos = if (minStart == maxStart) {
            minStart
        } else {
            val centerStart = (targetWordListIdx - (clampedWindow - 1) / 2).coerceIn(minStart, maxStart)
            val deadBandHalf = (clampedWindow * 0.18).roundToInt().coerceAtLeast(2)
            val offCenterCandidates = (minStart..maxStart).filter { candidate ->
                abs(candidate - centerStart) > deadBandHalf
            }
            val pool = when {
                offCenterCandidates.isNotEmpty() -> offCenterCandidates
                else -> (minStart..maxStart).filter { it != centerStart }.ifEmpty { listOf(minStart) }
            }
            val rng = Random(seedKey.hashCode().toLong() * 31L + targetWordListIdx.toLong() + clampedWindow.toLong())
            pool[rng.nextInt(pool.size)]
        }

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
