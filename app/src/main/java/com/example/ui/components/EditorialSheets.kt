package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.PassageFontOption
import com.example.domain.model.ReadingPreferences
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.InkDark
import com.example.ui.theme.SoftTileSurface
import com.example.ui.theme.TealAccent
import com.example.ui.theme.toFontFamily

/**
 * Matches `.fs` + `.fc` + `.fb` from the HTML:
 * 3 tilted font cards (-4deg, 0deg, +4deg) with Teal selected highlight and Coral X / Teal Check buttons.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadingSettingsSheet(
    preferences: ReadingPreferences,
    onFontSizeChange: (Float) -> Unit,
    onFontOptionChange: (PassageFontOption) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val initialFont = remember { preferences.fontOption }
    var tempFont by remember { mutableStateOf(preferences.fontOption) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        contentColor = InkDark,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Choose your font",
                style = MaterialTheme.typography.titleLarge,
                color = InkDark
            )

            // 3 Tilted Font Cards (Fredoka -4deg, Lora 0deg, Caveat +4deg)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val options = PassageFontOption.entries
                options.forEachIndexed { index, option ->
                    val selected = tempFont == option
                    val tilt = when {
                        selected -> 0f
                        index == 0 -> -4f
                        index == 2 -> 4f
                        else -> 0f
                    }
                    TiltedFontCard(
                        option = option,
                        selected = selected,
                        tiltDeg = tilt,
                        onClick = {
                            tempFont = option
                            onFontOptionChange(option)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("font_card_${option.name.lowercase()}")
                    )
                }
            }

            // Font size control
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Text size",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${preferences.fontSizeSp.toInt()} px",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = preferences.fontSizeSp,
                    onValueChange = onFontSizeChange,
                    valueRange = 15f..22f,
                    steps = 6,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.testTag("font_size_slider")
                )
            }

            // Bottom Coral X (cancel) & Teal Check (confirm) matching `.fb`
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = {
                        onFontOptionChange(initialFont)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = CoralAccent,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("font_cancel_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cancel",
                            tint = Color.White
                        )
                    }
                }

                Surface(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(16.dp),
                    color = TealAccent,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("font_confirm_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Apply font",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TiltedFontCard(
    option: PassageFontOption,
    selected: Boolean,
    tiltDeg: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = if (selected) TealAccent else Color.White,
        border = BorderStroke(2.dp, if (selected) TealAccent else SoftTileSurface),
        shadowElevation = if (selected) 8.dp else 4.dp,
        modifier = modifier
            .rotate(tiltDeg)
            .scale(if (selected) 1.06f else 1f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = option.label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Abc",
                fontFamily = option.toFontFamily(),
                fontWeight = FontWeight.Medium,
                fontSize = 32.sp,
                color = if (selected) Color.White else InkDark
            )
            Text(
                text = "WordHunt",
                fontFamily = option.toFontFamily(),
                fontSize = 11.sp,
                color = if (selected) Color.White.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
