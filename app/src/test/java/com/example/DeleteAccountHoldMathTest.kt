package com.example

import com.example.ui.screens.DeleteAccountHoldMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeleteAccountHoldMathTest {

    @Test
    fun progressAndCountdownTrackFiveSecondHoldAccurately() {
        assertEquals(0f, DeleteAccountHoldMath.progressFromElapsedMs(0L), 0.0001f)
        assertEquals(5, DeleteAccountHoldMath.remainingSecondsCeil(0f))

        val half = DeleteAccountHoldMath.progressFromElapsedMs(2_500L)
        assertEquals(0.5f, half, 0.0001f)
        assertEquals(3, DeleteAccountHoldMath.remainingSecondsCeil(half))

        val nearEnd = DeleteAccountHoldMath.progressFromElapsedMs(4_200L)
        assertEquals(1, DeleteAccountHoldMath.remainingSecondsCeil(nearEnd))

        assertEquals(1f, DeleteAccountHoldMath.progressFromElapsedMs(6_500L), 0.0001f)
        assertEquals(0, DeleteAccountHoldMath.remainingSecondsCeil(1f))
    }

    @Test
    fun inflateScaleAndShakeRampSmoothlyDuringHold() {
        assertEquals(1f, DeleteAccountHoldMath.inflateScale(0f), 0.0001f)
        assertTrue(DeleteAccountHoldMath.inflateScale(0.5f) > 1.03f)
        assertEquals(1.08f, DeleteAccountHoldMath.inflateScale(1f), 0.0001f)

        assertEquals(0f, DeleteAccountHoldMath.shakeAmplitudeDp(0f), 0.0001f)
        assertEquals(0f, DeleteAccountHoldMath.shakeAmplitudeDp(0.35f), 0.0001f)
        assertTrue(DeleteAccountHoldMath.shakeAmplitudeDp(0.75f) > 0f)
        assertTrue(
            DeleteAccountHoldMath.shakeAmplitudeDp(1f) >
                DeleteAccountHoldMath.shakeAmplitudeDp(0.75f)
        )
    }

    @Test
    fun computeDustStepPxBoundsParticleCountAcrossResolutions() {
        val phoneStep = DeleteAccountHoldMath.computeDustStepPx(1080, 2400)
        assertTrue(phoneStep >= 8)
        val estimatedCount = (1080 / phoneStep) * (2400 / phoneStep)
        assertTrue(estimatedCount <= DeleteAccountHoldMath.TARGET_MAX_PARTICLES + 150)

        assertEquals(12, DeleteAccountHoldMath.computeDustStepPx(0, 0))
    }
}
