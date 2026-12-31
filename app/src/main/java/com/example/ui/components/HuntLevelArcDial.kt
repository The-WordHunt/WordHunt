package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.engine.HuntDifficultyCatalog
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueContainer
import com.example.ui.theme.ClayBorder
import com.example.ui.theme.ClayDialCardSurface
import com.example.ui.theme.ClayDialPointerBody
import com.example.ui.theme.ClayGreen
import com.example.ui.theme.ClayGreenContainer
import com.example.ui.theme.ClayInk
import com.example.ui.theme.ClayMutedInk
import com.example.ui.theme.ClaySoftTray
import com.example.ui.theme.ClayWhite
import com.example.ui.theme.ClayWhiteLip
import com.example.ui.theme.ClayYellow
import com.example.ui.theme.ClayYellowContainer
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.OnClayBlueContainer
import com.example.ui.theme.OnClayGreenContainer
import com.example.ui.theme.OnClayYellowContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private data class DialLevelColors(
    val wedge: Color,
    val glyph: Color
)

/**
 * Warm flat difficulty spectrum (LV 0 calm green -> LV 5 amber gold -> LV 10 royal plum)
 * echoing the clean color-blocked rotating arc dial aesthetic.
 */
private val HuntLevelDialPalette = listOf(
    DialLevelColors(Color(0xFF7CB667), Color(0xFF28431D)), // LV 0 Baseline
    DialLevelColors(Color(0xFF96C255), Color(0xFF314518)), // LV 1 Very Easy
    DialLevelColors(Color(0xFFB5C743), Color(0xFF3C4414)), // LV 2 Easy
    DialLevelColors(Color(0xFFD8C938), Color(0xFF474012)), // LV 3 Casual
    DialLevelColors(Color(0xFFF6C22E), Color(0xFF4F3809)), // LV 4 Light
    DialLevelColors(Color(0xFFF6AA29), Color(0xFF523007)), // LV 5 Medium
    DialLevelColors(Color(0xFFF28E34), Color(0xFF54280B)), // LV 6 Standard
    DialLevelColors(Color(0xFFED7139), Color(0xFF4F1D0E)), // LV 7 Hard
    DialLevelColors(Color(0xFFE35747), Color(0xFF4A1412)), // LV 8 Tricky
    DialLevelColors(Color(0xFFC94B72), Color(0xFFFFFFFF)), // LV 9 Very Hard
    DialLevelColors(Color(0xFF905AC4), Color(0xFFFFFFFF))  // LV 10 Extremely Hard
)

private fun dialColorsFor(level: Int): DialLevelColors =
    HuntLevelDialPalette[level.coerceIn(0, HuntDifficultyCatalog.MAX_HUNT_LEVEL)]

private const val LEVEL_COUNT = 11
private const val DRUM_SLOT_ANGLE_DEG = 30f
private const val WHEEL_FRICTION_MULTIPLIER = 0.85f
private const val MIN_FLING_VELOCITY_LEVELS_PER_SEC = 1.0f
private const val MAX_FLING_VELOCITY_LEVELS_PER_SEC = 58f
private val CardSurfaceColor: Color get() = ClayDialCardSurface
private val PointerBodyColor: Color get() = ClayDialPointerBody
private val OdometerSnapSpring = spring<Float>(
    dampingRatio = 0.84f,
    stiffness = Spring.StiffnessMedium
)

private fun wrapLevel(index: Int): Int {
    val mod = index % LEVEL_COUNT
    return if (mod < 0) mod + LEVEL_COUNT else mod
}

private fun shortestSignedDelta(fromPos: Float, targetLevel: Int): Float {
    val modFrom = ((fromPos % LEVEL_COUNT) + LEVEL_COUNT) % LEVEL_COUNT
    var delta = targetLevel - modFrom
    if (delta > LEVEL_COUNT / 2f) delta -= LEVEL_COUNT
    if (delta < -LEVEL_COUNT / 2f) delta += LEVEL_COUNT
    return delta
}

@Composable
fun HuntLevelArcDialCard(
    currentLevel: Int,
    onLevelCommitted: (Int) -> Unit,
    onPreviewLevelChanged: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val safeLevel = currentLevel.coerceIn(HuntDifficultyCatalog.MIN_HUNT_LEVEL, HuntDifficultyCatalog.MAX_HUNT_LEVEL)
    val latestSafeLevel by rememberUpdatedState(safeLevel)
    val latestOnLevelCommitted by rememberUpdatedState(onLevelCommitted)
    val animPosition = remember { Animatable(safeLevel.toFloat()) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val decaySpec = remember {
        exponentialDecay<Float>(
            frictionMultiplier = WHEEL_FRICTION_MULTIPLIER,
            absVelocityThreshold = 0.35f
        )
    }

    var isDragging by remember { mutableStateOf(false) }
    var isSpinning by remember { mutableStateOf(false) }
    var spinGeneration by remember { mutableIntStateOf(0) }
    var activeSpinJob by remember { mutableStateOf<Job?>(null) }
    var lastHapticLevel by remember { mutableIntStateOf(safeLevel) }
    var showInfoDialog by remember { mutableStateOf(false) }

    fun emitHapticIfChanged(pos: Float) {
        val wrapped = wrapLevel(pos.roundToInt())
        if (wrapped != lastHapticLevel) {
            lastHapticLevel = wrapped
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    LaunchedEffect(safeLevel) {
        if (!isDragging && !isSpinning && wrapLevel(animPosition.value.roundToInt()) != safeLevel) {
            val targetPos = animPosition.value + shortestSignedDelta(animPosition.value, safeLevel)
            animPosition.animateTo(
                targetValue = targetPos,
                animationSpec = OdometerSnapSpring
            )
            lastHapticLevel = safeLevel
        }
    }

    val visualPosition = animPosition.value
    val activeLv = wrapLevel(visualPosition.roundToInt())
    LaunchedEffect(activeLv) {
        onPreviewLevelChanged(activeLv)
    }
    val activeColors = dialColorsFor(activeLv)
    val animatedBadgeColor by animateColorAsState(
        targetValue = activeColors.wedge,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "odometer_badge_color"
    )
    val animatedGlyphColor by animateColorAsState(
        targetValue = activeColors.glyph,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "odometer_glyph_color"
    )
    val framePopScale by animateFloatAsState(
        targetValue = if (isDragging) 1.045f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "odometer_frame_pop"
    )

    val activeLabel = HuntDifficultyCatalog.labelFor(activeLv)
    val dialA11yDesc = stringResource(R.string.hunt_dial_accessibility_desc)
    val density = LocalDensity.current

    fun snapToSlot(targetSlot: Int) {
        activeSpinJob?.cancel()
        val gen = ++spinGeneration
        isSpinning = true
        val landedLv = wrapLevel(targetSlot)
        activeSpinJob = scope.launch {
            try {
                animPosition.animateTo(
                    targetValue = targetSlot.toFloat(),
                    animationSpec = OdometerSnapSpring
                )
                lastHapticLevel = landedLv
                if (landedLv != latestSafeLevel) {
                    latestOnLevelCommitted(landedLv)
                }
            } finally {
                if (spinGeneration == gen) {
                    isSpinning = false
                }
            }
        }
    }

    fun commitLevel(target: Int) {
        val wrapped = wrapLevel(target)
        val delta = shortestSignedDelta(animPosition.value, wrapped)
        val targetSlot = (animPosition.value + delta).roundToInt()
        snapToSlot(targetSlot)
    }

    ClayCard(
        topColor = CardSurfaceColor,
        bottomColor = CardSurfaceColor,
        lipColor = ClayWhiteLip.copy(alpha = 0.72f),
        cornerRadius = 28.dp,
        lipHeight = 6.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
        ) {
            // Top-right Info button (>= 48.dp touch target)
            IconButton(
                onClick = { showInfoDialog = true },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 6.dp)
                    .size(48.dp)
                    .testTag("hunt_level_info_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = stringResource(R.string.hunt_dial_info_content_description),
                    tint = ClayMutedInk,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = stringResource(R.string.hunt_dial_title),
                    fontFamily = FredokaFontFamily,
                    fontSize = 21.sp,
                    lineHeight = 26.sp,
                    color = ClayInk,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 52.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Compact color-synced status pill above the printing-press drum
                Surface(
                    shape = CircleShape,
                    color = animatedBadgeColor,
                    border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = framePopScale
                            scaleY = framePopScale
                        }
                        .testTag("hunt_selected_level_badge")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = activeLabel,
                            fontFamily = FredokaFontFamily,
                            fontSize = 14.sp,
                            color = animatedGlyphColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Machined 3D Printing-Press Cylindrical Odometer Drum
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(112.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(ClaySoftTray.copy(alpha = 0.72f))
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds()
                            .testTag("hunt_level_slider")
                            .semantics {
                                contentDescription = dialA11yDesc
                                stateDescription = "$activeLabel, level $activeLv"
                                progressBarRangeInfo = ProgressBarRangeInfo(
                                    current = activeLv.toFloat(),
                                    range = 0f..10f,
                                    steps = 9
                                )
                                setProgress { target ->
                                    val next = target.roundToInt().coerceIn(0, 10)
                                    commitLevel(next)
                                    true
                                }
                            }
                    ) {
                        val widthPx = with(density) { maxWidth.toPx() }
                        val heightPx = with(density) { maxHeight.toPx() }
                        val centerX = widthPx / 2f
                        val centerY = heightPx / 2f
                        val slotAngleRad = (DRUM_SLOT_ANGLE_DEG * PI / 180.0).toFloat()
                        val cylinderRadius = (widthPx * 0.48f).coerceAtLeast(with(density) { 120.dp.toPx() })
                        val pxPerLevel = (cylinderRadius * slotAngleRad).coerceAtLeast(with(density) { 54.dp.toPx() })
                        val tileBaseWidth = cylinderRadius * slotAngleRad * 0.94f
                        val verticalPadPx = with(density) { 10.dp.toPx() }
                        val tileCornerPx = with(density) { 14.dp.toPx() }
                        val numberTextSizePx = with(density) { 34.sp.toPx() }
                        val seamStroke = remember(density) {
                            Stroke(width = with(density) { 1.4.dp.toPx() })
                        }
                        val frameStrokeWidthPx = with(density) { 2.4.dp.toPx() }
                        val notchWidthHalfPx = with(density) { 7.dp.toPx() }
                        val notchHeightPx = with(density) { 8.dp.toPx() }
                        val framePadPx = with(density) { 4.dp.toPx() }
                        val frameCornerPx = with(density) { 16.dp.toPx() }
                        val housingInset = with(density) { 1.2.dp.toPx() }
                        val housingCornerPx = with(density) { 22.dp.toPx() }
                        val housingBorderStroke = remember(density) {
                            Stroke(width = with(density) { 1.5.dp.toPx() })
                        }

                        val cardTrayBg = ClaySoftTray
                        val pointerBody = PointerBodyColor

                        val fadeWidthPx = (widthPx * 0.16f).coerceAtLeast(with(density) { 28.dp.toPx() })
                        val leftFadeBrush = remember(fadeWidthPx, cardTrayBg) {
                            Brush.horizontalGradient(
                                0.0f to cardTrayBg.copy(alpha = 0.96f),
                                0.55f to cardTrayBg.copy(alpha = 0.48f),
                                1.0f to Color.Transparent,
                                startX = 0f,
                                endX = fadeWidthPx
                            )
                        }
                        val rightFadeBrush = remember(widthPx, fadeWidthPx, cardTrayBg) {
                            Brush.horizontalGradient(
                                0.0f to Color.Transparent,
                                0.45f to cardTrayBg.copy(alpha = 0.48f),
                                1.0f to cardTrayBg.copy(alpha = 0.96f),
                                startX = widthPx - fadeWidthPx,
                                endX = widthPx
                            )
                        }
                        val topLipShadowBrush = remember(heightPx) {
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.14f),
                                0.18f to Color.Black.copy(alpha = 0.03f),
                                0.50f to Color.Transparent,
                                0.82f to Color.Black.copy(alpha = 0.04f),
                                1.0f to Color.Black.copy(alpha = 0.16f),
                                startY = 0f,
                                endY = heightPx
                            )
                        }
                        val topNotchPath = remember(centerX, notchWidthHalfPx, notchHeightPx) {
                            Path().apply {
                                moveTo(centerX - notchWidthHalfPx, 0f)
                                lineTo(centerX + notchWidthHalfPx, 0f)
                                lineTo(centerX, notchHeightPx)
                                close()
                            }
                        }
                        val bottomNotchPath = remember(centerX, heightPx, notchWidthHalfPx, notchHeightPx) {
                            Path().apply {
                                moveTo(centerX - notchWidthHalfPx, heightPx)
                                lineTo(centerX + notchWidthHalfPx, heightPx)
                                lineTo(centerX, heightPx - notchHeightPx)
                                close()
                            }
                        }

                        val numberPaint = remember(numberTextSizePx) {
                            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                textAlign = Paint.Align.CENTER
                                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                                textSize = numberTextSizePx
                            }
                        }
                        val numberBaselineOffset = remember(numberPaint) {
                            (numberPaint.descent() + numberPaint.ascent()) / 2f
                        }
                        val levelStrings = remember { Array(LEVEL_COUNT) { it.toString() } }

                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {}
                                .pointerInput(pxPerLevel) {
                                    val velocityTracker = VelocityTracker()
                                    detectHorizontalDragGestures(
                                        onDragStart = {
                                            activeSpinJob?.cancel()
                                            spinGeneration++
                                            isSpinning = false
                                            isDragging = true
                                            velocityTracker.resetTracking()
                                        },
                                        onHorizontalDrag = { change, dragAmount ->
                                            change.consume()
                                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                                            val deltaLevels = -dragAmount / pxPerLevel
                                            val nextRaw = animPosition.value + deltaLevels
                                            scope.launch {
                                                animPosition.snapTo(nextRaw)
                                            }
                                            emitHapticIfChanged(nextRaw)
                                        },
                                        onDragEnd = {
                                            isDragging = false
                                            val vxPxPerSec = velocityTracker.calculateVelocity().x
                                            val initialVel = (-vxPxPerSec / pxPerLevel)
                                                .coerceIn(-MAX_FLING_VELOCITY_LEVELS_PER_SEC, MAX_FLING_VELOCITY_LEVELS_PER_SEC)
                                            activeSpinJob?.cancel()
                                            val gen = ++spinGeneration
                                            isSpinning = true
                                            activeSpinJob = scope.launch {
                                                try {
                                                    if (abs(initialVel) > MIN_FLING_VELOCITY_LEVELS_PER_SEC) {
                                                        animPosition.animateDecay(
                                                            initialVelocity = initialVel,
                                                            animationSpec = decaySpec
                                                        ) {
                                                            emitHapticIfChanged(value)
                                                        }
                                                    }
                                                    val targetSlot = animPosition.value.roundToInt()
                                                    val landedLv = wrapLevel(targetSlot)
                                                    animPosition.animateTo(
                                                        targetValue = targetSlot.toFloat(),
                                                        animationSpec = OdometerSnapSpring
                                                    )
                                                    if (landedLv != lastHapticLevel) {
                                                        lastHapticLevel = landedLv
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                    if (landedLv != latestSafeLevel) {
                                                        latestOnLevelCommitted(landedLv)
                                                    }
                                                } finally {
                                                    if (spinGeneration == gen) {
                                                        isSpinning = false
                                                    }
                                                }
                                            }
                                        },
                                        onDragCancel = {
                                            isDragging = false
                                            snapToSlot(animPosition.value.roundToInt())
                                        }
                                    )
                                }
                                .pointerInput(centerX, cylinderRadius, slotAngleRad) {
                                    detectTapGestures { offset ->
                                        val normX = ((offset.x - centerX) / cylinderRadius).coerceIn(-0.98f, 0.98f)
                                        val angleDelta = asin(normX)
                                        val levelDelta = angleDelta / slotAngleRad
                                        val targetSlot = (animPosition.value + levelDelta).roundToInt()
                                        emitHapticIfChanged(targetSlot.toFloat())
                                        snapToSlot(targetSlot)
                                    }
                                }
                        ) {
                            // Subtle cylindrical shadow behind drum tiles
                            drawRect(brush = topLipShadowBrush)

                            // Draw continuous circular modulo-11 drum tiles (0's left neighbor is 10, 10's right neighbor is 0)
                            val centerSlot = visualPosition.roundToInt()
                            val drawOrder = ((centerSlot - 3)..(centerSlot + 3))
                                .sortedByDescending { abs(it - visualPosition) }
                            for (slot in drawOrder) {
                                val lv = wrapLevel(slot)
                                val deltaLv = slot - visualPosition
                                val theta = deltaLv * slotAngleRad
                                if (abs(theta) > (PI.toFloat() * 0.52f)) continue

                                val sinT = sin(theta)
                                val cosT = cos(theta).coerceAtLeast(0f)
                                val tileCenterX = centerX + sinT * cylinderRadius
                                val projectedWidth = (tileBaseWidth * cosT).coerceAtLeast(1f)
                                val heightScale = 0.78f + 0.22f * cosT
                                val tileHeight = (heightPx - verticalPadPx * 2f) * heightScale
                                val tileTop = centerY - tileHeight / 2f
                                val tileLeft = tileCenterX - projectedWidth / 2f

                                val rawColor = dialColorsFor(lv).wedge
                                // Darken tiles smoothly as they roll away toward the left/right edges
                                val depthShade = (1f - cosT) * 0.42f
                                val shadedColor = lerp(rawColor, Color(0xFF1F1C18), depthShade)
                                val cornerR = CornerRadius(tileCornerPx * cosT.coerceAtLeast(0.4f))

                                drawRoundRect(
                                    color = shadedColor,
                                    topLeft = Offset(tileLeft, tileTop),
                                    size = Size(projectedWidth, tileHeight),
                                    cornerRadius = cornerR
                                )

                                // Curved cylinder top gloss highlight on visible front tiles
                                if (cosT > 0.25f) {
                                    val glossAlpha = ((cosT - 0.25f) / 0.75f) * 0.26f
                                    drawRoundRect(
                                        color = Color.White.copy(alpha = glossAlpha),
                                        topLeft = Offset(tileLeft + projectedWidth * 0.08f, tileTop + 2f),
                                        size = Size(projectedWidth * 0.84f, tileHeight * 0.30f),
                                        cornerRadius = cornerR
                                    )
                                }

                                // Subtle engraved vertical seam outline between drum faces
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.28f * cosT),
                                    topLeft = Offset(tileLeft, tileTop),
                                    size = Size(projectedWidth, tileHeight),
                                    cornerRadius = cornerR,
                                    style = seamStroke
                                )

                                if (cosT > 0.24f) {
                                    val glyphBase = dialColorsFor(lv).glyph
                                    val textAlpha = ((cosT - 0.18f) / 0.82f).coerceIn(0f, 1f)
                                    val textScaleX = cosT.coerceAtLeast(0.28f)
                                    val textScaleY = (0.80f + 0.20f * cosT)

                                    scale(
                                        scaleX = textScaleX,
                                        scaleY = textScaleY,
                                        pivot = Offset(tileCenterX, centerY)
                                    ) {
                                        drawContext.canvas.nativeCanvas.apply {
                                            numberPaint.color = glyphBase.copy(alpha = textAlpha).toArgb()
                                            drawText(
                                                levelStrings[lv],
                                                tileCenterX,
                                                centerY - numberBaselineOffset,
                                                numberPaint
                                            )
                                        }
                                    }
                                }
                            }

                            // Soft left & right housing edge vignettes
                            drawRect(
                                brush = leftFadeBrush,
                                topLeft = Offset.Zero,
                                size = Size(fadeWidthPx, heightPx)
                            )
                            drawRect(
                                brush = rightFadeBrush,
                                topLeft = Offset(widthPx - fadeWidthPx, 0f),
                                size = Size(fadeWidthPx, heightPx)
                            )

                            // Top & bottom curved housing bevel shadow
                            drawRect(brush = topLipShadowBrush)

                            // Stationary center viewfinder window frame locking the active drum tile
                            val frameW = tileBaseWidth + framePadPx * 2f
                            val frameH = (heightPx - verticalPadPx * 2f) + framePadPx * 1.4f
                            val frameLeft = centerX - frameW / 2f
                            val frameTop = centerY - frameH / 2f
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.88f),
                                topLeft = Offset(frameLeft, frameTop),
                                size = Size(frameW, frameH),
                                cornerRadius = CornerRadius(frameCornerPx),
                                style = Stroke(width = frameStrokeWidthPx)
                            )

                            // Top & bottom mechanical pointer notches
                            drawPath(path = topNotchPath, color = pointerBody)
                            drawPath(path = bottomNotchPath, color = pointerBody)

                            // Outer machined window rim
                            drawRoundRect(
                                color = ClayBorder.copy(alpha = 0.8f),
                                topLeft = Offset(housingInset, housingInset),
                                size = Size(widthPx - housingInset * 2f, heightPx - housingInset * 2f),
                                cornerRadius = CornerRadius(housingCornerPx),
                                style = housingBorderStroke
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                // Compact 11-step color detent rail (clickable quick-jump across LV 0..10)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (lv in 0..10) {
                        val isSelected = lv == activeLv
                        val tickColor = dialColorsFor(lv).wedge
                        val dotHeight by animateDpAsState(
                            targetValue = if (isSelected) 9.dp else 6.dp,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessHigh
                            ),
                            label = "odometer_tick_h_$lv"
                        )
                        Box(
                            modifier = Modifier
                                .weight(if (isSelected) 2.2f else 1f)
                                .height(48.dp)
                                .pointerInput(lv) {
                                    detectTapGestures {
                                        if (lv != lastHapticLevel) {
                                            lastHapticLevel = lv
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        commitLevel(lv)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(dotHeight)
                                    .clip(CircleShape)
                                    .background(if (isSelected) tickColor else tickColor.copy(alpha = 0.45f))
                            )
                        }
                    }
                }
            }
        }
    }

    if (showInfoDialog) {
        HuntLevelInfoDialog(
            level = activeLv,
            onDismiss = { showInfoDialog = false }
        )
    }
}

@Composable
private fun HuntLevelInfoDialog(
    level: Int,
    onDismiss: () -> Unit
) {
    val safeLv = level.coerceIn(0, 10)
    val label = HuntDifficultyCatalog.labelFor(safeLv)
    val colors = dialColorsFor(safeLv)
    val quota = remember(safeLv) { HuntDifficultyCatalog.freeAssistQuotaFor(safeLv) }
    val coinRange = remember(safeLv) { HuntDifficultyCatalog.coinRangeFor(safeLv) }
    val words = remember(safeLv) { HuntDifficultyCatalog.wordsFor(safeLv) }
    val targets = remember(safeLv) { HuntDifficultyCatalog.targetCountFor(safeLv) }
    val numberFormat = remember { NumberFormat.getIntegerInstance(Locale.US) }

    val latestOnDismiss by rememberUpdatedState(onDismiss)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { latestOnDismiss() } },
            contentAlignment = Alignment.Center
        ) {
            ClayCard(
                topColor = ClayWhite,
                bottomColor = ClayWhite,
                lipColor = ClayWhiteLip,
                cornerRadius = 26.dp,
                lipHeight = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 24.dp)
                    .heightIn(max = 620.dp)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .testTag("hunt_level_info_dialog")
            ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Start
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colors.wedge
                    ) {
                        Text(
                            text = stringResource(R.string.hunt_info_dialog_title, safeLv, label),
                            fontFamily = FredokaFontFamily,
                            fontSize = 15.sp,
                            color = colors.glyph,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Passage length & target word count
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        InfoStatPill(
                            label = stringResource(R.string.hunt_info_words_label),
                            value = "${numberFormat.format(words)} words",
                            modifier = Modifier.weight(1f)
                        )
                        InfoStatPill(
                            label = stringResource(R.string.hunt_info_targets_label),
                            value = "$targets",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Free assists count
                    Text(
                        text = stringResource(R.string.hunt_info_free_assists_kicker).uppercase(),
                        fontFamily = FredokaFontFamily,
                        fontSize = 11.5.sp,
                        letterSpacing = 0.5.sp,
                        color = ClayMutedInk
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        InfoAssistPill(
                            label = "Hint",
                            value = "${quota.hints}",
                            bg = ClayYellowContainer,
                            border = ClayYellow.copy(alpha = 0.5f),
                            tint = OnClayYellowContainer,
                            modifier = Modifier.weight(1f)
                        )
                        InfoAssistPill(
                            label = "Clue",
                            value = "${quota.clueHelpers}",
                            bg = if (quota.clueHelpers > 0) ClayGreenContainer else ClaySoftTray,
                            border = if (quota.clueHelpers > 0) ClayGreen.copy(alpha = 0.45f) else ClayBorder,
                            tint = if (quota.clueHelpers > 0) OnClayGreenContainer else ClayMutedInk,
                            modifier = Modifier.weight(1f)
                        )
                        InfoAssistPill(
                            label = "Reveal",
                            value = "${quota.revealers}",
                            bg = if (quota.revealers > 0) ClayBlueContainer else ClaySoftTray,
                            border = if (quota.revealers > 0) ClayBlue.copy(alpha = 0.45f) else ClayBorder,
                            tint = if (quota.revealers > 0) OnClayBlueContainer else ClayMutedInk,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Earning range card
                    Text(
                        text = stringResource(R.string.hunt_info_reward_kicker).uppercase(),
                        fontFamily = FredokaFontFamily,
                        fontSize = 11.5.sp,
                        letterSpacing = 0.5.sp,
                        color = ClayMutedInk
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ClayYellowContainer.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, ClayYellow.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ClayCoinIcon(size = 22.dp)
                            Text(
                                text = "${coinRange.first}–${coinRange.second} Coins",
                                fontFamily = FredokaFontFamily,
                                fontSize = 17.sp,
                                color = OnClayYellowContainer
                            )
                        }
                    }
                }

                ClayButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("hunt_level_info_ok_button")
                ) {
                    Text(
                        text = stringResource(R.string.hunt_info_close),
                        fontFamily = FredokaFontFamily,
                        fontSize = 16.sp,
                        color = Color.White
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun InfoStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ClaySoftTray.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, ClayBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = ClayMutedInk,
                maxLines = 1
            )
            Text(
                text = value,
                fontFamily = FredokaFontFamily,
                fontSize = 14.sp,
                color = ClayInk,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun InfoAssistPill(
    label: String,
    value: String,
    bg: Color,
    border: Color,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontFamily = FredokaFontFamily,
                fontSize = 14.5.sp,
                color = tint,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tint.copy(alpha = 0.85f),
                maxLines = 1
            )
        }
    }
}
