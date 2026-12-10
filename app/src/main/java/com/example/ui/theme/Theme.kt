package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val GoogleClayColorScheme = lightColorScheme(
    primary = ClayBlue,
    onPrimary = Color.White,
    primaryContainer = ClayBlueContainer,
    onPrimaryContainer = OnClayBlueContainer,
    secondary = ClayGreen,
    onSecondary = Color.White,
    secondaryContainer = ClayGreenContainer,
    onSecondaryContainer = OnClayGreenContainer,
    tertiary = ClayRed,
    onTertiary = Color.White,
    tertiaryContainer = ClayRedContainer,
    onTertiaryContainer = OnClayRedContainer,
    background = ClayCanvas,
    onBackground = ClayInk,
    surface = ClayWhite,
    onSurface = ClayInk,
    surfaceVariant = ClaySoftTray,
    onSurfaceVariant = ClayMutedInk,
    surfaceContainerLowest = ClayWhite,
    surfaceContainerLow = ClayCanvas,
    surfaceContainer = ClaySoftTray,
    surfaceContainerHigh = ClaySurfaceHigh,
    outline = ClayBorder,
    outlineVariant = WarmOutlineSubtle,
    error = ClayRed,
    onError = Color.White,
    errorContainer = ClayRedContainer,
    onErrorContainer = OnClayRedContainer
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
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = GoogleClayColorScheme,
        typography = LexiHuntTypography,
        shapes = LexiHuntShapes,
        content = content
    )
}
