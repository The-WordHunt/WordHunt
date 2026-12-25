package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Lightweight, zero-recomposition vertical rubber-band spring bounce for scrollable lists.
 *
 * Translates content strictly on the GPU render layer (`graphicsLayer { translationY }`) so
 * scrolling stays 60/120Hz smooth with zero relayout, zero Material stretch-blink, and zero
 * interference with horizontal `HorizontalPager` tab swipes.
 *
 * Automatically becomes a no-op when Android system animations are disabled.
 */
fun Modifier.verticalSpringBounce(
    maxOverscroll: Dp = 76.dp,
    dampingRatio: Float = 0.66f,
    stiffness: Float = 340f
): Modifier = composed {
    val context = LocalContext.current
    val animationsDisabled = remember(context) { isSystemAnimationDisabled(context) }
    if (animationsDisabled) return@composed this

    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val maxPullPx = with(density) { maxOverscroll.toPx() }
    val maxFlingVelocityPx = with(density) { 1250.dp.toPx() }

    // Read strictly inside graphicsLayer draw phase: zero recomposition per frame.
    val renderOffsetPx = remember { mutableFloatStateOf(0f) }
    val snapAnim = remember { Animatable(0f) }
    val activeJob = remember { arrayOfNulls<Job>(1) }

    fun cancelSpring() {
        activeJob[0]?.cancel()
        activeJob[0] = null
    }

    fun applyRubberBand(currentPx: Float, deltaPx: Float): Float {
        val resistance = 1f / (1f + (abs(currentPx) / maxPullPx) * 2.1f)
        return (currentPx + deltaPx * resistance).coerceIn(-maxPullPx, maxPullPx)
    }

    fun settleWithSpring(initialVelocityPx: Float) {
        val start = renderOffsetPx.floatValue
        if (abs(start) < 0.5f && abs(initialVelocityPx) < 40f) {
            renderOffsetPx.floatValue = 0f
            return
        }
        cancelSpring()
        val clampedVelocity = initialVelocityPx.coerceIn(-maxFlingVelocityPx, maxFlingVelocityPx)
        activeJob[0] = scope.launch {
            snapAnim.snapTo(start)
            snapAnim.animateTo(
                targetValue = 0f,
                initialVelocity = clampedVelocity,
                animationSpec = spring(
                    dampingRatio = dampingRatio,
                    stiffness = stiffness
                )
            ) {
                renderOffsetPx.floatValue = value
            }
            renderOffsetPx.floatValue = 0f
        }
    }

    val connection = remember(maxPullPx, maxFlingVelocityPx, dampingRatio, stiffness) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val current = renderOffsetPx.floatValue
                if (source == NestedScrollSource.UserInput && current != 0f && available.y != 0f) {
                    // Pulling back toward rest position: smoothly unwind overscroll before list moves.
                    val pullingBack = (current > 0f && available.y < 0f) ||
                        (current < 0f && available.y > 0f)
                    if (pullingBack) {
                        cancelSpring()
                        val next = current + available.y
                        val consumedY = if ((current > 0f && next <= 0f) || (current < 0f && next >= 0f)) {
                            renderOffsetPx.floatValue = 0f
                            -current
                        } else {
                            renderOffsetPx.floatValue = next
                            available.y
                        }
                        return Offset(0f, consumedY)
                    }
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source == NestedScrollSource.UserInput && abs(available.y) > 0.1f) {
                    cancelSpring()
                    renderOffsetPx.floatValue = applyRubberBand(renderOffsetPx.floatValue, available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                val current = renderOffsetPx.floatValue
                if (abs(current) > 0.5f) {
                    // Released after dragging past edge: spring smoothly back to 0.
                    settleWithSpring(available.y * 0.18f)
                    return Velocity(0f, available.y)
                } else if (abs(available.y) > 220f) {
                    // Momentum fling hit top or bottom edge: continuous elastic catch & return.
                    settleWithSpring(available.y * 0.45f)
                    return Velocity(0f, available.y)
                }
                return Velocity.Zero
            }
        }
    }

    this
        .nestedScroll(connection)
        .graphicsLayer {
            translationY = renderOffsetPx.floatValue
        }
}
