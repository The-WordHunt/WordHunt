package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.engine.TextCleaner
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageTheme
import com.example.domain.model.ReadingPreferences
import com.example.domain.model.TargetDisplayMode
import com.example.ui.LoadingUiState
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.ClayTopicTile
import com.example.ui.components.EditorialDoubleRule
import com.example.ui.components.FloatingNewspaperDock
import com.example.ui.components.MinimalHairlineSlider
import com.example.ui.components.NewspaperDockItem
import com.example.ui.components.NewspaperMasthead
import com.example.ui.components.SectionKicker
import com.example.ui.components.clayPaletteForTheme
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
import com.example.ui.theme.ClaySubtleInk
import com.example.ui.theme.ClayWhite
import com.example.ui.theme.ClayWhiteLip
import com.example.ui.theme.ClayYellow
import com.example.ui.theme.ClayYellowContainer
import com.example.ui.theme.NerkoOneFontFamily
import com.example.ui.theme.OnClayBlueContainer
import com.example.ui.theme.OnClayGreenContainer
import com.example.ui.theme.OnClayRedContainer
import com.example.ui.theme.OnClayYellowContainer
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    curatedPassages: List<PassageDocument>,
    recentCachedPassages: List<PassageDocument>,
    preferences: ReadingPreferences,
    loadingState: LoadingUiState,
    todayDateKey: String,
    onPlayCustom: () -> Unit,
    onPlayCampaignLevel: (Int) -> Unit,
    onPlayDailyChallenge: () -> Unit,
    onPlaySpecificPassage: (PassageDocument) -> Unit,
    onStartInlineCustomText: (title: String, rawBody: String, onError: (String) -> Unit) -> Unit,
    onOpenPasteText: () -> Unit,
    onUpdateCustomLevel: (Int) -> Unit,
    onUpdateTheme: (PassageTheme) -> Unit,
    onUpdateDisplayMode: (TargetDisplayMode) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Hunt, 1 = Levels, 2 = Daily

    BackHandler(enabled = selectedTab != 0) {
        selectedTab = 0
    }

    val sectionSubtitle = when (selectedTab) {
        0 -> "Unlimited Word Hunt · Custom & Live"
        1 -> "Offline Campaign"
        else -> "Daily Edition · Streak & Dispatch"
    }

    val dockItems = remember {
        listOf(
            NewspaperDockItem(0, "Hunt", Icons.Rounded.Search, ClayBlue, ClayBlueLip, "nav_tab_hunt"),
            NewspaperDockItem(1, "Levels", Icons.Rounded.GridView, ClayGreen, ClayGreenLip, "nav_tab_levels"),
            NewspaperDockItem(2, "Daily", Icons.Rounded.Today, ClayRed, ClayRedLip, "nav_tab_daily")
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ClayCanvas)
    ) {
        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                val direction = if (targetState > initialState) 1 else -1
                (slideInHorizontally(tween(240)) { it / 6 * direction } + fadeIn(tween(220)))
                    .togetherWith(slideOutHorizontally(tween(200)) { -it / 6 * direction } + fadeOut(tween(180)))
            },
            label = "home_tab_transition"
        ) { tab ->
            when (tab) {
                0 -> HuntTabContent(
                    sectionSubtitle = sectionSubtitle,
                    curatedPassages = curatedPassages,
                    recentCachedPassages = recentCachedPassages,
                    preferences = preferences,
                    onPlayHunt = onPlayCustom,
                    onPlaySpecificPassage = onPlaySpecificPassage,
                    onStartInlineCustomText = onStartInlineCustomText,
                    onOpenFullPasteScreen = onOpenPasteText,
                    onUpdateCustomLevel = onUpdateCustomLevel,
                    onUpdateTheme = onUpdateTheme,
                    onUpdateDisplayMode = onUpdateDisplayMode
                )
                1 -> LevelsTabContent(
                    sectionSubtitle = sectionSubtitle,
                    preferences = preferences,
                    onPlayLevel = onPlayCampaignLevel
                )
                else -> DailyTabContent(
                    sectionSubtitle = sectionSubtitle,
                    preferences = preferences,
                    todayDateKey = todayDateKey,
                    onPlayDaily = onPlayDailyChallenge
                )
            }
        }

        // Floating 3-button Google-color clay navigation dock
        FloatingNewspaperDock(
            items = dockItems,
            selectedIndex = selectedTab,
            onSelect = { selectedTab = it },
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        if (loadingState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ClayCanvas.copy(alpha = 0.88f)),
                contentAlignment = Alignment.Center
            ) {
                ClayCard(
                    cornerRadius = 22.dp,
                    lipHeight = 5.dp,
                    modifier = Modifier.padding(horizontal = 32.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(
                            color = ClayBlue,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = loadingState.statusText,
                            style = MaterialTheme.typography.titleSmall,
                            color = ClayInk
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HuntTabContent(
    sectionSubtitle: String,
    curatedPassages: List<PassageDocument>,
    recentCachedPassages: List<PassageDocument>,
    preferences: ReadingPreferences,
    onPlayHunt: () -> Unit,
    onPlaySpecificPassage: (PassageDocument) -> Unit,
    onStartInlineCustomText: (title: String, rawBody: String, onError: (String) -> Unit) -> Unit,
    onOpenFullPasteScreen: () -> Unit,
    onUpdateCustomLevel: (Int) -> Unit,
    onUpdateTheme: (PassageTheme) -> Unit,
    onUpdateDisplayMode: (TargetDisplayMode) -> Unit
) {
    val customSpec = remember(preferences.customLevel, preferences.displayMode) {
        LevelSpec.forCustomDifficulty(preferences.customLevel, preferences.displayMode)
    }

    var pasteExpanded by remember { mutableStateOf(false) }
    var customTitle by remember { mutableStateOf("") }
    var customBody by remember { mutableStateOf("") }
    var pasteError by remember { mutableStateOf<String?>(null) }
    val customWordCount = remember(customBody) { TextCleaner.countWords(customBody) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(bottom = 114.dp)
    ) {
        item {
            NewspaperMasthead(
                sectionSubtitle = sectionSubtitle,
                accentColor = ClayBlue,
                accentContainerColor = ClayBlueContainer,
                onAccentContainerColor = OnClayBlueContainer
            )
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Google-Color Clay Hero Card
                ClayCard(
                    topColor = ClayWhite,
                    bottomColor = Color(0xFFEAF1FE),
                    lipColor = Color(0xFFBACDF2),
                    cornerRadius = 26.dp,
                    lipHeight = 6.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionKicker(text = "Unlimited Hunt · Play Desk", accentColor = ClayBlue)
                            Surface(
                                shape = CircleShape,
                                color = ClayYellowContainer,
                                border = BorderStroke(1.dp, ClayYellow.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = "LV ${customSpec.levelNumber} · ${customSpec.tierName.uppercase()}",
                                    fontFamily = NerkoOneFontFamily,
                                    fontSize = 11.5.sp,
                                    color = OnClayYellowContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Pick a topic, set difficulty, and spot the hidden words!",
                                    fontFamily = NerkoOneFontFamily,
                                    fontSize = 21.sp,
                                    lineHeight = 26.sp,
                                    color = ClayInk
                                )
                                Text(
                                    text = "${preferences.selectedTheme.label} · ${customSpec.targetWordCount} targets · ~${customSpec.maxPassageWords}w",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ClayMutedInk
                                )
                            }

                            Image(
                                painter = painterResource(id = R.drawable.img_clay_hero_hunt_1796890318494),
                                contentDescription = "WordHunt 3D clay magnifying glass",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(106.dp)
                                    .shadow(4.dp, RoundedCornerShape(20.dp))
                                    .clip(RoundedCornerShape(20.dp))
                                    .border(1.5.dp, Color.White, RoundedCornerShape(20.dp))
                            )
                        }

                        // Minimalist Challenge Level Slider
                        MinimalHairlineSlider(
                            value = preferences.customLevel.toFloat(),
                            onValueChange = { onUpdateCustomLevel(it.roundToInt().coerceIn(1, 10)) },
                            label = "CHALLENGE LEVEL (1–10)",
                            valueText = "Lv ${customSpec.levelNumber} · ${customSpec.targetWordCount} words",
                            valueRange = 1f..10f,
                            accentColor = ClayBlue,
                            modifier = Modifier.testTag("custom_level_slider")
                        )

                        ClayButton(
                            onClick = onPlayHunt,
                            topColor = ClayBlueTop,
                            baseColor = ClayBlue,
                            lipColor = ClayBlueLip,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("hunt_play_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "START UNLIMITED HUNT",
                                    fontFamily = NerkoOneFontFamily,
                                    fontSize = 16.sp,
                                    letterSpacing = 0.6.sp,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                // Inline Own Paragraph Clay Card
                ClayCard(
                    cornerRadius = 22.dp,
                    lipHeight = 5.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { pasteExpanded = !pasteExpanded }
                                .heightIn(min = 48.dp)
                                .testTag("toggle_inline_paste_button"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_clay_paste_note_1796890319155),
                                    contentDescription = "Custom text clay pad",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                )
                                Column {
                                    Text(
                                        text = "Play Your Own Paragraph",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = ClayInk
                                    )
                                    Text(
                                        text = "Paste any article, essay, or story here",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ClayMutedInk
                                    )
                                }
                            }
                            Icon(
                                imageVector = if (pasteExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (pasteExpanded) "Collapse" else "Expand",
                                tint = ClayInk
                            )
                        }

                        AnimatedVisibility(visible = pasteExpanded) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                HorizontalDivider(thickness = 1.dp, color = ClayBorder.copy(alpha = 0.6f))

                                OutlinedTextField(
                                    value = customTitle,
                                    onValueChange = { customTitle = it },
                                    label = { Text("Headline (optional)") },
                                    placeholder = { Text("e.g., Sunday Feature") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = ClayGreen,
                                        unfocusedBorderColor = ClayBorder
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("inline_paste_title")
                                )

                                OutlinedTextField(
                                    value = customBody,
                                    onValueChange = {
                                        customBody = it
                                        pasteError = null
                                    },
                                    label = { Text("Paste Paragraph Text") },
                                    placeholder = { Text("Paste at least 40 words...") },
                                    minLines = 5,
                                    maxLines = 10,
                                    shape = RoundedCornerShape(16.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = ClayGreen,
                                        unfocusedBorderColor = ClayBorder
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("inline_paste_body")
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (customWordCount < 40) "$customWordCount / 40 words min" else "$customWordCount words ready",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (customWordCount >= 40) ClayGreen else ClayMutedInk
                                    )
                                    Text(
                                        text = "Full Editor →",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ClayBlue,
                                        modifier = Modifier
                                            .clickable(onClick = onOpenFullPasteScreen)
                                            .padding(4.dp)
                                    )
                                }

                                if (pasteError != null) {
                                    Text(
                                        text = pasteError.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ClayRed
                                    )
                                }

                                ClayButton(
                                    onClick = {
                                        onStartInlineCustomText(customTitle, customBody) { err ->
                                            pasteError = err
                                        }
                                    },
                                    enabled = customWordCount >= 40,
                                    topColor = ClayGreenTop,
                                    baseColor = ClayGreen,
                                    lipColor = ClayGreenLip,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("inline_paste_start_button")
                                ) {
                                    Text(
                                        text = "PLAY MY PARAGRAPH",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }

                // Clue Format Clay Chips
                SectionKicker(text = "Clue Format", accentColor = ClayRed)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(TargetDisplayMode.entries) { mode ->
                        val selected = preferences.displayMode == mode
                        ClayCard(
                            topColor = if (selected) ClayRedTop else ClayWhite,
                            bottomColor = if (selected) ClayRed else ClayWhite,
                            lipColor = if (selected) ClayRedLip else ClayWhiteLip,
                            cornerRadius = 16.dp,
                            lipHeight = 3.dp,
                            onClick = { onUpdateDisplayMode(mode) },
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .testTag("mode_chip_${mode.name.lowercase()}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) Color.White else ClayInk
                                )
                            }
                        }
                    }
                }

                // Topics Grid with Custom 3D Clay Icons (Blue, Red, Yellow, Green)
                SectionKicker(text = "Topics & Beats", accentColor = ClayBlue)
                val themeRows = PassageTheme.entries.chunked(2)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    themeRows.forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { theme ->
                                val selected = preferences.selectedTheme == theme
                                ClayTopicTile(
                                    theme = theme,
                                    selected = selected,
                                    onClick = { onUpdateTheme(theme) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("theme_card_${theme.name.lowercase()}")
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                // Curated & Saved Passages
                if (curatedPassages.isNotEmpty()) {
                    EditorialDoubleRule(modifier = Modifier.padding(top = 6.dp))
                    SectionKicker(text = "Featured Archive · Tap to Play", accentColor = ClayGreen)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        curatedPassages.take(4).forEach { doc ->
                            ClayArchiveRow(
                                document = doc,
                                onClick = { onPlaySpecificPassage(doc) }
                            )
                        }
                    }
                }

                if (recentCachedPassages.isNotEmpty()) {
                    SectionKicker(text = "Recently Played", accentColor = ClayMutedInk)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        recentCachedPassages.take(3).forEach { doc ->
                            ClayArchiveRow(
                                document = doc,
                                onClick = { onPlaySpecificPassage(doc) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LevelsTabContent(
    sectionSubtitle: String,
    preferences: ReadingPreferences,
    onPlayLevel: (Int) -> Unit
) {
    val visibleLevelEnd = preferences.visibleCampaignLevelEnd
    val currentFocusLevel = preferences.nextRecommendedCampaignLevel
    val clearedInBatch = preferences.clearedInActiveBatch
    val focusSpec = remember(currentFocusLevel) { LevelSpec.forCampaignLevel(currentFocusLevel) }

    val levelRows = remember(visibleLevelEnd) {
        (1..visibleLevelEnd).toList().chunked(4)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(bottom = 114.dp)
    ) {
        item {
            NewspaperMasthead(
                sectionSubtitle = sectionSubtitle,
                accentColor = ClayGreen,
                accentContainerColor = ClayGreenContainer,
                onAccentContainerColor = OnClayGreenContainer
            )
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Offline Campaign Hero Clay Card (shows ONLY level number, no total levels or word counts)
                ClayCard(
                    topColor = ClayWhite,
                    bottomColor = Color(0xFFEAF7EE),
                    lipColor = Color(0xFFB3DCBE),
                    cornerRadius = 26.dp,
                    lipHeight = 6.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OfflinePin,
                                contentDescription = "Offline Mode",
                                tint = ClayGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            SectionKicker(text = "Offline Campaign", accentColor = ClayGreen)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Level $currentFocusLevel",
                                    fontFamily = NerkoOneFontFamily,
                                    fontSize = 27.sp,
                                    color = ClayInk
                                )
                                Text(
                                    text = "Spot ${focusSpec.targetWordCount} hidden words to clear this level.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ClayMutedInk
                                )
                            }

                            Image(
                                painter = painterResource(id = R.drawable.img_clay_hero_levels_1796890319371),
                                contentDescription = "Offline levels 3D clay staircase",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(98.dp)
                                    .shadow(4.dp, RoundedCornerShape(20.dp))
                                    .clip(RoundedCornerShape(20.dp))
                                    .border(1.5.dp, Color.White, RoundedCornerShape(20.dp))
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ClayYellowContainer,
                            border = BorderStroke(1.dp, ClayYellow.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "Clear rule: ≥ ${LevelSpec.MIN_UNLOCK_ACCURACY_PCT}% accuracy & ≤ ${LevelSpec.MAX_UNLOCK_HINTS} hints · $clearedInBatch/${LevelSpec.BATCH_UNLOCK_CLEAR_THRESHOLD} cleared for next 100.",
                                style = MaterialTheme.typography.labelMedium,
                                color = OnClayYellowContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }

                        ClayButton(
                            onClick = { onPlayLevel(currentFocusLevel) },
                            topColor = ClayGreenTop,
                            baseColor = ClayGreen,
                            lipColor = ClayGreenLip,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("play_current_level_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "PLAY LEVEL $currentFocusLevel",
                                    fontFamily = NerkoOneFontFamily,
                                    fontSize = 16.sp,
                                    letterSpacing = 0.6.sp,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                SectionKicker(text = "Levels", accentColor = ClayGreen)
            }
        }

        // Level Grid (all levels in unlocked 100-level batches are playable; no word counts or max total shown)
        items(levelRows) { rowLevels ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowLevels.forEach { lvl ->
                    val isCleared = lvl in preferences.completedCampaignLevels
                    val isCurrent = lvl == currentFocusLevel

                    ClayLevelCell(
                        level = lvl,
                        isUnlocked = true,
                        isCleared = isCleared,
                        isCurrent = isCurrent,
                        onClick = { onPlayLevel(lvl) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("campaign_level_cell_$lvl")
                    )
                }
                repeat(4 - rowLevels.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        if (visibleLevelEnd < LevelSpec.MAX_CAMPAIGN_LEVEL) {
            item {
                Text(
                    text = "Complete ${LevelSpec.BATCH_UNLOCK_CLEAR_THRESHOLD} out of ${LevelSpec.BATCH_SIZE} levels in the current set to unlock the next ${LevelSpec.BATCH_SIZE} levels ($clearedInBatch/${LevelSpec.BATCH_UNLOCK_CLEAR_THRESHOLD} completed).",
                    style = MaterialTheme.typography.bodySmall,
                    color = ClayMutedInk,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 18.dp)
                        .testTag("levels_batch_unlock_note")
                )
            }
        }
    }
}

@Composable
private fun ClayLevelCell(
    level: Int,
    isUnlocked: Boolean,
    isCleared: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val top = when {
        isCurrent -> ClayBlueTop
        isCleared -> ClayGreenContainer
        isUnlocked -> ClayWhite
        else -> ClaySoftTray
    }
    val bottom = when {
        isCurrent -> ClayBlue
        isCleared -> Color(0xFFD3EEDB)
        isUnlocked -> ClayWhite
        else -> ClaySoftTray
    }
    val lip = when {
        isCurrent -> ClayBlueLip
        isCleared -> Color(0xFFA7D9B6)
        else -> ClayWhiteLip
    }

    ClayCard(
        topColor = top,
        bottomColor = bottom,
        lipColor = lip,
        cornerRadius = 18.dp,
        lipHeight = 4.dp,
        onClick = if (isUnlocked) onClick else null,
        enabled = isUnlocked,
        modifier = modifier.heightIn(min = 64.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (!isUnlocked) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "Locked",
                    tint = ClaySubtleInk,
                    modifier = Modifier.size(14.dp)
                )
            } else if (isCleared) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Cleared",
                    tint = ClayGreen,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = "$level",
                fontFamily = NerkoOneFontFamily,
                fontSize = 18.sp,
                color = when {
                    isCurrent -> Color.White
                    isCleared -> OnClayGreenContainer
                    isUnlocked -> ClayInk
                    else -> ClaySubtleInk
                }
            )
        }
    }
}

@Composable
private fun DailyTabContent(
    sectionSubtitle: String,
    preferences: ReadingPreferences,
    todayDateKey: String,
    onPlayDaily: () -> Unit
) {
    val solvedToday = preferences.dailySolvedDate == todayDateKey

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(bottom = 114.dp)
    ) {
        item {
            NewspaperMasthead(
                sectionSubtitle = sectionSubtitle,
                accentColor = ClayRed,
                accentContainerColor = ClayRedContainer,
                onAccentContainerColor = OnClayRedContainer
            )
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Today's Daily Edition Clay Card
                ClayCard(
                    topColor = ClayWhite,
                    bottomColor = Color(0xFFFEECEB),
                    lipColor = Color(0xFFF2BCB8),
                    cornerRadius = 26.dp,
                    lipHeight = 6.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionKicker(text = "Today's Feature · $todayDateKey", accentColor = ClayRed)
                            if (solvedToday) {
                                Surface(
                                    shape = CircleShape,
                                    color = ClayGreenContainer,
                                    border = BorderStroke(1.dp, ClayGreen.copy(alpha = 0.4f))
                                ) {
                                    Text(
                                        text = "SOLVED TODAY",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = OnClayGreenContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (solvedToday) {
                                        "Today's Daily Challenge Complete!"
                                    } else {
                                        "The Daily WordHunt Dispatch"
                                    },
                                    fontFamily = NerkoOneFontFamily,
                                    fontSize = 23.sp,
                                    lineHeight = 28.sp,
                                    color = ClayInk
                                )
                                Text(
                                    text = if (solvedToday) {
                                        "Best Today: ${preferences.dailyBestAccuracyPct}% accuracy in ${preferences.dailyBestSeconds}s. Replay anytime!"
                                    } else {
                                        "Same 1,200-word passage for every reader today with 6 curated clues. Solve to build your streak!"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ClayMutedInk
                                )
                            }

                            Image(
                                painter = painterResource(id = R.drawable.img_clay_hero_daily_1796890320233),
                                contentDescription = "Daily Edition 3D clay calendar",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(98.dp)
                                    .shadow(4.dp, RoundedCornerShape(20.dp))
                                    .clip(RoundedCornerShape(20.dp))
                                    .border(1.5.dp, Color.White, RoundedCornerShape(20.dp))
                            )
                        }

                        ClayButton(
                            onClick = onPlayDaily,
                            topColor = if (solvedToday) ClayBlueTop else ClayRedTop,
                            baseColor = if (solvedToday) ClayBlue else ClayRed,
                            lipColor = if (solvedToday) ClayBlueLip else ClayRedLip,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("play_daily_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Newspaper,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (solvedToday) "REPLAY DAILY EDITION" else "OPEN TODAY'S EDITION",
                                    fontFamily = NerkoOneFontFamily,
                                    fontSize = 16.sp,
                                    letterSpacing = 0.6.sp,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                // Google-Color Clay Stat Tiles (Yellow, Blue, Green)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ClayStatTile(
                        label = "DAILY STREAK",
                        value = "${preferences.dailyStreak}d",
                        topColor = ClayYellowContainer,
                        bottomColor = Color(0xFFFFF0C2),
                        lipColor = Color(0xFFEBD07A),
                        valueColor = OnClayYellowContainer,
                        modifier = Modifier.weight(1f)
                    )
                    ClayStatTile(
                        label = "SOLVED TOTAL",
                        value = "${preferences.totalSolved}",
                        topColor = ClayBlueContainer,
                        bottomColor = Color(0xFFD6E6FE),
                        lipColor = Color(0xFFA9C7F5),
                        valueColor = OnClayBlueContainer,
                        modifier = Modifier.weight(1f)
                    )
                    ClayStatTile(
                        label = "CLEARED",
                        value = "${preferences.completedCampaignLevels.size}",
                        topColor = ClayGreenContainer,
                        bottomColor = Color(0xFFD2EEDB),
                        lipColor = Color(0xFFA4D8B4),
                        valueColor = OnClayGreenContainer,
                        modifier = Modifier.weight(1f)
                    )
                }

                EditorialDoubleRule(modifier = Modifier.padding(top = 4.dp))

                // Phase-2 Social & Multiplayer Roadmap Note
                ClayCard(
                    topColor = ClayWhite,
                    bottomColor = ClaySoftTray,
                    lipColor = ClayWhiteLip,
                    cornerRadius = 22.dp,
                    lipHeight = 4.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SectionKicker(text = "Upcoming Edition · Phase 2", accentColor = ClayBlue)
                        Text(
                            text = "Reader Accounts & Friend Multiplayer Rooms",
                            fontFamily = NerkoOneFontFamily,
                            fontSize = 18.sp,
                            color = ClayInk
                        )
                        Text(
                            text = "Sign in to sync your daily streak, compare solve times on the daily board, and challenge friends on the exact same Daily Edition passage.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ClayMutedInk
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClayArchiveRow(
    document: PassageDocument,
    onClick: () -> Unit
) {
    val palette = clayPaletteForTheme(document.theme)
    ClayCard(
        cornerRadius = 18.dp,
        lipHeight = 4.dp,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(palette.topColor, palette.baseColor)))
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = document.theme.shortLabel.uppercase(),
                    fontFamily = NerkoOneFontFamily,
                    fontSize = 10.5.sp,
                    letterSpacing = 0.6.sp,
                    color = palette.baseColor
                )
                Text(
                    text = document.title,
                    fontFamily = NerkoOneFontFamily,
                    fontSize = 16.sp,
                    color = ClayInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = document.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = ClayMutedInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = "Open Passage",
                tint = palette.baseColor,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun ClayStatTile(
    label: String,
    value: String,
    topColor: Color,
    bottomColor: Color,
    lipColor: Color,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    ClayCard(
        topColor = topColor,
        bottomColor = bottomColor,
        lipColor = lipColor,
        cornerRadius = 20.dp,
        lipHeight = 4.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                fontFamily = NerkoOneFontFamily,
                fontSize = 24.sp,
                color = valueColor
            )
            Text(
                text = label,
                fontFamily = NerkoOneFontFamily,
                fontSize = 10.5.sp,
                letterSpacing = 0.5.sp,
                color = valueColor.copy(alpha = 0.8f),
                textAlign = TextAlign.Center
            )
        }
    }
}
