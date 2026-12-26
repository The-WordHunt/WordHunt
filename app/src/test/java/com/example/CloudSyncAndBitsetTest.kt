package com.example

import com.example.domain.engine.CloudSyncMerger
import com.example.domain.engine.CloudUserSnapshot
import com.example.domain.engine.LevelBitsetCodec
import com.example.domain.engine.LevelMasteryTier
import com.example.domain.engine.LocalSyncState
import com.example.domain.engine.MergeAction
import com.example.domain.model.HuntCoinEconomy
import com.example.domain.model.LevelSpec
import com.example.domain.model.ReadingFontOption
import com.example.domain.model.ReadingPaperTheme
import com.example.domain.model.ReadingPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudSyncAndBitsetTest {

    @Test
    fun levelBitsetCodec_roundTripsSparseAndFull10kLevelsWithinRuleLimit() {
        assertEquals("", LevelBitsetCodec.encodeLevelSet(emptySet()))
        assertEquals(emptySet<Int>(), LevelBitsetCodec.decodeLevelSet(null))
        assertEquals(emptySet<Int>(), LevelBitsetCodec.decodeLevelSet("%%%bad%%%"))

        val level700 = (1..700).toSet()
        val encoded700 = LevelBitsetCodec.encodeLevelSet(level700)
        assertEquals(level700, LevelBitsetCodec.decodeLevelSet(encoded700))
        assertTrue("Level 700 bitset should be tiny (< 200 chars)", encoded700.length < 200)

        val all10k = (1..LevelSpec.MAX_CAMPAIGN_LEVEL).toSet()
        val encoded10k = LevelBitsetCodec.encodeLevelSet(all10k)
        assertTrue("10k bitset must stay well under 8192 rule limit", encoded10k.length < 8192)
        assertEquals(all10k, LevelBitsetCodec.decodeLevelSet(encoded10k))
    }

    @Test
    fun levelBitsetCodec_packsStarsAndAttemptsCompactly() {
        val sampleStars = (1..LevelSpec.MAX_CAMPAIGN_LEVEL).associateWith { (it % 5) + 1 }
        val packedStars = LevelBitsetCodec.encodeLevelStars(sampleStars)
        assertTrue("10k packed stars must stay under 20000 rule limit", packedStars.length < 20_000)
        assertEquals(sampleStars, LevelBitsetCodec.decodeLevelStars(packedStars))

        val sampleMastery = (1..LevelSpec.MAX_CAMPAIGN_LEVEL).associateWith {
            LevelMasteryTier.fromStored((it % 4) + 1)
        }
        val packedMastery = LevelBitsetCodec.encodeLevelMasteryTiers(sampleMastery)
        assertTrue("10k packed mastery tiers must stay under 20000 rule limit", packedMastery.length < 20_000)
        assertEquals(sampleMastery, LevelBitsetCodec.decodeLevelMasteryTiers(packedMastery))

        val attempts = mapOf(1 to 2, 7 to 4, 700 to 1, 10_000 to 3)
        val encodedAttempts = LevelBitsetCodec.encodeLevelAttempts(attempts)
        assertEquals(attempts, LevelBitsetCodec.decodeLevelAttempts(encodedAttempts))
        assertEquals(emptyMap<Int, Int>(), LevelBitsetCodec.decodeLevelAttempts("not-json"))
    }

    @Test
    fun cloudSyncMerger_newCloudUserPushesLocal() {
        val local = LocalSyncState(
            preferences = ReadingPreferences(journeyLevel = 12, coins = 350, totalSolved = 15),
            localUpdatedAtMs = 5_000L
        )
        val outcome = CloudSyncMerger.merge(uid = "u1", local = local, cloud = null, displayName = "Alice")
        assertEquals(MergeAction.PUSH_LOCAL, outcome.action)
        assertEquals(12, outcome.merged.journeyLevel)
        assertEquals(350, outcome.merged.coins)
        assertFalse(outcome.hasSubstantialConflict)
    }

    @Test
    fun cloudSyncMerger_freshInstallRestoresLevel700CloudSnapshot() {
        val freshLocal = LocalSyncState(
            preferences = ReadingPreferences(
                journeyLevel = 1,
                completedCampaignLevels = emptySet(),
                coins = HuntCoinEconomy.WELCOME_BONUS_COINS,
                diamonds = 0,
                totalSolved = 0
            ),
            localUpdatedAtMs = 10_000L
        )
        val cloud = CloudUserSnapshot(
            uid = "u1",
            username = "word_master",
            displayName = "Word Master",
            journeyLevel = 700,
            completedCampaignLevels = (1..699).toSet(),
            masteryDiamondLevels = (1..120).toSet(),
            campaignLevelStars = (1..699).associateWith { 5 },
            campaignLevelMasteryTiers = mapOf(1 to LevelMasteryTier.PERFECT, 2 to LevelMasteryTier.SHARP),
            unlockedCampaignBatches = 7,
            huntTopicTiers = mapOf("topic_history" to 8),
            coins = 4_820,
            diamonds = 34,
            streakDays = 21,
            totalSolved = 740,
            dailyStreak = 14,
            updatedAtMs = 9_000L
        )

        val outcome = CloudSyncMerger.merge(uid = "u1", local = freshLocal, cloud = cloud)
        assertEquals(MergeAction.RESTORE_CLOUD, outcome.action)
        assertEquals(700, outcome.merged.journeyLevel)
        assertEquals(699, outcome.merged.completedCampaignLevels.size)
        assertEquals(LevelMasteryTier.PERFECT, outcome.merged.campaignLevelMasteryTiers[1])
        assertEquals(LevelMasteryTier.SHARP, outcome.merged.campaignLevelMasteryTiers[2])
        assertEquals("word_master", outcome.merged.username)
        assertEquals(4_820, outcome.merged.coins)
        assertEquals(34, outcome.merged.diamonds)
        assertEquals(7, outcome.merged.unlockedCampaignBatches)
        assertEquals(8, outcome.merged.huntTopicTiers["topic_history"])
        assertFalse(outcome.hasSubstantialConflict)
    }

    @Test
    fun cloudSyncMerger_offlineDualProgressUnionsLevelsAndFlagsConflict() {
        val local = LocalSyncState(
            preferences = ReadingPreferences(
                journeyLevel = 45,
                completedCampaignLevels = setOf(1, 2, 3, 40),
                campaignLevelStars = mapOf(1 to 4, 2 to 5),
                campaignLevelMasteryTiers = mapOf(1 to LevelMasteryTier.BASE, 2 to LevelMasteryTier.PERFECT),
                huntTopicTiers = mapOf("history" to 5),
                coins = 900,
                diamonds = 4,
                totalSolved = 40
            ),
            localUpdatedAtMs = 20_000L
        )
        val cloud = CloudUserSnapshot(
            uid = "u1",
            username = "reader_99",
            journeyLevel = 50,
            completedCampaignLevels = setOf(1, 4, 5, 49),
            campaignLevelStars = mapOf(1 to 5, 4 to 3),
            campaignLevelMasteryTiers = mapOf(1 to LevelMasteryTier.PERFECT, 2 to LevelMasteryTier.CLEAN),
            huntTopicTiers = mapOf("history" to 3, "science" to 6),
            coins = 1_400,
            diamonds = 7,
            totalSolved = 50,
            updatedAtMs = 18_000L
        )

        val outcome = CloudSyncMerger.merge(uid = "u1", local = local, cloud = cloud)
        assertEquals(MergeAction.MERGED, outcome.action)
        assertEquals(setOf(1, 2, 3, 4, 5, 40, 49), outcome.merged.completedCampaignLevels)
        assertEquals(5, outcome.merged.campaignLevelStars[1])
        assertEquals(5, outcome.merged.campaignLevelStars[2])
        assertEquals(3, outcome.merged.campaignLevelStars[4])
        assertEquals(LevelMasteryTier.PERFECT, outcome.merged.campaignLevelMasteryTiers[1])
        assertEquals(LevelMasteryTier.PERFECT, outcome.merged.campaignLevelMasteryTiers[2])
        assertEquals(5, outcome.merged.huntTopicTiers["history"])
        assertEquals(6, outcome.merged.huntTopicTiers["science"])
        assertEquals(50, outcome.merged.journeyLevel)
        assertEquals(50, outcome.merged.totalSolved)
        assertEquals(900, outcome.merged.coins) // newer local wins mutable balance
        assertTrue(outcome.hasSubstantialConflict)
    }

    @Test
    fun usernameValidationAndNormalization_enforceStrictRules() {
        assertEquals("word_hunt_1", CloudSyncMerger.normalizeUsername("  @Word_Hunt_1 "))
        assertTrue(CloudSyncMerger.isValidUsername("@abc"))
        assertTrue(CloudSyncMerger.isValidUsername("user_123456789012345")) // 20 chars
        assertFalse(CloudSyncMerger.isValidUsername("ab")) // too short
        assertFalse(CloudSyncMerger.isValidUsername("a".repeat(21))) // too long
        assertFalse(CloudSyncMerger.isValidUsername("bad-name")) // hyphen disallowed
        assertFalse(CloudSyncMerger.isValidUsername("has space"))
    }

    @Test
    fun cloudSyncMerger_freshInstallRestoresCosmeticsAndMonthlyCalendar() {
        val freshLocal = LocalSyncState(
            preferences = ReadingPreferences(
                journeyLevel = 1,
                completedCampaignLevels = emptySet(),
                coins = HuntCoinEconomy.WELCOME_BONUS_COINS,
                diamonds = 0,
                totalSolved = 0
            ),
            localUpdatedAtMs = 10_000L
        )
        val cloud = CloudUserSnapshot(
            uid = "u1",
            journeyLevel = 120,
            completedCampaignLevels = (1..119).toSet(),
            coins = 1_850,
            diamonds = 15,
            totalSolved = 120,
            ownedReadingThemes = setOf(ReadingPaperTheme.DEFAULT.id, ReadingPaperTheme.MIDNIGHT_INK.id),
            activeReadingThemeId = ReadingPaperTheme.MIDNIGHT_INK.id,
            ownedReadingFonts = setOf(ReadingFontOption.DEFAULT.id, ReadingFontOption.LORA.id),
            activeReadingFontId = ReadingFontOption.LORA.id,
            monthlyCycleNumber = 3,
            monthlyCycleStartEpochDay = 20_400L,
            monthlyClaimedDays = setOf(1, 2, 3, 5),
            monthlyLastClaimEpochDay = 20_404L,
            updatedAtMs = 9_000L
        )

        val outcome = CloudSyncMerger.merge(uid = "u1", local = freshLocal, cloud = cloud)
        assertEquals(MergeAction.RESTORE_CLOUD, outcome.action)
        assertEquals(
            setOf(ReadingPaperTheme.DEFAULT.id, ReadingPaperTheme.MIDNIGHT_INK.id),
            outcome.merged.ownedReadingThemes
        )
        assertEquals(ReadingPaperTheme.MIDNIGHT_INK.id, outcome.merged.activeReadingThemeId)
        assertEquals(
            setOf(ReadingFontOption.DEFAULT.id, ReadingFontOption.LORA.id),
            outcome.merged.ownedReadingFonts
        )
        assertEquals(ReadingFontOption.LORA.id, outcome.merged.activeReadingFontId)
        assertEquals(3, outcome.merged.monthlyCycleNumber)
        assertEquals(20_400L, outcome.merged.monthlyCycleStartEpochDay)
        assertEquals(setOf(1, 2, 3, 5), outcome.merged.monthlyClaimedDays)
        assertEquals(20_404L, outcome.merged.monthlyLastClaimEpochDay)
    }

    @Test
    fun cloudSyncMerger_mergesCosmeticsUnionActiveFallbackAndSameCycleCalendar() {
        val local = LocalSyncState(
            preferences = ReadingPreferences(
                journeyLevel = 20,
                totalSolved = 20,
                coins = 500,
                ownedReadingThemes = setOf(ReadingPaperTheme.DEFAULT.id, ReadingPaperTheme.VINTAGE_SEPIA.id),
                activeReadingThemeId = ReadingPaperTheme.VINTAGE_SEPIA.id,
                ownedReadingFonts = setOf(ReadingFontOption.DEFAULT.id, ReadingFontOption.NUNITO.id),
                activeReadingFontId = ReadingFontOption.NUNITO.id,
                monthlyCycleNumber = 2,
                monthlyCycleStartEpochDay = 20_410L,
                monthlyClaimedDays = setOf(1, 3, 6),
                monthlyLastClaimEpochDay = 20_415L
            ),
            localUpdatedAtMs = 20_000L
        )
        val cloud = CloudUserSnapshot(
            uid = "u1",
            journeyLevel = 25,
            totalSolved = 25,
            coins = 600,
            ownedReadingThemes = setOf(ReadingPaperTheme.DEFAULT.id, ReadingPaperTheme.SAGE_MINT.id, "removed_theme"),
            activeReadingThemeId = "removed_theme",
            ownedReadingFonts = setOf(ReadingFontOption.DEFAULT.id, ReadingFontOption.CAVEAT.id),
            activeReadingFontId = ReadingFontOption.CAVEAT.id,
            monthlyCycleNumber = 2,
            monthlyCycleStartEpochDay = 20_408L,
            monthlyClaimedDays = setOf(1, 2, 4, 31),
            monthlyLastClaimEpochDay = 20_417L,
            updatedAtMs = 25_000L // cloud is newer
        )

        val outcome = CloudSyncMerger.merge(uid = "u1", local = local, cloud = cloud)
        assertEquals(MergeAction.MERGED, outcome.action)
        assertEquals(
            setOf(
                ReadingPaperTheme.DEFAULT.id,
                ReadingPaperTheme.VINTAGE_SEPIA.id,
                ReadingPaperTheme.SAGE_MINT.id
            ),
            outcome.merged.ownedReadingThemes
        )
        // Newer cloud pointed at invalid/unowned theme -> falls back to DEFAULT
        assertEquals(ReadingPaperTheme.DEFAULT.id, outcome.merged.activeReadingThemeId)
        assertEquals(
            setOf(
                ReadingFontOption.DEFAULT.id,
                ReadingFontOption.NUNITO.id,
                ReadingFontOption.CAVEAT.id
            ),
            outcome.merged.ownedReadingFonts
        )
        // Newer cloud font is valid & owned -> wins
        assertEquals(ReadingFontOption.CAVEAT.id, outcome.merged.activeReadingFontId)
        // Same cycle unions valid claimed days (1..30), takes earliest start, latest claim
        assertEquals(2, outcome.merged.monthlyCycleNumber)
        assertEquals(20_408L, outcome.merged.monthlyCycleStartEpochDay)
        assertEquals(setOf(1, 2, 3, 4, 6), outcome.merged.monthlyClaimedDays)
        assertEquals(20_417L, outcome.merged.monthlyLastClaimEpochDay)
    }

    @Test
    fun cloudSyncMerger_preservesLocalCalendarAgainstLegacyCloudAndTakesHigherCycle() {
        val local = LocalSyncState(
            preferences = ReadingPreferences(
                journeyLevel = 15,
                totalSolved = 15,
                coins = 400,
                monthlyCycleNumber = 1,
                monthlyCycleStartEpochDay = 20_400L,
                monthlyClaimedDays = setOf(1, 2, 3),
                monthlyLastClaimEpochDay = 20_402L
            ),
            localUpdatedAtMs = 15_000L
        )
        val legacyCloud = CloudUserSnapshot(
            uid = "u1",
            journeyLevel = 18,
            totalSolved = 18,
            coins = 450,
            monthlyCycleNumber = 1,
            monthlyCycleStartEpochDay = -1L,
            monthlyClaimedDays = emptySet(),
            monthlyLastClaimEpochDay = -1L,
            updatedAtMs = 20_000L
        )

        val legacyMerged = CloudSyncMerger.merge(uid = "u1", local = local, cloud = legacyCloud).merged
        assertEquals(1, legacyMerged.monthlyCycleNumber)
        assertEquals(20_400L, legacyMerged.monthlyCycleStartEpochDay)
        assertEquals(setOf(1, 2, 3), legacyMerged.monthlyClaimedDays)
        assertEquals(20_402L, legacyMerged.monthlyLastClaimEpochDay)

        val newerCycleCloud = legacyCloud.copy(
            monthlyCycleNumber = 2,
            monthlyCycleStartEpochDay = 20_430L,
            monthlyClaimedDays = setOf(1),
            monthlyLastClaimEpochDay = 20_430L
        )
        val rolloverMerged = CloudSyncMerger.merge(uid = "u1", local = local, cloud = newerCycleCloud).merged
        assertEquals(2, rolloverMerged.monthlyCycleNumber)
        assertEquals(20_430L, rolloverMerged.monthlyCycleStartEpochDay)
        assertEquals(setOf(1), rolloverMerged.monthlyClaimedDays)
        assertEquals(20_430L, rolloverMerged.monthlyLastClaimEpochDay)
    }
}
