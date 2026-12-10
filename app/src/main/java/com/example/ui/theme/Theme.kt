package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val AlwaysLightNewspaperColorScheme = lightColorScheme(
    primary = EditorialInk,
    onPrimary = Color.White,
    primaryContainer = EditorialNavyContainer,
    onPrimaryContainer = OnEditorialNavyContainer,
    secondary = EditorialNavy,
    onSecondary = Color.White,
    secondaryContainer = FoundEmeraldContainer,
    onSecondaryContainer = OnFoundEmeraldContainer,
    tertiary = CrimsonPrimary,
    onTertiary = Color.White,
    tertiaryContainer = CrimsonContainer,
    onTertiaryContainer = OnCrimsonContainer,
    background = NewsprintBackground,
    onBackground = EditorialInk,
    surface = PaperSurface,
    onSurface = EditorialInk,
    surfaceVariant = SoftTileSurface,
    onSurfaceVariant = MutedInk,
    surfaceContainerLowest = PaperSurface,
    surfaceContainerLow = NewsprintBackground,
    surfaceContainer = SoftTileSurface,
    surfaceContainerHigh = ParchmentHigh,
    outline = WarmOutline,
    outlineVariant = WarmOutlineSubtle,
    error = ErrorCrimson,
    onError = Color.White,
    errorContainer = ErrorCrimsonContainer,
    onErrorContainer = OnErrorCrimsonContainer
)

val LexiHuntShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun LexiHuntTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AlwaysLightNewspaperColorScheme,
        typography = LexiHuntTypography,
        shapes = LexiHuntShapes,
        content = content
    )
}
