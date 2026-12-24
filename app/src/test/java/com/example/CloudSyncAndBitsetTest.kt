package com.example

import com.example.domain.engine.CloudSyncMerger
import com.example.domain.engine.CloudUserSnapshot
import com.example.domain.engine.LevelBitsetCodec
import com.example.domain.engine.LevelMasteryTier
import com.example.domain.engine.LocalSyncState
import com.example.domain.engine.MergeAction
import com.example.domain.model.HuntCoinEconomy
import com.example.domain.model.LevelSpec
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
            pureReadCampaignLevels = (1..400).toSet(),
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
                pureReadCampaignLevels = setOf(1),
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
            pureReadCampaignLevels = setOf(4),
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
        assertEquals(setOf(1, 4), outcome.merged.pureReadCampaignLevels)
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
}
