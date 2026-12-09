package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = CrimsonPrimary,
    onPrimary = Color.White,
    primaryContainer = CrimsonContainer,
    onPrimaryContainer = OnCrimsonContainer,
    secondary = BurgundySecondary,
    onSecondary = Color.White,
    secondaryContainer = BurgundyContainer,
    onSecondaryContainer = OnBurgundyContainer,
    tertiary = AntiqueGold,
    onTertiary = Color.White,
    tertiaryContainer = HintGoldContainer,
    onTertiaryContainer = OnHintGoldContainer,
    background = OffWhiteBackground,
    onBackground = EspressoInk,
    surface = PaperSurface,
    onSurface = EspressoInk,
    surfaceVariant = ParchmentContainer,
    onSurfaceVariant = MutedInk,
    surfaceContainerLowest = PaperSurface,
    surfaceContainerLow = OffWhiteBackground,
    surfaceContainer = ParchmentContainer,
    surfaceContainerHigh = ParchmentHigh,
    outline = WarmOutline,
    outlineVariant = WarmOutlineSubtle,
    error = ErrorCrimson,
    onError = Color.White,
    errorContainer = ErrorCrimsonContainer,
    onErrorContainer = OnErrorCrimsonContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = CrimsonLight,
    onSecondary = DarkOnPrimary,
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = DarkText,
    tertiary = Color(0xFFE9B44C),
    onTertiary = Color(0xFF3E2600),
    tertiaryContainer = Color(0xFF4C3300),
    onTertiaryContainer = Color(0xFFFFDEA6),
    background = DarkBackground,
    onBackground = DarkText,
    surface = DarkSurface,
    onSurface = DarkText,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkMutedText,
    outline = DarkOutline,
    outlineVariant = Color(0xFF3A2C2E),
    error = Color(0xFFFF898C),
    onError = Color(0xFF68000F),
    errorContainer = Color(0xFF93001A),
    onErrorContainer = Color(0xFFFFDAD9)
)

val LexiHuntShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun LexiHuntTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = LexiHuntTypography,
        shapes = LexiHuntShapes,
        content = content
    )
}
