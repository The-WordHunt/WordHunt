package com.example.domain.engine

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
 * Pure-Kotlin eligibility and solved-clue helper for the interactive Clue Helper assist.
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
}
