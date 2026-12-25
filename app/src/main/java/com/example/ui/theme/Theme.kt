package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val LocalClayDarkTheme = staticCompositionLocalOf { false }

private val LightGoogleClayColorScheme = lightColorScheme(
    primary = ClayBlue,
    onPrimary = Color.White,
    primaryContainer = LightClayPalette.blueContainer,
    onPrimaryContainer = LightClayPalette.onBlueContainer,
    secondary = ClayGreen,
    onSecondary = Color.White,
    secondaryContainer = LightClayPalette.greenContainer,
    onSecondaryContainer = LightClayPalette.onGreenContainer,
    tertiary = ClayRed,
    onTertiary = Color.White,
    tertiaryContainer = LightClayPalette.redContainer,
    onTertiaryContainer = LightClayPalette.onRedContainer,
    background = LightClayPalette.canvas,
    onBackground = LightClayPalette.ink,
    surface = LightClayPalette.white,
    onSurface = LightClayPalette.ink,
    surfaceVariant = LightClayPalette.softTray,
    onSurfaceVariant = LightClayPalette.mutedInk,
    surfaceContainerLowest = LightClayPalette.white,
    surfaceContainerLow = LightClayPalette.canvas,
    surfaceContainer = LightClayPalette.softTray,
    surfaceContainerHigh = LightClayPalette.surfaceHigh,
    outline = LightClayPalette.border,
    outlineVariant = LightClayPalette.outlineSubtle,
    error = ClayRed,
    onError = Color.White,
    errorContainer = LightClayPalette.redContainer,
    onErrorContainer = LightClayPalette.onRedContainer
)

private val DarkGoogleClayColorScheme = darkColorScheme(
    primary = ClayBlue,
    onPrimary = Color.White,
    primaryContainer = DarkClayPalette.blueContainer,
    onPrimaryContainer = DarkClayPalette.onBlueContainer,
    secondary = ClayGreen,
    onSecondary = Color.White,
    secondaryContainer = DarkClayPalette.greenContainer,
    onSecondaryContainer = DarkClayPalette.onGreenContainer,
    tertiary = ClayRed,
    onTertiary = Color.White,
    tertiaryContainer = DarkClayPalette.redContainer,
    onTertiaryContainer = DarkClayPalette.onRedContainer,
    background = DarkClayPalette.canvas,
    onBackground = DarkClayPalette.ink,
    surface = DarkClayPalette.white,
    onSurface = DarkClayPalette.ink,
    surfaceVariant = DarkClayPalette.softTray,
    onSurfaceVariant = DarkClayPalette.mutedInk,
    surfaceContainerLowest = DarkClayPalette.canvas,
    surfaceContainerLow = DarkClayPalette.cardBottom,
    surfaceContainer = DarkClayPalette.white,
    surfaceContainerHigh = DarkClayPalette.surfaceHigh,
    outline = DarkClayPalette.border,
    outlineVariant = DarkClayPalette.outlineSubtle,
    error = ClayRed,
    onError = Color.White,
    errorContainer = DarkClayPalette.redContainer,
    onErrorContainer = DarkClayPalette.onRedContainer
)

val LexiHuntShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun LexiHuntTheme(
    darkTheme: Boolean = activeClayPalette.isDark,
    content: @Composable () -> Unit
) {
    updateClayPalette(darkTheme)
    val colorScheme = if (darkTheme) DarkGoogleClayColorScheme else LightGoogleClayColorScheme

    CompositionLocalProvider(LocalClayDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LexiHuntTypography,
            shapes = LexiHuntShapes,
            content = content
        )
    }
}
