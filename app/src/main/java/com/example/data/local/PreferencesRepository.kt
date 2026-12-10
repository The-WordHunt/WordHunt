package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageFontOption
import com.example.domain.model.PassageTheme
import com.example.domain.model.ReadingPreferences
import com.example.domain.model.TargetDisplayMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.readingPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "wordhunt_prefs"
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val FONT_SIZE_SP = floatPreferencesKey("font_size_sp")
        val FONT_OPTION = stringPreferencesKey("font_option")
        val CUSTOM_LEVEL = intPreferencesKey("custom_level")
        val SELECTED_THEME = stringPreferencesKey("selected_theme")
        val DISPLAY_MODE = stringPreferencesKey("display_mode")
        val JOURNEY_LEVEL = intPreferencesKey("journey_level")
        val STREAK_DAYS = intPreferencesKey("streak_days")
        val LAST_PLAYED_DAY = longPreferencesKey("last_played_epoch_day")
        val TOTAL_SOLVED = intPreferencesKey("total_solved")
        val DAILY_SOLVED_DATE = stringPreferencesKey("daily_solved_date")
        val DAILY_STREAK = intPreferencesKey("daily_streak")
        val DAILY_BEST_ACCURACY = intPreferencesKey("daily_best_accuracy")
        val DAILY_BEST_SECONDS = intPreferencesKey("daily_best_seconds")
    }

    val preferences: Flow<ReadingPreferences> = context.readingPrefsDataStore.data.map { prefs ->
        val fontSize = (prefs[Keys.FONT_SIZE_SP] ?: 18f).coerceIn(14f, 22f)
        val fontOption = prefs[Keys.FONT_OPTION]?.let {
            runCatching { PassageFontOption.valueOf(it) }.getOrNull()
        } ?: PassageFontOption.LORA
        val customLevel = (prefs[Keys.CUSTOM_LEVEL] ?: 4).coerceIn(1, 10)
        val theme = prefs[Keys.SELECTED_THEME]?.let {
            runCatching { PassageTheme.valueOf(it) }.getOrNull()
        } ?: PassageTheme.MIXED
        val displayMode = prefs[Keys.DISPLAY_MODE]?.let {
            runCatching { TargetDisplayMode.valueOf(it) }.getOrNull()
        } ?: TargetDisplayMode.MIXED
        val journeyLevel = (prefs[Keys.JOURNEY_LEVEL] ?: 1).coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
        val streakDays = (prefs[Keys.STREAK_DAYS] ?: 0).coerceAtLeast(0)
        val lastDay = prefs[Keys.LAST_PLAYED_DAY] ?: -1L
        val totalSolved = (prefs[Keys.TOTAL_SOLVED] ?: 0).coerceAtLeast(0)
        val dailySolvedDate = prefs[Keys.DAILY_SOLVED_DATE] ?: ""
        val dailyStreak = (prefs[Keys.DAILY_STREAK] ?: 0).coerceAtLeast(0)
        val dailyBestAccuracy = (prefs[Keys.DAILY_BEST_ACCURACY] ?: 0).coerceIn(0, 100)
        val dailyBestSeconds = (prefs[Keys.DAILY_BEST_SECONDS] ?: 0).coerceAtLeast(0)

        ReadingPreferences(
            fontSizeSp = fontSize,
            fontOption = fontOption,
            customLevel = customLevel,
            selectedTheme = theme,
            displayMode = displayMode,
            journeyLevel = journeyLevel,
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
        context.readingPrefsDataStore.edit { it[Keys.FONT_SIZE_SP] = sizeSp.coerceIn(14f, 22f) }
    }

    suspend fun setFontOption(option: PassageFontOption) {
        context.readingPrefsDataStore.edit { it[Keys.FONT_OPTION] = option.name }
    }

    suspend fun setCustomLevel(level: Int) {
        context.readingPrefsDataStore.edit { it[Keys.CUSTOM_LEVEL] = level.coerceIn(1, 10) }
    }

    suspend fun setTheme(theme: PassageTheme) {
        context.readingPrefsDataStore.edit { it[Keys.SELECTED_THEME] = theme.name }
    }

    suspend fun setDisplayMode(mode: TargetDisplayMode) {
        context.readingPrefsDataStore.edit { it[Keys.DISPLAY_MODE] = mode.name }
    }

    suspend fun recordHuntSolved() {
        val todayEpochDay = System.currentTimeMillis() / 86_400_000L
        context.readingPrefsDataStore.edit { prefs ->
            prefs[Keys.TOTAL_SOLVED] = (prefs[Keys.TOTAL_SOLVED] ?: 0) + 1
            updateGeneralStreak(prefs, todayEpochDay)
        }
    }

    suspend fun recordCampaignSolved(
        playedLevel: Int,
        qualifiedForUnlock: Boolean
    ): Int {
        val todayEpochDay = System.currentTimeMillis() / 86_400_000L
        var updatedMaxLevel = playedLevel
        context.readingPrefsDataStore.edit { prefs ->
            prefs[Keys.TOTAL_SOLVED] = (prefs[Keys.TOTAL_SOLVED] ?: 0) + 1
            val currentUnlocked = (prefs[Keys.JOURNEY_LEVEL] ?: 1).coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
            updatedMaxLevel = if (qualifiedForUnlock && playedLevel >= currentUnlocked) {
                (playedLevel + 1).coerceAtMost(LevelSpec.MAX_CAMPAIGN_LEVEL)
            } else {
                currentUnlocked
            }
            prefs[Keys.JOURNEY_LEVEL] = updatedMaxLevel
            updateGeneralStreak(prefs, todayEpochDay)
        }
        return updatedMaxLevel
    }

    suspend fun recordDailySolved(
        dateKey: String,
        yesterdayKey: String,
        accuracyPct: Int,
        elapsedSeconds: Int
    ) {
        val todayEpochDay = System.currentTimeMillis() / 86_400_000L
        context.readingPrefsDataStore.edit { prefs ->
            prefs[Keys.TOTAL_SOLVED] = (prefs[Keys.TOTAL_SOLVED] ?: 0) + 1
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
