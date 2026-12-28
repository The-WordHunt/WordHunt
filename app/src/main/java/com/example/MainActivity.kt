package com.example

import android.content.ComponentCallbacks2
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.ThemePrefs
import com.example.data.remote.firebase.configureAppCheck
import com.example.ui.LexiHuntApp
import com.example.ui.LexiHuntViewModel
import com.example.ui.components.ClaySplashOverlay
import com.example.ui.components.RewardFxHost
import com.example.ui.theme.LexiHuntTheme
import com.example.ui.theme.updateClayPalette

class MainActivity : ComponentActivity() {
    private var activeViewModel: LexiHuntViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        val initialDark = ThemePrefs.isDarkThemeEnabled(this)
        updateClayPalette(initialDark)
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)

        window.setBackgroundDrawable(ColorDrawable(canvasColorFor(initialDark)))
        applySystemBars(initialDark)
        ThemePrefs.applyAppNightMode(this, initialDark)

        setContent {
            val viewModel: LexiHuntViewModel = viewModel()
            DisposableEffect(viewModel) {
                activeViewModel = viewModel
                onDispose {
                    if (activeViewModel === viewModel) {
                        activeViewModel = null
                    }
                }
            }
            val preferences by viewModel.readingPreferences.collectAsStateWithLifecycle()
            val isDark = preferences.darkThemeEnabled
            var showColdStartSplash by rememberSaveable { mutableStateOf(true) }

            DisposableEffect(isDark) {
                updateClayPalette(isDark)
                window.setBackgroundDrawable(ColorDrawable(canvasColorFor(isDark)))
                applySystemBars(isDark)
                onDispose {}
            }

            LexiHuntTheme(darkTheme = isDark) {
                RewardFxHost(modifier = Modifier.fillMaxSize()) {
                    LexiHuntApp(viewModel = viewModel)
                    if (showColdStartSplash) {
                        ClaySplashOverlay(
                            onFinished = { showColdStartSplash = false }
                        )
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        ) {
            activeViewModel?.clearMemoryCaches()
        }
    }

    override fun onDestroy() {
        activeViewModel = null
        super.onDestroy()
    }

    private fun applySystemBars(isDark: Boolean) {
        val barStyle = if (isDark) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(
            statusBarStyle = barStyle,
            navigationBarStyle = barStyle
        )
    }

    private fun canvasColorFor(isDark: Boolean): Int {
        return if (isDark) DARK_CANVAS_COLOR else LIGHT_CANVAS_COLOR
    }

    private companion object {
        const val LIGHT_CANVAS_COLOR = 0xFFF3F7FF.toInt()
        const val DARK_CANVAS_COLOR = 0xFF0E1420.toInt()
    }
}
