package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.PassageFontOption
import com.example.domain.model.ReadingPreferences
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EditorialInk
import com.example.ui.theme.MutedInk
import com.example.ui.theme.SoftTileSurface
import com.example.ui.theme.WarmOutline
import com.example.ui.theme.toFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadingSettingsSheet(
    preferences: ReadingPreferences,
    onFontSizeChange: (Float) -> Unit,
    onFontOptionChange: (PassageFontOption) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        contentColor = EditorialInk,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SectionKicker(text = "Typography & Print Desk")
            Text(
                text = "Reading Font & Size",
                style = MaterialTheme.typography.headlineMedium,
                color = EditorialInk
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PassageFontOption.entries.forEach { option ->
                    val selected = preferences.fontOption == option
                    Surface(
                        onClick = { onFontOptionChange(option) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) EditorialInk else SoftTileSurface,
                        border = BorderStroke(1.dp, if (selected) EditorialInk else WarmOutline),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("font_card_${option.name.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Aa",
                                fontFamily = option.toFontFamily(),
                                fontWeight = FontWeight.Bold,
                                fontSize = 26.sp,
                                color = if (selected) Color.White else EditorialInk
                            )
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) Color.White else EditorialInk
                            )
                            Text(
                                text = option.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 10.sp,
                                color = if (selected) Color.White.copy(alpha = 0.8f) else MutedInk
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Print Size",
                        style = MaterialTheme.typography.labelLarge,
                        color = MutedInk
                    )
                    Text(
                        text = "${preferences.fontSizeSp.toInt()} pt",
                        style = MaterialTheme.typography.labelLarge,
                        color = CrimsonPrimary
                    )
                }
                Slider(
                    value = preferences.fontSizeSp,
                    onValueChange = onFontSizeChange,
                    valueRange = 14f..22f,
                    steps = 7,
                    colors = SliderDefaults.colors(
                        thumbColor = EditorialInk,
                        activeTrackColor = EditorialInk
                    ),
                    modifier = Modifier.testTag("font_size_slider")
                )
            }

            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EditorialInk,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("font_confirm_button")
            ) {
                Text(
                    text = "DONE",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
