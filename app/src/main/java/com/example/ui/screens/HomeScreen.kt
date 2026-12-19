package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.engine.HuntNewsCatalog
import com.example.domain.engine.HuntTopicsCatalog
import com.example.domain.engine.TextCleaner
import com.example.domain.model.HuntCoinEconomy
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageTheme
import com.example.domain.model.ReadingPreferences
import com.example.domain.model.TargetDisplayMode
import com.example.ui.LoadingUiState
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.ClayThemeBadgeIcon
import com.example.ui.components.ClayThemePalette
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
import com.example.ui.theme.ClayYellowLip
import com.example.ui.theme.ClayYellowTop
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.OnClayBlueContainer
import com.example.ui.theme.OnClayGreenContainer
import com.example.ui.theme.OnClayRedContainer
import com.example.ui.theme.OnClayYellowContainer
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    curatedPassages: List<PassageDocument>,
    preferences: ReadingPreferences,
    loadingState: LoadingUiState,
    todayDateKey: String,
    onPlayHuntMode: (PassageTheme) -> Unit,
    onOpenTopics: () -> Unit,
    onOpenNewsTopics: () -> Unit,
    onPlayCampaignLevel: (Int) -> Unit,
    onPlayDailyChallenge: () -> Unit,
    onPlaySpecificPassage: (PassageDocument) -> Unit,
    onStartInlineCustomText: (title: String, rawBody: String, onError: (String) -> Unit) -> Unit,
    onOpenPasteText: () -> Unit,
    onOpenShop: () -> Unit,
    onUpdateCustomLevel: (Int) -> Unit
) {
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
    val coroutineScope = rememberCoroutineScope()
    val dockScrubFlow = remember { kotlinx.coroutines.flow.MutableStateFlow<Float?>(null) }
    LaunchedEffect(pagerState) {
        dockScrubFlow.collect { fraction ->
            if (fraction != null) {
                val targetPage = fraction.roundToInt().coerceIn(0, 2)
                val offsetFraction = (fraction - targetPage).coerceIn(-0.5f, 0.5f)
                pagerState.scrollToPage(targetPage, offsetFraction)
            }
        }
    }
    val selectedTab by remember { androidx.compose.runtime.derivedStateOf { pagerState.targetPage } }

    BackHandler(enabled = pagerState.currentPage != 0) {
        dockScrubFlow.value = null
        coroutineScope.launch {
            pagerState.animateScrollToPage(0)
        }
    }

    val dockItems = remember {
        listOf(
            NewspaperDockItem(0, "Hunt", Icons.Rounded.Search, ClayBlue, ClayBlueLip, "nav_tab_hunt"),
            NewspaperDockItem(1, "Levels", Icons.Rounded.GridView, ClayGreen, ClayGreenLip, "nav_tab_levels"),
            NewspaperDockItem(2, "Daily", Icons.Rounded.Today, ClayRed, ClayRedLip, "nav_tab_daily")
        )
    }

    val (activeSubtitle, activeAccent, activeContainerPair) = when (selectedTab) {
        1 -> Triple(
            "Stage Challenge · Spot & Advance",
            ClayGreen,
            ClayGreenContainer to OnClayGreenContainer
        )
        2 -> Triple(
            "Daily Edition · Streak & Dispatch",
            ClayRed,
            ClayRedContainer to OnClayRedContainer
        )
        else -> Triple(
            "Unlimited Word Hunt · Custom & Live",
            ClayBlue,
            ClayBlueContainer to OnClayBlueContainer
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ClayCanvas)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            NewspaperMasthead(
                sectionSubtitle = activeSubtitle,
                accentColor = activeAccent,
                accentContainerColor = activeContainerPair.first,
                onAccentContainerColor = activeContainerPair.second
            )

            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clipToBounds()
            ) { tab ->
            when (tab) {
                0 -> HuntTabContent(
                    sectionSubtitle = "Unlimited Word Hunt · Custom & Live",
                    curatedPassages = curatedPassages,
                    preferences = preferences,
                    onPlayHuntMode = onPlayHuntMode,
                    onOpenTopics = onOpenTopics,
                    onOpenNewsTopics = onOpenNewsTopics,
                    onPlaySpecificPassage = onPlaySpecificPassage,
                    onStartInlineCustomText = onStartInlineCustomText,
                    onOpenFullPasteScreen = onOpenPasteText,
                    onOpenShop = onOpenShop,
                    onUpdateCustomLevel = onUpdateCustomLevel
                )
                1 -> LevelsTabContent(
                    sectionSubtitle = "Stage Challenge · Spot & Advance",
                    preferences = preferences,
                    onPlayLevel = onPlayCampaignLevel
                )
                else -> DailyTabContent(
                    sectionSubtitle = "Daily Edition · Streak & Dispatch",
                    preferences = preferences,
                    todayDateKey = todayDateKey,
                    onPlayDaily = onPlayDailyChallenge
                )
                }
            }
        }

        // Floating 3-button Google-color puffy clay navigation dock (supports tap + hold-and-drag + swipe)
        FloatingNewspaperDock(
            items = dockItems,
            selectedIndex = selectedTab,
            pagerProgressProvider = {
                (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 2f)
            },
            onScrub = { fraction ->
                dockScrubFlow.value = fraction
            },
            onSelect = { target ->
                dockScrubFlow.value = null
                coroutineScope.launch {
                    pagerState.animateScrollToPage(target)
                }
            },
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
    preferences: ReadingPreferences,
    onPlayHuntMode: (PassageTheme) -> Unit,
    onOpenTopics: () -> Unit,
    onOpenNewsTopics: () -> Unit,
    onPlaySpecificPassage: (PassageDocument) -> Unit,
    onStartInlineCustomText: (title: String, rawBody: String, onError: (String) -> Unit) -> Unit,
    onOpenFullPasteScreen: () -> Unit,
    onOpenShop: () -> Unit,
    onUpdateCustomLevel: (Int) -> Unit
) {
    var sliderLevel by remember { mutableFloatStateOf(preferences.customLevel.toFloat().coerceIn(0f, 10f)) }
    LaunchedEffect(preferences.customLevel) {
        sliderLevel = preferences.customLevel.toFloat().coerceIn(0f, 10f)
    }
    val activeSliderInt = sliderLevel.roundToInt().coerceIn(0, 10)
    val customSpec = remember(activeSliderInt) {
        LevelSpec.forCustomDifficulty(activeSliderInt, TargetDisplayMode.MIXED)
    }
    val difficultyLabel = remember(customSpec.levelNumber) {
        huntDifficultyLabel(customSpec.levelNumber)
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
        contentPadding = PaddingValues(top = 8.dp, bottom = 114.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Challenge Level Slider Card (above Your Own Paragraph)
        item(key = "hunt_challenge_slider") {
            Box(modifier = Modifier.padding(horizontal = 18.dp)) {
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
                            SectionKicker(text = "Unlimited Hunt · Difficulty", accentColor = ClayBlue)
                            Surface(
                                shape = CircleShape,
                                color = ClayYellowContainer,
                                border = BorderStroke(1.dp, ClayYellow.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = "LV ${customSpec.levelNumber} · ${difficultyLabel.uppercase()}",
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 12.sp,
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
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Set your challenge level, then pick a hunt mode below",
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 19.sp,
                                    lineHeight = 25.sp,
                                    color = ClayInk
                                )
                                Text(
                                    text = "$difficultyLabel · ${customSpec.targetWordCount} targets · ${customSpec.maxPassageWords}w generated (full pasted)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ClayMutedInk
                                )
                            }

                            Image(
                                painter = painterResource(id = R.drawable.img_clay_hero_hunt_1796890318494),
                                contentDescription = "WordHunt 3D clay magnifying glass",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(82.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .border(1.5.dp, Color.White, RoundedCornerShape(18.dp))
                            )
                        }

                        MinimalHairlineSlider(
                            value = sliderLevel,
                            onValueChange = { sliderLevel = it.roundToInt().coerceIn(0, 10).toFloat() },
                            onValueChangeFinished = {
                                val committed = sliderLevel.roundToInt().coerceIn(0, 10)
                                if (committed != preferences.customLevel) {
                                    onUpdateCustomLevel(committed)
                                }
                            },
                            label = "CHALLENGE LEVEL (0–10)",
                            valueText = "Lv ${customSpec.levelNumber} · $difficultyLabel",
                            valueRange = 0f..10f,
                            accentColor = ClayBlue,
                            modifier = Modifier.testTag("custom_level_slider")
                        )

                        val rewardCoins = HuntCoinEconomy.rewardForHuntDifficulty(customSpec.levelNumber)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ClayYellowContainer.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, ClayYellow.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("hunt_coin_wallet_pill")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MonetizationOn,
                                        contentDescription = "Coins balance",
                                        tint = ClayYellowLip,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "${preferences.coins} Coins",
                                        fontFamily = FredokaFontFamily,
                                        fontSize = 14.sp,
                                        color = OnClayYellowContainer
                                    )
                                }
                                Text(
                                    text = "+$rewardCoins coins/win · 100 = 1 ★",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OnClayYellowContainer.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Full-Width Play Your Own Paragraph Clay Card
        item(key = "hunt_custom_paragraph") {
            Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                ClayCard(
                    topColor = ClayWhite,
                    bottomColor = ClayGreenContainer.copy(alpha = 0.5f),
                    lipColor = ClayWhiteLip,
                    cornerRadius = 22.dp,
                    lipHeight = 5.dp,
                    modifier = Modifier.fillMaxWidth()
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
                                .heightIn(min = 52.dp)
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
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Play Your Own Paragraph",
                                        fontFamily = FredokaFontFamily,
                                        fontSize = 17.5.sp,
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
                                        text = "Play My Paragraph",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Full-Width Daily News Topics Clay Card (right below Play Your Own Paragraph)
        item(key = "hunt_daily_news") {
            Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                ClayCard(
                    topColor = ClayWhite,
                    bottomColor = ClayRedContainer.copy(alpha = 0.52f),
                    lipColor = ClayWhiteLip,
                    cornerRadius = 22.dp,
                    lipHeight = 5.dp,
                    onClick = onOpenNewsTopics,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_news_topics_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                            .heightIn(min = 52.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        Brush.verticalGradient(listOf(ClayRedTop, ClayRed))
                                    )
                                    .border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Newspaper,
                                    contentDescription = "Daily News icon",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Daily News",
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 17.5.sp,
                                    color = ClayInk
                                )
                                Text(
                                    text = "${HuntNewsCatalog.all.size} live news topics · World, Tech, Science & more",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OnClayRedContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Open Daily News topics",
                            tint = ClayRed,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // 4. Four Hunt Modes in a clean 2-Column Grid
        item(key = "hunt_modes_kicker") {
            Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                SectionKicker(text = "Hunt Modes", accentColor = ClayBlue)
            }
        }
        item(key = "hunt_modes_row_1") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                        HuntModeGridCard(
                            title = "Meaningful Words",
                            subtitle = "Pure vocabulary wall",
                            badgeTheme = PassageTheme.WORD_SWARM,
                            palette = clayPaletteForTheme(PassageTheme.WORD_SWARM),
                            onClick = { onPlayHuntMode(PassageTheme.WORD_SWARM) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hunt_mode_meaningful_words")
                        )
                        HuntModeGridCard(
                            title = "Lorem Ipsum",
                            subtitle = "Pronounceable P&C text",
                            badgeTheme = PassageTheme.LOREM_IPSUM,
                            palette = clayPaletteForTheme(PassageTheme.LOREM_IPSUM),
                            onClick = { onPlayHuntMode(PassageTheme.LOREM_IPSUM) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hunt_mode_lorem_ipsum")
                        )
                    }
        }
        item(key = "hunt_modes_row_2") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                        HuntModeGridCard(
                            title = "Gibberish",
                            subtitle = "26-letter P&C clusters",
                            badgeTheme = PassageTheme.GIBBERISH,
                            palette = clayPaletteForTheme(PassageTheme.GIBBERISH),
                            onClick = { onPlayHuntMode(PassageTheme.GIBBERISH) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hunt_mode_gibberish")
                        )
                        HuntModeGridCard(
                            title = "Topics",
                            subtitle = "${HuntTopicsCatalog.all.size} topics · Browse all →",
                            badgeTheme = PassageTheme.BIOLOGY,
                            palette = ClayThemePalette(ClayGreenTop, ClayGreen, ClayGreenLip, ClayGreenContainer, OnClayGreenContainer),
                            onClick = onOpenTopics,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hunt_mode_topics")
                        )
            }
        }

        // 5. Full-Width Tactile Clay Shop Button below Hunt Mode Cards
        item(key = "hunt_open_shop") {
            Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp)) {
                ClayCard(
                    topColor = ClayYellowTop,
                    bottomColor = ClayYellow,
                    lipColor = ClayYellowLip,
                    cornerRadius = 22.dp,
                    lipHeight = 5.dp,
                    onClick = onOpenShop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .testTag("open_shop_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.72f))
                                    .border(1.dp, Color.White, RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Storefront,
                                    contentDescription = null,
                                    tint = OnClayYellowContainer,
                                    modifier = Modifier.size(23.dp)
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = stringResource(R.string.action_open_shop),
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 18.sp,
                                    color = OnClayYellowContainer
                                )
                                Text(
                                    text = stringResource(R.string.action_open_shop_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OnClayYellowContainer.copy(alpha = 0.86f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = stringResource(R.string.action_open_shop),
                            tint = OnClayYellowContainer,
                            modifier = Modifier.size(22.dp)
                        )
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
    val starsInBatch = preferences.starsInActiveBatch
    val focusSpec = remember(currentFocusLevel) { LevelSpec.forCampaignLevel(currentFocusLevel) }

    NativeLevelsGrid(
        sectionSubtitle = sectionSubtitle,
        visibleLevelEnd = visibleLevelEnd,
        currentFocusLevel = currentFocusLevel,
        targetWordCount = focusSpec.targetWordCount,
        starsInBatch = starsInBatch,
        bonusStarsInBatch = preferences.bonusStarsInActiveBatch,
        completedLevels = preferences.completedCampaignLevels,
        levelStars = preferences.campaignLevelStars,
        onPlayLevel = onPlayLevel,
        modifier = Modifier.fillMaxSize()
    )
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
        contentPadding = PaddingValues(top = 8.dp, bottom = 114.dp)
    ) {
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
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 22.sp,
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
                                    text = if (solvedToday) "Replay Daily Edition" else "Open Today's Edition",
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 17.5.sp,
                                    letterSpacing = 0.3.sp,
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
                            fontFamily = FredokaFontFamily,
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
                    fontFamily = FredokaFontFamily,
                    fontSize = 11.5.sp,
                    letterSpacing = 0.5.sp,
                    color = palette.baseColor
                )
                Text(
                    text = document.title,
                    fontFamily = FredokaFontFamily,
                    fontSize = 16.5.sp,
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
                fontFamily = FredokaFontFamily,
                fontSize = 25.sp,
                color = valueColor
            )
            Text(
                text = label,
                fontFamily = FredokaFontFamily,
                fontSize = 12.sp,
                letterSpacing = 0.4.sp,
                color = valueColor.copy(alpha = 0.85f),
                textAlign = TextAlign.Center
            )
        }
    }
}

private fun huntDifficultyLabel(level: Int): String =
    com.example.domain.engine.HuntDifficultyCatalog.labelFor(level)

@Composable
private fun HuntModeGridCard(
    title: String,
    subtitle: String,
    badgeTheme: PassageTheme,
    palette: ClayThemePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ClayCard(
        topColor = ClayWhite,
        bottomColor = palette.containerColor.copy(alpha = 0.52f),
        lipColor = ClayWhiteLip,
        borderColor = Color.White,
        cornerRadius = 22.dp,
        lipHeight = 4.dp,
        onClick = onClick,
        modifier = modifier.heightIn(min = 112.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ClayThemeBadgeIcon(
                theme = badgeTheme,
                palette = palette,
                selected = false,
                modifier = Modifier.size(42.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    fontFamily = FredokaFontFamily,
                    fontSize = 16.5.sp,
                    lineHeight = 20.sp,
                    color = ClayInk,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.onContainerColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
