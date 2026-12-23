package com.example

import com.example.domain.engine.MultiplayerMatchWinner
import com.example.domain.engine.MultiplayerPlayerResult
import com.example.domain.engine.MultiplayerScoring
import com.example.domain.model.MultiplayerSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiplayerScoringTest {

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
