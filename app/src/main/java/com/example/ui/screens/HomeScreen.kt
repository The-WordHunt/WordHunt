package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.engine.TextCleaner
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageFontOption
import com.example.domain.model.PassageTheme
import com.example.domain.model.ReadingPreferences
import com.example.domain.model.TargetDisplayMode
import com.example.ui.LoadingUiState
import com.example.ui.components.EditorialDoubleRule
import com.example.ui.components.FloatingNewspaperDock
import com.example.ui.components.NewspaperDockItem
import com.example.ui.components.NewspaperMasthead
import com.example.ui.components.ReadingSettingsSheet
import com.example.ui.components.SectionKicker
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EditorialInk
import com.example.ui.theme.EditorialNavy
import com.example.ui.theme.EditorialNavyContainer
import com.example.ui.theme.FoundEmerald
import com.example.ui.theme.FoundEmeraldContainer
import com.example.ui.theme.LoraFontFamily
import com.example.ui.theme.MutedInk
import com.example.ui.theme.NewsprintBackground
import com.example.ui.theme.OnCrimsonContainer
import com.example.ui.theme.OnEditorialNavyContainer
import com.example.ui.theme.OnFoundEmeraldContainer
import com.example.ui.theme.PlayfairFontFamily
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoftTileSurface
import com.example.ui.theme.SubtleInk
import com.example.ui.theme.WarmOutline
import com.example.ui.theme.WarmOutlineSubtle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    onUpdateFontSize: (Float) -> Unit,
    onUpdateFontOption: (PassageFontOption) -> Unit,
    onUpdateCustomLevel: (Int) -> Unit,
    onUpdateTheme: (PassageTheme) -> Unit,
    onUpdateDisplayMode: (TargetDisplayMode) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Hunt, 1 = Levels, 2 = Daily
    var showFontSheet by remember { mutableStateOf(false) }

    BackHandler(enabled = selectedTab != 0) {
        selectedTab = 0
    }

    val editionDateLabel = remember {
        SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.US).format(Date())
    }

    val sectionSubtitle = when (selectedTab) {
        0 -> "Unlimited Word Hunt · Custom & Live Press"
        1 -> "Offline Folio · Levels 1 to 10,000"
        else -> "Daily Edition · Streak & Dispatch"
    }

    val dockItems = remember {
        listOf(
            NewspaperDockItem(0, "Hunt", Icons.Rounded.Search, "nav_tab_hunt"),
            NewspaperDockItem(1, "Levels", Icons.Rounded.GridView, "nav_tab_levels"),
            NewspaperDockItem(2, "Daily", Icons.Rounded.Today, "nav_tab_daily")
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NewsprintBackground)
    ) {
        when (selectedTab) {
            0 -> HuntTabContent(
                editionDateLabel = editionDateLabel,
                sectionSubtitle = sectionSubtitle,
                curatedPassages = curatedPassages,
                recentCachedPassages = recentCachedPassages,
                preferences = preferences,
                onOpenSettings = { showFontSheet = true },
                onPlayHunt = onPlayCustom,
                onPlaySpecificPassage = onPlaySpecificPassage,
                onStartInlineCustomText = onStartInlineCustomText,
                onOpenFullPasteScreen = onOpenPasteText,
                onUpdateCustomLevel = onUpdateCustomLevel,
                onUpdateTheme = onUpdateTheme,
                onUpdateDisplayMode = onUpdateDisplayMode
            )
            1 -> LevelsTabContent(
                editionDateLabel = editionDateLabel,
                sectionSubtitle = sectionSubtitle,
                preferences = preferences,
                onOpenSettings = { showFontSheet = true },
                onPlayLevel = onPlayCampaignLevel
            )
            else -> DailyTabContent(
                editionDateLabel = editionDateLabel,
                sectionSubtitle = sectionSubtitle,
                preferences = preferences,
                todayDateKey = todayDateKey,
                onOpenSettings = { showFontSheet = true },
                onPlayDaily = onPlayDailyChallenge
            )
        }

        // Floating 3-button bottom navigation bar (Hunt | Levels | Daily)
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
                    .background(NewsprintBackground.copy(alpha = 0.88f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White,
                    border = BorderStroke(1.2.dp, EditorialInk),
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(
                            color = EditorialInk,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = loadingState.statusText,
                            style = MaterialTheme.typography.titleSmall,
                            color = EditorialInk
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
private fun HuntTabContent(
    editionDateLabel: String,
    sectionSubtitle: String,
    curatedPassages: List<PassageDocument>,
    recentCachedPassages: List<PassageDocument>,
    preferences: ReadingPreferences,
    onOpenSettings: () -> Unit,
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
        contentPadding = PaddingValues(bottom = 110.dp)
    ) {
        item {
            NewspaperMasthead(
                editionDateLabel = editionDateLabel,
                sectionSubtitle = sectionSubtitle,
                onOpenSettings = onOpenSettings
            )
        }

        // Front-Page Unlimited Hunt Hero Story Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, WarmOutline)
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
                            SectionKicker(text = "Unlimited Hunt · Custom Desk", accentColor = CrimsonPrimary)
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = EditorialNavyContainer
                            ) {
                                Text(
                                    text = "LV ${customSpec.levelNumber} · ${customSpec.tierName.uppercase()}",
                                    fontFamily = PlusJakartaFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = OnEditorialNavyContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Text(
                            text = "Set your own challenge level, topic, and clue style — or drop your own text below.",
                            fontFamily = PlayfairFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 21.sp,
                            lineHeight = 27.sp,
                            color = EditorialInk
                        )

                        Text(
                            text = "${preferences.selectedTheme.label} · ${customSpec.targetWordCount} target words · ~${customSpec.maxPassageWords} words · ${preferences.displayMode.label} clues",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedInk
                        )

                        // Difficulty Slider inside the Front-Page Card
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "CHALLENGE LEVEL (1–10)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedInk
                                )
                                Text(
                                    text = "${customSpec.targetWordCount} words · ~${customSpec.maxPassageWords}w",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EditorialNavy
                                )
                            }
                            Slider(
                                value = preferences.customLevel.toFloat(),
                                onValueChange = { onUpdateCustomLevel(it.toInt().coerceIn(1, 10)) },
                                valueRange = 1f..10f,
                                steps = 8,
                                colors = SliderDefaults.colors(
                                    thumbColor = EditorialInk,
                                    activeTrackColor = EditorialInk
                                ),
                                modifier = Modifier.testTag("custom_level_slider")
                            )
                        }

                        Button(
                            onClick = onPlayHunt,
                            shape = RoundedCornerShape(6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EditorialInk,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("hunt_play_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "START UNLIMITED HUNT",
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            )
                        }
                    }
                }

                // Inline Own Paragraph Section right on the Hunt page
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, WarmOutline)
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
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.EditNote,
                                    contentDescription = null,
                                    tint = EditorialNavy,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column {
                                    Text(
                                        text = "Play Your Own Paragraph",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = EditorialInk
                                    )
                                    Text(
                                        text = "Paste any article, essay, or story here",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MutedInk
                                    )
                                }
                            }
                            Icon(
                                imageVector = if (pasteExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (pasteExpanded) "Collapse" else "Expand",
                                tint = EditorialInk
                            )
                        }

                        AnimatedVisibility(visible = pasteExpanded) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                HorizontalDivider(thickness = 0.7.dp, color = WarmOutlineSubtle)

                                OutlinedTextField(
                                    value = customTitle,
                                    onValueChange = { customTitle = it },
                                    label = { Text("Headline (optional)") },
                                    placeholder = { Text("e.g., Sunday Editorial") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(8.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = EditorialInk,
                                        unfocusedBorderColor = WarmOutline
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
                                    shape = RoundedCornerShape(8.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = EditorialInk,
                                        unfocusedBorderColor = WarmOutline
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
                                        color = if (customWordCount >= 40) FoundEmerald else MutedInk
                                    )
                                    Text(
                                        text = "Full Editor →",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = EditorialNavy,
                                        modifier = Modifier
                                            .clickable(onClick = onOpenFullPasteScreen)
                                            .padding(4.dp)
                                    )
                                }

                                if (pasteError != null) {
                                    Text(
                                        text = pasteError.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CrimsonPrimary
                                    )
                                }

                                Button(
                                    onClick = {
                                        onStartInlineCustomText(customTitle, customBody) { err ->
                                            pasteError = err
                                        }
                                    },
                                    enabled = customWordCount >= 40,
                                    shape = RoundedCornerShape(6.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EditorialNavy,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("inline_paste_start_button")
                                ) {
                                    Text(
                                        text = "PLAY MY PARAGRAPH",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }
                }

                // Clue Format Section
                SectionKicker(text = "Clue Format", accentColor = EditorialNavy)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(TargetDisplayMode.entries) { mode ->
                        val selected = preferences.displayMode == mode
                        Surface(
                            onClick = { onUpdateDisplayMode(mode) },
                            shape = RoundedCornerShape(6.dp),
                            color = if (selected) EditorialInk else Color.White,
                            border = BorderStroke(1.dp, if (selected) EditorialInk else WarmOutline),
                            modifier = Modifier
                                .heightIn(min = 42.dp)
                                .testTag("mode_chip_${mode.name.lowercase()}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) Color.White else EditorialInk
                                )
                            }
                        }
                    }
                }

                // Newspaper Sections / Themes Grid (2 Columns)
                SectionKicker(text = "Sections & Beats", accentColor = EditorialNavy)
                val themeRows = PassageTheme.entries.chunked(2)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    themeRows.forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { theme ->
                                val selected = preferences.selectedTheme == theme
                                NewspaperTopicCard(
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

                // Curated & Saved Newspaper Dispatches
                if (curatedPassages.isNotEmpty()) {
                    EditorialDoubleRule(modifier = Modifier.padding(top = 6.dp))
                    SectionKicker(text = "Weekend Archive · Ready To Play", accentColor = CrimsonPrimary)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        curatedPassages.take(4).forEach { doc ->
                            NewspaperArchiveRow(
                                document = doc,
                                onClick = { onPlaySpecificPassage(doc) }
                            )
                        }
                    }
                }

                if (recentCachedPassages.isNotEmpty()) {
                    SectionKicker(text = "Recently Downloaded", accentColor = MutedInk)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        recentCachedPassages.take(3).forEach { doc ->
                            NewspaperArchiveRow(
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
    editionDateLabel: String,
    sectionSubtitle: String,
    preferences: ReadingPreferences,
    onOpenSettings: () -> Unit,
    onPlayLevel: (Int) -> Unit
) {
    val unlockedLevel = preferences.journeyLevel.coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
    val unlockedSpec = remember(unlockedLevel) { LevelSpec.forCampaignLevel(unlockedLevel) }

    val totalChapters = LevelSpec.MAX_CAMPAIGN_LEVEL / 100 // 100 chapters of 100 levels each
    var selectedChapter by remember(unlockedLevel) {
        mutableIntStateOf(((unlockedLevel - 1) / 100).coerceIn(0, totalChapters - 1))
    }
    var jumpInput by remember { mutableStateOf("") }
    var jumpError by remember { mutableStateOf<String?>(null) }

    val chapterStart = selectedChapter * 100 + 1
    val chapterEnd = (chapterStart + 99).coerceAtMost(LevelSpec.MAX_CAMPAIGN_LEVEL)
    val levelRows = remember(chapterStart, chapterEnd) {
        (chapterStart..chapterEnd).toList().chunked(4)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(bottom = 110.dp)
    ) {
        item {
            NewspaperMasthead(
                editionDateLabel = editionDateLabel,
                sectionSubtitle = sectionSubtitle,
                onOpenSettings = onOpenSettings
            )
        }

        // Offline Campaign Summary Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, WarmOutline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OfflinePin,
                                    contentDescription = "Offline Mode",
                                    tint = FoundEmerald,
                                    modifier = Modifier.size(16.dp)
                                )
                                SectionKicker(text = "100% Offline Campaign", accentColor = FoundEmerald)
                            }
                            Text(
                                text = "1–10,000",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedInk
                            )
                        }

                        Text(
                            text = "Level $unlockedLevel · ${unlockedSpec.tierName}",
                            fontFamily = PlayfairFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 24.sp,
                            color = EditorialInk
                        )

                        Text(
                            text = "Passage Length: ${unlockedSpec.maxPassageWords} words · Target Words: ${unlockedSpec.targetWordCount} · Smooth growth 1,000 → 20,000 words",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedInk
                        )

                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = SoftTileSurface
                        ) {
                            Text(
                                text = "Unlock Rule: Complete with ≥ ${LevelSpec.MIN_UNLOCK_ACCURACY_PCT}% accuracy & ≤ ${LevelSpec.MAX_UNLOCK_HINTS} hints to unlock Level ${unlockedLevel + 1}.",
                                style = MaterialTheme.typography.labelMedium,
                                color = EditorialInk,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }

                        Button(
                            onClick = { onPlayLevel(unlockedLevel) },
                            shape = RoundedCornerShape(6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EditorialInk,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("play_current_level_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "PLAY LEVEL $unlockedLevel (${unlockedSpec.maxPassageWords}W)",
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.7.sp
                            )
                        }
                    }
                }

                // Quick Jump + Chapter Selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = jumpInput,
                        onValueChange = { raw ->
                            if (raw.all { it.isDigit() } && raw.length <= 5) {
                                jumpInput = raw
                                jumpError = null
                            }
                        },
                        label = { Text("Jump to level (1–10000)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(8.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EditorialInk,
                            unfocusedBorderColor = WarmOutline
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("level_jump_input")
                    )

                    Button(
                        onClick = {
                            val parsed = jumpInput.toIntOrNull()
                            if (parsed == null || parsed !in 1..LevelSpec.MAX_CAMPAIGN_LEVEL) {
                                jumpError = "Enter 1–10000"
                            } else {
                                selectedChapter = (parsed - 1) / 100
                                if (parsed <= unlockedLevel) {
                                    onPlayLevel(parsed)
                                } else {
                                    jumpError = "Locked until Level ${parsed - 1} cleared"
                                }
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EditorialNavy,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("level_jump_button")
                    ) {
                        Text("GO", fontWeight = FontWeight.Bold)
                    }
                }

                if (jumpError != null) {
                    Text(
                        text = jumpError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = CrimsonPrimary
                    )
                }

                SectionKicker(text = "Volumes (100 Levels Each)", accentColor = EditorialNavy)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(totalChapters) { chapterIdx ->
                        val start = chapterIdx * 100 + 1
                        val end = (start + 99).coerceAtMost(LevelSpec.MAX_CAMPAIGN_LEVEL)
                        val isSelected = selectedChapter == chapterIdx
                        val containsUnlocked = unlockedLevel in start..end

                        Surface(
                            onClick = { selectedChapter = chapterIdx },
                            shape = RoundedCornerShape(6.dp),
                            color = when {
                                isSelected -> EditorialInk
                                containsUnlocked -> EditorialNavyContainer
                                else -> Color.White
                            },
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) EditorialInk else WarmOutline
                            ),
                            modifier = Modifier.heightIn(min = 42.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "$start–$end",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) Color.White else EditorialInk
                                )
                            }
                        }
                    }
                }
            }
        }

        // 100-Level Grid for Selected Chapter
        items(levelRows) { rowLevels ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowLevels.forEach { lvl ->
                    val isUnlocked = lvl <= unlockedLevel
                    val isCleared = lvl < unlockedLevel
                    val isCurrent = lvl == unlockedLevel
                    val words = LevelSpec.offlineCampaignWordCount(lvl)

                    Surface(
                        onClick = { if (isUnlocked) onPlayLevel(lvl) },
                        enabled = isUnlocked,
                        shape = RoundedCornerShape(8.dp),
                        color = when {
                            isCurrent -> EditorialInk
                            isCleared -> FoundEmeraldContainer
                            isUnlocked -> Color.White
                            else -> SoftTileSurface
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                isCurrent -> EditorialInk
                                isCleared -> FoundEmerald.copy(alpha = 0.45f)
                                else -> WarmOutline
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 66.dp)
                            .testTag("campaign_level_cell_$lvl")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (!isUnlocked) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "Locked",
                                    tint = SubtleInk,
                                    modifier = Modifier.size(13.dp)
                                )
                            } else if (isCleared) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Cleared",
                                    tint = FoundEmerald,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            Text(
                                text = "$lvl",
                                fontFamily = PlayfairFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = when {
                                    isCurrent -> Color.White
                                    isCleared -> OnFoundEmeraldContainer
                                    isUnlocked -> EditorialInk
                                    else -> SubtleInk
                                }
                            )
                            Text(
                                text = if (words >= 10_000) "${words / 1000}kw" else "${words}w",
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 10.sp,
                                color = when {
                                    isCurrent -> Color.White.copy(alpha = 0.85f)
                                    isCleared -> OnFoundEmeraldContainer
                                    else -> MutedInk
                                }
                            )
                        }
                    }
                }
                repeat(4 - rowLevels.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun DailyTabContent(
    editionDateLabel: String,
    sectionSubtitle: String,
    preferences: ReadingPreferences,
    todayDateKey: String,
    onOpenSettings: () -> Unit,
    onPlayDaily: () -> Unit
) {
    val solvedToday = preferences.dailySolvedDate == todayDateKey

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(bottom = 110.dp)
    ) {
        item {
            NewspaperMasthead(
                editionDateLabel = editionDateLabel,
                sectionSubtitle = sectionSubtitle,
                onOpenSettings = onOpenSettings
            )
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Today's Daily Edition Card
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, WarmOutline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionKicker(text = "Today's Feature · $todayDateKey", accentColor = CrimsonPrimary)
                            if (solvedToday) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = FoundEmeraldContainer
                                ) {
                                    Text(
                                        text = "SOLVED TODAY",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = OnFoundEmeraldContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = if (solvedToday) {
                                "Today's Daily Broadsheet Is Complete"
                            } else {
                                "The Daily WordHunt Dispatch"
                            },
                            fontFamily = PlayfairFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 25.sp,
                            lineHeight = 31.sp,
                            color = EditorialInk
                        )

                        Text(
                            text = if (solvedToday) {
                                "Best Today: ${preferences.dailyBestAccuracyPct}% accuracy in ${preferences.dailyBestSeconds}s. Replay anytime to sharpen your streak."
                            } else {
                                "Every reader receives the same 1,200-word front-page dispatch each day with 6 curated clues. Solve today to extend your daily streak."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedInk
                        )

                        Button(
                            onClick = onPlayDaily,
                            shape = RoundedCornerShape(6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (solvedToday) EditorialNavy else CrimsonPrimary,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("play_daily_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Newspaper,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (solvedToday) "REPLAY DAILY EDITION" else "OPEN TODAY'S EDITION",
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            )
                        }
                    }
                }

                // Daily Stats Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    EditorialStatTile(
                        label = "DAILY STREAK",
                        value = "${preferences.dailyStreak}d",
                        highlightColor = CrimsonPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    EditorialStatTile(
                        label = "SOLVED TOTAL",
                        value = "${preferences.totalSolved}",
                        highlightColor = EditorialNavy,
                        modifier = Modifier.weight(1f)
                    )
                    EditorialStatTile(
                        label = "CAMPAIGN LV",
                        value = "${preferences.journeyLevel}",
                        highlightColor = FoundEmerald,
                        modifier = Modifier.weight(1f)
                    )
                }

                EditorialDoubleRule(modifier = Modifier.padding(top = 4.dp))

                // Phase-2 Social & Multiplayer Roadmap Note (Non-interactive preview)
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SoftTileSurface,
                    border = BorderStroke(1.dp, WarmOutline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SectionKicker(text = "Upcoming Edition · Phase 2", accentColor = EditorialNavy)
                        Text(
                            text = "Reader Accounts & Friend Multiplayer Rooms",
                            fontFamily = LoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = EditorialInk
                        )
                        Text(
                            text = "Sign in to sync your daily streak, compare solve times on the daily board, and challenge friends on the exact same Daily Edition passage.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedInk
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NewspaperTopicCard(
    theme: PassageTheme,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) EditorialInk else Color.White,
        border = BorderStroke(1.dp, if (selected) EditorialInk else WarmOutline),
        modifier = modifier.heightIn(min = 64.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = theme.shortLabel.uppercase(),
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                letterSpacing = 0.8.sp,
                color = if (selected) Color.White.copy(alpha = 0.78f) else CrimsonPrimary
            )
            Text(
                text = theme.label,
                fontFamily = LoraFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = if (selected) Color.White else EditorialInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun NewspaperArchiveRow(
    document: PassageDocument,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = Color.White,
        border = BorderStroke(1.dp, WarmOutlineSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = document.theme.shortLabel.uppercase(),
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.5.sp,
                    letterSpacing = 0.8.sp,
                    color = EditorialNavy
                )
                Text(
                    text = document.title,
                    fontFamily = LoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = EditorialInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = document.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = "Open Passage",
                tint = EditorialInk,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun EditorialStatTile(
    label: String,
    value: String,
    highlightColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color.White,
        border = BorderStroke(1.dp, WarmOutline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                fontFamily = PlayfairFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = highlightColor
            )
            Text(
                text = label,
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 9.5.sp,
                letterSpacing = 0.7.sp,
                color = MutedInk,
                textAlign = TextAlign.Center
            )
        }
    }
}
