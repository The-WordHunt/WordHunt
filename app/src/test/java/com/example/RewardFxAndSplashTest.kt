package com.example

import com.example.ui.components.ConfettiIntensity
import com.example.ui.components.RewardFxMath
import com.example.ui.components.SplashTimeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.min

class RewardFxAndSplashTest {

    @Test
    fun confettiCounts_areOrderedAndCapped() {
        val subtle = RewardFxMath.confettiCountFor(ConfettiIntensity.SUBTLE)
        val standard = RewardFxMath.confettiCountFor(ConfettiIntensity.STANDARD)
        val grand = RewardFxMath.confettiCountFor(ConfettiIntensity.GRAND)

        assertTrue(subtle > 0)
        assertTrue(standard > subtle)
        assertTrue(grand > standard)
        assertTrue(grand <= RewardFxMath.MAX_CONFETTI_PARTICLES)
    }

    @Test
    fun flySpriteCounts_handleZeroTypicalAndMaxCaps() {
        assertEquals(0, RewardFxMath.flySpriteCountFor(0))
        assertEquals(0, RewardFxMath.flySpriteCountFor(-15))
        assertEquals(3, RewardFxMath.flySpriteCountFor(1))
        assertTrue(RewardFxMath.flySpriteCountFor(20) in 5..8)
        assertTrue(RewardFxMath.flySpriteCountFor(50) in 5..8)
        assertTrue(RewardFxMath.flySpriteCountFor(500) in 5..8)
        assertEquals(4, RewardFxMath.flySpriteCountFor(100, maxCount = 4))
        assertTrue(RewardFxMath.flySpriteCountFor(10_000, maxCount = 99) <= RewardFxMath.MAX_FLYING_SPRITES)
    }

    @Test
    fun burstSpriteCounts_handleZeroTypicalAndMaxCaps() {
        assertEquals(0, RewardFxMath.burstSpriteCountFor(0))
        assertEquals(0, RewardFxMath.burstSpriteCountFor(-10))
        assertEquals(4, RewardFxMath.burstSpriteCountFor(1))
        assertEquals(6, RewardFxMath.burstSpriteCountFor(5))
        assertEquals(8, RewardFxMath.burstSpriteCountFor(10))
        assertEquals(10, RewardFxMath.burstSpriteCountFor(20))
        assertEquals(5, RewardFxMath.burstSpriteCountFor(100, maxCount = 5))
        assertTrue(RewardFxMath.burstSpriteCountFor(10_000, maxCount = 99) <= RewardFxMath.MAX_BURST_SPRITES)
    }

    @Test
    fun victoryConfettiConfig_matchesAllGameOutcomes() {
        val bestKept = RewardFxMath.victoryConfettiConfig(
            isLevels = true,
            isBestKept = true,
            isPerfect = true,
            unlockedNewBatch = false
        )
        assertEquals(ConfettiIntensity.SUBTLE, bestKept.intensity)
        assertFalse(bestKept.goldenTint)
        assertFalse(bestKept.doubleBurst)

        val perfect = RewardFxMath.victoryConfettiConfig(
            isLevels = true,
            isBestKept = false,
            isPerfect = true,
            unlockedNewBatch = false
        )
        assertEquals(ConfettiIntensity.GRAND, perfect.intensity)
        assertTrue(perfect.goldenTint)
        assertTrue(perfect.doubleBurst)

        val batchUnlock = RewardFxMath.victoryConfettiConfig(
            isLevels = true,
            isBestKept = false,
            isPerfect = false,
            unlockedNewBatch = true
        )
        assertEquals(ConfettiIntensity.GRAND, batchUnlock.intensity)
        assertTrue(batchUnlock.goldenTint)
        assertTrue(batchUnlock.doubleBurst)

        val customPlayground = RewardFxMath.victoryConfettiConfig(
            isLevels = false,
            isBestKept = false,
            isPerfect = false,
            unlockedNewBatch = false,
            isCustomPlayground = true
        )
        assertEquals(ConfettiIntensity.SUBTLE, customPlayground.intensity)
        assertFalse(customPlayground.goldenTint)
        assertFalse(customPlayground.doubleBurst)

        val normalClear = RewardFxMath.victoryConfettiConfig(
            isLevels = true,
            isBestKept = false,
            isPerfect = false,
            unlockedNewBatch = false
        )
        assertEquals(ConfettiIntensity.STANDARD, normalClear.intensity)
        assertFalse(normalClear.goldenTint)
        assertFalse(normalClear.doubleBurst)

        val huntWin = RewardFxMath.victoryConfettiConfig(
            isLevels = false,
            isBestKept = false,
            isPerfect = false,
            unlockedNewBatch = false
        )
        assertEquals(ConfettiIntensity.STANDARD, huntWin.intensity)
        assertFalse(huntWin.goldenTint)
        assertFalse(huntWin.doubleBurst)
    }

    @Test
    fun quadraticBezierAndControlPoint_respectEndpointsAndArcLift() {
        val sx = 540f
        val sy = 1200f
        val ex = 920f
        val ey = 140f
        val lateral = -80f
        val lift = 120f

        val (cpx, cpy) = RewardFxMath.computeArcControlPoint(sx, sy, ex, ey, lateral, lift)
        assertEquals((sx + ex) * 0.5f + lateral, cpx, 0.001f)
        assertEquals(min(sy, ey) - lift, cpy, 0.001f)

        val atNeg = RewardFxMath.quadraticBezierPoint(sx, sy, cpx, cpy, ex, ey, -0.5f)
        val atZero = RewardFxMath.quadraticBezierPoint(sx, sy, cpx, cpy, ex, ey, 0f)
        val atHalf = RewardFxMath.quadraticBezierPoint(sx, sy, cpx, cpy, ex, ey, 0.5f)
        val atOne = RewardFxMath.quadraticBezierPoint(sx, sy, cpx, cpy, ex, ey, 1f)
        val atOver = RewardFxMath.quadraticBezierPoint(sx, sy, cpx, cpy, ex, ey, 1.5f)

        assertEquals(sx, atNeg.first, 0.001f)
        assertEquals(sy, atNeg.second, 0.001f)
        assertEquals(sx, atZero.first, 0.001f)
        assertEquals(sy, atZero.second, 0.001f)
        assertEquals(ex, atOne.first, 0.001f)
        assertEquals(ey, atOne.second, 0.001f)
        assertEquals(ex, atOver.first, 0.001f)
        assertEquals(ey, atOver.second, 0.001f)

        // Exact quadratic midpoint formula: 0.25*P0 + 0.5*CP + 0.25*P1
        assertEquals(0.25f * sx + 0.5f * cpx + 0.25f * ex, atHalf.first, 0.001f)
        assertEquals(0.25f * sy + 0.5f * cpy + 0.25f * ey, atHalf.second, 0.001f)
    }

    @Test
    fun easingCurves_clampAndHitExpectedEndpoints() {
        assertEquals(0f, RewardFxMath.clampUnit(-2f), 0.0001f)
        assertEquals(0.4f, RewardFxMath.clampUnit(0.4f), 0.0001f)
        assertEquals(1f, RewardFxMath.clampUnit(5f), 0.0001f)

        assertEquals(0f, RewardFxMath.easeOutCubic(-0.1f), 0.0001f)
        assertEquals(1f, RewardFxMath.easeOutCubic(1.2f), 0.0001f)
        assertTrue(RewardFxMath.easeOutCubic(0.5f) > 0.5f)

        assertEquals(0f, RewardFxMath.easeInOutCubic(-0.2f), 0.0001f)
        assertEquals(0.5f, RewardFxMath.easeInOutCubic(0.5f), 0.0001f)
        assertEquals(1f, RewardFxMath.easeInOutCubic(1.5f), 0.0001f)

        assertEquals(0f, RewardFxMath.easeOutBack(0f), 0.001f)
        assertEquals(1f, RewardFxMath.easeOutBack(1f), 0.001f)
        assertTrue(RewardFxMath.easeOutBack(0.75f) > 1f)
    }

    @Test
    fun interpolateCountUp_handlesEndpointsUpDownAndEqual() {
        assertEquals(100, RewardFxMath.interpolateCountUp(100, 150, -0.3f))
        assertEquals(100, RewardFxMath.interpolateCountUp(100, 150, 0f))
        assertEquals(125, RewardFxMath.interpolateCountUp(100, 150, 0.5f))
        assertEquals(150, RewardFxMath.interpolateCountUp(100, 150, 1f))
        assertEquals(150, RewardFxMath.interpolateCountUp(100, 150, 2f))

        var prevUp = 120
        var prevDown = 1500
        for (step in 0..20) {
            val t = step / 20f
            val up = RewardFxMath.interpolateCountUp(120, 170, t)
            val down = RewardFxMath.interpolateCountUp(1500, 500, t)
            assertTrue("Count-up regressed at t=$t: $up < $prevUp", up >= prevUp)
            assertTrue("Count-down increased at t=$t: $down > $prevDown", down <= prevDown)
            prevUp = up
            prevDown = down
        }

        assertEquals(42, RewardFxMath.interpolateCountUp(42, 42, 0.65f))
    }

    @Test
    fun starAndMasteryTimings_areProperlyOrdered() {
        assertTrue(RewardFxMath.STAR_POP_INITIAL_DELAY_MS >= 0L)
        assertTrue(RewardFxMath.STAR_POP_STAGGER_MS > 0L)
        val lastStarStartMs =
            RewardFxMath.STAR_POP_INITIAL_DELAY_MS + 4 * RewardFxMath.STAR_POP_STAGGER_MS
        assertTrue(lastStarStartMs < RewardFxMath.MASTERY_BADGE_DELAY_MS)
    }

    @Test
    fun splashTimeline_isSnappyOrderedAndClamped() {
        assertEquals(1180L, SplashTimeline.TOTAL_DURATION_MS)
        assertEquals(11, SplashTimeline.TILE_COUNT)
        assertEquals(0L, SplashTimeline.BOX_POP_START_MS)
        assertTrue(SplashTimeline.BOX_POP_END_MS > SplashTimeline.BOX_POP_START_MS)
        assertTrue(SplashTimeline.TILES_START_MS < SplashTimeline.BOX_POP_END_MS)

        // All 11 tiles stagger monotonically and settle before exit begins.
        var prevStart = -1L
        for (idx in 0 until SplashTimeline.TILE_COUNT) {
            val start = SplashTimeline.tileStartMs(idx)
            val end = SplashTimeline.tileEndMs(idx)
            assertTrue(start > prevStart)
            assertTrue(end > start)
            assertTrue(end <= SplashTimeline.EXIT_START_MS)
            prevStart = start
        }
        // Out-of-range indices clamp safely.
        assertEquals(SplashTimeline.tileStartMs(0), SplashTimeline.tileStartMs(-5))
        assertEquals(
            SplashTimeline.tileStartMs(SplashTimeline.TILE_COUNT - 1),
            SplashTimeline.tileStartMs(99)
        )

        // Glass swoop, shimmer, sparkle, and title all complete prior to exit fade.
        assertTrue(SplashTimeline.GLASS_START_MS < SplashTimeline.GLASS_END_MS)
        assertTrue(SplashTimeline.SHIMMER_START_MS >= SplashTimeline.GLASS_START_MS)
        assertTrue(SplashTimeline.SHIMMER_END_MS <= SplashTimeline.EXIT_START_MS)
        assertTrue(SplashTimeline.SPARKLE_END_MS <= SplashTimeline.EXIT_START_MS)
        assertTrue(SplashTimeline.TITLE_END_MS <= SplashTimeline.EXIT_START_MS)
        assertEquals(SplashTimeline.TOTAL_DURATION_MS, SplashTimeline.EXIT_END_MS)
        assertTrue(SplashTimeline.EXIT_START_MS < SplashTimeline.EXIT_END_MS)

        // Progress clamping & degenerate window handling.
        assertEquals(0f, SplashTimeline.progress(50f, 100L, 200L), 0.0001f)
        assertEquals(0.5f, SplashTimeline.progress(150f, 100L, 200L), 0.0001f)
        assertEquals(1f, SplashTimeline.progress(250f, 100L, 200L), 0.0001f)
        assertEquals(0f, SplashTimeline.progress(90f, 100L, 100L), 0.0001f)
        assertEquals(1f, SplashTimeline.progress(100f, 100L, 100L), 0.0001f)
    }
}
