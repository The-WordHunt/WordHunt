package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.engine.CloudSyncMerger
import com.example.domain.engine.CloudUserSnapshot
import com.example.domain.engine.HuntAdaptiveEngine
import com.example.domain.engine.HuntMood
import com.example.domain.engine.LevelMasteryTier
import com.example.domain.engine.LevelPersonalBest
import com.example.domain.engine.LevelStarRating
import com.example.domain.engine.LocalSyncState
import com.example.domain.model.AvatarCatalog
import com.example.domain.model.DiamondBundle
import com.example.domain.model.HuntCoinEconomy
import com.example.domain.model.LevelSpec
import com.example.domain.model.MonthlyCheckInSpec
import com.example.domain.model.MultiplayerSpec
import com.example.domain.model.PassageSource
import com.example.domain.model.PassageTheme
import com.example.domain.model.HighlighterColorPreset
import com.example.domain.model.HighlighterPreferences
import com.example.domain.model.ReadingFontOption
import com.example.domain.model.ReadingPaperTheme
import com.example.domain.model.ReadingPreferences
import com.example.domain.model.TargetDisplayMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.readingPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "wordhunt_prefs"
)

data class CampaignSolveOutcome(
    val nextRecommendedLevel: Int,
    val unlockedNewBatch: Boolean,
    val clearedInActiveBatch: Int,
    val diamondsAwarded: Int = 0,
    val coinsAwarded: Int = 0,
    val starsEarned: Int = 0,
    val bestStars: Int = 0,
    val starsInActiveBatch: Int = 0,
    val masteryDiamondsAwarded: Int = 0,
    val masteryTierEarned: LevelMasteryTier = LevelMasteryTier.NONE,
    val highestMasteryTier: LevelMasteryTier = LevelMasteryTier.NONE,
    val isNewSubTier: Boolean = false,
    val isBestKept: Boolean = false,
    val bestAccuracyPct: Int = 0,
    val bestAssistsUsed: Int = 0
)

data class OnlineRewardSnapshot(
    val winsToday: Int,
    val opponentWinsToday: Int
)

data class CachedLeaderboardRecord(
    val dateKey: String,
    val limit: Int,
    val fetchedAtMs: Long,
    val payloadJson: String
)

data class HuntOrDailySolveOutcome(
    val diamondsAwarded: Int = 0
)

data class EarlyBatchUnlockOutcome(
    val success: Boolean,
    val coinsRemaining: Int,
    val unlockedBatchEndLevel: Int
)

data class DailyCoinsClaimOutcome(
    val success: Boolean,
    val coinsAwarded: Int,
    val diamondsAwarded: Int,
    val streakDay: Int,
    val totalCoins: Int,
    val totalDiamonds: Int,
    val remainingCooldownMs: Long
)

data class MonthlyDayClaimOutcome(
    val success: Boolean,
    val day: Int,
    val cycleNumber: Int,
    val coinsAwarded: Int,
    val diamondsAwarded: Int,
    val totalCoins: Int,
    val totalDiamonds: Int,
    val isRecovery: Boolean = false,
    val alreadyClaimed: Boolean = false,
    val adRequired: Boolean = false,
    val limitReachedReason: String? = null
)

data class DiamondBundlePurchaseOutcome(
    val success: Boolean,
    val bundle: DiamondBundle,
    val coinsRemaining: Int,
    val totalDiamonds: Int
)

data class SpendCoinsOutcome(
    val success: Boolean,
    val coinsSpent: Int,
    val coinsRemaining: Int
)

data class SpendDiamondsOutcome(
    val success: Boolean,
    val diamondsSpent: Int,
    val diamondsRemaining: Int
)

data class CosmeticPurchaseOutcome(
    val success: Boolean,
    val purchasedNow: Boolean,
    val coinsSpent: Int,
    val coinsRemaining: Int
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val FONT_SIZE_SP = floatPreferencesKey("font_size_sp")
        val CUSTOM_LEVEL = intPreferencesKey("custom_level")
        val HUNT_MOOD = stringPreferencesKey("hunt_mood")
        val HUNT_TOPIC_TIERS = stringSetPreferencesKey("hunt_topic_tiers")
        val SELECTED_THEME = stringPreferencesKey("selected_theme")
        val DISPLAY_MODE = stringPreferencesKey("display_mode")
        val JOURNEY_LEVEL = intPreferencesKey("journey_level")
        val COMPLETED_CAMPAIGN_LEVELS = stringSetPreferencesKey("completed_campaign_levels")
        val CAMPAIGN_LEVEL_STARS = stringSetPreferencesKey("campaign_level_stars")
        val CAMPAIGN_LEVEL_MASTERY_TIERS = stringSetPreferencesKey("campaign_level_mastery_tiers")
        val CAMPAIGN_LEVEL_BEST_ACCURACY = stringSetPreferencesKey("campaign_level_best_accuracy")
        val CAMPAIGN_LEVEL_BEST_ASSISTS = stringSetPreferencesKey("campaign_level_best_assists")
        val MASTERY_DIAMOND_LEVELS = stringSetPreferencesKey("mastery_diamond_levels")
        val REWARDED_FULL_BATCHES = stringSetPreferencesKey("rewarded_full_batches")
        val CAMPAIGN_LEVEL_ATTEMPTS = stringSetPreferencesKey("campaign_level_attempts")
        val HUNT_ATTEMPT_COUNTS = stringSetPreferencesKey("hunt_attempt_counts")
        val NEWS_RECENT_ARTICLES = stringSetPreferencesKey("news_recent_articles")
        val TOPIC_RECENT_ARTICLES = stringSetPreferencesKey("topic_recent_articles")
        val UNLOCKED_CAMPAIGN_BATCHES = intPreferencesKey("unlocked_campaign_batches")
        val COINS = intPreferencesKey("hunt_coins")
        val COINS_INITIALIZED = booleanPreferencesKey("hunt_coins_initialized")
        val DIAMONDS = intPreferencesKey("hunt_diamonds")
        val LAST_DAILY_COINS_CLAIM_MS = longPreferencesKey("last_daily_coins_claim_ms")
        val CHECKIN_STREAK_DAY = intPreferencesKey("checkin_streak_day")
        val STREAK_DAYS = intPreferencesKey("streak_days")
        val LAST_PLAYED_DAY = longPreferencesKey("last_played_epoch_day")
        val TOTAL_SOLVED = intPreferencesKey("total_solved")
        val DAILY_SOLVED_DATE = stringPreferencesKey("daily_solved_date")
        val DAILY_STREAK = intPreferencesKey("daily_streak")
        val DAILY_BEST_ACCURACY = intPreferencesKey("daily_best_accuracy")
        val DAILY_BEST_SECONDS = intPreferencesKey("daily_best_seconds")
        val WEEKLY_DIAMOND_CONVERSIONS_USED = intPreferencesKey("weekly_diamond_conversions_used")
        val DIAMOND_CONVERSION_WEEK_KEY = stringPreferencesKey("diamond_conversion_week_key")
        val CLOUD_SYNC_DIRTY = booleanPreferencesKey("cloud_sync_dirty")
        val CLOUD_LAST_SYNCED_MS = longPreferencesKey("cloud_last_synced_ms")
        val CLOUD_LAST_SYNCED_UID = stringPreferencesKey("cloud_last_synced_uid")
        val LOCAL_UPDATED_AT_MS = longPreferencesKey("local_updated_at_ms")
        val CACHED_USERNAME = stringPreferencesKey("cached_username")
        val DAILY_FREE_DUEL_REWARDS_DATE = stringPreferencesKey("daily_free_duel_rewards_date")
        val DAILY_FREE_DUEL_REWARDS_COUNT = intPreferencesKey("daily_free_duel_rewards_count")
        val DARK_THEME_ENABLED = booleanPreferencesKey("dark_theme_enabled")
        val MONTHLY_CYCLE_NUMBER = intPreferencesKey("monthly_cycle_number")
        val MONTHLY_CYCLE_START_EPOCH_DAY = longPreferencesKey("monthly_cycle_start_epoch_day")
        val MONTHLY_CLAIMED_DAYS = stringSetPreferencesKey("monthly_claimed_days")
        val MONTHLY_LAST_CLAIM_EPOCH_DAY = longPreferencesKey("monthly_last_claim_epoch_day")
        val MONTHLY_AD_RECOVERY_DATE = stringPreferencesKey("monthly_ad_recovery_date")
        val MONTHLY_AD_RECOVERY_TODAY_COUNT = intPreferencesKey("monthly_ad_recovery_today_count")
        val MONTHLY_AD_RECOVERY_CYCLE_COUNT = intPreferencesKey("monthly_ad_recovery_cycle_count")
        val OWNED_READING_THEMES = stringSetPreferencesKey("owned_reading_themes")
        val ACTIVE_READING_THEME = stringPreferencesKey("active_reading_theme")
        val OWNED_READING_FONTS = stringSetPreferencesKey("owned_reading_fonts")
        val ACTIVE_READING_FONT = stringPreferencesKey("active_reading_font")
        val HIGHLIGHTER_HINT_COLOR = stringPreferencesKey("highlighter_hint_color")
        val HIGHLIGHTER_HINT_HUE = floatPreferencesKey("highlighter_hint_hue")
        val HIGHLIGHTER_HINT_TINT = floatPreferencesKey("highlighter_hint_tint")
        val HIGHLIGHTER_HINT_TONE = floatPreferencesKey("highlighter_hint_tone")
        val HIGHLIGHTER_HINT_SHADE = floatPreferencesKey("highlighter_hint_shade")
        val HIGHLIGHTER_HINT_INTENSITY = floatPreferencesKey("highlighter_hint_intensity")
        val HIGHLIGHTER_HINT_CONTRAST = floatPreferencesKey("highlighter_hint_contrast")
        val HIGHLIGHTER_REVEALER_COLOR = stringPreferencesKey("highlighter_revealer_color")
        val HIGHLIGHTER_REVEALER_HUE = floatPreferencesKey("highlighter_revealer_hue")
        val HIGHLIGHTER_REVEALER_TINT = floatPreferencesKey("highlighter_revealer_tint")
        val HIGHLIGHTER_REVEALER_TONE = floatPreferencesKey("highlighter_revealer_tone")
        val HIGHLIGHTER_REVEALER_SHADE = floatPreferencesKey("highlighter_revealer_shade")
        val HIGHLIGHTER_REVEALER_INTENSITY = floatPreferencesKey("highlighter_revealer_intensity")
        val HIGHLIGHTER_REVEALER_CONTRAST = floatPreferencesKey("highlighter_revealer_contrast")
        val PROFILE_DISPLAY_NAME = stringPreferencesKey("profile_display_name")
        val PROFILE_AVATAR_ID = stringPreferencesKey("profile_avatar_id")
        val PROFILE_RANK_TIER = stringPreferencesKey("profile_rank_tier")
        val ONLINE_POINTS = intPreferencesKey("online_points")
        val ONLINE_WINS = intPreferencesKey("online_wins")
        val ONLINE_LOSSES = intPreferencesKey("online_losses")
        val ONLINE_DRAWS = intPreferencesKey("online_draws")
        val ONLINE_REWARD_DATE = stringPreferencesKey("online_reward_date")
        val ONLINE_REWARD_WINS_TODAY = intPreferencesKey("online_reward_wins_today")
        val ONLINE_REWARD_OPPONENTS_TODAY = stringSetPreferencesKey("online_reward_opponents_today")
        val GLOBAL_CHALLENGE_DATE = stringPreferencesKey("global_challenge_date")
        val GLOBAL_CHALLENGE_ATTEMPTS = intPreferencesKey("global_challenge_attempts")
        val GLOBAL_CHALLENGE_COMPLETED = booleanPreferencesKey("global_challenge_completed")
        val GLOBAL_CHALLENGE_BEST_SCORE = intPreferencesKey("global_challenge_best_score")
        val GLOBAL_LEADERBOARD_CACHE_DATE = stringPreferencesKey("global_leaderboard_cache_date")
        val GLOBAL_LEADERBOARD_CACHE_LIMIT = intPreferencesKey("global_leaderboard_cache_limit")
        val GLOBAL_LEADERBOARD_CACHE_FETCHED_AT_MS = longPreferencesKey("global_leaderboard_cache_fetched_at_ms")
        val GLOBAL_LEADERBOARD_CACHE_JSON = stringPreferencesKey("global_leaderboard_cache_json")
        val HAS_MAYBE_STALE_HOSTED_ROOM = booleanPreferencesKey("has_maybe_stale_hosted_room")
    }

    val preferences: Flow<ReadingPreferences> = context.readingPrefsDataStore.data.map { prefs ->
        val fontSize = (prefs[Keys.FONT_SIZE_SP] ?: 18f).coerceIn(12f, 40f)
        val customLevel = (prefs[Keys.CUSTOM_LEVEL] ?: 4).coerceIn(0, 10)
        val huntMood = HuntMood.fromStored(prefs[Keys.HUNT_MOOD])
        val huntTopicTiers = parseTopicTiers(prefs[Keys.HUNT_TOPIC_TIERS])
        val theme = prefs[Keys.SELECTED_THEME]?.let {
            runCatching { PassageTheme.valueOf(it) }.getOrNull()
        } ?: PassageTheme.MIXED
        val displayMode = prefs[Keys.DISPLAY_MODE]?.let {
            runCatching { TargetDisplayMode.valueOf(it) }.getOrNull()
        } ?: TargetDisplayMode.MIXED
        val journeyLevel = (prefs[Keys.JOURNEY_LEVEL] ?: 1).coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
        val storedCompleted = prefs[Keys.COMPLETED_CAMPAIGN_LEVELS]
            ?.mapNotNull { it.toIntOrNull() }
            ?.filter { it in 1..LevelSpec.MAX_CAMPAIGN_LEVEL }
            ?.toSet()
        val completedLevels = storedCompleted ?: if (journeyLevel > 1) (1 until journeyLevel).toSet() else emptySet()
        val campaignLevelStars = parseLevelStars(prefs[Keys.CAMPAIGN_LEVEL_STARS])
        val campaignLevelMasteryTiers = parseLevelMasteryTiers(prefs[Keys.CAMPAIGN_LEVEL_MASTERY_TIERS])
        val campaignLevelBestAccuracy = parseLevelIntMap(prefs[Keys.CAMPAIGN_LEVEL_BEST_ACCURACY], minValue = 0, maxValue = 100)
        val campaignLevelBestAssists = parseLevelIntMap(prefs[Keys.CAMPAIGN_LEVEL_BEST_ASSISTS], minValue = 0, maxValue = 10_000)
        val masteryDiamondLevels = prefs[Keys.MASTERY_DIAMOND_LEVELS]
            ?.mapNotNull { it.toIntOrNull() }
            ?.filter { it in 1..LevelSpec.MAX_CAMPAIGN_LEVEL }
            ?.toSet()
            ?: emptySet()
        val coins = if (prefs[Keys.COINS_INITIALIZED] == true || prefs[Keys.COINS] != null) {
            (prefs[Keys.COINS] ?: 0).coerceAtLeast(0)
        } else {
            HuntCoinEconomy.WELCOME_BONUS_COINS
        }
        val diamonds = (prefs[Keys.DIAMONDS] ?: 0).coerceAtLeast(0)
        val lastDailyCoinsClaimMs = (prefs[Keys.LAST_DAILY_COINS_CLAIM_MS] ?: 0L).coerceAtLeast(0L)
        val checkInStreakDay = (prefs[Keys.CHECKIN_STREAK_DAY] ?: 0).coerceIn(0, 7)
        val levelAttempts = parseLevelAttempts(prefs[Keys.CAMPAIGN_LEVEL_ATTEMPTS])
        val minBatchesForJourney = ((journeyLevel - 1) / LevelSpec.BATCH_SIZE) + 1
        val unlockedBatches = computeEffectiveBatches(
            baseBatches = (prefs[Keys.UNLOCKED_CAMPAIGN_BATCHES] ?: minBatchesForJourney),
            completedLevels = completedLevels,
            storedStars = campaignLevelStars
        )
        val streakDays = (prefs[Keys.STREAK_DAYS] ?: 0).coerceAtLeast(0)
        val lastDay = prefs[Keys.LAST_PLAYED_DAY] ?: -1L
        val totalSolved = (prefs[Keys.TOTAL_SOLVED] ?: 0).coerceAtLeast(0)
        val dailySolvedDate = prefs[Keys.DAILY_SOLVED_DATE] ?: ""
        val dailyStreak = (prefs[Keys.DAILY_STREAK] ?: 0).coerceAtLeast(0)
        val dailyBestAccuracy = (prefs[Keys.DAILY_BEST_ACCURACY] ?: 0).coerceIn(0, 100)
        val dailyBestSeconds = (prefs[Keys.DAILY_BEST_SECONDS] ?: 0).coerceAtLeast(0)
        val weeklyDiamondUsed = (prefs[Keys.WEEKLY_DIAMOND_CONVERSIONS_USED] ?: 0).coerceAtLeast(0)
        val diamondWeekKey = prefs[Keys.DIAMOND_CONVERSION_WEEK_KEY] ?: ""
        val darkThemeEnabled = prefs[Keys.DARK_THEME_ENABLED] ?: false
        val monthlyCycleNumber = (prefs[Keys.MONTHLY_CYCLE_NUMBER] ?: 1).coerceAtLeast(1)
        val monthlyCycleStartEpochDay = prefs[Keys.MONTHLY_CYCLE_START_EPOCH_DAY] ?: -1L
        val monthlyClaimedDays = prefs[Keys.MONTHLY_CLAIMED_DAYS]
            ?.mapNotNull { it.toIntOrNull() }
            ?.filter { it in 1..MonthlyCheckInSpec.CYCLE_LENGTH_DAYS }
            ?.toSet()
            ?: emptySet()
        val monthlyLastClaimEpochDay = prefs[Keys.MONTHLY_LAST_CLAIM_EPOCH_DAY] ?: -1L
        val monthlyAdRecoveryDate = prefs[Keys.MONTHLY_AD_RECOVERY_DATE].orEmpty().take(16)
        val monthlyAdRecoveryTodayCount = (prefs[Keys.MONTHLY_AD_RECOVERY_TODAY_COUNT] ?: 0)
            .coerceIn(0, MonthlyCheckInSpec.MAX_AD_RECOVERIES_PER_DAY)
        val monthlyAdRecoveryCycleCount = (prefs[Keys.MONTHLY_AD_RECOVERY_CYCLE_COUNT] ?: 0)
            .coerceIn(0, MonthlyCheckInSpec.MAX_AD_RECOVERIES_PER_CYCLE)
        val ownedThemes = (prefs[Keys.OWNED_READING_THEMES] ?: emptySet()) + ReadingPaperTheme.DEFAULT.id
        val activeThemeId = ReadingPaperTheme.fromId(prefs[Keys.ACTIVE_READING_THEME]).id
        val ownedFonts = (prefs[Keys.OWNED_READING_FONTS] ?: emptySet()) + ReadingFontOption.DEFAULT.id
        val activeFontId = ReadingFontOption.fromId(prefs[Keys.ACTIVE_READING_FONT]).id
        val hintColorId = prefs[Keys.HIGHLIGHTER_HINT_COLOR] ?: HighlighterColorPreset.DEFAULT_HINT.id
        val revealerColorId = prefs[Keys.HIGHLIGHTER_REVEALER_COLOR] ?: HighlighterColorPreset.DEFAULT_REVEALER.id
        val (fallbackHintHue, fallbackHintTint) = HighlighterPreferences.legacyPresetToHueTint(
            HighlighterColorPreset.fromId(hintColorId, HighlighterColorPreset.DEFAULT_HINT)
        )
        val (fallbackRevealHue, fallbackRevealTint) = HighlighterPreferences.legacyPresetToHueTint(
            HighlighterColorPreset.fromId(revealerColorId, HighlighterColorPreset.DEFAULT_REVEALER)
        )
        val highlighterPrefs = HighlighterPreferences(
            hintColorId = hintColorId,
            hintHue = prefs[Keys.HIGHLIGHTER_HINT_HUE] ?: fallbackHintHue,
            hintTint = prefs[Keys.HIGHLIGHTER_HINT_TINT] ?: fallbackHintTint,
            hintTone = prefs[Keys.HIGHLIGHTER_HINT_TONE] ?: 0.0f,
            hintShade = prefs[Keys.HIGHLIGHTER_HINT_SHADE] ?: 0.0f,
            hintIntensity = prefs[Keys.HIGHLIGHTER_HINT_INTENSITY] ?: HighlighterPreferences.DEFAULT_HINT_INTENSITY,
            hintContrast = prefs[Keys.HIGHLIGHTER_HINT_CONTRAST] ?: HighlighterPreferences.DEFAULT_HINT_CONTRAST,
            revealerColorId = revealerColorId,
            revealerHue = prefs[Keys.HIGHLIGHTER_REVEALER_HUE] ?: fallbackRevealHue,
            revealerTint = prefs[Keys.HIGHLIGHTER_REVEALER_TINT] ?: fallbackRevealTint,
            revealerTone = prefs[Keys.HIGHLIGHTER_REVEALER_TONE] ?: 0.0f,
            revealerShade = prefs[Keys.HIGHLIGHTER_REVEALER_SHADE] ?: 0.0f,
            revealerIntensity = prefs[Keys.HIGHLIGHTER_REVEALER_INTENSITY] ?: HighlighterPreferences.DEFAULT_REVEALER_INTENSITY,
            revealerContrast = prefs[Keys.HIGHLIGHTER_REVEALER_CONTRAST] ?: HighlighterPreferences.DEFAULT_REVEALER_CONTRAST
        ).sanitized()
        val profileDisplayName = AvatarCatalog.sanitizeDisplayName(prefs[Keys.PROFILE_DISPLAY_NAME])
        val profileAvatarId = AvatarCatalog.sanitizeId(prefs[Keys.PROFILE_AVATAR_ID])
        val profileRankTier = AvatarCatalog.sanitizeRankTier(prefs[Keys.PROFILE_RANK_TIER])
        val onlinePoints = (prefs[Keys.ONLINE_POINTS] ?: 0).coerceAtLeast(0)
        val onlineWins = (prefs[Keys.ONLINE_WINS] ?: 0).coerceAtLeast(0)
        val onlineLosses = (prefs[Keys.ONLINE_LOSSES] ?: 0).coerceAtLeast(0)
        val onlineDraws = (prefs[Keys.ONLINE_DRAWS] ?: 0).coerceAtLeast(0)
        val onlineRewardDate = prefs[Keys.ONLINE_REWARD_DATE].orEmpty().take(16)
        val onlineRewardWinsToday = (prefs[Keys.ONLINE_REWARD_WINS_TODAY] ?: 0)
            .coerceIn(0, AvatarCatalog.MAX_ONLINE_REWARD_WINS_PER_DAY)
        val onlineRewardOpponentsToday = parseOnlineOpponentsMap(prefs[Keys.ONLINE_REWARD_OPPONENTS_TODAY])
        val globalChallengeDate = prefs[Keys.GLOBAL_CHALLENGE_DATE].orEmpty().take(16)
        val globalChallengeAttempts = (prefs[Keys.GLOBAL_CHALLENGE_ATTEMPTS] ?: 0).coerceIn(0, 10)
        val globalChallengeCompleted = prefs[Keys.GLOBAL_CHALLENGE_COMPLETED] ?: false
        val globalChallengeBestScore = (prefs[Keys.GLOBAL_CHALLENGE_BEST_SCORE] ?: 0).coerceAtLeast(0)

        ReadingPreferences(
            fontSizeSp = fontSize,
            customLevel = customLevel,
            huntMood = huntMood,
            huntTopicTiers = huntTopicTiers,
            selectedTheme = theme,
            displayMode = displayMode,
            journeyLevel = journeyLevel,
            completedCampaignLevels = completedLevels,
            campaignLevelStars = campaignLevelStars,
            campaignLevelMasteryTiers = campaignLevelMasteryTiers,
            campaignLevelBestAccuracy = campaignLevelBestAccuracy,
            campaignLevelBestAssists = campaignLevelBestAssists,
            masteryDiamondLevels = masteryDiamondLevels,
            campaignLevelAttempts = levelAttempts,
            unlockedCampaignBatches = unlockedBatches,
            coins = coins,
            diamonds = diamonds,
            lastDailyCoinsClaimMs = lastDailyCoinsClaimMs,
            checkInStreakDay = checkInStreakDay,
            streakDays = streakDays,
            lastPlayedEpochDay = lastDay,
            totalSolved = totalSolved,
            dailySolvedDate = dailySolvedDate,
            dailyStreak = dailyStreak,
            dailyBestAccuracyPct = dailyBestAccuracy,
            dailyBestSeconds = dailyBestSeconds,
            weeklyDiamondConversionsUsed = weeklyDiamondUsed,
            diamondConversionWeekKey = diamondWeekKey,
            darkThemeEnabled = darkThemeEnabled,
            monthlyCycleNumber = monthlyCycleNumber,
            monthlyCycleStartEpochDay = monthlyCycleStartEpochDay,
            monthlyClaimedDays = monthlyClaimedDays,
            monthlyLastClaimEpochDay = monthlyLastClaimEpochDay,
            monthlyAdRecoveryDate = monthlyAdRecoveryDate,
            monthlyAdRecoveryTodayCount = monthlyAdRecoveryTodayCount,
            monthlyAdRecoveryCycleCount = monthlyAdRecoveryCycleCount,
            ownedReadingThemes = ownedThemes,
            activeReadingThemeId = activeThemeId,
            ownedReadingFonts = ownedFonts,
            activeReadingFontId = activeFontId,
            highlighterPreferences = highlighterPrefs,
            displayName = profileDisplayName,
            avatarId = profileAvatarId,
            rankTier = profileRankTier,
            onlinePoints = onlinePoints,
            wins = onlineWins,
            losses = onlineLosses,
            draws = onlineDraws,
            onlineRewardDate = onlineRewardDate,
            onlineRewardWinsToday = onlineRewardWinsToday,
            onlineRewardOpponentsToday = onlineRewardOpponentsToday,
            globalChallengeDate = globalChallengeDate,
            globalChallengeAttempts = globalChallengeAttempts,
            globalChallengeCompleted = globalChallengeCompleted,
            globalChallengeBestScore = globalChallengeBestScore
        )
    }

    /**
     * Emits a strictly positive monotonic version token whenever any cloud-synced
     * field changes locally (coins, diamonds, spends, shop, themes/fonts, campaign,
     * Daily Challenge, W/L/D, profile, check-in), or 0L when clean.
     */
    val cloudDirtyVersion: Flow<Long> = context.readingPrefsDataStore.data
        .map { prefs ->
            if (prefs[Keys.CLOUD_SYNC_DIRTY] == true) {
                (prefs[Keys.LOCAL_UPDATED_AT_MS] ?: 1L).coerceAtLeast(1L)
            } else {
                0L
            }
        }
        .distinctUntilChanged()

    suspend fun ensureWelcomeCoinsInitialized() {
        context.readingPrefsDataStore.edit { prefs ->
            if (prefs[Keys.COINS_INITIALIZED] != true) {
                if (prefs[Keys.COINS] == null) {
                    prefs[Keys.COINS] = HuntCoinEconomy.WELCOME_BONUS_COINS
                }
                prefs[Keys.COINS_INITIALIZED] = true
            }
        }
    }

    suspend fun setFontSize(sizeSp: Float) {
        context.readingPrefsDataStore.edit { it[Keys.FONT_SIZE_SP] = sizeSp.coerceIn(12f, 40f) }
    }

    suspend fun setCustomLevel(level: Int) {
        context.readingPrefsDataStore.edit { it[Keys.CUSTOM_LEVEL] = level.coerceIn(0, 10) }
    }

    suspend fun setHuntMood(mood: HuntMood) {
        context.readingPrefsDataStore.edit { it[Keys.HUNT_MOOD] = mood.name }
    }

    suspend fun updateHuntTopicTier(topicKey: String, newTier: Int) {
        val safeKey = topicKey.trim().replace('=', '_').take(64).ifEmpty { return }
        if (safeKey == "custom") return
        val clamped = HuntAdaptiveEngine.clampTier(newTier)
        context.readingPrefsDataStore.edit { prefs ->
            val map = parseTopicTiers(prefs[Keys.HUNT_TOPIC_TIERS]).toMutableMap()
            map.remove(safeKey)
            map[safeKey] = clamped
            while (map.size > HuntAdaptiveEngine.MAX_STORED_TOPICS) {
                val oldestKey = map.keys.firstOrNull() ?: break
                map.remove(oldestKey)
            }
            prefs[Keys.HUNT_TOPIC_TIERS] = map.entries.map { "${it.key}=${it.value}" }.toSet()
            markCloudDirty(prefs)
        }
    }

    suspend fun setTheme(theme: PassageTheme) {
        context.readingPrefsDataStore.edit { it[Keys.SELECTED_THEME] = theme.name }
    }

    suspend fun setDisplayMode(mode: TargetDisplayMode) {
        context.readingPrefsDataStore.edit { it[Keys.DISPLAY_MODE] = mode.name }
    }

    suspend fun setDarkThemeEnabled(enabled: Boolean) {
        context.readingPrefsDataStore.edit { it[Keys.DARK_THEME_ENABLED] = enabled }
    }

    suspend fun selectReadingTheme(theme: ReadingPaperTheme) {
        context.readingPrefsDataStore.edit { prefs ->
            if (prefs[Keys.ACTIVE_READING_THEME] != theme.id) {
                prefs[Keys.ACTIVE_READING_THEME] = theme.id
                markCloudDirty(prefs)
            }
        }
    }

    suspend fun selectReadingFont(font: ReadingFontOption) {
        context.readingPrefsDataStore.edit { prefs ->
            if (prefs[Keys.ACTIVE_READING_FONT] != font.id) {
                prefs[Keys.ACTIVE_READING_FONT] = font.id
                markCloudDirty(prefs)
            }
        }
    }

    /** Device-local only — intentionally does NOT mark cloud sync dirty. */
    suspend fun setHighlighterPreferences(next: HighlighterPreferences) {
        val safe = next.sanitized()
        context.readingPrefsDataStore.edit { prefs ->
            prefs[Keys.HIGHLIGHTER_HINT_COLOR] = safe.hintColorId
            prefs[Keys.HIGHLIGHTER_HINT_HUE] = safe.hintHue
            prefs[Keys.HIGHLIGHTER_HINT_TINT] = safe.hintTint
            prefs[Keys.HIGHLIGHTER_HINT_TONE] = safe.hintTone
            prefs[Keys.HIGHLIGHTER_HINT_SHADE] = safe.hintShade
            prefs[Keys.HIGHLIGHTER_HINT_INTENSITY] = safe.hintIntensity
            prefs[Keys.HIGHLIGHTER_HINT_CONTRAST] = safe.hintContrast
            prefs[Keys.HIGHLIGHTER_REVEALER_COLOR] = safe.revealerColorId
            prefs[Keys.HIGHLIGHTER_REVEALER_HUE] = safe.revealerHue
            prefs[Keys.HIGHLIGHTER_REVEALER_TINT] = safe.revealerTint
            prefs[Keys.HIGHLIGHTER_REVEALER_TONE] = safe.revealerTone
            prefs[Keys.HIGHLIGHTER_REVEALER_SHADE] = safe.revealerShade
            prefs[Keys.HIGHLIGHTER_REVEALER_INTENSITY] = safe.revealerIntensity
            prefs[Keys.HIGHLIGHTER_REVEALER_CONTRAST] = safe.revealerContrast
        }
    }

    suspend fun setProfileDisplayName(rawName: String) {
        val safeName = AvatarCatalog.sanitizeDisplayName(rawName)
        context.readingPrefsDataStore.edit { prefs ->
            if (prefs[Keys.PROFILE_DISPLAY_NAME].orEmpty() != safeName) {
                prefs[Keys.PROFILE_DISPLAY_NAME] = safeName
                markCloudDirty(prefs)
            }
        }
    }

    suspend fun setProfileAvatarId(rawAvatarId: String) {
        val safeAvatar = AvatarCatalog.sanitizeId(rawAvatarId)
        context.readingPrefsDataStore.edit { prefs ->
            if (prefs[Keys.PROFILE_AVATAR_ID] != safeAvatar) {
                prefs[Keys.PROFILE_AVATAR_ID] = safeAvatar
                markCloudDirty(prefs)
            }
        }
    }

    suspend fun setProfileRankTier(rawRankTier: String) {
        val safeRank = AvatarCatalog.sanitizeRankTier(rawRankTier)
        context.readingPrefsDataStore.edit { prefs ->
            if (prefs[Keys.PROFILE_RANK_TIER] != safeRank) {
                prefs[Keys.PROFILE_RANK_TIER] = safeRank
                markCloudDirty(prefs)
            }
        }
    }

    suspend fun recordHuntSolved(
        coinsEarned: Int = 0,
        topicKey: String? = null,
        newHiddenTier: Int? = null
    ): HuntOrDailySolveOutcome {
        val todayEpochDay = System.currentTimeMillis() / 86_400_000L
        val safeCoins = coinsEarned.coerceAtLeast(0)
        var outcome = HuntOrDailySolveOutcome()
        context.readingPrefsDataStore.edit { prefs ->
            val nextSolved = (prefs[Keys.TOTAL_SOLVED] ?: 0) + 1
            prefs[Keys.TOTAL_SOLVED] = nextSolved
            if (safeCoins > 0) {
                addCoins(prefs, safeCoins)
            }
            if (!topicKey.isNullOrBlank() && topicKey != "custom" && newHiddenTier != null) {
                val safeKey = topicKey.trim().replace('=', '_').take(64)
                val map = parseTopicTiers(prefs[Keys.HUNT_TOPIC_TIERS]).toMutableMap()
                map.remove(safeKey)
                map[safeKey] = HuntAdaptiveEngine.clampTier(newHiddenTier)
                while (map.size > HuntAdaptiveEngine.MAX_STORED_TOPICS) {
                    val oldestKey = map.keys.firstOrNull() ?: break
                    map.remove(oldestKey)
                }
                prefs[Keys.HUNT_TOPIC_TIERS] = map.entries.map { "${it.key}=${it.value}" }.toSet()
            }
            updateGeneralStreak(prefs, todayEpochDay)
            markCloudDirty(prefs)
            outcome = HuntOrDailySolveOutcome(diamondsAwarded = 0)
        }
        return outcome
    }

    suspend fun purchaseEarlyBatchUnlock(): EarlyBatchUnlockOutcome {
        // Step 2C: Batch unlocks are strictly earned at 400★ (non-buyable).
        val prefs = context.readingPrefsDataStore.data.first()
        val currentJourney = (prefs[Keys.JOURNEY_LEVEL] ?: 1).coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
        val existingCompleted = prefs[Keys.COMPLETED_CAMPAIGN_LEVELS]
            ?.mapNotNull { it.toIntOrNull() }
            ?.filter { it in 1..LevelSpec.MAX_CAMPAIGN_LEVEL }
            ?.toSet()
            ?: if (currentJourney > 1) (1 until currentJourney).toSet() else emptySet()
        val storedStars = parseLevelStars(prefs[Keys.CAMPAIGN_LEVEL_STARS])
        val batches = computeEffectiveBatches(
            baseBatches = prefs[Keys.UNLOCKED_CAMPAIGN_BATCHES] ?: (((currentJourney - 1) / LevelSpec.BATCH_SIZE) + 1),
            completedLevels = existingCompleted,
            storedStars = storedStars
        )
        return EarlyBatchUnlockOutcome(
            success = false,
            coinsRemaining = currentCoinsOf(prefs),
            unlockedBatchEndLevel = (batches * LevelSpec.BATCH_SIZE).coerceAtMost(LevelSpec.MAX_CAMPAIGN_LEVEL)
        )
    }

    /**
     * Atomic Coins -> Diamonds discounted bundle purchase (no weekly cap).
     * Supported bundles: 5💎 = 5,000c, 10💎 = 9,000c (10% off).
     */
    suspend fun buyDiamondBundle(bundle: DiamondBundle): DiamondBundlePurchaseOutcome {
        var outcome = DiamondBundlePurchaseOutcome(
            success = false,
            bundle = bundle,
            coinsRemaining = 0,
            totalDiamonds = 0
        )
        context.readingPrefsDataStore.edit { prefs ->
            val currentCoins = currentCoinsOf(prefs)
            val currentDiamonds = (prefs[Keys.DIAMONDS] ?: 0).coerceAtLeast(0)
            if (bundle.coinCost <= 0 || bundle.diamonds <= 0 || currentCoins.toLong() < bundle.coinCost.toLong()) {
                outcome = DiamondBundlePurchaseOutcome(
                    success = false,
                    bundle = bundle,
                    coinsRemaining = currentCoins,
                    totalDiamonds = currentDiamonds
                )
                return@edit
            }
            val remainingCoins = (currentCoins.toLong() - bundle.coinCost.toLong()).toInt()
            val updatedDiamonds = (currentDiamonds.toLong() + bundle.diamonds.toLong())
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt()
            prefs[Keys.COINS] = remainingCoins
            prefs[Keys.COINS_INITIALIZED] = true
            prefs[Keys.DIAMONDS] = updatedDiamonds
            markCloudDirty(prefs)
            outcome = DiamondBundlePurchaseOutcome(
                success = true,
                bundle = bundle,
                coinsRemaining = remainingCoins,
                totalDiamonds = updatedDiamonds
            )
        }
        return outcome
    }

    suspend fun spendCoins(amount: Int): SpendCoinsOutcome {
        val safeAmount = amount.coerceAtLeast(0)
        var outcome = SpendCoinsOutcome(
            success = false,
            coinsSpent = 0,
            coinsRemaining = 0
        )
        context.readingPrefsDataStore.edit { prefs ->
            val currentCoins = currentCoinsOf(prefs)
            if (safeAmount == 0) {
                outcome = SpendCoinsOutcome(
                    success = true,
                    coinsSpent = 0,
                    coinsRemaining = currentCoins
                )
                return@edit
            }
            if (currentCoins < safeAmount) {
                outcome = SpendCoinsOutcome(
                    success = false,
                    coinsSpent = 0,
                    coinsRemaining = currentCoins
                )
                return@edit
            }
            val remainingCoins = currentCoins - safeAmount
            prefs[Keys.COINS] = remainingCoins
            prefs[Keys.COINS_INITIALIZED] = true
            markCloudDirty(prefs)
            outcome = SpendCoinsOutcome(
                success = true,
                coinsSpent = safeAmount,
                coinsRemaining = remainingCoins
            )
        }
        return outcome
    }

    suspend fun creditCoins(amount: Int): Int {
        val safeAmount = amount.coerceAtLeast(0)
        var updatedCoins = 0
        context.readingPrefsDataStore.edit { prefs ->
            if (safeAmount > 0) {
                addCoins(prefs, safeAmount)
                markCloudDirty(prefs)
            }
            updatedCoins = currentCoinsOf(prefs)
        }
        return updatedCoins
    }

    suspend fun creditTestCurrency(coins: Int, diamonds: Int): Pair<Int, Int> {
        val safeCoins = coins.coerceAtLeast(0)
        val safeDiamonds = diamonds.coerceAtLeast(0)
        var updatedCoins = 0
        var updatedDiamonds = 0
        context.readingPrefsDataStore.edit { prefs ->
            if (safeCoins > 0) {
                addCoins(prefs, safeCoins)
            }
            if (safeDiamonds > 0) {
                addDiamonds(prefs, safeDiamonds)
            }
            if (safeCoins > 0 || safeDiamonds > 0) {
                markCloudDirty(prefs)
            }
            updatedCoins = currentCoinsOf(prefs)
            updatedDiamonds = (prefs[Keys.DIAMONDS] ?: 0).coerceAtLeast(0)
        }
        return updatedCoins to updatedDiamonds
    }

    suspend fun spendDiamonds(amount: Int): SpendDiamondsOutcome {
        val safeAmount = amount.coerceAtLeast(0)
        var outcome = SpendDiamondsOutcome(
            success = false,
            diamondsSpent = 0,
            diamondsRemaining = 0
        )
        context.readingPrefsDataStore.edit { prefs ->
            val currentDiamonds = (prefs[Keys.DIAMONDS] ?: 0).coerceAtLeast(0)
            if (safeAmount == 0) {
                outcome = SpendDiamondsOutcome(true, 0, currentDiamonds)
                return@edit
            }
            if (currentDiamonds < safeAmount) {
                outcome = SpendDiamondsOutcome(false, 0, currentDiamonds)
                return@edit
            }
            val remaining = currentDiamonds - safeAmount
            prefs[Keys.DIAMONDS] = remaining
            markCloudDirty(prefs)
            outcome = SpendDiamondsOutcome(true, safeAmount, remaining)
        }
        return outcome
    }

    suspend fun claimDailyFreeCoins(nowMs: Long = System.currentTimeMillis()): DailyCoinsClaimOutcome {
        var outcome = DailyCoinsClaimOutcome(
            success = false,
            coinsAwarded = 0,
            diamondsAwarded = 0,
            streakDay = 0,
            totalCoins = 0,
            totalDiamonds = 0,
            remainingCooldownMs = 0L
        )
        context.readingPrefsDataStore.edit { prefs ->
            val currentCoins = currentCoinsOf(prefs)
            val currentDiamonds = (prefs[Keys.DIAMONDS] ?: 0).coerceAtLeast(0)
            val lastClaimMs = (prefs[Keys.LAST_DAILY_COINS_CLAIM_MS] ?: 0L).coerceAtLeast(0L)
            val prevDay = (prefs[Keys.CHECKIN_STREAK_DAY] ?: 0).coerceIn(0, 7)
            val remainingMs = HuntCoinEconomy.remainingDailyClaimCooldownMs(lastClaimMs, nowMs)
            if (remainingMs > 0L) {
                outcome = DailyCoinsClaimOutcome(
                    success = false,
                    coinsAwarded = 0,
                    diamondsAwarded = 0,
                    streakDay = prevDay,
                    totalCoins = currentCoins,
                    totalDiamonds = currentDiamonds,
                    remainingCooldownMs = remainingMs
                )
                return@edit
            }
            val nextDay = HuntCoinEconomy.nextCheckInDay(prevDay, lastClaimMs, nowMs)
            val coinsReward = HuntCoinEconomy.checkInCoinsForDay(nextDay)
            val diamondsReward = HuntCoinEconomy.checkInDiamondsForDay(nextDay)
            val updatedCoins = (currentCoins.toLong() + coinsReward.toLong())
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt()
            val updatedDiamonds = (currentDiamonds.toLong() + diamondsReward.toLong())
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt()

            prefs[Keys.COINS] = updatedCoins
            prefs[Keys.COINS_INITIALIZED] = true
            prefs[Keys.DIAMONDS] = updatedDiamonds
            prefs[Keys.LAST_DAILY_COINS_CLAIM_MS] = nowMs
            prefs[Keys.CHECKIN_STREAK_DAY] = nextDay
            markCloudDirty(prefs)
            outcome = DailyCoinsClaimOutcome(
                success = true,
                coinsAwarded = coinsReward,
                diamondsAwarded = diamondsReward,
                streakDay = nextDay,
                totalCoins = updatedCoins,
                totalDiamonds = updatedDiamonds,
                remainingCooldownMs = HuntCoinEconomy.DAILY_CLAIM_COOLDOWN_MS
            )
        }
        return outcome
    }

    /**
     * Initializes the 30-day rolling calendar cycle start epoch day on first launch/upgrade
     * without disturbing any existing Coins, Diamonds, Levels, or Streaks.
     */
    suspend fun ensureMonthlyCycleInitialized(nowMs: Long = System.currentTimeMillis()) {
        val today = MonthlyCheckInSpec.epochDayFromMs(nowMs)
        context.readingPrefsDataStore.edit { prefs ->
            if ((prefs[Keys.MONTHLY_CYCLE_START_EPOCH_DAY] ?: -1L) < 0L) {
                prefs[Keys.MONTHLY_CYCLE_NUMBER] = (prefs[Keys.MONTHLY_CYCLE_NUMBER] ?: 1).coerceAtLeast(1)
                prefs[Keys.MONTHLY_CYCLE_START_EPOCH_DAY] = today
            }
        }
    }

    /**
     * Claims today's slot on the 30-day rolling reward calendar (1 real calendar day per claim).
     * Automatically advances to the next Cycle Day 1 once 30 days have elapsed.
     */
    suspend fun claimMonthlyCalendarDay(nowMs: Long = System.currentTimeMillis()): MonthlyDayClaimOutcome {
        val today = MonthlyCheckInSpec.epochDayFromMs(nowMs)
        var outcome = MonthlyDayClaimOutcome(
            success = false,
            day = 1,
            cycleNumber = 1,
            coinsAwarded = 0,
            diamondsAwarded = 0,
            totalCoins = 0,
            totalDiamonds = 0
        )
        context.readingPrefsDataStore.edit { prefs ->
            val currentCoins = currentCoinsOf(prefs)
            val currentDiamonds = (prefs[Keys.DIAMONDS] ?: 0).coerceAtLeast(0)
            val storedCycleNumber = prefs[Keys.MONTHLY_CYCLE_NUMBER] ?: 1
            val storedClaimed = parseMonthlyClaimedDays(prefs[Keys.MONTHLY_CLAIMED_DAYS])
            val resolved = MonthlyCheckInSpec.resolveState(
                storedCycleNumber = storedCycleNumber,
                storedCycleStartEpochDay = prefs[Keys.MONTHLY_CYCLE_START_EPOCH_DAY] ?: today,
                storedClaimedDays = storedClaimed,
                lastClaimEpochDay = prefs[Keys.MONTHLY_LAST_CLAIM_EPOCH_DAY] ?: -1L,
                todayEpochDay = today
            )
            if (resolved.cycleNumber > storedCycleNumber) {
                prefs[Keys.MONTHLY_AD_RECOVERY_CYCLE_COUNT] = 0
            }
            prefs[Keys.MONTHLY_CYCLE_NUMBER] = resolved.cycleNumber
            prefs[Keys.MONTHLY_CYCLE_START_EPOCH_DAY] = resolved.cycleStartEpochDay

            if (!resolved.canClaimToday) {
                prefs[Keys.MONTHLY_CLAIMED_DAYS] = resolved.claimedDays.map { it.toString() }.toSet()
                outcome = MonthlyDayClaimOutcome(
                    success = false,
                    day = resolved.currentDay,
                    cycleNumber = resolved.cycleNumber,
                    coinsAwarded = 0,
                    diamondsAwarded = 0,
                    totalCoins = currentCoins,
                    totalDiamonds = currentDiamonds,
                    alreadyClaimed = true
                )
                return@edit
            }

            val reward = MonthlyCheckInSpec.rewardForDay(resolved.currentDay)
            val updatedCoins = (currentCoins.toLong() + reward.coins.toLong())
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt()
            val updatedDiamonds = (currentDiamonds.toLong() + reward.diamonds.toLong())
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt()
            val updatedClaimed = resolved.claimedDays + resolved.currentDay

            prefs[Keys.COINS] = updatedCoins
            prefs[Keys.COINS_INITIALIZED] = true
            prefs[Keys.DIAMONDS] = updatedDiamonds
            prefs[Keys.MONTHLY_CLAIMED_DAYS] = updatedClaimed.map { it.toString() }.toSet()
            prefs[Keys.MONTHLY_LAST_CLAIM_EPOCH_DAY] = resolved.effectiveEpochDay
            markCloudDirty(prefs, nowMs)

            outcome = MonthlyDayClaimOutcome(
                success = true,
                day = resolved.currentDay,
                cycleNumber = resolved.cycleNumber,
                coinsAwarded = reward.coins,
                diamondsAwarded = reward.diamonds,
                totalCoins = updatedCoins,
                totalDiamonds = updatedDiamonds
            )
        }
        return outcome
    }

    /**
     * Missed-day recovery gated behind verified rewarded ads with caps:
     * - Max 3 recoveries per local calendar day
     * - Max 15 ad recoveries per 30-day cycle
     */
    suspend fun claimMissedCalendarDay(
        day: Int,
        adVerified: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
        localDateKey: String = com.example.domain.engine.GlobalChallengeSpec.localDateKey(nowMs)
    ): MonthlyDayClaimOutcome {
        val today = MonthlyCheckInSpec.epochDayFromMs(nowMs)
        var outcome = MonthlyDayClaimOutcome(
            success = false,
            day = day,
            cycleNumber = 1,
            coinsAwarded = 0,
            diamondsAwarded = 0,
            totalCoins = 0,
            totalDiamonds = 0,
            isRecovery = true,
            adRequired = !adVerified
        )
        context.readingPrefsDataStore.edit { prefs ->
            val currentCoins = currentCoinsOf(prefs)
            val currentDiamonds = (prefs[Keys.DIAMONDS] ?: 0).coerceAtLeast(0)
            val storedCycleNumber = prefs[Keys.MONTHLY_CYCLE_NUMBER] ?: 1
            val storedClaimed = parseMonthlyClaimedDays(prefs[Keys.MONTHLY_CLAIMED_DAYS])
            val resolved = MonthlyCheckInSpec.resolveState(
                storedCycleNumber = storedCycleNumber,
                storedCycleStartEpochDay = prefs[Keys.MONTHLY_CYCLE_START_EPOCH_DAY] ?: today,
                storedClaimedDays = storedClaimed,
                lastClaimEpochDay = prefs[Keys.MONTHLY_LAST_CLAIM_EPOCH_DAY] ?: -1L,
                todayEpochDay = today
            )
            val cycleRolledOver = resolved.cycleNumber > storedCycleNumber
            if (cycleRolledOver) {
                prefs[Keys.MONTHLY_AD_RECOVERY_CYCLE_COUNT] = 0
                prefs[Keys.MONTHLY_CYCLE_NUMBER] = resolved.cycleNumber
                prefs[Keys.MONTHLY_CYCLE_START_EPOCH_DAY] = resolved.cycleStartEpochDay
            }
            val eligibility = MonthlyCheckInSpec.evaluateAdRecoveryEligibility(
                storedDateKey = prefs[Keys.MONTHLY_AD_RECOVERY_DATE].orEmpty(),
                currentLocalDateKey = localDateKey,
                storedTodayCount = prefs[Keys.MONTHLY_AD_RECOVERY_TODAY_COUNT] ?: 0,
                storedCycleCount = prefs[Keys.MONTHLY_AD_RECOVERY_CYCLE_COUNT] ?: 0,
                cycleRolledOver = cycleRolledOver
            )
            if (!eligibility.canRecover) {
                outcome = MonthlyDayClaimOutcome(
                    success = false,
                    day = day,
                    cycleNumber = resolved.cycleNumber,
                    coinsAwarded = 0,
                    diamondsAwarded = 0,
                    totalCoins = currentCoins,
                    totalDiamonds = currentDiamonds,
                    isRecovery = true,
                    limitReachedReason = eligibility.blockReason
                )
                return@edit
            }
            if (!adVerified) {
                outcome = MonthlyDayClaimOutcome(
                    success = false,
                    day = day,
                    cycleNumber = resolved.cycleNumber,
                    coinsAwarded = 0,
                    diamondsAwarded = 0,
                    totalCoins = currentCoins,
                    totalDiamonds = currentDiamonds,
                    isRecovery = true,
                    adRequired = true
                )
                return@edit
            }
            if (day !in resolved.missedDays) {
                outcome = MonthlyDayClaimOutcome(
                    success = false,
                    day = day,
                    cycleNumber = resolved.cycleNumber,
                    coinsAwarded = 0,
                    diamondsAwarded = 0,
                    totalCoins = currentCoins,
                    totalDiamonds = currentDiamonds,
                    isRecovery = true,
                    alreadyClaimed = day in resolved.claimedDays
                )
                return@edit
            }

            val reward = MonthlyCheckInSpec.rewardForDay(day)
            val updatedCoins = (currentCoins.toLong() + reward.coins.toLong())
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt()
            val updatedDiamonds = (currentDiamonds.toLong() + reward.diamonds.toLong())
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt()
            val updatedClaimed = resolved.claimedDays + day

            prefs[Keys.COINS] = updatedCoins
            prefs[Keys.COINS_INITIALIZED] = true
            prefs[Keys.DIAMONDS] = updatedDiamonds
            prefs[Keys.MONTHLY_CYCLE_NUMBER] = resolved.cycleNumber
            prefs[Keys.MONTHLY_CYCLE_START_EPOCH_DAY] = resolved.cycleStartEpochDay
            prefs[Keys.MONTHLY_CLAIMED_DAYS] = updatedClaimed.map { it.toString() }.toSet()
            prefs[Keys.MONTHLY_LAST_CLAIM_EPOCH_DAY] = resolved.effectiveEpochDay
            prefs[Keys.MONTHLY_AD_RECOVERY_DATE] = localDateKey
            prefs[Keys.MONTHLY_AD_RECOVERY_TODAY_COUNT] = eligibility.todayUsed + 1
            prefs[Keys.MONTHLY_AD_RECOVERY_CYCLE_COUNT] = eligibility.cycleUsed + 1
            markCloudDirty(prefs, nowMs)

            outcome = MonthlyDayClaimOutcome(
                success = true,
                day = day,
                cycleNumber = resolved.cycleNumber,
                coinsAwarded = reward.coins,
                diamondsAwarded = reward.diamonds,
                totalCoins = updatedCoins,
                totalDiamonds = updatedDiamonds,
                isRecovery = true
            )
        }
        return outcome
    }

    suspend fun recordCampaignSolved(
        playedLevel: Int,
        coinsEarned: Int = 0,
        starsEarned: Int = LevelStarRating.MAX_STARS,
        masteryDiamondsCandidate: Int = 0,
        masteryTierEarned: LevelMasteryTier = LevelMasteryTier.NONE,
        accuracyPct: Int = 0,
        assistsUsed: Int = 0,
        useOptionAMasteryPayout: Boolean = false,
        fullWordCount: Int = LevelSpec.offlineCampaignWordCount(playedLevel)
    ): CampaignSolveOutcome {
        val todayEpochDay = System.currentTimeMillis() / 86_400_000L
        val safeLevel = playedLevel.coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
        val safeStars = starsEarned.coerceIn(LevelStarRating.MIN_STARS, LevelStarRating.MAX_STARS)
        val safeAcc = accuracyPct.coerceIn(0, 100)
        val safeAssists = assistsUsed.coerceAtLeast(0)
        var outcome = CampaignSolveOutcome(safeLevel, false, 0, 0)
        context.readingPrefsDataStore.edit { prefs ->
            prefs[Keys.TOTAL_SOLVED] = (prefs[Keys.TOTAL_SOLVED] ?: 0) + 1
            val currentJourney = (prefs[Keys.JOURNEY_LEVEL] ?: 1).coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
            val existingCompleted = prefs[Keys.COMPLETED_CAMPAIGN_LEVELS]
                ?.mapNotNull { it.toIntOrNull() }
                ?.filter { it in 1..LevelSpec.MAX_CAMPAIGN_LEVEL }
                ?.toMutableSet()
                ?: if (currentJourney > 1) (1 until currentJourney).toMutableSet() else mutableSetOf()
            val existingStars = parseLevelStars(prefs[Keys.CAMPAIGN_LEVEL_STARS]).toMutableMap()
            val existingMasteryTiers = parseLevelMasteryTiers(prefs[Keys.CAMPAIGN_LEVEL_MASTERY_TIERS]).toMutableMap()
            val existingBestAcc = parseLevelIntMap(prefs[Keys.CAMPAIGN_LEVEL_BEST_ACCURACY], 0, 100).toMutableMap()
            val existingBestAssists = parseLevelIntMap(prefs[Keys.CAMPAIGN_LEVEL_BEST_ASSISTS], 0, 10_000).toMutableMap()
            val masteryClaimedLevels = prefs[Keys.MASTERY_DIAMOND_LEVELS]
                ?.mapNotNull { it.toIntOrNull() }
                ?.filter { it in 1..LevelSpec.MAX_CAMPAIGN_LEVEL }
                ?.toMutableSet()
                ?: mutableSetOf()
            val rewardedFullBatches = prefs[Keys.REWARDED_FULL_BATCHES]
                ?.mapNotNull { it.toIntOrNull() }
                ?.toMutableSet()
                ?: mutableSetOf()

            val prevBatches = computeEffectiveBatches(
                baseBatches = prefs[Keys.UNLOCKED_CAMPAIGN_BATCHES] ?: (((currentJourney - 1) / LevelSpec.BATCH_SIZE) + 1),
                completedLevels = existingCompleted,
                storedStars = existingStars
            )

            val savedStars = LevelStarRating.effectiveStarsForLevel(
                levelNumber = safeLevel,
                storedStars = existingStars,
                completedLevels = existingCompleted
            )
            val savedTier = LevelStarRating.effectiveMasteryTierForLevel(
                levelNumber = safeLevel,
                storedTiers = existingMasteryTiers,
                storedStars = existingStars,
                completedLevels = existingCompleted,
                legacyMasteryDiamondLevels = masteryClaimedLevels
            )
            val savedBest = LevelPersonalBest(
                stars = savedStars,
                masteryTier = savedTier,
                accuracyPct = existingBestAcc[safeLevel] ?: 0,
                assistsUsed = existingBestAssists[safeLevel] ?: Int.MAX_VALUE
            )
            val candidate = LevelPersonalBest(
                stars = safeStars,
                masteryTier = masteryTierEarned,
                accuracyPct = safeAcc,
                assistsUsed = safeAssists
            )

            val wasAlreadyCompleted = safeLevel in existingCompleted
            val isNewPb = LevelStarRating.isNewPersonalBest(candidate, savedBest)
            val isBestKept = wasAlreadyCompleted && !isNewPb

            val playedBatch = LevelStarRating.batchNumberForLevel(safeLevel)
            val masteryPayout = LevelStarRating.evaluateMasteryPayout(
                newTier = masteryTierEarned,
                savedBestTier = savedTier,
                batchNumber = playedBatch,
                fullWordCount = fullWordCount
            )
            val coinsToCredit = if (useOptionAMasteryPayout) {
                masteryPayout.coinsAwarded
            } else {
                coinsEarned.coerceAtLeast(0)
            }
            if (coinsToCredit > 0) {
                addCoins(prefs, coinsToCredit)
            }

            val masteryDiamonds = if (useOptionAMasteryPayout) {
                masteryPayout.diamondsAwarded
            } else {
                LevelStarRating.claimableMasteryDiamonds(
                    levelNumber = safeLevel,
                    earnedMasteryDiamonds = masteryDiamondsCandidate,
                    alreadyRewardedLevels = masteryClaimedLevels
                )
            }

            existingCompleted.add(safeLevel)
            val bestStars = maxOf(savedStars, safeStars)
            existingStars[safeLevel] = bestStars

            val newHighestTier = masteryPayout.newHighestTier
            if (newHighestTier != LevelMasteryTier.NONE) {
                existingMasteryTiers[safeLevel] = newHighestTier
            }

            val finalBestAcc: Int
            val finalBestAssists: Int
            if (isNewPb) {
                existingBestAcc[safeLevel] = safeAcc
                existingBestAssists[safeLevel] = safeAssists
                finalBestAcc = safeAcc
                finalBestAssists = safeAssists
            } else {
                finalBestAcc = savedBest.accuracyPct
                finalBestAssists = if (savedBest.assistsUsed == Int.MAX_VALUE) 0 else savedBest.assistsUsed
            }

            var diamondsAwarded = 0
            if (masteryDiamonds > 0) {
                masteryClaimedLevels.add(safeLevel)
                diamondsAwarded += masteryDiamonds
                addDiamonds(prefs, masteryDiamonds)
            } else if (newHighestTier.ordinal >= LevelMasteryTier.SHARP.ordinal) {
                // Keep legacy diamond anti-farm set synced for older cloud readers
                masteryClaimedLevels.add(safeLevel)
            }

            val batchStart = (playedBatch - 1) * LevelSpec.BATCH_SIZE + 1
            val batchEnd = (playedBatch * LevelSpec.BATCH_SIZE).coerceAtMost(LevelSpec.MAX_CAMPAIGN_LEVEL)
            if (playedBatch !in rewardedFullBatches && (batchStart..batchEnd).all { it in existingCompleted }) {
                rewardedFullBatches.add(playedBatch)
                diamondsAwarded += HuntCoinEconomy.FULL_BATCH_CLEAR_DIAMONDS
                addDiamonds(prefs, HuntCoinEconomy.FULL_BATCH_CLEAR_DIAMONDS)
            }

            val nextBatches = computeEffectiveBatches(
                baseBatches = prevBatches,
                completedLevels = existingCompleted,
                storedStars = existingStars
            )
            val visibleEnd = (nextBatches * LevelSpec.BATCH_SIZE).coerceAtMost(LevelSpec.MAX_CAMPAIGN_LEVEL)
            val nextRecommended = (1..visibleEnd).firstOrNull { it !in existingCompleted } ?: visibleEnd

            prefs[Keys.COMPLETED_CAMPAIGN_LEVELS] = existingCompleted.map { it.toString() }.toSet()
            prefs[Keys.CAMPAIGN_LEVEL_STARS] = existingStars.entries.map { "${it.key}:${it.value}" }.toSet()
            prefs[Keys.CAMPAIGN_LEVEL_MASTERY_TIERS] = existingMasteryTiers.entries
                .filter { it.value != LevelMasteryTier.NONE }
                .map { "${it.key}:${it.value.level}" }
                .toSet()
            prefs[Keys.CAMPAIGN_LEVEL_BEST_ACCURACY] = existingBestAcc.entries
                .map { "${it.key}:${it.value}" }
                .toSet()
            prefs[Keys.CAMPAIGN_LEVEL_BEST_ASSISTS] = existingBestAssists.entries
                .map { "${it.key}:${it.value}" }
                .toSet()
            prefs[Keys.MASTERY_DIAMOND_LEVELS] = masteryClaimedLevels.map { it.toString() }.toSet()
            prefs[Keys.REWARDED_FULL_BATCHES] = rewardedFullBatches.map { it.toString() }.toSet()
            prefs[Keys.UNLOCKED_CAMPAIGN_BATCHES] = nextBatches
            prefs[Keys.JOURNEY_LEVEL] = nextRecommended
            updateGeneralStreak(prefs, todayEpochDay)
            markCloudDirty(prefs)

            val activeStart = (visibleEnd - LevelSpec.BATCH_SIZE + 1).coerceAtLeast(1)
            val activeBatchNum = (((visibleEnd - 1) / LevelSpec.BATCH_SIZE) + 1)
                .coerceIn(1, LevelSpec.MAX_CAMPAIGN_BATCHES)
            val clearedInActive = existingCompleted.count { it in activeStart..visibleEnd }
            val starsInActive = LevelStarRating.starsInBatch(
                batchNumber = activeBatchNum,
                storedStars = existingStars,
                completedLevels = existingCompleted
            )
            outcome = CampaignSolveOutcome(
                nextRecommendedLevel = nextRecommended,
                unlockedNewBatch = nextBatches > prevBatches,
                clearedInActiveBatch = clearedInActive,
                diamondsAwarded = diamondsAwarded,
                coinsAwarded = coinsToCredit,
                starsEarned = safeStars,
                bestStars = bestStars,
                starsInActiveBatch = starsInActive,
                masteryDiamondsAwarded = masteryDiamonds,
                masteryTierEarned = masteryTierEarned,
                highestMasteryTier = newHighestTier,
                isNewSubTier = masteryPayout.isNewSubTier,
                isBestKept = isBestKept,
                bestAccuracyPct = finalBestAcc,
                bestAssistsUsed = finalBestAssists
            )
        }
        return outcome
    }

    /**
     * Atomically returns the current P&C attempt index (0, 1, 2, ...) for [level]
     * and increments it for future plays/replays so words never repeat on replay or restart.
     */
    suspend fun consumeCampaignLevelAttempt(level: Int): Int {
        val safeLevel = level.coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
        var currentAttempt = 0
        context.readingPrefsDataStore.edit { prefs ->
            val attempts = parseLevelAttempts(prefs[Keys.CAMPAIGN_LEVEL_ATTEMPTS]).toMutableMap()
            currentAttempt = attempts[safeLevel] ?: 0
            attempts[safeLevel] = currentAttempt + 1
            prefs[Keys.CAMPAIGN_LEVEL_ATTEMPTS] = attempts.entries.map { "${it.key}:${it.value}" }.toSet()
        }
        return currentAttempt
    }

    suspend fun consumeHuntAttempt(attemptKey: String): Int {
        val safeKey = attemptKey.trim().replace('=', '_').take(96).ifEmpty { "default" }
        var currentAttempt = 0
        context.readingPrefsDataStore.edit { prefs ->
            val raw = prefs[Keys.HUNT_ATTEMPT_COUNTS].orEmpty()
            val map = linkedMapOf<String, Int>()
            raw.forEach { entry ->
                val eq = entry.lastIndexOf('=')
                if (eq > 0 && eq < entry.lastIndex) {
                    val key = entry.substring(0, eq)
                    val count = entry.substring(eq + 1).toIntOrNull()
                    if (key.isNotEmpty() && count != null && count >= 0) {
                        map[key] = count
                    }
                }
            }
            currentAttempt = map[safeKey] ?: 0
            map.remove(safeKey)
            map[safeKey] = currentAttempt + 1
            // Keep stored map bounded to latest 250 keys
            while (map.size > 250) {
                val oldestKey = map.keys.firstOrNull() ?: break
                map.remove(oldestKey)
            }
            prefs[Keys.HUNT_ATTEMPT_COUNTS] = map.entries.map { "${it.key}=${it.value}" }.toSet()
        }
        return currentAttempt
    }

    suspend fun getRecentTopicArticleIds(topicId: String): Set<String> {
        val safeTopic = topicId.trim().replace('=', '_').take(64)
        if (safeTopic.isEmpty()) return emptySet()
        val raw = context.readingPrefsDataStore.data.first()[Keys.TOPIC_RECENT_ARTICLES].orEmpty()
        val entry = raw.firstOrNull { it.startsWith("$safeTopic=") } ?: return emptySet()
        val value = entry.substringAfter('=', "")
        if (value.isBlank()) return emptySet()
        return value.split('|').filter { it.isNotBlank() }.toSet()
    }

    suspend fun recordRecentTopicArticle(topicId: String, docId: String, maxPerTopic: Int = 160) {
        val safeTopic = topicId.trim().replace('=', '_').take(64)
        val safeDoc = docId.trim().replace('|', '_').replace('=', '_').take(128)
        if (safeTopic.isEmpty() || safeDoc.isEmpty()) return

        context.readingPrefsDataStore.edit { prefs ->
            val raw = prefs[Keys.TOPIC_RECENT_ARTICLES].orEmpty()
            val map = linkedMapOf<String, List<String>>()
            raw.forEach { entry ->
                val eq = entry.indexOf('=')
                if (eq > 0 && eq < entry.lastIndex) {
                    val key = entry.substring(0, eq)
                    val ids = entry.substring(eq + 1).split('|').filter { it.isNotBlank() }
                    if (key.isNotEmpty() && ids.isNotEmpty()) {
                        map[key] = ids
                    }
                }
            }
            val updated = (map.remove(safeTopic).orEmpty().filter { it != safeDoc } + safeDoc)
                .takeLast(maxPerTopic.coerceIn(10, 200))
            map[safeTopic] = updated
            while (map.size > 60) {
                val oldestKey = map.keys.firstOrNull() ?: break
                map.remove(oldestKey)
            }
            prefs[Keys.TOPIC_RECENT_ARTICLES] = map.entries.map { "${it.key}=${it.value.joinToString("|")}" }.toSet()
        }
    }

    private fun parseLevelAttempts(raw: Set<String>?): Map<Int, Int> {
        val map = mutableMapOf<Int, Int>()
        raw?.forEach { entry ->
            val parts = entry.split(':')
            if (parts.size == 2) {
                val lvl = parts[0].toIntOrNull()
                val count = parts[1].toIntOrNull()
                if (lvl != null && lvl in 1..LevelSpec.MAX_CAMPAIGN_LEVEL && count != null && count >= 0) {
                    map[lvl] = count
                }
            }
        }
        return map
    }

    private fun parseLevelStars(raw: Set<String>?): Map<Int, Int> {
        val map = mutableMapOf<Int, Int>()
        raw?.forEach { entry ->
            val parts = entry.split(':')
            if (parts.size == 2) {
                val lvl = parts[0].toIntOrNull()
                val stars = parts[1].toIntOrNull()
                if (lvl != null && lvl in 1..LevelSpec.MAX_CAMPAIGN_LEVEL && stars != null) {
                    map[lvl] = stars.coerceIn(LevelStarRating.MIN_STARS, LevelStarRating.MAX_STARS)
                }
            }
        }
        return map
    }

    private fun parseLevelMasteryTiers(raw: Set<String>?): Map<Int, LevelMasteryTier> {
        val map = mutableMapOf<Int, LevelMasteryTier>()
        raw?.forEach { entry ->
            val parts = entry.split(':')
            if (parts.size == 2) {
                val lvl = parts[0].toIntOrNull()
                val tierNum = parts[1].toIntOrNull()
                if (lvl != null && lvl in 1..LevelSpec.MAX_CAMPAIGN_LEVEL && tierNum != null) {
                    val tier = LevelMasteryTier.fromStored(tierNum)
                    if (tier != LevelMasteryTier.NONE) {
                        map[lvl] = tier
                    }
                }
            }
        }
        return map
    }

    private fun parseLevelIntMap(raw: Set<String>?, minValue: Int, maxValue: Int): Map<Int, Int> {
        val map = mutableMapOf<Int, Int>()
        raw?.forEach { entry ->
            val parts = entry.split(':')
            if (parts.size == 2) {
                val lvl = parts[0].toIntOrNull()
                val value = parts[1].toIntOrNull()
                if (lvl != null && lvl in 1..LevelSpec.MAX_CAMPAIGN_LEVEL && value != null) {
                    map[lvl] = value.coerceIn(minValue, maxValue)
                }
            }
        }
        return map
    }

    private fun parseTopicTiers(raw: Set<String>?): LinkedHashMap<String, Int> {
        val map = linkedMapOf<String, Int>()
        raw?.forEach { entry ->
            val eq = entry.lastIndexOf('=')
            if (eq > 0 && eq < entry.lastIndex) {
                val key = entry.substring(0, eq)
                val tier = entry.substring(eq + 1).toIntOrNull()
                if (key.isNotEmpty() && tier != null) {
                    map[key] = HuntAdaptiveEngine.clampTier(tier)
                }
            }
        }
        return map
    }

    private fun parseMonthlyClaimedDays(raw: Set<String>?): Set<Int> {
        return raw
            ?.mapNotNull { it.toIntOrNull() }
            ?.filter { it in 1..MonthlyCheckInSpec.CYCLE_LENGTH_DAYS }
            ?.toSet()
            ?: emptySet()
    }

    private fun parseOnlineOpponentsMap(raw: Set<String>?): Map<String, Int> {
        val map = linkedMapOf<String, Int>()
        raw?.forEach { entry ->
            val eq = entry.lastIndexOf('=')
            if (eq > 0 && eq < entry.lastIndex) {
                val oppUid = entry.substring(0, eq).trim().take(128)
                val count = entry.substring(eq + 1).toIntOrNull()
                if (oppUid.isNotEmpty() && count != null && count > 0) {
                    map[oppUid] = count.coerceAtMost(100)
                }
            }
        }
        return CloudSyncMerger.sanitizeOpponentsMap(map)
    }

    private fun currentCoinsOf(prefs: Preferences): Int {
        return if (prefs[Keys.COINS_INITIALIZED] == true || prefs[Keys.COINS] != null) {
            (prefs[Keys.COINS] ?: 0).coerceAtLeast(0)
        } else {
            HuntCoinEconomy.WELCOME_BONUS_COINS
        }
    }

    private fun addCoins(prefs: androidx.datastore.preferences.core.MutablePreferences, amount: Int) {
        if (amount <= 0) return
        val updated = (currentCoinsOf(prefs).toLong() + amount.toLong())
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
        prefs[Keys.COINS] = updated
        prefs[Keys.COINS_INITIALIZED] = true
    }

    private fun addDiamonds(prefs: androidx.datastore.preferences.core.MutablePreferences, amount: Int) {
        if (amount <= 0) return
        val updated = ((prefs[Keys.DIAMONDS] ?: 0).coerceAtLeast(0).toLong() + amount.toLong())
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
        prefs[Keys.DIAMONDS] = updated
    }

    private fun computeEffectiveBatches(
        baseBatches: Int,
        completedLevels: Set<Int>,
        storedStars: Map<Int, Int>
    ): Int {
        var batches = baseBatches.coerceIn(1, LevelSpec.MAX_CAMPAIGN_BATCHES)
        while (batches < LevelSpec.MAX_CAMPAIGN_BATCHES) {
            if (LevelStarRating.shouldUnlockNextBatch(batches, storedStars, completedLevels)) {
                batches++
            } else {
                break
            }
        }
        return batches
    }

    suspend fun recordDailySolved(
        dateKey: String,
        yesterdayKey: String,
        accuracyPct: Int,
        elapsedSeconds: Int,
        coinsEarned: Int = 0
    ): HuntOrDailySolveOutcome {
        val todayEpochDay = System.currentTimeMillis() / 86_400_000L
        val safeCoins = coinsEarned.coerceAtLeast(0)
        var outcome = HuntOrDailySolveOutcome()
        context.readingPrefsDataStore.edit { prefs ->
            prefs[Keys.TOTAL_SOLVED] = (prefs[Keys.TOTAL_SOLVED] ?: 0) + 1
            if (safeCoins > 0) {
                addCoins(prefs, safeCoins)
            }
            val prevDate = prefs[Keys.DAILY_SOLVED_DATE] ?: ""
            val prevStreak = prefs[Keys.DAILY_STREAK] ?: 0
            val nextDailyStreak = when (prevDate) {
                dateKey -> prevStreak.coerceAtLeast(1)
                yesterdayKey -> prevStreak + 1
                else -> 1
            }
            prefs[Keys.DAILY_SOLVED_DATE] = dateKey
            prefs[Keys.DAILY_STREAK] = nextDailyStreak

            if (prevDate != dateKey) {
                prefs[Keys.DAILY_BEST_ACCURACY] = accuracyPct
                prefs[Keys.DAILY_BEST_SECONDS] = elapsedSeconds
            } else {
                val prevAcc = prefs[Keys.DAILY_BEST_ACCURACY] ?: 0
                val prevSec = prefs[Keys.DAILY_BEST_SECONDS] ?: Int.MAX_VALUE
                if (accuracyPct > prevAcc) prefs[Keys.DAILY_BEST_ACCURACY] = accuracyPct
                if (elapsedSeconds < prevSec) prefs[Keys.DAILY_BEST_SECONDS] = elapsedSeconds
            }
            updateGeneralStreak(prefs, todayEpochDay)
            markCloudDirty(prefs)
            outcome = HuntOrDailySolveOutcome(diamondsAwarded = 0)
        }
        return outcome
    }

    suspend fun getLocalSyncState(): LocalSyncState {
        val prefs = context.readingPrefsDataStore.data.first()
        val reading = preferences.first()
        return LocalSyncState(
            preferences = reading,
            cachedUsername = prefs[Keys.CACHED_USERNAME].orEmpty(),
            localUpdatedAtMs = (prefs[Keys.LOCAL_UPDATED_AT_MS] ?: 0L).coerceAtLeast(0L),
            isDirty = prefs[Keys.CLOUD_SYNC_DIRTY] == true,
            lastSyncedUid = prefs[Keys.CLOUD_LAST_SYNCED_UID].orEmpty(),
            lastSyncedMs = (prefs[Keys.CLOUD_LAST_SYNCED_MS] ?: 0L).coerceAtLeast(0L)
        )
    }

    suspend fun applyCloudSnapshot(
        snapshot: CloudUserSnapshot,
        syncedAtMs: Long = System.currentTimeMillis(),
        preserveDirty: Boolean = false
    ): Long {
        val safeCompleted = snapshot.completedCampaignLevels.filter { it in 1..LevelSpec.MAX_CAMPAIGN_LEVEL }.toSet()
        val safeMastery = snapshot.masteryDiamondLevels.filter { it in 1..LevelSpec.MAX_CAMPAIGN_LEVEL }.toSet()
        val safeBatches = computeEffectiveBatches(
            baseBatches = snapshot.unlockedCampaignBatches,
            completedLevels = safeCompleted,
            storedStars = snapshot.campaignLevelStars
        )
        val safeTiers = snapshot.huntTopicTiers.entries
            .take(HuntAdaptiveEngine.MAX_STORED_TOPICS)
            .associate { it.key.take(64) to HuntAdaptiveEngine.clampTier(it.value) }
        val normalizedUsername = CloudSyncMerger.normalizeUsername(snapshot.username)
            .takeIf { CloudSyncMerger.isValidUsername(it) }
            .orEmpty()

        var appliedLocalMs = syncedAtMs
        context.readingPrefsDataStore.edit { prefs ->
            prefs[Keys.JOURNEY_LEVEL] = snapshot.journeyLevel.coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
            prefs[Keys.COMPLETED_CAMPAIGN_LEVELS] = safeCompleted.map { it.toString() }.toSet()
            prefs[Keys.MASTERY_DIAMOND_LEVELS] = safeMastery.map { it.toString() }.toSet()
            prefs[Keys.CAMPAIGN_LEVEL_STARS] = snapshot.campaignLevelStars.entries
                .filter { it.key in 1..LevelSpec.MAX_CAMPAIGN_LEVEL && it.value in 1..LevelStarRating.MAX_STARS }
                .map { "${it.key}:${it.value}" }
                .toSet()
            if (snapshot.campaignLevelMasteryTiers.isNotEmpty()) {
                val existing = parseLevelMasteryTiers(prefs[Keys.CAMPAIGN_LEVEL_MASTERY_TIERS]).toMutableMap()
                snapshot.campaignLevelMasteryTiers.forEach { (lvl, tier) ->
                    if (lvl in 1..LevelSpec.MAX_CAMPAIGN_LEVEL && tier != LevelMasteryTier.NONE) {
                        existing[lvl] = LevelMasteryTier.max(existing[lvl] ?: LevelMasteryTier.NONE, tier)
                    }
                }
                prefs[Keys.CAMPAIGN_LEVEL_MASTERY_TIERS] = existing.entries
                    .map { "${it.key}:${it.value.level}" }
                    .toSet()
            }
            prefs[Keys.CAMPAIGN_LEVEL_ATTEMPTS] = snapshot.campaignLevelAttempts.entries
                .filter { it.key in 1..LevelSpec.MAX_CAMPAIGN_LEVEL && it.value > 0 }
                .map { "${it.key}:${it.value}" }
                .toSet()
            prefs[Keys.UNLOCKED_CAMPAIGN_BATCHES] = safeBatches
            prefs[Keys.HUNT_TOPIC_TIERS] = safeTiers.entries.map { "${it.key}=${it.value}" }.toSet()
            prefs[Keys.COINS] = snapshot.coins.coerceAtLeast(0)
            prefs[Keys.COINS_INITIALIZED] = true
            prefs[Keys.DIAMONDS] = snapshot.diamonds.coerceAtLeast(0)
            prefs[Keys.STREAK_DAYS] = snapshot.streakDays.coerceAtLeast(0)
            prefs[Keys.LAST_PLAYED_DAY] = snapshot.lastPlayedEpochDay
            prefs[Keys.TOTAL_SOLVED] = snapshot.totalSolved.coerceAtLeast(0)
            prefs[Keys.DAILY_SOLVED_DATE] = snapshot.dailySolvedDate.take(16)
            prefs[Keys.DAILY_STREAK] = snapshot.dailyStreak.coerceAtLeast(0)
            prefs[Keys.DAILY_BEST_ACCURACY] = snapshot.dailyBestAccuracyPct.coerceIn(0, 100)
            prefs[Keys.DAILY_BEST_SECONDS] = snapshot.dailyBestSeconds.coerceIn(0, 86_400)
            prefs[Keys.PROFILE_DISPLAY_NAME] = AvatarCatalog.sanitizeDisplayName(snapshot.displayName)
            prefs[Keys.PROFILE_AVATAR_ID] = AvatarCatalog.sanitizeId(snapshot.avatarId)
            prefs[Keys.PROFILE_RANK_TIER] = AvatarCatalog.sanitizeRankTier(snapshot.rankTier)
            prefs[Keys.ONLINE_POINTS] = snapshot.onlinePoints.coerceAtLeast(0)
            prefs[Keys.ONLINE_WINS] = snapshot.wins.coerceAtLeast(0)
            prefs[Keys.ONLINE_LOSSES] = snapshot.losses.coerceAtLeast(0)
            prefs[Keys.ONLINE_DRAWS] = snapshot.draws.coerceAtLeast(0)
            prefs[Keys.ONLINE_REWARD_DATE] = snapshot.onlineRewardDate.take(16)
            prefs[Keys.ONLINE_REWARD_WINS_TODAY] = snapshot.onlineRewardWinsToday
                .coerceIn(0, AvatarCatalog.MAX_ONLINE_REWARD_WINS_PER_DAY)
            val safeOpponents = CloudSyncMerger.sanitizeOpponentsMap(snapshot.onlineRewardOpponentsToday)
            prefs[Keys.ONLINE_REWARD_OPPONENTS_TODAY] = safeOpponents.entries
                .map { "${it.key.replace('=', '_')}=${it.value}" }
                .toSet()

            // Sync reading style safely (keep owned sets backward-compatible; all themes/fonts are free)
            val validThemeIds = ReadingPaperTheme.entries.mapTo(HashSet()) { it.id }
            val safeSnapshotThemes = snapshot.ownedReadingThemes.filter { it in validThemeIds }.toSet()
            val mergedOwnedThemes = (prefs[Keys.OWNED_READING_THEMES].orEmpty() + safeSnapshotThemes + ReadingPaperTheme.DEFAULT.id)
                .filter { it in validThemeIds }
                .toSet()
            prefs[Keys.OWNED_READING_THEMES] = mergedOwnedThemes
            if (snapshot.activeReadingThemeId.isNotBlank()) {
                prefs[Keys.ACTIVE_READING_THEME] = ReadingPaperTheme.fromId(snapshot.activeReadingThemeId).id
            }

            val validFontIds = ReadingFontOption.entries.mapTo(HashSet()) { it.id }
            val safeSnapshotFonts = snapshot.ownedReadingFonts.filter { it in validFontIds }.toSet()
            val mergedOwnedFonts = (prefs[Keys.OWNED_READING_FONTS].orEmpty() + safeSnapshotFonts + ReadingFontOption.DEFAULT.id)
                .filter { it in validFontIds }
                .toSet()
            prefs[Keys.OWNED_READING_FONTS] = mergedOwnedFonts
            if (snapshot.activeReadingFontId.isNotBlank()) {
                prefs[Keys.ACTIVE_READING_FONT] = ReadingFontOption.fromId(snapshot.activeReadingFontId).id
            }

            // Sync 30-day monthly reward calendar when snapshot actually carries initialized state
            val hasCloudCalendar = snapshot.monthlyCycleStartEpochDay >= 0L ||
                snapshot.monthlyClaimedDays.isNotEmpty() ||
                snapshot.monthlyLastClaimEpochDay >= 0L
            if (hasCloudCalendar) {
                prefs[Keys.MONTHLY_CYCLE_NUMBER] = snapshot.monthlyCycleNumber.coerceAtLeast(1)
                if (snapshot.monthlyCycleStartEpochDay >= 0L) {
                    prefs[Keys.MONTHLY_CYCLE_START_EPOCH_DAY] = snapshot.monthlyCycleStartEpochDay
                }
                prefs[Keys.MONTHLY_CLAIMED_DAYS] = snapshot.monthlyClaimedDays
                    .filter { it in 1..MonthlyCheckInSpec.CYCLE_LENGTH_DAYS }
                    .map { it.toString() }
                    .toSet()
                if (snapshot.monthlyLastClaimEpochDay >= 0L) {
                    prefs[Keys.MONTHLY_LAST_CLAIM_EPOCH_DAY] = snapshot.monthlyLastClaimEpochDay
                }
            }

            if (normalizedUsername.isNotEmpty()) {
                prefs[Keys.CACHED_USERNAME] = normalizedUsername
            }
            if (snapshot.uid.isNotBlank()) {
                prefs[Keys.CLOUD_LAST_SYNCED_UID] = snapshot.uid.trim()
            }
            val prevLocalMs = (prefs[Keys.LOCAL_UPDATED_AT_MS] ?: 0L).coerceAtLeast(0L)
            appliedLocalMs = maxOf(syncedAtMs, prevLocalMs)
            prefs[Keys.CLOUD_SYNC_DIRTY] = preserveDirty
            prefs[Keys.CLOUD_LAST_SYNCED_MS] = syncedAtMs
            prefs[Keys.LOCAL_UPDATED_AT_MS] = appliedLocalMs
        }
        return appliedLocalMs
    }

    suspend fun markCloudSynced(
        syncedAtMs: Long = System.currentTimeMillis(),
        username: String? = null,
        uid: String? = null,
        expectedLocalUpdatedAtMs: Long? = null
    ) {
        context.readingPrefsDataStore.edit { prefs ->
            val currentLocalMs = (prefs[Keys.LOCAL_UPDATED_AT_MS] ?: 0L).coerceAtLeast(0L)
            val hasNewerLocalEdit = expectedLocalUpdatedAtMs != null &&
                currentLocalMs > expectedLocalUpdatedAtMs
            if (!hasNewerLocalEdit) {
                prefs[Keys.CLOUD_SYNC_DIRTY] = false
            }
            prefs[Keys.CLOUD_LAST_SYNCED_MS] = syncedAtMs
            val cleanUid = uid?.trim().orEmpty()
            if (cleanUid.isNotEmpty()) {
                prefs[Keys.CLOUD_LAST_SYNCED_UID] = cleanUid
            }
            val normalized = username?.let { CloudSyncMerger.normalizeUsername(it) }
                ?.takeIf { CloudSyncMerger.isValidUsername(it) }
            if (normalized != null) {
                prefs[Keys.CACHED_USERNAME] = normalized
            }
        }
    }

    /**
     * Clears only the cloud account link metadata after Cloud-Only Account Deletion,
     * preserving all local offline progress (levels, coins, diamonds, themes, streaks).
     */
    suspend fun clearCloudSyncLink() {
        context.readingPrefsDataStore.edit { prefs ->
            prefs.remove(Keys.CLOUD_LAST_SYNCED_UID)
            prefs.remove(Keys.CACHED_USERNAME)
            prefs[Keys.CLOUD_LAST_SYNCED_MS] = 0L
            prefs[Keys.CLOUD_SYNC_DIRTY] = false
        }
    }

    suspend fun setCachedUsername(username: String) {
        val normalized = CloudSyncMerger.normalizeUsername(username)
        context.readingPrefsDataStore.edit { prefs ->
            if (CloudSyncMerger.isValidUsername(normalized)) {
                prefs[Keys.CACHED_USERNAME] = normalized
            } else {
                prefs.remove(Keys.CACHED_USERNAME)
            }
        }
    }

    suspend fun getCachedUsername(): String =
        context.readingPrefsDataStore.data.first()[Keys.CACHED_USERNAME].orEmpty()

    suspend fun getLastCloudSyncedMs(): Long =
        (context.readingPrefsDataStore.data.first()[Keys.CLOUD_LAST_SYNCED_MS] ?: 0L).coerceAtLeast(0L)

    suspend fun getDailyFreeDuelRewardsCount(dateKey: String): Int {
        val prefs = context.readingPrefsDataStore.data.first()
        val storedDate = prefs[Keys.DAILY_FREE_DUEL_REWARDS_DATE].orEmpty()
        if (storedDate != dateKey) return 0
        return (prefs[Keys.DAILY_FREE_DUEL_REWARDS_COUNT] ?: 0)
            .coerceIn(0, MultiplayerSpec.MAX_REWARDED_FREE_DUELS_PER_DAY)
    }

    suspend fun recordFreeDuelReward(dateKey: String, coinsEarned: Int): Int {
        val safeCoins = coinsEarned.coerceAtLeast(0)
        var remainingRewards = 0
        context.readingPrefsDataStore.edit { prefs ->
            val storedDate = prefs[Keys.DAILY_FREE_DUEL_REWARDS_DATE].orEmpty()
            val prevCount = if (storedDate == dateKey) {
                (prefs[Keys.DAILY_FREE_DUEL_REWARDS_COUNT] ?: 0).coerceAtLeast(0)
            } else {
                0
            }
            if (safeCoins > 0 && prevCount < MultiplayerSpec.MAX_REWARDED_FREE_DUELS_PER_DAY) {
                addCoins(prefs, safeCoins)
                val nextCount = prevCount + 1
                prefs[Keys.DAILY_FREE_DUEL_REWARDS_DATE] = dateKey
                prefs[Keys.DAILY_FREE_DUEL_REWARDS_COUNT] = nextCount
                remainingRewards = (MultiplayerSpec.MAX_REWARDED_FREE_DUELS_PER_DAY - nextCount).coerceAtLeast(0)
                markCloudDirty(prefs)
            } else {
                remainingRewards = (MultiplayerSpec.MAX_REWARDED_FREE_DUELS_PER_DAY - prevCount).coerceAtLeast(0)
            }
        }
        return remainingRewards
    }

    suspend fun getOnlineRewardState(dateKey: String, opponentUid: String): OnlineRewardSnapshot {
        val prefs = context.readingPrefsDataStore.data.first()
        val storedDate = prefs[Keys.ONLINE_REWARD_DATE].orEmpty()
        if (storedDate != dateKey) {
            return OnlineRewardSnapshot(winsToday = 0, opponentWinsToday = 0)
        }
        val safeOppKey = opponentUid.trim().replace('=', '_').take(128)
        val winsToday = (prefs[Keys.ONLINE_REWARD_WINS_TODAY] ?: 0)
            .coerceIn(0, AvatarCatalog.MAX_ONLINE_REWARD_WINS_PER_DAY)
        val oppMap = parseOnlineOpponentsMap(prefs[Keys.ONLINE_REWARD_OPPONENTS_TODAY])
        val oppWins = if (safeOppKey.isNotEmpty()) oppMap[safeOppKey] ?: 0 else 0
        return OnlineRewardSnapshot(winsToday = winsToday, opponentWinsToday = oppWins)
    }

    /**
     * Atomically records the result of a completed PvP/TvT Vs-Mode match:
     * updates W/L/D & `online_points`, credits Coins + Diamonds, advances daily &
     * per-opponent anti-farm counters (resetting on UTC/local date rollover),
     * caps the opponent map at 50 entries, and marks cloud sync dirty.
     */
    suspend fun recordOnlineMatchOutcome(
        dateKey: String,
        opponentUid: String,
        isWin: Boolean,
        isLoss: Boolean,
        isDraw: Boolean,
        coinsEarned: Int,
        diamondsEarned: Int,
        onlinePointsDelta: Int,
        consumesDailyWinSlot: Boolean
    ): OnlineRewardSnapshot {
        val safeCoins = coinsEarned.coerceAtLeast(0)
        val safeDiamonds = diamondsEarned.coerceAtLeast(0)
        val safeOppKey = opponentUid.trim().replace('=', '_').take(128)
        var snapshot = OnlineRewardSnapshot(winsToday = 0, opponentWinsToday = 0)
        context.readingPrefsDataStore.edit { prefs ->
            val storedDate = prefs[Keys.ONLINE_REWARD_DATE].orEmpty()
            val prevWinsToday = if (storedDate == dateKey) {
                (prefs[Keys.ONLINE_REWARD_WINS_TODAY] ?: 0).coerceAtLeast(0)
            } else {
                0
            }
            val oppMap = if (storedDate == dateKey) {
                parseOnlineOpponentsMap(prefs[Keys.ONLINE_REWARD_OPPONENTS_TODAY]).toMutableMap()
            } else {
                linkedMapOf()
            }

            if (isWin) {
                prefs[Keys.ONLINE_WINS] = (prefs[Keys.ONLINE_WINS] ?: 0).coerceAtLeast(0) + 1
            } else if (isLoss) {
                prefs[Keys.ONLINE_LOSSES] = (prefs[Keys.ONLINE_LOSSES] ?: 0).coerceAtLeast(0) + 1
            } else if (isDraw) {
                prefs[Keys.ONLINE_DRAWS] = (prefs[Keys.ONLINE_DRAWS] ?: 0).coerceAtLeast(0) + 1
            }
            if (onlinePointsDelta != 0) {
                val curPts = (prefs[Keys.ONLINE_POINTS] ?: 0).coerceAtLeast(0)
                prefs[Keys.ONLINE_POINTS] = (curPts + onlinePointsDelta).coerceAtLeast(0)
            }
            if (safeCoins > 0) addCoins(prefs, safeCoins)
            if (safeDiamonds > 0) addDiamonds(prefs, safeDiamonds)

            var nextWinsToday = prevWinsToday
            if (consumesDailyWinSlot) {
                nextWinsToday = (prevWinsToday + 1).coerceAtMost(AvatarCatalog.MAX_ONLINE_REWARD_WINS_PER_DAY)
                if (safeOppKey.isNotEmpty()) {
                    val prevOpp = oppMap[safeOppKey] ?: 0
                    oppMap[safeOppKey] = (prevOpp + 1).coerceAtMost(100)
                }
            }
            val safeOpponents = CloudSyncMerger.sanitizeOpponentsMap(oppMap)
            prefs[Keys.ONLINE_REWARD_DATE] = dateKey.take(16)
            prefs[Keys.ONLINE_REWARD_WINS_TODAY] = nextWinsToday
            prefs[Keys.ONLINE_REWARD_OPPONENTS_TODAY] = safeOpponents.entries
                .map { "${it.key.replace('=', '_')}=${it.value}" }
                .toSet()

            markCloudDirty(prefs)
            snapshot = OnlineRewardSnapshot(
                winsToday = nextWinsToday,
                opponentWinsToday = if (safeOppKey.isNotEmpty()) safeOpponents[safeOppKey] ?: 0 else 0
            )
        }
        return snapshot
    }

    data class GlobalAttemptConsumeResult(
        val allowed: Boolean,
        val attemptNumber: Int,
        val diamondsRemaining: Int,
        val reason: String? = null
    )

    /**
     * Atomically reserves one Global Challenge attempt for the given UTC date key:
     * Attempt 1 = Free (`0 💎`), Attempt 2 = `5 💎`, Attempt 3 = `10 💎`, Attempt 4+ = Locked.
     */
    suspend fun consumeGlobalChallengeAttempt(
        utcDateKey: String,
        expectedDiamondCost: Int
    ): GlobalAttemptConsumeResult {
        val safeDate = utcDateKey.trim().take(16)
        val safeCost = expectedDiamondCost.coerceAtLeast(0)
        var result = GlobalAttemptConsumeResult(allowed = false, attemptNumber = 0, diamondsRemaining = 0)
        context.readingPrefsDataStore.edit { prefs ->
            val currentDiamonds = (prefs[Keys.DIAMONDS] ?: 0).coerceAtLeast(0)
            val storedDate = prefs[Keys.GLOBAL_CHALLENGE_DATE].orEmpty()
            val sameDay = storedDate == safeDate
            val used = if (sameDay) (prefs[Keys.GLOBAL_CHALLENGE_ATTEMPTS] ?: 0).coerceAtLeast(0) else 0
            val completed = sameDay && (prefs[Keys.GLOBAL_CHALLENGE_COMPLETED] ?: false)

            when {
                completed -> {
                    result = GlobalAttemptConsumeResult(
                        allowed = false,
                        attemptNumber = used,
                        diamondsRemaining = currentDiamonds,
                        reason = "You already completed today's Global Challenge!"
                    )
                }
                used >= com.example.domain.engine.GlobalChallengeSpec.MAX_ATTEMPTS_PER_DAY -> {
                    result = GlobalAttemptConsumeResult(
                        allowed = false,
                        attemptNumber = used,
                        diamondsRemaining = currentDiamonds,
                        reason = "All 3 attempts used today. Come back after 00:00 (local time)."
                    )
                }
                currentDiamonds < safeCost -> {
                    result = GlobalAttemptConsumeResult(
                        allowed = false,
                        attemptNumber = used + 1,
                        diamondsRemaining = currentDiamonds,
                        reason = "Need $safeCost 💎 to retry today's Global Challenge (you have $currentDiamonds)."
                    )
                }
                else -> {
                    val remaining = currentDiamonds - safeCost
                    if (safeCost > 0) prefs[Keys.DIAMONDS] = remaining
                    val nextAttempt = used + 1
                    prefs[Keys.GLOBAL_CHALLENGE_DATE] = safeDate
                    prefs[Keys.GLOBAL_CHALLENGE_ATTEMPTS] = nextAttempt
                    if (!sameDay) {
                        prefs[Keys.GLOBAL_CHALLENGE_COMPLETED] = false
                        prefs[Keys.GLOBAL_CHALLENGE_BEST_SCORE] = 0
                    }
                    markCloudDirty(prefs)
                    result = GlobalAttemptConsumeResult(
                        allowed = true,
                        attemptNumber = nextAttempt,
                        diamondsRemaining = remaining
                    )
                }
            }
        }
        return result
    }

    suspend fun recordGlobalChallengeCompleted(
        utcDateKey: String,
        yesterdayUtcKey: String,
        score: Int,
        accuracyPct: Int,
        elapsedSeconds: Int,
        coinsEarned: Int,
        onlinePointsBonus: Int,
        newRankTier: String
    ) {
        val safeDate = utcDateKey.trim().take(16)
        val safeCoins = coinsEarned.coerceAtLeast(0)
        val safeScore = score.coerceIn(0, com.example.domain.engine.GlobalChallengeSpec.MAX_SCORE)
        val todayEpochDay = System.currentTimeMillis() / 86_400_000L
        context.readingPrefsDataStore.edit { prefs ->
            val storedDate = prefs[Keys.GLOBAL_CHALLENGE_DATE].orEmpty()
            val alreadyCompletedToday = storedDate == safeDate && (prefs[Keys.GLOBAL_CHALLENGE_COMPLETED] ?: false)

            prefs[Keys.TOTAL_SOLVED] = (prefs[Keys.TOTAL_SOLVED] ?: 0) + 1
            if (safeCoins > 0 && !alreadyCompletedToday) addCoins(prefs, safeCoins)
            if (onlinePointsBonus > 0 && !alreadyCompletedToday) {
                val curPts = (prefs[Keys.ONLINE_POINTS] ?: 0).coerceAtLeast(0)
                prefs[Keys.ONLINE_POINTS] = curPts + onlinePointsBonus
            }

            val prevDailyDate = prefs[Keys.DAILY_SOLVED_DATE] ?: ""
            val prevStreak = prefs[Keys.DAILY_STREAK] ?: 0
            val nextDailyStreak = when (prevDailyDate) {
                safeDate -> prevStreak.coerceAtLeast(1)
                yesterdayUtcKey -> prevStreak + 1
                else -> 1
            }
            prefs[Keys.DAILY_SOLVED_DATE] = safeDate
            prefs[Keys.DAILY_STREAK] = nextDailyStreak
            if (prevDailyDate != safeDate) {
                prefs[Keys.DAILY_BEST_ACCURACY] = accuracyPct.coerceIn(0, 100)
                prefs[Keys.DAILY_BEST_SECONDS] = elapsedSeconds.coerceIn(0, 86_400)
            } else {
                val prevAcc = prefs[Keys.DAILY_BEST_ACCURACY] ?: 0
                val prevSec = prefs[Keys.DAILY_BEST_SECONDS] ?: Int.MAX_VALUE
                if (accuracyPct > prevAcc) prefs[Keys.DAILY_BEST_ACCURACY] = accuracyPct.coerceIn(0, 100)
                if (elapsedSeconds < prevSec) prefs[Keys.DAILY_BEST_SECONDS] = elapsedSeconds.coerceIn(0, 86_400)
            }

            prefs[Keys.GLOBAL_CHALLENGE_DATE] = safeDate
            prefs[Keys.GLOBAL_CHALLENGE_COMPLETED] = true
            val prevBest = if (storedDate == safeDate) (prefs[Keys.GLOBAL_CHALLENGE_BEST_SCORE] ?: 0) else 0
            if (safeScore > prevBest) prefs[Keys.GLOBAL_CHALLENGE_BEST_SCORE] = safeScore
            prefs[Keys.PROFILE_RANK_TIER] = AvatarCatalog.sanitizeRankTier(newRankTier)

            updateGeneralStreak(prefs, todayEpochDay)
            markCloudDirty(prefs)
        }
    }

    suspend fun getCachedGlobalLeaderboard(): CachedLeaderboardRecord? {
        val prefs = context.readingPrefsDataStore.data.first()
        val dateKey = prefs[Keys.GLOBAL_LEADERBOARD_CACHE_DATE].orEmpty().trim()
        val json = prefs[Keys.GLOBAL_LEADERBOARD_CACHE_JSON].orEmpty()
        val limit = prefs[Keys.GLOBAL_LEADERBOARD_CACHE_LIMIT] ?: 0
        val fetchedAtMs = prefs[Keys.GLOBAL_LEADERBOARD_CACHE_FETCHED_AT_MS] ?: 0L
        if (dateKey.isEmpty() || json.isEmpty() || limit <= 0 || fetchedAtMs <= 0L) return null
        return CachedLeaderboardRecord(
            dateKey = dateKey,
            limit = limit,
            fetchedAtMs = fetchedAtMs,
            payloadJson = json
        )
    }

    suspend fun saveCachedGlobalLeaderboard(
        dateKey: String,
        limit: Int,
        fetchedAtMs: Long,
        payloadJson: String
    ) {
        val safeDate = dateKey.trim()
        if (safeDate.isEmpty() || payloadJson.isEmpty()) return
        context.readingPrefsDataStore.edit { prefs ->
            prefs[Keys.GLOBAL_LEADERBOARD_CACHE_DATE] = safeDate
            prefs[Keys.GLOBAL_LEADERBOARD_CACHE_LIMIT] = limit.coerceIn(1, 100)
            prefs[Keys.GLOBAL_LEADERBOARD_CACHE_FETCHED_AT_MS] = fetchedAtMs.coerceAtLeast(1L)
            prefs[Keys.GLOBAL_LEADERBOARD_CACHE_JSON] = payloadJson
        }
    }

    suspend fun clearCachedGlobalLeaderboard() {
        context.readingPrefsDataStore.edit { prefs ->
            prefs.remove(Keys.GLOBAL_LEADERBOARD_CACHE_DATE)
            prefs.remove(Keys.GLOBAL_LEADERBOARD_CACHE_LIMIT)
            prefs.remove(Keys.GLOBAL_LEADERBOARD_CACHE_FETCHED_AT_MS)
            prefs.remove(Keys.GLOBAL_LEADERBOARD_CACHE_JSON)
        }
    }

    suspend fun hasMaybeStaleHostedRoom(): Boolean {
        val prefs = context.readingPrefsDataStore.data.first()
        return prefs[Keys.HAS_MAYBE_STALE_HOSTED_ROOM] ?: false
    }

    suspend fun setHasMaybeStaleHostedRoom(value: Boolean) {
        context.readingPrefsDataStore.edit { prefs ->
            prefs[Keys.HAS_MAYBE_STALE_HOSTED_ROOM] = value
        }
    }

    private fun markCloudDirty(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val prevMs = (prefs[Keys.LOCAL_UPDATED_AT_MS] ?: 0L).coerceAtLeast(0L)
        prefs[Keys.CLOUD_SYNC_DIRTY] = true
        prefs[Keys.LOCAL_UPDATED_AT_MS] = maxOf(nowMs, prevMs + 1L)
    }

    private fun updateGeneralStreak(prefs: androidx.datastore.preferences.core.MutablePreferences, todayEpochDay: Long) {
        val lastDay = prefs[Keys.LAST_PLAYED_DAY] ?: -1L
        val currentStreak = prefs[Keys.STREAK_DAYS] ?: 0
        val nextStreak = when {
            lastDay == todayEpochDay -> currentStreak.coerceAtLeast(1)
            lastDay == todayEpochDay - 1L -> currentStreak + 1
            else -> 1
        }
        prefs[Keys.STREAK_DAYS] = nextStreak
        prefs[Keys.LAST_PLAYED_DAY] = todayEpochDay
    }
}
