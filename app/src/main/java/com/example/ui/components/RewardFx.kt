package com.example.ui.components

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import com.example.R
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayGreen
import com.example.ui.theme.ClayRed
import com.example.ui.theme.ClayYellow
import com.example.ui.theme.ClayYellowTop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure-Kotlin math, timing, and budget helpers for the Reward FX engine.
 * Kept Android-free so pure JVM unit tests can validate every curve and bound.
 */
object RewardFxMath {
    const val MAX_CONFETTI_PARTICLES = 96
    const val MAX_FLYING_SPRITES = 24
    const val MAX_BURST_SPRITES = 24
    const val MIN_FRAME_DT_SECONDS = 0f
    const val MAX_FRAME_DT_SECONDS = 0.05f
    const val STAR_POP_INITIAL_DELAY_MS = 180L
    const val STAR_POP_STAGGER_MS = 115L
    const val MASTERY_BADGE_DELAY_MS = 740L

    data class VictoryConfettiConfig(
        val intensity: ConfettiIntensity,
        val goldenTint: Boolean,
        val doubleBurst: Boolean
    )

    fun victoryConfettiConfig(
        isLevels: Boolean,
        isBestKept: Boolean,
        isPerfect: Boolean,
        unlockedNewBatch: Boolean,
        isCustomPlayground: Boolean = false
    ): VictoryConfettiConfig {
        return when {
            isLevels && isBestKept -> VictoryConfettiConfig(
                intensity = ConfettiIntensity.SUBTLE,
                goldenTint = false,
                doubleBurst = false
            )
            isLevels && (isPerfect || unlockedNewBatch) -> VictoryConfettiConfig(
                intensity = ConfettiIntensity.GRAND,
                goldenTint = true,
                doubleBurst = true
            )
            isCustomPlayground -> VictoryConfettiConfig(
                intensity = ConfettiIntensity.SUBTLE,
                goldenTint = false,
                doubleBurst = false
            )
            else -> VictoryConfettiConfig(
                intensity = ConfettiIntensity.STANDARD,
                goldenTint = false,
                doubleBurst = false
            )
        }
    }

    fun confettiCountFor(intensity: ConfettiIntensity): Int = when (intensity) {
        ConfettiIntensity.SUBTLE -> 18
        ConfettiIntensity.STANDARD -> 48
        ConfettiIntensity.GRAND -> 84
    }.coerceAtMost(MAX_CONFETTI_PARTICLES)

    fun flySpriteCountFor(amount: Int, maxCount: Int = 8): Int {
        if (amount <= 0) return 0
        val safeMax = maxCount.coerceIn(1, MAX_FLYING_SPRITES)
        return when {
            amount == 1 -> min(3, safeMax)
            amount <= 3 -> min(amount + 2, safeMax)
            amount <= 20 -> min(5, safeMax)
            amount <= 40 -> min(6, safeMax)
            amount <= 80 -> min(7, safeMax)
            else -> safeMax
        }
    }

    fun burstSpriteCountFor(amount: Int, maxCount: Int = 10): Int {
        if (amount <= 0) return 0
        val safeMax = maxCount.coerceIn(1, MAX_BURST_SPRITES)
        return when {
            amount == 1 -> min(4, safeMax)
            amount <= 5 -> min(6, safeMax)
            amount <= 15 -> min(8, safeMax)
            else -> safeMax
        }
    }

    fun clampUnit(t: Float): Float = t.coerceIn(0f, 1f)

    fun easeOutCubic(t: Float): Float {
        val u = clampUnit(t)
        val inv = 1f - u
        return 1f - inv * inv * inv
    }

    fun easeInOutCubic(t: Float): Float {
        val u = clampUnit(t)
        return if (u < 0.5f) {
            4f * u * u * u
        } else {
            val inv = -2f * u + 2f
            1f - (inv * inv * inv) / 2f
        }
    }

    fun easeOutBack(t: Float, overshoot: Float = 1.70158f): Float {
        val u = clampUnit(t) - 1f
        return 1f + (overshoot + 1f) * u * u * u + overshoot * u * u
    }

    fun interpolateCountUp(from: Int, to: Int, progress: Float): Int {
        val t = clampUnit(progress)
        if (t <= 0f) return from
        if (t >= 1f) return to
        return (from + (to - from) * t).roundToInt()
    }

    fun computeArcControlPoint(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        lateralOffsetPx: Float,
        liftPx: Float
    ): Pair<Float, Float> {
        val midX = (startX + endX) * 0.5f + lateralOffsetPx
        val midY = min(startY, endY) - liftPx
        return midX to midY
    }

    fun quadraticBezierPoint(
        p0x: Float,
        p0y: Float,
        cpx: Float,
        cpy: Float,
        p1x: Float,
        p1y: Float,
        t: Float
    ): Pair<Float, Float> {
        val u = clampUnit(t)
        val inv = 1f - u
        val x = inv * inv * p0x + 2f * inv * u * cpx + u * u * p1x
        val y = inv * inv * p0y + 2f * inv * u * cpy + u * u * p1y
        return x to y
    }
}

enum class ConfettiIntensity {
    SUBTLE,
    STANDARD,
    GRAND
}

enum class RewardCurrencyType {
    COIN,
    DIAMOND
}

data class BalanceCountUpRequest(
    val id: Long,
    val fromAmount: Int,
    val targetAmount: Int
)

/**
 * Typed FX events supported by [RewardFxController].
 * Phase 1 renders [BurstConfetti] and [FlyCurrency]; Phase 2 hooks
 * ([ClaimShowcase], [BadgeUnlock], [SpendTick]) are ready to plug in with a single call.
 */
sealed interface RewardFxEvent {
    data class BurstConfetti(
        val originX: Float? = null,
        val originY: Float? = null,
        val intensity: ConfettiIntensity = ConfettiIntensity.STANDARD,
        val goldenTint: Boolean = false
    ) : RewardFxEvent

    data class FlyCurrency(
        val type: RewardCurrencyType,
        val amount: Int,
        val startX: Float? = null,
        val startY: Float? = null,
        val endX: Float? = null,
        val endY: Float? = null,
        val spriteCount: Int = RewardFxMath.flySpriteCountFor(amount),
        val onSpriteArrived: (() -> Unit)? = null,
        val onComplete: (() -> Unit)? = null
    ) : RewardFxEvent

    data class BurstCurrency(
        val type: RewardCurrencyType,
        val amount: Int,
        val originInWindow: Offset? = null,
        val originX: Float? = null,
        val originY: Float? = null,
        val spriteCount: Int = RewardFxMath.burstSpriteCountFor(amount),
        val withSparkles: Boolean = true,
        val onComplete: (() -> Unit)? = null
    ) : RewardFxEvent

    data class ClaimShowcase(
        val title: String,
        val subtitle: String = "",
        val iconKey: String = "gift",
        val onComplete: (() -> Unit)? = null
    ) : RewardFxEvent

    data class BadgeUnlock(
        val badgeId: String,
        val label: String,
        val onComplete: (() -> Unit)? = null
    ) : RewardFxEvent

    data class SpendTick(
        val type: RewardCurrencyType,
        val amount: Int,
        val onPulse: (() -> Unit)? = null
    ) : RewardFxEvent
}

internal enum class ConfettiShape {
    RIBBON,
    DOT,
    DIAMOND
}

internal class ConfettiParticle {
    var active = false
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
    var gravity = 0f
    var drag = 0.985f
    var sizeW = 0f
    var sizeH = 0f
    var rotationDeg = 0f
    var rotationSpeed = 0f
    var wobblePhase = 0f
    var wobbleFreq = 0f
    var wobbleAmp = 0f
    var ageSec = 0f
    var lifeSec = 1f
    var color: Color = ClayYellow
    var shape: ConfettiShape = ConfettiShape.RIBBON
}

internal class FlyingCurrencySprite {
    var active = false
    var type: RewardCurrencyType = RewardCurrencyType.COIN
    var startX = 0f
    var startY = 0f
    var controlX = 0f
    var controlY = 0f
    var endX = 0f
    var endY = 0f
    var delaySec = 0f
    var elapsedSec = 0f
    var durationSec = 0.56f
    var baseSizePx = 44f
    var spinSpeedDeg = 0f
    var isFinalOfBurst = false
    var onArrived: (() -> Unit)? = null
    var onBurstComplete: (() -> Unit)? = null
}

internal class CurrencyBurstParticle {
    var active = false
    var type: RewardCurrencyType = RewardCurrencyType.COIN
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
    var gravity = 0f
    var drag = 0.96f
    var rotationDeg = 0f
    var rotationSpeed = 0f
    var ageSec = 0f
    var lifeSec = 0.9f
    var baseSizePx = 30f
    var isFinalOfBurst = false
    var onBurstComplete: (() -> Unit)? = null
}

private val StandardConfettiPalette = arrayOf(
    ClayBlue,
    ClayYellow,
    ClayGreen,
    ClayRed,
    Color(0xFFFF8A65), // Warm clay coral
    Color(0xFF7CB4FF), // Light sky blue
    Color(0xFF58C776)  // Bright mint green
)

private val GoldenConfettiPalette = arrayOf(
    ClayYellow,
    ClayYellowTop,
    Color(0xFFFFF2A6), // Pale gold glint
    Color(0xFFFFB74D), // Warm amber
    ClayBlue,
    Color(0xFFFF8A65), // Clay coral accent
    ClayGreen
)

private val CoinSparklePalette = arrayOf(
    ClayYellow,
    ClayYellowTop,
    Color(0xFFFFF2A6),
    Color(0xFFFFB74D),
    Color(0xFFFFE082)
)

private val DiamondSparklePalette = arrayOf(
    ClayBlue,
    Color(0xFF7CB4FF),
    Color(0xFFB3E5FC),
    Color(0xFFE1F5FE),
    ClayGreen
)

fun isSystemAnimationDisabled(context: Context): Boolean {
    return runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) <= 0.001f
    }.getOrDefault(false)
}

/**
 * Lightweight, allocation-free-while-running controller for global celebration & reward FX.
 *
 * All frame ticks mutate pre-allocated arrays and increment a draw-phase-only [frameTick]
 * counter so active bursts cause zero per-frame recomposition and consume 0% CPU when idle.
 */
@Stable
class RewardFxController internal constructor(
    private val context: Context?,
    private val scope: CoroutineScope?,
    private val densityScale: Float = 1f,
    private val isNoOp: Boolean = false
) {
    private val random = Random(System.nanoTime())
    internal val confettiPool = Array(RewardFxMath.MAX_CONFETTI_PARTICLES) { ConfettiParticle() }
    internal val flyPool = Array(RewardFxMath.MAX_FLYING_SPRITES) { FlyingCurrencySprite() }
    internal val burstPool = Array(RewardFxMath.MAX_BURST_SPRITES) { CurrencyBurstParticle() }

    private var hostOriginInWindow: Offset = Offset.Zero
    private var hostWidthPx: Float = 0f
    private var hostHeightPx: Float = 0f

    private var coinAnchorInWindow: Offset? = null
    private var diamondAnchorInWindow: Offset? = null

    private var pendingArrivalCoins: Int = 0
    private var pendingArrivalDiamonds: Int = 0
    private var nextCountUpId: Long = 1L

    var coinCountUpRequest by mutableStateOf<BalanceCountUpRequest?>(null)
        private set
    var diamondCountUpRequest by mutableStateOf<BalanceCountUpRequest?>(null)
        private set

    private val coinPulseAnim = Animatable(1f)
    private val diamondPulseAnim = Animatable(1f)

    // Read ONLY inside Canvas drawScope (never during composition).
    internal var frameTick by mutableLongStateOf(0L)
        private set

    // Toggles the coroutine frame loop on/off (0% CPU when idle).
    internal var activeLoopToken by mutableIntStateOf(0)
        private set

    @Volatile
    private var hasActiveParticles = false

    // Optional Phase 2 listener for ClaimShowcase / BadgeUnlock overlays.
    var onPhase2Event: ((RewardFxEvent) -> Unit)? = null

    internal fun updateHostBounds(originInWindow: Offset, widthPx: Float, heightPx: Float) {
        hostOriginInWindow = originInWindow
        hostWidthPx = widthPx
        hostHeightPx = heightPx
    }

    fun registerAnchor(type: RewardCurrencyType, centerInWindow: Offset) {
        if (isNoOp) return
        when (type) {
            RewardCurrencyType.COIN -> coinAnchorInWindow = centerInWindow
            RewardCurrencyType.DIAMOND -> diamondAnchorInWindow = centerInWindow
        }
    }

    fun unregisterAnchor(type: RewardCurrencyType) {
        if (isNoOp) return
        when (type) {
            RewardCurrencyType.COIN -> coinAnchorInWindow = null
            RewardCurrencyType.DIAMOND -> diamondAnchorInWindow = null
        }
    }

    /**
     * Queues earned rewards from a modal Victory dialog so the root HUD overlay can fly
     * matching clay sprites into the live anchored currency pills when returning to Home/Batch.
     */
    fun queueHudArrival(coins: Int, diamonds: Int) {
        if (isNoOp) return
        if (coins > 0) pendingArrivalCoins += coins
        if (diamonds > 0) pendingArrivalDiamonds += diamonds
    }

    fun countUpRequestFor(type: RewardCurrencyType): BalanceCountUpRequest? = when (type) {
        RewardCurrencyType.COIN -> coinCountUpRequest
        RewardCurrencyType.DIAMOND -> diamondCountUpRequest
    }

    fun consumeCountUpRequest(type: RewardCurrencyType, id: Long) {
        when (type) {
            RewardCurrencyType.COIN -> if (coinCountUpRequest?.id == id) coinCountUpRequest = null
            RewardCurrencyType.DIAMOND -> if (diamondCountUpRequest?.id == id) diamondCountUpRequest = null
        }
    }

    /**
     * Consumes any queued Victory rewards, arms a smooth old -> new integer count-up on the
     * matching HUD pill, and launches a tactile currency burst animation near the origin.
     */
    fun triggerPendingHudArrival(
        currentCoins: Int,
        currentDiamonds: Int,
        startX: Float? = null,
        startY: Float? = null
    ) {
        if (isNoOp) return
        val coinsEarned = pendingArrivalCoins
        val diamondsEarned = pendingArrivalDiamonds
        if (coinsEarned <= 0 && diamondsEarned <= 0) return
        pendingArrivalCoins = 0
        pendingArrivalDiamonds = 0

        val ctx = context
        if (ctx != null && isSystemAnimationDisabled(ctx)) return

        val launchStartX = startX ?: (if (hostWidthPx > 0f) hostWidthPx * 0.5f else 540f)
        val launchStartY = startY ?: (if (hostHeightPx > 0f) hostHeightPx * 0.42f else 820f)

        if (coinsEarned > 0) {
            val fromCoins = (currentCoins - coinsEarned).coerceAtLeast(0)
            coinCountUpRequest = BalanceCountUpRequest(
                id = nextCountUpId++,
                fromAmount = fromCoins,
                targetAmount = currentCoins
            )
            emit(
                RewardFxEvent.BurstCurrency(
                    type = RewardCurrencyType.COIN,
                    amount = coinsEarned,
                    originX = launchStartX - 28f * densityScale,
                    originY = launchStartY,
                    withSparkles = true
                )
            )
        }
        if (diamondsEarned > 0) {
            val fromDiamonds = (currentDiamonds - diamondsEarned).coerceAtLeast(0)
            diamondCountUpRequest = BalanceCountUpRequest(
                id = nextCountUpId++,
                fromAmount = fromDiamonds,
                targetAmount = currentDiamonds
            )
            emit(
                RewardFxEvent.BurstCurrency(
                    type = RewardCurrencyType.DIAMOND,
                    amount = diamondsEarned,
                    originX = launchStartX + 28f * densityScale,
                    originY = launchStartY,
                    withSparkles = true
                )
            )
        }
    }

    /**
     * Read inside `Modifier.graphicsLayer { ... }` on HUD currency pills for zero-recomposition pulses.
     */
    fun pillScale(type: RewardCurrencyType): Float = when (type) {
        RewardCurrencyType.COIN -> coinPulseAnim.value
        RewardCurrencyType.DIAMOND -> diamondPulseAnim.value
    }

    fun triggerPillPulse(type: RewardCurrencyType, upward: Boolean = true) {
        if (isNoOp) return
        val activeScope = scope ?: return
        val ctx = context
        if (ctx != null && isSystemAnimationDisabled(ctx)) return

        val anim = when (type) {
            RewardCurrencyType.COIN -> coinPulseAnim
            RewardCurrencyType.DIAMOND -> diamondPulseAnim
        }
        val peak = if (upward) 1.14f else 0.90f
        activeScope.launch {
            anim.animateTo(
                targetValue = peak,
                animationSpec = tween(durationMillis = 80)
            )
            anim.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.5f,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
    }

    fun emit(event: RewardFxEvent) {
        if (isNoOp) {
            bypassEvent(event)
            return
        }
        val ctx = context
        if (ctx != null && isSystemAnimationDisabled(ctx)) {
            bypassEvent(event)
            return
        }

        when (event) {
            is RewardFxEvent.BurstConfetti -> spawnConfetti(event)
            is RewardFxEvent.FlyCurrency -> spawnFlyCurrency(event)
            is RewardFxEvent.BurstCurrency -> spawnBurstCurrency(event)
            is RewardFxEvent.SpendTick -> {
                triggerPillPulse(event.type, upward = false)
                event.onPulse?.invoke()
            }
            is RewardFxEvent.ClaimShowcase,
            is RewardFxEvent.BadgeUnlock -> {
                val handler = onPhase2Event
                if (handler != null) {
                    handler(event)
                } else {
                    bypassEvent(event)
                }
            }
        }
    }

    private fun bypassEvent(event: RewardFxEvent) {
        when (event) {
            is RewardFxEvent.BurstConfetti -> Unit
            is RewardFxEvent.FlyCurrency -> {
                repeat(event.spriteCount.coerceAtLeast(1)) { event.onSpriteArrived?.invoke() }
                event.onComplete?.invoke()
            }
            is RewardFxEvent.BurstCurrency -> event.onComplete?.invoke()
            is RewardFxEvent.ClaimShowcase -> event.onComplete?.invoke()
            is RewardFxEvent.BadgeUnlock -> event.onComplete?.invoke()
            is RewardFxEvent.SpendTick -> event.onPulse?.invoke()
        }
    }

    private fun spawnConfetti(event: RewardFxEvent.BurstConfetti) {
        val count = RewardFxMath.confettiCountFor(event.intensity)
        val palette = if (event.goldenTint) GoldenConfettiPalette else StandardConfettiPalette
        val fallbackX = if (hostWidthPx > 0f) hostWidthPx * 0.5f else 540f
        val fallbackY = if (hostHeightPx > 0f) hostHeightPx * 0.34f else 620f
        val originX = (event.originX ?: fallbackX)
        val originY = (event.originY ?: fallbackY)

        val baseSpeed = when (event.intensity) {
            ConfettiIntensity.SUBTLE -> 260f
            ConfettiIntensity.STANDARD -> 460f
            ConfettiIntensity.GRAND -> 580f
        } * densityScale

        val gravity = when (event.intensity) {
            ConfettiIntensity.SUBTLE -> 560f
            ConfettiIntensity.STANDARD -> 840f
            ConfettiIntensity.GRAND -> 900f
        } * densityScale

        var spawned = 0
        for (i in confettiPool.indices) {
            if (spawned >= count) break
            val p = confettiPool[i]
            if (p.active) continue

            // Fan upward nicely with subtle double-lobe spread for grand bursts.
            val angleDeg = when {
                event.intensity == ConfettiIntensity.GRAND && spawned % 2 == 0 -> -118f + random.nextFloat() * 56f
                event.intensity == ConfettiIntensity.GRAND -> -124f + random.nextFloat() * 68f
                else -> -148f + random.nextFloat() * 116f
            }
            val angleRad = angleDeg * (PI.toFloat() / 180f)
            val speed = baseSpeed * (0.48f + random.nextFloat() * 0.72f)
            val spreadX = (random.nextFloat() - 0.5f) * 38f * densityScale
            val spreadY = (random.nextFloat() - 0.5f) * 20f * densityScale

            p.active = true
            p.x = originX + spreadX
            p.y = originY + spreadY
            p.vx = cos(angleRad) * speed
            p.vy = sin(angleRad) * speed - (if (event.intensity == ConfettiIntensity.SUBTLE) 40f else 110f) * densityScale
            p.gravity = gravity * (0.85f + random.nextFloat() * 0.35f)
            p.drag = 0.978f + random.nextFloat() * 0.012f

            val shapeRoll = random.nextFloat()
            p.shape = when {
                shapeRoll < 0.55f -> ConfettiShape.RIBBON
                shapeRoll < 0.82f -> ConfettiShape.DOT
                else -> ConfettiShape.DIAMOND
            }
            val sizeScale = if (event.intensity == ConfettiIntensity.SUBTLE) 0.78f else 1.0f
            p.sizeW = (7f + random.nextFloat() * 5f) * densityScale * sizeScale
            p.sizeH = when (p.shape) {
                ConfettiShape.RIBBON -> (4f + random.nextFloat() * 3f) * densityScale * sizeScale
                ConfettiShape.DOT -> p.sizeW * 0.76f
                ConfettiShape.DIAMOND -> p.sizeW * 0.92f
            }
            p.rotationDeg = random.nextFloat() * 360f
            p.rotationSpeed = (random.nextFloat() - 0.5f) * 420f
            p.wobblePhase = random.nextFloat() * (2f * PI.toFloat())
            p.wobbleFreq = 4f + random.nextFloat() * 5f
            p.wobbleAmp = (24f + random.nextFloat() * 44f) * densityScale
            p.ageSec = 0f
            p.lifeSec = when (event.intensity) {
                ConfettiIntensity.SUBTLE -> 0.72f + random.nextFloat() * 0.35f
                ConfettiIntensity.STANDARD -> 1.15f + random.nextFloat() * 0.55f
                ConfettiIntensity.GRAND -> 1.38f + random.nextFloat() * 0.65f
            }
            p.color = palette[random.nextInt(palette.size)]
            spawned++
        }

        if (spawned > 0) {
            ensureLoopRunning()
        }
    }

    private fun spawnFlyCurrency(event: RewardFxEvent.FlyCurrency) {
        val count = event.spriteCount.coerceIn(0, RewardFxMath.MAX_FLYING_SPRITES)
        if (count == 0) {
            event.onComplete?.invoke()
            return
        }

        val anchorLocal = when (event.type) {
            RewardCurrencyType.COIN -> coinAnchorInWindow?.minus(hostOriginInWindow)
            RewardCurrencyType.DIAMOND -> diamondAnchorInWindow?.minus(hostOriginInWindow)
        }
        val fallbackStartX = if (hostWidthPx > 0f) hostWidthPx * 0.5f else 540f
        val fallbackStartY = if (hostHeightPx > 0f) hostHeightPx * 0.56f else 1100f
        val fallbackEndX = if (hostWidthPx > 0f) hostWidthPx - (if (event.type == RewardCurrencyType.COIN) 120f else 56f) * densityScale else 920f
        val fallbackEndY = 58f * densityScale

        val startBaseX = event.startX ?: fallbackStartX
        val startBaseY = event.startY ?: fallbackStartY
        val endX = event.endX ?: anchorLocal?.x ?: fallbackEndX
        val endY = event.endY ?: anchorLocal?.y ?: fallbackEndY

        var spawned = 0
        var lastSprite: FlyingCurrencySprite? = null
        for (i in flyPool.indices) {
            if (spawned >= count) break
            val sprite = flyPool[i]
            if (sprite.active) continue

            val jitterX = (random.nextFloat() - 0.5f) * 52f * densityScale
            val jitterY = (random.nextFloat() - 0.5f) * 28f * densityScale
            val sx = startBaseX + jitterX
            val sy = startBaseY + jitterY
            val lateral = (if (spawned % 2 == 0) -1f else 1f) * (36f + random.nextFloat() * 72f) * densityScale
            val lift = (62f + random.nextFloat() * 88f) * densityScale
            val (cpx, cpy) = RewardFxMath.computeArcControlPoint(sx, sy, endX, endY, lateral, lift)

            sprite.active = true
            sprite.type = event.type
            sprite.startX = sx
            sprite.startY = sy
            sprite.controlX = cpx
            sprite.controlY = cpy
            sprite.endX = endX
            sprite.endY = endY
            sprite.delaySec = spawned * 0.055f
            sprite.elapsedSec = 0f
            sprite.durationSec = 0.50f + random.nextFloat() * 0.14f
            sprite.baseSizePx = (if (event.type == RewardCurrencyType.COIN) 26f else 24f) * densityScale
            sprite.spinSpeedDeg = (if (event.type == RewardCurrencyType.COIN) 180f else 120f) *
                (if (spawned % 2 == 0) 1f else -1f)
            sprite.isFinalOfBurst = false
            sprite.onArrived = event.onSpriteArrived
            sprite.onBurstComplete = null
            lastSprite = sprite
            spawned++
        }

        if (lastSprite != null) {
            lastSprite.isFinalOfBurst = true
            lastSprite.onBurstComplete = event.onComplete
            ensureLoopRunning()
        } else {
            event.onComplete?.invoke()
        }
    }

    private fun spawnBurstCurrency(event: RewardFxEvent.BurstCurrency) {
        val count = event.spriteCount.coerceIn(0, RewardFxMath.MAX_BURST_SPRITES)
        triggerPillPulse(event.type, upward = true)
        if (count == 0) {
            event.onComplete?.invoke()
            return
        }

        val originLocal = event.originInWindow?.minus(hostOriginInWindow)
        val fallbackX = if (hostWidthPx > 0f) hostWidthPx * 0.5f else 540f
        val fallbackY = if (hostHeightPx > 0f) hostHeightPx * 0.54f else 1040f
        val originX = event.originX ?: originLocal?.x ?: fallbackX
        val originY = event.originY ?: originLocal?.y ?: fallbackY

        var spawned = 0
        var lastParticle: CurrencyBurstParticle? = null
        val spreadAngleStart = -152f
        val spreadAngleSpan = 124f
        val step = if (count > 1) spreadAngleSpan / (count - 1).toFloat() else 0f

        for (i in burstPool.indices) {
            if (spawned >= count) break
            val b = burstPool[i]
            if (b.active) continue

            val baseDeg = if (count > 1) spreadAngleStart + step * spawned else -90f
            val angleDeg = baseDeg + (random.nextFloat() - 0.5f) * 16f
            val angleRad = angleDeg * (PI.toFloat() / 180f)
            val speed = (280f + random.nextFloat() * 190f) * densityScale

            b.active = true
            b.type = event.type
            b.x = originX + (random.nextFloat() - 0.5f) * 20f * densityScale
            b.y = originY + (random.nextFloat() - 0.5f) * 14f * densityScale
            b.vx = cos(angleRad) * speed
            b.vy = sin(angleRad) * speed - 65f * densityScale
            b.gravity = (680f + random.nextFloat() * 140f) * densityScale
            b.drag = 0.968f + random.nextFloat() * 0.015f
            b.rotationDeg = (random.nextFloat() - 0.5f) * 28f
            b.rotationSpeed = (random.nextFloat() - 0.5f) * 220f
            b.ageSec = 0f
            b.lifeSec = 0.72f + random.nextFloat() * 0.28f
            b.baseSizePx = (if (event.type == RewardCurrencyType.COIN) 28f else 26f) * densityScale *
                (0.86f + random.nextFloat() * 0.28f)
            b.isFinalOfBurst = false
            b.onBurstComplete = null
            lastParticle = b
            spawned++
        }

        if (event.withSparkles && spawned > 0) {
            spawnCurrencySparkles(
                originX = originX,
                originY = originY,
                type = event.type,
                sparkleCount = (count * 3).coerceIn(10, 26)
            )
        }

        if (lastParticle != null) {
            lastParticle.isFinalOfBurst = true
            lastParticle.onBurstComplete = event.onComplete
            ensureLoopRunning()
        } else {
            event.onComplete?.invoke()
        }
    }

    private fun spawnCurrencySparkles(
        originX: Float,
        originY: Float,
        type: RewardCurrencyType,
        sparkleCount: Int
    ) {
        val palette = when (type) {
            RewardCurrencyType.COIN -> CoinSparklePalette
            RewardCurrencyType.DIAMOND -> DiamondSparklePalette
        }
        var spawned = 0
        for (i in confettiPool.indices) {
            if (spawned >= sparkleCount) break
            val p = confettiPool[i]
            if (p.active) continue

            val angleDeg = -165f + random.nextFloat() * 150f
            val angleRad = angleDeg * (PI.toFloat() / 180f)
            val speed = (220f + random.nextFloat() * 290f) * densityScale

            p.active = true
            p.x = originX + (random.nextFloat() - 0.5f) * 28f * densityScale
            p.y = originY + (random.nextFloat() - 0.5f) * 18f * densityScale
            p.vx = cos(angleRad) * speed
            p.vy = sin(angleRad) * speed - 40f * densityScale
            p.gravity = (620f + random.nextFloat() * 180f) * densityScale
            p.drag = 0.962f + random.nextFloat() * 0.018f
            p.shape = when (random.nextInt(3)) {
                0 -> ConfettiShape.DIAMOND
                1 -> ConfettiShape.DOT
                else -> ConfettiShape.RIBBON
            }
            p.sizeW = (6.5f + random.nextFloat() * 4.5f) * densityScale
            p.sizeH = when (p.shape) {
                ConfettiShape.RIBBON -> (4f + random.nextFloat() * 2.5f) * densityScale
                ConfettiShape.DOT -> p.sizeW * 0.85f
                ConfettiShape.DIAMOND -> p.sizeW * 1.05f
            }
            p.rotationDeg = random.nextFloat() * 360f
            p.rotationSpeed = (random.nextFloat() - 0.5f) * 380f
            p.wobblePhase = random.nextFloat() * (2f * PI.toFloat())
            p.wobbleFreq = 4f + random.nextFloat() * 5f
            p.wobbleAmp = (16f + random.nextFloat() * 28f) * densityScale
            p.ageSec = 0f
            p.lifeSec = 0.58f + random.nextFloat() * 0.34f
            p.color = palette[random.nextInt(palette.size)]
            spawned++
        }
    }

    private fun ensureLoopRunning() {
        if (!hasActiveParticles) {
            hasActiveParticles = true
            activeLoopToken++
        }
    }

    internal fun stepFrame(dtSec: Float): Boolean {
        val dt = dtSec.coerceIn(RewardFxMath.MIN_FRAME_DT_SECONDS, RewardFxMath.MAX_FRAME_DT_SECONDS)
        var anyAlive = false

        for (i in confettiPool.indices) {
            val p = confettiPool[i]
            if (!p.active) continue
            p.ageSec += dt
            if (p.ageSec >= p.lifeSec) {
                p.active = false
                continue
            }
            p.vx *= p.drag
            p.vy = p.vy * p.drag + p.gravity * dt
            val wobbleVx = sin(p.ageSec * p.wobbleFreq + p.wobblePhase) * p.wobbleAmp
            p.x += (p.vx + wobbleVx) * dt
            p.y += p.vy * dt
            p.rotationDeg += p.rotationSpeed * dt
            anyAlive = true
        }

        for (i in flyPool.indices) {
            val s = flyPool[i]
            if (!s.active) continue
            s.elapsedSec += dt
            val flightTime = s.elapsedSec - s.delaySec
            if (flightTime >= s.durationSec) {
                s.active = false
                triggerPillPulse(s.type, upward = true)
                val arrived = s.onArrived
                val done = if (s.isFinalOfBurst) s.onBurstComplete else null
                s.onArrived = null
                s.onBurstComplete = null
                arrived?.invoke()
                done?.invoke()
                continue
            }
            anyAlive = true
        }

        for (i in burstPool.indices) {
            val b = burstPool[i]
            if (!b.active) continue
            b.ageSec += dt
            if (b.ageSec >= b.lifeSec) {
                b.active = false
                val done = if (b.isFinalOfBurst) b.onBurstComplete else null
                b.onBurstComplete = null
                done?.invoke()
                continue
            }
            b.vx *= b.drag
            b.vy = b.vy * b.drag + b.gravity * dt
            b.x += b.vx * dt
            b.y += b.vy * dt
            b.rotationDeg += b.rotationSpeed * dt
            anyAlive = true
        }

        frameTick++
        hasActiveParticles = anyAlive
        return anyAlive
    }

    companion object {
        val NoOp = RewardFxController(
            context = null,
            scope = null,
            densityScale = 1f,
            isNoOp = true
        )
    }
}

val LocalRewardFxController = staticCompositionLocalOf<RewardFxController> {
    RewardFxController.NoOp
}

@Composable
fun rememberRewardFxController(): RewardFxController {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    return remember(context, density.density, scope) {
        RewardFxController(
            context = context.applicationContext,
            scope = scope,
            densityScale = density.density
        )
    }
}

/**
 * Root FX host wrapping app content and drawing active confetti bursts & flying clay
 * currency sprites on a single lightweight full-screen [Canvas] overlay.
 *
 * When idle, the frame ticker stops completely (0% CPU) and nothing is drawn.
 */
@Composable
fun RewardFxHost(
    modifier: Modifier = Modifier,
    controller: RewardFxController = rememberRewardFxController(),
    content: @Composable BoxScope.() -> Unit
) {
    val loopToken = controller.activeLoopToken
    LaunchedEffect(loopToken) {
        if (loopToken == 0) return@LaunchedEffect
        var lastNanos = 0L
        var keepRunning = true
        while (keepRunning) {
            keepRunning = withFrameNanos { frameNanos ->
                val dtSec = if (lastNanos == 0L) {
                    1f / 60f
                } else {
                    (frameNanos - lastNanos) / 1_000_000_000f
                }
                lastNanos = frameNanos
                controller.stepFrame(dtSec)
            }
        }
    }

    val coinPainter = painterResource(id = R.drawable.ic_clay_coin)
    val diamondPainter = painterResource(id = R.drawable.ic_clay_diamond)
    val diamondShapePath = remember { Path() }

    CompositionLocalProvider(LocalRewardFxController provides controller) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    controller.updateHostBounds(
                        originInWindow = coords.positionInWindow(),
                        widthPx = coords.size.width.toFloat(),
                        heightPx = coords.size.height.toFloat()
                    )
                }
        ) {
            content()

            // Single draw-phase-only overlay: zero recomposition per animation frame.
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Subscribe strictly in draw phase.
                val tick = controller.frameTick
                if (tick == 0L) return@Canvas

                drawConfettiParticles(controller.confettiPool, diamondShapePath)
                drawFlyingCurrencies(controller.flyPool, coinPainter, diamondPainter)
                drawBurstCurrencies(controller.burstPool, coinPainter, diamondPainter)
            }
        }
    }
}

private fun DrawScope.drawConfettiParticles(
    pool: Array<ConfettiParticle>,
    reusablePath: Path
) {
    for (i in pool.indices) {
        val p = pool[i]
        if (!p.active) continue
        val norm = (p.ageSec / p.lifeSec).coerceIn(0f, 1f)
        val alpha = if (norm < 0.72f) 1f else ((1f - norm) / 0.28f).coerceIn(0f, 1f)
        if (alpha <= 0.01f) continue

        val drawColor = p.color.copy(alpha = alpha)
        when (p.shape) {
            ConfettiShape.RIBBON -> {
                rotate(degrees = p.rotationDeg, pivot = Offset(p.x, p.y)) {
                    drawRoundRect(
                        color = drawColor,
                        topLeft = Offset(p.x - p.sizeW * 0.5f, p.y - p.sizeH * 0.5f),
                        size = Size(p.sizeW, p.sizeH),
                        cornerRadius = CornerRadius(p.sizeH * 0.35f, p.sizeH * 0.35f)
                    )
                }
            }
            ConfettiShape.DOT -> {
                drawCircle(
                    color = drawColor,
                    radius = p.sizeH * 0.5f,
                    center = Offset(p.x, p.y)
                )
            }
            ConfettiShape.DIAMOND -> {
                val hw = p.sizeW * 0.5f
                val hh = p.sizeH * 0.55f
                reusablePath.reset()
                reusablePath.moveTo(p.x, p.y - hh)
                reusablePath.lineTo(p.x + hw, p.y)
                reusablePath.lineTo(p.x, p.y + hh)
                reusablePath.lineTo(p.x - hw, p.y)
                reusablePath.close()
                rotate(degrees = p.rotationDeg, pivot = Offset(p.x, p.y)) {
                    drawPath(path = reusablePath, color = drawColor)
                }
            }
        }
    }
}

private fun DrawScope.drawFlyingCurrencies(
    pool: Array<FlyingCurrencySprite>,
    coinPainter: Painter,
    diamondPainter: Painter
) {
    for (i in pool.indices) {
        val s = pool[i]
        if (!s.active) continue
        val flightTime = s.elapsedSec - s.delaySec
        if (flightTime < 0f) continue

        val rawT = (flightTime / s.durationSec).coerceIn(0f, 1f)
        val easedT = RewardFxMath.easeInOutCubic(rawT)
        val (x, y) = RewardFxMath.quadraticBezierPoint(
            p0x = s.startX,
            p0y = s.startY,
            cpx = s.controlX,
            cpy = s.controlY,
            p1x = s.endX,
            p1y = s.endY,
            t = easedT
        )

        // Pop in at start, gently shrink right into HUD pill at arrival.
        val scale = when {
            rawT < 0.18f -> 0.55f + 0.55f * RewardFxMath.easeOutBack(rawT / 0.18f)
            rawT > 0.80f -> max(0.55f, 1.0f - (rawT - 0.80f) * 2.0f)
            else -> 1.0f
        }
        val alpha = if (rawT > 0.88f) ((1f - rawT) / 0.12f).coerceIn(0f, 1f) else 1f
        val drawSize = s.baseSizePx * scale
        val half = drawSize * 0.5f
        val angle = sin(rawT * PI.toFloat()) * s.spinSpeedDeg * 0.22f
        val painter = when (s.type) {
            RewardCurrencyType.COIN -> coinPainter
            RewardCurrencyType.DIAMOND -> diamondPainter
        }

        rotate(degrees = angle, pivot = Offset(x, y)) {
            translate(left = x - half, top = y - half) {
                with(painter) {
                    draw(size = Size(drawSize, drawSize), alpha = alpha)
                }
            }
        }
    }
}

private fun DrawScope.drawBurstCurrencies(
    pool: Array<CurrencyBurstParticle>,
    coinPainter: Painter,
    diamondPainter: Painter
) {
    for (i in pool.indices) {
        val b = pool[i]
        if (!b.active) continue
        val norm = (b.ageSec / b.lifeSec).coerceIn(0f, 1f)
        val scale = when {
            norm < 0.16f -> 0.35f + 0.75f * RewardFxMath.easeOutBack(norm / 0.16f)
            norm > 0.72f -> max(0.38f, 1.0f - (norm - 0.72f) / 0.28f * 0.62f)
            else -> 1.0f
        }
        val alpha = if (norm > 0.68f) ((1f - norm) / 0.32f).coerceIn(0f, 1f) else 1f
        if (alpha <= 0.01f) continue

        val drawSize = b.baseSizePx * scale
        val half = drawSize * 0.5f
        val painter = when (b.type) {
            RewardCurrencyType.COIN -> coinPainter
            RewardCurrencyType.DIAMOND -> diamondPainter
        }

        rotate(degrees = b.rotationDeg, pivot = Offset(b.x, b.y)) {
            translate(left = b.x - half, top = b.y - half) {
                with(painter) {
                    draw(size = Size(drawSize, drawSize), alpha = alpha)
                }
            }
        }
    }
}

/**
 * Convenience modifier helper to register a HUD currency pill anchor in root window coordinates.
 */
fun Modifier.rewardFxAnchor(
    controller: RewardFxController,
    type: RewardCurrencyType
): Modifier = this.onGloballyPositioned { coords ->
    val pos = coords.positionInWindow()
    val center = Offset(
        x = pos.x + coords.size.width * 0.5f,
        y = pos.y + coords.size.height * 0.5f
    )
    controller.registerAnchor(type, center)
}

/**
 * Lightweight anchor holder for currency tiles inside scrolling containers.
 * Captures only the [LayoutCoordinates] reference during layout/scroll and defers
 * `positionInWindow()` matrix math until [syncTo] is invoked right before firing FX.
 */
@Stable
class RewardFxLazyAnchor {
    var coordinates: LayoutCoordinates? = null

    fun syncTo(controller: RewardFxController, type: RewardCurrencyType) {
        val coords = coordinates ?: return
        if (!coords.isAttached) return
        val pos = coords.positionInWindow()
        val center = Offset(
            x = pos.x + coords.size.width * 0.5f,
            y = pos.y + coords.size.height * 0.5f
        )
        controller.registerAnchor(type, center)
    }

    fun clear() {
        coordinates = null
    }
}

fun Modifier.rewardFxLazyAnchor(anchor: RewardFxLazyAnchor): Modifier =
    this.onGloballyPositioned { coords ->
        anchor.coordinates = coords
    }
