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
import com.example.domain.model.CollectibleDropOutcome
import com.example.domain.model.EconomyGuardrails
import com.example.domain.model.GadgetCatalog
import com.example.domain.model.HuntCoinEconomy
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageSource
import com.example.domain.model.PassageTheme
import com.example.domain.model.ReadingPreferences
import com.example.domain.model.TargetDisplayMode
import kotlinx.coroutines.flow.Flow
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
    val drop: CollectibleDropOutcome = CollectibleDropOutcome()
)

data class HuntOrDailySolveOutcome(
    val diamondsAwarded: Int = 0,
    val drop: CollectibleDropOutcome = CollectibleDropOutcome()
)

data class EarlyBatchUnlockOutcome(
    val success: Boolean,
    val coinsRemaining: Int,
    val unlockedBatchEndLevel: Int
)

data class PurchaseDiamondsOutcome(
    val success: Boolean,
    val diamondsPurchased: Int,
    val coinsRemaining: Int,
    val totalDiamonds: Int,
    val weeklyLimitReached: Boolean = false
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

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val FONT_SIZE_SP = floatPreferencesKey("font_size_sp")
        val CUSTOM_LEVEL = intPreferencesKey("custom_level")
        val SELECTED_THEME = stringPreferencesKey("selected_theme")
        val DISPLAY_MODE = stringPreferencesKey("display_mode")
        val JOURNEY_LEVEL = intPreferencesKey("journey_level")
        val COMPLETED_CAMPAIGN_LEVELS = stringSetPreferencesKey("completed_campaign_levels")
        val PURE_READ_CAMPAIGN_LEVELS = stringSetPreferencesKey("pure_read_campaign_levels")
        val PURE_READ_COUNT = intPreferencesKey("pure_read_count")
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
        val UPGRADE_SHARDS = intPreferencesKey("upgrade_shards")
        val KNOCKOUT_TICKETS = intPreferencesKey("knockout_tickets")
        val KNOCKOUT_TICKET_PIECES = intPreferencesKey("knockout_ticket_pieces")
        val GADGET_CHARGES = stringSetPreferencesKey("gadget_charges")
        val WEEKLY_DIAMOND_CONVERSIONS_USED = intPreferencesKey("weekly_diamond_conversions_used")
        val DIAMOND_CONVERSION_WEEK_KEY = stringPreferencesKey("diamond_conversion_week_key")
    }

    val preferences: Flow<ReadingPreferences> = context.readingPrefsDataStore.data.map { prefs ->
        val fontSize = (prefs[Keys.FONT_SIZE_SP] ?: 18f).coerceIn(12f, 40f)
        val customLevel = (prefs[Keys.CUSTOM_LEVEL] ?: 4).coerceIn(0, 10)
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
        val pureReadLevels = prefs[Keys.PURE_READ_CAMPAIGN_LEVELS]
            ?.mapNotNull { it.toIntOrNull() }
            ?.filter { it in 1..LevelSpec.MAX_CAMPAIGN_LEVEL }
            ?.toSet()
            ?: emptySet()
        val pureReadCount = (prefs[Keys.PURE_READ_COUNT] ?: pureReadLevels.size).coerceAtLeast(0)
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
            completedLevels = completedLevels
        )
        val streakDays = (prefs[Keys.STREAK_DAYS] ?: 0).coerceAtLeast(0)
        val lastDay = prefs[Keys.LAST_PLAYED_DAY] ?: -1L
        val totalSolved = (prefs[Keys.TOTAL_SOLVED] ?: 0).coerceAtLeast(0)
        val dailySolvedDate = prefs[Keys.DAILY_SOLVED_DATE] ?: ""
        val dailyStreak = (prefs[Keys.DAILY_STREAK] ?: 0).coerceAtLeast(0)
        val dailyBestAccuracy = (prefs[Keys.DAILY_BEST_ACCURACY] ?: 0).coerceIn(0, 100)
        val dailyBestSeconds = (prefs[Keys.DAILY_BEST_SECONDS] ?: 0).coerceAtLeast(0)
        val upgradeShards = (prefs[Keys.UPGRADE_SHARDS] ?: 0).coerceAtLeast(0)
        val knockoutTickets = (prefs[Keys.KNOCKOUT_TICKETS] ?: 0).coerceAtLeast(0)
        val knockoutTicketPieces = (prefs[Keys.KNOCKOUT_TICKET_PIECES] ?: 0)
            .coerceIn(0, EconomyGuardrails.TICKET_PIECES_PER_TICKET - 1)
        val gadgetCharges = parseGadgetCharges(prefs[Keys.GADGET_CHARGES])
        val weeklyDiamondUsed = (prefs[Keys.WEEKLY_DIAMOND_CONVERSIONS_USED] ?: 0).coerceAtLeast(0)
        val diamondWeekKey = prefs[Keys.DIAMOND_CONVERSION_WEEK_KEY] ?: ""

        ReadingPreferences(
            fontSizeSp = fontSize,
            customLevel = customLevel,
            selectedTheme = theme,
            displayMode = displayMode,
            journeyLevel = journeyLevel,
            completedCampaignLevels = completedLevels,
            pureReadCampaignLevels = pureReadLevels,
            campaignLevelAttempts = levelAttempts,
            unlockedCampaignBatches = unlockedBatches,
            coins = coins,
            diamonds = diamonds,
            lastDailyCoinsClaimMs = lastDailyCoinsClaimMs,
            checkInStreakDay = checkInStreakDay,
            pureReadCount = pureReadCount,
            streakDays = streakDays,
            lastPlayedEpochDay = lastDay,
            totalSolved = totalSolved,
            dailySolvedDate = dailySolvedDate,
            dailyStreak = dailyStreak,
            dailyBestAccuracyPct = dailyBestAccuracy,
            dailyBestSeconds = dailyBestSeconds,
            upgradeShards = upgradeShards,
            knockoutTickets = knockoutTickets,
            knockoutTicketPieces = knockoutTicketPieces,
            gadgetCharges = gadgetCharges,
            weeklyDiamondConversionsUsed = weeklyDiamondUsed,
            diamondConversionWeekKey = diamondWeekKey
        )
    }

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

    suspend fun setTheme(theme: PassageTheme) {
        context.readingPrefsDataStore.edit { it[Keys.SELECTED_THEME] = theme.name }
    }

    suspend fun setDisplayMode(mode: TargetDisplayMode) {
        context.readingPrefsDataStore.edit { it[Keys.DISPLAY_MODE] = mode.name }
    }

    suspend fun recordHuntSolved(
        coinsEarned: Int = 0,
        isPureRead: Boolean = false,
        theme: PassageTheme = PassageTheme.MIXED,
        source: PassageSource = PassageSource.CURATED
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
            val drop = if (source != PassageSource.CUSTOM) {
                val droppedGadget = EconomyGuardrails.gadgetDropForHunt(
                    theme = theme,
                    source = source,
                    seed = nextSolved + theme.ordinal * 7 + source.ordinal * 13
                )
                val charges = parseGadgetCharges(prefs[Keys.GADGET_CHARGES]).toMutableMap()
                val applyResult = EconomyGuardrails.applyChargeWithCap(
                    current = charges[droppedGadget.id] ?: 0,
                    delta = 1
                )
                charges[droppedGadget.id] = applyResult.newCount
                writeGadgetCharges(prefs, charges)
                if (applyResult.recycledCoins > 0) {
                    addCoins(prefs, applyResult.recycledCoins)
                }
                if (applyResult.recycledShards > 0) {
                    addUpgradeShards(prefs, applyResult.recycledShards)
                }
                CollectibleDropOutcome(
                    gadgetId = droppedGadget.id,
                    gadgetName = droppedGadget.name,
                    chargesAdded = applyResult.addedCount,
                    overflowRecycled = applyResult.overflowCount,
                    recycledCoins = applyResult.recycledCoins,
                    recycledShards = applyResult.recycledShards
                )
            } else {
                CollectibleDropOutcome()
            }
            val diamondsAwarded = incrementPureReadAndAwardMilestone(prefs, isPureRead)
            updateGeneralStreak(prefs, todayEpochDay)
            outcome = HuntOrDailySolveOutcome(diamondsAwarded = diamondsAwarded, drop = drop)
        }
        return outcome
    }

    suspend fun purchaseEarlyBatchUnlock(): EarlyBatchUnlockOutcome {
        val cost = HuntCoinEconomy.BATCH_EARLY_UNLOCK_COINS
        var outcome = EarlyBatchUnlockOutcome(
            success = false,
            coinsRemaining = 0,
            unlockedBatchEndLevel = LevelSpec.BATCH_SIZE
        )
        context.readingPrefsDataStore.edit { prefs ->
            val currentCoins = currentCoinsOf(prefs)
            val currentJourney = (prefs[Keys.JOURNEY_LEVEL] ?: 1).coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
            val existingCompleted = prefs[Keys.COMPLETED_CAMPAIGN_LEVELS]
                ?.mapNotNull { it.toIntOrNull() }
                ?.filter { it in 1..LevelSpec.MAX_CAMPAIGN_LEVEL }
                ?.toSet()
                ?: if (currentJourney > 1) (1 until currentJourney).toSet() else emptySet()
            val prevBatches = computeEffectiveBatches(
                baseBatches = prefs[Keys.UNLOCKED_CAMPAIGN_BATCHES] ?: (((currentJourney - 1) / LevelSpec.BATCH_SIZE) + 1),
                completedLevels = existingCompleted
            )
            val prevEnd = (prevBatches * LevelSpec.BATCH_SIZE).coerceAtMost(LevelSpec.MAX_CAMPAIGN_LEVEL)
            if (prevBatches >= LevelSpec.MAX_CAMPAIGN_BATCHES || currentCoins < cost) {
                outcome = EarlyBatchUnlockOutcome(
                    success = false,
                    coinsRemaining = currentCoins,
                    unlockedBatchEndLevel = prevEnd
                )
                return@edit
            }
            val remaining = currentCoins - cost
            val nextBatches = (prevBatches + 1).coerceAtMost(LevelSpec.MAX_CAMPAIGN_BATCHES)
            val nextEnd = (nextBatches * LevelSpec.BATCH_SIZE).coerceAtMost(LevelSpec.MAX_CAMPAIGN_LEVEL)
            prefs[Keys.COINS] = remaining
            prefs[Keys.COINS_INITIALIZED] = true
            prefs[Keys.UNLOCKED_CAMPAIGN_BATCHES] = nextBatches
            outcome = EarlyBatchUnlockOutcome(
                success = true,
                coinsRemaining = remaining,
                unlockedBatchEndLevel = nextEnd
            )
        }
        return outcome
    }

    suspend fun purchaseDiamonds(
        diamondCount: Int,
        nowMs: Long = System.currentTimeMillis()
    ): PurchaseDiamondsOutcome {
        if (diamondCount <= 0) {
            val prefs = context.readingPrefsDataStore.data.first()
            return PurchaseDiamondsOutcome(
                success = false,
                diamondsPurchased = 0,
                coinsRemaining = currentCoinsOf(prefs),
                totalDiamonds = (prefs[Keys.DIAMONDS] ?: 0).coerceAtLeast(0)
            )
        }
        val currentWeek = EconomyGuardrails.isoWeekKey(nowMs)
        var outcome = PurchaseDiamondsOutcome(
            success = false,
            diamondsPurchased = 0,
            coinsRemaining = 0,
            totalDiamonds = 0
        )
        context.readingPrefsDataStore.edit { prefs ->
            val currentCoins = currentCoinsOf(prefs)
            val currentDiamonds = (prefs[Keys.DIAMONDS] ?: 0).coerceAtLeast(0)
            val storedWeek = prefs[Keys.DIAMOND_CONVERSION_WEEK_KEY] ?: ""
            val usedThisWeek = if (storedWeek == currentWeek) {
                (prefs[Keys.WEEKLY_DIAMOND_CONVERSIONS_USED] ?: 0).coerceAtLeast(0)
            } else {
                0
            }
            val remainingWeekly = (EconomyGuardrails.MAX_WEEKLY_DIAMOND_CONVERSIONS - usedThisWeek)
                .coerceAtLeast(0)
            if (diamondCount > remainingWeekly) {
                outcome = PurchaseDiamondsOutcome(
                    success = false,
                    diamondsPurchased = 0,
                    coinsRemaining = currentCoins,
                    totalDiamonds = currentDiamonds,
                    weeklyLimitReached = true
                )
                return@edit
            }
            val costLong = diamondCount.toLong() * HuntCoinEconomy.COINS_PER_DIAMOND.toLong()
            if (costLong <= 0L || currentCoins.toLong() < costLong) {
                outcome = PurchaseDiamondsOutcome(
                    success = false,
                    diamondsPurchased = 0,
                    coinsRemaining = currentCoins,
                    totalDiamonds = currentDiamonds
                )
                return@edit
            }
            val remainingCoins = (currentCoins.toLong() - costLong).toInt()
            val updatedDiamonds = (currentDiamonds.toLong() + diamondCount.toLong())
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt()
            prefs[Keys.COINS] = remainingCoins
            prefs[Keys.COINS_INITIALIZED] = true
            prefs[Keys.DIAMONDS] = updatedDiamonds
            prefs[Keys.DIAMOND_CONVERSION_WEEK_KEY] = currentWeek
            prefs[Keys.WEEKLY_DIAMOND_CONVERSIONS_USED] = usedThisWeek + diamondCount
            outcome = PurchaseDiamondsOutcome(
                success = true,
                diamondsPurchased = diamondCount,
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
            outcome = SpendCoinsOutcome(
                success = true,
                coinsSpent = safeAmount,
                coinsRemaining = remainingCoins
            )
        }
        return outcome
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

    suspend fun recordCampaignSolved(
        playedLevel: Int,
        isPureRead: Boolean = false,
        coinsEarned: Int = 0,
        wordCount: Int = 1_000
    ): CampaignSolveOutcome {
        val todayEpochDay = System.currentTimeMillis() / 86_400_000L
        val safeLevel = playedLevel.coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
        val safeCoins = coinsEarned.coerceAtLeast(0)
        var outcome = CampaignSolveOutcome(safeLevel, false, 0, 0)
        context.readingPrefsDataStore.edit { prefs ->
            prefs[Keys.TOTAL_SOLVED] = (prefs[Keys.TOTAL_SOLVED] ?: 0) + 1
            if (safeCoins > 0) {
                addCoins(prefs, safeCoins)
            }
            val currentJourney = (prefs[Keys.JOURNEY_LEVEL] ?: 1).coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
            val existingCompleted = prefs[Keys.COMPLETED_CAMPAIGN_LEVELS]
                ?.mapNotNull { it.toIntOrNull() }
                ?.filter { it in 1..LevelSpec.MAX_CAMPAIGN_LEVEL }
                ?.toMutableSet()
                ?: if (currentJourney > 1) (1 until currentJourney).toMutableSet() else mutableSetOf()
            val existingPure = prefs[Keys.PURE_READ_CAMPAIGN_LEVELS]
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
                completedLevels = existingCompleted
            )

            val wasAlreadyCleared = safeLevel in existingCompleted
            existingCompleted.add(safeLevel)
            var diamondsAwarded = incrementPureReadAndAwardMilestone(prefs, isPureRead)
            if (isPureRead) {
                existingPure.add(safeLevel)
            }

            val shardsEarned = if (wasAlreadyCleared) {
                1
            } else {
                EconomyGuardrails.shardsForCampaignWordCount(wordCount)
            }
            addUpgradeShards(prefs, shardsEarned)
            var ticketsEarned = 0

            val playedBatch = ((safeLevel - 1) / LevelSpec.BATCH_SIZE) + 1
            val batchStart = (playedBatch - 1) * LevelSpec.BATCH_SIZE + 1
            val batchEnd = (playedBatch * LevelSpec.BATCH_SIZE).coerceAtMost(LevelSpec.MAX_CAMPAIGN_LEVEL)
            if (playedBatch !in rewardedFullBatches && (batchStart..batchEnd).all { it in existingCompleted }) {
                rewardedFullBatches.add(playedBatch)
                diamondsAwarded += HuntCoinEconomy.FULL_BATCH_CLEAR_DIAMONDS
                addDiamonds(prefs, HuntCoinEconomy.FULL_BATCH_CLEAR_DIAMONDS)
                ticketsEarned += 1
                addKnockoutTickets(prefs, 1)
            }

            val nextBatches = computeEffectiveBatches(prevBatches, existingCompleted)
            val visibleEnd = (nextBatches * LevelSpec.BATCH_SIZE).coerceAtMost(LevelSpec.MAX_CAMPAIGN_LEVEL)
            val nextRecommended = (1..visibleEnd).firstOrNull { it !in existingCompleted } ?: visibleEnd

            prefs[Keys.COMPLETED_CAMPAIGN_LEVELS] = existingCompleted.map { it.toString() }.toSet()
            prefs[Keys.PURE_READ_CAMPAIGN_LEVELS] = existingPure.map { it.toString() }.toSet()
            prefs[Keys.REWARDED_FULL_BATCHES] = rewardedFullBatches.map { it.toString() }.toSet()
            prefs[Keys.UNLOCKED_CAMPAIGN_BATCHES] = nextBatches
            prefs[Keys.JOURNEY_LEVEL] = nextRecommended
            updateGeneralStreak(prefs, todayEpochDay)

            val activeStart = (visibleEnd - LevelSpec.BATCH_SIZE + 1).coerceAtLeast(1)
            val clearedInActive = existingCompleted.count { it in activeStart..visibleEnd }
            outcome = CampaignSolveOutcome(
                nextRecommendedLevel = nextRecommended,
                unlockedNewBatch = nextBatches > prevBatches,
                clearedInActiveBatch = clearedInActive,
                diamondsAwarded = diamondsAwarded,
                drop = CollectibleDropOutcome(
                    shardsAdded = shardsEarned,
                    ticketsCompleted = ticketsEarned
                )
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

    suspend fun getRecentNewsArticleIds(beatId: String): Set<String> {
        val safeBeat = beatId.trim().replace('=', '_').take(64)
        if (safeBeat.isEmpty()) return emptySet()
        val raw = context.readingPrefsDataStore.data.first()[Keys.NEWS_RECENT_ARTICLES].orEmpty()
        val entry = raw.firstOrNull { it.startsWith("$safeBeat=") } ?: return emptySet()
        val value = entry.substringAfter('=', "")
        if (value.isBlank()) return emptySet()
        return value.split('|').filter { it.isNotBlank() }.toSet()
    }

    suspend fun recordRecentNewsArticle(beatId: String, docId: String, maxPerBeat: Int = 24) {
        val safeBeat = beatId.trim().replace('=', '_').take(64)
        val safeDoc = docId.trim().replace('|', '_').replace('=', '_').take(128)
        if (safeBeat.isEmpty() || safeDoc.isEmpty()) return

        context.readingPrefsDataStore.edit { prefs ->
            val raw = prefs[Keys.NEWS_RECENT_ARTICLES].orEmpty()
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
            val updated = (map.remove(safeBeat).orEmpty().filter { it != safeDoc } + safeDoc)
                .takeLast(maxPerBeat.coerceIn(4, 48))
            map[safeBeat] = updated
            while (map.size > 40) {
                val oldestKey = map.keys.firstOrNull() ?: break
                map.remove(oldestKey)
            }
            prefs[Keys.NEWS_RECENT_ARTICLES] = map.entries.map { "${it.key}=${it.value.joinToString("|")}" }.toSet()
        }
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

    private fun addUpgradeShards(prefs: androidx.datastore.preferences.core.MutablePreferences, amount: Int) {
        if (amount <= 0) return
        val updated = ((prefs[Keys.UPGRADE_SHARDS] ?: 0).coerceAtLeast(0).toLong() + amount.toLong())
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
        prefs[Keys.UPGRADE_SHARDS] = updated
    }

    private fun addKnockoutTickets(prefs: androidx.datastore.preferences.core.MutablePreferences, amount: Int) {
        if (amount <= 0) return
        val updated = ((prefs[Keys.KNOCKOUT_TICKETS] ?: 0).coerceAtLeast(0).toLong() + amount.toLong())
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
        prefs[Keys.KNOCKOUT_TICKETS] = updated
    }

    private fun parseGadgetCharges(raw: Set<String>?): Map<String, Int> {
        val map = mutableMapOf<String, Int>()
        raw?.forEach { entry ->
            val parts = entry.split(':')
            if (parts.size == 2) {
                val id = parts[0]
                val count = parts[1].toIntOrNull()
                if (id in GadgetCatalog.byId && count != null && count > 0) {
                    map[id] = count.coerceIn(0, EconomyGuardrails.MAX_GADGET_CHARGES)
                }
            }
        }
        return map
    }

    private fun writeGadgetCharges(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        charges: Map<String, Int>
    ) {
        prefs[Keys.GADGET_CHARGES] = charges.entries
            .filter { it.key in GadgetCatalog.byId && it.value > 0 }
            .map { "${it.key}:${it.value.coerceIn(0, EconomyGuardrails.MAX_GADGET_CHARGES)}" }
            .toSet()
    }

    private fun incrementPureReadAndAwardMilestone(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        isPureRead: Boolean
    ): Int {
        if (!isPureRead) return 0
        val nextCount = (prefs[Keys.PURE_READ_COUNT] ?: 0).coerceAtLeast(0) + 1
        prefs[Keys.PURE_READ_COUNT] = nextCount
        return if (nextCount % HuntCoinEconomy.PURE_READ_MILESTONE_INTERVAL == 0) {
            addDiamonds(prefs, HuntCoinEconomy.PURE_READ_MILESTONE_DIAMONDS)
            HuntCoinEconomy.PURE_READ_MILESTONE_DIAMONDS
        } else {
            0
        }
    }

    private fun computeEffectiveBatches(
        baseBatches: Int,
        completedLevels: Set<Int>
    ): Int {
        var batches = baseBatches.coerceIn(1, LevelSpec.MAX_CAMPAIGN_BATCHES)
        while (batches < LevelSpec.MAX_CAMPAIGN_BATCHES) {
            val batchEnd = batches * LevelSpec.BATCH_SIZE
            val batchStart = batchEnd - LevelSpec.BATCH_SIZE + 1
            val clearedInBatch = completedLevels.count { it in batchStart..batchEnd }
            if (clearedInBatch >= LevelSpec.BATCH_UNLOCK_CLEAR_THRESHOLD) {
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
        coinsEarned: Int = 0,
        isPureRead: Boolean = false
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
            val drop = if (prevDate != dateKey) {
                val ticketResult = EconomyGuardrails.applyTicketPieces(
                    currentTickets = prefs[Keys.KNOCKOUT_TICKETS] ?: 0,
                    currentPieces = prefs[Keys.KNOCKOUT_TICKET_PIECES] ?: 0,
                    addedPieces = 1
                )
                prefs[Keys.KNOCKOUT_TICKETS] = ticketResult.totalTickets
                prefs[Keys.KNOCKOUT_TICKET_PIECES] = ticketResult.remainingPieces
                CollectibleDropOutcome(
                    ticketPiecesAdded = 1,
                    ticketsCompleted = ticketResult.ticketsCompleted
                )
            } else {
                CollectibleDropOutcome()
            }
            val diamondsAwarded = incrementPureReadAndAwardMilestone(prefs, isPureRead)
            updateGeneralStreak(prefs, todayEpochDay)
            outcome = HuntOrDailySolveOutcome(diamondsAwarded = diamondsAwarded, drop = drop)
        }
        return outcome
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
