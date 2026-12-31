package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.ReadingFontOption
import com.example.domain.model.ReadingPaperTheme
import com.example.domain.model.ReadingPreferences
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.SectionKicker
import com.example.ui.components.formatIntegerUs
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueContainer
import com.example.ui.theme.ClayBlueLip
import com.example.ui.theme.ClayBlueTileLip
import com.example.ui.theme.ClayBlueTop
import com.example.ui.theme.ClayBorder
import com.example.ui.theme.ClayGreen
import com.example.ui.theme.ClayGreenContainer
import com.example.ui.theme.ClayGreenLip
import com.example.ui.theme.ClayGreenTop
import com.example.ui.theme.ClayInk
import com.example.ui.theme.ClayMutedInk
import com.example.ui.theme.ClaySoftTray
import com.example.ui.theme.ClaySubtleInk
import com.example.ui.theme.ClayWhite
import com.example.ui.theme.ClayYellowLip
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.LocalClayDarkTheme
import com.example.ui.theme.OnClayGreenContainer
import com.example.ui.theme.resolvePalette
import com.example.ui.theme.toFontFamily

@Composable
internal fun ShopCosmeticsSection(
    preferences: ReadingPreferences,
    onSelectTheme: (ReadingPaperTheme) -> Unit,
    onSelectFont: (ReadingFontOption) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Themes, 1 = Fonts
    val isDarkTheme = LocalClayDarkTheme.current
    val activeTheme = preferences.activeReadingTheme
    val activeFont = preferences.activeReadingFont
    val previewPalette = remember(activeTheme, isDarkTheme) {
        activeTheme.resolvePalette(appDarkTheme = isDarkTheme)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionKicker(
            text = stringResource(R.string.shop_cosmetics_kicker),
            accentColor = ClayGreen
        )

        ClayCard(
            topColor = ClayWhite,
            bottomColor = ClayGreenContainer.copy(alpha = 0.28f),
            lipColor = ClayBorder,
            cornerRadius = 24.dp,
            lipHeight = 5.dp,
            modifier = Modifier.testTag("shop_cosmetics_card")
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
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(ClayGreenContainer)
                            .border(1.dp, ClayGreen.copy(alpha = 0.35f), RoundedCornerShape(13.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (selectedTab == 0) Icons.Rounded.Palette else Icons.Rounded.TextFields,
                            contentDescription = null,
                            tint = OnClayGreenContainer,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.shop_cosmetics_title),
                            fontFamily = FredokaFontFamily,
                            fontSize = 19.sp,
                            color = ClayInk
                        )
                        Text(
                            text = stringResource(R.string.shop_cosmetics_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = ClayMutedInk
                        )
                    }
                }

                // Live miniature paper reader preview reflecting currently equipped theme + font
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = previewPalette.backdrop,
                    border = BorderStroke(1.dp, previewPalette.paperEdge),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shop_cosmetics_live_preview")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = previewPalette.paperBg,
                            border = BorderStroke(1.dp, previewPalette.paperEdge),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "${activeTheme.label} · ${activeFont.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.5.sp,
                                    color = previewPalette.mutedInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val previewBefore = stringResource(R.string.shop_cosmetics_preview_before)
                                val previewFound = stringResource(R.string.shop_cosmetics_preview_found)
                                val previewAfter = stringResource(R.string.shop_cosmetics_preview_after)
                                val previewText = remember(previewBefore, previewFound, previewAfter, previewPalette.foundFg) {
                                    buildAnnotatedString {
                                        append(previewBefore)
                                        withStyle(
                                            SpanStyle(
                                                color = previewPalette.foundFg,
                                                fontWeight = FontWeight.Bold
                                            )
                                        ) {
                                            append(previewFound)
                                        }
                                        append(previewAfter)
                                    }
                                }
                                Text(
                                    text = previewText,
                                    fontFamily = activeFont.toFontFamily(),
                                    fontSize = (15.5f * activeFont.sizeScale).sp,
                                    lineHeight = (22f * activeFont.sizeScale.coerceAtLeast(1f)).sp,
                                    color = previewPalette.ink
                                )
                            }
                        }
                    }
                }

                // Compact 2-pill switcher (Themes | Fonts)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ClaySoftTray,
                    border = BorderStroke(1.dp, ClayBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CosmeticTabPill(
                            label = stringResource(R.string.shop_cosmetics_tab_themes),
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("shop_cosmetics_tab_themes")
                        )
                        CosmeticTabPill(
                            label = stringResource(R.string.shop_cosmetics_tab_fonts),
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("shop_cosmetics_tab_fonts")
                        )
                    }
                }

                if (selectedTab == 0) {
                    val rows = ReadingPaperTheme.entries.chunked(2)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowItems.forEach { theme ->
                                    ThemeCosmeticTile(
                                        theme = theme,
                                        owned = preferences.isReadingThemeOwned(theme),
                                        equipped = activeTheme == theme,
                                        currentCoins = preferences.coins,
                                        appDarkTheme = isDarkTheme,
                                        onClick = { onSelectTheme(theme) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (rowItems.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                    val rows = ReadingFontOption.entries.chunked(2)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowItems.forEach { font ->
                                    FontCosmeticTile(
                                        font = font,
                                        owned = preferences.isReadingFontOwned(font),
                                        equipped = activeFont == font,
                                        currentCoins = preferences.coins,
                                        onClick = { onSelectFont(font) },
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
        }
    }
}

@Composable
private fun CosmeticTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) ClayWhite else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, ClayBorder) else null,
        shadowElevation = if (selected) 2.dp else 0.dp,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .semantics { this.selected = selected }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
            Text(
                text = label,
                fontFamily = FredokaFontFamily,
                fontSize = 14.5.sp,
                color = if (selected) ClayInk else ClayMutedInk,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ThemeCosmeticTile(
    theme: ReadingPaperTheme,
    owned: Boolean,
    equipped: Boolean,
    currentCoins: Int,
    appDarkTheme: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = remember(theme, appDarkTheme) { theme.resolvePalette(appDarkTheme) }
    val canAfford = currentCoins >= theme.coinCost

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (equipped) ClayGreenContainer.copy(alpha = 0.65f) else ClaySoftTray,
        border = BorderStroke(
            width = if (equipped) 1.6.dp else 1.dp,
            color = if (equipped) ClayGreen.copy(alpha = 0.7f) else ClayBorder
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Miniature paper swatch
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.backdrop)
                    .border(1.dp, palette.paperEdge, RoundedCornerShape(12.dp))
                    .padding(6.dp),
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
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Aa",
                            fontFamily = FredokaFontFamily,
                            fontSize = 16.sp,
                            color = palette.ink
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(palette.foundFg)
                            )
                            Box(
                                modifier = Modifier
                                    .size(width = 16.dp, height = 6.dp)
                                    .clip(CircleShape)
                                    .background(palette.hintBg)
                            )
                        }
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = theme.label,
                    fontFamily = FredokaFontFamily,
                    fontSize = 14.5.sp,
                    color = ClayInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = theme.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.5.sp,
                    color = ClayMutedInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }

            CosmeticActionButton(
                owned = owned,
                equipped = equipped,
                coinCost = theme.coinCost,
                canAfford = canAfford,
                onClick = onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("shop_theme_${theme.id}_button")
            )
        }
    }
}

@Composable
private fun FontCosmeticTile(
    font: ReadingFontOption,
    owned: Boolean,
    equipped: Boolean,
    currentCoins: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val canAfford = currentCoins >= font.coinCost

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (equipped) ClayGreenContainer.copy(alpha = 0.65f) else ClaySoftTray,
        border = BorderStroke(
            width = if (equipped) 1.6.dp else 1.dp,
            color = if (equipped) ClayGreen.copy(alpha = 0.7f) else ClayBorder
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ClayWhite)
                    .border(
                        1.dp,
                        if (equipped) ClayGreen.copy(alpha = 0.45f) else ClayBlueTileLip.copy(alpha = 0.55f),
                        RoundedCornerShape(12.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Aa Word",
                    fontFamily = font.toFontFamily(),
                    fontSize = (18f * font.sizeScale).sp,
                    color = ClayInk,
                    maxLines = 1
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = font.label,
                    fontFamily = FredokaFontFamily,
                    fontSize = 14.5.sp,
                    color = ClayInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = font.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.5.sp,
                    color = ClayMutedInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }

            CosmeticActionButton(
                owned = owned,
                equipped = equipped,
                coinCost = font.coinCost,
                canAfford = canAfford,
                onClick = onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("shop_font_${font.id}_button")
            )
        }
    }
}

@Composable
private fun CosmeticActionButton(
    owned: Boolean,
    equipped: Boolean,
    coinCost: Int,
    canAfford: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    when {
        equipped -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ClayGreenContainer,
                border = BorderStroke(1.dp, ClayGreen.copy(alpha = 0.5f)),
                modifier = modifier.heightIn(min = 48.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = OnClayGreenContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.shop_cosmetics_equipped),
                        fontFamily = FredokaFontFamily,
                        fontSize = 13.5.sp,
                        color = OnClayGreenContainer,
                        maxLines = 1
                    )
                }
            }
        }

        owned -> {
            ClayButton(
                onClick = onClick,
                topColor = ClayGreenTop,
                baseColor = ClayGreen,
                lipColor = ClayGreenLip,
                cornerRadius = 14.dp,
                lipHeight = 4.dp,
                modifier = modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    text = stringResource(R.string.shop_cosmetics_use),
                    fontFamily = FredokaFontFamily,
                    fontSize = 13.5.sp,
                    color = Color.White,
                    maxLines = 1
                )
            }
        }

        else -> {
            ClayButton(
                onClick = onClick,
                enabled = canAfford,
                topColor = ClayBlueTop,
                baseColor = ClayBlue,
                lipColor = ClayBlueLip,
                cornerRadius = 14.dp,
                lipHeight = 4.dp,
                modifier = modifier.heightIn(min = 48.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_clay_coin),
                        contentDescription = null,
                        modifier = Modifier
                            .size(15.dp)
                            .alpha(if (canAfford) 1f else 0.55f)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = formatIntegerUs(coinCost),
                        fontFamily = FredokaFontFamily,
                        fontSize = 13.5.sp,
                        color = if (canAfford) Color.White else ClayMutedInk,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
