package com.example.ui.theme

import androidx.annotation.FontRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.example.R
import com.example.domain.model.ReadingFontOption
import com.example.domain.model.ReadingPaperTheme

@Immutable
data class ReadingPaperPalette(
    val backdrop: Color,
    val paperBg: Color,
    val paperEdge: Color,
    val ink: Color,
    val mutedInk: Color,
    val foundFg: Color,
    val wrongFg: Color,
    val hintBg: Color,
    val gapMarkerFg: Color,
    val isDarkSurface: Boolean
)

fun ReadingPaperTheme.resolvePalette(appDarkTheme: Boolean): ReadingPaperPalette {
    return when (this) {
        ReadingPaperTheme.WARM_CREAM -> ReadingPaperPalette(
            backdrop = ClaySoftTray,
            paperBg = ReadingPaperWarm,
            paperEdge = ReadingPaperEdge,
            ink = ReadingCharcoalInk,
            mutedInk = ClayMutedInk,
            foundFg = if (appDarkTheme) ClayGreen else ClayGreenLip,
            wrongFg = ClayRed,
            hintBg = ClayYellowContainer,
            gapMarkerFg = ClayBlue.copy(alpha = if (appDarkTheme) 0.90f else 0.78f),
            isDarkSurface = appDarkTheme
        )

        ReadingPaperTheme.VINTAGE_SEPIA -> if (appDarkTheme) {
            ReadingPaperPalette(
                backdrop = Color(0xFF17120D),
                paperBg = Color(0xFF241C14),
                paperEdge = Color(0xFF3E3022),
                ink = Color(0xFFF0E3CE),
                mutedInk = Color(0xFFC2AE91),
                foundFg = Color(0xFF7CD992),
                wrongFg = Color(0xFFFF8A80),
                hintBg = Color(0xFF4A3818),
                gapMarkerFg = Color(0xFFE0B46C),
                isDarkSurface = true
            )
        } else {
            ReadingPaperPalette(
                backdrop = Color(0xFFE9DEC7),
                paperBg = Color(0xFFF7ECD6),
                paperEdge = Color(0xFFDECBA7),
                ink = Color(0xFF3B2C1C),
                mutedInk = Color(0xFF755D43),
                foundFg = Color(0xFF1A7A3A),
                wrongFg = Color(0xFFC23225),
                hintBg = Color(0xFFF5DB8E),
                gapMarkerFg = Color(0xFF8C6226),
                isDarkSurface = false
            )
        }

        ReadingPaperTheme.SAGE_MINT -> if (appDarkTheme) {
            ReadingPaperPalette(
                backdrop = Color(0xFF0E1813),
                paperBg = Color(0xFF15241D),
                paperEdge = Color(0xFF284235),
                ink = Color(0xFFE4F2E9),
                mutedInk = Color(0xFF9AC0AA),
                foundFg = Color(0xFF69E28D),
                wrongFg = Color(0xFFFF8F85),
                hintBg = Color(0xFF3C3315),
                gapMarkerFg = Color(0xFF74C99A),
                isDarkSurface = true
            )
        } else {
            ReadingPaperPalette(
                backdrop = Color(0xFFDAE9DE),
                paperBg = Color(0xFFEDF7F0),
                paperEdge = Color(0xFFC1DCC8),
                ink = Color(0xFF183022),
                mutedInk = Color(0xFF4A6E59),
                foundFg = Color(0xFF0E6F32),
                wrongFg = Color(0xFFCC3326),
                hintBg = Color(0xFFFBE79A),
                gapMarkerFg = Color(0xFF2D7A55),
                isDarkSurface = false
            )
        }

        ReadingPaperTheme.SOFT_LAVENDER -> if (appDarkTheme) {
            ReadingPaperPalette(
                backdrop = Color(0xFF14101E),
                paperBg = Color(0xFF1E172C),
                paperEdge = Color(0xFF382D52),
                ink = Color(0xFFEEE8FA),
                mutedInk = Color(0xFFB3A2D4),
                foundFg = Color(0xFF7AE3A0),
                wrongFg = Color(0xFFFF9088),
                hintBg = Color(0xFF453618),
                gapMarkerFg = Color(0xFFB698F5),
                isDarkSurface = true
            )
        } else {
            ReadingPaperPalette(
                backdrop = Color(0xFFE5DDF2),
                paperBg = Color(0xFFF4EEFB),
                paperEdge = Color(0xFFD5C7EA),
                ink = Color(0xFF281D3B),
                mutedInk = Color(0xFF645282),
                foundFg = Color(0xFF1B7B42),
                wrongFg = Color(0xFFC93026),
                hintBg = Color(0xFFFCE69C),
                gapMarkerFg = Color(0xFF6D49B8),
                isDarkSurface = false
            )
        }

        ReadingPaperTheme.SKY_BREEZE -> if (appDarkTheme) {
            ReadingPaperPalette(
                backdrop = Color(0xFF0D1626),
                paperBg = Color(0xFF142138),
                paperEdge = Color(0xFF273D63),
                ink = Color(0xFFE6F0FF),
                mutedInk = Color(0xFF96B2DF),
                foundFg = Color(0xFF6CE090),
                wrongFg = Color(0xFFFF9188),
                hintBg = Color(0xFF423615),
                gapMarkerFg = Color(0xFF79B2FF),
                isDarkSurface = true
            )
        } else {
            ReadingPaperPalette(
                backdrop = Color(0xFFDBE8F8),
                paperBg = Color(0xFFEDF4FF),
                paperEdge = Color(0xFFC2D7F4),
                ink = Color(0xFF14253D),
                mutedInk = Color(0xFF4A648C),
                foundFg = Color(0xFF127A3C),
                wrongFg = Color(0xFFC93224),
                hintBg = Color(0xFFFDE69B),
                gapMarkerFg = Color(0xFF2B67C9),
                isDarkSurface = false
            )
        }

        ReadingPaperTheme.MIDNIGHT_INK -> ReadingPaperPalette(
            backdrop = Color(0xFF0B0F17),
            paperBg = Color(0xFF141B29),
            paperEdge = Color(0xFF28344B),
            ink = Color(0xFFE9EFFA),
            mutedInk = Color(0xFF96A7C2),
            foundFg = Color(0xFF6FE08F),
            wrongFg = Color(0xFFFF8C82),
            hintBg = Color(0xFF443614),
            gapMarkerFg = Color(0xFF7AB2FF),
            isDarkSurface = true
        )
    }
}

val DmSansFontFamily = FontFamily(
    Font(R.font.dm_sans, FontWeight.Normal),
    Font(R.font.dm_sans, FontWeight.Medium),
    Font(R.font.dm_sans, FontWeight.SemiBold),
    Font(R.font.dm_sans, FontWeight.Bold)
)

val LoraFontFamily = FontFamily(
    Font(R.font.lora, FontWeight.Normal),
    Font(R.font.lora, FontWeight.Medium),
    Font(R.font.lora, FontWeight.SemiBold),
    Font(R.font.lora, FontWeight.Bold)
)

val MerriweatherFontFamily = FontFamily(
    Font(R.font.merriweather, FontWeight.Normal),
    Font(R.font.merriweather, FontWeight.Medium),
    Font(R.font.merriweather, FontWeight.SemiBold),
    Font(R.font.merriweather, FontWeight.Bold)
)

val PlayfairDisplayFontFamily = FontFamily(
    Font(R.font.playfair_display, FontWeight.Normal),
    Font(R.font.playfair_display, FontWeight.Medium),
    Font(R.font.playfair_display, FontWeight.SemiBold),
    Font(R.font.playfair_display, FontWeight.Bold)
)

val CaveatFontFamily = FontFamily(
    Font(R.font.caveat, FontWeight.Normal),
    Font(R.font.caveat, FontWeight.Medium),
    Font(R.font.caveat, FontWeight.SemiBold),
    Font(R.font.caveat, FontWeight.Bold)
)

@FontRes
fun ReadingFontOption.fontResId(): Int = when (this) {
    ReadingFontOption.JAKARTA -> R.font.plus_jakarta_sans
    ReadingFontOption.NUNITO -> R.font.nunito
    ReadingFontOption.DM_SANS -> R.font.dm_sans
    ReadingFontOption.LORA -> R.font.lora
    ReadingFontOption.MERRIWEATHER -> R.font.merriweather
    ReadingFontOption.PLAYFAIR -> R.font.playfair_display
    ReadingFontOption.CAVEAT -> R.font.caveat
}

fun ReadingFontOption.toFontFamily(): FontFamily = when (this) {
    ReadingFontOption.JAKARTA -> PlusJakartaSansFontFamily
    ReadingFontOption.NUNITO -> NunitoFontFamily
    ReadingFontOption.DM_SANS -> DmSansFontFamily
    ReadingFontOption.LORA -> LoraFontFamily
    ReadingFontOption.MERRIWEATHER -> MerriweatherFontFamily
    ReadingFontOption.PLAYFAIR -> PlayfairDisplayFontFamily
    ReadingFontOption.CAVEAT -> CaveatFontFamily
}
