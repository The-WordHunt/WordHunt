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
    }

    val preferences: Flow<ReadingPreferences> = context.readingPrefsDataStore.data.map { prefs ->
        val fontSize = (prefs[Keys.FONT_SIZE_SP] ?: 18f).coerceIn(15f, 22f)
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
        val journeyLevel = (prefs[Keys.JOURNEY_LEVEL] ?: 1).coerceAtLeast(1)
        val streakDays = (prefs[Keys.STREAK_DAYS] ?: 0).coerceAtLeast(0)
        val lastDay = prefs[Keys.LAST_PLAYED_DAY] ?: -1L
        val totalSolved = (prefs[Keys.TOTAL_SOLVED] ?: 0).coerceAtLeast(0)

        ReadingPreferences(
            fontSizeSp = fontSize,
            fontOption = fontOption,
            customLevel = customLevel,
            selectedTheme = theme,
            displayMode = displayMode,
            journeyLevel = journeyLevel,
            streakDays = streakDays,
            lastPlayedEpochDay = lastDay,
            totalSolved = totalSolved
        )
    }

    suspend fun setFontSize(sizeSp: Float) {
        context.readingPrefsDataStore.edit { it[Keys.FONT_SIZE_SP] = sizeSp.coerceIn(15f, 22f) }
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

    suspend fun recordPuzzleSolved(isJourneyMode: Boolean) {
        val todayEpochDay = System.currentTimeMillis() / 86_400_000L
        context.readingPrefsDataStore.edit { prefs ->
            val currentSolved = prefs[Keys.TOTAL_SOLVED] ?: 0
            prefs[Keys.TOTAL_SOLVED] = currentSolved + 1

            if (isJourneyMode) {
                val currentJourney = prefs[Keys.JOURNEY_LEVEL] ?: 1
                prefs[Keys.JOURNEY_LEVEL] = currentJourney + 1
            }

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
}
