package com.example

import com.example.domain.engine.GlobalChallengeEngine
import com.example.domain.engine.GlobalChallengeSpec
import com.example.domain.engine.HuntDifficultyCatalog
import com.example.domain.engine.RankBadgeEngine
import com.example.domain.model.LevelSpec
import com.example.domain.model.WordClueKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlobalChallengeEngineTest {

    @Test
    fun attemptGate_enforcesFreeThen5Then10ThenLockedOut() {
        val today = "2026-12-28"
        val t1 = GlobalChallengeEngine.evaluateAttemptAccess(
            storedDateKey = "",
            currentUtcDateKey = today,
            storedAttemptsUsed = 0,
            storedCompleted = false
        )
        assertTrue(t1.canStart)
        assertEquals(1, t1.nextAttemptNumber)
        assertEquals(0, t1.diamondCost)
        assertEquals(3, t1.attemptsRemaining)

        val t2 = GlobalChallengeEngine.evaluateAttemptAccess(
            storedDateKey = today,
            currentUtcDateKey = today,
            storedAttemptsUsed = 1,
            storedCompleted = false
        )
        assertTrue(t2.canStart)
        assertEquals(2, t2.nextAttemptNumber)
        assertEquals(5, t2.diamondCost)
        assertEquals(2, t2.attemptsRemaining)

        val t3 = GlobalChallengeEngine.evaluateAttemptAccess(
            storedDateKey = today,
            currentUtcDateKey = today,
            storedAttemptsUsed = 2,
            storedCompleted = false
        )
        assertTrue(t3.canStart)
        assertEquals(3, t3.nextAttemptNumber)
        assertEquals(10, t3.diamondCost)
        assertEquals(1, t3.attemptsRemaining)

        val locked = GlobalChallengeEngine.evaluateAttemptAccess(
            storedDateKey = today,
            currentUtcDateKey = today,
            storedAttemptsUsed = 3,
            storedCompleted = false
        )
        assertFalse(locked.canStart)
        assertTrue(locked.isLockedOut)
        assertEquals(0, locked.attemptsRemaining)

        val completed = GlobalChallengeEngine.evaluateAttemptAccess(
            storedDateKey = today,
            currentUtcDateKey = today,
            storedAttemptsUsed = 1,
            storedCompleted = true
        )
        assertFalse(completed.canStart)
        assertTrue(completed.isAlreadyCompleted)
        assertFalse(completed.isLockedOut)

        // Next UTC day resets cleanly
        val nextDay = GlobalChallengeEngine.evaluateAttemptAccess(
            storedDateKey = today,
            currentUtcDateKey = "2026-12-29",
            storedAttemptsUsed = 3,
            storedCompleted = false
        )
        assertTrue(nextDay.canStart)
        assertEquals(0, nextDay.diamondCost)
        assertEquals(1, nextDay.nextAttemptNumber)
    }

    @Test
    fun dailySpec_matches20kWords_30Clues_lv4ClueKinds_lv10Assists() {
        val spec = LevelSpec.forDailyChallenge(dayNumber = 42)
        val lv4 = HuntDifficultyCatalog.specFor(customLevel = 4)
        assertEquals(20_000, spec.maxPassageWords)
        assertEquals(30, spec.targetWordCount)
        assertEquals(lv4.allowedClueKinds, spec.allowedClueKinds)
        assertTrue(WordClueKind.SYNONYM in spec.allowedClueKinds)
        assertTrue(WordClueKind.CONTEXT in spec.allowedClueKinds)

        val quota = GlobalChallengeSpec.freeAssistQuota()
        assertEquals(5, quota.hints)
        assertEquals(4, quota.clueHelpers)
        assertEquals(2, quota.revealers)
        assertEquals(11, quota.total)
        assertFalse(GlobalChallengeEngine.allFreeAssistsExhausted(5, 4, 1))
        assertTrue(GlobalChallengeEngine.allFreeAssistsExhausted(5, 4, 2))
    }

    @Test
    fun scoreAndRankBadge_stayBoundedAndMonotonic() {
        val perfectFast = GlobalChallengeEngine.calculateScore(100, 300, 0, 0)
        val slowerWithHints = GlobalChallengeEngine.calculateScore(85, 1800, 6, 0)
        val adAssisted = GlobalChallengeEngine.calculateScore(85, 1800, 6, 1)
        assertTrue(perfectFast in 0..GlobalChallengeSpec.MAX_SCORE)
        assertTrue(perfectFast > slowerWithHints)
        assertTrue(slowerWithHints > adAssisted)

        assertEquals("Novice", RankBadgeEngine.resolveBadge(0, 0, 0, 0).tierName)
        assertEquals("Reader", RankBadgeEngine.resolveBadge(40, 2, 0, 0).tierName)
        assertEquals("Sleuth", RankBadgeEngine.resolveBadge(100, 5, 100, 0).tierName)
        assertEquals("Scholar", RankBadgeEngine.resolveBadge(250, 10, 100, 0).tierName)
        assertEquals("Grandmaster", RankBadgeEngine.resolveBadge(500, 20, 200, 10).tierName)
    }

    @Test
    fun utcDateKey_andDaySeed_areDeterministic() {
        val fixedMs = 1_766_900_000_000L // fixed UTC epoch
        val k1 = GlobalChallengeSpec.utcDateKey(fixedMs)
        val k2 = GlobalChallengeSpec.utcDateKey(fixedMs)
        assertEquals(k1, k2)
        assertTrue(Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(k1))
        assertEquals(GlobalChallengeSpec.utcDaySeed(k1), GlobalChallengeSpec.utcDaySeed(k2))
        assertTrue(GlobalChallengeSpec.secondsUntilNextUtcMidnight(fixedMs) in 0L..86_400L)
    }

    @Test
    fun localMidnight_resetsAtPlayerTimezoneMidnight() {
        val ist = java.util.TimeZone.getTimeZone("Asia/Kolkata") // UTC+05:30
        val pst = java.util.TimeZone.getTimeZone("America/Los_Angeles") // UTC-08:00 in Dec
        val kiritimati = java.util.TimeZone.getTimeZone("Pacific/Kiritimati") // UTC+14:00

        // 2026-12-27 18:29:59 UTC == 2026-12-27 23:59:59 IST == 2026-12-28 08:29:59 UTC+14
        val beforeIstMidnight = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            set(2026, java.util.Calendar.DECEMBER, 27, 18, 29, 59)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val afterIstMidnight = beforeIstMidnight + 2_000L // 2026-12-28 00:00:01 IST

        assertEquals("2026-12-27", GlobalChallengeSpec.localDateKey(beforeIstMidnight, ist))
        assertEquals("2026-12-28", GlobalChallengeSpec.localDateKey(afterIstMidnight, ist))
        assertEquals("2026-12-27", GlobalChallengeSpec.yesterdayLocalDateKey(afterIstMidnight, ist))
        assertEquals(1L, GlobalChallengeSpec.secondsUntilNextLocalMidnight(beforeIstMidnight, ist))

        // At the exact same instant, PST is still on 2026-12-27 and Kiritimati is already on 2026-12-28
        assertEquals("2026-12-27", GlobalChallengeSpec.localDateKey(beforeIstMidnight, pst))
        assertEquals("2026-12-28", GlobalChallengeSpec.localDateKey(beforeIstMidnight, kiritimati))

        // Attempt gate flips straight to Attempt #1 Free at local midnight
        val lockedBefore = GlobalChallengeEngine.evaluateAttemptAccess(
            storedDateKey = "2026-12-27",
            currentUtcDateKey = GlobalChallengeSpec.localDateKey(beforeIstMidnight, ist),
            storedAttemptsUsed = 3,
            storedCompleted = false
        )
        val freeAfter = GlobalChallengeEngine.evaluateAttemptAccess(
            storedDateKey = "2026-12-27",
            currentUtcDateKey = GlobalChallengeSpec.localDateKey(afterIstMidnight, ist),
            storedAttemptsUsed = 3,
            storedCompleted = false
        )
        assertTrue(lockedBefore.isLockedOut)
        assertTrue(freeAfter.canStart)
        assertEquals(0, freeAfter.diamondCost)
        assertEquals(1, freeAfter.nextAttemptNumber)

        // DST spring-forward check (America/Los_Angeles 2026-03-08 is a 23-hour day)
        val afterDst = java.util.Calendar.getInstance(pst).apply {
            set(2026, java.util.Calendar.MARCH, 9, 0, 5, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals("2026-03-09", GlobalChallengeSpec.localDateKey(afterDst, pst))
        assertEquals("2026-03-08", GlobalChallengeSpec.yesterdayLocalDateKey(afterDst, pst))
    }
}
