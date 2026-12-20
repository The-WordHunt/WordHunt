package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.engine.StarRatingEngine
import com.example.domain.model.HuntCoinEconomy
import com.example.domain.model.LevelSpec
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
    val starsInActiveBatch: Int
)

data class PurchaseStarsOutcome(
    val success: Boolean,
    val starsPurchased: Int,
    val coinsRemaining: Int,
    val unlockedNewBatch: Boolean,
    val activeBatchStars: Int,
    val unlockedBatchEndLevel: Int
)

data class PurchaseDiamondsOutcome(
    val success: Boolean,
    val diamondsPurchased: Int,
    val coinsRemaining: Int,
    val totalDiamonds: Int
)

data class DailyCoinsClaimOutcome(
    val success: Boolean,
    val coinsAwarded: Int,
    val totalCoins: Int,
    val remainingCooldownMs: Long
)

data class SpendCoinsOutcome(
    val success: Boolean,
    val coinsSpent: Int,
    val coinsRemaining: Int
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val FONT_SIZE_SP = floatPreferencesKey("font_size_sp")
        val CUSTOM_LEVEL = intPreferencesKey("custom_level")
        val SELECTED_THEME = stringPreferencesKey("selected_theme")
        val DISPLAY_MODE = stringPreferencesKey("display_mode")
        val JOURNEY_LEVEL = intPreferencesKey("journey_level")
        val COMPLETED_CAMPAIGN_LEVELS = stringSetPreferencesKey("completed_campaign_levels")
        val CAMPAIGN_LEVEL_STARS = stringSetPreferencesKey("campaign_level_stars")
        val CAMPAIGN_LEVEL_ATTEMPTS = stringSetPreferencesKey("campaign_level_attempts")
        val HUNT_ATTEMPT_COUNTS = stringSetPreferencesKey("hunt_attempt_counts")
        val NEWS_RECENT_ARTICLES = stringSetPreferencesKey("news_recent_articles")
        val TOPIC_RECENT_ARTICLES = stringSetPreferencesKey("topic_recent_articles")
        val UNLOCKED_CAMPAIGN_BATCHES = intPreferencesKey("unlocked_campaign_batches")
        val COINS = intPreferencesKey("hunt_coins")
        val DIAMONDS = intPreferencesKey("hunt_diamonds")
        val LAST_DAILY_COINS_CLAIM_MS = longPreferencesKey("last_daily_coins_claim_ms")
        val BONUS_BATCH_STARS = stringSetPreferencesKey("bonus_batch_stars")
        val STREAK_DAYS = intPreferencesKey("streak_days")
        val LAST_PLAYED_DAY = longPreferencesKey("last_played_epoch_day")
        val TOTAL_SOLVED = intPreferencesKey("total_solved")
        val DAILY_SOLVED_DATE = stringPreferencesKey("daily_solved_date")
        val DAILY_STREAK = intPreferencesKey("daily_streak")
        val DAILY_BEST_ACCURACY = intPreferencesKey("daily_best_accuracy")
        val DAILY_BEST_SECONDS = intPreferencesKey("daily_best_seconds")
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
        val levelStars = parseLevelStars(prefs[Keys.CAMPAIGN_LEVEL_STARS], completedLevels)
        val bonusBatchStars = parseBonusBatchStars(prefs[Keys.BONUS_BATCH_STARS])
        val coins = (prefs[Keys.COINS] ?: 0).coerceAtLeast(0)
        val diamonds = (prefs[Keys.DIAMONDS] ?: 0).coerceAtLeast(0)
        val lastDailyCoinsClaimMs = (prefs[Keys.LAST_DAILY_COINS_CLAIM_MS] ?: 0L).coerceAtLeast(0L)
        val levelAttempts = parseLevelAttempts(prefs[Keys.CAMPAIGN_LEVEL_ATTEMPTS])
        val minBatchesForJourney = ((journeyLevel - 1) / LevelSpec.BATCH_SIZE) + 1
        val unlockedBatches = computeEffectiveBatches(
            baseBatches = (prefs[Keys.UNLOCKED_CAMPAIGN_BATCHES] ?: minBatchesForJourney),
            levelStars = levelStars,
            bonusBatchStars = bonusBatchStars
        )
        val streakDays = (prefs[Keys.STREAK_DAYS] ?: 0).coerceAtLeast(0)
        val lastDay = prefs[Keys.LAST_PLAYED_DAY] ?: -1L
        val totalSolved = (prefs[Keys.TOTAL_SOLVED] ?: 0).coerceAtLeast(0)
        val dailySolvedDate = prefs[Keys.DAILY_SOLVED_DATE] ?: ""
        val dailyStreak = (prefs[Keys.DAILY_STREAK] ?: 0).coerceAtLeast(0)
        val dailyBestAccuracy = (prefs[Keys.DAILY_BEST_ACCURACY] ?: 0).coerceIn(0, 100)
        val dailyBestSeconds = (prefs[Keys.DAILY_BEST_SECONDS] ?: 0).coerceAtLeast(0)

        ReadingPreferences(
            fontSizeSp = fontSize,
            customLevel = customLevel,
            selectedTheme = theme,
            displayMode = displayMode,
            journeyLevel = journeyLevel,
            completedCampaignLevels = completedLevels,
            campaignLevelStars = levelStars,
            campaignLevelAttempts = levelAttempts,
            unlockedCampaignBatches = unlockedBatches,
            coins = coins,
            diamonds = diamonds,
            lastDailyCoinsClaimMs = lastDailyCoinsClaimMs,
            bonusBatchStars = bonusBatchStars,
            streakDays = streakDays,
            lastPlayedEpochDay = lastDay,
            totalSolved = totalSolved,
            dailySolvedDate = dailySolvedDate,
            dailyStreak = dailyStreak,
            dailyBestAccuracyPct = dailyBestAccuracy,
            dailyBestSeconds = dailyBestSeconds
        )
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

    suspend fun recordHuntSolved(coinsEarned: Int = 0) {
        val todayEpochDay = System.currentTimeMillis() / 86_400_000L
        val safeCoins = coinsEarned.coerceAtLeast(0)
        context.readingPrefsDataStore.edit { prefs ->
            prefs[Keys.TOTAL_SOLVED] = (prefs[Keys.TOTAL_SOLVED] ?: 0) + 1
            if (safeCoins > 0) {
                prefs[Keys.COINS] = ((prefs[Keys.COINS] ?: 0).coerceAtLeast(0)) + safeCoins
            }
            updateGeneralStreak(prefs, todayEpochDay)
        }
    }

    suspend fun purchaseBonusStars(starCount: Int): PurchaseStarsOutcome {
        val safeCount = starCount.coerceAtLeast(1)
        val cost = safeCount * HuntCoinEconomy.COINS_PER_STAR
        var outcome = PurchaseStarsOutcome(
            success = false,
            starsPurchased = 0,
            coinsRemaining = 0,
            unlockedNewBatch = false,
            activeBatchStars = 0,
            unlockedBatchEndLevel = LevelSpec.BATCH_SIZE
        )
        context.readingPrefsDataStore.edit { prefs ->
            val currentCoins = (prefs[Keys.COINS] ?: 0).coerceAtLeast(0)
            val currentJourney = (prefs[Keys.JOURNEY_LEVEL] ?: 1).coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
            val existingCompleted = prefs[Keys.COMPLETED_CAMPAIGN_LEVELS]
                ?.mapNotNull { it.toIntOrNull() }
                ?.filter { it in 1..LevelSpec.MAX_CAMPAIGN_LEVEL }
                ?.toSet()
                ?: if (currentJourney > 1) (1 until currentJourney).toSet() else emptySet()
            val existingStars = parseLevelStars(prefs[Keys.CAMPAIGN_LEVEL_STARS], existingCompleted)
            val bonusMap = parseBonusBatchStars(prefs[Keys.BONUS_BATCH_STARS]).toMutableMap()
            val prevBatches = computeEffectiveBatches(
                baseBatches = prefs[Keys.UNLOCKED_CAMPAIGN_BATCHES] ?: (((currentJourney - 1) / LevelSpec.BATCH_SIZE) + 1),
                levelStars = existingStars,
                bonusBatchStars = bonusMap
            )
            val prevEnd = (prevBatches * LevelSpec.BATCH_SIZE).coerceAtMost(LevelSpec.MAX_CAMPAIGN_LEVEL)
            if (prevBatches >= LevelSpec.MAX_CAMPAIGN_BATCHES || currentCoins < cost) {
                val activeStart = (prevEnd - LevelSpec.BATCH_SIZE + 1).coerceAtLeast(1)
                val activeStars = (activeStart..prevEnd).sumOf { existingStars[it] ?: 0 } + (bonusMap[prevBatches] ?: 0)
                outcome = PurchaseStarsOutcome(
                    success = false,
                    starsPurchased = 0,
                    coinsRemaining = currentCoins,
                    unlockedNewBatch = false,
                    activeBatchStars = activeStars,
                    unlockedBatchEndLevel = prevEnd
                )
                return@edit
            }

            val remainingCoins = currentCoins - cost
            bonusMap[prevBatches] = (bonusMap[prevBatches] ?: 0) + safeCount
            val nextBatches = computeEffectiveBatches(prevBatches, existingStars, bonusMap)
            val nextEnd = (nextBatches * LevelSpec.BATCH_SIZE).coerceAtMost(LevelSpec.MAX_CAMPAIGN_LEVEL)
            val activeStart = (nextEnd - LevelSpec.BATCH_SIZE + 1).coerceAtLeast(1)
            val activeStars = (activeStart..nextEnd).sumOf { existingStars[it] ?: 0 } + (bonusMap[nextBatches] ?: 0)

            prefs[Keys.COINS] = remainingCoins
            prefs[Keys.BONUS_BATCH_STARS] = bonusMap.entries.map { "${it.key}:${it.value}" }.toSet()
            prefs[Keys.UNLOCKED_CAMPAIGN_BATCHES] = nextBatches

            outcome = PurchaseStarsOutcome(
                success = true,
                starsPurchased = safeCount,
                coinsRemaining = remainingCoins,
                unlockedNewBatch = nextBatches > prevBatches,
                activeBatchStars = activeStars,
                unlockedBatchEndLevel = nextEnd
            )
        }
        return outcome
    }

    suspend fun purchaseDiamonds(diamondCount: Int): PurchaseDiamondsOutcome {
        if (diamondCount <= 0) {
            val prefs = context.readingPrefsDataStore.data.first()
            return PurchaseDiamondsOutcome(
                success = false,
                diamondsPurchased = 0,
                coinsRemaining = (prefs[Keys.COINS] ?: 0).coerceAtLeast(0),
                totalDiamonds = (prefs[Keys.DIAMONDS] ?: 0).coerceAtLeast(0)
            )
        }
        val costLong = diamondCount.toLong() * HuntCoinEconomy.COINS_PER_DIAMOND.toLong()
        var outcome = PurchaseDiamondsOutcome(
            success = false,
            diamondsPurchased = 0,
            coinsRemaining = 0,
            totalDiamonds = 0
        )
        context.readingPrefsDataStore.edit { prefs ->
            val currentCoins = (prefs[Keys.COINS] ?: 0).coerceAtLeast(0)
            val currentDiamonds = (prefs[Keys.DIAMONDS] ?: 0).coerceAtLeast(0)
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
            val updatedDiamonds = (currentDiamonds.toLong() + diamondCount.toLong()).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            prefs[Keys.COINS] = remainingCoins
            prefs[Keys.DIAMONDS] = updatedDiamonds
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
            val currentCoins = (prefs[Keys.COINS] ?: 0).coerceAtLeast(0)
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
            outcome = SpendCoinsOutcome(
                success = true,
                coinsSpent = safeAmount,
                coinsRemaining = remainingCoins
            )
        }
        return outcome
    }

    suspend fun claimDailyFreeCoins(nowMs: Long = System.currentTimeMillis()): DailyCoinsClaimOutcome {
        var outcome = DailyCoinsClaimOutcome(
            success = false,
            coinsAwarded = 0,
            totalCoins = 0,
            remainingCooldownMs = 0L
        )
        context.readingPrefsDataStore.edit { prefs ->
            val currentCoins = (prefs[Keys.COINS] ?: 0).coerceAtLeast(0)
            val lastClaimMs = (prefs[Keys.LAST_DAILY_COINS_CLAIM_MS] ?: 0L).coerceAtLeast(0L)
            val remainingMs = HuntCoinEconomy.remainingDailyClaimCooldownMs(lastClaimMs, nowMs)
            if (remainingMs > 0L) {
                outcome = DailyCoinsClaimOutcome(
                    success = false,
                    coinsAwarded = 0,
                    totalCoins = currentCoins,
                    remainingCooldownMs = remainingMs
                )
                return@edit
            }
            val updatedCoins = (currentCoins.toLong() + HuntCoinEconomy.DAILY_FREE_COINS.toLong())
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt()
            prefs[Keys.COINS] = updatedCoins
            prefs[Keys.LAST_DAILY_COINS_CLAIM_MS] = nowMs
            outcome = DailyCoinsClaimOutcome(
                success = true,
                coinsAwarded = HuntCoinEconomy.DAILY_FREE_COINS,
                totalCoins = updatedCoins,
                remainingCooldownMs = HuntCoinEconomy.DAILY_CLAIM_COOLDOWN_MS
            )
        }
        return outcome
    }

    suspend fun recordCampaignSolved(
        playedLevel: Int,
        earnedStars: Int,
        coinsEarned: Int = 0
    ): CampaignSolveOutcome {
        val todayEpochDay = System.currentTimeMillis() / 86_400_000L
        val safeLevel = playedLevel.coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
        val safeStars = earnedStars.coerceIn(1, StarRatingEngine.MAX_STARS_PER_LEVEL)
        val safeCoins = coinsEarned.coerceAtLeast(0)
        var outcome = CampaignSolveOutcome(safeLevel, false, 0)
        context.readingPrefsDataStore.edit { prefs ->
            prefs[Keys.TOTAL_SOLVED] = (prefs[Keys.TOTAL_SOLVED] ?: 0) + 1
            if (safeCoins > 0) {
                prefs[Keys.COINS] = ((prefs[Keys.COINS] ?: 0).coerceAtLeast(0)) + safeCoins
            }
            val currentJourney = (prefs[Keys.JOURNEY_LEVEL] ?: 1).coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
            val existingCompleted = prefs[Keys.COMPLETED_CAMPAIGN_LEVELS]
                ?.mapNotNull { it.toIntOrNull() }
                ?.filter { it in 1..LevelSpec.MAX_CAMPAIGN_LEVEL }
                ?.toMutableSet()
                ?: if (currentJourney > 1) (1 until currentJourney).toMutableSet() else mutableSetOf()

            val existingStars = parseLevelStars(prefs[Keys.CAMPAIGN_LEVEL_STARS], existingCompleted).toMutableMap()
            val bonusMap = parseBonusBatchStars(prefs[Keys.BONUS_BATCH_STARS])
            val prevBatches = computeEffectiveBatches(
                baseBatches = prefs[Keys.UNLOCKED_CAMPAIGN_BATCHES] ?: (((currentJourney - 1) / LevelSpec.BATCH_SIZE) + 1),
                levelStars = existingStars,
                bonusBatchStars = bonusMap
            )

            existingCompleted.add(safeLevel)
            existingStars[safeLevel] = maxOf(existingStars[safeLevel] ?: 0, safeStars)

            val nextBatches = computeEffectiveBatches(prevBatches, existingStars, bonusMap)
            val visibleEnd = (nextBatches * LevelSpec.BATCH_SIZE).coerceAtMost(LevelSpec.MAX_CAMPAIGN_LEVEL)
            val nextRecommended = (1..visibleEnd).firstOrNull { it !in existingCompleted } ?: visibleEnd

            prefs[Keys.COMPLETED_CAMPAIGN_LEVELS] = existingCompleted.map { it.toString() }.toSet()
            prefs[Keys.CAMPAIGN_LEVEL_STARS] = existingStars.entries.map { "${it.key}:${it.value}" }.toSet()
            prefs[Keys.UNLOCKED_CAMPAIGN_BATCHES] = nextBatches
            prefs[Keys.JOURNEY_LEVEL] = nextRecommended
            updateGeneralStreak(prefs, todayEpochDay)

            val activeStart = (visibleEnd - LevelSpec.BATCH_SIZE + 1).coerceAtLeast(1)
            val activeStars = (activeStart..visibleEnd).sumOf { existingStars[it] ?: 0 } + (bonusMap[nextBatches] ?: 0)
            outcome = CampaignSolveOutcome(
                nextRecommendedLevel = nextRecommended,
                unlockedNewBatch = nextBatches > prevBatches,
                starsInActiveBatch = activeStars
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

    private fun parseLevelStars(raw: Set<String>?, completedLevels: Set<Int>): Map<Int, Int> {
        val map = mutableMapOf<Int, Int>()
        raw?.forEach { entry ->
            val parts = entry.split(':')
            if (parts.size == 2) {
                val lvl = parts[0].toIntOrNull()
                val stars = parts[1].toIntOrNull()
                if (lvl != null && lvl in 1..LevelSpec.MAX_CAMPAIGN_LEVEL && stars != null) {
                    map[lvl] = stars.coerceIn(1, StarRatingEngine.MAX_STARS_PER_LEVEL)
                }
            }
        }
        // Preserve legacy cleared levels from prior saves as 5 stars so existing batch unlocks remain intact
        completedLevels.forEach { lvl ->
            if (lvl !in map) {
                map[lvl] = StarRatingEngine.MAX_STARS_PER_LEVEL
            }
        }
        return map
    }

    private fun parseBonusBatchStars(raw: Set<String>?): Map<Int, Int> {
        val map = mutableMapOf<Int, Int>()
        raw?.forEach { entry ->
            val parts = entry.split(':')
            if (parts.size == 2) {
                val batch = parts[0].toIntOrNull()
                val bonus = parts[1].toIntOrNull()
                if (batch != null && batch in 1..LevelSpec.MAX_CAMPAIGN_BATCHES && bonus != null && bonus > 0) {
                    map[batch] = bonus
                }
            }
        }
        return map
    }

    private fun computeEffectiveBatches(
        baseBatches: Int,
        levelStars: Map<Int, Int>,
        bonusBatchStars: Map<Int, Int> = emptyMap()
    ): Int {
        var batches = baseBatches.coerceIn(1, LevelSpec.MAX_CAMPAIGN_BATCHES)
        while (batches < LevelSpec.MAX_CAMPAIGN_BATCHES) {
            val batchEnd = batches * LevelSpec.BATCH_SIZE
            val batchStart = batchEnd - LevelSpec.BATCH_SIZE + 1
            val starsInBatch = (batchStart..batchEnd).sumOf { levelStars[it] ?: 0 } + (bonusBatchStars[batches] ?: 0)
            if (starsInBatch >= LevelSpec.BATCH_UNLOCK_STARS_THRESHOLD) {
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
    ) {
        val todayEpochDay = System.currentTimeMillis() / 86_400_000L
        val safeCoins = coinsEarned.coerceAtLeast(0)
        context.readingPrefsDataStore.edit { prefs ->
            prefs[Keys.TOTAL_SOLVED] = (prefs[Keys.TOTAL_SOLVED] ?: 0) + 1
            if (safeCoins > 0) {
                prefs[Keys.COINS] = ((prefs[Keys.COINS] ?: 0).coerceAtLeast(0)) + safeCoins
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
        }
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
