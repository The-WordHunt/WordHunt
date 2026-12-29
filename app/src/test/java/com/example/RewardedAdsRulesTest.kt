package com.example

import com.example.domain.engine.GlobalChallengeSpec
import com.example.domain.model.MonthlyCheckInSpec
import com.example.domain.model.ReadingPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RewardedAdsRulesTest {

    @Test
    fun dailyChallengeAdCap_allowsFirstEightAndBlocksNinth() {
        assertEquals(8, GlobalChallengeSpec.MAX_AD_ASSISTS_PER_DAY)
        for (used in 0..7) {
            assertTrue("Expected used=$used to be allowed", GlobalChallengeSpec.canWatchAdAssist(true, used))
            assertEquals(8 - used, GlobalChallengeSpec.remainingDailyAdAssists(used))
        }
        assertFalse(GlobalChallengeSpec.canWatchAdAssist(true, 8))
        assertFalse(GlobalChallengeSpec.canWatchAdAssist(true, 12))
        assertEquals(0, GlobalChallengeSpec.remainingDailyAdAssists(8))
        assertEquals(0, GlobalChallengeSpec.remainingDailyAdAssists(12))
    }

    @Test
    fun huntModeAdAssists_areNotCappedByDailyLimit() {
        assertTrue(GlobalChallengeSpec.canWatchAdAssist(isDailyChallenge = false, adAssistsUsed = 0))
        assertTrue(GlobalChallengeSpec.canWatchAdAssist(isDailyChallenge = false, adAssistsUsed = 8))
        assertTrue(GlobalChallengeSpec.canWatchAdAssist(isDailyChallenge = false, adAssistsUsed = 50))
    }

    @Test
    fun monthlyAdRecovery_enforcesThreePerDayAndResetsOnNextLocalDay() {
        assertEquals(3, MonthlyCheckInSpec.MAX_AD_RECOVERIES_PER_DAY)
        assertEquals(15, MonthlyCheckInSpec.MAX_AD_RECOVERIES_PER_CYCLE)

        val day1AfterTwo = MonthlyCheckInSpec.evaluateAdRecoveryEligibility(
            storedDateKey = "2026-12-01",
            currentLocalDateKey = "2026-12-01",
            storedTodayCount = 2,
            storedCycleCount = 2
        )
        assertTrue(day1AfterTwo.canRecover)
        assertEquals(1, day1AfterTwo.todayRemaining)
        assertEquals(13, day1AfterTwo.cycleRemaining)
        assertNull(day1AfterTwo.blockReason)

        val day1AfterThree = MonthlyCheckInSpec.evaluateAdRecoveryEligibility(
            storedDateKey = "2026-12-01",
            currentLocalDateKey = "2026-12-01",
            storedTodayCount = 3,
            storedCycleCount = 3
        )
        assertFalse(day1AfterThree.canRecover)
        assertEquals(0, day1AfterThree.todayRemaining)
        assertEquals(12, day1AfterThree.cycleRemaining)
        assertNotNull(day1AfterThree.blockReason)

        val day2Start = MonthlyCheckInSpec.evaluateAdRecoveryEligibility(
            storedDateKey = "2026-12-01",
            currentLocalDateKey = "2026-12-02",
            storedTodayCount = 3,
            storedCycleCount = 3
        )
        assertTrue(day2Start.canRecover)
        assertEquals(0, day2Start.todayUsed)
        assertEquals(3, day2Start.todayRemaining)
        assertEquals(3, day2Start.cycleUsed)
        assertEquals(12, day2Start.cycleRemaining)
    }

    @Test
    fun monthlyAdRecovery_twelveMissedDaysTakeFourDaysAtThreePerDay() {
        var cycleUsed = 0
        val daysNeeded = 4
        for (dayIndex in 1..daysNeeded) {
            val dateKey = "2026-12-0$dayIndex"
            var todayUsed = 0
            repeat(3) {
                val status = MonthlyCheckInSpec.evaluateAdRecoveryEligibility(
                    storedDateKey = dateKey,
                    currentLocalDateKey = dateKey,
                    storedTodayCount = todayUsed,
                    storedCycleCount = cycleUsed
                )
                assertTrue("Day $dayIndex ad ${todayUsed + 1} should be allowed", status.canRecover)
                todayUsed += 1
                cycleUsed += 1
            }
            val fourthAttempt = MonthlyCheckInSpec.evaluateAdRecoveryEligibility(
                storedDateKey = dateKey,
                currentLocalDateKey = dateKey,
                storedTodayCount = todayUsed,
                storedCycleCount = cycleUsed
            )
            assertFalse("4th ad on day $dayIndex must be blocked", fourthAttempt.canRecover)
        }
        assertEquals(12, cycleUsed)
        val remaining = MonthlyCheckInSpec.evaluateAdRecoveryEligibility(
            storedDateKey = "2026-12-04",
            currentLocalDateKey = "2026-12-05",
            storedTodayCount = 3,
            storedCycleCount = cycleUsed
        )
        assertTrue(remaining.canRecover)
        assertEquals(3, remaining.cycleRemaining)
    }

    @Test
    fun monthlyAdRecovery_blocksAfterFifteenInCycleAndResetsOnNewCycle() {
        val capped = MonthlyCheckInSpec.evaluateAdRecoveryEligibility(
            storedDateKey = "2026-12-05",
            currentLocalDateKey = "2026-12-06",
            storedTodayCount = 3,
            storedCycleCount = 15,
            cycleRolledOver = false
        )
        assertFalse(capped.canRecover)
        assertEquals(0, capped.cycleRemaining)
        assertTrue(capped.blockReason.orEmpty().contains("15/15"))

        val rolledOver = MonthlyCheckInSpec.evaluateAdRecoveryEligibility(
            storedDateKey = "2026-12-05",
            currentLocalDateKey = "2027-01-05",
            storedTodayCount = 3,
            storedCycleCount = 15,
            cycleRolledOver = true
        )
        assertTrue(rolledOver.canRecover)
        assertEquals(0, rolledOver.cycleUsed)
        assertEquals(15, rolledOver.cycleRemaining)
        assertEquals(3, rolledOver.todayRemaining)
    }

    @Test
    fun readingPreferences_monthlyAdRecoveryStatus_resetsWhenCycleAdvances() {
        val dayMs = MonthlyCheckInSpec.MS_PER_DAY
        val prefs = ReadingPreferences(
            monthlyCycleNumber = 1,
            monthlyCycleStartEpochDay = 20_000L,
            monthlyAdRecoveryDate = "2026-12-10",
            monthlyAdRecoveryTodayCount = 3,
            monthlyAdRecoveryCycleCount = 15
        )
        val sameCycle = prefs.monthlyAdRecoveryStatus(
            nowMs = 20_010L * dayMs,
            currentLocalDateKey = "2026-12-11"
        )
        assertFalse(sameCycle.canRecover)
        assertEquals(15, sameCycle.cycleUsed)

        val nextCycle = prefs.monthlyAdRecoveryStatus(
            nowMs = 20_030L * dayMs,
            currentLocalDateKey = "2026-12-31"
        )
        assertTrue(nextCycle.canRecover)
        assertEquals(0, nextCycle.cycleUsed)
        assertEquals(15, nextCycle.cycleRemaining)
    }
}
