package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageFontOption
import com.example.domain.model.PassageTheme
import com.example.domain.model.ReadingPreferences
import com.example.domain.model.TargetDisplayMode
import com.example.ui.LoadingUiState
import com.example.ui.components.CurvedCrimsonHeader
import com.example.ui.components.ReadingSettingsSheet
import com.example.ui.components.TactileSquircleButton
import com.example.ui.components.WordHuntTileLogo
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.FoundEmerald
import com.example.ui.theme.FoundEmeraldContainer
import com.example.ui.theme.HintGoldContainer
import com.example.ui.theme.OnHintGoldContainer

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    curatedPassages: List<PassageDocument>,
    recentCachedPassages: List<PassageDocument>,
    preferences: ReadingPreferences,
    loadingState: LoadingUiState,
    onPlayJourney: () -> Unit,
    onPlayCustom: () -> Unit,
    onPlaySpecificPassage: (PassageDocument) -> Unit,
    onOpenPasteText: () -> Unit,
    onUpdateFontSize: (Float) -> Unit,
    onUpdateFontOption: (PassageFontOption) -> Unit,
    onUpdateCustomLevel: (Int) -> Unit,
    onUpdateTheme: (PassageTheme) -> Unit,
    onUpdateDisplayMode: (TargetDisplayMode) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Level Journey, 1 = Custom Play
    var showFontSheet by remember { mutableStateOf(false) }

    val journeySpec = remember(preferences.journeyLevel) {
        LevelSpec.forJourneyLevel(preferences.journeyLevel)
    }
    val customSpec = remember(preferences.customLevel, preferences.displayMode) {
        LevelSpec.forCustomDifficulty(preferences.customLevel, preferences.displayMode)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            HomeBottomPlayDock(
                isJourneyTab = selectedTab == 0,
                onSwitchTab = { selectedTab = if (selectedTab == 0) 1 else 0 },
                onPlay = { if (selectedTab == 0) onPlayJourney() else onPlayCustom() },
                onOpenFonts = { showFontSheet = true }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .align(Alignment.TopCenter),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Top Curved Crimson Zone inspired by screenshot
                item {
                    CurvedCrimsonHeader(curveDepth = 28.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 24.dp, vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            WordHuntTileLogo()

                            // Mode Switcher Pills inside Curved Crimson Arc
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.18f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    HomeTabPill(
                                        label = "Level Journey",
                                        selected = selectedTab == 0,
                                        onClick = { selectedTab = 0 },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("tab_level_journey")
                                    )
                                    HomeTabPill(
                                        label = "Custom Play",
                                        selected = selectedTab == 1,
                                        onClick = { selectedTab = 1 },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("tab_custom_play")
                                    )
                                }
                            }

                            if (selectedTab == 0) {
                                // Journey Level + Streak Hero Summary
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "LEVEL ${journeySpec.levelNumber}",
                                        style = MaterialTheme.typography.displayLarge,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "${journeySpec.tierName} Tier · ${journeySpec.targetWordCount} words · ~${journeySpec.maxPassageWords}w passage",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.9f)
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = HintGoldContainer
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.LocalFireDepartment,
                                                    contentDescription = "Streak",
                                                    tint = OnHintGoldContainer,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = "${preferences.streakDays} Day Streak",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = OnHintGoldContainer
                                                )
                                            }
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.White.copy(alpha = 0.2f)
                                        ) {
                                            Text(
                                                text = "${preferences.totalSolved} Solved",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            } else {
                                // Custom Play Hero Summary
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = preferences.selectedTheme.label,
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "Level ${customSpec.levelNumber} (${customSpec.tierName}) · ${customSpec.targetWordCount} words · ${preferences.displayMode.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.9f)
                                    )
                                }
                            }
                        }
                    }
                }

                if (selectedTab == 0) {
                    // JOURNEY LADDER (1 to 500+ Procedural Levels)
                    item {
                        Column(
                            modifier = Modifier.padding(horizontal = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "ENDLESS LEVEL LADDER (1–500+)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold
                            )
                            val startLvl = (preferences.journeyLevel - 1).coerceAtLeast(1)
                            val ladderLevels = (startLvl..(startLvl + 5)).toList()
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(vertical = 4.dp)
                            ) {
                                items(ladderLevels) { lvl ->
                                    val isDone = lvl < preferences.journeyLevel
                                    val isCurrent = lvl == preferences.journeyLevel
                                    LevelLadderChip(
                                        level = lvl,
                                        isCompleted = isDone,
                                        isCurrent = isCurrent
                                    )
                                }
                            }
                            Text(
                                text = "Unlocks across levels: Direct words → Missing letters & Jumbled → Synonyms, Antonyms, Definitions & Rhymes.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Paste Text quick entry + Offline starter list
                    item {
                        Column(
                            modifier = Modifier.padding(horizontal = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            PasteRowCard(onClick = onOpenPasteText)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "QUICK READS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold
                            )
                            val quickList = (recentCachedPassages + curatedPassages).distinctBy { it.id }.take(5)
                            quickList.forEachIndexed { idx, doc ->
                                QuickPassageRow(
                                    document = doc,
                                    onClick = { onPlaySpecificPassage(doc) }
                                )
                                if (idx < quickList.lastIndex) {
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // CUSTOM PLAY CONFIGURATION
                    item {
                        Column(
                            modifier = Modifier.padding(horizontal = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            // 1. Theme Picker
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "CHOOSE THEME",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PassageTheme.entries.forEach { theme ->
                                        val selected = preferences.selectedTheme == theme
                                        MinimalChoiceChip(
                                            label = theme.shortLabel,
                                            selected = selected,
                                            onClick = { onUpdateTheme(theme) },
                                            modifier = Modifier.testTag("theme_chip_${theme.name.lowercase()}")
                                        )
                                    }
                                }
                            }

                            // 2. Player-Set Level (1..10)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "SET YOUR LEVEL",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Level ${preferences.customLevel} · ${customSpec.tierName}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Slider(
                                    value = preferences.customLevel.toFloat(),
                                    onValueChange = { onUpdateCustomLevel(it.toInt()) },
                                    valueRange = 1f..10f,
                                    steps = 8,
                                    colors = SliderDefaults.colors(
                                        thumbColor = MaterialTheme.colorScheme.primary,
                                        activeTrackColor = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier.testTag("custom_level_slider")
                                )
                                Text(
                                    text = "${customSpec.targetWordCount} hidden words inside up to ${customSpec.maxPassageWords} words",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            // 3. Word Clue Mode
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "CLUE STYLE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    TargetDisplayMode.entries.forEach { mode ->
                                        val selected = preferences.displayMode == mode
                                        MinimalChoiceChip(
                                            label = mode.label,
                                            selected = selected,
                                            onClick = { onUpdateDisplayMode(mode) },
                                            modifier = Modifier.testTag("clue_mode_${mode.name.lowercase()}")
                                        )
                                    }
                                }
                            }

                            PasteRowCard(onClick = onOpenPasteText)
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }

            if (loadingState.isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.9f))
                        .clickable(enabled = false) {},
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.5.dp
                        )
                        Text(
                            text = loadingState.statusText,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }
        }
    }

    if (showFontSheet) {
        ReadingSettingsSheet(
            preferences = preferences,
            onFontSizeChange = onUpdateFontSize,
            onFontOptionChange = onUpdateFontOption,
            onDismiss = { showFontSheet = false }
        )
    }
}

@Composable
private fun HomeBottomPlayDock(
    isJourneyTab: Boolean,
    onSwitchTab: () -> Unit,
    onPlay: () -> Unit,
    onOpenFonts: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .padding(horizontal = 28.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        TactileSquircleButton(
            onClick = onSwitchTab,
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .size(54.dp)
                .testTag("dock_switch_mode_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = if (isJourneyTab) "Custom Play" else "Level Journey",
                tint = EspressoInk
            )
        }

        TactileSquircleButton(
            onClick = onPlay,
            containerColor = MaterialTheme.colorScheme.surface,
            cornerRadius = 20.dp,
            modifier = Modifier
                .width(124.dp)
                .height(60.dp)
                .testTag("play_featured_button")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = stringResource(R.string.action_play),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = EspressoInk
                )
            }
        }

        TactileSquircleButton(
            onClick = onOpenFonts,
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .size(54.dp)
                .testTag("home_settings_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.FontDownload,
                contentDescription = stringResource(R.string.label_reading_settings),
                tint = EspressoInk
            )
        }
    }
}

@Composable
private fun HomeTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) Color.White else Color.Transparent,
        modifier = modifier.height(38.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.9f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun LevelLadderChip(
    level: Int,
    isCompleted: Boolean,
    isCurrent: Boolean
) {
    val bg = when {
        isCurrent -> MaterialTheme.colorScheme.primary
        isCompleted -> FoundEmeraldContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val border = when {
        isCurrent -> EspressoInk
        isCompleted -> FoundEmerald.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val textColor = when {
        isCurrent -> Color.White
        isCompleted -> FoundEmerald
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(if (isCurrent) 1.6.dp else 1.dp, border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            when {
                isCompleted -> Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Solved",
                    tint = textColor,
                    modifier = Modifier.size(15.dp)
                )
                !isCurrent -> Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "Upcoming",
                    tint = textColor.copy(alpha = 0.7f),
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = "Lv $level",
                style = MaterialTheme.typography.labelLarge,
                color = textColor,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun MinimalChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier.height(38.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun PasteRowCard(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("paste_text_button")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ContentPaste,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.action_paste_text),
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "Turn any pasted article or story into a puzzle",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun QuickPassageRow(
    document: PassageDocument,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp)
            .testTag("passage_card_${document.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = "${document.theme.shortLabel.uppercase()} · ${document.wordCount} WORDS",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = document.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = "Play ${document.title}",
            tint = MaterialTheme.colorScheme.primary
        )
    }
}
