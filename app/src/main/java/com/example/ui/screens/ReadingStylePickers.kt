package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.model.ReadingFontOption
import com.example.domain.model.ReadingPaperTheme
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.NoOverscroll
import com.example.ui.components.verticalSpringBounce
import com.example.ui.theme.ClayBorder
import com.example.ui.theme.ClayGreen
import com.example.ui.theme.ClayGreenContainer
import com.example.ui.theme.ClayGreenLip
import com.example.ui.theme.ClayGreenTop
import com.example.ui.theme.ClayInk
import com.example.ui.theme.ClayMutedInk
import com.example.ui.theme.ClaySoftTray
import com.example.ui.theme.ClayWhite
import com.example.ui.theme.ClayWhiteLip
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.OnClayGreenContainer
import com.example.ui.theme.ReadingPaperPalette
import com.example.ui.theme.resolvePalette
import com.example.ui.theme.toFontFamily

@Composable
internal fun ReadingThemePickerDialog(
    activeTheme: ReadingPaperTheme,
    activeFont: ReadingFontOption,
    isDarkTheme: Boolean,
    onSelectTheme: (ReadingPaperTheme) -> Unit,
    onDismiss: () -> Unit
) {
    var draftTheme by remember { mutableStateOf(activeTheme) }
    val previewPalette = remember(draftTheme, isDarkTheme) {
        draftTheme.resolvePalette(appDarkTheme = isDarkTheme)
    }
    val themeRows = remember { ReadingPaperTheme.entries.chunked(2) }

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
                bottomColor = ClaySoftTray,
                lipColor = ClayWhiteLip,
                cornerRadius = 26.dp,
                lipHeight = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .padding(horizontal = 16.dp, vertical = 24.dp)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .testTag("settings_theme_picker_dialog")
            ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(13.dp),
                        color = ClayGreenContainer,
                        border = BorderStroke(1.dp, ClayGreen.copy(alpha = 0.4f)),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = OnClayGreenContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_reading_theme_picker_title),
                            fontFamily = FredokaFontFamily,
                            fontSize = 19.sp,
                            color = ClayInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(
                                R.string.settings_reading_theme_picker_subtitle,
                                ReadingPaperTheme.entries.size
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = ClayMutedInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                LiveReadingStylePreview(
                    palette = previewPalette,
                    theme = draftTheme,
                    font = activeFont
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 360.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clipToBounds()
                ) {
                    NoOverscroll {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalSpringBounce(),
                            contentPadding = PaddingValues(vertical = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(
                                items = themeRows,
                                key = { row -> row.joinToString("_") { it.id } }
                            ) { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowItems.forEach { theme ->
                                        val palette = remember(theme, isDarkTheme) {
                                            theme.resolvePalette(appDarkTheme = isDarkTheme)
                                        }
                                        ThemeOptionCard(
                                            theme = theme,
                                            palette = palette,
                                            activeFont = activeFont,
                                            selected = theme == draftTheme,
                                            onClick = { draftTheme = theme },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (rowItems.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }

                ClayButton(
                    onClick = {
                        if (draftTheme != activeTheme) {
                            onSelectTheme(draftTheme)
                        }
                        onDismiss()
                    },
                    topColor = ClayGreenTop,
                    baseColor = ClayGreen,
                    lipColor = ClayGreenLip,
                    cornerRadius = 16.dp,
                    lipHeight = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_theme_picker_done")
                ) {
                    Text(
                        text = stringResource(R.string.settings_reading_picker_done),
                        fontFamily = FredokaFontFamily,
                        fontSize = 15.5.sp,
                        color = Color.White
                    )
                }
            }
            }
        }
    }
}

@Composable
internal fun ReadingFontPickerDialog(
    activeTheme: ReadingPaperTheme,
    activeFont: ReadingFontOption,
    isDarkTheme: Boolean,
    onSelectFont: (ReadingFontOption) -> Unit,
    onDismiss: () -> Unit
) {
    var draftFont by remember { mutableStateOf(activeFont) }
    val previewPalette = remember(activeTheme, isDarkTheme) {
        activeTheme.resolvePalette(appDarkTheme = isDarkTheme)
    }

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
                bottomColor = ClaySoftTray,
                lipColor = ClayWhiteLip,
                cornerRadius = 26.dp,
                lipHeight = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .padding(horizontal = 16.dp, vertical = 24.dp)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .testTag("settings_font_picker_dialog")
            ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(13.dp),
                        color = ClayGreenContainer,
                        border = BorderStroke(1.dp, ClayGreen.copy(alpha = 0.4f)),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.TextFields,
                                contentDescription = null,
                                tint = OnClayGreenContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_reading_font_picker_title),
                            fontFamily = FredokaFontFamily,
                            fontSize = 19.sp,
                            color = ClayInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(
                                R.string.settings_reading_font_picker_subtitle,
                                ReadingFontOption.entries.size
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = ClayMutedInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                LiveReadingStylePreview(
                    palette = previewPalette,
                    theme = activeTheme,
                    font = draftFont
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 360.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clipToBounds()
                ) {
                    NoOverscroll {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalSpringBounce(),
                            contentPadding = PaddingValues(vertical = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(
                                items = ReadingFontOption.entries,
                                key = { it.id }
                            ) { font ->
                                FontOptionRow(
                                    font = font,
                                    palette = previewPalette,
                                    selected = font == draftFont,
                                    onClick = { draftFont = font }
                                )
                            }
                        }
                    }
                }

                ClayButton(
                    onClick = {
                        if (draftFont != activeFont) {
                            onSelectFont(draftFont)
                        }
                        onDismiss()
                    },
                    topColor = ClayGreenTop,
                    baseColor = ClayGreen,
                    lipColor = ClayGreenLip,
                    cornerRadius = 16.dp,
                    lipHeight = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_font_picker_done")
                ) {
                    Text(
                        text = stringResource(R.string.settings_reading_picker_done),
                        fontFamily = FredokaFontFamily,
                        fontSize = 15.5.sp,
                        color = Color.White
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun LiveReadingStylePreview(
    palette: ReadingPaperPalette,
    theme: ReadingPaperTheme,
    font: ReadingFontOption
) {
    val before = stringResource(R.string.settings_reading_preview_before)
    val found = stringResource(R.string.settings_reading_preview_found)
    val after = stringResource(R.string.settings_reading_preview_after)
    val previewText = remember(before, found, after, palette.foundFg) {
        buildAnnotatedString {
            append(before.trim())
            append(' ')
            withStyle(SpanStyle(color = palette.foundFg, fontWeight = FontWeight.Bold)) {
                append(found.trim())
            }
            append(' ')
            append(after.trim())
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = palette.backdrop,
        border = BorderStroke(1.dp, palette.paperEdge),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_reading_live_preview")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.paperBg,
                border = BorderStroke(1.dp, palette.paperEdge),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "${theme.label} · ${font.label}",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.5.sp,
                        color = palette.mutedInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = previewText,
                        fontFamily = font.toFontFamily(),
                        fontSize = (15.5f * font.sizeScale).sp,
                        lineHeight = (22f * font.sizeScale.coerceAtLeast(1f)).sp,
                        color = palette.ink
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeOptionCard(
    theme: ReadingPaperTheme,
    palette: ReadingPaperPalette,
    activeFont: ReadingFontOption,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) ClayGreenContainer.copy(alpha = 0.65f) else ClayWhite,
        border = BorderStroke(
            width = if (selected) 1.8.dp else 1.dp,
            color = if (selected) ClayGreen else ClayBorder
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .semantics { this.selected = selected }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            )
            .testTag("settings_theme_option_${theme.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(palette.backdrop)
                    .border(1.dp, palette.paperEdge, RoundedCornerShape(11.dp))
                    .padding(5.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = palette.paperBg,
                    border = BorderStroke(1.dp, palette.paperEdge),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Aa",
                            fontFamily = activeFont.toFontFamily(),
                            fontSize = (15.5f * activeFont.sizeScale.coerceIn(0.9f, 1.1f)).sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.ink
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(palette.foundFg)
                            )
                            Box(
                                modifier = Modifier
                                    .size(width = 14.dp, height = 5.dp)
                                    .clip(CircleShape)
                                    .background(palette.hintBg)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = theme.label,
                        fontFamily = FredokaFontFamily,
                        fontSize = 14.sp,
                        color = if (selected) OnClayGreenContainer else ClayInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = theme.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = ClayMutedInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(ClayGreen),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = stringResource(R.string.settings_reading_selected_badge),
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FontOptionRow(
    font: ReadingFontOption,
    palette: ReadingPaperPalette,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) ClayGreenContainer.copy(alpha = 0.65f) else ClayWhite,
        border = BorderStroke(
            width = if (selected) 1.8.dp else 1.dp,
            color = if (selected) ClayGreen else ClayBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(16.dp))
            .semantics { this.selected = selected }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            )
            .testTag("settings_font_option_${font.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(11.dp),
                color = palette.paperBg,
                border = BorderStroke(1.dp, palette.paperEdge),
                modifier = Modifier.size(width = 58.dp, height = 46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "Aa",
                        fontFamily = font.toFontFamily(),
                        fontSize = (18f * font.sizeScale.coerceIn(0.88f, 1.16f)).sp,
                        color = palette.ink,
                        maxLines = 1
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = font.label,
                        fontFamily = FredokaFontFamily,
                        fontSize = 15.sp,
                        color = if (selected) OnClayGreenContainer else ClayInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "· ${font.subtitle}",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.5.sp,
                        color = ClayMutedInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = stringResource(R.string.settings_reading_font_sample),
                    fontFamily = font.toFontFamily(),
                    fontSize = (13.5f * font.sizeScale).sp,
                    color = ClayInk.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(ClayGreen),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.settings_reading_selected_badge),
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}
