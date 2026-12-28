package com.example

import com.example.domain.engine.HuntDifficultyCatalog
import com.example.domain.engine.MultiplayerMatchWinner
import com.example.domain.engine.MultiplayerPlayerResult
import com.example.domain.engine.MultiplayerScoring
import com.example.domain.engine.VsAssistType
import com.example.domain.engine.VsRoundTeamLock
import com.example.domain.engine.VsTeam
import com.example.domain.model.MultiplayerSpec
import com.example.domain.model.VsModeConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiplayerScoringTest {

    @Test
    fun graceSecondsFor_scalesWithWrongTapsAndCapsAt15s() {
        assertEquals(5, MultiplayerScoring.graceSecondsFor(-3))
        assertEquals(5, MultiplayerScoring.graceSecondsFor(0))
        assertEquals(7, MultiplayerScoring.graceSecondsFor(1))
        assertEquals(9, MultiplayerScoring.graceSecondsFor(2))
        assertEquals(11, MultiplayerScoring.graceSecondsFor(3))
        assertEquals(13, MultiplayerScoring.graceSecondsFor(4))
        assertEquals(15, MultiplayerScoring.graceSecondsFor(5))
        assertEquals(15, MultiplayerScoring.graceSecondsFor(10))
        assertEquals(15, MultiplayerScoring.graceSecondsFor(99))
    }

    @Test
    fun maxRoundSecondsFor_uses60ForLowLvAnd90ForHighLv() {
        assertEquals(60, MultiplayerScoring.maxRoundSecondsFor(-1))
        for (lv in 0..5) {
            assertEquals(60, MultiplayerScoring.maxRoundSecondsFor(lv))
        }
        for (lv in 6..10) {
            assertEquals(90, MultiplayerScoring.maxRoundSecondsFor(lv))
        }
        assertEquals(90, MultiplayerScoring.maxRoundSecondsFor(99))
    }

    @Test
    fun spamTapPrevention_cleanRivalStealCrushesSpamFirstFinder() {
        val round = MultiplayerScoring.resolveRoundOutcome(
            roundIndex = 0,
            difficultyLevel = 0,
            teamALock = VsRoundTeamLock(
                team = VsTeam.A,
                finderUid = "spammer",
                wrongTaps = 5,
                elapsedMs = 4_000L,
                claimedAtMs = 1_000_000L
            ),
            teamBLock = VsRoundTeamLock(
                team = VsTeam.B,
                finderUid = "clean_reader",
                wrongTaps = 0,
                elapsedMs = 14_000L,
                claimedAtMs = 1_010_000L
            )
        )

        assertEquals(VsTeam.A, round.firstTeam)
        assertEquals(VsTeam.B, round.rivalTeamWithGrace)
        assertEquals(15, round.graceSecondsGranted)
        assertTrue(round.closed)

        val spamPts = round.teamALock!!.points
        val cleanStealPts = round.teamBLock!!.points
        assertEquals(25, spamPts)
        assertEquals(100, cleanStealPts)
        assertTrue("Expected clean steal ($cleanStealPts) to crush spam ($spamPts)", cleanStealPts > spamPts)
        assertFalse(round.teamBLock!!.isFirstFinder)
    }

    @Test
    fun roundScoring_appliesDifficultyBonusCleanFirstBonusAndExtraAssistPenalty() {
        val cleanLv0 = MultiplayerScoring.calculateRoundScoreBreakdown(
            difficultyLevel = 0,
            wrongTaps = 0,
            isFirstFinder = true,
            extraPaidAssistsUsed = 0
        )
        assertEquals(100, cleanLv0.basePoints)
        assertEquals(20, cleanLv0.cleanFirstBonus)
        assertEquals(120, cleanLv0.finalPoints)

        val cleanLv10 = MultiplayerScoring.calculateRoundScoreBreakdown(
            difficultyLevel = 10,
            wrongTaps = 0,
            isFirstFinder = true,
            extraPaidAssistsUsed = 0
        )
        assertEquals(200, cleanLv10.basePoints)
        assertEquals(220, cleanLv10.finalPoints)

        val withTwoExtraAssists = MultiplayerScoring.calculateRoundScoreBreakdown(
            difficultyLevel = 10,
            wrongTaps = 0,
            isFirstFinder = false,
            extraPaidAssistsUsed = 2
        )
        assertEquals(30, withTwoExtraAssists.extraAssistPenalty)
        assertEquals(170, withTwoExtraAssists.finalPoints)

        // Floor at 0 if penalties exceed score
        val floored = MultiplayerScoring.calculateRoundScoreBreakdown(
            difficultyLevel = 0,
            wrongTaps = 5,
            isFirstFinder = false,
            extraPaidAssistsUsed = 10
        )
        assertEquals(0, floored.finalPoints)
    }

    @Test
    fun resolveRoundOutcome_enforcesSingleLockPerTeam_andDeterministicFirstTeam() {
        val tiedClaimMs = MultiplayerScoring.resolveRoundOutcome(
            roundIndex = 2,
            difficultyLevel = 5,
            teamALock = VsRoundTeamLock(
                team = VsTeam.A,
                finderUid = "a1",
                wrongTaps = 1,
                elapsedMs = 12_000L,
                claimedAtMs = 5_000L
            ),
            teamBLock = VsRoundTeamLock(
                team = VsTeam.B,
                finderUid = "b1",
                wrongTaps = 0,
                elapsedMs = 9_000L,
                claimedAtMs = 5_000L
            )
        )
        // Same claimedAtMs -> faster elapsedMs (Team B) wins firstTeam
        assertEquals(VsTeam.B, tiedClaimMs.firstTeam)
        assertEquals(VsTeam.A, tiedClaimMs.rivalTeamWithGrace)
        assertEquals(5, tiedClaimMs.graceSecondsGranted)

        // Unclosed round (only Team A locked so far)
        val openRound = MultiplayerScoring.resolveRoundOutcome(
            roundIndex = 3,
            difficultyLevel = 5,
            teamALock = VsRoundTeamLock(
                team = VsTeam.A,
                finderUid = "a2",
                wrongTaps = 2,
                elapsedMs = 15_000L,
                claimedAtMs = 8_000L
            ),
            teamBLock = null
        )
        assertFalse(openRound.closed)
        assertEquals(9, openRound.graceSecondsGranted)
        assertEquals(VsTeam.B, openRound.rivalTeamWithGrace)
    }

    @Test
    fun resolveVsMatchOutcome_sumsPerCluePoints_withTieBreaksAndForfeit() {
        val r0 = MultiplayerScoring.resolveRoundOutcome(
            roundIndex = 0,
            difficultyLevel = 4,
            teamALock = VsRoundTeamLock(VsTeam.A, "a1", wrongTaps = 0, assistsUsed = 0, elapsedMs = 8_000L, claimedAtMs = 1_000L),
            teamBLock = VsRoundTeamLock(VsTeam.B, "b1", wrongTaps = 1, assistsUsed = 1, elapsedMs = 10_000L, claimedAtMs = 2_000L)
        )
        val r1 = MultiplayerScoring.resolveRoundOutcome(
            roundIndex = 1,
            difficultyLevel = 4,
            teamALock = VsRoundTeamLock(VsTeam.A, "a2", wrongTaps = 0, assistsUsed = 0, elapsedMs = 9_000L, claimedAtMs = 3_000L),
            teamBLock = VsRoundTeamLock(VsTeam.B, "b2", wrongTaps = 0, assistsUsed = 0, elapsedMs = 11_000L, claimedAtMs = 4_000L)
        )
        val pointsWin = MultiplayerScoring.resolveVsMatchOutcome(listOf(r0, r1))
        assertEquals(MultiplayerMatchWinner.SIDE_A, pointsWin.winner)
        assertEquals("points", pointsWin.reason)
        assertEquals(2, pointsWin.teamA.roundsWon)
        assertEquals(2, pointsWin.teamA.roundsLocked)
        assertEquals(320, pointsWin.teamA.totalPoints) // 160 + 160

        // Tied points & accuracy -> fewer assists wins
        val tieA = MultiplayerScoring.resolveRoundOutcome(
            roundIndex = 0,
            difficultyLevel = 0,
            teamALock = VsRoundTeamLock(VsTeam.A, "a1", wrongTaps = 0, assistsUsed = 2, elapsedMs = 5_000L, claimedAtMs = 1_000L),
            teamBLock = VsRoundTeamLock(VsTeam.B, "b1", wrongTaps = 0, assistsUsed = 0, elapsedMs = 5_000L, claimedAtMs = 2_000L)
        )
        val tieB = MultiplayerScoring.resolveRoundOutcome(
            roundIndex = 1,
            difficultyLevel = 0,
            teamALock = VsRoundTeamLock(VsTeam.A, "a1", wrongTaps = 0, assistsUsed = 0, elapsedMs = 5_000L, claimedAtMs = 4_000L),
            teamBLock = VsRoundTeamLock(VsTeam.B, "b1", wrongTaps = 0, assistsUsed = 1, elapsedMs = 5_000L, claimedAtMs = 3_000L)
        )
        val assistsWin = MultiplayerScoring.resolveVsMatchOutcome(listOf(tieA, tieB))
        assertEquals(assistsWin.teamA.totalPoints, assistsWin.teamB.totalPoints)
        assertEquals(MultiplayerMatchWinner.SIDE_B, assistsWin.winner)
        assertEquals("assists_tiebreak", assistsWin.reason)

        // Exact draw
        val drawRoundA = tieA.copy(
            teamALock = tieA.teamALock!!.copy(assistsUsed = 0),
            teamBLock = tieA.teamBLock!!.copy(assistsUsed = 0)
        )
        val drawRoundB = tieB.copy(
            teamALock = tieB.teamALock!!.copy(assistsUsed = 0),
            teamBLock = tieB.teamBLock!!.copy(assistsUsed = 0)
        )
        val exactDraw = MultiplayerScoring.resolveVsMatchOutcome(listOf(drawRoundA, drawRoundB))
        assertEquals(MultiplayerMatchWinner.DRAW, exactDraw.winner)
        assertEquals("exact_draw", exactDraw.reason)

        // Forfeit overrides points lead
        val forfeitOutcome = MultiplayerScoring.resolveVsMatchOutcome(listOf(r0, r1), teamAForfeited = true)
        assertEquals(MultiplayerMatchWinner.SIDE_B, forfeitOutcome.winner)
        assertEquals("forfeit", forfeitOutcome.reason)
    }

    @Test
    fun assists_blockRevealer_useHuntFreeAllowance_andDoubleInDiamonds() {
        assertFalse(MultiplayerScoring.isAssistAllowedInVsMode(VsAssistType.REVEALER))
        assertTrue(MultiplayerScoring.isAssistAllowedInVsMode(VsAssistType.HINT))
        assertTrue(MultiplayerScoring.isAssistAllowedInVsMode(VsAssistType.CLUE_HELPER))

        val revealerQuote = MultiplayerScoring.quoteVsAssist(
            assistType = VsAssistType.REVEALER,
            difficultyLevel = 10,
            freeUsedCount = 0,
            extraPaidUsedSoFar = 0
        )
        assertFalse(revealerQuote.allowed)
        assertEquals("revealer_disabled", revealerQuote.reason)
        assertEquals(0, revealerQuote.diamondCost)

        // LV 5 Hunt quota: 3 hints, 2 clue helpers
        val quotaLv5 = HuntDifficultyCatalog.freeAssistQuotaFor(5)
        assertEquals(3, quotaLv5.hints)
        assertEquals(2, quotaLv5.clueHelpers)

        val freeHint = MultiplayerScoring.quoteVsAssist(VsAssistType.HINT, 5, freeUsedCount = 2, extraPaidUsedSoFar = 0)
        assertTrue(freeHint.allowed)
        assertTrue(freeHint.usesFreeAllowance)
        assertEquals(0, freeHint.diamondCost)

        val paid1 = MultiplayerScoring.quoteVsAssist(VsAssistType.HINT, 5, freeUsedCount = 3, extraPaidUsedSoFar = 0)
        val paid2 = MultiplayerScoring.quoteVsAssist(VsAssistType.HINT, 5, freeUsedCount = 3, extraPaidUsedSoFar = 1)
        val paid3 = MultiplayerScoring.quoteVsAssist(VsAssistType.CLUE_HELPER, 5, freeUsedCount = 2, extraPaidUsedSoFar = 2)
        val paid4 = MultiplayerScoring.quoteVsAssist(VsAssistType.CLUE_HELPER, 5, freeUsedCount = 2, extraPaidUsedSoFar = 3)
        assertFalse(paid1.usesFreeAllowance)
        assertEquals(1, paid1.diamondCost)
        assertEquals(2, paid2.diamondCost)
        assertEquals(4, paid3.diamondCost)
        assertEquals(8, paid4.diamondCost)
        // Safety cap prevents overflow
        assertEquals(1024, MultiplayerScoring.extraAssistDiamondCost(99))
    }

    @Test
    fun onlineMatchReward_enforcesDailyCap_perOpponentCap_genuinePlay_andTvTBonus() {
        // Normal PvP LV 6 win
        val pvpWin = MultiplayerScoring.evaluateOnlineMatchReward(
            isWinner = true,
            isDraw = false,
            isTvT = false,
            difficultyLevel = 6,
            roundsCompleted = 5,
            elapsedMs = 45_000L
        )
        assertTrue(pvpWin.eligible)
        assertTrue(pvpWin.consumesDailyWinSlot)
        assertEquals(VsModeConstants.winCoinsFor(6, isTvT = false), pvpWin.coinsAwarded)
        assertEquals(2, pvpWin.diamondsAwarded)
        assertEquals(VsModeConstants.MAX_REWARDED_WINS_PER_DAY - 1, pvpWin.remainingDailyWins)
        assertEquals(VsModeConstants.MAX_REWARDED_WINS_PER_OPPONENT_PER_DAY - 1, pvpWin.remainingVsOpponent)

        // TvT win pays bonus coins and LV 10 pays 3 diamonds
        val tvtWin = MultiplayerScoring.evaluateOnlineMatchReward(
            isWinner = true,
            isDraw = false,
            isTvT = true,
            difficultyLevel = 10,
            roundsCompleted = 8,
            elapsedMs = 90_000L
        )
        assertEquals(VsModeConstants.winCoinsFor(10, isTvT = false) + VsModeConstants.TVT_BONUS_COINS, tvtWin.coinsAwarded)
        assertEquals(3, tvtWin.diamondsAwarded)

        // Instant opponent forfeit rejected
        val instantForfeit = MultiplayerScoring.evaluateOnlineMatchReward(
            isWinner = true,
            isDraw = false,
            isTvT = false,
            difficultyLevel = 5,
            roundsCompleted = 1,
            elapsedMs = 5_000L,
            forfeitedByOpponent = true
        )
        assertFalse(instantForfeit.eligible)
        assertEquals("opponent_instant_forfeit", instantForfeit.reason)
        assertEquals(0, instantForfeit.coinsAwarded)
        assertEquals(0, instantForfeit.diamondsAwarded)

        // Self forfeit rejected
        val selfForfeit = MultiplayerScoring.evaluateOnlineMatchReward(
            isWinner = false,
            isDraw = false,
            isTvT = false,
            difficultyLevel = 5,
            roundsCompleted = 5,
            elapsedMs = 60_000L,
            forfeitedBySelf = true
        )
        assertFalse(selfForfeit.eligible)
        assertEquals("forfeited_by_self", selfForfeit.reason)

        // Per-opponent cap blocks farming same friend
        val oppCapped = MultiplayerScoring.evaluateOnlineMatchReward(
            isWinner = true,
            isDraw = false,
            isTvT = false,
            difficultyLevel = 5,
            roundsCompleted = 5,
            elapsedMs = 60_000L,
            dailyRewardedWinsToday = 2,
            opponentRewardedWinsToday = VsModeConstants.MAX_REWARDED_WINS_PER_OPPONENT_PER_DAY
        )
        assertFalse(oppCapped.eligible)
        assertEquals("opponent_daily_cap_reached", oppCapped.reason)
        assertEquals(0, oppCapped.remainingVsOpponent)

        // Daily cap blocks further rewarded wins
        val dailyCapped = MultiplayerScoring.evaluateOnlineMatchReward(
            isWinner = true,
            isDraw = false,
            isTvT = false,
            difficultyLevel = 5,
            roundsCompleted = 5,
            elapsedMs = 60_000L,
            dailyRewardedWinsToday = VsModeConstants.MAX_REWARDED_WINS_PER_DAY,
            opponentRewardedWinsToday = 0
        )
        assertFalse(dailyCapped.eligible)
        assertEquals("daily_cap_reached", dailyCapped.reason)
        assertEquals(0, dailyCapped.remainingDailyWins)

        // Draw gives consolation coins only, does NOT consume a win slot
        val drawReward = MultiplayerScoring.evaluateOnlineMatchReward(
            isWinner = false,
            isDraw = true,
            isTvT = false,
            difficultyLevel = 5,
            roundsCompleted = 4,
            elapsedMs = 50_000L,
            dailyRewardedWinsToday = 1
        )
        assertTrue(drawReward.eligible)
        assertFalse(drawReward.consumesDailyWinSlot)
        assertTrue(drawReward.coinsAwarded > 0)
        assertEquals(0, drawReward.diamondsAwarded)
        assertEquals(VsModeConstants.MAX_REWARDED_WINS_PER_DAY - 1, drawReward.remainingDailyWins)
    }

    @Test
    fun smoothAccuracy_99Beats91WithNoFlatStepTie() {
        val pts99 = MultiplayerScoring.calculatePlayerPoints(
            targetWordCount = 5_000,
            difficultyLevel = 5,
            foundWords = 10,
            totalTargetWords = 10,
            accuracyPct = 99,
            hintsUsed = 0
        )
        val pts91 = MultiplayerScoring.calculatePlayerPoints(
            targetWordCount = 5_000,
            difficultyLevel = 5,
            foundWords = 10,
            totalTargetWords = 10,
            accuracyPct = 91,
            hintsUsed = 0
        )
        val pts100 = MultiplayerScoring.calculatePlayerPoints(
            targetWordCount = 5_000,
            difficultyLevel = 5,
            foundWords = 10,
            totalTargetWords = 10,
            accuracyPct = 100,
            hintsUsed = 0
        )
        assertTrue("Expected 99% ($pts99) to beat 91% ($pts91)", pts99 > pts91)
        assertTrue("Expected 100% ($pts100) to beat 99% ($pts99)", pts100 > pts99)
    }

    @Test
    fun hintPenalty_andPartialProgressScoring() {
        val zeroHints = MultiplayerScoring.calculatePlayerPoints(
            targetWordCount = 10_000,
            difficultyLevel = 6,
            foundWords = 12,
            totalTargetWords = 12,
            accuracyPct = 95,
            hintsUsed = 0
        )
        val oneHint = MultiplayerScoring.calculatePlayerPoints(
            targetWordCount = 10_000,
            difficultyLevel = 6,
            foundWords = 12,
            totalTargetWords = 12,
            accuracyPct = 95,
            hintsUsed = 1
        )
        val fiveHints = MultiplayerScoring.calculatePlayerPoints(
            targetWordCount = 10_000,
            difficultyLevel = 6,
            foundWords = 12,
            totalTargetWords = 12,
            accuracyPct = 95,
            hintsUsed = 5
        )
        assertTrue(zeroHints > oneHint)
        assertTrue(oneHint > fiveHints)

        // Floor for hint factor at heavy hint usage stays 0.60
        assertEquals(0.60, MultiplayerScoring.hintFactorFor(20), 0.0001)

        // Partial progress (half words found) earns ~half points on disconnect/timeout
        val halfFound = MultiplayerScoring.calculatePlayerPoints(
            targetWordCount = 10_000,
            difficultyLevel = 6,
            foundWords = 6,
            totalTargetWords = 12,
            accuracyPct = 95,
            hintsUsed = 0
        )
        assertTrue(halfFound in ((zeroHints / 2) - 1)..((zeroHints / 2) + 1))

        val zeroFound = MultiplayerScoring.calculatePlayerPoints(
            targetWordCount = 30_000,
            difficultyLevel = 10,
            foundWords = 0,
            totalTargetWords = 15,
            accuracyPct = 0,
            hintsUsed = 0
        )
        assertEquals(0, zeroFound)
    }

    @Test
    fun wordCountAndDifficultyScaling_covers2kTo30k() {
        val shortEasy = MultiplayerScoring.calculatePlayerPoints(2_000, 0, 8, 8, 100, 0)
        val midMod = MultiplayerScoring.calculatePlayerPoints(15_000, 5, 8, 8, 100, 0)
        val longHard = MultiplayerScoring.calculatePlayerPoints(30_000, 10, 8, 8, 100, 0)
        assertTrue(shortEasy < midMod)
        assertTrue(midMod < longHard)
        assertEquals(200, MultiplayerScoring.basePointsForWordCount(100)) // clamped to 2k
        assertEquals(1_200, MultiplayerScoring.basePointsForWordCount(99_000)) // clamped to 30k
    }

    @Test
    fun compareResults_pointsAccuracyHintsSpeedAndExactDraw() {
        val base = MultiplayerPlayerResult("a", finalPoints = 1000, accuracyPct = 95, hintsUsed = 1, elapsedSeconds = 120)

        // Higher points wins
        val higherPts = base.copy(uid = "b", finalPoints = 1001, accuracyPct = 80, hintsUsed = 3, elapsedSeconds = 300)
        assertTrue(MultiplayerScoring.compareResults(higherPts, base) > 0)

        // Tied points -> higher accuracy wins
        val higherAcc = base.copy(uid = "b", accuracyPct = 96, hintsUsed = 2, elapsedSeconds = 200)
        assertTrue(MultiplayerScoring.compareResults(higherAcc, base) > 0)

        // Tied points & accuracy -> fewer hints wins
        val fewerHints = base.copy(uid = "b", hintsUsed = 0, elapsedSeconds = 200)
        assertTrue(MultiplayerScoring.compareResults(fewerHints, base) > 0)

        // Tied points, accuracy & hints -> faster time wins
        val faster = base.copy(uid = "b", elapsedSeconds = 119)
        assertTrue(MultiplayerScoring.compareResults(faster, base) > 0)

        // Exact tie -> DRAW
        val clone = base.copy(uid = "b")
        assertEquals(0, MultiplayerScoring.compareResults(base, clone))
        assertEquals(MultiplayerMatchWinner.DRAW, MultiplayerScoring.resolveDuelOutcome(base, clone))

        // Forfeit loses to active player even if forfeited player had more points
        val forfeited = higherPts.copy(forfeited = true)
        assertTrue(MultiplayerScoring.compareResults(base, forfeited) > 0)
    }

    @Test
    fun resolveTeamOutcome_sumsScoresBreaksTiesAndHandlesDraw() {
        val a1 = MultiplayerPlayerResult("a1", finalPoints = 700, accuracyPct = 94, hintsUsed = 0, elapsedSeconds = 140)
        val a2 = MultiplayerPlayerResult("a2", finalPoints = 500, accuracyPct = 90, hintsUsed = 1, elapsedSeconds = 150)
        val b1 = MultiplayerPlayerResult("b1", finalPoints = 650, accuracyPct = 92, hintsUsed = 0, elapsedSeconds = 120)
        val b2 = MultiplayerPlayerResult("b2", finalPoints = 500, accuracyPct = 88, hintsUsed = 2, elapsedSeconds = 130)

        val pointsWin = MultiplayerScoring.resolveTeamOutcome(listOf(a1, a2), listOf(b1, b2))
        assertEquals(MultiplayerMatchWinner.SIDE_A, pointsWin.winner)
        assertEquals("points", pointsWin.reason)
        assertEquals(1200, pointsWin.teamA.totalPoints)
        assertEquals(1150, pointsWin.teamB.totalPoints)

        // Same total points, B wins on speed tie-break
        val c1 = a1.copy(uid = "c1", elapsedSeconds = 110)
        val c2 = a2.copy(uid = "c2", elapsedSeconds = 120)
        val speedWin = MultiplayerScoring.resolveTeamOutcome(listOf(a1, a2), listOf(c1, c2))
        assertEquals(MultiplayerMatchWinner.SIDE_B, speedWin.winner)
        assertEquals("speed_tiebreak", speedWin.reason)

        // Exact draw
        val draw = MultiplayerScoring.resolveTeamOutcome(listOf(a1, a2), listOf(a1.copy(uid = "d1"), a2.copy(uid = "d2")))
        assertEquals(MultiplayerMatchWinner.DRAW, draw.winner)
        assertEquals("exact_draw", draw.reason)
    }

    @Test
    fun freeDuelWinnerCoins_andTvTPayoutRules() {
        assertEquals(25, MultiplayerScoring.freeDuelWinnerCoins(targetWordCount = 2_000, rewardedTodayCount = 0))
        assertEquals(120, MultiplayerScoring.freeDuelWinnerCoins(targetWordCount = 30_000, rewardedTodayCount = 4))
        assertEquals(
            0,
            MultiplayerScoring.freeDuelWinnerCoins(
                targetWordCount = 30_000,
                rewardedTodayCount = MultiplayerSpec.MAX_REWARDED_FREE_DUELS_PER_DAY
            )
        )
        assertEquals(
            0,
            MultiplayerScoring.freeDuelWinnerCoins(
                targetWordCount = 10_000,
                rewardedTodayCount = 0,
                qualifiesForReward = false
            )
        )

        // 50c TvT -> 0% rake (200c pot, 100c per winner)
        val stake50 = MultiplayerScoring.calculateTvTPayout(stakePerPlayer = 50)
        assertEquals(200, stake50.grossPot)
        assertEquals(0, stake50.rakePercent)
        assertEquals(100, stake50.payoutPerWinner)

        // 100c TvT -> 5% rake (400c pot, 20c rake, 380c net, 190c per winner)
        val stake100 = MultiplayerScoring.calculateTvTPayout(stakePerPlayer = 100)
        assertEquals(400, stake100.grossPot)
        assertEquals(5, stake100.rakePercent)
        assertEquals(20, stake100.rakeCoins)
        assertEquals(380, stake100.netPot)
        assertEquals(190, stake100.payoutPerWinner)

        // Draw / cancel -> full refund, 0 rake
        val drawRefund = MultiplayerScoring.calculateTvTPayout(stakePerPlayer = 200, isDrawOrCancelled = true)
        assertEquals(0, drawRefund.rakeCoins)
        assertEquals(200, drawRefund.refundPerPlayer)
    }
}
