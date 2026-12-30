package com.example

import com.example.domain.model.HighlighterColorPreset
import com.example.domain.model.HighlighterPreferences
import com.example.domain.model.ReadingPaperTheme
import com.example.ui.theme.formatColorHex
import com.example.ui.theme.pureHueColor
import com.example.ui.theme.resolveCustomHighlighterColor
import com.example.ui.theme.resolveHighlighterStyle
import com.example.ui.theme.resolvePalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HighlighterStyleTest {

    @Test
    fun defaultsUseDistinctHueAndZeroToneShade() {
        val def = HighlighterPreferences.DEFAULT
        assertTrue(def.hintHue != def.revealerHue)
        assertEquals(0f, def.hintTone, 0.0001f)
        assertEquals(0f, def.hintShade, 0.0001f)
        assertEquals(0f, def.revealerTone, 0.0001f)
        assertEquals(0f, def.revealerShade, 0.0001f)
        assertTrue(def.hintIntensity >= 0.70f)
        assertTrue(def.revealerIntensity >= 0.85f)
    }

    @Test
    fun sanitizedClampsOutOfRangeValuesAndWrapsHue() {
        val dirty = HighlighterPreferences(
            hintColorId = "non_existent",
            hintHue = -30f,
            hintTint = 2.5f,
            hintTone = -0.4f,
            hintShade = 3.0f,
            hintIntensity = -2f,
            revealerColorId = "",
            revealerHue = 400f,
            revealerTint = -1f,
            revealerTone = 1.5f,
            revealerShade = -0.5f,
            revealerIntensity = 0.01f
        )
        val clean = dirty.sanitized()
        assertEquals(HighlighterColorPreset.DEFAULT_HINT.id, clean.hintColorId)
        assertEquals(HighlighterColorPreset.DEFAULT_REVEALER.id, clean.revealerColorId)
        assertEquals(330f, clean.hintHue, 0.001f)
        assertEquals(1f, clean.hintTint, 0.0001f)
        assertEquals(0f, clean.hintTone, 0.0001f)
        assertEquals(1f, clean.hintShade, 0.0001f)
        assertEquals(HighlighterPreferences.MIN_HINT_INTENSITY, clean.hintIntensity, 0.0001f)
        assertEquals(40f, clean.revealerHue, 0.001f)
        assertEquals(0f, clean.revealerTint, 0.0001f)
        assertEquals(1f, clean.revealerTone, 0.0001f)
        assertEquals(0f, clean.revealerShade, 0.0001f)
        assertEquals(HighlighterPreferences.MIN_REVEALER_INTENSITY, clean.revealerIntensity, 0.0001f)
    }

    @Test
    fun tintToneAndShadeTransformBaseHueProperly() {
        val red = pureHueColor(0f)
        assertEquals("#FF0000", formatColorHex(red))

        val fullTint = resolveCustomHighlighterColor(hue = 120f, tint = 1f, tone = 0f, shade = 0f)
        assertEquals("#FFFFFF", formatColorHex(fullTint))

        val fullTone = resolveCustomHighlighterColor(hue = 240f, tint = 0f, tone = 1f, shade = 0f)
        assertEquals("#808080", formatColorHex(fullTone))

        val fullShade = resolveCustomHighlighterColor(hue = 60f, tint = 0f, tone = 0f, shade = 1f)
        assertEquals("#000000", formatColorHex(fullShade))
    }

    @Test
    fun higherIntensityProducesStrongerFillAlphaOnLightAndDarkThemes() {
        val lightPalette = ReadingPaperTheme.WARM_CREAM.resolvePalette(appDarkTheme = false)
        val darkPalette = ReadingPaperTheme.AMOLED_BLACK.resolvePalette(appDarkTheme = true)

        for (palette in listOf(lightPalette, darkPalette)) {
            val lowHint = resolveHighlighterStyle(
                hue = 48f,
                tint = 0.1f,
                tone = 0f,
                shade = 0f,
                intensity = HighlighterPreferences.MIN_HINT_INTENSITY,
                paperPalette = palette,
                isRevealer = false
            )
            val highHint = resolveHighlighterStyle(
                hue = 48f,
                tint = 0.1f,
                tone = 0f,
                shade = 0f,
                intensity = 1.0f,
                paperPalette = palette,
                isRevealer = false
            )
            assertTrue(highHint.fillColor.alpha > lowHint.fillColor.alpha)

            val lowReveal = resolveHighlighterStyle(
                hue = 342f,
                tint = 0.14f,
                tone = 0f,
                shade = 0f,
                intensity = HighlighterPreferences.MIN_REVEALER_INTENSITY,
                paperPalette = palette,
                isRevealer = true
            )
            val highReveal = resolveHighlighterStyle(
                hue = 342f,
                tint = 0.14f,
                tone = 0f,
                shade = 0f,
                intensity = 1.0f,
                paperPalette = palette,
                isRevealer = true
            )
            assertTrue(highReveal.fillColor.alpha > lowReveal.fillColor.alpha)
        }
    }

    @Test
    fun highlighterAlwaysRemainsBorderlessAndAutoPicksReadableText() {
        val palette = ReadingPaperTheme.WARM_CREAM.resolvePalette(appDarkTheme = false)

        val lightHint = resolveHighlighterStyle(
            hue = 60f,
            tint = 0.4f,
            tone = 0f,
            shade = 0f,
            intensity = 1.0f,
            paperPalette = palette,
            isRevealer = false
        )
        assertEquals(0f, lightHint.borderWidthDp, 0.0001f)
        assertFalse(lightHint.isBoldText)

        val darkReveal = resolveHighlighterStyle(
            hue = 240f,
            tint = 0f,
            tone = 0f,
            shade = 0.8f,
            intensity = 1.0f,
            paperPalette = palette,
            isRevealer = true
        )
        assertEquals(0f, darkReveal.borderWidthDp, 0.0001f)
        assertTrue(darkReveal.isBoldText)
        assertTrue(darkReveal.textColor.red > 0.9f && darkReveal.textColor.green > 0.9f && darkReveal.textColor.blue > 0.9f)

        val legacy = resolveHighlighterStyle(
            preset = HighlighterColorPreset.NEON_MINT,
            intensity = 0.9f,
            contrast = 1.0f,
            paperPalette = palette,
            isRevealer = false
        )
        assertEquals(0f, legacy.borderWidthDp, 0.0001f)
    }
}
