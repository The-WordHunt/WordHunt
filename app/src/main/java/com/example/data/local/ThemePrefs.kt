package com.example.data.local

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build

/**
 * Synchronous SharedPreferences mirror of the user's dark theme preference.
 * Lets MainActivity and the initial ViewModel state render frame 0 in the right
 * theme without waiting for async DataStore reads, and keeps Android 12+
 * per-app night mode synced so the cold-start splash screen matches too.
 */
object ThemePrefs {
    private const val PREFS_NAME = "wordhunt_theme_prefs"
    private const val KEY_DARK_THEME_ENABLED = "dark_theme_enabled"
    private const val KEY_LAST_SYNCED_APP_NIGHT_MODE = "last_synced_app_night_mode"

    fun isDarkThemeEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_DARK_THEME_ENABLED, false)
    }

    fun setDarkThemeEnabled(context: Context, enabled: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_DARK_THEME_ENABLED, false) != enabled) {
            prefs.edit().putBoolean(KEY_DARK_THEME_ENABLED, enabled).apply()
        }
    }

    /**
     * Explicitly pins the app-specific night mode on API 31+ to MODE_NIGHT_NO or
     * MODE_NIGHT_YES based strictly on the in-app Dark Theme toggle — never leaving
     * it on MODE_NIGHT_AUTO. That way OS Light/Dark changes never affect the app or
     * its cold-start splash screen, while toggling inside Settings updates both.
     */
    fun applyAppNightMode(context: Context, isDark: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val desired = if (isDark) 1 else 0
        val alreadySynced = prefs.getInt(KEY_LAST_SYNCED_APP_NIGHT_MODE, -1)
        val currentMask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val targetMask = if (isDark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        if (alreadySynced == desired && currentMask == targetMask) return

        val uiModeManager = context.getSystemService(UiModeManager::class.java) ?: return
        val targetMode = if (isDark) {
            UiModeManager.MODE_NIGHT_YES
        } else {
            UiModeManager.MODE_NIGHT_NO
        }
        runCatching {
            uiModeManager.setApplicationNightMode(targetMode)
            prefs.edit().putInt(KEY_LAST_SYNCED_APP_NIGHT_MODE, desired).apply()
        }
    }
}
