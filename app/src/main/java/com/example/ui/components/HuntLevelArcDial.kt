package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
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
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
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

private const val WEDGE_SWEEP_DEG = 36f
private val CardSurfaceColor: Color get() = ClayDialCardSurface
private val PointerBodyColor: Color get() = ClayDialPointerBody

@Composable
fun HuntLevelArcDialCard(
    currentLevel: Int,
    onLevelCommitted: (Int) -> Unit,
    onPreviewLevelChanged: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val safeLevel = currentLevel.coerceIn(HuntDifficultyCatalog.MIN_HUNT_LEVEL, HuntDifficultyCatalog.MAX_HUNT_LEVEL)
    val animPosition = remember { Animatable(safeLevel.toFloat()) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    var isDragging by remember { mutableStateOf(false) }
    var lastHapticLevel by remember { mutableIntStateOf(safeLevel) }
    var showInfoDialog by remember { mutableStateOf(false) }

    LaunchedEffect(safeLevel) {
        if (!isDragging && animPosition.value.roundToInt() != safeLevel) {
            animPosition.animateTo(
                targetValue = safeLevel.toFloat(),
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
            lastHapticLevel = safeLevel
        }
    }

    val visualPosition = animPosition.value
    val activeLv = visualPosition.roundToInt().coerceIn(0, 10)
    LaunchedEffect(activeLv) {
        onPreviewLevelChanged(activeLv)
    }
    val activeColors = dialColorsFor(activeLv)
    val animatedBadgeColor by animateColorAsState(
        targetValue = activeColors.wedge,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "dial_badge_color"
    )
    val animatedGlyphColor by animateColorAsState(
        targetValue = activeColors.glyph,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "dial_glyph_color"
    )
    val badgePopScale by animateFloatAsState(
        targetValue = if (isDragging) 1.06f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "dial_badge_pop"
    )

    val activeLabel = HuntDifficultyCatalog.labelFor(activeLv)
    val dialA11yDesc = stringResource(R.string.hunt_dial_accessibility_desc)
    val lvPrefix = stringResource(R.string.hunt_dial_lv_prefix)
    val density = LocalDensity.current

    fun commitLevel(target: Int) {
        val clamped = target.coerceIn(0, 10)
        scope.launch {
            animPosition.animateTo(
                targetValue = clamped.toFloat(),
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        if (clamped != safeLevel) {
            onLevelCommitted(clamped)
        }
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
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(22.dp))

                Text(
                    text = stringResource(R.string.hunt_dial_title),
                    fontFamily = FredokaFontFamily,
                    fontSize = 21.sp,
                    lineHeight = 26.sp,
                    color = ClayInk,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 52.dp)
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = stringResource(R.string.hunt_dial_subtitle, activeLabel),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ClayMutedInk,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 48.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Centered circular level badge matching the reference image focal icon
                Surface(
                    shape = CircleShape,
                    color = animatedBadgeColor,
                    modifier = Modifier
                        .size(78.dp)
                        .graphicsLayer {
                            scaleX = badgePopScale
                            scaleY = badgePopScale
                        }
                        .testTag("hunt_selected_level_badge")
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = lvPrefix,
                            fontFamily = FredokaFontFamily,
                            fontSize = 11.sp,
                            lineHeight = 12.sp,
                            letterSpacing = 0.8.sp,
                            color = animatedGlyphColor.copy(alpha = 0.8f)
                        )
                        Text(
                            text = "$activeLv",
                            fontFamily = FredokaFontFamily,
                            fontSize = 31.sp,
                            lineHeight = 32.sp,
                            color = animatedGlyphColor
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Delicate double downward chevron guide
                DoubleDownChevron(
                    color = ClayMutedInk.copy(alpha = 0.55f),
                    modifier = Modifier.size(width = 28.dp, height = 22.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Interactive rotating semicircular color-blocked arc wheel
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(152.dp)
                        .clipToBounds()
                        .testTag("hunt_level_slider")
                        .semantics {
                            contentDescription = dialA11yDesc
                            stateDescription = "$activeLabel, LV $activeLv"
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
                    val outerRadius = (widthPx * 0.62f).coerceAtLeast(heightPx * 1.15f)
                    val bandThickness = (outerRadius * 0.44f).coerceIn(
                        with(density) { 80.dp.toPx() },
                        with(density) { 108.dp.toPx() }
                    )
                    val innerRadius = (outerRadius - bandThickness).coerceAtLeast(with(density) { 40.dp.toPx() })
                    val arcCenter = Offset(widthPx / 2f, outerRadius + with(density) { 6.dp.toPx() })
                    val pxPerLevel = with(density) { 88.dp.toPx() }
                    val arcTopLeft = remember(arcCenter, outerRadius) {
                        Offset(arcCenter.x - outerRadius, arcCenter.y - outerRadius)
                    }
                    val arcSize = remember(outerRadius) {
                        Size(outerRadius * 2f, outerRadius * 2f)
                    }
                    val textRadius = innerRadius + bandThickness * 0.64f
                    val captionOffsetPx = with(density) { 14.dp.toPx() }
                    val numberOffsetPx = with(density) { 6.dp.toPx() }
                    val captionTextSizePx = with(density) { 10.sp.toPx() }
                    val numberTextSizePx = with(density) { 27.sp.toPx() }
                    val pinCenterY = arcCenter.y - innerRadius - with(density) { 3.dp.toPx() }
                    val pinDotRadiusPx = with(density) { 3.8.dp.toPx() }

                    val pinPath = remember(arcCenter.x, pinCenterY, density) {
                        val pinBottomRadius = with(density) { 10.dp.toPx() }
                        val pinTipY = pinCenterY - with(density) { 24.dp.toPx() }
                        Path().apply {
                            moveTo(arcCenter.x, pinTipY)
                            cubicTo(
                                arcCenter.x + with(density) { 5.dp.toPx() },
                                pinTipY + with(density) { 8.dp.toPx() },
                                arcCenter.x + pinBottomRadius,
                                pinCenterY - with(density) { 5.dp.toPx() },
                                arcCenter.x + pinBottomRadius,
                                pinCenterY
                            )
                            arcTo(
                                rect = androidx.compose.ui.geometry.Rect(
                                    left = arcCenter.x - pinBottomRadius,
                                    top = pinCenterY - pinBottomRadius,
                                    right = arcCenter.x + pinBottomRadius,
                                    bottom = pinCenterY + pinBottomRadius
                                ),
                                startAngleDegrees = 0f,
                                sweepAngleDegrees = 180f,
                                forceMoveTo = false
                            )
                            cubicTo(
                                arcCenter.x - pinBottomRadius,
                                pinCenterY - with(density) { 5.dp.toPx() },
                                arcCenter.x - with(density) { 5.dp.toPx() },
                                pinTipY + with(density) { 8.dp.toPx() },
                                arcCenter.x,
                                pinTipY
                            )
                            close()
                        }
                    }
                    val pinHaloStroke = remember(density) {
                        Stroke(width = with(density) { 3.dp.toPx() }, cap = StrokeCap.Round)
                    }
                    val cardSurface = CardSurfaceColor
                    val pointerBody = PointerBodyColor
                    val leftCapColor = remember(cardSurface) {
                        androidx.compose.ui.graphics.lerp(
                            dialColorsFor(0).wedge,
                            cardSurface,
                            0.42f
                        )
                    }
                    val rightCapColor = remember(cardSurface) {
                        androidx.compose.ui.graphics.lerp(
                            dialColorsFor(10).wedge,
                            cardSurface,
                            0.42f
                        )
                    }

                    val numberPaint = remember(density, numberTextSizePx) {
                        Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            textAlign = Paint.Align.CENTER
                            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                            textSize = numberTextSizePx
                        }
                    }
                    val captionPaint = remember(density, captionTextSizePx) {
                        Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            textAlign = Paint.Align.CENTER
                            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                            textSize = captionTextSizePx
                        }
                    }
                    val numberBaselineOffset = remember(numberPaint) {
                        (numberPaint.descent() + numberPaint.ascent()) / 2f
                    }
                    val levelStrings = remember { Array(11) { it.toString() } }

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {}
                            .pointerInput(pxPerLevel) {
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        isDragging = true
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        val deltaLevels = -dragAmount / pxPerLevel
                                        val nextRaw = (animPosition.value + deltaLevels).coerceIn(-0.28f, 10.28f)
                                        scope.launch {
                                            animPosition.snapTo(nextRaw)
                                        }
                                        val rounded = nextRaw.roundToInt().coerceIn(0, 10)
                                        if (rounded != lastHapticLevel) {
                                            lastHapticLevel = rounded
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    },
                                    onDragEnd = {
                                        isDragging = false
                                        val snapped = animPosition.value.roundToInt().coerceIn(0, 10)
                                        commitLevel(snapped)
                                    },
                                    onDragCancel = {
                                        isDragging = false
                                        val snapped = animPosition.value.roundToInt().coerceIn(0, 10)
                                        commitLevel(snapped)
                                    }
                                )
                            }
                            .pointerInput(arcCenter, innerRadius, outerRadius) {
                                detectTapGestures { offset ->
                                    val dx = offset.x - arcCenter.x
                                    val dy = offset.y - arcCenter.y
                                    val dist = hypot(dx, dy)
                                    if (dist >= innerRadius * 0.72f && dist <= outerRadius * 1.1f) {
                                        val angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                                        // Top of wheel is -90°
                                        val offsetFromTop = angleDeg - (-90f)
                                        val target = (animPosition.value + offsetFromTop / WEDGE_SWEEP_DEG)
                                            .roundToInt()
                                            .coerceIn(0, 10)
                                        if (target != lastHapticLevel) {
                                            lastHapticLevel = target
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        commitLevel(target)
                                    }
                                }
                            }
                    ) {
                        for (lv in -3..13) {
                            val wedgeCenterAngle = 270f + (lv - visualPosition) * WEDGE_SWEEP_DEG
                            if (wedgeCenterAngle < 155f || wedgeCenterAngle > 385f) continue

                            val isExtension = lv < 0 || lv > 10
                            val startAngle = wedgeCenterAngle - (WEDGE_SWEEP_DEG / 2f) - 0.35f
                            val sweepAngle = WEDGE_SWEEP_DEG + 0.7f
                            val wedgeColor = when {
                                lv < 0 -> leftCapColor
                                lv > 10 -> rightCapColor
                                else -> dialColorsFor(lv).wedge
                            }

                            drawArc(
                                color = wedgeColor,
                                startAngle = startAngle,
                                sweepAngle = sweepAngle,
                                useCenter = true,
                                topLeft = arcTopLeft,
                                size = arcSize
                            )

                            if (!isExtension) {
                                val colors = dialColorsFor(lv)
                                val rad = Math.toRadians(wedgeCenterAngle.toDouble())
                                val tx = arcCenter.x + (cos(rad) * textRadius).toFloat()
                                val ty = arcCenter.y + (sin(rad) * textRadius).toFloat()
                                val rotDeg = wedgeCenterAngle - 270f

                                rotate(degrees = rotDeg, pivot = Offset(tx, ty)) {
                                    drawContext.canvas.nativeCanvas.apply {
                                        captionPaint.color = colors.glyph.copy(alpha = 0.72f).toArgb()
                                        drawText(lvPrefix, tx, ty - captionOffsetPx, captionPaint)

                                        numberPaint.color = colors.glyph.toArgb()
                                        drawText(levelStrings[lv], tx, ty + numberOffsetPx - numberBaselineOffset, numberPaint)
                                    }
                                }
                            }
                        }

                        // Soft inner cutout matching card surface so wedges read as a bold thick arc
                        drawCircle(
                            color = cardSurface,
                            radius = innerRadius,
                            center = arcCenter
                        )

                        // Subtle ring halo so the pin pops against every wedge color
                        drawPath(
                            path = pinPath,
                            color = Color.White.copy(alpha = 0.85f),
                            style = pinHaloStroke
                        )
                        drawPath(
                            path = pinPath,
                            color = pointerBody
                        )
                        drawCircle(
                            color = Color.White,
                            radius = pinDotRadiusPx,
                            center = Offset(arcCenter.x, pinCenterY)
                        )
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
private fun DoubleDownChevron(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        val w = size.width
        val topPath = Path().apply {
            moveTo(w * 0.14f, size.height * 0.12f)
            quadraticTo(w * 0.5f, size.height * 0.58f, w * 0.86f, size.height * 0.12f)
        }
        val bottomPath = Path().apply {
            moveTo(w * 0.14f, size.height * 0.48f)
            quadraticTo(w * 0.5f, size.height * 0.94f, w * 0.86f, size.height * 0.48f)
        }
        drawPath(topPath, color = color, style = stroke)
        drawPath(bottomPath, color = color, style = stroke)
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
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
                    horizontalArrangement = Arrangement.SpaceBetween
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

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("hunt_level_info_close_icon")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.hunt_info_close),
                            tint = ClayInk,
                            modifier = Modifier.size(22.dp)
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
