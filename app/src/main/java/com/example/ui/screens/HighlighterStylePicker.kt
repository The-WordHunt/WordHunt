package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.model.HighlighterPreferences
import com.example.domain.model.ReadingFontOption
import com.example.domain.model.ReadingPaperTheme
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueContainer
import com.example.ui.theme.ClayBorder
import com.example.ui.theme.ClayGreen
import com.example.ui.theme.ClayGreenLip
import com.example.ui.theme.ClayGreenTop
import com.example.ui.theme.ClayInk
import com.example.ui.theme.ClayMutedInk
import com.example.ui.theme.ClaySoftTray
import com.example.ui.theme.ClayWhite
import com.example.ui.theme.ClayWhiteLip
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.OnClayBlueContainer
import com.example.ui.theme.formatColorHex
import com.example.ui.theme.pureHueColor
import com.example.ui.theme.resolveCustomHighlighterColor
import com.example.ui.theme.resolveHighlighterStyle
import com.example.ui.theme.resolvePalette
import com.example.ui.theme.toFontFamily
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
internal fun HighlighterStylePickerDialog(
    activePreferences: HighlighterPreferences,
    activeTheme: ReadingPaperTheme,
    activeFont: ReadingFontOption,
    isDarkTheme: Boolean,
    onSave: (HighlighterPreferences) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember { mutableStateOf(activePreferences.sanitized()) }
    // 0 = Hint paragraph highlighter, 1 = Revealer exact word highlighter
    var selectedTab by remember { mutableIntStateOf(0) }

    val palette = remember(activeTheme, isDarkTheme) {
        activeTheme.resolvePalette(appDarkTheme = isDarkTheme)
    }
    val isRevealerTab = selectedTab == 1
    val hintStyle = remember(draft, palette) {
        resolveHighlighterStyle(
            hue = draft.hintHue,
            tint = draft.hintTint,
            tone = draft.hintTone,
            shade = draft.hintShade,
            intensity = draft.hintIntensity,
            paperPalette = palette,
            isRevealer = false
        )
    }
    val revealerStyle = remember(draft, palette) {
        resolveHighlighterStyle(
            hue = draft.revealerHue,
            tint = draft.revealerTint,
            tone = draft.revealerTone,
            shade = draft.revealerShade,
            intensity = draft.revealerIntensity,
            paperPalette = palette,
            isRevealer = true
        )
    }

    val currentHue = if (isRevealerTab) draft.revealerHue else draft.hintHue
    val currentTint = if (isRevealerTab) draft.revealerTint else draft.hintTint
    val currentTone = if (isRevealerTab) draft.revealerTone else draft.hintTone
    val currentShade = if (isRevealerTab) draft.revealerShade else draft.hintShade
    val currentIntensity = if (isRevealerTab) draft.revealerIntensity else draft.hintIntensity
    val minIntensity = if (isRevealerTab) {
        HighlighterPreferences.MIN_REVEALER_INTENSITY
    } else {
        HighlighterPreferences.MIN_HINT_INTENSITY
    }

    val pureHue = remember(currentHue) { pureHueColor(currentHue) }
    val tintedColor = remember(currentHue, currentTint) {
        resolveCustomHighlighterColor(currentHue, currentTint, tone = 0f, shade = 0f)
    }
    val tonedColor = remember(currentHue, currentTint, currentTone) {
        resolveCustomHighlighterColor(currentHue, currentTint, currentTone, shade = 0f)
    }
    val finalColor = remember(currentHue, currentTint, currentTone, currentShade) {
        resolveCustomHighlighterColor(currentHue, currentTint, currentTone, currentShade)
    }
    val finalHex = remember(finalColor) { formatColorHex(finalColor) }

    val hintDot = remember(draft.hintHue, draft.hintTint, draft.hintTone, draft.hintShade) {
        resolveCustomHighlighterColor(draft.hintHue, draft.hintTint, draft.hintTone, draft.hintShade)
    }
    val revealerDot = remember(draft.revealerHue, draft.revealerTint, draft.revealerTone, draft.revealerShade) {
        resolveCustomHighlighterColor(draft.revealerHue, draft.revealerTint, draft.revealerTone, draft.revealerShade)
    }

    fun updateActive(
        hue: Float = currentHue,
        tint: Float = currentTint,
        tone: Float = currentTone,
        shade: Float = currentShade,
        intensity: Float = currentIntensity
    ) {
        draft = if (isRevealerTab) {
            draft.copy(
                revealerHue = HighlighterPreferences.normalizeHue(hue),
                revealerTint = tint.coerceIn(0f, 1f),
                revealerTone = tone.coerceIn(0f, 1f),
                revealerShade = shade.coerceIn(0f, 1f),
                revealerIntensity = intensity.coerceIn(HighlighterPreferences.MIN_REVEALER_INTENSITY, 1f)
            )
        } else {
            draft.copy(
                hintHue = HighlighterPreferences.normalizeHue(hue),
                hintTint = tint.coerceIn(0f, 1f),
                hintTone = tone.coerceIn(0f, 1f),
                hintShade = shade.coerceIn(0f, 1f),
                hintIntensity = intensity.coerceIn(HighlighterPreferences.MIN_HINT_INTENSITY, 1f)
            )
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ClayCard(
            topColor = ClayWhite,
            bottomColor = ClaySoftTray,
            lipColor = ClayWhiteLip,
            cornerRadius = 26.dp,
            lipHeight = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .testTag("highlighter_picker_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
            ) {
                // Pinned Header + Live Preview (stays visible while scrolling Shade/Intensity sliders)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ClayBlueContainer,
                        border = BorderStroke(1.dp, ClayBlue.copy(alpha = 0.35f)),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = null,
                                tint = OnClayBlueContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_highlighter_picker_title),
                            fontFamily = FredokaFontFamily,
                            fontSize = 20.sp,
                            color = ClayInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.settings_highlighter_picker_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = ClayMutedInk,
                            maxLines = 2
                        )
                    }
                }

                // Borderless Live Reader Preview
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = palette.paperBg,
                    border = BorderStroke(1.5.dp, palette.paperEdge),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("highlighter_live_preview")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "LIVE PREVIEW · ${activeTheme.label.uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.mutedInk,
                            letterSpacing = 0.6.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Hint:",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.mutedInk
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = hintStyle.fillColor
                            ) {
                                Text(
                                    text = "look inside this highlighted zone",
                                    fontFamily = activeFont.toFontFamily(),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = hintStyle.textColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Reveal:",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.mutedInk
                            )
                            Text(
                                text = "spot",
                                fontFamily = activeFont.toFontFamily(),
                                fontSize = 14.sp,
                                color = palette.ink
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = revealerStyle.fillColor
                            ) {
                                Text(
                                    text = "treasure",
                                    fontFamily = activeFont.toFontFamily(),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = revealerStyle.textColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Text(
                                text = "fast.",
                                fontFamily = activeFont.toFontFamily(),
                                fontSize = 14.sp,
                                color = palette.ink
                            )
                        }
                    }
                }
                }

                HorizontalDivider(thickness = 1.dp, color = ClayBorder.copy(alpha = 0.55f))

                // Clipped scrollable controls body (never leaks outside popup edges)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .clipToBounds()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                // Segmented Tab Toggle (Hint / Revealer)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ClaySoftTray)
                        .border(1.dp, ClayBorder, RoundedCornerShape(16.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        0 to stringResource(R.string.settings_highlighter_tab_hint),
                        1 to stringResource(R.string.settings_highlighter_tab_revealer)
                    ).forEach { (idx, label) ->
                        val active = selectedTab == idx
                        val dotColor = if (idx == 0) hintDot else revealerDot
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) ClayWhite else Color.Transparent,
                            border = if (active) BorderStroke(1.dp, ClayBorder) else null,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    role = Role.Tab
                                ) { selectedTab = idx }
                                .semantics { selected = active }
                                .testTag(if (idx == 0) "highlighter_tab_hint" else "highlighter_tab_revealer")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                modifier = Modifier.padding(horizontal = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                        .border(1.dp, ClayInk.copy(alpha = 0.25f), CircleShape)
                                )
                                Text(
                                    text = label,
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 14.5.sp,
                                    color = if (active) ClayInk else ClayMutedInk,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Circular Color Spectrum Wheel + Active Swatch Readout
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularColorWheel(
                        hue = currentHue,
                        tint = currentTint,
                        onChange = { nextHue, nextTint ->
                            updateActive(hue = nextHue, tint = nextTint)
                        },
                        modifier = Modifier
                            .size(196.dp)
                            .testTag("highlighter_color_wheel")
                    )

                    Surface(
                        shape = CircleShape,
                        color = ClayWhite,
                        border = BorderStroke(1.dp, ClayBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(finalColor)
                                    .border(1.dp, ClayInk.copy(alpha = 0.25f), CircleShape)
                            )
                            Text(
                                text = finalHex,
                                fontFamily = FredokaFontFamily,
                                fontSize = 13.5.sp,
                                color = ClayInk
                            )
                            Text(
                                text = "· ${currentHue.roundToInt()}°",
                                style = MaterialTheme.typography.labelMedium,
                                color = ClayMutedInk
                            )
                        }
                    }
                }

                // Gradient Sliders: Hue, Tint, Tone, Shade, Intensity (NO border option)
                ColorGradientSlider(
                    label = stringResource(R.string.settings_highlighter_hue_label),
                    valueText = "${currentHue.roundToInt()}°",
                    value = currentHue,
                    valueRange = 0f..360f,
                    gradientColors = remember {
                        listOf(
                            Color(0xFFFF0000),
                            Color(0xFFFFFF00),
                            Color(0xFF00FF00),
                            Color(0xFF00FFFF),
                            Color(0xFF0000FF),
                            Color(0xFFFF00FF),
                            Color(0xFFFF0000)
                        )
                    },
                    thumbColor = pureHue,
                    onValueChange = { updateActive(hue = it) },
                    testTag = "highlighter_hue_slider"
                )

                ColorGradientSlider(
                    label = stringResource(R.string.settings_highlighter_tint_label),
                    valueText = "${(currentTint * 100f).roundToInt()}%",
                    value = currentTint,
                    valueRange = 0f..1f,
                    gradientColors = listOf(pureHue, Color.White),
                    thumbColor = tintedColor,
                    onValueChange = { updateActive(tint = it) },
                    testTag = "highlighter_tint_slider"
                )

                ColorGradientSlider(
                    label = stringResource(R.string.settings_highlighter_tone_label),
                    valueText = "${(currentTone * 100f).roundToInt()}%",
                    value = currentTone,
                    valueRange = 0f..1f,
                    gradientColors = listOf(tintedColor, Color(0xFF808080)),
                    thumbColor = tonedColor,
                    onValueChange = { updateActive(tone = it) },
                    testTag = "highlighter_tone_slider"
                )

                ColorGradientSlider(
                    label = stringResource(R.string.settings_highlighter_shade_label),
                    valueText = "${(currentShade * 100f).roundToInt()}%",
                    value = currentShade,
                    valueRange = 0f..1f,
                    gradientColors = listOf(tonedColor, Color.Black),
                    thumbColor = finalColor,
                    onValueChange = { updateActive(shade = it) },
                    testTag = "highlighter_shade_slider"
                )

                ColorGradientSlider(
                    label = stringResource(R.string.settings_highlighter_intensity_label),
                    valueText = "${(currentIntensity * 100f).roundToInt()}%",
                    value = currentIntensity,
                    valueRange = minIntensity..1f,
                    gradientColors = listOf(finalColor.copy(alpha = 0.2f), finalColor),
                    thumbColor = finalColor,
                    onValueChange = { updateActive(intensity = it) },
                    testTag = "highlighter_intensity_slider"
                )

                Spacer(modifier = Modifier.height(2.dp))
                }

                HorizontalDivider(thickness = 1.dp, color = ClayBorder.copy(alpha = 0.55f))

                // Pinned Actions: Reset + Done
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { draft = HighlighterPreferences.DEFAULT },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("highlighter_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            tint = ClayMutedInk,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = " Reset",
                            fontFamily = FredokaFontFamily,
                            fontSize = 14.5.sp,
                            color = ClayMutedInk
                        )
                    }

                    ClayButton(
                        onClick = {
                            onSave(draft.sanitized())
                            onDismiss()
                        },
                        topColor = ClayGreenTop,
                        baseColor = ClayGreen,
                        lipColor = ClayGreenLip,
                        contentColor = Color.White,
                        cornerRadius = 16.dp,
                        lipHeight = 4.dp,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("highlighter_done_button")
                    ) {
                        Text(
                            text = stringResource(R.string.settings_reading_picker_done),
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
private fun CircularColorWheel(
    hue: Float,
    tint: Float,
    onChange: (hue: Float, tint: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestOnChange = rememberUpdatedState(onChange)
    val sweepColors = remember {
        listOf(
            Color(0xFFFF0000),
            Color(0xFFFFFF00),
            Color(0xFF00FF00),
            Color(0xFF00FFFF),
            Color(0xFF0000FF),
            Color(0xFFFF00FF),
            Color(0xFFFF0000)
        )
    }

    fun pickFromOffset(offset: Offset, width: Float, height: Float) {
        val cx = width / 2f
        val cy = height / 2f
        val radius = minOf(cx, cy)
        if (radius <= 0f) return
        val dx = offset.x - cx
        val dy = offset.y - cy
        val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        val sat = (dist / radius).coerceIn(0f, 1f)
        val angleRad = atan2(dy.toDouble(), dx.toDouble())
        val angleDeg = ((angleRad * 180.0 / PI) + 360.0) % 360.0
        latestOnChange.value(angleDeg.toFloat(), 1f - sat)
    }

    Canvas(
        modifier = modifier
            .clip(CircleShape)
            .semantics { contentDescription = "Circular color spectrum wheel" }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    pickFromOffset(offset, size.width.toFloat(), size.height.toFloat())
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    pickFromOffset(change.position, size.width.toFloat(), size.height.toFloat())
                }
            }
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = minOf(cx, cy)
        val center = Offset(cx, cy)

        // Outer sweep hue gradient
        drawCircle(
            brush = Brush.sweepGradient(colors = sweepColors, center = center),
            radius = radius,
            center = center
        )
        // Radial white center -> transparent outer edge (Tint axis)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White, Color.White.copy(alpha = 0f)),
                center = center,
                radius = radius
            ),
            radius = radius,
            center = center
        )
        // Subtle outer rim
        drawCircle(
            color = Color.Black.copy(alpha = 0.14f),
            radius = radius - 1.dp.toPx(),
            center = center,
            style = Stroke(width = 2.dp.toPx())
        )

        // Thumb indicator positioned at (hue, saturation = 1 - tint)
        val thumbRadius = (1f - tint.coerceIn(0f, 1f)) * (radius - 10.dp.toPx())
        val angleRad = Math.toRadians(hue.toDouble())
        val tx = cx + (cos(angleRad) * thumbRadius).toFloat()
        val ty = cy + (sin(angleRad) * thumbRadius).toFloat()
        val thumbColor = lerp(pureHueColor(hue), Color.White, tint.coerceIn(0f, 1f))

        drawCircle(
            color = Color.Black.copy(alpha = 0.35f),
            radius = 12.dp.toPx(),
            center = Offset(tx, ty)
        )
        drawCircle(
            color = Color.White,
            radius = 10.dp.toPx(),
            center = Offset(tx, ty)
        )
        drawCircle(
            color = thumbColor,
            radius = 7.dp.toPx(),
            center = Offset(tx, ty)
        )
    }
}

@Composable
private fun ColorGradientSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    gradientColors: List<Color>,
    thumbColor: Color,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = ClayInk
            )
            Text(
                text = valueText,
                fontFamily = FredokaFontFamily,
                fontSize = 13.5.sp,
                color = ClayBlue
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .padding(horizontal = 4.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(gradientColors))
                    .border(1.dp, ClayInk.copy(alpha = 0.16f), CircleShape)
            )
            Slider(
                value = value.coerceIn(valueRange.start, valueRange.endInclusive),
                onValueChange = onValueChange,
                valueRange = valueRange,
                colors = SliderDefaults.colors(
                    thumbColor = thumbColor,
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent,
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(testTag)
            )
        }
    }
}
