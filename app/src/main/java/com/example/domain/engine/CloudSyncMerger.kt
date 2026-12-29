package com.example.domain.engine

import com.example.domain.model.AvatarCatalog
import com.example.domain.model.HuntCoinEconomy
import com.example.domain.model.LevelSpec
import com.example.domain.model.MonthlyCheckInSpec
import com.example.domain.model.ReadingFontOption
import com.example.domain.model.ReadingPaperTheme
import com.example.domain.model.ReadingPreferences
import java.util.Locale

/**
 * Clean `(default)` Firestore user profile & offline restore snapshot (schema v2).
 * Legacy dead fields (`pureRead*`, `checkInStreakDay`, `weeklyDiamondConversions*`, `photoUrl`)
 * are intentionally excluded from cloud sync writes.
 */
data class CloudUserSnapshot(
    val uid: String,
    val username: String = "",
    val displayName: String = "",
    val avatarId: String = AvatarCatalog.DEFAULT_ID,
    val rankTier: String = AvatarCatalog.DEFAULT_RANK_TIER,
    val onlinePoints: Int = 0,
    val wins: Int = 0,
    val losses: Int = 0,
    val draws: Int = 0,
    val schemaVersion: Int = CloudSyncMerger.CURRENT_SCHEMA_VERSION,
    val journeyLevel: Int = 1,
    val completedCampaignLevels: Set<Int> = emptySet(),
    val masteryDiamondLevels: Set<Int> = emptySet(),
    val campaignLevelStars: Map<Int, Int> = emptyMap(),
    val campaignLevelMasteryTiers: Map<Int, LevelMasteryTier> = emptyMap(),
    val campaignLevelAttempts: Map<Int, Int> = emptyMap(),
    val unlockedCampaignBatches: Int = 1,
    val huntTopicTiers: Map<String, Int> = emptyMap(),
    val coins: Int = 0,
    val diamonds: Int = 0,
    val streakDays: Int = 0,
    val lastPlayedEpochDay: Long = -1L,
    val totalSolved: Int = 0,
    val dailySolvedDate: String = "",
    val dailyStreak: Int = 0,
    val dailyBestAccuracyPct: Int = 0,
    val dailyBestSeconds: Int = 0,
    val onlineRewardDate: String = "",
    val onlineRewardWinsToday: Int = 0,
    val onlineRewardOpponentsToday: Map<String, Int> = emptyMap(),
    val ownedReadingThemes: Set<String> = emptySet(),
    val activeReadingThemeId: String = "",
    val ownedReadingFonts: Set<String> = emptySet(),
    val activeReadingFontId: String = "",
    val monthlyCycleNumber: Int = 1,
    val monthlyCycleStartEpochDay: Long = -1L,
    val monthlyClaimedDays: Set<Int> = emptySet(),
    val monthlyLastClaimEpochDay: Long = -1L,
    val updatedAtMs: Long = 0L
)

data class LocalSyncState(
    val preferences: ReadingPreferences,
    val cachedUsername: String = "",
    val localUpdatedAtMs: Long = 0L,
    val isDirty: Boolean = false,
    val lastSyncedUid: String = "",
    val lastSyncedMs: Long = 0L
)

enum class MergeAction {
    PUSH_LOCAL,
    RESTORE_CLOUD,
    MERGED
}

data class MergeOutcome(
    val action: MergeAction,
    val merged: CloudUserSnapshot,
    val hasSubstantialConflict: Boolean = false,
    val conflictSummary: String? = null
)

/**
 * Pure-JVM offline-first cloud merge & fresh-install restore logic.
 */
object CloudSyncMerger {
    const val CURRENT_SCHEMA_VERSION = 2
    private val USERNAME_REGEX = Regex("^[a-z0-9_]{3,20}$")
    private val validThemeIds: Set<String> = ReadingPaperTheme.entries.mapTo(HashSet()) { it.id }
    private val validFontIds: Set<String> = ReadingFontOption.entries.mapTo(HashSet()) { it.id }
    const val CONFLICT_COIN_DELTA_THRESHOLD = 200
    const val CONFLICT_DIAMOND_DELTA_THRESHOLD = 2
    const val MAX_CLOUD_COINS = 100_000_000
    const val MAX_CLOUD_DIAMONDS = 10_000_000

    fun normalizeUsername(raw: String): String =
        raw.trim().removePrefix("@").lowercase(Locale.US)

    fun isValidUsername(raw: String): Boolean =
        USERNAME_REGEX.matches(normalizeUsername(raw))

    /**
     * Generates valid, distinct @username suggestions locally from the selected Google account's
     * display name and/or email prefix (zero Firestore reads). Incrementing [seed] shuffles sets.
     */
    fun suggestUsernames(
        displayName: String,
        email: String = "",
        seed: Int = 0,
        count: Int = 6
    ): List<String> {
        val targetCount = count.coerceIn(1, 12)
        val cleanNameTokens = displayName.lowercase(Locale.US)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.isNotEmpty() }
        val emailLocal = email.substringBefore("@").lowercase(Locale.US)
        val cleanEmailTokens = emailLocal
            .split(Regex("[^a-z0-9]+"))
            .filter { it.isNotEmpty() }

        val first = cleanNameTokens.firstOrNull()
            ?: cleanEmailTokens.firstOrNull()
            ?: ""
        val last = cleanNameTokens.drop(1).firstOrNull()
            ?: cleanEmailTokens.drop(1).firstOrNull()
            ?: ""

        val safeFirst = first.filter { it in 'a'..'z' || it in '0'..'9' }.take(12)
        val safeLast = last.filter { it in 'a'..'z' || it in '0'..'9' }.take(10)
        val hashBase = kotlin.math.abs((safeFirst + safeLast + emailLocal).hashCode())
        val n1 = 10 + ((hashBase + seed * 17) % 89)
        val n2 = 10 + ((hashBase + seed * 31 + 23) % 89)
        val n3 = 100 + ((hashBase + seed * 43 + 7) % 899)

        val primaryPool = buildList {
            if (safeFirst.isNotEmpty() && safeLast.isNotEmpty()) {
                add("${safeFirst}_${safeLast}".take(20))
                add("${safeFirst}${safeLast}".take(20))
                add("${safeFirst}_${safeLast.first()}".take(20))
                add("${safeLast}_${safeFirst}".take(20))
            }
            if (safeFirst.length >= 3) {
                add(safeFirst)
            }
            if (safeFirst.isNotEmpty()) {
                add("${safeFirst}_hunter".take(20))
                add("${safeFirst}_reads".take(20))
                add("${safeFirst}_words".take(20))
                add("word_${safeFirst}".take(20))
                add("${safeFirst}_quest".take(20))
                add("${safeFirst}_plays".take(20))
                add("sleuth_${safeFirst}".take(20))
                add("${safeFirst}_lexi".take(20))
                add("${safeFirst}_$n1".take(20))
                add("${safeFirst}$n2".take(20))
                add("${safeFirst}_$n3".take(20))
            }
            if (safeLast.length >= 3) {
                add("${safeLast}_reads".take(20))
                add("${safeLast}_hunter".take(20))
                add("${safeLast}_$n1".take(20))
            }
        }

        val fallbackPool = listOf(
            "word_hunter",
            "keen_reader",
            "ink_sleuth",
            "clue_seeker",
            "page_finder",
            "lexi_player",
            "story_scout",
            "quiet_scholar",
            "swift_reader",
            "word_explorer",
            "paper_detective",
            "clever_hunter"
        ).mapIndexed { idx, base ->
            if (seed == 0 && idx < 4) base else "${base}_$n1".take(20)
        }

        val validPrimary = primaryPool
            .map { normalizeUsername(it).trim('_').take(20) }
            .filter { isValidUsername(it) }
            .distinct()

        val orderedPrimary = if (validPrimary.isEmpty()) {
            emptyList()
        } else if (seed == 0) {
            validPrimary
        } else {
            val shift = (seed * 3).mod(validPrimary.size)
            validPrimary.drop(shift) + validPrimary.take(shift)
        }

        val result = LinkedHashSet<String>()
        orderedPrimary.forEach { if (result.size < targetCount) result.add(it) }
        if (result.size < targetCount) {
            val shift = if (seed == 0) 0 else (seed * 2).mod(fallbackPool.size)
            val rotatedFallback = fallbackPool.drop(shift) + fallbackPool.take(shift)
            rotatedFallback
                .map { normalizeUsername(it).trim('_').take(20) }
                .filter { isValidUsername(it) }
                .forEach { if (result.size < targetCount) result.add(it) }
        }
        return result.toList()
    }

    fun isFreshInstall(local: LocalSyncState): Boolean {
        val prefs = local.preferences
        return prefs.totalSolved == 0 &&
            prefs.completedCampaignLevels.isEmpty() &&
            prefs.journeyLevel <= 1 &&
            prefs.coins <= HuntCoinEconomy.WELCOME_BONUS_COINS &&
            prefs.diamonds == 0 &&
            prefs.wins == 0 &&
            prefs.losses == 0 &&
            prefs.draws == 0 &&
            prefs.onlinePoints == 0
    }

    fun fromLocal(
        uid: String,
        local: LocalSyncState,
        displayName: String = ""
    ): CloudUserSnapshot {
        val prefs = local.preferences
        val resolvedDisplayName = AvatarCatalog.sanitizeDisplayName(
            prefs.displayName.ifBlank { displayName }
        )
        return CloudUserSnapshot(
            uid = uid,
            username = normalizeUsername(local.cachedUsername).takeIf { isValidUsername(it) } ?: "",
            displayName = resolvedDisplayName,
            avatarId = AvatarCatalog.sanitizeId(prefs.avatarId),
            rankTier = AvatarCatalog.sanitizeRankTier(prefs.rankTier),
            onlinePoints = prefs.onlinePoints.coerceAtLeast(0),
            wins = prefs.wins.coerceAtLeast(0),
            losses = prefs.losses.coerceAtLeast(0),
            draws = prefs.draws.coerceAtLeast(0),
            schemaVersion = CURRENT_SCHEMA_VERSION,
            journeyLevel = prefs.journeyLevel.coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL),
            completedCampaignLevels = prefs.completedCampaignLevels,
            masteryDiamondLevels = prefs.masteryDiamondLevels,
            campaignLevelStars = prefs.campaignLevelStars,
            campaignLevelMasteryTiers = prefs.campaignLevelMasteryTiers,
            campaignLevelAttempts = prefs.campaignLevelAttempts,
            unlockedCampaignBatches = prefs.unlockedCampaignBatches.coerceIn(1, LevelSpec.MAX_CAMPAIGN_BATCHES),
            huntTopicTiers = prefs.huntTopicTiers.entries
                .take(HuntAdaptiveEngine.MAX_STORED_TOPICS)
                .associate { it.key to HuntAdaptiveEngine.clampTier(it.value) },
            coins = prefs.coins.coerceAtLeast(0),
            diamonds = prefs.diamonds.coerceAtLeast(0),
            streakDays = prefs.streakDays.coerceAtLeast(0),
            lastPlayedEpochDay = prefs.lastPlayedEpochDay,
            totalSolved = prefs.totalSolved.coerceAtLeast(0),
            dailySolvedDate = prefs.dailySolvedDate.take(16),
            dailyStreak = prefs.dailyStreak.coerceAtLeast(0),
            dailyBestAccuracyPct = prefs.dailyBestAccuracyPct.coerceIn(0, 100),
            dailyBestSeconds = prefs.dailyBestSeconds.coerceIn(0, 86_400),
            onlineRewardDate = prefs.onlineRewardDate.take(16),
            onlineRewardWinsToday = prefs.onlineRewardWinsToday.coerceIn(0, AvatarCatalog.MAX_ONLINE_REWARD_WINS_PER_DAY),
            onlineRewardOpponentsToday = sanitizeOpponentsMap(prefs.onlineRewardOpponentsToday),
            ownedReadingThemes = (prefs.ownedReadingThemes.filter { it in validThemeIds } + ReadingPaperTheme.DEFAULT.id).toSet(),
            activeReadingThemeId = prefs.activeReadingTheme.id,
            ownedReadingFonts = (prefs.ownedReadingFonts.filter { it in validFontIds } + ReadingFontOption.DEFAULT.id).toSet(),
            activeReadingFontId = prefs.activeReadingFont.id,
            monthlyCycleNumber = prefs.monthlyCycleNumber.coerceAtLeast(1),
            monthlyCycleStartEpochDay = prefs.monthlyCycleStartEpochDay,
            monthlyClaimedDays = prefs.monthlyClaimedDays
                .filter { it in 1..MonthlyCheckInSpec.CYCLE_LENGTH_DAYS }
                .toSet(),
            monthlyLastClaimEpochDay = prefs.monthlyLastClaimEpochDay,
            updatedAtMs = local.localUpdatedAtMs
        )
    }

    fun merge(
        uid: String,
        local: LocalSyncState,
        cloud: CloudUserSnapshot?,
        displayName: String = ""
    ): MergeOutcome {
        val localSnap = fromLocal(uid, local, displayName)
        if (cloud == null) {
            return MergeOutcome(action = MergeAction.PUSH_LOCAL, merged = localSnap)
        }

        // Fresh install / cloud restore: cloud wins completely (sanitizing profile bounds)
        if (isFreshInstall(local)) {
            val restored = cloud.copy(
                uid = uid,
                schemaVersion = maxOf(cloud.schemaVersion, CURRENT_SCHEMA_VERSION),
                displayName = AvatarCatalog.sanitizeDisplayName(
                    cloud.displayName.ifBlank { displayName }
                ),
                avatarId = AvatarCatalog.sanitizeId(cloud.avatarId),
                rankTier = AvatarCatalog.sanitizeRankTier(cloud.rankTier),
                onlinePoints = cloud.onlinePoints.coerceAtLeast(0),
                wins = cloud.wins.coerceAtLeast(0),
                losses = cloud.losses.coerceAtLeast(0),
                draws = cloud.draws.coerceAtLeast(0),
                onlineRewardDate = cloud.onlineRewardDate.take(16),
                onlineRewardWinsToday = cloud.onlineRewardWinsToday.coerceIn(0, AvatarCatalog.MAX_ONLINE_REWARD_WINS_PER_DAY),
                onlineRewardOpponentsToday = sanitizeOpponentsMap(cloud.onlineRewardOpponentsToday)
            )
            return MergeOutcome(action = MergeAction.RESTORE_CLOUD, merged = restored)
        }

        val isSwitchingAccount =
            local.lastSyncedUid.isNotBlank() && local.lastSyncedUid != uid
        val isFreshGuestReinstall =
            local.lastSyncedUid.isBlank() && local.lastSyncedMs == 0L

        val preferLocalForMutable = local.localUpdatedAtMs >= cloud.updatedAtMs
        val mergedCoins: Int
        val mergedDiamonds: Int
        when {
            isFreshGuestReinstall -> {
                // On reinstall login, automatically add only coins earned above the free welcome bonus
                // so players never lose offline progress and never get prompted with a conflict dialog.
                val guestEarnedCoins = (localSnap.coins - HuntCoinEconomy.WELCOME_BONUS_COINS).coerceAtLeast(0)
                val guestEarnedDiamonds = localSnap.diamonds.coerceAtLeast(0)
                mergedCoins = (cloud.coins.toLong() + guestEarnedCoins.toLong())
                    .coerceIn(0L, MAX_CLOUD_COINS.toLong())
                    .toInt()
                mergedDiamonds = (cloud.diamonds.toLong() + guestEarnedDiamonds.toLong())
                    .coerceIn(0L, MAX_CLOUD_DIAMONDS.toLong())
                    .toInt()
            }
            isSwitchingAccount -> {
                // Never merge Account A's local balance into Account B on the same device.
                mergedCoins = cloud.coins.coerceIn(0, MAX_CLOUD_COINS)
                mergedDiamonds = cloud.diamonds.coerceIn(0, MAX_CLOUD_DIAMONDS)
            }
            else -> {
                // Same linked account (including upgrades where lastSyncedMs > 0L): keep newer balance, never double-add.
                mergedCoins = (if (preferLocalForMutable) localSnap.coins else cloud.coins)
                    .coerceIn(0, MAX_CLOUD_COINS)
                mergedDiamonds = (if (preferLocalForMutable) localSnap.diamonds else cloud.diamonds)
                    .coerceIn(0, MAX_CLOUD_DIAMONDS)
            }
        }
        val unionCompleted = (localSnap.completedCampaignLevels + cloud.completedCampaignLevels)
            .filter { it in 1..LevelSpec.MAX_CAMPAIGN_LEVEL }.toSet()
        val unionMastery = (localSnap.masteryDiamondLevels + cloud.masteryDiamondLevels)
            .filter { it in 1..LevelSpec.MAX_CAMPAIGN_LEVEL }.toSet()

        val mergedStars = HashMap<Int, Int>(localSnap.campaignLevelStars)
        cloud.campaignLevelStars.forEach { (lvl, stars) ->
            if (lvl in 1..LevelSpec.MAX_CAMPAIGN_LEVEL) {
                val prev = mergedStars[lvl] ?: 0
                mergedStars[lvl] = maxOf(prev, stars.coerceIn(LevelStarRating.MIN_STARS, LevelStarRating.MAX_STARS))
            }
        }

        val mergedMasteryTiers = HashMap<Int, LevelMasteryTier>(localSnap.campaignLevelMasteryTiers)
        cloud.campaignLevelMasteryTiers.forEach { (lvl, tier) ->
            if (lvl in 1..LevelSpec.MAX_CAMPAIGN_LEVEL && tier != LevelMasteryTier.NONE) {
                val prev = mergedMasteryTiers[lvl] ?: LevelMasteryTier.NONE
                mergedMasteryTiers[lvl] = LevelMasteryTier.max(prev, tier)
            }
        }

        val mergedAttempts = HashMap<Int, Int>(localSnap.campaignLevelAttempts)
        cloud.campaignLevelAttempts.forEach { (lvl, count) ->
            if (lvl in 1..LevelSpec.MAX_CAMPAIGN_LEVEL && count > 0) {
                val prev = mergedAttempts[lvl] ?: 0
                mergedAttempts[lvl] = maxOf(prev, count)
            }
        }

        val mergedTiers = LinkedHashMap<String, Int>(localSnap.huntTopicTiers)
        cloud.huntTopicTiers.forEach { (topic, tier) ->
            val prev = mergedTiers[topic]
            val clamped = HuntAdaptiveEngine.clampTier(tier)
            mergedTiers[topic] = if (prev == null) clamped else maxOf(prev, clamped)
        }
        while (mergedTiers.size > HuntAdaptiveEngine.MAX_STORED_TOPICS) {
            val oldest = mergedTiers.keys.firstOrNull() ?: break
            mergedTiers.remove(oldest)
        }

        val mergedBatches = computeMergedBatches(
            baseBatches = maxOf(localSnap.unlockedCampaignBatches, cloud.unlockedCampaignBatches),
            completed = unionCompleted,
            stars = mergedStars
        )

        val mergedDailyDate = maxOf(localSnap.dailySolvedDate, cloud.dailySolvedDate)
        val mergedDailyAcc = when {
            localSnap.dailySolvedDate == mergedDailyDate && cloud.dailySolvedDate == mergedDailyDate ->
                maxOf(localSnap.dailyBestAccuracyPct, cloud.dailyBestAccuracyPct)
            localSnap.dailySolvedDate == mergedDailyDate -> localSnap.dailyBestAccuracyPct
            else -> cloud.dailyBestAccuracyPct
        }
        val mergedDailySec = when {
            localSnap.dailySolvedDate == mergedDailyDate && cloud.dailySolvedDate == mergedDailyDate -> {
                val a = localSnap.dailyBestSeconds.takeIf { it > 0 }
                val b = cloud.dailyBestSeconds.takeIf { it > 0 }
                when {
                    a != null && b != null -> minOf(a, b)
                    else -> a ?: b ?: 0
                }
            }
            localSnap.dailySolvedDate == mergedDailyDate -> localSnap.dailyBestSeconds
            else -> cloud.dailyBestSeconds
        }

        // Merge online anti-farm daily tracking: newer date resets daily counters; same date takes max per opponent.
        val mergedOnlineRewardDate = maxOf(localSnap.onlineRewardDate, cloud.onlineRewardDate)
        val mergedOnlineWinsToday: Int
        val mergedOnlineOpponentsToday: Map<String, Int>
        when {
            localSnap.onlineRewardDate == mergedOnlineRewardDate && cloud.onlineRewardDate == mergedOnlineRewardDate -> {
                mergedOnlineWinsToday = maxOf(localSnap.onlineRewardWinsToday, cloud.onlineRewardWinsToday)
                    .coerceIn(0, AvatarCatalog.MAX_ONLINE_REWARD_WINS_PER_DAY)
                val combined = LinkedHashMap<String, Int>(localSnap.onlineRewardOpponentsToday)
                cloud.onlineRewardOpponentsToday.forEach { (oppUid, count) ->
                    val safeOpp = oppUid.trim().take(128)
                    val safeCount = count.coerceAtLeast(0)
                    if (safeOpp.isNotEmpty() && safeCount > 0) {
                        combined[safeOpp] = maxOf(combined[safeOpp] ?: 0, safeCount)
                    }
                }
                mergedOnlineOpponentsToday = sanitizeOpponentsMap(combined)
            }
            localSnap.onlineRewardDate == mergedOnlineRewardDate -> {
                mergedOnlineWinsToday = localSnap.onlineRewardWinsToday
                mergedOnlineOpponentsToday = localSnap.onlineRewardOpponentsToday
            }
            else -> {
                mergedOnlineWinsToday = cloud.onlineRewardWinsToday
                    .coerceIn(0, AvatarCatalog.MAX_ONLINE_REWARD_WINS_PER_DAY)
                mergedOnlineOpponentsToday = sanitizeOpponentsMap(cloud.onlineRewardOpponentsToday)
            }
        }

        val mergedOwnedThemes = (
            localSnap.ownedReadingThemes +
                cloud.ownedReadingThemes +
                ReadingPaperTheme.DEFAULT.id
            ).filter { it in validThemeIds }.toSet()
        val preferredThemeId = if (preferLocalForMutable) {
            localSnap.activeReadingThemeId.ifBlank { cloud.activeReadingThemeId }
        } else {
            cloud.activeReadingThemeId.ifBlank { localSnap.activeReadingThemeId }
        }
        val mergedActiveThemeId = if (preferredThemeId in validThemeIds) {
            preferredThemeId
        } else {
            ReadingPaperTheme.DEFAULT.id
        }

        val mergedOwnedFonts = (
            localSnap.ownedReadingFonts +
                cloud.ownedReadingFonts +
                ReadingFontOption.DEFAULT.id
            ).filter { it in validFontIds }.toSet()
        val preferredFontId = if (preferLocalForMutable) {
            localSnap.activeReadingFontId.ifBlank { cloud.activeReadingFontId }
        } else {
            cloud.activeReadingFontId.ifBlank { localSnap.activeReadingFontId }
        }
        val mergedActiveFontId = if (preferredFontId in validFontIds) {
            preferredFontId
        } else {
            ReadingFontOption.DEFAULT.id
        }

        val hasLocalCalendar = localSnap.monthlyCycleStartEpochDay >= 0L ||
            localSnap.monthlyClaimedDays.isNotEmpty() ||
            localSnap.monthlyLastClaimEpochDay >= 0L
        val hasCloudCalendar = cloud.monthlyCycleStartEpochDay >= 0L ||
            cloud.monthlyClaimedDays.isNotEmpty() ||
            cloud.monthlyLastClaimEpochDay >= 0L
        val mergedCycleNumber: Int
        val mergedCycleStart: Long
        val mergedClaimedDays: Set<Int>
        val mergedLastClaimDay: Long
        when {
            !hasCloudCalendar && hasLocalCalendar -> {
                mergedCycleNumber = localSnap.monthlyCycleNumber.coerceAtLeast(1)
                mergedCycleStart = localSnap.monthlyCycleStartEpochDay
                mergedClaimedDays = localSnap.monthlyClaimedDays
                    .filter { it in 1..MonthlyCheckInSpec.CYCLE_LENGTH_DAYS }.toSet()
                mergedLastClaimDay = localSnap.monthlyLastClaimEpochDay
            }
            !hasLocalCalendar && hasCloudCalendar -> {
                mergedCycleNumber = cloud.monthlyCycleNumber.coerceAtLeast(1)
                mergedCycleStart = cloud.monthlyCycleStartEpochDay
                mergedClaimedDays = cloud.monthlyClaimedDays
                    .filter { it in 1..MonthlyCheckInSpec.CYCLE_LENGTH_DAYS }.toSet()
                mergedLastClaimDay = cloud.monthlyLastClaimEpochDay
            }
            localSnap.monthlyCycleNumber > cloud.monthlyCycleNumber -> {
                mergedCycleNumber = localSnap.monthlyCycleNumber.coerceAtLeast(1)
                mergedCycleStart = localSnap.monthlyCycleStartEpochDay
                mergedClaimedDays = localSnap.monthlyClaimedDays
                    .filter { it in 1..MonthlyCheckInSpec.CYCLE_LENGTH_DAYS }.toSet()
                mergedLastClaimDay = maxOf(localSnap.monthlyLastClaimEpochDay, cloud.monthlyLastClaimEpochDay)
            }
            cloud.monthlyCycleNumber > localSnap.monthlyCycleNumber -> {
                mergedCycleNumber = cloud.monthlyCycleNumber.coerceAtLeast(1)
                mergedCycleStart = cloud.monthlyCycleStartEpochDay
                mergedClaimedDays = cloud.monthlyClaimedDays
                    .filter { it in 1..MonthlyCheckInSpec.CYCLE_LENGTH_DAYS }.toSet()
                mergedLastClaimDay = maxOf(localSnap.monthlyLastClaimEpochDay, cloud.monthlyLastClaimEpochDay)
            }
            else -> {
                mergedCycleNumber = maxOf(localSnap.monthlyCycleNumber, cloud.monthlyCycleNumber, 1)
                mergedCycleStart = when {
                    localSnap.monthlyCycleStartEpochDay >= 0L && cloud.monthlyCycleStartEpochDay >= 0L ->
                        minOf(localSnap.monthlyCycleStartEpochDay, cloud.monthlyCycleStartEpochDay)
                    localSnap.monthlyCycleStartEpochDay >= 0L -> localSnap.monthlyCycleStartEpochDay
                    else -> cloud.monthlyCycleStartEpochDay
                }
                mergedClaimedDays = (localSnap.monthlyClaimedDays + cloud.monthlyClaimedDays)
                    .filter { it in 1..MonthlyCheckInSpec.CYCLE_LENGTH_DAYS }.toSet()
                mergedLastClaimDay = maxOf(localSnap.monthlyLastClaimEpochDay, cloud.monthlyLastClaimEpochDay)
            }
        }

        val mergedDisplayName = AvatarCatalog.sanitizeDisplayName(
            if (preferLocalForMutable) {
                localSnap.displayName.ifBlank { cloud.displayName }
            } else {
                cloud.displayName.ifBlank { localSnap.displayName }
            }
        )
        val mergedAvatarId = AvatarCatalog.sanitizeId(
            if (preferLocalForMutable) localSnap.avatarId else cloud.avatarId
        )
        val mergedRankTier = AvatarCatalog.sanitizeRankTier(
            if (preferLocalForMutable) {
                localSnap.rankTier.ifBlank { cloud.rankTier }
            } else {
                cloud.rankTier.ifBlank { localSnap.rankTier }
            }
        )

        val merged = CloudUserSnapshot(
            uid = uid,
            username = if (isSwitchingAccount) {
                cloud.username
            } else {
                cloud.username.ifBlank { localSnap.username }
            },
            displayName = mergedDisplayName,
            avatarId = mergedAvatarId,
            rankTier = mergedRankTier,
            onlinePoints = maxOf(localSnap.onlinePoints, cloud.onlinePoints).coerceAtLeast(0),
            wins = maxOf(localSnap.wins, cloud.wins).coerceAtLeast(0),
            losses = maxOf(localSnap.losses, cloud.losses).coerceAtLeast(0),
            draws = maxOf(localSnap.draws, cloud.draws).coerceAtLeast(0),
            schemaVersion = maxOf(localSnap.schemaVersion, cloud.schemaVersion, CURRENT_SCHEMA_VERSION),
            journeyLevel = maxOf(localSnap.journeyLevel, cloud.journeyLevel).coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL),
            completedCampaignLevels = unionCompleted,
            masteryDiamondLevels = unionMastery,
            campaignLevelStars = mergedStars,
            campaignLevelMasteryTiers = mergedMasteryTiers,
            campaignLevelAttempts = mergedAttempts,
            unlockedCampaignBatches = mergedBatches,
            huntTopicTiers = mergedTiers,
            coins = mergedCoins,
            diamonds = mergedDiamonds,
            streakDays = if (localSnap.lastPlayedEpochDay >= cloud.lastPlayedEpochDay) {
                maxOf(localSnap.streakDays, if (localSnap.lastPlayedEpochDay == cloud.lastPlayedEpochDay) cloud.streakDays else 0)
            } else {
                cloud.streakDays
            },
            lastPlayedEpochDay = maxOf(localSnap.lastPlayedEpochDay, cloud.lastPlayedEpochDay),
            totalSolved = maxOf(localSnap.totalSolved, cloud.totalSolved),
            dailySolvedDate = mergedDailyDate,
            dailyStreak = if (localSnap.dailySolvedDate >= cloud.dailySolvedDate) {
                maxOf(localSnap.dailyStreak, if (localSnap.dailySolvedDate == cloud.dailySolvedDate) cloud.dailyStreak else 0)
            } else {
                cloud.dailyStreak
            },
            dailyBestAccuracyPct = mergedDailyAcc,
            dailyBestSeconds = mergedDailySec,
            onlineRewardDate = mergedOnlineRewardDate,
            onlineRewardWinsToday = mergedOnlineWinsToday,
            onlineRewardOpponentsToday = mergedOnlineOpponentsToday,
            ownedReadingThemes = mergedOwnedThemes,
            activeReadingThemeId = mergedActiveThemeId,
            ownedReadingFonts = mergedOwnedFonts,
            activeReadingFontId = mergedActiveFontId,
            monthlyCycleNumber = mergedCycleNumber,
            monthlyCycleStartEpochDay = mergedCycleStart,
            monthlyClaimedDays = mergedClaimedDays,
            monthlyLastClaimEpochDay = mergedLastClaimDay,
            updatedAtMs = maxOf(localSnap.updatedAtMs, cloud.updatedAtMs)
        )

        return MergeOutcome(
            action = MergeAction.MERGED,
            merged = merged,
            hasSubstantialConflict = false,
            conflictSummary = null
        )
    }

    internal fun sanitizeOpponentsMap(raw: Map<String, Int>): Map<String, Int> {
        val cleaned = linkedMapOf<String, Int>()
        raw.entries.forEach { (key, count) ->
            val safeKey = key.trim().take(128)
            if (safeKey.isNotEmpty() && count > 0) {
                cleaned[safeKey] = count.coerceAtMost(100)
            }
            if (cleaned.size >= AvatarCatalog.MAX_ONLINE_REWARD_OPPONENTS) {
                return cleaned
            }
        }
        return cleaned
    }

    private fun computeMergedBatches(
        baseBatches: Int,
        completed: Set<Int>,
        stars: Map<Int, Int>
    ): Int {
        var batches = baseBatches.coerceIn(1, LevelSpec.MAX_CAMPAIGN_BATCHES)
        while (batches < LevelSpec.MAX_CAMPAIGN_BATCHES) {
            if (LevelStarRating.shouldUnlockNextBatch(batches, stars, completed)) {
                batches++
            } else {
                break
            }
        }
        return batches
    }
}
