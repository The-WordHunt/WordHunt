package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.RestartAlt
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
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
import com.example.domain.model.HighlighterColorPreset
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
import com.example.ui.theme.resolveHighlighterStyle
import com.example.ui.theme.resolvePalette
import com.example.ui.theme.swatchColor
import com.example.ui.theme.toFontFamily
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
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
            preset = draft.hintColor,
            intensity = draft.hintIntensity,
            contrast = draft.hintContrast,
            paperPalette = palette,
            isRevealer = false
        )
    }
    val revealerStyle = remember(draft, palette) {
        resolveHighlighterStyle(
            preset = draft.revealerColor,
            intensity = draft.revealerIntensity,
            contrast = draft.revealerContrast,
            paperPalette = palette,
            isRevealer = true
        )
    }

    val currentColor = if (isRevealerTab) draft.revealerColor else draft.hintColor
    val currentIntensity = if (isRevealerTab) draft.revealerIntensity else draft.hintIntensity
    val currentContrast = if (isRevealerTab) draft.revealerContrast else draft.hintContrast
    val minIntensity = if (isRevealerTab) {
        HighlighterPreferences.MIN_REVEALER_INTENSITY
    } else {
        HighlighterPreferences.MIN_HINT_INTENSITY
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
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .testTag("highlighter_picker_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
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

                // Live Reader Preview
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
                                color = hintStyle.fillColor,
                                border = if (hintStyle.borderWidthDp > 0f) {
                                    BorderStroke(hintStyle.borderWidthDp.dp, hintStyle.borderColor)
                                } else {
                                    null
                                }
                            ) {
                                Text(
                                    text = "look inside this highlighted zone",
                                    fontFamily = activeFont.toFontFamily(),
                                    fontSize = 14.sp,
                                    fontWeight = if (hintStyle.isBoldText) FontWeight.SemiBold else FontWeight.Normal,
                                    color = hintStyle.textColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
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
                                color = revealerStyle.fillColor,
                                border = if (revealerStyle.borderWidthDp > 0f) {
                                    BorderStroke(revealerStyle.borderWidthDp.dp, revealerStyle.borderColor)
                                } else {
                                    null
                                }
                            ) {
                                Text(
                                    text = "treasure",
                                    fontFamily = activeFont.toFontFamily(),
                                    fontSize = 14.sp,
                                    fontWeight = if (revealerStyle.isBoldText) FontWeight.Bold else FontWeight.Normal,
                                    color = revealerStyle.textColor,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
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
                        val dotColor = if (idx == 0) {
                            draft.hintColor.swatchColor(palette.isDarkSurface)
                        } else {
                            draft.revealerColor.swatchColor(palette.isDarkSurface)
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) ClayWhite else Color.Transparent,
                            border = if (active) BorderStroke(1.dp, ClayBorder) else null,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(role = Role.Tab) { selectedTab = idx }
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
                                        .size(12.dp)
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

                // Color Swatches
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${stringResource(R.string.settings_highlighter_color_label)}: ${currentColor.label}",
                        style = MaterialTheme.typography.labelLarge,
                        color = ClayInk
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HighlighterColorPreset.entries.forEach { preset ->
                            val swatch = preset.swatchColor(palette.isDarkSurface)
                            val isSelected = currentColor == preset
                            val checkTint = if (swatch.luminance() > 0.45f) Color(0xFF10141C) else Color.White
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(
                                        width = if (isSelected) 3.dp else 1.5.dp,
                                        color = if (isSelected) ClayInk else ClayBorder,
                                        shape = CircleShape
                                    )
                                    .clickable(role = Role.RadioButton) {
                                        draft = if (isRevealerTab) {
                                            draft.copy(revealerColorId = preset.id)
                                        } else {
                                            draft.copy(hintColorId = preset.id)
                                        }
                                    }
                                    .semantics {
                                        selected = isSelected
                                        contentDescription = "${preset.label} highlighter color"
                                    }
                                    .testTag("highlighter_color_${preset.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = checkTint,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Intensity Slider
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.settings_highlighter_intensity_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = ClayInk
                        )
                        Text(
                            text = "${(currentIntensity * 100f).roundToInt()}%",
                            fontFamily = FredokaFontFamily,
                            fontSize = 14.sp,
                            color = ClayBlue
                        )
                    }
                    Slider(
                        value = currentIntensity,
                        onValueChange = { next ->
                            draft = if (isRevealerTab) {
                                draft.copy(revealerIntensity = next.coerceIn(minIntensity, 1.0f))
                            } else {
                                draft.copy(hintIntensity = next.coerceIn(minIntensity, 1.0f))
                            }
                        },
                        valueRange = minIntensity..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = ClayBlue,
                            activeTrackColor = ClayBlue,
                            inactiveTrackColor = ClayBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("highlighter_intensity_slider")
                    )
                }

                // Contrast & Border Slider
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.settings_highlighter_contrast_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = ClayInk
                        )
                        Text(
                            text = "${(currentContrast * 100f).roundToInt()}%",
                            fontFamily = FredokaFontFamily,
                            fontSize = 14.sp,
                            color = ClayBlue
                        )
                    }
                    Slider(
                        value = currentContrast,
                        onValueChange = { next ->
                            draft = if (isRevealerTab) {
                                draft.copy(revealerContrast = next.coerceIn(0.0f, 1.0f))
                            } else {
                                draft.copy(hintContrast = next.coerceIn(0.0f, 1.0f))
                            }
                        },
                        valueRange = 0.0f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = ClayBlue,
                            activeTrackColor = ClayBlue,
                            inactiveTrackColor = ClayBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("highlighter_contrast_slider")
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                // Actions: Reset + Done
                Row(
                    modifier = Modifier.fillMaxWidth(),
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
