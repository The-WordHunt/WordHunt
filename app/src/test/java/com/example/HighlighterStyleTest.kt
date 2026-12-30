package com.example

import com.example.domain.model.HighlighterColorPreset
import com.example.domain.model.HighlighterPreferences
import com.example.domain.model.ReadingPaperTheme
import com.example.ui.theme.resolveHighlighterStyle
import com.example.ui.theme.resolvePalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HighlighterStyleTest {

    @Test
    fun defaultsUseDistinctVividHintAndRevealerPresets() {
        val def = HighlighterPreferences.DEFAULT
        assertEquals(HighlighterColorPreset.SUN_YELLOW, def.hintColor)
        assertEquals(HighlighterColorPreset.CORAL_PINK, def.revealerColor)
        assertTrue(def.hintColor != def.revealerColor)
        assertTrue(def.hintIntensity >= 0.70f)
        assertTrue(def.revealerIntensity >= 0.85f)
        assertTrue(def.hintContrast >= 0.70f)
        assertTrue(def.revealerContrast >= 0.85f)
    }

    @Test
    fun sanitizedClampsOutOfRangeValuesAndFallsBackInvalidIds() {
        val dirty = HighlighterPreferences(
            hintColorId = "non_existent",
            hintIntensity = -2f,
            hintContrast = 5f,
            revealerColorId = "",
            revealerIntensity = 0.01f,
            revealerContrast = -1f
        )
        val clean = dirty.sanitized()
        assertEquals(HighlighterColorPreset.DEFAULT_HINT.id, clean.hintColorId)
        assertEquals(HighlighterColorPreset.DEFAULT_REVEALER.id, clean.revealerColorId)
        assertEquals(HighlighterPreferences.MIN_HINT_INTENSITY, clean.hintIntensity, 0.0001f)
        assertEquals(1.0f, clean.hintContrast, 0.0001f)
        assertEquals(HighlighterPreferences.MIN_REVEALER_INTENSITY, clean.revealerIntensity, 0.0001f)
        assertEquals(0.0f, clean.revealerContrast, 0.0001f)
    }

    @Test
    fun higherIntensityProducesStrongerFillAlphaOnLightAndDarkThemes() {
        val lightPalette = ReadingPaperTheme.WARM_CREAM.resolvePalette(appDarkTheme = false)
        val darkPalette = ReadingPaperTheme.AMOLED_BLACK.resolvePalette(appDarkTheme = true)

        for (palette in listOf(lightPalette, darkPalette)) {
            val lowHint = resolveHighlighterStyle(
                preset = HighlighterColorPreset.SUN_YELLOW,
                intensity = HighlighterPreferences.MIN_HINT_INTENSITY,
                contrast = 0.5f,
                paperPalette = palette,
                isRevealer = false
            )
            val highHint = resolveHighlighterStyle(
                preset = HighlighterColorPreset.SUN_YELLOW,
                intensity = 1.0f,
                contrast = 0.5f,
                paperPalette = palette,
                isRevealer = false
            )
            assertTrue(highHint.fillColor.alpha > lowHint.fillColor.alpha)

            val lowReveal = resolveHighlighterStyle(
                preset = HighlighterColorPreset.CORAL_PINK,
                intensity = HighlighterPreferences.MIN_REVEALER_INTENSITY,
                contrast = 0.8f,
                paperPalette = palette,
                isRevealer = true
            )
            val highReveal = resolveHighlighterStyle(
                preset = HighlighterColorPreset.CORAL_PINK,
                intensity = 1.0f,
                contrast = 0.8f,
                paperPalette = palette,
                isRevealer = true
            )
            assertTrue(highReveal.fillColor.alpha > lowReveal.fillColor.alpha)
        }
    }

    @Test
    fun contrastControlsBorderWidthAndBoldEmphasis() {
        val palette = ReadingPaperTheme.WARM_CREAM.resolvePalette(appDarkTheme = false)

        val zeroContrastHint = resolveHighlighterStyle(
            preset = HighlighterColorPreset.NEON_MINT,
            intensity = 0.8f,
            contrast = 0.0f,
            paperPalette = palette,
            isRevealer = false
        )
        assertEquals(0f, zeroContrastHint.borderWidthDp, 0.0001f)
        assertFalse(zeroContrastHint.isBoldText)

        val maxContrastHint = resolveHighlighterStyle(
            preset = HighlighterColorPreset.NEON_MINT,
            intensity = 0.8f,
            contrast = 1.0f,
            paperPalette = palette,
            isRevealer = false
        )
        assertTrue(maxContrastHint.borderWidthDp > 0f)
        assertTrue(maxContrastHint.isBoldText)

        val maxContrastReveal = resolveHighlighterStyle(
            preset = HighlighterColorPreset.CORAL_PINK,
            intensity = 0.9f,
            contrast = 1.0f,
            paperPalette = palette,
            isRevealer = true
        )
        assertTrue(maxContrastReveal.borderWidthDp > maxContrastHint.borderWidthDp)
        assertTrue(maxContrastReveal.isBoldText)
    }
}
