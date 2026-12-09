package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Playful Light-Only Palette: Crimson Red + Crisp Off-White / White + Teal/Gold Accents
val TealAccent = Color(0xFF8FC1BE)
val CoralAccent = Color(0xFFF2501D)
val WarmTanAccent = Color(0xFFDDB98A)
val WarmGoldAccent = Color(0xFFF7C52B)
val SoftTileSurface = Color(0xFFF1F1EF)
val InkDark = Color(0xFF1E1B16)

private val AlwaysLightColorScheme = lightColorScheme(
    primary = CrimsonPrimary,
    onPrimary = Color.White,
    primaryContainer = CrimsonContainer,
    onPrimaryContainer = OnCrimsonContainer,
    secondary = TealAccent,
    onSecondary = InkDark,
    secondaryContainer = FoundEmeraldContainer,
    onSecondaryContainer = OnFoundEmeraldContainer,
    tertiary = AntiqueGold,
    onTertiary = Color.White,
    tertiaryContainer = HintGoldContainer,
    onTertiaryContainer = OnHintGoldContainer,
    background = OffWhiteBackground,
    onBackground = InkDark,
    surface = PaperSurface,
    onSurface = InkDark,
    surfaceVariant = SoftTileSurface,
    onSurfaceVariant = MutedInk,
    surfaceContainerLowest = PaperSurface,
    surfaceContainerLow = OffWhiteBackground,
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
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun LexiHuntTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AlwaysLightColorScheme,
        typography = LexiHuntTypography,
        shapes = LexiHuntShapes,
        content = content
    )
}
