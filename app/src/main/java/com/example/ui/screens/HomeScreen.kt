package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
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
import com.example.ui.components.ChunkyCenterButton
import com.example.ui.components.CurvedCrimsonHeader
import com.example.ui.components.ReadingSettingsSheet
import com.example.ui.components.SoftSideDockButton
import com.example.ui.components.WordHuntTileLogo
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.InkDark
import com.example.ui.theme.SoftTileSurface
import com.example.ui.theme.TealAccent
import com.example.ui.theme.WarmGoldAccent
import com.example.ui.theme.WarmTanAccent
import androidx.compose.runtime.mutableStateOf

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
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Level Journey (s-home), 1 = Themes & Custom (s-lib)
    var showFontSheet by remember { mutableStateOf(false) }

    BackHandler(enabled = selectedTab == 1) {
        selectedTab = 0
    }

    val journeySpec = remember(preferences.journeyLevel) {
        LevelSpec.forJourneyLevel(preferences.journeyLevel)
    }
    val customSpec = remember(preferences.customLevel, preferences.displayMode) {
        LevelSpec.forCustomDifficulty(preferences.customLevel, preferences.displayMode)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            HomeHtmlDockBar(
                selectedTab = selectedTab,
                onSelectThemesTab = { selectedTab = 1 },
                onSelectHomeTab = { selectedTab = 0 },
                onPlay = { if (selectedTab == 0) onPlayJourney() else onPlayCustom() }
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
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                if (selectedTab == 0) {
                    // ==================== SCREEN 1: LEVEL JOURNEY (HTML #s-home) ====================
                    item {
                        CurvedCrimsonHeader(archHeight = 32.dp) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .padding(horizontal = 20.dp)
                                    .padding(top = 12.dp, bottom = 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                // Top bar: Centered WordHunt Logo + Subtle Aa button on right
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    WordHuntTileLogo(
                                        modifier = Modifier.align(Alignment.Center)
                                    )
                                    Surface(
                                        onClick = { showFontSheet = true },
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color.White.copy(alpha = 0.22f),
                                        contentColor = Color.White,
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .size(40.dp)
                                            .testTag("home_settings_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "Aa",
                                                fontFamily = FredokaFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = "Level Journey",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White
                                )

                                // HTML `.podium` adapted for WordHunt stats: Streak | Current Level | Solved
                                JourneyPodiumRow(
                                    level = journeySpec.levelNumber,
                                    tierName = journeySpec.tierName,
                                    streakDays = preferences.streakDays,
                                    totalSolved = preferences.totalSolved
                                )

                                // HTML `.rank` + `.rank.you` style info rows
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    JourneyRankPill(
                                        badgeText = "${journeySpec.targetWordCount}",
                                        title = "Hidden Words · ${journeySpec.tierName}",
                                        trailing = "~${journeySpec.maxPassageWords}w",
                                        highlighted = false
                                    )
                                    JourneyRankPill(
                                        badgeText = "Lv",
                                        title = "Up Next: Level ${journeySpec.levelNumber} Challenge",
                                        trailing = "PLAY",
                                        highlighted = true,
                                        onClick = onPlayJourney
                                    )
                                }
                            }
                        }
                    }

                    // Body section overlapping neatly right below arch
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .offset(y = (-8).dp)
                                .padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(
                                text = "Continue puzzle",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            // HTML `.cont` Continue Puzzle Card
                            ContinuePuzzleCard(
                                journeySpec = journeySpec,
                                onClick = onPlayJourney
                            )

                            // Endless Level Ladder (1-500+)
                            val startLvl = (preferences.journeyLevel - 1).coerceAtLeast(1)
                            val ladderLevels = (startLvl..(startLvl + 5)).toList()
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Level ladder (1–500+)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(ladderLevels) { lvl ->
                                        LevelLadderPill(
                                            level = lvl,
                                            isCompleted = lvl < preferences.journeyLevel,
                                            isCurrent = lvl == preferences.journeyLevel
                                        )
                                    }
                                }
                            }

                            // Paste Your Own Text Card
                            PasteTextBannerCard(onClick = onOpenPasteText)

                            // Quick Reads list
                            val quickList = (recentCachedPassages + curatedPassages)
                                .distinctBy { it.id }
                                .take(4)

                            if (quickList.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = "Quick reads",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    quickList.forEach { doc ->
                                        QuickReadCard(
                                            document = doc,
                                            onClick = { onPlaySpecificPassage(doc) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // ==================== SCREEN 2: THEMES & CUSTOM (HTML #s-lib) ====================
                    item {
                        CurvedCrimsonHeader(archHeight = 28.dp) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .padding(horizontal = 20.dp)
                                    .padding(top = 12.dp, bottom = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    WordHuntTileLogo(modifier = Modifier.align(Alignment.Center))
                                    Surface(
                                        onClick = { showFontSheet = true },
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color.White.copy(alpha = 0.22f),
                                        contentColor = Color.White,
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .size(40.dp)
                                            .testTag("home_settings_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "Aa",
                                                fontFamily = FredokaFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = "Themes & Custom",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White
                                )
                                Text(
                                    text = "${preferences.selectedTheme.label} · Lv ${customSpec.levelNumber} · ${preferences.displayMode.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.92f)
                                )
                            }
                        }
                    }

                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .offset(y = (-8).dp)
                                .padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // 1. Horizontal scrollable clue-mode `.chips` (exact HTML `.chips` strip)
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(vertical = 2.dp)
                            ) {
                                items(TargetDisplayMode.entries) { mode ->
                                    val selected = preferences.displayMode == mode
                                    Surface(
                                        onClick = { onUpdateDisplayMode(mode) },
                                        shape = RoundedCornerShape(50),
                                        color = if (selected) CrimsonPrimary else SoftTileSurface,
                                        modifier = Modifier
                                            .height(40.dp)
                                            .testTag("clue_mode_${mode.name.lowercase()}")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 18.dp)
                                        ) {
                                            Text(
                                                text = mode.label,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (selected) Color.White else InkDark
                                            )
                                        }
                                    }
                                }
                            }

                            // 2. Player-set Custom Level card (1..10)
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = SoftTileSurface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Difficulty Level ${preferences.customLevel}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = InkDark
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = Color.White
                                        ) {
                                            Text(
                                                text = "${customSpec.tierName} · ${customSpec.targetWordCount}w",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = CrimsonPrimary,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    Slider(
                                        value = preferences.customLevel.toFloat(),
                                        onValueChange = { onUpdateCustomLevel(it.toInt()) },
                                        valueRange = 1f..10f,
                                        steps = 8,
                                        colors = SliderDefaults.colors(
                                            thumbColor = CrimsonPrimary,
                                            activeTrackColor = CrimsonPrimary,
                                            inactiveTrackColor = Color.Black.copy(alpha = 0.12f)
                                        ),
                                        modifier = Modifier.testTag("custom_level_slider")
                                    )
                                    Text(
                                        text = "Finds ${customSpec.targetWordCount} hidden targets inside up to ${customSpec.maxPassageWords} words.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // 3. 2-Column Colored Theme Cards (HTML `.grid` / `.bk`)
                            Text(
                                text = "Choose a theme",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            val themeTiles = remember { buildThemeCardSpecs() }
                            val rows = themeTiles.chunked(2)
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                rows.forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        pair.forEach { spec ->
                                            if (spec.theme != null) {
                                                val isSelected = preferences.selectedTheme == spec.theme
                                                ThemeBookCard(
                                                    initialLetter = spec.initial,
                                                    title = spec.theme.label,
                                                    subtitle = spec.subtitle,
                                                    bgColor = spec.bgColor,
                                                    fgColor = spec.fgColor,
                                                    isSelected = isSelected,
                                                    onClick = { onUpdateTheme(spec.theme) },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("theme_chip_${spec.theme.name.lowercase()}")
                                                )
                                            } else {
                                                // Paste Your Own Text tile completing the 2-column grid
                                                ThemeBookCard(
                                                    initialLetter = "P",
                                                    title = stringResource(R.string.action_paste_text),
                                                    subtitle = "Your own passage",
                                                    bgColor = SoftTileSurface,
                                                    fgColor = InkDark,
                                                    isSelected = false,
                                                    badgeText = "CUSTOM",
                                                    onClick = onOpenPasteText,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("paste_text_button")
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (loadingState.isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.92f))
                        .clickable(enabled = false) {},
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = CrimsonPrimary,
                            strokeWidth = 3.dp
                        )
                        Text(
                            text = loadingState.statusText,
                            style = MaterialTheme.typography.titleMedium,
                            color = InkDark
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

/**
 * Matches HTML `.bar` at bottom of Home & Library:
 * Left = Themes/Library button, Center = Chunky PLAY button, Right = Home/Journey button.
 */
@Composable
private fun HomeHtmlDockBar(
    selectedTab: Int,
    onSelectThemesTab: () -> Unit,
    onSelectHomeTab: () -> Unit,
    onPlay: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SoftSideDockButton(
            onClick = onSelectThemesTab,
            isActive = selectedTab == 1,
            modifier = Modifier.testTag("tab_custom_play")
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoStories,
                contentDescription = "Themes and Custom Play",
                modifier = Modifier.size(22.dp)
            )
        }

        ChunkyCenterButton(
            onClick = onPlay,
            modifier = Modifier.testTag("play_featured_button")
        ) {
            Text(
                text = stringResource(R.string.action_play),
                fontFamily = FredokaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                letterSpacing = 0.6.sp,
                color = InkDark
            )
        }

        SoftSideDockButton(
            onClick = onSelectHomeTab,
            isActive = selectedTab == 0,
            modifier = Modifier.testTag("tab_level_journey")
        ) {
            Icon(
                imageVector = Icons.Rounded.Home,
                contentDescription = "Level Journey",
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun JourneyPodiumRow(
    level: Int,
    tierName: String,
    streakDays: Int,
    totalSolved: Int
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.Bottom
    ) {
        // Left Pod: Streak
        PodiumStatPod(
            circleSize = 62.dp,
            ringColor = Color.White,
            badgeBg = TealAccent,
            badgeLabel = "S",
            mainValue = "${streakDays}d",
            caption = "Streak",
            scorePill = if (streakDays > 0) "Active" else "Start"
        )

        // Center Elevated Pod: Current Level (matches `.pod.me`)
        PodiumStatPod(
            circleSize = 80.dp,
            ringColor = WarmGoldAccent,
            badgeBg = WarmGoldAccent,
            badgeLabel = "LV",
            mainValue = "$level",
            caption = tierName,
            scorePill = "Goal 500+"
        )

        // Right Pod: Solved
        PodiumStatPod(
            circleSize = 62.dp,
            ringColor = Color.White,
            badgeBg = CoralAccent,
            badgeLabel = "✓",
            mainValue = "$totalSolved",
            caption = "Solved",
            scorePill = "Total"
        )
    }
}

@Composable
private fun PodiumStatPod(
    circleSize: androidx.compose.ui.unit.Dp,
    ringColor: Color,
    badgeBg: Color,
    badgeLabel: String,
    mainValue: String,
    caption: String,
    scorePill: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(contentAlignment = Alignment.BottomCenter) {
            Surface(
                shape = CircleShape,
                color = Color.White,
                border = BorderStroke(3.5.dp, ringColor),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .padding(bottom = 8.dp)
                    .size(circleSize)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = mainValue,
                        fontFamily = FredokaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (circleSize > 70.dp) 24.sp else 18.sp,
                        color = InkDark
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = badgeBg,
                border = BorderStroke(2.dp, Color.White),
                modifier = Modifier.size(22.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = badgeLabel,
                        fontFamily = FredokaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = if (badgeBg == CoralAccent) Color.White else InkDark
                    )
                }
            }
        }
        Text(
            text = caption,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White
        )
        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.18f)
        ) {
            Text(
                text = scorePill,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun JourneyRankPill(
    badgeText: String,
    title: String,
    trailing: String,
    highlighted: Boolean,
    onClick: (() -> Unit)? = null
) {
    val bg = if (highlighted) Color.White else Color.Black.copy(alpha = 0.16f)
    val fg = if (highlighted) InkDark else Color.White
    val badgeBg = if (highlighted) CrimsonPrimary else Color.White
    val badgeFg = if (highlighted) Color.White else InkDark

    Surface(
        shape = CircleShape,
        color = bg,
        shadowElevation = if (highlighted) 4.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Row(
            modifier = Modifier.padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = badgeBg,
                modifier = Modifier.size(28.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (highlighted) CrimsonPrimary else Color.White
            )
        }
    }
}

@Composable
private fun ContinuePuzzleCard(
    journeySpec: LevelSpec,
    onClick: () -> Unit
) {
    val progressSegments = ((journeySpec.levelNumber - 1) % 8) + 1
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = SoftTileSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CoralAccent,
                modifier = Modifier.size(width = 58.dp, height = 74.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = journeySpec.tierName.take(1),
                        fontFamily = FredokaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 30.sp,
                        color = Color.White
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Level ${journeySpec.levelNumber} · ${journeySpec.tierName}",
                    style = MaterialTheme.typography.titleMedium,
                    color = InkDark
                )
                Text(
                    text = "Find ${journeySpec.targetWordCount} words · ~${journeySpec.maxPassageWords}w passage",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    repeat(8) { idx ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(8.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    if (idx < progressSegments) TealAccent else Color.Black.copy(alpha = 0.1f)
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LevelLadderPill(
    level: Int,
    isCompleted: Boolean,
    isCurrent: Boolean
) {
    val bg = when {
        isCurrent -> CrimsonPrimary
        isCompleted -> TealAccent
        else -> SoftTileSurface
    }
    val fg = when {
        isCurrent -> Color.White
        isCompleted -> InkDark
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = bg,
        border = if (isCurrent) BorderStroke(1.6.dp, InkDark) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isCompleted) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Solved",
                    tint = fg,
                    modifier = Modifier.size(14.dp)
                )
            } else if (isCurrent) {
                Icon(
                    imageVector = Icons.Rounded.LocalFireDepartment,
                    contentDescription = "Current level",
                    tint = WarmGoldAccent,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = "Lv $level",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = fg
            )
        }
    }
}

@Composable
private fun PasteTextBannerCard(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = Color.White,
        border = BorderStroke(1.5.dp, SoftTileSurface),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("paste_text_button")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = TealAccent,
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.ContentPaste,
                        contentDescription = null,
                        tint = InkDark,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.action_paste_text),
                    style = MaterialTheme.typography.titleSmall,
                    color = InkDark
                )
                Text(
                    text = "Turn any article or paragraph into a hunt",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun QuickReadCard(
    document: PassageDocument,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = SoftTileSurface,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("passage_card_${document.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.White,
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = document.title.take(1).uppercase(),
                        fontFamily = FredokaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = CrimsonPrimary
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = document.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = InkDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${document.theme.shortLabel} · ${document.wordCount} words",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = CircleShape,
                color = Color.White,
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play ${document.title}",
                        tint = CrimsonPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

private data class ThemeCardSpec(
    val theme: PassageTheme?,
    val initial: String,
    val subtitle: String,
    val bgColor: Color,
    val fgColor: Color
)

private fun buildThemeCardSpecs(): List<ThemeCardSpec> = listOf(
    ThemeCardSpec(PassageTheme.MIXED, "M", "All topics & surprises", CoralAccent, Color.White),
    ThemeCardSpec(PassageTheme.ASTRONOMY, "A", "Stars, cosmos & Mars", TealAccent, InkDark),
    ThemeCardSpec(PassageTheme.BIOLOGY, "B", "Cells, reefs & nature", WarmGoldAccent, InkDark),
    ThemeCardSpec(PassageTheme.HISTORY, "H", "Empires & artifacts", WarmTanAccent, InkDark),
    ThemeCardSpec(PassageTheme.LITERATURE, "L", "Classic fiction prose", CrimsonPrimary, Color.White),
    ThemeCardSpec(PassageTheme.TECHNOLOGY, "T", "Computing & robotics", TealAccent, InkDark),
    ThemeCardSpec(PassageTheme.WORLD, "W", "Culture & geography", WarmGoldAccent, InkDark),
    ThemeCardSpec(null, "P", "Custom text", SoftTileSurface, InkDark)
)

@Composable
private fun ThemeBookCard(
    initialLetter: String,
    title: String,
    subtitle: String,
    bgColor: Color,
    fgColor: Color,
    isSelected: Boolean,
    badgeText: String? = if (isSelected) "ACTIVE" else null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = bgColor,
        border = if (isSelected) BorderStroke(2.5.dp, InkDark) else null,
        shadowElevation = if (isSelected) 4.dp else 0.dp,
        modifier = modifier.heightIn(min = 148.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = initialLetter,
                    fontFamily = FredokaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 42.sp,
                    lineHeight = 42.sp,
                    color = fgColor
                )
                if (badgeText != null) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = InkDark,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = fgColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = fgColor.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
