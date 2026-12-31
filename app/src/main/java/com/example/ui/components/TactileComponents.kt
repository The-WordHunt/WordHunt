package com.example.ui.components

import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.domain.model.PassageTheme
import com.example.ui.theme.CherryBombOneFontFamily
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueContainer
import com.example.ui.theme.ClayBlueLip
import com.example.ui.theme.ClayBlueTop
import com.example.ui.theme.ClayBorder
import com.example.ui.theme.ClayCanvas
import com.example.ui.theme.ClayGreen
import com.example.ui.theme.ClayGreenContainer
import com.example.ui.theme.ClayGreenLip
import com.example.ui.theme.ClayGreenTop
import com.example.ui.theme.ClayInk
import com.example.ui.theme.ClayMutedInk
import com.example.ui.theme.ClayRed
import com.example.ui.theme.ClayRedContainer
import com.example.ui.theme.ClayRedLip
import com.example.ui.theme.ClayRedTop
import com.example.ui.theme.ClaySoftTray
import com.example.ui.theme.ClayWhite
import com.example.ui.theme.ClayWhiteLip
import com.example.ui.theme.ClayYellow
import com.example.ui.theme.ClayYellowContainer
import com.example.ui.theme.ClayYellowLip
import com.example.ui.theme.ClayYellowTop
import com.example.ui.theme.ClayCardBorder
import com.example.ui.theme.ClayCardBottom
import com.example.ui.theme.ClayCoinPillTop
import com.example.ui.theme.ClayDefaultShadowTint
import com.example.ui.theme.ClayDiamondPillTop
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.OnClayBlueContainer
import com.example.ui.theme.OnClayGreenContainer
import com.example.ui.theme.OnClayRedContainer
import com.example.ui.theme.OnClayYellowContainer
import com.example.ui.theme.activeClayPalette
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import java.text.NumberFormat
import java.util.Locale

private val DefaultClaySkyTint: Color get() = ClayDefaultShadowTint

private val ClayPressDownSpec: FiniteAnimationSpec<Float> = tween(
    durationMillis = 55,
    easing = FastOutSlowInEasing
)
private val ClayPressReleaseSpec: FiniteAnimationSpec<Float> = tween(
    durationMillis = 85,
    easing = LinearOutSlowInEasing
)

private fun clayPressSpec(isPressed: Boolean): FiniteAnimationSpec<Float> =
    if (isPressed) ClayPressDownSpec else ClayPressReleaseSpec

/**
 * Draws soft tinted outer bloom drop-shadow using 2 hardware-accelerated layered round-rects
 * (no BlurMaskFilter software stall) cached inside drawWithCache.
 */
fun Modifier.puffyOuterShadow(
    cornerRadius: Dp,
    shadowColor: Color = DefaultClaySkyTint,
    blurRadius: Dp = 14.dp,
    offsetY: Dp = 6.dp,
    alpha: Float = 0.34f
): Modifier = this.drawWithCache {
    val radiusPx = cornerRadius.toPx().coerceAtMost(minOf(size.width, size.height) / 2f)
    val dy = offsetY.toPx()
    val blurScale = (blurRadius.toPx() / 14.dp.toPx()).coerceIn(0.6f, 1.4f)
    val haloColor = shadowColor.copy(alpha = (alpha * 0.28f).coerceIn(0f, 1f))
    val coreColor = shadowColor.copy(alpha = (alpha * 0.50f).coerceIn(0f, 1f))
    val haloPad = 4.dp.toPx() * blurScale
    val coreInset = 0.5.dp.toPx() * blurScale
    val haloTopLeft = Offset(-haloPad * 0.3f, dy * 0.95f)
    val haloSize = Size(size.width + haloPad * 0.6f, size.height + haloPad * 0.3f)
    val haloRadius = CornerRadius(radiusPx + haloPad * 0.3f)
    val coreTopLeft = Offset(coreInset, dy * 0.65f)
    val coreSize = Size((size.width - coreInset * 2f).coerceAtLeast(1f), size.height)
    val coreRadius = CornerRadius(radiusPx)

    onDrawBehind {
        drawRoundRect(
            color = haloColor,
            topLeft = haloTopLeft,
            size = haloSize,
            cornerRadius = haloRadius
        )
        drawRoundRect(
            color = coreColor,
            topLeft = coreTopLeft,
            size = coreSize,
            cornerRadius = coreRadius
        )
    }
}

/**
 * Draws inset top-left milky highlight + bottom tinted clay cushion using 2 pure GPU passes
 * (combined cushion gradient + unified rim gradient stroke) cached inside drawWithCache.
 */
fun Modifier.puffyInnerClayShading(
    cornerRadius: Dp,
    bottomShadeColor: Color = DefaultClaySkyTint,
    bottomShadeAlpha: Float = 0.42f,
    topHighlightAlpha: Float = 0.85f
): Modifier = this.drawWithCache {
    val radiusPx = cornerRadius.toPx().coerceAtMost(minOf(size.width, size.height) / 2f)
    val pillCorner = CornerRadius(radiusPx, radiusPx)
    val highlightScale = activeClayPalette.highlightAlphaScale
    val effectiveTopHighlight = topHighlightAlpha * highlightScale
    val verticalCushionBrush = Brush.verticalGradient(
        0.0f to Color.White.copy(alpha = (effectiveTopHighlight * 0.58f).coerceIn(0f, 1f)),
        0.18f to Color.White.copy(alpha = (effectiveTopHighlight * 0.14f).coerceIn(0f, 1f)),
        0.34f to Color.Transparent,
        0.74f to Color.Transparent,
        0.92f to bottomShadeColor.copy(alpha = (bottomShadeAlpha * 0.36f).coerceIn(0f, 1f)),
        1.0f to bottomShadeColor.copy(alpha = (bottomShadeAlpha * 0.72f).coerceIn(0f, 1f))
    )
    val rimWidth = 3.2.dp.toPx()
    val rimInset = rimWidth * 0.5f
    val rimStroke = Stroke(width = rimWidth)
    val rimTopLeft = Offset(rimInset, rimInset)
    val rimSize = Size(
        (size.width - rimInset * 2f).coerceAtLeast(1f),
        (size.height - rimInset * 2f).coerceAtLeast(1f)
    )
    val rimCorner = CornerRadius((radiusPx - rimInset).coerceAtLeast(0f))
    val rimBrush = Brush.verticalGradient(
        0.0f to Color.White.copy(alpha = (effectiveTopHighlight * 0.76f).coerceIn(0f, 1f)),
        0.32f to Color.Transparent,
        0.68f to Color.Transparent,
        1.0f to bottomShadeColor.copy(alpha = (bottomShadeAlpha * 0.66f).coerceIn(0f, 1f))
    )

    onDrawWithContent {
        drawContent()
        drawRoundRect(
            brush = verticalCushionBrush,
            cornerRadius = pillCorner
        )
        drawRoundRect(
            brush = rimBrush,
            topLeft = rimTopLeft,
            size = rimSize,
            cornerRadius = rimCorner,
            style = rimStroke
        )
    }
}

/**
 * Single-pass GPU clay surface combining outer soft bloom, vertical gradient fill,
 * inner top-left highlight + bottom cushion, rim highlight, and border stroke inside
 * ONE drawWithCache node with NO expensive rounded-rect clip stencil layer.
 */
internal fun Modifier.claySurface(
    cornerRadius: Dp,
    topColor: Color,
    bottomColor: Color,
    shadowColor: Color,
    borderColor: Color,
    shadowBlurRadius: Dp,
    shadowOffsetY: Dp,
    shadowAlpha: Float,
    bottomShadeAlpha: Float,
    topHighlightAlpha: Float,
    isLightFill: Boolean = true,
    borderWidth: Dp = 1.1.dp
): Modifier = this.drawWithCache {
    val radiusPx = cornerRadius.toPx().coerceAtMost(minOf(size.width, size.height) / 2f)
    val cardCorner = CornerRadius(radiusPx, radiusPx)
    val dy = shadowOffsetY.toPx()
    val blurScale = (shadowBlurRadius.toPx() / 14.dp.toPx()).coerceIn(0.6f, 1.4f)
    val haloColor = shadowColor.copy(alpha = (shadowAlpha * 0.28f).coerceIn(0f, 1f))
    val coreColor = shadowColor.copy(alpha = (shadowAlpha * 0.50f).coerceIn(0f, 1f))
    val haloPad = 4.dp.toPx() * blurScale
    val coreInset = 0.5.dp.toPx() * blurScale
    val haloTopLeft = Offset(-haloPad * 0.3f, dy * 0.95f)
    val haloSize = Size(size.width + haloPad * 0.6f, size.height + haloPad * 0.3f)
    val haloCorner = CornerRadius(radiusPx + haloPad * 0.3f)
    val coreTopLeft = Offset(coreInset, dy * 0.65f)
    val coreSize = Size((size.width - coreInset * 2f).coerceAtLeast(1f), size.height)

    // Pre-blend milky top highlight & bottom clay cushion directly into the opaque fill gradient
    // so zero extra full-card alpha shader overdraw is painted on top of child text/icons.
    val baseTop = if (topColor.alpha >= 0.99f) topColor else topColor.compositeOver(ClayWhite)
    val baseBottom = if (bottomColor.alpha >= 0.99f) bottomColor else bottomColor.compositeOver(baseTop)
    val highlightScale = activeClayPalette.highlightAlphaScale
    val effectiveTopHighlight = topHighlightAlpha * highlightScale

    val topMilky = Color.White.copy(alpha = (effectiveTopHighlight * 0.52f).coerceIn(0f, 1f))
    val topSoft = Color.White.copy(alpha = (effectiveTopHighlight * 0.14f).coerceIn(0f, 1f))
    val botSoft = shadowColor.copy(alpha = (bottomShadeAlpha * 0.26f).coerceIn(0f, 1f))
    val botDeep = shadowColor.copy(alpha = (bottomShadeAlpha * 0.52f).coerceIn(0f, 1f))

    val fillBrush = Brush.verticalGradient(
        0.0f to topMilky.compositeOver(baseTop),
        0.18f to topSoft.compositeOver(lerp(baseTop, baseBottom, 0.18f)),
        0.34f to lerp(baseTop, baseBottom, 0.34f),
        0.74f to lerp(baseTop, baseBottom, 0.74f),
        0.92f to botSoft.compositeOver(lerp(baseTop, baseBottom, 0.92f)),
        1.0f to botDeep.compositeOver(baseBottom)
    )

    // Single unified bevel/border stroke behind content (replaces 2 separate overdraw strokes).
    val rimWidth = (borderWidth + 0.9.dp).toPx()
    val rimInset = rimWidth * 0.5f
    val rimStroke = Stroke(width = rimWidth)
    val rimTopLeft = Offset(rimInset, rimInset)
    val rimSize = Size(
        (size.width - rimWidth).coerceAtLeast(1f),
        (size.height - rimWidth).coerceAtLeast(1f)
    )
    val rimCorner = CornerRadius((radiusPx - rimInset).coerceAtLeast(0f))
    val rimTopColor = Color.White.copy(alpha = (effectiveTopHighlight * 0.74f).coerceIn(0f, 1f))
        .compositeOver(borderColor)
    val rimBottomColor = shadowColor.copy(alpha = (bottomShadeAlpha * 0.52f).coerceIn(0f, 1f))
        .compositeOver(borderColor)
    val rimBrush = Brush.verticalGradient(
        0.0f to rimTopColor,
        0.36f to borderColor,
        0.72f to borderColor,
        1.0f to rimBottomColor
    )

    onDrawBehind {
        drawRoundRect(
            color = haloColor,
            topLeft = haloTopLeft,
            size = haloSize,
            cornerRadius = haloCorner
        )
        drawRoundRect(
            color = coreColor,
            topLeft = coreTopLeft,
            size = coreSize,
            cornerRadius = cardCorner
        )
        drawRoundRect(
            brush = fillBrush,
            cornerRadius = cardCorner
        )
        drawRoundRect(
            brush = rimBrush,
            topLeft = rimTopLeft,
            size = rimSize,
            cornerRadius = rimCorner,
            style = rimStroke
        )
    }
}

/**
 * Tactile 3D Claymorphism Card with soft tinted outer bloom, milky top-left inner glow,
 * and curved bottom inner clay cushion.
 */
@Composable
fun ClayCard(
    modifier: Modifier = Modifier,
    topColor: Color = ClayWhite,
    bottomColor: Color = ClayCardBottom,
    lipColor: Color = ClayWhiteLip,
    cornerRadius: Dp = 26.dp,
    lipHeight: Dp = 5.dp,
    borderColor: Color = ClayCardBorder,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val isLightSurface = remember(topColor) { (topColor.red + topColor.green + topColor.blue) / 3f > 0.72f }
    val outerGlowTint = if (lipColor == ClayWhiteLip) DefaultClaySkyTint else lipColor
    val bottomPadding = (lipHeight * 0.7f).coerceAtLeast(3.dp)

    if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val pressActive = isPressed && enabled
        val pressProgress by animateFloatAsState(
            targetValue = if (pressActive) 1f else 0f,
            animationSpec = clayPressSpec(pressActive),
            label = "clay_card_press"
        )
        Column(
            modifier = modifier
                .graphicsLayer {
                    val scale = 1f - 0.032f * pressProgress
                    scaleX = scale
                    scaleY = scale
                    translationY = (2.5.dp * pressProgress).toPx()
                }
                .padding(bottom = bottomPadding)
                .fillMaxWidth()
                .claySurface(
                    cornerRadius = cornerRadius,
                    topColor = topColor,
                    bottomColor = bottomColor,
                    shadowColor = outerGlowTint,
                    borderColor = borderColor,
                    shadowBlurRadius = 14.dp,
                    shadowOffsetY = 6.dp,
                    shadowAlpha = if (isLightSurface) 0.36f else 0.30f,
                    bottomShadeAlpha = if (isLightSurface) 0.44f else 0.52f,
                    topHighlightAlpha = if (isLightSurface) 0.92f else 0.42f,
                    isLightFill = isLightSurface
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    onClick = onClick
                ),
            content = content
        )
    } else {
        Column(
            modifier = modifier
                .padding(bottom = bottomPadding)
                .fillMaxWidth()
                .claySurface(
                    cornerRadius = cornerRadius,
                    topColor = topColor,
                    bottomColor = bottomColor,
                    shadowColor = outerGlowTint,
                    borderColor = borderColor,
                    shadowBlurRadius = 14.dp,
                    shadowOffsetY = 6.dp,
                    shadowAlpha = if (isLightSurface) 0.36f else 0.30f,
                    bottomShadeAlpha = if (isLightSurface) 0.44f else 0.52f,
                    topHighlightAlpha = if (isLightSurface) 0.92f else 0.42f,
                    isLightFill = isLightSurface
                ),
            content = content
        )
    }
}

/**
 * Squishy 3D Puffy Clay Button with Google 4-color support and spring press physics.
 */
@Composable
fun ClayButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    topColor: Color = ClayBlueTop,
    baseColor: Color = ClayBlue,
    lipColor: Color = ClayBlueLip,
    contentColor: Color = Color.White,
    enabled: Boolean = true,
    cornerRadius: Dp = 24.dp,
    lipHeight: Dp = 5.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressActive = isPressed && enabled
    val pressProgress by animateFloatAsState(
        targetValue = if (pressActive) 1f else 0f,
        animationSpec = clayPressSpec(pressActive),
        label = "clay_btn_press"
    )

    val actualTop = if (enabled) topColor else ClaySoftTray
    val actualBase = if (enabled) baseColor else ClayBorder
    val actualLip = if (enabled) lipColor else ClayWhiteLip
    val bottomPadding = (lipHeight * 0.6f).coerceAtLeast(3.dp)
    val buttonBorderColor = if (enabled) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.75f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 52.dp)
            .graphicsLayer {
                val scale = 1f - 0.04f * pressProgress
                scaleX = scale
                scaleY = scale
                translationY = (2.5.dp * pressProgress).toPx()
            }
            .padding(bottom = bottomPadding)
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .claySurface(
                cornerRadius = cornerRadius,
                topColor = actualTop,
                bottomColor = actualBase,
                shadowColor = actualLip,
                borderColor = buttonBorderColor,
                shadowBlurRadius = 13.dp,
                shadowOffsetY = 6.dp,
                shadowAlpha = if (enabled) 0.38f else 0.20f,
                bottomShadeAlpha = if (enabled) 0.65f else 0.35f,
                topHighlightAlpha = if (enabled) 0.48f else 0.72f,
                isLightFill = false
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        content()
    }
}

/**
 * Compact circular 3D puffy clay icon button (no ripple, soft spring press)
 * without ClayButton's forced full-width layout or wide horizontal padding.
 */
@Composable
fun ClayIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    topColor: Color = ClayBlueTop,
    baseColor: Color = ClayBlue,
    lipColor: Color = ClayBlueLip,
    enabled: Boolean = true,
    size: Dp = 48.dp,
    lipHeight: Dp = 4.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressActive = isPressed && enabled
    val pressProgress by animateFloatAsState(
        targetValue = if (pressActive) 1f else 0f,
        animationSpec = clayPressSpec(pressActive),
        label = "clay_icon_btn_press"
    )

    val actualTop = if (enabled) topColor else ClaySoftTray
    val actualBase = if (enabled) baseColor else ClayBorder
    val actualLip = if (enabled) lipColor else ClayWhiteLip
    val bottomPadding = (lipHeight * 0.6f).coerceAtLeast(2.5.dp)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                val scale = 1f - 0.06f * pressProgress
                scaleX = scale
                scaleY = scale
                translationY = (2.dp * pressProgress).toPx()
            }
            .padding(bottom = bottomPadding)
            .size(size)
            .claySurface(
                cornerRadius = 999.dp,
                topColor = actualTop,
                bottomColor = actualBase,
                shadowColor = actualLip,
                borderColor = Color.White.copy(alpha = if (enabled) 0.55f else 0.75f),
                shadowBlurRadius = 11.dp,
                shadowOffsetY = 5.dp,
                shadowAlpha = if (enabled) 0.36f else 0.20f,
                bottomShadeAlpha = if (enabled) 0.62f else 0.35f,
                topHighlightAlpha = if (enabled) 0.48f else 0.72f,
                isLightFill = false
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                enabled = enabled,
                onClick = onClick
            )
    ) {
        content()
    }
}

/**
 * Formats currency counts compactly for tight badges while keeping exact counts under 10,000.
 */
private val UsIntegerFormat: ThreadLocal<NumberFormat> = object : ThreadLocal<NumberFormat>() {
    override fun initialValue(): NumberFormat = NumberFormat.getIntegerInstance(Locale.US)
}

/**
 * Formats a non-negative integer with US grouping separators using a cached formatter.
 */
fun formatIntegerUs(amount: Int): String {
    val safe = amount.coerceAtLeast(0)
    return UsIntegerFormat.get()?.format(safe) ?: safe.toString()
}

fun formatCompactCurrency(amount: Int): String {
    val safe = amount.coerceAtLeast(0)
    return when {
        safe >= 1_000_000 -> {
            val millions = safe / 1_000_000.0
            val text = String.format(Locale.US, "%.1f", millions).removeSuffix(".0")
            "${text}M"
        }
        safe >= 10_000 -> {
            val thousands = safe / 1_000.0
            val text = String.format(Locale.US, "%.1f", thousands).removeSuffix(".0")
            "${text}k"
        }
        else -> formatIntegerUs(safe)
    }
}

/**
 * Reusable 3D Claymorphism Coin icon drawable.
 */
@Composable
fun ClayCoinIcon(
    size: Dp = 20.dp,
    contentDescription: String? = null,
    modifier: Modifier = Modifier
) {
    Image(
        painter = painterResource(id = R.drawable.ic_clay_coin),
        contentDescription = contentDescription,
        modifier = modifier.size(size)
    )
}

/**
 * Reusable 3D Claymorphism Diamond icon drawable.
 */
@Composable
fun ClayDiamondIcon(
    size: Dp = 20.dp,
    contentDescription: String? = null,
    modifier: Modifier = Modifier
) {
    Image(
        painter = painterResource(id = R.drawable.ic_clay_diamond),
        contentDescription = contentDescription,
        modifier = modifier.size(size)
    )
}

/**
 * Compact puffy Clay balance pill for Coins or Diamonds.
 */
@Composable
fun ClayCurrencyPill(
    amount: Int,
    isDiamond: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = true,
    registerFxAnchor: Boolean = false
) {
    val fx = LocalRewardFxController.current
    val context = LocalContext.current
    val animationsDisabled = remember(context) { isSystemAnimationDisabled(context) }
    val currencyType = if (isDiamond) RewardCurrencyType.DIAMOND else RewardCurrencyType.COIN
    val countUpReq = if (registerFxAnchor) fx.countUpRequestFor(currencyType) else null

    var lastSettledAmount by remember { mutableIntStateOf(amount) }
    var displayedAmount by remember { mutableIntStateOf(amount) }

    LaunchedEffect(amount, countUpReq?.id, animationsDisabled) {
        if (animationsDisabled) {
            displayedAmount = amount
            lastSettledAmount = amount
            if (countUpReq != null) fx.consumeCountUpRequest(currencyType, countUpReq.id)
            return@LaunchedEffect
        }
        val fromAmount = countUpReq?.fromAmount ?: lastSettledAmount
        val toAmount = countUpReq?.targetAmount ?: amount
        if (fromAmount == toAmount) {
            displayedAmount = amount
            lastSettledAmount = amount
            if (countUpReq != null) fx.consumeCountUpRequest(currencyType, countUpReq.id)
            return@LaunchedEffect
        }
        if (countUpReq != null) {
            displayedAmount = fromAmount
            delay(240L)
        }
        val progress = Animatable(0f)
        val durationMs = if (toAmount > fromAmount) 460 else 260
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
        ) {
            displayedAmount = RewardFxMath.interpolateCountUp(fromAmount, toAmount, value)
        }
        displayedAmount = amount
        lastSettledAmount = amount
        if (countUpReq != null) {
            fx.consumeCountUpRequest(currencyType, countUpReq.id)
        }
    }

    val trueExactLabel = remember(amount) { formatIntegerUs(amount) }
    val shownExactLabel = remember(displayedAmount) { formatIntegerUs(displayedAmount) }
    val displayText = if (compact) {
        remember(displayedAmount) { formatCompactCurrency(displayedAmount) }
    } else {
        shownExactLabel
    }
    val semanticLabel = if (isDiamond) "$trueExactLabel Diamonds" else "$trueExactLabel Coins"
    val containerTop = if (isDiamond) ClayDiamondPillTop else ClayCoinPillTop
    val containerBottom = if (isDiamond) ClayBlueContainer else ClayYellowContainer
    val borderTint = if (isDiamond) ClayBlue.copy(alpha = 0.28f) else ClayYellow.copy(alpha = 0.42f)
    val lipTint = if (isDiamond) ClayBlueLip.copy(alpha = 0.22f) else ClayYellowLip.copy(alpha = 0.24f)
    val textColor = if (isDiamond) OnClayBlueContainer else OnClayYellowContainer
    val pillBrush = remember(containerTop, containerBottom) {
        Brush.verticalGradient(listOf(containerTop, containerBottom))
    }
    val iconSize = if (compact) 16.dp else 19.dp
    val fontSize = if (compact) 11.5.sp else 13.sp

    Surface(
        shape = CircleShape,
        color = containerBottom,
        border = BorderStroke(1.dp, borderTint),
        modifier = modifier
            .then(if (registerFxAnchor) Modifier.rewardFxAnchor(fx, currencyType) else Modifier)
            .graphicsLayer {
                if (registerFxAnchor) {
                    val s = fx.pillScale(currencyType)
                    scaleX = s
                    scaleY = s
                }
            }
            .semantics(mergeDescendants = true) {
                contentDescription = semanticLabel
            }
            .drawWithCache {
                val lipOffsetY = 1.5.dp.toPx()
                val cr = CornerRadius(size.height / 2f, size.height / 2f)
                onDrawBehind {
                    drawRoundRect(
                        color = lipTint,
                        topLeft = Offset(0f, lipOffsetY),
                        size = size,
                        cornerRadius = cr
                    )
                }
            }
    ) {
        Row(
            modifier = Modifier
                .background(pillBrush)
                .padding(
                    start = if (compact) 5.dp else 7.dp,
                    end = if (compact) 8.dp else 10.dp,
                    top = if (compact) 3.dp else 4.dp,
                    bottom = if (compact) 3.dp else 4.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isDiamond) {
                ClayDiamondIcon(size = iconSize)
            } else {
                ClayCoinIcon(size = iconSize)
            }
            Text(
                text = displayText,
                fontFamily = FredokaFontFamily,
                fontSize = fontSize,
                lineHeight = fontSize,
                color = textColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Clean pinned Playful Clay Masthead:
 * Left settings gear button · Center app name · Right Coins & Diamonds pills.
 */
@Composable
fun NewspaperMasthead(
    sectionSubtitle: String = "",
    accentColor: Color = ClayBlue,
    accentContainerColor: Color = ClayBlueContainer,
    onAccentContainerColor: Color = OnClayBlueContainer,
    coins: Int? = null,
    diamonds: Int? = null,
    onOpenSettings: () -> Unit = {},
    showProfileIcon: Boolean = false,
    profileAvatarId: String? = null,
    onOpenProfile: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val showBalances = coins != null && diamonds != null
    val appName = stringResource(R.string.app_name)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .zIndex(1f)
            .background(ClayCanvas)
            .statusBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            val wideHeader = maxWidth >= 500.dp
            val titleFontSize = when {
                !showBalances -> 30.sp
                maxWidth < 340.dp -> 19.sp
                maxWidth < 390.dp -> 21.sp
                wideHeader -> 27.sp
                else -> 23.sp
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Left corner: Persistent 3D clay shell — crossfade only the inner icon/avatar
                // so the button's bottom lip never blinks or double-darkens during tab switches.
                HeaderBackButton(
                    onClick = if (showProfileIcon) onOpenProfile else onOpenSettings,
                    modifier = Modifier.testTag(
                        if (showProfileIcon) "header_profile_button" else "header_settings_button"
                    )
                ) {
                    Crossfade(
                        targetState = showProfileIcon,
                        animationSpec = tween(durationMillis = 160),
                        label = "masthead_left_action"
                    ) { isProfile ->
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(30.dp)
                        ) {
                            if (isProfile) {
                                com.example.ui.theme.AvatarArtwork(
                                    avatarId = profileAvatarId?.takeIf { it.isNotBlank() }
                                        ?: com.example.domain.model.AvatarCatalog.DEFAULT_ID,
                                    contentDescription = stringResource(R.string.profile_open_content_description),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = stringResource(R.string.settings_open_content_description),
                                    tint = ClayInk,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }

                // Center: App Name with soft 3D clay extrusion shadow (no tab subtitle capsules)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                ) {
                    Text(
                        text = appName,
                        fontFamily = CherryBombOneFontFamily,
                        fontSize = titleFontSize,
                        letterSpacing = 0.4.sp,
                        color = ClayWhiteLip,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.offset(x = 0.dp, y = 2.5.dp)
                    )
                    Text(
                        text = appName,
                        fontFamily = CherryBombOneFontFamily,
                        fontSize = titleFontSize,
                        letterSpacing = 0.4.sp,
                        color = ClayInk,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Right corner: Coins & Diamonds balance pills (or balanced spacer when hidden)
                if (showBalances) {
                    if (wideHeader) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ClayCurrencyPill(
                                amount = coins,
                                isDiamond = false,
                                compact = true,
                                registerFxAnchor = true,
                                modifier = Modifier.testTag("header_coins_pill")
                            )
                            ClayCurrencyPill(
                                amount = diamonds,
                                isDiamond = true,
                                compact = true,
                                registerFxAnchor = true,
                                modifier = Modifier.testTag("header_diamonds_pill")
                            )
                        }
                    } else {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ClayCurrencyPill(
                                amount = coins,
                                isDiamond = false,
                                compact = true,
                                registerFxAnchor = true,
                                modifier = Modifier.testTag("header_coins_pill")
                            )
                            ClayCurrencyPill(
                                amount = diamonds,
                                isDiamond = true,
                                compact = true,
                                registerFxAnchor = true,
                                modifier = Modifier.testTag("header_diamonds_pill")
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.size(48.dp))
                }
            }
        }

        HorizontalDivider(
            thickness = 1.dp,
            color = ClayBorder.copy(alpha = 0.9f)
        )
    }
}

@Composable
fun GoogleClayBeads(modifier: Modifier = Modifier) {
    val beadColors = listOf(
        ClayBlue to ClayBlueTop,
        ClayRed to ClayRedTop,
        ClayYellow to ClayYellowTop,
        ClayGreen to ClayGreenTop
    )
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        beadColors.forEach { (base, top) ->
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .shadow(2.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(top, base)))
                    .border(0.6.dp, Color.White.copy(alpha = 0.7f), CircleShape)
            )
        }
    }
}

/**
 * Minimalist hairline slider with a clean circular thumb.
 */
@Composable
fun MinimalHairlineSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    label: String,
    valueText: String,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 14f..22f,
    accentColor: Color = ClayBlue,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val minVal = valueRange.start
    val maxVal = valueRange.endInclusive
    val span = (maxVal - minVal).coerceAtLeast(1f)
    val clamped = value.coerceIn(minVal, maxVal)
    val fraction = ((clamped - minVal) / span).coerceIn(0f, 1f)

    var isDragging by remember { mutableStateOf(false) }
    val thumbDiameter by animateDpAsState(
        targetValue = if (isDragging) 17.dp else 13.dp,
        label = "minimal_slider_thumb"
    )
    val density = LocalDensity.current
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (label.isNotEmpty() || valueText.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    fontFamily = FredokaFontFamily,
                    fontSize = 15.sp,
                    color = ClayMutedInk
                )
                Text(
                    text = valueText,
                    fontFamily = FredokaFontFamily,
                    fontSize = 15.5.sp,
                    color = accentColor
                )
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .semantics {
                    contentDescription = label
                    stateDescription = valueText
                }
        ) {
            val totalWidthPx = with(density) { maxWidth.toPx() }
            val padPx = with(density) { 10.dp.toPx() }
            val usableWidthPx = (totalWidthPx - padPx * 2f).coerceAtLeast(1f)

            fun snapFromOffset(x: Float): Float {
                val ratio = ((x - padPx) / usableWidthPx).coerceIn(0f, 1f)
                return (minVal + ratio * span).roundToInt().toFloat().coerceIn(minVal, maxVal)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(minVal, maxVal, usableWidthPx) {
                        val verticalAbortSlop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val downPos = down.position
                            var lastEmitted = Float.NaN
                            var horizontalLocked = false
                            var cancelledByVerticalScroll = false
                            var lastX = downPos.x
                            isDragging = true

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                    ?: break

                                if (change.changedToUpIgnoreConsumed()) {
                                    lastX = change.position.x
                                    if (!cancelledByVerticalScroll) {
                                        change.consume()
                                        val finalVal = snapFromOffset(lastX)
                                        if (finalVal != lastEmitted) {
                                            latestOnValueChange(finalVal)
                                        }
                                        latestOnValueChangeFinished?.invoke()
                                    }
                                    break
                                }

                                if (!change.pressed) {
                                    if (horizontalLocked) {
                                        latestOnValueChangeFinished?.invoke()
                                    }
                                    break
                                }

                                lastX = change.position.x
                                val dx = kotlin.math.abs(lastX - downPos.x)
                                val dy = kotlin.math.abs(change.position.y - downPos.y)

                                if (!horizontalLocked) {
                                    if (dy > verticalAbortSlop && dy > dx * 1.25f) {
                                        cancelledByVerticalScroll = true
                                        isDragging = false
                                        break
                                    }
                                    if (dx > 3f && dx >= dy) {
                                        horizontalLocked = true
                                    }
                                }

                                if (horizontalLocked) {
                                    change.consume()
                                    val snapped = snapFromOffset(lastX)
                                    if (snapped != lastEmitted) {
                                        lastEmitted = snapped
                                        latestOnValueChange(snapped)
                                    }
                                }
                            }
                            isDragging = false
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val centerY = size.height / 2f
                    val startX = padPx
                    val endX = size.width - padPx
                    val thumbX = startX + (endX - startX) * fraction

                    drawLine(
                        color = ClayBorder,
                        start = Offset(startX, centerY),
                        end = Offset(endX, centerY),
                        strokeWidth = 1.8.dp.toPx(),
                        cap = StrokeCap.Round
                    )

                    if (thumbX > startX) {
                        drawLine(
                            color = accentColor,
                            start = Offset(startX, centerY),
                            end = Offset(thumbX, centerY),
                            strokeWidth = 2.2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    drawCircle(
                        color = accentColor,
                        radius = thumbDiameter.toPx() / 2f,
                        center = Offset(thumbX, centerY)
                    )
                }
            }
        }
    }
}

/**
 * Minimalist px text-size slider: thin hairline track with a clean circular thumb.
 */
@Composable
fun MinimalPxSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Text Size",
    valueRange: ClosedFloatingPointRange<Float> = 12f..40f,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val displayPx = value.coerceIn(valueRange.start, valueRange.endInclusive).roundToInt()
    MinimalHairlineSlider(
        value = value,
        onValueChange = onValueChange,
        label = label,
        valueText = "$displayPx px",
        valueRange = valueRange,
        accentColor = ClayBlue,
        modifier = modifier,
        onValueChangeFinished = onValueChangeFinished
    )
}

@Composable
fun EditorialDoubleRule(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(4.dp)
                .clip(CircleShape)
                .background(ClayBlue.copy(alpha = 0.25f))
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(4.dp)
                .clip(CircleShape)
                .background(ClayRed.copy(alpha = 0.25f))
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(4.dp)
                .clip(CircleShape)
                .background(ClayYellow.copy(alpha = 0.35f))
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(4.dp)
                .clip(CircleShape)
                .background(ClayGreen.copy(alpha = 0.25f))
        )
    }
}

@Composable
fun SectionKicker(
    text: String,
    accentColor: Color = ClayBlue,
    modifier: Modifier = Modifier
) {
    Text(
        text = text.uppercase(),
        fontFamily = FredokaFontFamily,
        fontSize = 13.5.sp,
        letterSpacing = 0.5.sp,
        color = accentColor,
        modifier = modifier
    )
}

@androidx.compose.runtime.Immutable
data class NewspaperDockItem(
    val index: Int,
    val label: String,
    val icon: ImageVector,
    val activeColor: Color,
    val activeLipColor: Color,
    val testTag: String
)

/**
 * Floating Google 4-color Puffy Clay bottom navigation pill dock (Hunt | Levels | Daily).
 * Supports tapping, hold-and-drag continuous scrubbing, and horizontal flinging across the dock.
 */
@Composable
fun FloatingNewspaperDock(
    items: List<NewspaperDockItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    pagerProgress: Float? = null,
    pagerProgressProvider: (() -> Float)? = null,
    onScrub: ((Float) -> Unit)? = null
) {
    val density = LocalDensity.current
    var rowWidthPx by remember { mutableIntStateOf(0) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(selectedIndex.toFloat()) }
    val latestSelected by rememberUpdatedState(selectedIndex)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOnScrub by rememberUpdatedState(onScrub)
    val dockRadius = 50.dp

    val maxIndexFloat = items.lastIndex.coerceAtLeast(0).toFloat()
    val animatedFallbackFraction by animateFloatAsState(
        targetValue = selectedIndex.toFloat().coerceIn(0f, maxIndexFloat),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "dock_pill_slide_fraction"
    )
    val latestPagerProgress by rememberUpdatedState(pagerProgress)
    val latestPagerProgressProvider by rememberUpdatedState(pagerProgressProvider)
    val dockScope = rememberCoroutineScope()
    var releaseHandoffJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    // Read only inside draw/graphicsLayer phases so pager swiping causes ZERO dock recompositions.
    val fractionProvider: () -> Float = remember(items.size) {
        {
            val pProvider = latestPagerProgressProvider
            val pFloat = latestPagerProgress
            when {
                isDragging -> dragFraction.coerceIn(0f, maxIndexFloat)
                pProvider != null -> pProvider().coerceIn(0f, maxIndexFloat)
                pFloat != null -> pFloat.coerceIn(0f, maxIndexFloat)
                else -> animatedFallbackFraction.coerceIn(0f, maxIndexFloat)
            }
        }
    }

    // Recompose tab icon/text color only when crossing the rounded integer tab boundary.
    val highlightedIndex by remember(items.size) {
        androidx.compose.runtime.derivedStateOf {
            fractionProvider().roundToInt().coerceIn(0, items.lastIndex.coerceAtLeast(0))
        }
    }

    val gapDp = 4.dp
    val gapPxFloat = with(density) { gapDp.toPx() }
    val segmentWidthPx = if (items.isNotEmpty() && rowWidthPx > 0) {
        ((rowWidthPx.toFloat() - gapPxFloat * (items.size - 1)) / items.size).coerceAtLeast(0f)
    } else 0f
    val segmentWidthDp = with(density) { segmentWidthPx.toDp() }
    val pillStepPx = segmentWidthPx + gapPxFloat

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .claySurface(
                    cornerRadius = dockRadius,
                    topColor = ClayWhite,
                    bottomColor = ClayCardBottom,
                    shadowColor = DefaultClaySkyTint,
                    borderColor = ClayCardBorder,
                    shadowBlurRadius = 16.dp,
                    shadowOffsetY = 7.dp,
                    shadowAlpha = 0.42f,
                    bottomShadeAlpha = 0.42f,
                    topHighlightAlpha = 0.94f,
                    isLightFill = true,
                    borderWidth = 1.2.dp
                )
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { rowWidthPx = it.width }
                    .pointerInput(items.size) {
                        if (items.isEmpty()) return@pointerInput
                        val activeDragSlopPx = viewConfiguration.touchSlop.coerceAtLeast(10.dp.toPx())
                        val inactiveDragSlopPx = 22.dp.toPx()
                        val flickPx = 24.dp.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            releaseHandoffJob?.cancel()
                            val startX = down.position.x
                            val startY = down.position.y
                            val widthPx = rowWidthPx.toFloat().coerceAtLeast(1f)
                            val segW = ((widthPx - gapPxFloat * (items.size - 1)) / items.size).coerceAtLeast(1f)
                            val step = (segW + gapPxFloat).coerceAtLeast(1f)
                            val startSelected = latestSelected.coerceIn(0, items.lastIndex)
                            val touchedIdx = ((startX / widthPx) * items.size)
                                .toInt()
                                .coerceIn(0, items.lastIndex)
                            val isOnActiveTab = touchedIdx == startSelected
                            val dragSlopPx = if (isOnActiveTab) activeDragSlopPx else inactiveDragSlopPx
                            val anchorFraction = if (isOnActiveTab) {
                                startSelected.toFloat()
                            } else {
                                ((startX - segW / 2f) / step).coerceIn(0f, items.lastIndex.toFloat())
                            }

                            var hasDragged = false
                            var lastX = startX

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                    ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                lastX = change.position.x
                                val dxTotal = lastX - startX
                                val dyTotal = change.position.y - startY
                                if (!hasDragged && abs(dxTotal) > dragSlopPx && abs(dxTotal) >= abs(dyTotal) * 0.7f) {
                                    hasDragged = true
                                    isDragging = true
                                }
                                if (hasDragged) {
                                    change.consume()
                                    val nextFraction = (anchorFraction + dxTotal / step)
                                        .coerceIn(0f, items.lastIndex.toFloat())
                                    dragFraction = nextFraction
                                    latestOnScrub?.invoke(nextFraction)
                                }
                            }

                            if (hasDragged) {
                                var targetIdx = dragFraction.roundToInt().coerceIn(0, items.lastIndex)
                                val totalDx = lastX - startX
                                if (targetIdx == startSelected && abs(totalDx) > flickPx) {
                                    targetIdx = if (totalDx > 0f) {
                                        (startSelected + 1).coerceAtMost(items.lastIndex)
                                    } else {
                                        (startSelected - 1).coerceAtLeast(0)
                                    }
                                }
                                latestOnScrub?.invoke(dragFraction)
                                latestOnSelect(targetIdx)
                                releaseHandoffJob?.cancel()
                                releaseHandoffJob = dockScope.launch {
                                    androidx.compose.runtime.withFrameNanos { }
                                    isDragging = false
                                }
                            } else {
                                isDragging = false
                                latestOnSelect(touchedIdx)
                            }
                        }
                    }
            ) {
                // Sliding puffy active clay pill behind the 3 items (layer/draw phase only — zero relayout or recomposition on swipe)
                if (segmentWidthDp > 0.dp) {
                    Box(
                        modifier = Modifier
                            .graphicsLayer { translationX = pillStepPx * fractionProvider() }
                            .width(segmentWidthDp)
                            .height(48.dp)
                            .clip(CircleShape)
                            .drawBehind {
                                val f = fractionProvider()
                                val pillColor = if (items.isNotEmpty()) {
                                    val lowIdx = floor(f).toInt().coerceIn(0, items.lastIndex)
                                    val highIdx = ceil(f).toInt().coerceIn(0, items.lastIndex)
                                    lerp(items[lowIdx].activeColor, items[highIdx].activeColor, (f - lowIdx).coerceIn(0f, 1f))
                                } else {
                                    ClayBlue
                                }
                                drawRect(color = pillColor)
                            }
                            .border(1.dp, Color.White.copy(alpha = 0.48f), CircleShape)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gapDp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEach { item ->
                        val itemHighlighted = item.index == highlightedIndex
                        val iconScale by animateFloatAsState(
                            targetValue = if (itemHighlighted) 1.08f else 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "dock_scale_${item.index}"
                        )
                        val pillFg by animateColorAsState(
                            targetValue = if (itemHighlighted) Color.White else ClayMutedInk,
                            animationSpec = tween(durationMillis = 160),
                            label = "dock_fg_${item.index}"
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .semantics(mergeDescendants = true) {
                                    role = Role.Tab
                                    selected = item.index == selectedIndex
                                    onClick {
                                        onSelect(item.index)
                                        true
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                                .testTag(item.testTag),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label,
                                    tint = pillFg,
                                    modifier = Modifier
                                        .size(19.dp)
                                        .graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        }
                                )
                                Text(
                                    text = item.label,
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 15.sp,
                                    letterSpacing = 0.2.sp,
                                    color = pillFg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Custom 3D-shaded clay topic tile cycling cleanly through Google Blue, Red, Yellow, Green.
 */
data class ClayThemePalette(
    val topColor: Color,
    val baseColor: Color,
    val lipColor: Color,
    val containerColor: Color,
    val onContainerColor: Color,
    val useDarkTextOnFilled: Boolean = false
)

fun clayPaletteForTheme(theme: PassageTheme): ClayThemePalette = when (theme) {
    PassageTheme.MIXED -> ClayThemePalette(ClayBlueTop, ClayBlue, ClayBlueLip, ClayBlueContainer, OnClayBlueContainer)
    PassageTheme.ASTRONOMY -> ClayThemePalette(ClayRedTop, ClayRed, ClayRedLip, ClayRedContainer, OnClayRedContainer)
    PassageTheme.BIOLOGY -> ClayThemePalette(ClayGreenTop, ClayGreen, ClayGreenLip, ClayGreenContainer, OnClayGreenContainer)
    PassageTheme.HISTORY -> ClayThemePalette(ClayYellowTop, ClayYellow, ClayYellowLip, ClayYellowContainer, OnClayYellowContainer, useDarkTextOnFilled = true)
    PassageTheme.LITERATURE -> ClayThemePalette(ClayBlueTop, ClayBlue, ClayBlueLip, ClayBlueContainer, OnClayBlueContainer)
    PassageTheme.TECHNOLOGY -> ClayThemePalette(ClayGreenTop, ClayGreen, ClayGreenLip, ClayGreenContainer, OnClayGreenContainer)
    PassageTheme.WORLD -> ClayThemePalette(ClayRedTop, ClayRed, ClayRedLip, ClayRedContainer, OnClayRedContainer)
    PassageTheme.WORD_SWARM -> ClayThemePalette(ClayBlueTop, ClayBlue, ClayBlueLip, ClayBlueContainer, OnClayBlueContainer)
    PassageTheme.LOREM_IPSUM -> ClayThemePalette(ClayYellowTop, ClayYellow, ClayYellowLip, ClayYellowContainer, OnClayYellowContainer, useDarkTextOnFilled = true)
    PassageTheme.GIBBERISH -> ClayThemePalette(ClayRedTop, ClayRed, ClayRedLip, ClayRedContainer, OnClayRedContainer)
}

@Composable
fun ClayTopicTile(
    theme: PassageTheme,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = clayPaletteForTheme(theme)
    val topColor = if (selected) palette.topColor else ClayWhite
    val bottomColor = if (selected) palette.baseColor else palette.containerColor.copy(alpha = 0.45f)
    val lipColor = if (selected) palette.lipColor else ClayWhiteLip
    val borderColor = if (selected) Color.White.copy(alpha = 0.7f) else Color.White
    val titleColor = when {
        selected && palette.useDarkTextOnFilled -> ClayInk
        selected -> Color.White
        else -> ClayInk
    }
    val subColor = when {
        selected && palette.useDarkTextOnFilled -> ClayInk.copy(alpha = 0.75f)
        selected -> Color.White.copy(alpha = 0.85f)
        else -> palette.onContainerColor
    }

    ClayCard(
        topColor = topColor,
        bottomColor = bottomColor,
        lipColor = lipColor,
        borderColor = borderColor,
        cornerRadius = 20.dp,
        lipHeight = 4.dp,
        onClick = onClick,
        modifier = modifier.heightIn(min = 78.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ClayThemeBadgeIcon(
                theme = theme,
                palette = palette,
                selected = selected,
                modifier = Modifier.size(40.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = theme.shortLabel.uppercase(),
                    fontFamily = FredokaFontFamily,
                    fontSize = 11.5.sp,
                    letterSpacing = 0.5.sp,
                    color = subColor
                )
                Text(
                    text = theme.label,
                    fontFamily = FredokaFontFamily,
                    fontSize = 15.5.sp,
                    color = titleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Custom 3D-shaded clay icon drawn per theme for tactile game feel.
 */
@Composable
fun ClayThemeBadgeIcon(
    theme: PassageTheme,
    palette: ClayThemePalette,
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    val topColor = if (selected) Color.White.copy(alpha = 0.95f) else palette.topColor
    val baseColor = if (selected) Color.White.copy(alpha = 0.80f) else palette.baseColor
    val iconPrimary = if (selected) palette.baseColor else Color.White
    val iconHighlight = if (selected) palette.topColor else Color.White.copy(alpha = 0.9f)

    Box(
        modifier = modifier.drawWithCache {
            val badgeCorner = CornerRadius(14.dp.toPx())
            val shadowOffsetY = 2.dp.toPx()
            val shadowColor = Color.Black.copy(alpha = 0.14f)
            val borderStroke = Stroke(width = 1.dp.toPx())
            val borderColor = Color.White.copy(alpha = 0.7f)
            val bgBrush = Brush.radialGradient(
                colors = listOf(topColor, baseColor),
                center = Offset(size.width * 0.5f, size.height * 0.5f),
                radius = maxOf(size.width, size.height) * 0.68f
            )

            // Match the original centered 24.dp icon glyph coordinate space.
            val iconSizePx = 24.dp.toPx()
            val iconLeft = (size.width - iconSizePx) * 0.5f
            val iconTop = (size.height - iconSizePx) * 0.5f
            val w = iconSizePx
            val h = iconSizePx
            val cx = w * 0.5f
            val cy = h * 0.5f

            val mixedR = w * 0.21f
            val saturnBrush = if (theme == PassageTheme.ASTRONOMY) {
                Brush.radialGradient(
                    colors = listOf(iconHighlight, iconPrimary),
                    center = Offset(cx - w * 0.12f, cy - h * 0.12f),
                    radius = w * 0.34f
                )
            } else null
            val worldBrush = if (theme == PassageTheme.WORLD) {
                Brush.radialGradient(
                    colors = listOf(iconHighlight, iconPrimary),
                    center = Offset(cx, cy),
                    radius = w * 0.38f
                )
            } else null
            val leafPath = if (theme == PassageTheme.BIOLOGY) {
                Path().apply {
                    moveTo(cx - w * 0.32f, cy + h * 0.28f)
                    quadraticTo(cx - w * 0.34f, cy - h * 0.32f, cx + w * 0.34f, cy - h * 0.32f)
                    quadraticTo(cx + w * 0.32f, cy + h * 0.34f, cx - w * 0.32f, cy + h * 0.28f)
                    close()
                }
            } else null

            val ringStroke = Stroke(width = 2.6.dp.toPx())
            val meridianStroke = Stroke(width = 1.8.dp.toPx())
            val lineStrokeWidth = 2.dp.toPx()
            val r4 = CornerRadius(4.dp.toPx())
            val r5 = CornerRadius(5.dp.toPx())
            val r6 = CornerRadius(6.dp.toPx())
            val centerPivot = Offset(cx, cy)

            val blue = ClayBlue
            val red = ClayRed
            val yellow = ClayYellow
            val green = ClayGreen
            val greenLip = ClayGreenLip
            val yellowLip = ClayYellowLip
            val redLip = ClayRedLip

            onDrawBehind {
                // Soft offset shadow replaces hardware RenderNode .shadow() for fast list scrolling.
                drawRoundRect(
                    color = shadowColor,
                    topLeft = Offset(0f, shadowOffsetY),
                    size = size,
                    cornerRadius = badgeCorner
                )
                drawRoundRect(
                    brush = bgBrush,
                    topLeft = Offset.Zero,
                    size = size,
                    cornerRadius = badgeCorner
                )
                drawRoundRect(
                    color = borderColor,
                    topLeft = Offset.Zero,
                    size = size,
                    cornerRadius = badgeCorner,
                    style = borderStroke
                )

                val prevTranslate = drawContext.transform
                prevTranslate.translate(iconLeft, iconTop)
                try {
                    when (theme) {
                        PassageTheme.MIXED -> {
                            drawCircle(blue, mixedR, Offset(cx - mixedR * 0.95f, cy - mixedR * 0.95f))
                            drawCircle(red, mixedR, Offset(cx + mixedR * 0.95f, cy - mixedR * 0.95f))
                            drawCircle(yellow, mixedR, Offset(cx - mixedR * 0.95f, cy + mixedR * 0.95f))
                            drawCircle(green, mixedR, Offset(cx + mixedR * 0.95f, cy + mixedR * 0.95f))
                        }
                        PassageTheme.ASTRONOMY -> {
                            drawCircle(
                                brush = saturnBrush!!,
                                radius = w * 0.28f,
                                center = centerPivot
                            )
                            rotate(-26f, pivot = centerPivot) {
                                drawOval(
                                    color = if (selected) yellow else Color.White.copy(alpha = 0.92f),
                                    topLeft = Offset(cx - w * 0.44f, cy - h * 0.11f),
                                    size = Size(w * 0.88f, h * 0.22f),
                                    style = ringStroke
                                )
                            }
                        }
                        PassageTheme.BIOLOGY -> {
                            drawPath(leafPath!!, color = iconPrimary)
                            drawLine(
                                color = if (selected) Color.White else greenLip,
                                start = Offset(cx - w * 0.28f, cy + h * 0.26f),
                                end = Offset(cx + w * 0.18f, cy - h * 0.16f),
                                strokeWidth = lineStrokeWidth,
                                cap = StrokeCap.Round
                            )
                        }
                        PassageTheme.HISTORY -> {
                            drawRoundRect(
                                color = if (selected) yellowLip else Color.White,
                                topLeft = Offset(cx - w * 0.28f, cy - h * 0.34f),
                                size = Size(w * 0.56f, h * 0.68f),
                                cornerRadius = r5
                            )
                            drawLine(
                                color = if (selected) Color.White else yellowLip,
                                start = Offset(cx - w * 0.14f, cy - h * 0.12f),
                                end = Offset(cx + w * 0.14f, cy - h * 0.12f),
                                strokeWidth = lineStrokeWidth,
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = if (selected) Color.White else yellowLip,
                                start = Offset(cx - w * 0.14f, cy + h * 0.06f),
                                end = Offset(cx + w * 0.14f, cy + h * 0.06f),
                                strokeWidth = lineStrokeWidth,
                                cap = StrokeCap.Round
                            )
                        }
                        PassageTheme.LITERATURE -> {
                            drawRoundRect(
                                color = iconPrimary,
                                topLeft = Offset(cx - w * 0.38f, cy - h * 0.26f),
                                size = Size(w * 0.36f, h * 0.54f),
                                cornerRadius = r4
                            )
                            drawRoundRect(
                                color = iconHighlight,
                                topLeft = Offset(cx + w * 0.02f, cy - h * 0.26f),
                                size = Size(w * 0.36f, h * 0.54f),
                                cornerRadius = r4
                            )
                        }
                        PassageTheme.TECHNOLOGY -> {
                            drawRoundRect(
                                color = iconPrimary,
                                topLeft = Offset(cx - w * 0.26f, cy - h * 0.26f),
                                size = Size(w * 0.52f, h * 0.52f),
                                cornerRadius = r6
                            )
                            drawCircle(
                                color = if (selected) Color.White else greenLip,
                                radius = w * 0.11f,
                                center = centerPivot
                            )
                        }
                        PassageTheme.WORLD -> {
                            drawCircle(
                                brush = worldBrush!!,
                                radius = w * 0.36f,
                                center = centerPivot
                            )
                            drawOval(
                                color = if (selected) Color.White.copy(alpha = 0.85f) else redLip.copy(alpha = 0.6f),
                                topLeft = Offset(cx - w * 0.16f, cy - h * 0.35f),
                                size = Size(w * 0.32f, h * 0.70f),
                                style = meridianStroke
                            )
                        }
                        PassageTheme.WORD_SWARM -> {
                            val c0 = if (selected) blue else Color.White
                            val c1 = if (selected) red else Color.White.copy(alpha = 0.85f)
                            val c2 = if (selected) yellowLip else Color.White
                            val c3 = if (selected) green else Color.White.copy(alpha = 0.88f)
                            drawRoundRect(c0, Offset(cx - w * 0.38f, cy - h * 0.30f), Size(w * 0.42f, h * 0.20f), r4)
                            drawRoundRect(c1, Offset(cx + w * 0.12f, cy - h * 0.30f), Size(w * 0.26f, h * 0.20f), r4)
                            drawRoundRect(c2, Offset(cx - w * 0.38f, cy - h * 0.02f), Size(w * 0.28f, h * 0.20f), r4)
                            drawRoundRect(c3, Offset(cx - w * 0.02f, cy - h * 0.02f), Size(w * 0.40f, h * 0.20f), r4)
                            drawRoundRect(c0, Offset(cx - w * 0.28f, cy + h * 0.24f), Size(w * 0.56f, h * 0.18f), r4)
                        }
                        PassageTheme.LOREM_IPSUM -> {
                            drawRoundRect(
                                color = if (selected) yellowLip else Color.White,
                                topLeft = Offset(cx - w * 0.30f, cy - h * 0.34f),
                                size = Size(w * 0.60f, h * 0.68f),
                                cornerRadius = r5
                            )
                            drawLine(
                                color = if (selected) Color.White else yellowLip,
                                start = Offset(cx - w * 0.16f, cy - h * 0.14f),
                                end = Offset(cx + w * 0.16f, cy - h * 0.14f),
                                strokeWidth = lineStrokeWidth,
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = if (selected) Color.White else yellowLip,
                                start = Offset(cx - w * 0.16f, cy + h * 0.02f),
                                end = Offset(cx + w * 0.10f, cy + h * 0.02f),
                                strokeWidth = lineStrokeWidth,
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = if (selected) Color.White else yellowLip,
                                start = Offset(cx - w * 0.16f, cy + h * 0.18f),
                                end = Offset(cx + w * 0.16f, cy + h * 0.18f),
                                strokeWidth = lineStrokeWidth,
                                cap = StrokeCap.Round
                            )
                        }
                        PassageTheme.GIBBERISH -> {
                            rotate(-12f, pivot = Offset(cx - w * 0.14f, cy)) {
                                drawRoundRect(
                                    color = if (selected) red else Color.White,
                                    topLeft = Offset(cx - w * 0.34f, cy - h * 0.22f),
                                    size = Size(w * 0.34f, h * 0.34f),
                                    cornerRadius = r4
                                )
                            }
                            rotate(14f, pivot = Offset(cx + w * 0.16f, cy + h * 0.08f)) {
                                drawRoundRect(
                                    color = if (selected) blue else redLip,
                                    topLeft = Offset(cx - w * 0.02f, cy - h * 0.08f),
                                    size = Size(w * 0.34f, h * 0.34f),
                                    cornerRadius = r4
                                )
                            }
                        }
                    }
                } finally {
                    prevTranslate.translate(-iconLeft, -iconTop)
                }
            }
        }
    )
}

/**
 * Tactile clay back button for secondary pages (e.g., Paste Your Text).
 */
@Composable
fun HeaderBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressProgress by animateFloatAsState(
        targetValue = if (isPressed) 1f else 0f,
        animationSpec = clayPressSpec(isPressed),
        label = "back_btn_press"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .graphicsLayer {
                val scale = 1f - 0.08f * pressProgress
                scaleX = scale
                scaleY = scale
                translationY = (2.dp * pressProgress).toPx()
            }
            .claySurface(
                cornerRadius = 18.dp,
                topColor = ClayWhite,
                bottomColor = ClayCardBottom,
                shadowColor = DefaultClaySkyTint,
                borderColor = ClayCardBorder,
                shadowBlurRadius = 10.dp,
                shadowOffsetY = 4.dp,
                shadowAlpha = 0.34f,
                bottomShadeAlpha = 0.38f,
                topHighlightAlpha = 0.90f,
                isLightFill = true,
                borderWidth = 1.dp
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        content = content
    )
}

/**
 * Tactile pill-shaped button for confirmation dialogs (secondary/keep-playing/destructive actions).
 * Uses theme tokens, minimum 48.dp touch target, and crisp press-release scaling.
 */
@Composable
fun ClayDialogPill(
    label: String,
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressProgress by animateFloatAsState(
        targetValue = if (isPressed) 1f else 0f,
        animationSpec = clayPressSpec(isPressed),
        label = "dialog_pill_press"
    )
    val scale = 1f - 0.04f * pressProgress

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.2.dp, borderColor),
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = label,
                fontFamily = FredokaFontFamily,
                fontSize = 15.sp,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
