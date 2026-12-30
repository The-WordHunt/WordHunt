package com.example.ui.theme

import androidx.annotation.FontRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.example.R
import com.example.domain.model.HighlighterColorPreset
import com.example.domain.model.HighlighterPreferences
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

        ReadingPaperTheme.PARCHMENT_GOLD -> if (appDarkTheme) {
            ReadingPaperPalette(
                backdrop = Color(0xFF1A140B),
                paperBg = Color(0xFF281F12),
                paperEdge = Color(0xFF473720),
                ink = Color(0xFFF6E7C6),
                mutedInk = Color(0xFFCBB286),
                foundFg = Color(0xFF7BE093),
                wrongFg = Color(0xFFFF8F85),
                hintBg = Color(0xFF523D14),
                gapMarkerFg = Color(0xFFE7BC64),
                isDarkSurface = true
            )
        } else {
            ReadingPaperPalette(
                backdrop = Color(0xFFECDDBB),
                paperBg = Color(0xFFFAF0D4),
                paperEdge = Color(0xFFE1CB96),
                ink = Color(0xFF3E2E14),
                mutedInk = Color(0xFF796039),
                foundFg = Color(0xFF1A7938),
                wrongFg = Color(0xFFC23225),
                hintBg = Color(0xFFF7D97E),
                gapMarkerFg = Color(0xFF9C6B19),
                isDarkSurface = false
            )
        }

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

        ReadingPaperTheme.PEACH_LINEN -> if (appDarkTheme) {
            ReadingPaperPalette(
                backdrop = Color(0xFF1E1310),
                paperBg = Color(0xFF2C1D18),
                paperEdge = Color(0xFF4B322A),
                ink = Color(0xFFF9E6DE),
                mutedInk = Color(0xFFD2A799),
                foundFg = Color(0xFF7AE096),
                wrongFg = Color(0xFFFF8A80),
                hintBg = Color(0xFF4E341B),
                gapMarkerFg = Color(0xFFF0A282),
                isDarkSurface = true
            )
        } else {
            ReadingPaperPalette(
                backdrop = Color(0xFFF2DFD5),
                paperBg = Color(0xFFFFF1E9),
                paperEdge = Color(0xFFEAC8B8),
                ink = Color(0xFF3F231B),
                mutedInk = Color(0xFF82584B),
                foundFg = Color(0xFF18783D),
                wrongFg = Color(0xFFC73225),
                hintBg = Color(0xFFFDE09C),
                gapMarkerFg = Color(0xFFBC5A3A),
                isDarkSurface = false
            )
        }

        ReadingPaperTheme.ROSE_QUARTZ -> if (appDarkTheme) {
            ReadingPaperPalette(
                backdrop = Color(0xFF1D1116),
                paperBg = Color(0xFF2A1920),
                paperEdge = Color(0xFF4A2E3A),
                ink = Color(0xFFF8E5EC),
                mutedInk = Color(0xFFCAA0B0),
                foundFg = Color(0xFF79E09C),
                wrongFg = Color(0xFFFF8B8B),
                hintBg = Color(0xFF4A331C),
                gapMarkerFg = Color(0xFFEB9AB8),
                isDarkSurface = true
            )
        } else {
            ReadingPaperPalette(
                backdrop = Color(0xFFF0DEE5),
                paperBg = Color(0xFFFDF0F5),
                paperEdge = Color(0xFFE6C6D3),
                ink = Color(0xFF3A1F2B),
                mutedInk = Color(0xFF7D5366),
                foundFg = Color(0xFF157A42),
                wrongFg = Color(0xFFC42B3E),
                hintBg = Color(0xFFFCE69C),
                gapMarkerFg = Color(0xFFAD476E),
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

        ReadingPaperTheme.MATCHA_LEAF -> if (appDarkTheme) {
            ReadingPaperPalette(
                backdrop = Color(0xFF14170E),
                paperBg = Color(0xFF1F2416),
                paperEdge = Color(0xFF364026),
                ink = Color(0xFFEBF0DF),
                mutedInk = Color(0xFFAEB895),
                foundFg = Color(0xFF83DE7C),
                wrongFg = Color(0xFFFF8E80),
                hintBg = Color(0xFF443B16),
                gapMarkerFg = Color(0xFFACC771),
                isDarkSurface = true
            )
        } else {
            ReadingPaperPalette(
                backdrop = Color(0xFFE1E5D3),
                paperBg = Color(0xFFF2F5E8),
                paperEdge = Color(0xFFCAD2B2),
                ink = Color(0xFF29301B),
                mutedInk = Color(0xFF5F6B46),
                foundFg = Color(0xFF227528),
                wrongFg = Color(0xFFC43424),
                hintBg = Color(0xFFF7E48E),
                gapMarkerFg = Color(0xFF5F7A22),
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

        ReadingPaperTheme.NEWSPRINT -> if (appDarkTheme) {
            ReadingPaperPalette(
                backdrop = Color(0xFF141516),
                paperBg = Color(0xFF1E2022),
                paperEdge = Color(0xFF363A3E),
                ink = Color(0xFFECEEEF),
                mutedInk = Color(0xFFA5ABB0),
                foundFg = Color(0xFF70DB8D),
                wrongFg = Color(0xFFFF8C82),
                hintBg = Color(0xFF423919),
                gapMarkerFg = Color(0xFF8AB4D8),
                isDarkSurface = true
            )
        } else {
            ReadingPaperPalette(
                backdrop = Color(0xFFE1E3E4),
                paperBg = Color(0xFFF2F3F2),
                paperEdge = Color(0xFFCCCFD1),
                ink = Color(0xFF222528),
                mutedInk = Color(0xFF5D6369),
                foundFg = Color(0xFF17723B),
                wrongFg = Color(0xFFC43125),
                hintBg = Color(0xFFF6E394),
                gapMarkerFg = Color(0xFF3F5F7A),
                isDarkSurface = false
            )
        }

        ReadingPaperTheme.SOLARIZED_SAND -> if (appDarkTheme) {
            ReadingPaperPalette(
                backdrop = Color(0xFF00212B),
                paperBg = Color(0xFF073642),
                paperEdge = Color(0xFF1A4E5C),
                ink = Color(0xFFEBE4D1),
                mutedInk = Color(0xFF93A1A1),
                foundFg = Color(0xFF85D448),
                wrongFg = Color(0xFFFD7C74),
                hintBg = Color(0xFF4D4214),
                gapMarkerFg = Color(0xFF2AA198),
                isDarkSurface = true
            )
        } else {
            ReadingPaperPalette(
                backdrop = Color(0xFFEEE8D5),
                paperBg = Color(0xFFFDF6E3),
                paperEdge = Color(0xFFE1D8BD),
                ink = Color(0xFF2C3E45),
                mutedInk = Color(0xFF657B83),
                foundFg = Color(0xFF3B7F1E),
                wrongFg = Color(0xFFDC322F),
                hintBg = Color(0xFFF6DF8B),
                gapMarkerFg = Color(0xFF268BD2),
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

        ReadingPaperTheme.COFFEE_ROAST -> ReadingPaperPalette(
            backdrop = Color(0xFF120C09),
            paperBg = Color(0xFF1E1510),
            paperEdge = Color(0xFF3B2A21),
            ink = Color(0xFFF3E6DA),
            mutedInk = Color(0xFFC2A792),
            foundFg = Color(0xFF85DF8E),
            wrongFg = Color(0xFFFF8E80),
            hintBg = Color(0xFF4D3816),
            gapMarkerFg = Color(0xFFE2A86F),
            isDarkSurface = true
        )

        ReadingPaperTheme.AMOLED_BLACK -> ReadingPaperPalette(
            backdrop = Color(0xFF000000),
            paperBg = Color(0xFF08080A),
            paperEdge = Color(0xFF26262C),
            ink = Color(0xFFF2F3F5),
            mutedInk = Color(0xFF9EA3AE),
            foundFg = Color(0xFF6BE891),
            wrongFg = Color(0xFFFF8A80),
            hintBg = Color(0xFF3B310F),
            gapMarkerFg = Color(0xFF70B8FF),
            isDarkSurface = true
        )
    }
}

val LexendFontFamily = FontFamily(
    Font(R.font.lexend, FontWeight.Normal),
    Font(R.font.lexend, FontWeight.Medium),
    Font(R.font.lexend, FontWeight.SemiBold),
    Font(R.font.lexend, FontWeight.Bold)
)

val AtkinsonFontFamily = FontFamily(
    Font(R.font.atkinson_hyperlegible, FontWeight.Normal),
    Font(R.font.atkinson_hyperlegible, FontWeight.Medium),
    Font(R.font.atkinson_hyperlegible, FontWeight.SemiBold),
    Font(R.font.atkinson_hyperlegible, FontWeight.Bold)
)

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

val LiterataFontFamily = FontFamily(
    Font(R.font.literata, FontWeight.Normal),
    Font(R.font.literata, FontWeight.Medium),
    Font(R.font.literata, FontWeight.SemiBold),
    Font(R.font.literata, FontWeight.Bold)
)

val MerriweatherFontFamily = FontFamily(
    Font(R.font.merriweather, FontWeight.Normal),
    Font(R.font.merriweather, FontWeight.Medium),
    Font(R.font.merriweather, FontWeight.SemiBold),
    Font(R.font.merriweather, FontWeight.Bold)
)

val CormorantFontFamily = FontFamily(
    Font(R.font.cormorant_garamond, FontWeight.Normal),
    Font(R.font.cormorant_garamond, FontWeight.Medium),
    Font(R.font.cormorant_garamond, FontWeight.SemiBold),
    Font(R.font.cormorant_garamond, FontWeight.Bold)
)

val PlayfairDisplayFontFamily = FontFamily(
    Font(R.font.playfair_display, FontWeight.Normal),
    Font(R.font.playfair_display, FontWeight.Medium),
    Font(R.font.playfair_display, FontWeight.SemiBold),
    Font(R.font.playfair_display, FontWeight.Bold)
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

val SpaceMonoFontFamily = FontFamily(
    Font(R.font.space_mono, FontWeight.Normal),
    Font(R.font.space_mono, FontWeight.Medium),
    Font(R.font.space_mono, FontWeight.SemiBold),
    Font(R.font.space_mono, FontWeight.Bold)
)

val PatrickHandFontFamily = FontFamily(
    Font(R.font.patrick_hand, FontWeight.Normal),
    Font(R.font.patrick_hand, FontWeight.Medium),
    Font(R.font.patrick_hand, FontWeight.SemiBold),
    Font(R.font.patrick_hand, FontWeight.Bold)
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
    ReadingFontOption.LEXEND -> R.font.lexend
    ReadingFontOption.ATKINSON -> R.font.atkinson_hyperlegible
    ReadingFontOption.NUNITO -> R.font.nunito
    ReadingFontOption.DM_SANS -> R.font.dm_sans
    ReadingFontOption.LORA -> R.font.lora
    ReadingFontOption.LITERATA -> R.font.literata
    ReadingFontOption.MERRIWEATHER -> R.font.merriweather
    ReadingFontOption.CORMORANT -> R.font.cormorant_garamond
    ReadingFontOption.PLAYFAIR -> R.font.playfair_display
    ReadingFontOption.JETBRAINS_MONO -> R.font.jetbrains_mono
    ReadingFontOption.SPACE_MONO -> R.font.space_mono
    ReadingFontOption.PATRICK_HAND -> R.font.patrick_hand
    ReadingFontOption.CAVEAT -> R.font.caveat
}

fun ReadingFontOption.toFontFamily(): FontFamily = when (this) {
    ReadingFontOption.JAKARTA -> PlusJakartaSansFontFamily
    ReadingFontOption.LEXEND -> LexendFontFamily
    ReadingFontOption.ATKINSON -> AtkinsonFontFamily
    ReadingFontOption.NUNITO -> NunitoFontFamily
    ReadingFontOption.DM_SANS -> DmSansFontFamily
    ReadingFontOption.LORA -> LoraFontFamily
    ReadingFontOption.LITERATA -> LiterataFontFamily
    ReadingFontOption.MERRIWEATHER -> MerriweatherFontFamily
    ReadingFontOption.CORMORANT -> CormorantFontFamily
    ReadingFontOption.PLAYFAIR -> PlayfairDisplayFontFamily
    ReadingFontOption.JETBRAINS_MONO -> JetBrainsMonoFontFamily
    ReadingFontOption.SPACE_MONO -> SpaceMonoFontFamily
    ReadingFontOption.PATRICK_HAND -> PatrickHandFontFamily
    ReadingFontOption.CAVEAT -> CaveatFontFamily
}

@Immutable
data class ResolvedHighlighterStyle(
    val fillColor: Color,
    val compositedBackground: Color,
    val borderColor: Color,
    val borderWidthDp: Float,
    val textColor: Color,
    val isBoldText: Boolean
)

fun HighlighterColorPreset.swatchColor(isDarkSurface: Boolean): Color =
    Color(if (isDarkSurface) darkFillHex else lightFillHex)

fun HighlighterColorPreset.borderBaseColor(isDarkSurface: Boolean): Color =
    Color(if (isDarkSurface) darkBorderHex else lightBorderHex)

/** Pure Compose HSV (full value) -> RGB conversion for color wheel & sliders. */
fun pureHueColor(hue: Float): Color {
    val h = HighlighterPreferences.normalizeHue(hue)
    val c = 1f
    val x = 1f - kotlin.math.abs(((h / 60f) % 2f) - 1f)
    val (r, g, b) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(r, g, b, 1f)
}

/**
 * Applies classical color theory transforms to a pure hue:
 * 1. Tint (mix toward white)
 * 2. Tone (mix toward neutral gray #808080)
 * 3. Shade (mix toward black)
 */
fun resolveCustomHighlighterColor(
    hue: Float,
    tint: Float,
    tone: Float,
    shade: Float
): Color {
    val safeTint = tint.coerceIn(0f, 1f)
    val safeTone = tone.coerceIn(0f, 1f)
    val safeShade = shade.coerceIn(0f, 1f)
    var mixed = pureHueColor(hue)
    if (safeTint > 0f) mixed = lerp(mixed, Color.White, safeTint)
    if (safeTone > 0f) mixed = lerp(mixed, Color(0xFF808080), safeTone)
    if (safeShade > 0f) mixed = lerp(mixed, Color.Black, safeShade)
    return mixed.copy(alpha = 1f)
}

fun formatColorHex(color: Color): String {
    val r = (color.red.coerceIn(0f, 1f) * 255f).toInt()
    val g = (color.green.coerceIn(0f, 1f) * 255f).toInt()
    val b = (color.blue.coerceIn(0f, 1f) * 255f).toInt()
    return String.format(java.util.Locale.US, "#%02X%02X%02X", r, g, b)
}

/**
 * Resolves a borderless highlighter fill and automatic high-contrast ink color from custom
 * Hue / Tint / Tone / Shade / Intensity sliders over the active reading paper theme.
 */
fun resolveHighlighterStyle(
    hue: Float,
    tint: Float,
    tone: Float,
    shade: Float,
    intensity: Float,
    paperPalette: ReadingPaperPalette,
    isRevealer: Boolean
): ResolvedHighlighterStyle {
    val minIntensity = if (isRevealer) {
        HighlighterPreferences.MIN_REVEALER_INTENSITY
    } else {
        HighlighterPreferences.MIN_HINT_INTENSITY
    }
    val safeIntensity = intensity.coerceIn(minIntensity, 1.0f)
    val baseFill = resolveCustomHighlighterColor(hue, tint, tone, shade)

    val fillAlpha = if (isRevealer) {
        (0.45f + (safeIntensity - HighlighterPreferences.MIN_REVEALER_INTENSITY) /
            (1.0f - HighlighterPreferences.MIN_REVEALER_INTENSITY) * 0.55f)
            .coerceIn(0.45f, 1.0f)
    } else {
        val floor = if (paperPalette.isDarkSurface) 0.28f else 0.24f
        val ceil = if (paperPalette.isDarkSurface) 0.90f else 0.94f
        (floor + (safeIntensity - HighlighterPreferences.MIN_HINT_INTENSITY) /
            (1.0f - HighlighterPreferences.MIN_HINT_INTENSITY) * (ceil - floor))
            .coerceIn(floor, ceil)
    }

    val fillColor = baseFill.copy(alpha = fillAlpha)
    val composited = fillColor.compositeOver(paperPalette.paperBg)
    val textColor = if (composited.luminance() > 0.44f) Color(0xFF10141C) else Color(0xFFFFFFFF)

    return ResolvedHighlighterStyle(
        fillColor = fillColor,
        compositedBackground = composited,
        borderColor = Color.Transparent,
        borderWidthDp = 0f,
        textColor = textColor,
        isBoldText = isRevealer
    )
}

/**
 * Legacy preset overload kept borderless so any remaining callers stay consistent.
 */
fun resolveHighlighterStyle(
    preset: HighlighterColorPreset,
    intensity: Float,
    @Suppress("UNUSED_PARAMETER") contrast: Float = 0f,
    paperPalette: ReadingPaperPalette,
    isRevealer: Boolean
): ResolvedHighlighterStyle {
    val (hue, tint) = HighlighterPreferences.legacyPresetToHueTint(preset)
    return resolveHighlighterStyle(
        hue = hue,
        tint = tint,
        tone = 0f,
        shade = 0f,
        intensity = intensity,
        paperPalette = paperPalette,
        isRevealer = isRevealer
    )
}
