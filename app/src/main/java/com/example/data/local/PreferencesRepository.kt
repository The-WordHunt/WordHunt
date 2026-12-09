package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.Difficulty
import com.example.domain.model.ReadingPreferences
import com.example.domain.model.TargetDisplayMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.readingPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "lexihunt_reading_prefs"
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val FONT_SIZE_SP = floatPreferencesKey("font_size_sp")
        val USE_SERIF = booleanPreferencesKey("use_serif")
        val DIFFICULTY = stringPreferencesKey("difficulty")
        val DISPLAY_MODE = stringPreferencesKey("display_mode")
    }

    val preferences: Flow<ReadingPreferences> = context.readingPrefsDataStore.data.map { prefs ->
        val fontSize = (prefs[Keys.FONT_SIZE_SP] ?: 18f).coerceIn(14f, 24f)
        val useSerif = prefs[Keys.USE_SERIF] ?: true
        val difficulty = prefs[Keys.DIFFICULTY]?.let { name ->
            runCatching { Difficulty.valueOf(name) }.getOrNull()
        } ?: Difficulty.STANDARD
        val displayMode = prefs[Keys.DISPLAY_MODE]?.let { name ->
            runCatching { TargetDisplayMode.valueOf(name) }.getOrNull()
        } ?: TargetDisplayMode.DIRECT

        ReadingPreferences(
            fontSizeSp = fontSize,
            useSerif = useSerif,
            difficulty = difficulty,
            displayMode = displayMode
        )
    }

    suspend fun setFontSize(sizeSp: Float) {
        context.readingPrefsDataStore.edit { prefs ->
            prefs[Keys.FONT_SIZE_SP] = sizeSp.coerceIn(14f, 24f)
        }
    }

    suspend fun setUseSerif(useSerif: Boolean) {
        context.readingPrefsDataStore.edit { prefs ->
            prefs[Keys.USE_SERIF] = useSerif
        }
    }

    suspend fun setDifficulty(difficulty: Difficulty) {
        context.readingPrefsDataStore.edit { prefs ->
            prefs[Keys.DIFFICULTY] = difficulty.name
        }
    }

    suspend fun setDisplayMode(mode: TargetDisplayMode) {
        context.readingPrefsDataStore.edit { prefs ->
            prefs[Keys.DISPLAY_MODE] = mode.name
        }
    }
}
