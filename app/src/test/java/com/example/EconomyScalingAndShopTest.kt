package com.example

import com.example.domain.engine.LevelMasteryTier
import com.example.domain.engine.LevelStarRating
import com.example.domain.model.CalendarDayState
import com.example.domain.model.DiamondBundle
import com.example.domain.model.GameMode
import com.example.domain.model.HuntCoinEconomy
import com.example.domain.model.LevelSpec
import com.example.domain.model.MonthlyCheckInSpec
import com.example.domain.model.PassageSource
import com.example.domain.model.ReadingFontOption
import com.example.domain.model.ReadingPaperTheme
import com.example.domain.model.ReadingPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EconomyScalingAndShopTest {

    @Test
    fun levelsOptionACoinCurve_matchesLockedTableRoundedToNearest5() {
        val cases = listOf(
            // batch, wordCount, expectedBase, expectedSharp, expectedClean, expectedPerfect
            Triple(1, 1_000, listOf(20, 30, 40, 50)),
            Triple(10, 1_020, listOf(25, 35, 50, 60)),
            Triple(25, 1_300, listOf(30, 45, 60, 80)),
            Triple(50, 3_380, listOf(45, 65, 90, 110)),
            Triple(80, 10_700, listOf(60, 90, 120, 150)),
            Triple(100, 20_000, listOf(75, 110, 145, 180))
        )
        val tiers = listOf(
            LevelMasteryTier.BASE,
            LevelMasteryTier.SHARP,
            LevelMasteryTier.CLEAN,
            LevelMasteryTier.PERFECT
        )

        for ((batch, words, expected) in cases) {
            tiers.forEachIndexed { idx, tier ->
                val actual = LevelStarRating.scaledCoinsForTier(
                    tier = tier,
                    batchNumber = batch,
                    fullWordCount = words
                )
                assertEquals(
                    "Coin mismatch for B$batch ($words w) tier $tier",
                    expected[idx],
                    actual
                )
                assertEquals(0, actual % 5)
            }
            assertEquals(0, LevelStarRating.scaledCoinsForTier(LevelMasteryTier.NONE, batch, words))
        }
    }

    @Test
    fun levelsOptionBDiamondBrackets_matchesSteppedTiers() {
        data class Bracket(val batches: List<Int>, val sharp: Int, val clean: Int, val perfect: Int)

        val brackets = listOf(
            Bracket(listOf(1, 12, 25), sharp = 1, clean = 2, perfect = 3),
            Bracket(listOf(26, 38, 50), sharp = 2, clean = 3, perfect = 4),
            Bracket(listOf(51, 63, 75), sharp = 2, clean = 4, perfect = 5),
            Bracket(listOf(76, 88, 100), sharp = 3, clean = 5, perfect = 7)
        )

        for (b in brackets) {
            for (batch in b.batches) {
                assertEquals(0, LevelStarRating.scaledDiamondsForTier(LevelMasteryTier.NONE, batch))
                assertEquals(0, LevelStarRating.scaledDiamondsForTier(LevelMasteryTier.BASE, batch))
                assertEquals("Sharp B$batch", b.sharp, LevelStarRating.scaledDiamondsForTier(LevelMasteryTier.SHARP, batch))
                assertEquals("Clean B$batch", b.clean, LevelStarRating.scaledDiamondsForTier(LevelMasteryTier.CLEAN, batch))
                assertEquals("Perfect B$batch", b.perfect, LevelStarRating.scaledDiamondsForTier(LevelMasteryTier.PERFECT, batch))
            }
        }
    }

    @Test
    fun levelsBatchNumberMappingAndRevealerCap() {
        assertEquals(1, LevelStarRating.batchNumberForLevel(1))
        assertEquals(1, LevelStarRating.batchNumberForLevel(100))
        assertEquals(2, LevelStarRating.batchNumberForLevel(101))
        assertEquals(50, LevelStarRating.batchNumberForLevel(4_950))
        assertEquals(100, LevelStarRating.batchNumberForLevel(LevelSpec.MAX_CAMPAIGN_LEVEL))
        assertEquals(1, LevelStarRating.batchNumberForLevel(-5))
        assertEquals(100, LevelStarRating.batchNumberForLevel(999_999))

        val highBatchPerfect = LevelStarRating.calculate(
            accuracyPct = 95,
            nonRevealerAssistsUsed = 0,
            revealerUsed = false,
            fullWordCount = 10_700,
            batchNumber = 80
        )
        assertEquals(5, highBatchPerfect.stars)
        assertEquals(LevelMasteryTier.PERFECT, highBatchPerfect.masteryTier)
        assertEquals(150, highBatchPerfect.masteryCoins)
        assertEquals(7, highBatchPerfect.masteryDiamonds)

        val cappedByRevealer = LevelStarRating.calculate(
            accuracyPct = 100,
            nonRevealerAssistsUsed = 0,
            revealerUsed = true,
            fullWordCount = 20_000,
            batchNumber = 100
        )
        assertEquals(2, cappedByRevealer.stars)
        assertTrue(cappedByRevealer.cappedByRevealer)
        assertEquals(LevelMasteryTier.NONE, cappedByRevealer.masteryTier)
        assertEquals(0, cappedByRevealer.masteryCoins)
        assertEquals(0, cappedByRevealer.masteryDiamonds)
    }

    @Test
    fun levelsOptionAPbAntiFarm_locksLowerTiersAndPaysStrictUpgradesOnce() {
        // Jump straight to PERFECT on Batch 80 (10,700w)
        val firstJump = LevelStarRating.evaluateMasteryPayout(
            newTier = LevelMasteryTier.PERFECT,
            savedBestTier = LevelMasteryTier.NONE,
            batchNumber = 80,
            fullWordCount = 10_700
        )
        assertTrue(firstJump.isNewSubTier)
        assertEquals(150, firstJump.coinsAwarded)
        assertEquals(7, firstJump.diamondsAwarded)
        assertEquals(LevelMasteryTier.PERFECT, firstJump.newHighestTier)

        // Lower or equal replay pays 0c / 0 diamonds
        for (replayTier in listOf(
            LevelMasteryTier.BASE,
            LevelMasteryTier.SHARP,
            LevelMasteryTier.CLEAN,
            LevelMasteryTier.PERFECT
        )) {
            val replay = LevelStarRating.evaluateMasteryPayout(
                newTier = replayTier,
                savedBestTier = firstJump.newHighestTier,
                batchNumber = 80,
                fullWordCount = 10_700
            )
            assertFalse(replay.isNewSubTier)
            assertEquals(0, replay.coinsAwarded)
            assertEquals(0, replay.diamondsAwarded)
            assertEquals(LevelMasteryTier.PERFECT, replay.newHighestTier)
        }

        // Strict step-up path on Batch 50 (3,380w)
        var best = LevelMasteryTier.NONE
        val base = LevelStarRating.evaluateMasteryPayout(LevelMasteryTier.BASE, best, batchNumber = 50, fullWordCount = 3_380)
        assertEquals(45, base.coinsAwarded)
        assertEquals(0, base.diamondsAwarded)
        best = base.newHighestTier

        val sharp = LevelStarRating.evaluateMasteryPayout(LevelMasteryTier.SHARP, best, batchNumber = 50, fullWordCount = 3_380)
        assertEquals(65, sharp.coinsAwarded)
        assertEquals(2, sharp.diamondsAwarded)
        best = sharp.newHighestTier

        val clean = LevelStarRating.evaluateMasteryPayout(LevelMasteryTier.CLEAN, best, batchNumber = 50, fullWordCount = 3_380)
        assertEquals(90, clean.coinsAwarded)
        assertEquals(3, clean.diamondsAwarded)
        best = clean.newHighestTier

        val perfect = LevelStarRating.evaluateMasteryPayout(LevelMasteryTier.PERFECT, best, batchNumber = 50, fullWordCount = 3_380)
        assertEquals(110, perfect.coinsAwarded)
        assertEquals(4, perfect.diamondsAwarded)

        // HuntCoinEconomy.rewardForCompletedSession delegates LEVELS exclusively to mastery engine
        assertEquals(
            0,
            HuntCoinEconomy.rewardForCompletedSession(
                gameMode = GameMode.LEVELS,
                source = PassageSource.CURATED,
                customLevel = 10,
                fullWordCount = 20_000,
                hintsUsed = 0,
                accuracyPct = 100
            )
        )
    }

    @Test
    fun monthlyCalendar_day1To30RewardsAndMilestones() {
        val allRewards = MonthlyCheckInSpec.ALL_DAY_REWARDS
        assertEquals(30, allRewards.size)
        for (day in 1..30) {
            val reward = MonthlyCheckInSpec.rewardForDay(day)
            when (day) {
                7 -> {
                    assertEquals(200, reward.coins)
                    assertEquals(0, reward.diamonds)
                    assertTrue(reward.isMilestone)
                }
                14 -> {
                    assertEquals(100, reward.coins)
                    assertEquals(1, reward.diamonds)
                    assertTrue(reward.isMilestone)
                }
                21 -> {
                    assertEquals(300, reward.coins)
                    assertEquals(0, reward.diamonds)
                    assertTrue(reward.isMilestone)
                }
                30 -> {
                    assertEquals(600, reward.coins)
                    assertEquals(3, reward.diamonds)
                    assertTrue(reward.isMilestone)
                }
                else -> {
                    assertEquals(100, reward.coins)
                    assertEquals(0, reward.diamonds)
                    assertFalse(reward.isMilestone)
                }
            }
        }
        // Total cycle value = 26 * 100 + 200 + 100 + 300 + 600 = 3,800c and 4💎
        assertEquals(3_800, allRewards.sumOf { it.coins })
        assertEquals(4, allRewards.sumOf { it.diamonds })
    }

    @Test
    fun monthlyCalendar_missedDaysUncappedAndDayStates() {
        val startDay = 20_000L
        val state = MonthlyCheckInSpec.resolveState(
            storedCycleNumber = 1,
            storedCycleStartEpochDay = startDay,
            storedClaimedDays = setOf(1, 2),
            lastClaimEpochDay = startDay + 1L,
            todayEpochDay = startDay + 19L // Day 20
        )

        assertEquals(1, state.cycleNumber)
        assertEquals(20, state.currentDay)
        assertTrue(state.canClaimToday)
        // Days 3..19 = 17 missed days (zero cap!)
        assertEquals((3..19).toSet(), state.missedDays)
        assertEquals(17, state.missedDays.size)
        assertEquals(CalendarDayState.CLAIMED, state.dayState(1))
        assertEquals(CalendarDayState.CLAIMED, state.dayState(2))
        assertEquals(CalendarDayState.MISSED_RECOVERABLE, state.dayState(3))
        assertEquals(CalendarDayState.MISSED_RECOVERABLE, state.dayState(19))
        assertEquals(CalendarDayState.TODAY, state.dayState(20))
        assertEquals(CalendarDayState.UPCOMING, state.dayState(21))
        assertEquals(CalendarDayState.UPCOMING, state.dayState(30))
    }

    @Test
    fun monthlyCalendar_clockCheatGuardAndCycleRollover() {
        val startDay = 20_000L

        // Clock moved backwards before lastClaimEpochDay
        val skewed = MonthlyCheckInSpec.resolveState(
            storedCycleNumber = 1,
            storedCycleStartEpochDay = startDay,
            storedClaimedDays = setOf(1, 2, 3, 4, 5),
            lastClaimEpochDay = startDay + 4L,
            todayEpochDay = startDay + 1L // spoofed earlier day
        )
        assertEquals(startDay + 4L, skewed.effectiveEpochDay)
        assertEquals(5, skewed.currentDay)
        assertFalse(skewed.canClaimToday)
        assertEquals(CalendarDayState.CLAIMED, skewed.dayState(5))

        // Day 30 claimed stays claimed for remainder of Day 30
        val day30Claimed = MonthlyCheckInSpec.resolveState(
            storedCycleNumber = 1,
            storedCycleStartEpochDay = startDay,
            storedClaimedDays = (1..30).toSet(),
            lastClaimEpochDay = startDay + 29L,
            todayEpochDay = startDay + 29L
        )
        assertEquals(1, day30Claimed.cycleNumber)
        assertEquals(30, day30Claimed.currentDay)
        assertFalse(day30Claimed.canClaimToday)
        assertTrue(day30Claimed.missedDays.isEmpty())

        // Next real UTC day rolls cleanly into Cycle 2 Day 1
        val cycle2Day1 = MonthlyCheckInSpec.resolveState(
            storedCycleNumber = 1,
            storedCycleStartEpochDay = startDay,
            storedClaimedDays = (1..30).toSet(),
            lastClaimEpochDay = startDay + 29L,
            todayEpochDay = startDay + 30L
        )
        assertEquals(2, cycle2Day1.cycleNumber)
        assertEquals(startDay + 30L, cycle2Day1.cycleStartEpochDay)
        assertEquals(1, cycle2Day1.currentDay)
        assertTrue(cycle2Day1.canClaimToday)
        assertTrue(cycle2Day1.claimedDays.isEmpty())
        assertTrue(cycle2Day1.missedDays.isEmpty())

        // Multi-cycle skip rolls cleanly into Cycle 3 Day 3
        val cycle3Day3 = MonthlyCheckInSpec.resolveState(
            storedCycleNumber = 1,
            storedCycleStartEpochDay = startDay,
            storedClaimedDays = setOf(1),
            lastClaimEpochDay = startDay,
            todayEpochDay = startDay + 62L
        )
        assertEquals(3, cycle3Day3.cycleNumber)
        assertEquals(3, cycle3Day3.currentDay)
        assertEquals(setOf(1, 2), cycle3Day3.missedDays)
        assertTrue(cycle3Day3.canClaimToday)

        // ReadingPreferences helper delegates cleanly
        val prefs = ReadingPreferences(
            monthlyCycleNumber = 2,
            monthlyCycleStartEpochDay = startDay,
            monthlyClaimedDays = setOf(1, 2),
            monthlyLastClaimEpochDay = startDay + 1L
        )
        val fromPrefs = prefs.monthlyCalendarState(nowMs = (startDay + 2L) * MonthlyCheckInSpec.MS_PER_DAY)
        assertEquals(2, fromPrefs.cycleNumber)
        assertEquals(3, fromPrefs.currentDay)
        assertTrue(fromPrefs.canClaimToday)
    }

    @Test
    fun diamondBundles_pricesDiscountsAndLookups() {
        val bundles = HuntCoinEconomy.DIAMOND_BUNDLES
        assertEquals(4, bundles.size)

        val pack1 = DiamondBundle.PACK_1
        assertEquals(1, pack1.diamonds)
        assertEquals(1_000, pack1.coinCost)
        assertEquals(0, pack1.discountPct)
        assertEquals(pack1, DiamondBundle.fromId("diamonds_1"))

        val pack5 = DiamondBundle.PACK_5
        assertEquals(5, pack5.diamonds)
        assertEquals(5_000, pack5.coinCost)
        assertEquals(0, pack5.discountPct)
        assertEquals(pack5, DiamondBundle.fromId("diamonds_5"))

        val pack10 = DiamondBundle.PACK_10
        assertEquals(10, pack10.diamonds)
        assertEquals(9_000, pack10.coinCost)
        assertEquals(10, pack10.discountPct)
        assertEquals(10_000 - 1_000, pack10.coinCost) // 10% off 10,000c
        assertEquals(pack10, DiamondBundle.fromId("diamonds_10"))

        val pack20 = DiamondBundle.PACK_20
        assertEquals(20, pack20.diamonds)
        assertEquals(17_000, pack20.coinCost)
        assertEquals(15, pack20.discountPct)
        assertEquals(20_000 - 3_000, pack20.coinCost) // 15% off 20,000c
        assertEquals(pack20, DiamondBundle.fromId("diamonds_20"))

        assertNull(DiamondBundle.fromId("diamonds_99"))
    }

    @Test
    fun readingCosmetics_defaultsOwnershipAndFallbacks() {
        val defaultPrefs = ReadingPreferences()
        assertEquals(ReadingPaperTheme.WARM_CREAM, defaultPrefs.activeReadingTheme)
        assertEquals(ReadingFontOption.JAKARTA, defaultPrefs.activeReadingFont)
        assertTrue(defaultPrefs.isReadingThemeOwned(ReadingPaperTheme.WARM_CREAM))
        assertFalse(defaultPrefs.isReadingThemeOwned(ReadingPaperTheme.VINTAGE_SEPIA))
        assertTrue(defaultPrefs.isReadingFontOwned(ReadingFontOption.JAKARTA))
        assertFalse(defaultPrefs.isReadingFontOwned(ReadingFontOption.LORA))

        // Unowned active IDs safely fall back to free defaults
        val unownedActive = ReadingPreferences(
            activeReadingThemeId = ReadingPaperTheme.MIDNIGHT_INK.id,
            activeReadingFontId = ReadingFontOption.CAVEAT.id
        )
        assertEquals(ReadingPaperTheme.DEFAULT, unownedActive.activeReadingTheme)
        assertEquals(ReadingFontOption.DEFAULT, unownedActive.activeReadingFont)

        // Owned IDs resolve cleanly
        val ownedActive = ReadingPreferences(
            ownedReadingThemes = setOf(ReadingPaperTheme.DEFAULT.id, ReadingPaperTheme.SAGE_MINT.id),
            activeReadingThemeId = ReadingPaperTheme.SAGE_MINT.id,
            ownedReadingFonts = setOf(ReadingFontOption.DEFAULT.id, ReadingFontOption.LORA.id),
            activeReadingFontId = ReadingFontOption.LORA.id
        )
        assertEquals(ReadingPaperTheme.SAGE_MINT, ownedActive.activeReadingTheme)
        assertEquals(ReadingFontOption.LORA, ownedActive.activeReadingFont)

        // All paid cosmetics have positive coin costs and unique IDs
        assertEquals(ReadingPaperTheme.entries.size, ReadingPaperTheme.entries.map { it.id }.toSet().size)
        assertEquals(ReadingFontOption.entries.size, ReadingFontOption.entries.map { it.id }.toSet().size)
        assertTrue(ReadingPaperTheme.entries.filterNot { it.isFree }.all { it.coinCost > 0 })
        assertTrue(ReadingFontOption.entries.filterNot { it.isFree }.all { it.coinCost > 0 })
    }
}
