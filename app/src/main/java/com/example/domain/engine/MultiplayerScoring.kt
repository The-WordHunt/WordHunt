package com.example.domain.engine

import com.example.domain.model.MultiplayerSpec
import com.example.domain.model.VsModeConstants
import kotlin.math.max
import kotlin.math.roundToInt

enum class VsTeam {
    A,
    B;

    fun other(): VsTeam = if (this == A) B else A
}

enum class VsAssistType {
    HINT,
    CLUE_HELPER,
    REVEALER
}

data class VsRoundTeamLock(
    val team: VsTeam,
    val finderUid: String,
    val locked: Boolean = true,
    val wrongTaps: Int = 0,
    val assistsUsed: Int = 0,
    val extraPaidAssistsUsed: Int = 0,
    val elapsedMs: Long = 0L,
    val claimedAtMs: Long = 0L,
    val isFirstFinder: Boolean = false,
    val points: Int = 0
)

data class VsRoundScoreBreakdown(
    val basePoints: Int,
    val accuracyFactor: Double,
    val cleanFirstBonus: Int,
    val extraAssistPenalty: Int,
    val finalPoints: Int
)

data class VsRoundOutcome(
    val roundIndex: Int,
    val teamALock: VsRoundTeamLock?,
    val teamBLock: VsRoundTeamLock?,
    val firstTeam: VsTeam?,
    val graceSecondsGranted: Int,
    val rivalTeamWithGrace: VsTeam?,
    val closed: Boolean
)

data class VsTeamAggregate(
    val team: VsTeam,
    val totalPoints: Int,
    val roundsLocked: Int,
    val roundsWon: Int,
    val totalWrongTaps: Int,
    val totalAssistsUsed: Int,
    val totalElapsedMs: Long,
    val averageAccuracyFactor: Double
)

data class VsMatchOutcome(
    val winner: MultiplayerMatchWinner,
    val teamA: VsTeamAggregate,
    val teamB: VsTeamAggregate,
    val reason: String
)

data class VsAssistCostQuote(
    val assistType: VsAssistType,
    val allowed: Boolean,
    val usesFreeAllowance: Boolean,
    val diamondCost: Int,
    val reason: String
)

data class VsRewardEvaluation(
    val eligible: Boolean,
    val coinsAwarded: Int,
    val diamondsAwarded: Int,
    val reason: String,
    val consumesDailyWinSlot: Boolean,
    val remainingDailyWins: Int,
    val remainingVsOpponent: Int
)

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
 * Deterministic scoring engine for unified PvP (1v1) & TvT (2v2) **sticky single-clue buzzer**
 * matches, plus anti-farm Online rewards and Diamond extra-assist doubling quotes.
 *
 * Legacy single-race/stake helpers remain temporarily `@Deprecated` until Steps 5–6 migrate
 * `MultiplayerRepository` and `MultiplayerCoordinator`.
 */
object MultiplayerScoring {
    const val MIN_FREE_DUEL_WINNER_COINS = 25
    const val MAX_FREE_DUEL_WINNER_COINS = 120

    private const val MIN_WORD_BASE_POINTS = 200
    private const val MAX_WORD_BASE_POINTS = 1_200

    // --- Unified Sticky Single-Clue Vs-Mode Engine (PvP 1v1 & TvT 2v2) ---

    /**
     * Mistake-to-Rival Bonus Time:
     * `0` mistakes = `5s`, `+2s` per wrong tap capped at `5` counted taps (`15s` max).
     */
    fun graceSecondsFor(teamWrongTaps: Int): Int =
        VsModeConstants.graceSecondsFor(teamWrongTaps)

    /**
     * Hard AFK auto-advance timer per clue: `60s` (`LV 0..5`) / `90s` (`LV 6..10`).
     */
    fun maxRoundSecondsFor(difficultyLevel: Int): Int =
        VsModeConstants.maxRoundSecondsFor(difficultyLevel)

    /**
     * Smooth per-clue accuracy factor: `1 / (1 + wrongTaps)` floored at [VsModeConstants.MIN_ACCURACY_FACTOR].
     * - 0 wrong taps -> `1.00`
     * - 1 wrong tap  -> `0.50`
     * - 2 wrong taps -> `0.333`
     * - 3+ wrong taps -> `0.25`
     */
    fun clueAccuracyFactorFor(wrongTaps: Int): Double {
        val safeWrong = wrongTaps.coerceAtLeast(0)
        return (1.0 / (1.0 + safeWrong)).coerceIn(VsModeConstants.MIN_ACCURACY_FACTOR, 1.0)
    }

    /**
     * Per-clue points formula:
     * `round(basePoints * accuracyFactor) + cleanFirstBonus - extraAssistPenalty` (clamped `0..5000`).
     * No `Revealer` exists in Vs mode.
     */
    fun calculateRoundScoreBreakdown(
        difficultyLevel: Int,
        wrongTaps: Int,
        isFirstFinder: Boolean,
        extraPaidAssistsUsed: Int = 0
    ): VsRoundScoreBreakdown {
        val lv = VsModeConstants.clampDifficultyLevel(difficultyLevel)
        val safeWrong = wrongTaps.coerceAtLeast(0)
        val safeExtra = extraPaidAssistsUsed.coerceAtLeast(0)
        val basePoints = VsModeConstants.BASE_CLUE_POINTS + (lv * VsModeConstants.DIFFICULTY_POINT_BONUS_PER_LEVEL)
        val accFactor = clueAccuracyFactorFor(safeWrong)
        val cleanFirstBonus = if (isFirstFinder && safeWrong == 0) {
            VsModeConstants.CLEAN_FIRST_FIND_BONUS
        } else {
            0
        }
        val extraPenalty = safeExtra * VsModeConstants.EXTRA_ASSIST_POINT_PENALTY
        val finalPoints = ((basePoints * accFactor).roundToInt() + cleanFirstBonus - extraPenalty)
            .coerceIn(0, VsModeConstants.MAX_ROUND_POINTS)

        return VsRoundScoreBreakdown(
            basePoints = basePoints,
            accuracyFactor = accFactor,
            cleanFirstBonus = cleanFirstBonus,
            extraAssistPenalty = extraPenalty,
            finalPoints = finalPoints
        )
    }

    /**
     * Resolves a single clue round with **max 1 lock per team per clue** (no TvT double-stacking).
     * Determines which team locked first, calculates the rival team's capped bonus grace time
     * from the first team's wrong taps, and scores both teams deterministically.
     */
    fun resolveRoundOutcome(
        roundIndex: Int,
        difficultyLevel: Int,
        teamALock: VsRoundTeamLock?,
        teamBLock: VsRoundTeamLock?
    ): VsRoundOutcome {
        val aLocked = teamALock?.takeIf { it.locked }?.let {
            it.copy(
                team = VsTeam.A,
                wrongTaps = it.wrongTaps.coerceAtLeast(0),
                assistsUsed = it.assistsUsed.coerceAtLeast(0),
                extraPaidAssistsUsed = it.extraPaidAssistsUsed.coerceAtLeast(0),
                elapsedMs = it.elapsedMs.coerceAtLeast(0L),
                claimedAtMs = it.claimedAtMs.coerceAtLeast(0L)
            )
        }
        val bLocked = teamBLock?.takeIf { it.locked }?.let {
            it.copy(
                team = VsTeam.B,
                wrongTaps = it.wrongTaps.coerceAtLeast(0),
                assistsUsed = it.assistsUsed.coerceAtLeast(0),
                extraPaidAssistsUsed = it.extraPaidAssistsUsed.coerceAtLeast(0),
                elapsedMs = it.elapsedMs.coerceAtLeast(0L),
                claimedAtMs = it.claimedAtMs.coerceAtLeast(0L)
            )
        }

        val firstTeam: VsTeam? = when {
            aLocked != null && bLocked == null -> VsTeam.A
            bLocked != null && aLocked == null -> VsTeam.B
            aLocked != null && bLocked != null -> when {
                aLocked.claimedAtMs != bLocked.claimedAtMs ->
                    if (aLocked.claimedAtMs < bLocked.claimedAtMs) VsTeam.A else VsTeam.B
                aLocked.elapsedMs != bLocked.elapsedMs ->
                    if (aLocked.elapsedMs < bLocked.elapsedMs) VsTeam.A else VsTeam.B
                else -> VsTeam.A
            }
            else -> null
        }

        val scoredA = aLocked?.let { lock ->
            val isFirst = firstTeam == VsTeam.A
            val breakdown = calculateRoundScoreBreakdown(
                difficultyLevel = difficultyLevel,
                wrongTaps = lock.wrongTaps,
                isFirstFinder = isFirst,
                extraPaidAssistsUsed = lock.extraPaidAssistsUsed
            )
            lock.copy(isFirstFinder = isFirst, points = breakdown.finalPoints)
        }
        val scoredB = bLocked?.let { lock ->
            val isFirst = firstTeam == VsTeam.B
            val breakdown = calculateRoundScoreBreakdown(
                difficultyLevel = difficultyLevel,
                wrongTaps = lock.wrongTaps,
                isFirstFinder = isFirst,
                extraPaidAssistsUsed = lock.extraPaidAssistsUsed
            )
            lock.copy(isFirstFinder = isFirst, points = breakdown.finalPoints)
        }

        val firstLock = when (firstTeam) {
            VsTeam.A -> scoredA
            VsTeam.B -> scoredB
            null -> null
        }
        val graceSeconds = firstLock?.let { graceSecondsFor(it.wrongTaps) } ?: 0
        val rivalWithGrace = firstTeam?.other()

        return VsRoundOutcome(
            roundIndex = roundIndex.coerceAtLeast(0),
            teamALock = scoredA,
            teamBLock = scoredB,
            firstTeam = firstTeam,
            graceSecondsGranted = graceSeconds,
            rivalTeamWithGrace = rivalWithGrace,
            closed = scoredA != null && scoredB != null
        )
    }

    /**
     * Aggregates team totals across resolved rounds (1 lock max per team per clue).
     */
    fun aggregateVsTeam(team: VsTeam, rounds: List<VsRoundOutcome>): VsTeamAggregate {
        var totalPoints = 0
        var roundsLocked = 0
        var roundsWon = 0
        var totalWrongTaps = 0
        var totalAssistsUsed = 0
        var totalElapsedMs = 0L
        var accuracySum = 0.0

        for (round in rounds) {
            val myLock = if (team == VsTeam.A) round.teamALock else round.teamBLock
            val rivalLock = if (team == VsTeam.A) round.teamBLock else round.teamALock
            val myPts = myLock?.points ?: 0
            val rivalPts = rivalLock?.points ?: 0
            if (myLock != null && myLock.locked) {
                totalPoints += myPts
                roundsLocked += 1
                totalWrongTaps += myLock.wrongTaps.coerceAtLeast(0)
                totalAssistsUsed += myLock.assistsUsed.coerceAtLeast(0)
                totalElapsedMs += myLock.elapsedMs.coerceAtLeast(0L)
                accuracySum += clueAccuracyFactorFor(myLock.wrongTaps)
            }
            if (myPts > rivalPts) {
                roundsWon += 1
            }
        }

        val avgAcc = if (roundsLocked > 0) accuracySum / roundsLocked else 0.0
        return VsTeamAggregate(
            team = team,
            totalPoints = totalPoints,
            roundsLocked = roundsLocked,
            roundsWon = roundsWon,
            totalWrongTaps = totalWrongTaps,
            totalAssistsUsed = totalAssistsUsed,
            totalElapsedMs = if (roundsLocked > 0) totalElapsedMs else Long.MAX_VALUE,
            averageAccuracyFactor = avgAcc
        )
    }

    /**
     * Determines the unified PvP/TvT winner by **Direct Total Per-Clue Points (Sum)**,
     * with deterministic tie-breaks: higher accuracy -> fewer assists -> lower total find time -> DRAW.
     */
    fun resolveVsMatchOutcome(
        rounds: List<VsRoundOutcome>,
        teamAForfeited: Boolean = false,
        teamBForfeited: Boolean = false
    ): VsMatchOutcome {
        val aggA = aggregateVsTeam(VsTeam.A, rounds)
        val aggB = aggregateVsTeam(VsTeam.B, rounds)
        val accBpsA = (aggA.averageAccuracyFactor * 10_000.0).roundToInt()
        val accBpsB = (aggB.averageAccuracyFactor * 10_000.0).roundToInt()

        val (winner, reason) = when {
            teamAForfeited != teamBForfeited ->
                if (teamAForfeited) MultiplayerMatchWinner.SIDE_B to "forfeit"
                else MultiplayerMatchWinner.SIDE_A to "forfeit"
            aggA.totalPoints != aggB.totalPoints ->
                if (aggA.totalPoints > aggB.totalPoints) MultiplayerMatchWinner.SIDE_A to "points"
                else MultiplayerMatchWinner.SIDE_B to "points"
            accBpsA != accBpsB ->
                if (accBpsA > accBpsB) MultiplayerMatchWinner.SIDE_A to "accuracy_tiebreak"
                else MultiplayerMatchWinner.SIDE_B to "accuracy_tiebreak"
            aggA.totalAssistsUsed != aggB.totalAssistsUsed ->
                if (aggA.totalAssistsUsed < aggB.totalAssistsUsed) MultiplayerMatchWinner.SIDE_A to "assists_tiebreak"
                else MultiplayerMatchWinner.SIDE_B to "assists_tiebreak"
            aggA.totalElapsedMs != aggB.totalElapsedMs ->
                if (aggA.totalElapsedMs < aggB.totalElapsedMs) MultiplayerMatchWinner.SIDE_A to "speed_tiebreak"
                else MultiplayerMatchWinner.SIDE_B to "speed_tiebreak"
            else -> MultiplayerMatchWinner.DRAW to "exact_draw"
        }

        return VsMatchOutcome(
            winner = winner,
            teamA = aggA,
            teamB = aggB,
            reason = reason
        )
    }

    /**
     * `Revealer` is strictly disabled in Vs-Mode; only `HINT` and `CLUE_HELPER` are allowed.
     */
    fun isAssistAllowedInVsMode(assistType: VsAssistType): Boolean =
        when (assistType) {
            VsAssistType.REVEALER -> VsModeConstants.REVEALER_ENABLED_IN_VS_MODE
            VsAssistType.HINT, VsAssistType.CLUE_HELPER -> true
        }

    /**
     * Doubling Diamond cost for extra paid assists after the Hunt free allowance is spent:
     * index `0 -> 1`, `1 -> 2`, `2 -> 4`, `3 -> 8`, capped at exponent `10` (`1,024`).
     */
    fun extraAssistDiamondCost(extraPaidUsedSoFar: Int): Int {
        val exp = extraPaidUsedSoFar.coerceIn(0, VsModeConstants.MAX_EXTRA_ASSIST_DOUBLING_EXPONENT)
        return VsModeConstants.EXTRA_ASSIST_BASE_DIAMOND_COST shl exp
    }

    /**
     * Quotes an assist request in Vs mode: blocks `REVEALER`, grants Hunt-level free allowance first,
     * then charges doubling Diamonds (`1 -> 2 -> 4 -> 8...`).
     */
    fun quoteVsAssist(
        assistType: VsAssistType,
        difficultyLevel: Int,
        freeUsedCount: Int,
        extraPaidUsedSoFar: Int
    ): VsAssistCostQuote {
        if (!isAssistAllowedInVsMode(assistType)) {
            return VsAssistCostQuote(
                assistType = assistType,
                allowed = false,
                usesFreeAllowance = false,
                diamondCost = 0,
                reason = "revealer_disabled"
            )
        }
        val quota = HuntDifficultyCatalog.freeAssistQuotaFor(VsModeConstants.clampDifficultyLevel(difficultyLevel))
        val freeLimit = when (assistType) {
            VsAssistType.HINT -> quota.hints
            VsAssistType.CLUE_HELPER -> quota.clueHelpers
            VsAssistType.REVEALER -> 0
        }
        return if (freeUsedCount.coerceAtLeast(0) < freeLimit) {
            VsAssistCostQuote(
                assistType = assistType,
                allowed = true,
                usesFreeAllowance = true,
                diamondCost = 0,
                reason = "free_hunt_allowance"
            )
        } else {
            VsAssistCostQuote(
                assistType = assistType,
                allowed = true,
                usesFreeAllowance = false,
                diamondCost = extraAssistDiamondCost(extraPaidUsedSoFar),
                reason = "diamond_extra_assist"
            )
        }
    }

    /**
     * Anti-farm Online reward evaluator for unified PvP (`1v1`) & TvT (`2v2`).
     * Protects the higher Coins + Diamonds pool with:
     * 1. Daily rewarded-win cap ([VsModeConstants.MAX_REWARDED_WINS_PER_DAY])
     * 2. Per-opponent daily cap ([VsModeConstants.MAX_REWARDED_WINS_PER_OPPONENT_PER_DAY])
     * 3. Minimum genuine-play check ([VsModeConstants.MIN_GENUINE_PLAY_ROUNDS] & elapsed ms)
     */
    fun evaluateOnlineMatchReward(
        isWinner: Boolean,
        isDraw: Boolean,
        isTvT: Boolean,
        difficultyLevel: Int,
        roundsCompleted: Int,
        elapsedMs: Long,
        forfeitedBySelf: Boolean = false,
        forfeitedByOpponent: Boolean = false,
        dailyRewardedWinsToday: Int = 0,
        opponentRewardedWinsToday: Int = 0
    ): VsRewardEvaluation {
        val safeDaily = dailyRewardedWinsToday.coerceAtLeast(0)
        val safeOpp = opponentRewardedWinsToday.coerceAtLeast(0)
        val remainingDaily = (VsModeConstants.MAX_REWARDED_WINS_PER_DAY - safeDaily).coerceAtLeast(0)
        val remainingOpp = (VsModeConstants.MAX_REWARDED_WINS_PER_OPPONENT_PER_DAY - safeOpp).coerceAtLeast(0)

        if (forfeitedBySelf) {
            return VsRewardEvaluation(false, 0, 0, "forfeited_by_self", false, remainingDaily, remainingOpp)
        }
        if (!isWinner && !isDraw) {
            return VsRewardEvaluation(false, 0, 0, "match_lost", false, remainingDaily, remainingOpp)
        }
        val genuinePlay = roundsCompleted >= VsModeConstants.MIN_GENUINE_PLAY_ROUNDS &&
            elapsedMs >= VsModeConstants.MIN_GENUINE_PLAY_ELAPSED_MS
        if (!genuinePlay) {
            val reason = if (forfeitedByOpponent) "opponent_instant_forfeit" else "insufficient_play"
            return VsRewardEvaluation(false, 0, 0, reason, false, remainingDaily, remainingOpp)
        }
        if (safeDaily >= VsModeConstants.MAX_REWARDED_WINS_PER_DAY) {
            return VsRewardEvaluation(false, 0, 0, "daily_cap_reached", false, 0, remainingOpp)
        }

        val winCoins = VsModeConstants.winCoinsFor(difficultyLevel, isTvT = isTvT)
        if (isDraw) {
            val consolation = (winCoins * VsModeConstants.DRAW_CONSOLATION_COINS_FACTOR).roundToInt().coerceAtLeast(1)
            return VsRewardEvaluation(
                eligible = true,
                coinsAwarded = consolation,
                diamondsAwarded = 0,
                reason = "draw_consolation",
                consumesDailyWinSlot = false,
                remainingDailyWins = remainingDaily,
                remainingVsOpponent = remainingOpp
            )
        }

        if (safeOpp >= VsModeConstants.MAX_REWARDED_WINS_PER_OPPONENT_PER_DAY) {
            return VsRewardEvaluation(false, 0, 0, "opponent_daily_cap_reached", false, remainingDaily, 0)
        }

        return VsRewardEvaluation(
            eligible = true,
            coinsAwarded = winCoins,
            diamondsAwarded = VsModeConstants.winDiamondsFor(difficultyLevel),
            reason = if (isTvT) "tvt_win_reward" else "pvp_win_reward",
            consumesDailyWinSlot = true,
            remainingDailyWins = (remainingDaily - 1).coerceAtLeast(0),
            remainingVsOpponent = (remainingOpp - 1).coerceAtLeast(0)
        )
    }

    // --- Legacy Pre-Sticky-Buzzer API (Kept temporarily for Steps 5–6 compilation) ---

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
