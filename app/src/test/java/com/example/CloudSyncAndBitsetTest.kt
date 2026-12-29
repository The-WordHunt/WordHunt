package com.example

import com.example.domain.engine.CloudSyncMerger
import com.example.domain.engine.CloudUserSnapshot
import com.example.domain.engine.LevelBitsetCodec
import com.example.domain.engine.LevelMasteryTier
import com.example.domain.engine.LocalSyncState
import com.example.domain.engine.MergeAction
import com.example.domain.model.AvatarCatalog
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
        assertTrue("10k packed stars must stay under 16384 rule limit", packedStars.length < 16_384)
        assertEquals(sampleStars, LevelBitsetCodec.decodeLevelStars(packedStars))

        val sampleMastery = (1..LevelSpec.MAX_CAMPAIGN_LEVEL).associateWith {
            LevelMasteryTier.fromStored((it % 4) + 1)
        }
        val packedMastery = LevelBitsetCodec.encodeLevelMasteryTiers(sampleMastery)
        assertTrue("10k packed mastery tiers must stay under 16384 rule limit", packedMastery.length < 16_384)
        assertEquals(sampleMastery, LevelBitsetCodec.decodeLevelMasteryTiers(packedMastery))

        val attempts = mapOf(1 to 2, 7 to 4, 700 to 1, 10_000 to 3)
        val encodedAttempts = LevelBitsetCodec.encodeLevelAttempts(attempts)
        assertEquals(attempts, LevelBitsetCodec.decodeLevelAttempts(encodedAttempts))
        assertEquals(emptyMap<Int, Int>(), LevelBitsetCodec.decodeLevelAttempts("not-json"))
    }

    @Test
    fun avatarCatalog_validatesAllIdsAndSanitizesFallbacks() {
        val idRegex = Regex("^[a-z0-9_]{1,40}$")
        assertTrue("Expected at least 6 bundled avatars", AvatarCatalog.ALL.size >= 6)
        assertEquals(AvatarCatalog.ALL.size, AvatarCatalog.ALL.map { it.id }.toSet().size)
        assertEquals(AvatarCatalog.ALL.size, AvatarCatalog.ALL.map { it.label }.toSet().size)
        AvatarCatalog.ALL.forEach { option ->
            assertTrue("Invalid avatar ID: ${option.id}", idRegex.matches(option.id))
        }
        assertEquals("avatar_fox", AvatarCatalog.sanitizeId("  AVATAR_FOX "))
        assertEquals(AvatarCatalog.DEFAULT_ID, AvatarCatalog.sanitizeId("unknown_pic"))
        assertEquals(AvatarCatalog.DEFAULT_ID, AvatarCatalog.sanitizeId(null))
        assertEquals(
            "A".repeat(AvatarCatalog.MAX_DISPLAY_NAME_LENGTH),
            AvatarCatalog.sanitizeDisplayName("  ${"A".repeat(40)}  ")
        )
        assertEquals(AvatarCatalog.DEFAULT_RANK_TIER, AvatarCatalog.sanitizeRankTier("   "))
    }

    @Test
    fun cloudSyncMerger_newCloudUserPushesLocalWithSchemaV2Defaults() {
        val local = LocalSyncState(
            preferences = ReadingPreferences(journeyLevel = 12, coins = 350, totalSolved = 15),
            localUpdatedAtMs = 5_000L
        )
        val outcome = CloudSyncMerger.merge(
            uid = "u1",
            local = local,
            cloud = null,
            displayName = "Alice Wonderland Very Long Name"
        )
        assertEquals(MergeAction.PUSH_LOCAL, outcome.action)
        assertEquals(CloudSyncMerger.CURRENT_SCHEMA_VERSION, outcome.merged.schemaVersion)
        assertEquals(AvatarCatalog.DEFAULT_ID, outcome.merged.avatarId)
        assertEquals(AvatarCatalog.DEFAULT_RANK_TIER, outcome.merged.rankTier)
        assertTrue(outcome.merged.displayName.length <= AvatarCatalog.MAX_DISPLAY_NAME_LENGTH)
        assertEquals(12, outcome.merged.journeyLevel)
        assertEquals(350, outcome.merged.coins)
        assertFalse(outcome.hasSubstantialConflict)
    }

    @Test
    fun cloudSyncMerger_freshInstallRestoresLevel700AndFullProfileSnapshot() {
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
            avatarId = "avatar_fox",
            rankTier = "Scholar",
            onlinePoints = 480,
            wins = 11,
            losses = 3,
            draws = 2,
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
            onlineRewardDate = "2026-12-27",
            onlineRewardWinsToday = 3,
            onlineRewardOpponentsToday = mapOf("bob_uid" to 2, "carol_uid" to 1),
            updatedAtMs = 9_000L
        )

        val outcome = CloudSyncMerger.merge(uid = "u1", local = freshLocal, cloud = cloud)
        assertEquals(MergeAction.RESTORE_CLOUD, outcome.action)
        assertEquals(700, outcome.merged.journeyLevel)
        assertEquals(699, outcome.merged.completedCampaignLevels.size)
        assertEquals(LevelMasteryTier.PERFECT, outcome.merged.campaignLevelMasteryTiers[1])
        assertEquals(LevelMasteryTier.SHARP, outcome.merged.campaignLevelMasteryTiers[2])
        assertEquals("word_master", outcome.merged.username)
        assertEquals("Word Master", outcome.merged.displayName)
        assertEquals("avatar_fox", outcome.merged.avatarId)
        assertEquals("Scholar", outcome.merged.rankTier)
        assertEquals(480, outcome.merged.onlinePoints)
        assertEquals(11, outcome.merged.wins)
        assertEquals(3, outcome.merged.losses)
        assertEquals(2, outcome.merged.draws)
        assertEquals("2026-12-27", outcome.merged.onlineRewardDate)
        assertEquals(3, outcome.merged.onlineRewardWinsToday)
        assertEquals(mapOf("bob_uid" to 2, "carol_uid" to 1), outcome.merged.onlineRewardOpponentsToday)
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
                totalSolved = 40,
                displayName = "Local Hero",
                avatarId = "avatar_panda",
                rankTier = "Sleuth",
                onlinePoints = 220,
                wins = 6,
                losses = 1,
                draws = 0
            ),
            localUpdatedAtMs = 20_000L,
            lastSyncedUid = "u1",
            lastSyncedMs = 15_000L
        )
        val cloud = CloudUserSnapshot(
            uid = "u1",
            username = "reader_99",
            displayName = "Cloud Hero",
            avatarId = "bad_avatar",
            rankTier = "Reader",
            onlinePoints = 190,
            wins = 4,
            losses = 2,
            draws = 3,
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
        assertEquals("Local Hero", outcome.merged.displayName)
        assertEquals("avatar_panda", outcome.merged.avatarId)
        assertEquals("Sleuth", outcome.merged.rankTier)
        assertEquals(220, outcome.merged.onlinePoints)
        assertEquals(6, outcome.merged.wins)
        assertEquals(2, outcome.merged.losses)
        assertEquals(3, outcome.merged.draws)
        assertFalse(outcome.hasSubstantialConflict)
    }

    @Test
    fun cloudSyncMerger_reinstallAutoAddsOfflineEarnedCoinsWithoutConflict() {
        val cloud = CloudUserSnapshot(
            uid = "u1",
            journeyLevel = 80,
            totalSolved = 120,
            coins = 123_456,
            diamonds = 10,
            updatedAtMs = 5_000L
        )

        // 1. Reinstall, solve a puzzle earning +100 coins (100 welcome + 100 earned = 200)
        val reinstallEarned100 = LocalSyncState(
            preferences = ReadingPreferences(
                journeyLevel = 2,
                totalSolved = 1,
                coins = HuntCoinEconomy.WELCOME_BONUS_COINS + 100,
                diamonds = 2
            ),
            localUpdatedAtMs = 50_000L,
            lastSyncedUid = "",
            lastSyncedMs = 0L
        )
        val merged100 = CloudSyncMerger.merge(uid = "u1", local = reinstallEarned100, cloud = cloud)
        assertEquals(MergeAction.MERGED, merged100.action)
        assertEquals(123_556, merged100.merged.coins) // 123456 + 100 automatically (welcome bonus excluded)
        assertEquals(12, merged100.merged.diamonds)
        assertFalse(merged100.hasSubstantialConflict)

        // 2. Reinstall, earn 100 coins WITHOUT solving any puzzle (e.g. bonus/reward)
        val reinstallBonusOnly = LocalSyncState(
            preferences = ReadingPreferences(
                totalSolved = 0,
                coins = HuntCoinEconomy.WELCOME_BONUS_COINS + 100,
                diamonds = 1
            ),
            localUpdatedAtMs = 50_000L,
            lastSyncedUid = "",
            lastSyncedMs = 0L
        )
        val mergedBonus = CloudSyncMerger.merge(uid = "u1", local = reinstallBonusOnly, cloud = cloud)
        assertEquals(123_556, mergedBonus.merged.coins)
        assertEquals(11, mergedBonus.merged.diamonds)
        assertFalse(mergedBonus.hasSubstantialConflict)

        // 3. Reinstall, earn 0 coins (only welcome bonus) -> no farming exploit
        val reinstallWelcomeOnly = LocalSyncState(
            preferences = ReadingPreferences(
                totalSolved = 0,
                coins = HuntCoinEconomy.WELCOME_BONUS_COINS,
                diamonds = 0
            ),
            localUpdatedAtMs = 50_000L,
            lastSyncedUid = "",
            lastSyncedMs = 0L
        )
        val mergedWelcome = CloudSyncMerger.merge(uid = "u1", local = reinstallWelcomeOnly, cloud = cloud)
        assertEquals(MergeAction.RESTORE_CLOUD, mergedWelcome.action)
        assertEquals(123_456, mergedWelcome.merged.coins)
        assertEquals(10, mergedWelcome.merged.diamonds)

        // 4. Reinstall, spend 40 coins from welcome bonus (total 60) -> never lowers cloud balance
        val reinstallSpent = LocalSyncState(
            preferences = ReadingPreferences(
                totalSolved = 0,
                coins = HuntCoinEconomy.WELCOME_BONUS_COINS - 40,
                diamonds = 0
            ),
            localUpdatedAtMs = 50_000L,
            lastSyncedUid = "",
            lastSyncedMs = 0L
        )
        val mergedSpent = CloudSyncMerger.merge(uid = "u1", local = reinstallSpent, cloud = cloud)
        assertEquals(123_456, mergedSpent.merged.coins)

        // 5. Existing upgraded device (lastSyncedMs > 0L, blank uid) NEVER doubles balance
        val upgradedInstall = LocalSyncState(
            preferences = ReadingPreferences(
                totalSolved = 120,
                coins = 123_456,
                diamonds = 10
            ),
            localUpdatedAtMs = 50_000L,
            lastSyncedUid = "",
            lastSyncedMs = 4_900L
        )
        val mergedUpgraded = CloudSyncMerger.merge(uid = "u1", local = upgradedInstall, cloud = cloud)
        assertEquals(123_456, mergedUpgraded.merged.coins)
        assertEquals(10, mergedUpgraded.merged.diamonds)

        // 6. Account switch on same device (Account A -> Account B) NEVER leaks coins
        val switchedAccount = LocalSyncState(
            preferences = ReadingPreferences(
                totalSolved = 120,
                coins = 999_999,
                diamonds = 500
            ),
            localUpdatedAtMs = 50_000L,
            lastSyncedUid = "account_a",
            lastSyncedMs = 40_000L
        )
        val mergedSwitch = CloudSyncMerger.merge(uid = "u1", local = switchedAccount, cloud = cloud)
        assertEquals(123_456, mergedSwitch.merged.coins)
        assertEquals(10, mergedSwitch.merged.diamonds)
        assertFalse(mergedSwitch.hasSubstantialConflict)
    }

    @Test
    fun cloudSyncMerger_mergesOnlineRewardAntiFarmCapsSafely() {
        val manyOpponents = (1..60).associate { "opp_$it" to 1 }
        val local = LocalSyncState(
            preferences = ReadingPreferences(
                totalSolved = 10,
                coins = 500,
                onlineRewardDate = "2026-12-27",
                onlineRewardWinsToday = 4,
                onlineRewardOpponentsToday = mapOf("bob" to 2, "carol" to 1)
            ),
            localUpdatedAtMs = 20_000L
        )
        val cloudSameDay = CloudUserSnapshot(
            uid = "u1",
            totalSolved = 12,
            coins = 520,
            onlineRewardDate = "2026-12-27",
            onlineRewardWinsToday = 28,
            onlineRewardOpponentsToday = manyOpponents + mapOf("bob" to 1, "dave" to 2),
            updatedAtMs = 22_000L
        )
        val mergedSame = CloudSyncMerger.merge(uid = "u1", local = local, cloud = cloudSameDay).merged
        assertEquals("2026-12-27", mergedSame.onlineRewardDate)
        assertEquals(AvatarCatalog.MAX_ONLINE_REWARD_WINS_PER_DAY, mergedSame.onlineRewardWinsToday)
        assertTrue(mergedSame.onlineRewardOpponentsToday.size <= AvatarCatalog.MAX_ONLINE_REWARD_OPPONENTS)
        assertEquals(2, mergedSame.onlineRewardOpponentsToday["bob"])

        val cloudNextDay = cloudSameDay.copy(
            onlineRewardDate = "2026-12-28",
            onlineRewardWinsToday = 1,
            onlineRewardOpponentsToday = mapOf("eve" to 1)
        )
        val mergedNext = CloudSyncMerger.merge(uid = "u1", local = local, cloud = cloudNextDay).merged
        assertEquals("2026-12-28", mergedNext.onlineRewardDate)
        assertEquals(1, mergedNext.onlineRewardWinsToday)
        assertEquals(mapOf("eve" to 1), mergedNext.onlineRewardOpponentsToday)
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
    fun suggestUsernames_returnsValidUniqueAndShuffledHandles() {
        val fromName = CloudSyncMerger.suggestUsernames(
            displayName = "Rahul Sharma",
            email = "rahul.sharma@gmail.com",
            seed = 0,
            count = 6
        )
        assertEquals(6, fromName.size)
        assertEquals(6, fromName.distinct().size)
        assertTrue(fromName.all { CloudSyncMerger.isValidUsername(it) })
        assertTrue(fromName.any { it.contains("rahul") })

        val shuffled = CloudSyncMerger.suggestUsernames(
            displayName = "Rahul Sharma",
            email = "rahul.sharma@gmail.com",
            seed = 1,
            count = 6
        )
        assertEquals(6, shuffled.size)
        assertTrue(shuffled.all { CloudSyncMerger.isValidUsername(it) })
        assertTrue(shuffled != fromName)

        val fromBlank = CloudSyncMerger.suggestUsernames(
            displayName = "",
            email = "",
            seed = 0,
            count = 6
        )
        assertEquals(6, fromBlank.size)
        assertTrue(fromBlank.all { CloudSyncMerger.isValidUsername(it) })

        val fromLongEmail = CloudSyncMerger.suggestUsernames(
            displayName = "",
            email = "supercalifragilistic.longname@example.com",
            seed = 2,
            count = 6
        )
        assertEquals(6, fromLongEmail.size)
        assertTrue(fromLongEmail.all { CloudSyncMerger.isValidUsername(it) })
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

    @Test
    fun cloudSyncMerger_accountSwitchDoesNotLeakUsernameAndRestoresExistingHandle() {
        val localAccountA = LocalSyncState(
            preferences = ReadingPreferences(totalSolved = 5, coins = 300),
            cachedUsername = "user_alpha",
            localUpdatedAtMs = 30_000L,
            lastSyncedUid = "uid_a",
            lastSyncedMs = 25_000L
        )
        val cloudAccountBWithoutHandle = CloudUserSnapshot(
            uid = "uid_b",
            username = "",
            totalSolved = 2,
            coins = 150,
            updatedAtMs = 20_000L
        )
        val switchedToB = CloudSyncMerger.merge(
            uid = "uid_b",
            local = localAccountA,
            cloud = cloudAccountBWithoutHandle
        )
        assertEquals("", switchedToB.merged.username)

        val cloudAccountBWithHandle = cloudAccountBWithoutHandle.copy(username = "user_beta")
        val restoredB = CloudSyncMerger.merge(
            uid = "uid_b",
            local = localAccountA,
            cloud = cloudAccountBWithHandle
        )
        assertEquals("user_beta", restoredB.merged.username)
    }
}
