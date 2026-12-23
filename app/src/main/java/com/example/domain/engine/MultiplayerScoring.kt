package com.example.domain.engine

import com.example.domain.model.MultiplayerSpec
import kotlin.math.max
import kotlin.math.roundToInt

data class MultiplayerPlayerScoreInput(
    val uid: String = "",
    val targetWordCount: Int,
    val difficultyLevel: Int,
    val foundWords: Int,
    val totalTargetWords: Int,
    val accuracyPct: Int,
    val hintsUsed: Int,
    val elapsedSeconds: Int
)

data class MultiplayerScoreBreakdown(
    val wordCountFactor: Int,
    val difficultyFactor: Double,
    val baseScore: Int,
    val progressRatio: Double,
    val accuracyFactor: Double,
    val hintFactor: Double,
    val finalPoints: Int
)

data class MultiplayerPlayerResult(
    val uid: String,
    val finalPoints: Int,
    val accuracyPct: Int,
    val hintsUsed: Int,
    val elapsedSeconds: Int,
    val foundWords: Int = 0,
    val totalTargetWords: Int = 0,
    val forfeited: Boolean = false
)

enum class MultiplayerMatchWinner {
    SIDE_A,
    SIDE_B,
    DRAW
}

data class MultiplayerTeamSummary(
    val totalPoints: Int,
    val combinedAccuracyPct: Int,
    val combinedHintsUsed: Int,
    val maxElapsedSeconds: Int,
    val allForfeited: Boolean
)

data class MultiplayerTeamOutcome(
    val winner: MultiplayerMatchWinner,
    val teamA: MultiplayerTeamSummary,
    val teamB: MultiplayerTeamSummary,
    val reason: String
)

data class TvTPayoutBreakdown(
    val stakePerPlayer: Int,
    val grossPot: Int,
    val rakePercent: Int,
    val rakeCoins: Int,
    val netPot: Int,
    val payoutPerWinner: Int,
    val refundPerPlayer: Int
)

/**
 * Deterministic, tie-free Levels-style scoring engine for 1v1 Free Friend Duels
 * and 2v2 Coin-Stake Team vs Team matches across 2,000..30,000 words.
 */
object MultiplayerScoring {
    const val MIN_FREE_DUEL_WINNER_COINS = 25
    const val MAX_FREE_DUEL_WINNER_COINS = 120

    private const val MIN_WORD_BASE_POINTS = 200
    private const val MAX_WORD_BASE_POINTS = 1_200

    /**
     * Smooth base points curve across 2,000..30,000 words (2k -> 200, 30k -> 1,200).
     */
    fun basePointsForWordCount(targetWordCount: Int): Int {
        val safeWords = MultiplayerSpec.clampWordCount(targetWordCount)
        val span = (MultiplayerSpec.MAX_WORDS - MultiplayerSpec.MIN_WORDS).toDouble()
        val progress = (safeWords - MultiplayerSpec.MIN_WORDS).toDouble() / span
        return (MIN_WORD_BASE_POINTS + (MAX_WORD_BASE_POINTS - MIN_WORD_BASE_POINTS) * progress)
            .roundToInt()
            .coerceIn(MIN_WORD_BASE_POINTS, MAX_WORD_BASE_POINTS)
    }

    fun difficultyFactorFor(difficultyLevel: Int): Double {
        val safeLevel = MultiplayerSpec.clampDifficultyLevel(difficultyLevel)
        return 1.0 + (safeLevel * 0.12)
    }

    fun accuracyFactorFor(accuracyPct: Int): Double {
        val safeAcc = accuracyPct.coerceIn(0, 100)
        return 0.50 + 0.75 * (safeAcc / 100.0)
    }

    fun hintFactorFor(hintsUsed: Int): Double {
        val safeHints = hintsUsed.coerceAtLeast(0)
        return if (safeHints == 0) {
            1.50
        } else {
            max(0.60, 1.35 - (0.12 * safeHints))
        }
    }

    fun calculateScoreBreakdown(
        targetWordCount: Int,
        difficultyLevel: Int,
        foundWords: Int,
        totalTargetWords: Int,
        accuracyPct: Int,
        hintsUsed: Int
    ): MultiplayerScoreBreakdown {
        val safeTotal = totalTargetWords.coerceAtLeast(1)
        val safeFound = foundWords.coerceIn(0, safeTotal)
        val wordFactor = basePointsForWordCount(targetWordCount)
        val diffFactor = difficultyFactorFor(difficultyLevel)
        val baseScore = (wordFactor * diffFactor).roundToInt()
        val progressRatio = safeFound.toDouble() / safeTotal.toDouble()
        val accFactor = accuracyFactorFor(accuracyPct)
        val hFactor = hintFactorFor(hintsUsed)
        val finalPoints = (baseScore * progressRatio * accFactor * hFactor)
            .roundToInt()
            .coerceAtLeast(0)

        return MultiplayerScoreBreakdown(
            wordCountFactor = wordFactor,
            difficultyFactor = diffFactor,
            baseScore = baseScore,
            progressRatio = progressRatio,
            accuracyFactor = accFactor,
            hintFactor = hFactor,
            finalPoints = finalPoints
        )
    }

    fun calculatePlayerPoints(
        targetWordCount: Int,
        difficultyLevel: Int,
        foundWords: Int,
        totalTargetWords: Int,
        accuracyPct: Int,
        hintsUsed: Int
    ): Int = calculateScoreBreakdown(
        targetWordCount = targetWordCount,
        difficultyLevel = difficultyLevel,
        foundWords = foundWords,
        totalTargetWords = totalTargetWords,
        accuracyPct = accuracyPct,
        hintsUsed = hintsUsed
    ).finalPoints

    fun evaluatePlayer(input: MultiplayerPlayerScoreInput, forfeited: Boolean = false): MultiplayerPlayerResult {
        val points = if (forfeited && input.foundWords <= 0) {
            0
        } else {
            calculatePlayerPoints(
                targetWordCount = input.targetWordCount,
                difficultyLevel = input.difficultyLevel,
                foundWords = input.foundWords,
                totalTargetWords = input.totalTargetWords,
                accuracyPct = input.accuracyPct,
                hintsUsed = input.hintsUsed
            )
        }
        return MultiplayerPlayerResult(
            uid = input.uid,
            finalPoints = points,
            accuracyPct = input.accuracyPct.coerceIn(0, 100),
            hintsUsed = input.hintsUsed.coerceAtLeast(0),
            elapsedSeconds = input.elapsedSeconds.coerceAtLeast(0),
            foundWords = input.foundWords.coerceAtLeast(0),
            totalTargetWords = input.totalTargetWords.coerceAtLeast(0),
            forfeited = forfeited
        )
    }

    /**
     * Deterministic total-order comparison returning:
     * - positive (> 0) if [a] beats [b]
     * - negative (< 0) if [b] beats [a]
     * - 0 on an exact tie (DRAW)
     *
     * Priority:
     * 1. Non-forfeited beats forfeited when opponent has not forfeited
     * 2. Higher finalPoints
     * 3. Higher accuracyPct
     * 4. Fewer hintsUsed
     * 5. Lower elapsedSeconds
     */
    fun compareResults(a: MultiplayerPlayerResult, b: MultiplayerPlayerResult): Int {
        if (a.forfeited != b.forfeited) {
            return if (a.forfeited) -1 else 1
        }
        if (a.finalPoints != b.finalPoints) {
            return a.finalPoints.compareTo(b.finalPoints)
        }
        if (a.accuracyPct != b.accuracyPct) {
            return a.accuracyPct.compareTo(b.accuracyPct)
        }
        if (a.hintsUsed != b.hintsUsed) {
            return b.hintsUsed.compareTo(a.hintsUsed)
        }
        if (a.elapsedSeconds != b.elapsedSeconds) {
            return b.elapsedSeconds.compareTo(a.elapsedSeconds)
        }
        return 0
    }

    fun resolveDuelOutcome(a: MultiplayerPlayerResult, b: MultiplayerPlayerResult): MultiplayerMatchWinner {
        val cmp = compareResults(a, b)
        return when {
            cmp > 0 -> MultiplayerMatchWinner.SIDE_A
            cmp < 0 -> MultiplayerMatchWinner.SIDE_B
            else -> MultiplayerMatchWinner.DRAW
        }
    }

    fun summarizeTeam(players: List<MultiplayerPlayerResult>): MultiplayerTeamSummary {
        if (players.isEmpty()) {
            return MultiplayerTeamSummary(
                totalPoints = 0,
                combinedAccuracyPct = 0,
                combinedHintsUsed = 0,
                maxElapsedSeconds = Int.MAX_VALUE,
                allForfeited = true
            )
        }
        val totalPoints = players.sumOf { it.finalPoints.coerceAtLeast(0) }
        val combinedAccuracyPct = players.map { it.accuracyPct.coerceIn(0, 100) }.average().roundToInt()
        val combinedHintsUsed = players.sumOf { it.hintsUsed.coerceAtLeast(0) }
        val maxElapsedSeconds = players.maxOf { it.elapsedSeconds.coerceAtLeast(0) }
        val allForfeited = players.all { it.forfeited }
        return MultiplayerTeamSummary(
            totalPoints = totalPoints,
            combinedAccuracyPct = combinedAccuracyPct,
            combinedHintsUsed = combinedHintsUsed,
            maxElapsedSeconds = maxElapsedSeconds,
            allForfeited = allForfeited
        )
    }

    fun resolveTeamOutcome(
        teamA: List<MultiplayerPlayerResult>,
        teamB: List<MultiplayerPlayerResult>
    ): MultiplayerTeamOutcome {
        val sumA = summarizeTeam(teamA)
        val sumB = summarizeTeam(teamB)

        val (winner, reason) = when {
            sumA.allForfeited != sumB.allForfeited ->
                if (sumA.allForfeited) {
                    MultiplayerMatchWinner.SIDE_B to "forfeit"
                } else {
                    MultiplayerMatchWinner.SIDE_A to "forfeit"
                }
            sumA.totalPoints != sumB.totalPoints ->
                if (sumA.totalPoints > sumB.totalPoints) {
                    MultiplayerMatchWinner.SIDE_A to "points"
                } else {
                    MultiplayerMatchWinner.SIDE_B to "points"
                }
            sumA.combinedAccuracyPct != sumB.combinedAccuracyPct ->
                if (sumA.combinedAccuracyPct > sumB.combinedAccuracyPct) {
                    MultiplayerMatchWinner.SIDE_A to "accuracy_tiebreak"
                } else {
                    MultiplayerMatchWinner.SIDE_B to "accuracy_tiebreak"
                }
            sumA.combinedHintsUsed != sumB.combinedHintsUsed ->
                if (sumA.combinedHintsUsed < sumB.combinedHintsUsed) {
                    MultiplayerMatchWinner.SIDE_A to "hints_tiebreak"
                } else {
                    MultiplayerMatchWinner.SIDE_B to "hints_tiebreak"
                }
            sumA.maxElapsedSeconds != sumB.maxElapsedSeconds ->
                if (sumA.maxElapsedSeconds < sumB.maxElapsedSeconds) {
                    MultiplayerMatchWinner.SIDE_A to "speed_tiebreak"
                } else {
                    MultiplayerMatchWinner.SIDE_B to "speed_tiebreak"
                }
            else -> MultiplayerMatchWinner.DRAW to "exact_draw"
        }

        return MultiplayerTeamOutcome(
            winner = winner,
            teamA = sumA,
            teamB = sumB,
            reason = reason
        )
    }

    /**
     * Anti-farm winner Coins bonus for 1v1 FREE friend duels:
     * 25c at 2,000 words -> 120c at 30,000 words, strictly capped at
     * [MultiplayerSpec.MAX_REWARDED_FREE_DUELS_PER_DAY] per day.
     */
    fun freeDuelWinnerCoins(
        targetWordCount: Int,
        rewardedTodayCount: Int,
        qualifiesForReward: Boolean = true
    ): Int {
        if (!qualifiesForReward) return 0
        if (rewardedTodayCount.coerceAtLeast(0) >= MultiplayerSpec.MAX_REWARDED_FREE_DUELS_PER_DAY) {
            return 0
        }
        val safeWords = MultiplayerSpec.clampWordCount(targetWordCount)
        val span = (MultiplayerSpec.MAX_WORDS - MultiplayerSpec.MIN_WORDS).toDouble()
        val progress = (safeWords - MultiplayerSpec.MIN_WORDS).toDouble() / span
        return (MIN_FREE_DUEL_WINNER_COINS +
            (MAX_FREE_DUEL_WINNER_COINS - MIN_FREE_DUEL_WINNER_COINS) * progress)
            .roundToInt()
            .coerceIn(MIN_FREE_DUEL_WINNER_COINS, MAX_FREE_DUEL_WINNER_COINS)
    }

    /**
     * Calculates 2v2 TvT pot, rake (0% at 50c, 5% at 100c–200c), payout per winner,
     * and full refund on draw/cancellation.
     */
    fun calculateTvTPayout(
        stakePerPlayer: Int,
        playerCount: Int = 4,
        winnersCount: Int = 2,
        isDrawOrCancelled: Boolean = false
    ): TvTPayoutBreakdown {
        val safeStake = stakePerPlayer.coerceAtLeast(0)
        val safePlayers = playerCount.coerceAtLeast(1)
        val safeWinners = winnersCount.coerceAtLeast(1)
        val grossPot = safeStake * safePlayers
        if (isDrawOrCancelled) {
            return TvTPayoutBreakdown(
                stakePerPlayer = safeStake,
                grossPot = grossPot,
                rakePercent = 0,
                rakeCoins = 0,
                netPot = grossPot,
                payoutPerWinner = 0,
                refundPerPlayer = safeStake
            )
        }
        val rakePct = MultiplayerSpec.tvtRakePercent(safeStake)
        val rakeCoins = ((grossPot * rakePct) / 100.0).roundToInt().coerceAtLeast(0)
        val netPot = (grossPot - rakeCoins).coerceAtLeast(0)
        val payoutPerWinner = netPot / safeWinners
        return TvTPayoutBreakdown(
            stakePerPlayer = safeStake,
            grossPot = grossPot,
            rakePercent = rakePct,
            rakeCoins = rakeCoins,
            netPot = netPot,
            payoutPerWinner = payoutPerWinner,
            refundPerPlayer = 0
        )
    }
}
