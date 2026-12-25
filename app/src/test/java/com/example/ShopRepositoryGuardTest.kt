package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PreferencesRepository
import com.example.domain.model.DiamondBundle
import com.example.domain.model.MonthlyCheckInSpec
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ShopRepositoryGuardTest {

    @Test
    fun buyDiamondBundlesAndMonthlyCalendarGuards() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = PreferencesRepository(context)

        // Start from known welcome bonus (100c) and top up to 4,999c
        repo.ensureWelcomeCoinsInitialized()
        repo.creditCoins(4_899)

        // PACK_5 (5,000c) rejected when 1c short
        val fail5 = repo.buyDiamondBundle(DiamondBundle.PACK_5)
        assertFalse(fail5.success)
        assertEquals(4_999, fail5.coinsRemaining)
        assertEquals(0, fail5.totalDiamonds)

        // Exact 5,000c succeeds
        repo.creditCoins(1)
        val ok5 = repo.buyDiamondBundle(DiamondBundle.PACK_5)
        assertTrue(ok5.success)
        assertEquals(0, ok5.coinsRemaining)
        assertEquals(5, ok5.totalDiamonds)

        // PACK_10 (9,000c) rejected at 8,999c
        repo.creditCoins(8_999)
        val fail10 = repo.buyDiamondBundle(DiamondBundle.PACK_10)
        assertFalse(fail10.success)
        assertEquals(8_999, fail10.coinsRemaining)
        assertEquals(5, fail10.totalDiamonds)

        // Exact 9,000c succeeds (no weekly cap!)
        repo.creditCoins(1)
        val ok10 = repo.buyDiamondBundle(DiamondBundle.PACK_10)
        assertTrue(ok10.success)
        assertEquals(0, ok10.coinsRemaining)
        assertEquals(15, ok10.totalDiamonds)

        // Monthly calendar: install on Day 1
        val day1Ms = 20_000L * MonthlyCheckInSpec.MS_PER_DAY
        repo.ensureMonthlyCycleInitialized(nowMs = day1Ms)

        // Day 1 claim succeeds (+100c)
        val claimDay1 = repo.claimMonthlyCalendarDay(nowMs = day1Ms)
        assertTrue(claimDay1.success)
        assertEquals(1, claimDay1.day)
        assertEquals(1, claimDay1.cycleNumber)
        assertEquals(100, claimDay1.coinsAwarded)
        assertEquals(0, claimDay1.diamondsAwarded)
        assertEquals(100, claimDay1.totalCoins)

        // Second claim same UTC day is rejected
        val repeatDay1 = repo.claimMonthlyCalendarDay(nowMs = day1Ms + 3_600_000L)
        assertFalse(repeatDay1.success)
        assertTrue(repeatDay1.alreadyClaimed)

        // Jump to Day 3 (Day 2 missed) — recovery MUST be rejected without adVerified
        val day3Ms = day1Ms + 2L * MonthlyCheckInSpec.MS_PER_DAY
        val unverifiedRecovery = repo.claimMissedCalendarDay(
            day = 2,
            adVerified = false,
            nowMs = day3Ms
        )
        assertFalse(unverifiedRecovery.success)
        assertTrue(unverifiedRecovery.adRequired)
        assertEquals(0, unverifiedRecovery.coinsAwarded)
        assertEquals(100, unverifiedRecovery.totalCoins)

        // Verified ad callback recovers Day 2
        val verifiedRecovery = repo.claimMissedCalendarDay(
            day = 2,
            adVerified = true,
            nowMs = day3Ms
        )
        assertTrue(verifiedRecovery.success)
        assertTrue(verifiedRecovery.isRecovery)
        assertEquals(2, verifiedRecovery.day)
        assertEquals(100, verifiedRecovery.coinsAwarded)
        assertEquals(200, verifiedRecovery.totalCoins)
    }
}
