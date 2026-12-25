package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.ClayCanvas
import com.example.ui.theme.ClayInk
import com.example.ui.theme.FredokaFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure-Kotlin timeline constants & phase progress math for the snappy ~1.18s clay tile splash.
 * Exposed as an object so pure JVM unit tests can verify exact timing order and bounds.
 */
object SplashTimeline {
    const val TOTAL_DURATION_MS = 1180L
    const val TILE_COUNT = 11

    const val BOX_POP_START_MS = 0L
    const val BOX_POP_END_MS = 160L

    const val TILES_START_MS = 100L
    const val TILE_STAGGER_MS = 28L
    const val TILE_DURATION_MS = 240L

    const val GLASS_START_MS = 560L
    const val GLASS_END_MS = 840L

    const val SHIMMER_START_MS = 700L
    const val SHIMMER_END_MS = 880L

    const val SPARKLE_START_MS = 690L
    const val SPARKLE_END_MS = 920L

    const val TITLE_START_MS = 680L
    const val TITLE_END_MS = 920L

    const val EXIT_START_MS = 950L
    const val EXIT_END_MS = TOTAL_DURATION_MS

    fun tileStartMs(index: Int): Long {
        val safeIdx = index.coerceIn(0, TILE_COUNT - 1)
        return TILES_START_MS + safeIdx * TILE_STAGGER_MS
    }

    fun tileEndMs(index: Int): Long = tileStartMs(index) + TILE_DURATION_MS

    fun progress(elapsedMs: Float, startMs: Long, endMs: Long): Float {
        if (endMs <= startMs) return if (elapsedMs >= endMs) 1f else 0f
        return ((elapsedMs - startMs) / (endMs - startMs)).coerceIn(0f, 1f)
    }
}

private data class SplashTileSpec(
    val index: Int,
    val letter: String,
    val topColor: Color,
    val baseColor: Color,
    val lipColor: Color,
    val letterColor: Color,
    val startDxDp: Float,
    val startDyDp: Float,
    val startRotationDeg: Float
)

private val TileCreamInk = Color(0xFFFFF8E7)
private val TileNavyInk = Color(0xFF21488A)

private val SplashBadgeBlueTop = Color(0xFF3E81F0)
private val SplashBadgeBlue = Color(0xFF2B6EDF)
private val SplashBadgeBlueLip = Color(0xFF1D51B3)

private val TileRedTop = Color(0xFFF66D5E)
private val TileRedBase = Color(0xFFE74E3E)
private val TileRedLip = Color(0xFFB83325)

private val TileYellowTop = Color(0xFFFFD559)
private val TileYellowBase = Color(0xFFF6B419)
private val TileYellowLip = Color(0xFFC58700)

private val TileGreenTop = Color(0xFF5DC978)
private val TileGreenBase = Color(0xFF3AA554)
private val TileGreenLip = Color(0xFF217737)

private val TileCreamTop = Color(0xFFFFFDF7)
private val TileCreamBase = Color(0xFFF4EEDC)
private val TileCreamLip = Color(0xFFC9C0AB)

private val TileSkyTop = Color(0xFF88C8FF)
private val TileSkyBase = Color(0xFF569FEE)
private val TileSkyLip = Color(0xFF2F72C0)

private val GlassCoral = Color(0xFFEC5341)
private val GlassCoralLip = Color(0xFFB73222)
private val GlassGold = Color(0xFFF6BB26)
private val GlassGoldLip = Color(0xFFC78D00)

// Short 42–56dp alternating directional entrances so every word snaps in crisply together.
private val RowThe = listOf(
    SplashTileSpec(0, "T", TileRedTop, TileRedBase, TileRedLip, TileCreamInk, -48f, -44f, -11f),
    SplashTileSpec(1, "H", TileYellowTop, TileYellowBase, TileYellowLip, TileCreamInk, 0f, -54f, 6f),
    SplashTileSpec(2, "E", TileGreenTop, TileGreenBase, TileGreenLip, TileCreamInk, 48f, -42f, 11f)
)

private val RowWord = listOf(
    SplashTileSpec(3, "W", TileYellowTop, TileYellowBase, TileYellowLip, TileCreamInk, -54f, -14f, -10f),
    SplashTileSpec(4, "O", TileRedTop, TileRedBase, TileRedLip, TileCreamInk, -18f, -46f, 8f),
    SplashTileSpec(5, "R", TileCreamTop, TileCreamBase, TileCreamLip, TileNavyInk, 18f, 44f, -7f),
    SplashTileSpec(6, "D", TileGreenTop, TileGreenBase, TileGreenLip, TileCreamInk, 54f, -16f, 10f)
)

private val RowHunt = listOf(
    SplashTileSpec(7, "H", TileGreenTop, TileGreenBase, TileGreenLip, TileCreamInk, -50f, 44f, -9f),
    SplashTileSpec(8, "U", TileSkyTop, TileSkyBase, TileSkyLip, TileCreamInk, -14f, 54f, 7f),
    SplashTileSpec(9, "N", TileYellowTop, TileYellowBase, TileYellowLip, TileCreamInk, 18f, 50f, -6f),
    SplashTileSpec(10, "T", TileRedTop, TileRedBase, TileRedLip, TileCreamInk, 52f, 42f, 12f)
)

private data class SparkleSpec(
    val fracX: Float,
    val fracY: Float,
    val radiusDp: Float,
    val color: Color,
    val phaseOffset: Float
)

private val BadgeSparkles = listOf(
    SparkleSpec(0.14f, 0.24f, 3.8f, Color(0xFFFFF3A8), 0.0f),
    SparkleSpec(0.88f, 0.22f, 3.0f, Color(0xFFFFFFFF), 0.14f),
    SparkleSpec(0.92f, 0.56f, 3.2f, Color(0xFFFFE082), 0.22f),
    SparkleSpec(0.56f, 0.87f, 2.8f, Color(0xFFFFFFFF), 0.30f),
    SparkleSpec(0.20f, 0.82f, 2.6f, Color(0xFFB3DCFF), 0.18f)
)

/**
 * Snappy ~1.18s Claymorphism cold-start splash choreography matching the launcher icon:
 * 0.00–0.16s  Blue #2B6EDF clay badge pops in (0.84 -> 1.0 elastic spring feel)
 * 0.10–0.62s  THE / WORD / HUNT plump tiles fly in from alternating directions
 * 0.56–0.84s  Upright magnifying glass swoops onto the bottom-right T with tilt settle
 * 0.69–0.92s  Crisp diagonal lens shimmer + subtle sparkle dots + title fade-rise
 * 0.95–1.18s  Smooth fade/scale-out straight into the live screen
 *
 * All per-frame values are read solely in graphicsLayer / Canvas draw phases (zero recomposition).
 * Bypasses instantaneously (0ms) when system animator duration scale is 0f.
 */
@Composable
fun ClaySplashOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val animationsDisabled = remember(context) { isSystemAnimationDisabled(context) }
    val timelineMs = remember { Animatable(0f) }

    LaunchedEffect(animationsDisabled) {
        if (animationsDisabled) {
            onFinished()
            return@LaunchedEffect
        }
        timelineMs.animateTo(
            targetValue = SplashTimeline.TOTAL_DURATION_MS.toFloat(),
            animationSpec = tween(
                durationMillis = SplashTimeline.TOTAL_DURATION_MS.toInt(),
                easing = LinearEasing
            )
        )
        onFinished()
    }

    if (animationsDisabled) return

    val splashDesc = stringResource(R.string.app_name)
    val density = LocalDensity.current
    val titleRisePx = with(density) { 14.dp.toPx() }
    val glassSwoopX = with(density) { 30.dp.toPx() }
    val glassSwoopY = with(density) { -34.dp.toPx() }
    val badgeSize = 196.dp
    val tileSize = 33.dp
    val tileGap = 4.5.dp

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val exitP = SplashTimeline.progress(
                    timelineMs.value,
                    SplashTimeline.EXIT_START_MS,
                    SplashTimeline.EXIT_END_MS
                )
                alpha = 1f - RewardFxMath.easeOutCubic(exitP)
            }
            .background(ClayCanvas)
            .testTag("clay_splash_overlay")
            .semantics { contentDescription = splashDesc },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // #2B6EDF Rounded Clay Badge
            Box(
                modifier = Modifier
                    .size(badgeSize)
                    .graphicsLayer {
                        val ms = timelineMs.value
                        val popP = SplashTimeline.progress(
                            ms,
                            SplashTimeline.BOX_POP_START_MS,
                            SplashTimeline.BOX_POP_END_MS
                        )
                        val exitP = SplashTimeline.progress(
                            ms,
                            SplashTimeline.EXIT_START_MS,
                            SplashTimeline.EXIT_END_MS
                        )
                        val popScale = 0.84f + 0.16f * RewardFxMath.easeOutBack(popP, overshoot = 1.9f)
                        val exitScale = 1f + 0.045f * RewardFxMath.easeOutCubic(exitP)
                        val s = popScale * exitScale
                        scaleX = s
                        scaleY = s
                        alpha = (popP * 4f).coerceIn(0f, 1f)
                    },
                contentAlignment = Alignment.Center
            ) {
                // Badge background + soft dashed adventure trail + golden micro-star
                SplashBadgeBackdrop(modifier = Modifier.fillMaxSize())

                // Plump flying clay tiles: THE / WORD / HUNT
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(tileGap),
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    SplashTileRow(
                        tiles = RowThe,
                        tileSize = tileSize,
                        gap = tileGap,
                        timelineProvider = { timelineMs.value }
                    )
                    SplashTileRow(
                        tiles = RowWord,
                        tileSize = tileSize,
                        gap = tileGap,
                        timelineProvider = { timelineMs.value }
                    )
                    SplashTileRow(
                        tiles = RowHunt,
                        tileSize = tileSize,
                        gap = tileGap,
                        timelineProvider = { timelineMs.value }
                    )
                }

                // Upright magnifying glass landing over bottom-right T + shimmer sweep
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val ms = timelineMs.value
                            val p = SplashTimeline.progress(
                                ms,
                                SplashTimeline.GLASS_START_MS,
                                SplashTimeline.GLASS_END_MS
                            )
                            val easedMove = RewardFxMath.easeOutCubic(p)
                            val easedOvershoot = RewardFxMath.easeOutBack(p, overshoot = 1.65f)
                            translationX = (1f - easedMove) * glassSwoopX
                            translationY = (1f - easedMove) * glassSwoopY
                            rotationZ = (1f - easedOvershoot) * -18f
                            val glassScale = 1.24f - 0.24f * easedOvershoot
                            scaleX = glassScale
                            scaleY = glassScale
                            alpha = (p * 3.2f).coerceIn(0f, 1f)
                        }
                ) {
                    val shimmerP = SplashTimeline.progress(
                        timelineMs.value,
                        SplashTimeline.SHIMMER_START_MS,
                        SplashTimeline.SHIMMER_END_MS
                    )
                    drawUprightMagnifyingGlass(shimmerProgress = shimmerP)
                }

                // Subtle twinkling sparkle dots as the glass settles
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val ms = timelineMs.value
                    val baseP = SplashTimeline.progress(
                        ms,
                        SplashTimeline.SPARKLE_START_MS,
                        SplashTimeline.SPARKLE_END_MS
                    )
                    if (baseP <= 0f || baseP >= 1f) return@Canvas
                    drawBadgeSparkles(baseP)
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = splashDesc,
                color = ClayInk,
                fontFamily = FredokaFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 27.sp,
                letterSpacing = (-0.4).sp,
                modifier = Modifier.graphicsLayer {
                    val titleP = SplashTimeline.progress(
                        timelineMs.value,
                        SplashTimeline.TITLE_START_MS,
                        SplashTimeline.TITLE_END_MS
                    )
                    val eased = RewardFxMath.easeOutCubic(titleP)
                    alpha = eased
                    translationY = (1f - eased) * titleRisePx
                }
            )
        }
    }
}

@Composable
private fun SplashBadgeBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val corner = w * 0.22f
        val lipDepth = h * 0.042f

        // Soft ambient drop shadow beneath the clay badge
        drawRoundRect(
            color = Color(0x361E4EA8),
            topLeft = Offset(w * 0.06f, h * 0.09f),
            size = Size(w * 0.88f, h * 0.88f),
            cornerRadius = CornerRadius(corner, corner)
        )

        // Extruded bottom clay lip
        drawRoundRect(
            color = SplashBadgeBlueLip,
            topLeft = Offset(0f, lipDepth),
            size = Size(w, h - lipDepth),
            cornerRadius = CornerRadius(corner, corner)
        )

        // Main puffy #2B6EDF clay face
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(SplashBadgeBlueTop, SplashBadgeBlue, Color(0xFF2460CC)),
                startY = 0f,
                endY = h - lipDepth
            ),
            topLeft = Offset.Zero,
            size = Size(w, h - lipDepth * 0.72f),
            cornerRadius = CornerRadius(corner, corner)
        )

        // Crisp subtle top specular edge highlight
        drawRoundRect(
            color = Color(0x42FFFFFF),
            topLeft = Offset(w * 0.02f, h * 0.015f),
            size = Size(w * 0.96f, h * 0.92f),
            cornerRadius = CornerRadius(corner * 0.96f, corner * 0.96f),
            style = Stroke(width = 1.6.dp.toPx())
        )

        // Decorative dashed curved path matching launcher badge personality
        val topTrail = Path().apply {
            moveTo(w * 0.14f, h * 0.36f)
            cubicTo(w * 0.22f, h * 0.18f, w * 0.42f, h * 0.26f, w * 0.50f, h * 0.14f)
        }
        drawPath(
            path = topTrail,
            color = Color(0x4D163A80),
            style = Stroke(
                width = 2.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 9f), 0f)
            )
        )
        val bottomTrail = Path().apply {
            moveTo(w * 0.44f, h * 0.85f)
            cubicTo(w * 0.56f, h * 0.77f, w * 0.65f, h * 0.81f, w * 0.74f, h * 0.72f)
        }
        drawPath(
            path = bottomTrail,
            color = Color(0x44163A80),
            style = Stroke(
                width = 2.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 9f), 0f)
            )
        )

        // Tiny warm gold clay star beside THE
        drawMicroStar(
            cx = w * 0.19f,
            cy = h * 0.305f,
            outerR = w * 0.030f,
            innerR = w * 0.013f,
            color = Color(0xFFF6C230)
        )
    }
}

private fun DrawScope.drawMicroStar(
    cx: Float,
    cy: Float,
    outerR: Float,
    innerR: Float,
    color: Color
) {
    val path = Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) outerR else innerR
        val angle = (-90.0 + i * 36.0) * (PI / 180.0)
        val x = cx + (cos(angle) * r).toFloat()
        val y = cy + (sin(angle) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path = path, color = Color(0x66A86E00))
    drawPath(path = path, color = color)
}

@Composable
private fun SplashTileRow(
    tiles: List<SplashTileSpec>,
    tileSize: Dp,
    gap: Dp,
    timelineProvider: () -> Float
) {
    val density = LocalDensity.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tiles.forEach { spec ->
            val startDxPx = with(density) { spec.startDxDp.dp.toPx() }
            val startDyPx = with(density) { spec.startDyDp.dp.toPx() }
            Box(
                modifier = Modifier
                    .size(tileSize)
                    .graphicsLayer {
                        val ms = timelineProvider()
                        val start = SplashTimeline.tileStartMs(spec.index)
                        val end = SplashTimeline.tileEndMs(spec.index)
                        val p = SplashTimeline.progress(ms, start, end)
                        val easedPos = RewardFxMath.easeOutBack(p, overshoot = 1.45f)
                        translationX = (1f - easedPos) * startDxPx
                        translationY = (1f - easedPos) * startDyPx
                        rotationZ = (1f - easedPos) * spec.startRotationDeg
                        val tileScale = 0.62f + 0.38f * easedPos
                        scaleX = tileScale
                        scaleY = tileScale
                        alpha = (p * 3.8f).coerceIn(0f, 1f)
                    }
                    .drawWithCache {
                        val corner = size.width * 0.27f
                        val lip = size.height * 0.13f
                        val faceHeight = size.height - lip
                        val faceBrush = Brush.verticalGradient(
                            colors = listOf(spec.topColor, spec.baseColor),
                            startY = 0f,
                            endY = faceHeight
                        )
                        onDrawBehind {
                            // Subtle contact shadow on blue clay base
                            drawRoundRect(
                                color = Color(0x4012316B),
                                topLeft = Offset(0f, lip * 1.15f),
                                size = Size(size.width, size.height - lip * 0.45f),
                                cornerRadius = CornerRadius(corner, corner)
                            )
                            // Thick 3D clay lip
                            drawRoundRect(
                                color = spec.lipColor,
                                topLeft = Offset(0f, lip),
                                size = Size(size.width, size.height - lip),
                                cornerRadius = CornerRadius(corner, corner)
                            )
                            // Plump upper tile face
                            drawRoundRect(
                                brush = faceBrush,
                                topLeft = Offset.Zero,
                                size = Size(size.width, faceHeight),
                                cornerRadius = CornerRadius(corner, corner)
                            )
                            // Glossy top-edge specular highlight
                            drawRoundRect(
                                color = Color(0x52FFFFFF),
                                topLeft = Offset(size.width * 0.14f, size.height * 0.06f),
                                size = Size(size.width * 0.72f, size.height * 0.14f),
                                cornerRadius = CornerRadius(size.height * 0.07f, size.height * 0.07f)
                            )
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = spec.letter,
                    fontFamily = FredokaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = spec.letterColor,
                    modifier = Modifier.offset(y = (-2).dp)
                )
            }
        }
    }
}

private fun DrawScope.drawUprightMagnifyingGlass(shimmerProgress: Float) {
    val w = size.width
    val h = size.height
    // Centered precisely over the bottom-right "T" tile in HUNT.
    val lensCenter = Offset(w * 0.787f, h * 0.663f)
    val outerR = w * 0.120f
    val ringWidth = w * 0.030f
    val innerR = outerR - ringWidth * 0.56f

    // Soft ambient shadow cast onto tiles underneath
    drawCircle(
        color = Color(0x360C285A),
        radius = outerR * 1.03f,
        center = Offset(lensCenter.x + w * 0.01f, lensCenter.y + h * 0.024f)
    )

    // Handle pointing down-right at ~5 o'clock (exact upright orientation)
    rotate(degrees = 49f, pivot = lensCenter) {
        val neckX = lensCenter.x + outerR * 0.88f
        val collarW = w * 0.040f
        val collarH = w * 0.048f
        val handleW = w * 0.098f
        val handleH = w * 0.062f
        val capW = w * 0.028f

        // Handle shadow
        drawRoundRect(
            color = Color(0x3D0C285A),
            topLeft = Offset(neckX, lensCenter.y - handleH * 0.36f),
            size = Size(collarW + handleW + capW, handleH),
            cornerRadius = CornerRadius(handleH * 0.45f, handleH * 0.45f)
        )

        // Gold collar lip + body
        drawRoundRect(
            color = GlassGoldLip,
            topLeft = Offset(neckX, lensCenter.y - collarH * 0.42f),
            size = Size(collarW, collarH),
            cornerRadius = CornerRadius(collarH * 0.35f, collarH * 0.35f)
        )
        drawRoundRect(
            color = GlassGold,
            topLeft = Offset(neckX, lensCenter.y - collarH * 0.5f),
            size = Size(collarW, collarH * 0.86f),
            cornerRadius = CornerRadius(collarH * 0.35f, collarH * 0.35f)
        )

        // Coral handle grip lip + body
        val gripX = neckX + collarW * 0.82f
        drawRoundRect(
            color = GlassCoralLip,
            topLeft = Offset(gripX, lensCenter.y - handleH * 0.42f),
            size = Size(handleW, handleH),
            cornerRadius = CornerRadius(handleH * 0.44f, handleH * 0.44f)
        )
        drawRoundRect(
            color = GlassCoral,
            topLeft = Offset(gripX, lensCenter.y - handleH * 0.5f),
            size = Size(handleW, handleH * 0.86f),
            cornerRadius = CornerRadius(handleH * 0.44f, handleH * 0.44f)
        )

        // Yellow end cap
        val capX = gripX + handleW * 0.82f
        drawRoundRect(
            color = GlassGoldLip,
            topLeft = Offset(capX, lensCenter.y - collarH * 0.42f),
            size = Size(capW, collarH),
            cornerRadius = CornerRadius(collarH * 0.45f, collarH * 0.45f)
        )
        drawRoundRect(
            color = GlassGold,
            topLeft = Offset(capX, lensCenter.y - collarH * 0.5f),
            size = Size(capW, collarH * 0.86f),
            cornerRadius = CornerRadius(collarH * 0.45f, collarH * 0.45f)
        )
    }

    // Translucent glossy glass fill so the "T" tile reads clearly through the lens
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x28FFFFFF), Color(0x16BFE0FF), Color(0x3082B9FF)),
            center = Offset(lensCenter.x - innerR * 0.25f, lensCenter.y - innerR * 0.25f),
            radius = innerR * 1.2f
        ),
        radius = innerR,
        center = lensCenter
    )

    // Diagonal lens shimmer sweep clipped cleanly inside the glass circle
    if (shimmerProgress > 0f && shimmerProgress < 1f) {
        val lensPath = Path().apply {
            addOval(Rect(center = lensCenter, radius = innerR))
        }
        clipPath(lensPath) {
            val sweepOffset = -innerR * 2.2f + shimmerProgress * (innerR * 4.4f)
            val bandW = innerR * 0.62f
            rotate(degrees = 32f, pivot = lensCenter) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0x9EFFFFFF),
                            Color(0x38FFFFFF),
                            Color.Transparent
                        ),
                        startX = lensCenter.x + sweepOffset - bandW,
                        endX = lensCenter.x + sweepOffset + bandW
                    ),
                    topLeft = Offset(lensCenter.x + sweepOffset - bandW, lensCenter.y - innerR * 1.6f),
                    size = Size(bandW * 2f, innerR * 3.2f)
                )
            }
        }
    }

    // Subtle permanent clay lens highlight arc
    drawArc(
        color = Color(0xB8FFFFFF),
        startAngle = 206f,
        sweepAngle = 56f,
        useCenter = false,
        topLeft = Offset(lensCenter.x - innerR * 0.78f, lensCenter.y - innerR * 0.78f),
        size = Size(innerR * 1.56f, innerR * 1.56f),
        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
    )

    // Outer extruded coral-red ring + gold inner bezel
    drawCircle(
        color = GlassCoralLip,
        radius = outerR,
        center = Offset(lensCenter.x, lensCenter.y + h * 0.008f),
        style = Stroke(width = ringWidth)
    )
    drawCircle(
        color = GlassCoral,
        radius = outerR,
        center = lensCenter,
        style = Stroke(width = ringWidth)
    )
    drawCircle(
        color = GlassGold,
        radius = innerR + ringWidth * 0.08f,
        center = lensCenter,
        style = Stroke(width = ringWidth * 0.28f)
    )
}

private fun DrawScope.drawBadgeSparkles(baseProgress: Float) {
    val w = size.width
    val h = size.height
    for (s in BadgeSparkles) {
        val local = ((baseProgress - s.phaseOffset) / (1f - s.phaseOffset)).coerceIn(0f, 1f)
        if (local <= 0f || local >= 1f) continue
        val twinkle = sin(local * PI.toFloat()).coerceIn(0f, 1f)
        val r = s.radiusDp.dp.toPx() * (0.4f + 0.7f * twinkle)
        val cx = w * s.fracX
        val cy = h * s.fracY
        val c = s.color.copy(alpha = twinkle * 0.92f)
        // Soft 4-point sparkle diamond
        val path = Path().apply {
            moveTo(cx, cy - r * 1.55f)
            lineTo(cx + r * 0.42f, cy - r * 0.42f)
            lineTo(cx + r * 1.55f, cy)
            lineTo(cx + r * 0.42f, cy + r * 0.42f)
            lineTo(cx, cy + r * 1.55f)
            lineTo(cx - r * 0.42f, cy + r * 0.42f)
            lineTo(cx - r * 1.55f, cy)
            lineTo(cx - r * 0.42f, cy - r * 0.42f)
            close()
        }
        drawPath(path = path, color = c)
    }
}
