package com.example

import com.example.data.remote.firebase.MultiplayerConstants
import com.example.domain.engine.VsTeam
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiplayerRoundTransitionTest {

    @Test
    fun firstLock_setsGraceWindowAndLeavesRivalUnlocked() {
        val (round, res) = MultiplayerConstants.computeRoundClaimTransition(
            existing = null,
            roundIndex = 0,
            memberUids = listOf("a1", "b1"),
            difficultyLevel = 4,
            team = VsTeam.A,
            finderUid = "a1",
            wrongTaps = 3,
            assistsUsed = 1,
            extraPaidAssistsUsed = 0,
            elapsedMs = 9_500L,
            nowMs = 1_000_000L
        )

        assertTrue(res.claimed)
        assertTrue(res.isFirstFinder)
        assertFalse(res.roundClosed)
        assertEquals(11, res.graceSecondsGranted) // 5 + 3*2
        assertEquals(1_011_000L, res.graceEndsAtMs)

        assertTrue(round.teamALocked)
        assertEquals("a1", round.teamAFinderUid)
        assertEquals(11, round.graceSecondsGranted)
        assertEquals("B", round.rivalTeamWithGrace)
        assertFalse(round.closed)

        assertFalse(round.teamBLocked)
        assertNull(round.teamBFinderUid)
        assertEquals(0, round.teamBPoints)
        assertNull(round.teamBClaimedAtMs)
    }

    @Test
    fun secondLockBySameTeam_isRejectedWithoutMutatingFirstFinder() {
        val (firstRound, _) = MultiplayerConstants.computeRoundClaimTransition(
            existing = null,
            roundIndex = 1,
            memberUids = listOf("a1", "a2", "b1", "b2"),
            difficultyLevel = 6,
            team = VsTeam.A,
            finderUid = "a1",
            wrongTaps = 0,
            assistsUsed = 0,
            extraPaidAssistsUsed = 0,
            elapsedMs = 7_000L,
            nowMs = 2_000_000L
        )

        val (sameRound, duplicateRes) = MultiplayerConstants.computeRoundClaimTransition(
            existing = firstRound,
            roundIndex = 1,
            memberUids = listOf("a1", "a2", "b1", "b2"),
            difficultyLevel = 6,
            team = VsTeam.A,
            finderUid = "a2",
            wrongTaps = 0,
            assistsUsed = 0,
            extraPaidAssistsUsed = 0,
            elapsedMs = 8_000L,
            nowMs = 2_001_000L
        )

        assertFalse(duplicateRes.claimed)
        assertTrue(duplicateRes.alreadyLocked)
        assertEquals("a1", sameRound.teamAFinderUid)
        assertEquals(firstRound.teamAPoints, sameRound.teamAPoints)
        assertEquals(firstRound.graceSecondsGranted, sameRound.graceSecondsGranted)
    }

    @Test
    fun rivalLockInsideGrace_preservesTeamAAndGrace_closesRound_andBeatsSpammer() {
        val (afterSpamA, firstRes) = MultiplayerConstants.computeRoundClaimTransition(
            existing = null,
            roundIndex = 2,
            memberUids = listOf("a1", "b1"),
            difficultyLevel = 0,
            team = VsTeam.A,
            finderUid = "a1",
            wrongTaps = 5,
            assistsUsed = 0,
            extraPaidAssistsUsed = 0,
            elapsedMs = 4_000L,
            nowMs = 3_000_000L
        )

        val (closedRound, secondRes) = MultiplayerConstants.computeRoundClaimTransition(
            existing = afterSpamA,
            roundIndex = 2,
            memberUids = listOf("a1", "b1"),
            difficultyLevel = 0,
            team = VsTeam.B,
            finderUid = "b1",
            wrongTaps = 0,
            assistsUsed = 0,
            extraPaidAssistsUsed = 0,
            elapsedMs = 12_000L,
            nowMs = 3_008_000L
        )

        assertTrue(firstRes.claimed)
        assertTrue(secondRes.claimed)
        assertFalse(secondRes.isFirstFinder)
        assertTrue(secondRes.roundClosed)

        // Team A fields preserved verbatim (firestore.rules isTeamAUnchanged parity)
        assertEquals(afterSpamA.teamAFinderUid, closedRound.teamAFinderUid)
        assertEquals(afterSpamA.teamAPoints, closedRound.teamAPoints)
        assertEquals(afterSpamA.teamAWrongTaps, closedRound.teamAWrongTaps)
        assertEquals(afterSpamA.teamAClaimedAtMs, closedRound.teamAClaimedAtMs)

        // Grace metadata preserved verbatim
        assertEquals(15, closedRound.graceSecondsGranted)
        assertEquals("B", closedRound.rivalTeamWithGrace)
        assertTrue(closedRound.closed)

        // Clean steal crushes spam
        assertEquals(25, closedRound.teamAPoints)
        assertEquals(100, closedRound.teamBPoints)

        // Cannot write again once closed
        val (_, afterCloseRes) = MultiplayerConstants.computeRoundClaimTransition(
            existing = closedRound,
            roundIndex = 2,
            memberUids = listOf("a1", "b1"),
            difficultyLevel = 0,
            team = VsTeam.B,
            finderUid = "b1",
            wrongTaps = 0,
            assistsUsed = 0,
            extraPaidAssistsUsed = 0,
            elapsedMs = 13_000L,
            nowMs = 3_009_000L
        )
        assertFalse(afterCloseRes.claimed)
        assertTrue(afterCloseRes.roundAlreadyClosed)
    }

    @Test
    fun winnerTeamFromPoints_handlesPointsDrawAndForfeit() {
        assertEquals("A", MultiplayerConstants.winnerTeamFromPoints(300, 200))
        assertEquals("B", MultiplayerConstants.winnerTeamFromPoints(200, 300))
        assertEquals("DRAW", MultiplayerConstants.winnerTeamFromPoints(250, 250))
        assertEquals("B", MultiplayerConstants.winnerTeamFromPoints(500, 100, forfeitedTeam = "A"))
        assertEquals("A", MultiplayerConstants.winnerTeamFromPoints(100, 500, forfeitedTeam = "B"))
    }

    @Test
    fun compactMapRoundTrip_matchesRulesSchemaWith18KeysAndNoSubcollectionMetadata() {
        val (round, _) = MultiplayerConstants.computeRoundClaimTransition(
            existing = null,
            roundIndex = 3,
            memberUids = listOf("a1", "b1"),
            difficultyLevel = 5,
            team = VsTeam.A,
            finderUid = "a1",
            wrongTaps = 2,
            assistsUsed = 1,
            extraPaidAssistsUsed = 0,
            elapsedMs = 8_500L,
            nowMs = 4_000_000L
        )

        val compact = round.toCompactMap()
        assertEquals(18, compact.size)
        assertFalse(compact.containsKey("memberUids"))
        assertFalse(compact.containsKey("createdAt"))
        assertFalse(compact.containsKey("updatedAt"))

        val decoded = com.example.data.remote.firebase.MultiplayerRoundDoc.fromCompactMap(
            map = compact,
            fallbackRoundIndex = 3,
            memberUids = listOf("a1", "b1")
        )
        assertEquals(round, decoded)
    }
}
