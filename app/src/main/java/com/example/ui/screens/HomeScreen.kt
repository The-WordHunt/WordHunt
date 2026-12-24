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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import com.example.data.local.SavedHuntSummary
import com.example.data.remote.firebase.AuthUser
import com.example.data.remote.firebase.MultiplayerInviteDoc
import com.example.data.remote.firebase.UsernameSearchResult
import com.example.domain.engine.BatchCatalog
import com.example.domain.engine.HuntAdaptiveEngine
import com.example.domain.engine.HuntDifficultyCatalog
import com.example.domain.engine.HuntMasteryBadge
import com.example.domain.engine.HuntMood
import com.example.domain.engine.HuntTopicsCatalog
import com.example.domain.engine.TextCleaner
import com.example.domain.model.HuntCoinEconomy
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageTheme
import com.example.domain.model.ReadingPreferences
import com.example.domain.model.TargetDisplayMode
import com.example.ui.CloudSyncUiState
import com.example.ui.LoadingUiState
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.ClayCoinIcon
import com.example.ui.components.ClayDiamondIcon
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
    onPlayCampaignLevel: (Int) -> Unit,
    onPlayDailyChallenge: () -> Unit,
    onPlaySpecificPassage: (PassageDocument) -> Unit,
    onStartInlineCustomText: (title: String, rawBody: String, onError: (String) -> Unit) -> Unit,
    onOpenPasteText: () -> Unit,
    onOpenShop: () -> Unit,
    onUpdateCustomLevel: (Int) -> Unit,
    onUpdateHuntMood: (HuntMood) -> Unit = {},
    savedHuntSummaries: List<SavedHuntSummary> = emptyList(),
    onResumeSavedHunt: (String) -> Unit = {},
    onDeleteSavedHunt: (String) -> Unit = {},
    authUser: AuthUser? = null,
    cloudSyncState: CloudSyncUiState = CloudSyncUiState.SignedOut,
    friendSearchResults: List<UsernameSearchResult> = emptyList(),
    isSearchingFriends: Boolean = false,
    friendSearchError: String? = null,
    onSignInGoogle: () -> Unit = {},
    onSignOutGoogle: () -> Unit = {},
    onSyncCloudNow: () -> Unit = {},
    onResolveCloudConflict: (Boolean) -> Unit = {},
    onClaimUsername: (String, (Result<String>) -> Unit) -> Unit = { _, _ -> },
    onSearchFriends: (String) -> Unit = {},
    onClearFriendSearch: () -> Unit = {},
    mpPendingInvites: List<MultiplayerInviteDoc> = emptyList(),
    mpErrorMessage: String? = null,
    mpIsBusy: Boolean = false,
    onCreate1v1Duel: () -> Unit = {},
    onCreate2v2TvT: (Int) -> Unit = {},
    onInviteFriendToDuel: (UsernameSearchResult) -> Unit = {},
    onAcceptInvite: (MultiplayerInviteDoc) -> Unit = {},
    onDeclineInvite: (String) -> Unit = {},
    onJoinRoomByCode: (String) -> Unit = {},
    onClearMpError: () -> Unit = {}
) {
    val pagerState = rememberPagerState(initialPage = 1, pageCount = { 3 })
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

    BackHandler(enabled = pagerState.currentPage != 1) {
        dockScrubFlow.value = null
        coroutineScope.launch {
            pagerState.animateScrollToPage(1)
        }
    }

    val onlineTabLabel = stringResource(id = R.string.online_tab_label)
    val onlineTabSubtitle = stringResource(id = R.string.online_tab_subtitle)

    val dockItems = remember(onlineTabLabel) {
        listOf(
            NewspaperDockItem(0, "Hunt", Icons.Rounded.Search, ClayBlue, ClayBlueLip, "nav_tab_hunt"),
            NewspaperDockItem(1, "Levels", Icons.Rounded.GridView, ClayGreen, ClayGreenLip, "nav_tab_levels"),
            NewspaperDockItem(2, onlineTabLabel, Icons.Rounded.Groups, ClayRed, ClayRedLip, "nav_tab_online")
        )
    }

    val activeBatchInfo = remember(preferences.nextRecommendedCampaignLevel) {
        BatchCatalog.infoForLevel(preferences.nextRecommendedCampaignLevel)
    }

    val (activeSubtitle, activeAccent, activeContainerPair) = when (selectedTab) {
        1 -> Triple(
            "Batch ${activeBatchInfo.batchNumber} · ${activeBatchInfo.heading}",
            ClayGreen,
            ClayGreenContainer to OnClayGreenContainer
        )
        2 -> Triple(
            onlineTabSubtitle,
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
                onAccentContainerColor = activeContainerPair.second,
                coins = preferences.coins,
                diamonds = preferences.diamonds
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
                    todayDateKey = todayDateKey,
                    onPlayHuntMode = onPlayHuntMode,
                    onOpenTopics = onOpenTopics,
                    onOpenShop = onOpenShop,
                    onPlayDaily = onPlayDailyChallenge,
                    onPlaySpecificPassage = onPlaySpecificPassage,
                    onStartInlineCustomText = onStartInlineCustomText,
                    onOpenFullPasteScreen = onOpenPasteText,
                    onUpdateCustomLevel = onUpdateCustomLevel,
                    onUpdateHuntMood = onUpdateHuntMood,
                    savedHuntSummaries = savedHuntSummaries,
                    onResumeSavedHunt = onResumeSavedHunt,
                    onDeleteSavedHunt = onDeleteSavedHunt
                )
                1 -> LevelsTabContent(
                    sectionSubtitle = "Stage Challenge · Spot & Advance",
                    preferences = preferences,
                    onPlayLevel = onPlayCampaignLevel
                )
                else -> OnlineTabContent(
                    preferences = preferences,
                    authUser = authUser,
                    cloudSyncState = cloudSyncState,
                    friendSearchResults = friendSearchResults,
                    isSearchingFriends = isSearchingFriends,
                    friendSearchError = friendSearchError,
                    onSignInClick = onSignInGoogle,
                    onSignOutClick = onSignOutGoogle,
                    onSyncNowClick = onSyncCloudNow,
                    onResolveConflict = onResolveCloudConflict,
                    onClaimUsername = onClaimUsername,
                    onSearchFriends = onSearchFriends,
                    onClearFriendSearch = onClearFriendSearch,
                    pendingInvites = mpPendingInvites,
                    mpErrorMessage = mpErrorMessage,
                    mpIsBusy = mpIsBusy,
                    onCreate1v1Duel = onCreate1v1Duel,
                    onCreate2v2TvT = onCreate2v2TvT,
                    onInviteFriendToDuel = onInviteFriendToDuel,
                    onAcceptInvite = onAcceptInvite,
                    onDeclineInvite = onDeclineInvite,
                    onJoinRoomByCode = onJoinRoomByCode,
                    onClearMpError = onClearMpError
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
    todayDateKey: String,
    onPlayHuntMode: (PassageTheme) -> Unit,
    onOpenTopics: () -> Unit,
    onOpenShop: () -> Unit,
    onPlayDaily: () -> Unit,
    onPlaySpecificPassage: (PassageDocument) -> Unit,
    onStartInlineCustomText: (title: String, rawBody: String, onError: (String) -> Unit) -> Unit,
    onOpenFullPasteScreen: () -> Unit,
    onUpdateCustomLevel: (Int) -> Unit,
    onUpdateHuntMood: (HuntMood) -> Unit,
    savedHuntSummaries: List<SavedHuntSummary>,
    onResumeSavedHunt: (String) -> Unit,
    onDeleteSavedHunt: (String) -> Unit
) {
    val activeMood = preferences.huntMood
    val masteryBadge = preferences.overallHuntBadge
    val badgeBg = when (masteryBadge) {
        HuntMasteryBadge.BRONZE -> ClayRedContainer
        HuntMasteryBadge.SILVER -> ClayBlueContainer
        HuntMasteryBadge.GOLD -> ClayYellowContainer
    }
    val badgeTint = when (masteryBadge) {
        HuntMasteryBadge.BRONZE -> OnClayRedContainer
        HuntMasteryBadge.SILVER -> OnClayBlueContainer
        HuntMasteryBadge.GOLD -> OnClayYellowContainer
    }
    val badgeBorder = when (masteryBadge) {
        HuntMasteryBadge.BRONZE -> ClayRed.copy(alpha = 0.45f)
        HuntMasteryBadge.SILVER -> ClayBlue.copy(alpha = 0.45f)
        HuntMasteryBadge.GOLD -> ClayYellow.copy(alpha = 0.65f)
    }

    var sliderLevel by remember(preferences.customLevel) {
        mutableFloatStateOf(preferences.customLevel.coerceIn(0, 10).toFloat())
    }
    val selectedLv = sliderLevel.roundToInt().coerceIn(0, 10)
    val selectedQuota = remember(selectedLv) { HuntDifficultyCatalog.freeAssistQuotaFor(selectedLv) }
    val selectedCoinRange = remember(selectedLv) { HuntDifficultyCatalog.coinRangeFor(selectedLv) }
    val selectedWords = remember(selectedLv) { HuntDifficultyCatalog.wordsFor(selectedLv) }
    val selectedTargets = remember(selectedLv) { HuntDifficultyCatalog.targetCountFor(selectedLv) }
    val minCustomWords = remember(selectedLv) { HuntDifficultyCatalog.minCustomWordsFor(selectedLv) }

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
        // 0. Full-width Clay Shop Card (moved from pinned masthead)
        item(key = "hunt_open_shop_card") {
            Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                ClayCard(
                    onClick = onOpenShop,
                    topColor = Color(0xFFFFFBF0),
                    bottomColor = ClayYellowContainer,
                    lipColor = ClayYellowLip.copy(alpha = 0.55f),
                    borderColor = ClayYellow.copy(alpha = 0.45f),
                    cornerRadius = 22.dp,
                    lipHeight = 4.5.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .testTag("open_shop_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Brush.verticalGradient(listOf(ClayYellowTop, ClayYellow)))
                                .border(1.2.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Storefront,
                                contentDescription = stringResource(R.string.action_open_shop),
                                tint = OnClayYellowContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.action_open_shop),
                                fontFamily = FredokaFontFamily,
                                fontSize = 16.sp,
                                lineHeight = 19.sp,
                                color = OnClayYellowContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.action_open_shop_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = OnClayYellowContainer.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            ClayCoinIcon(size = 22.dp)
                            ClayDiamondIcon(size = 20.dp)
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "Open Shop",
                                tint = OnClayYellowContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // 1. Manual LV 0–10 Slider Card (live free-assist chips & Coin range preview)
        item(key = "hunt_level_slider_card") {
            Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                ClayCard(
                    topColor = ClayWhite,
                    bottomColor = ClayBlueContainer.copy(alpha = 0.42f),
                    lipColor = ClayBlueLip.copy(alpha = 0.45f),
                    cornerRadius = 26.dp,
                    lipHeight = 6.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = ClayBlueContainer,
                                    border = BorderStroke(1.dp, ClayBlue.copy(alpha = 0.42f)),
                                    modifier = Modifier.testTag("hunt_selected_level_badge")
                                ) {
                                    Text(
                                        text = "LV $selectedLv · ${HuntDifficultyCatalog.labelFor(selectedLv).uppercase()}",
                                        fontFamily = FredokaFontFamily,
                                        fontSize = 11.5.sp,
                                        color = OnClayBlueContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                    )
                                }
                                Text(
                                    text = "Pick your Hunt level",
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 18.sp,
                                    lineHeight = 23.sp,
                                    color = ClayInk
                                )
                                Text(
                                    text = "${selectedWords} words · $selectedTargets target clues · No timer penalty",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ClayMutedInk
                                )
                            }

                            Image(
                                painter = painterResource(id = R.drawable.img_clay_hero_hunt_1796890318494),
                                contentDescription = "WordHunt 3D clay magnifying glass",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .border(1.5.dp, Color.White, RoundedCornerShape(18.dp))
                            )
                        }

                        // Manual LV 0..10 Slider
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Slider(
                                value = sliderLevel,
                                onValueChange = { sliderLevel = it },
                                onValueChangeFinished = {
                                    val snapped = sliderLevel.roundToInt().coerceIn(0, 10)
                                    sliderLevel = snapped.toFloat()
                                    if (snapped != preferences.customLevel) {
                                        onUpdateCustomLevel(snapped)
                                    }
                                },
                                valueRange = 0f..10f,
                                steps = 9,
                                colors = SliderDefaults.colors(
                                    thumbColor = ClayBlue,
                                    activeTrackColor = ClayBlue,
                                    inactiveTrackColor = ClaySoftTray,
                                    activeTickColor = Color.White.copy(alpha = 0.85f),
                                    inactiveTickColor = ClayBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("hunt_level_slider")
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("LV 0", style = MaterialTheme.typography.labelSmall, color = ClayMutedInk)
                                Text("LV 5", style = MaterialTheme.typography.labelSmall, color = ClayMutedInk)
                                Text("LV 10", style = MaterialTheme.typography.labelSmall, color = ClayMutedInk)
                            }
                        }

                        // Live Free Assist Chips (H · C · R)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("hunt_quota_chips"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HuntQuotaMiniChip(
                                label = "Hint",
                                value = "${selectedQuota.hints}",
                                bg = ClayYellowContainer,
                                border = ClayYellow.copy(alpha = 0.5f),
                                tint = OnClayYellowContainer,
                                modifier = Modifier.weight(1f)
                            )
                            HuntQuotaMiniChip(
                                label = "Clue",
                                value = "${selectedQuota.clueHelpers}",
                                bg = ClayGreenContainer,
                                border = ClayGreen.copy(alpha = 0.45f),
                                tint = OnClayGreenContainer,
                                modifier = Modifier.weight(1f)
                            )
                            HuntQuotaMiniChip(
                                label = "Reveal",
                                value = if (selectedQuota.revealers > 0) "${selectedQuota.revealers}" else "LV 5+",
                                bg = if (selectedQuota.revealers > 0) ClayBlueContainer else ClaySoftTray,
                                border = if (selectedQuota.revealers > 0) ClayBlue.copy(alpha = 0.45f) else ClayBorder,
                                tint = if (selectedQuota.revealers > 0) OnClayBlueContainer else ClayMutedInk,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Live Coin Range Preview Pill
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ClayYellowContainer.copy(alpha = 0.78f),
                            border = BorderStroke(1.dp, ClayYellow.copy(alpha = 0.48f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("hunt_coin_range_preview")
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
                                    ClayCoinIcon(size = 20.dp)
                                    Text(
                                        text = "${selectedCoinRange.first}–${selectedCoinRange.second} Coins",
                                        fontFamily = FredokaFontFamily,
                                        fontSize = 14.5.sp,
                                        color = OnClayYellowContainer
                                    )
                                }
                                Text(
                                    text = "Free assists · 50/50 score",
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
                                        text = "Playground (0 c) · $minCustomWords words min at LV $selectedLv",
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
                                    placeholder = { Text("Paste at least $minCustomWords words...") },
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
                                        text = if (customWordCount < minCustomWords) {
                                            "$customWordCount / $minCustomWords words min"
                                        } else {
                                            "$customWordCount words ready"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (customWordCount >= minCustomWords) ClayGreen else ClayMutedInk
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
                                    enabled = customWordCount >= minCustomWords,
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

        // 3. Daily Edition Card (moved cleanly from former Daily tab with full streak & stats preserved)
        item(key = "hunt_daily_edition") {
            val solvedToday = preferences.dailySolvedDate == todayDateKey
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ClayCard(
                    topColor = ClayWhite,
                    bottomColor = ClayRedContainer.copy(alpha = 0.62f),
                    lipColor = ClayRedLip.copy(alpha = 0.35f),
                    cornerRadius = 24.dp,
                    lipHeight = 5.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hunt_daily_edition_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionKicker(text = "Daily Edition · $todayDateKey", accentColor = ClayRed)
                            Surface(
                                shape = CircleShape,
                                color = if (solvedToday) ClayGreenContainer else ClayYellowContainer,
                                border = BorderStroke(
                                    1.dp,
                                    if (solvedToday) ClayGreen.copy(alpha = 0.4f) else ClayYellow.copy(alpha = 0.5f)
                                )
                            ) {
                                Text(
                                    text = if (solvedToday) "SOLVED TODAY" else "STREAK ${preferences.dailyStreak}D",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (solvedToday) OnClayGreenContainer else OnClayYellowContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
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
                                    text = if (solvedToday) {
                                        "Today's Daily Challenge Complete!"
                                    } else {
                                        "The Daily WordHunt Dispatch"
                                    },
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 19.sp,
                                    lineHeight = 24.sp,
                                    color = ClayInk
                                )
                                Text(
                                    text = if (solvedToday) {
                                        "Best Today: ${preferences.dailyBestAccuracyPct}% accuracy in ${preferences.dailyBestSeconds}s. Replay anytime!"
                                    } else {
                                        "Same 1,200-word passage for every reader today with 6 curated clues."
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
                                    .size(76.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .border(1.5.dp, Color.White, RoundedCornerShape(18.dp))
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
                                    fontSize = 16.5.sp,
                                    letterSpacing = 0.2.sp,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ClayStatTile(
                        label = "DAILY STREAK",
                        value = "${preferences.dailyStreak}d",
                        topColor = ClayYellowContainer,
                        bottomColor = ClayYellowContainer.copy(alpha = 0.72f),
                        lipColor = ClayYellowLip.copy(alpha = 0.55f),
                        valueColor = OnClayYellowContainer,
                        modifier = Modifier.weight(1f)
                    )
                    ClayStatTile(
                        label = "SOLVED TOTAL",
                        value = "${preferences.totalSolved}",
                        topColor = ClayBlueContainer,
                        bottomColor = ClayBlueContainer.copy(alpha = 0.72f),
                        lipColor = ClayBlueLip.copy(alpha = 0.45f),
                        valueColor = OnClayBlueContainer,
                        modifier = Modifier.weight(1f)
                    )
                    ClayStatTile(
                        label = "CLEARED",
                        value = "${preferences.completedCampaignLevels.size}",
                        topColor = ClayGreenContainer,
                        bottomColor = ClayGreenContainer.copy(alpha = 0.72f),
                        lipColor = ClayGreenLip.copy(alpha = 0.45f),
                        valueColor = OnClayGreenContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 4. Four Hunt Modes as compact Full-Width Stacked Cards
        item(key = "hunt_modes_kicker") {
            Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                SectionKicker(text = "Hunt Modes", accentColor = ClayBlue)
            }
        }
        item(key = "hunt_modes_stacked_list") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HuntModeFullWidthCard(
                    title = "Meaningful Words",
                    subtitle = "Pure vocabulary wall · ${selectedWords}w · LV $selectedLv",
                    badgeTheme = PassageTheme.WORD_SWARM,
                    palette = clayPaletteForTheme(PassageTheme.WORD_SWARM),
                    onClick = { onPlayHuntMode(PassageTheme.WORD_SWARM) },
                    modifier = Modifier.testTag("hunt_mode_meaningful_words")
                )
                HuntModeFullWidthCard(
                    title = "Lorem Ipsum",
                    subtitle = "Pronounceable P&C text · ${selectedWords}w · LV $selectedLv",
                    badgeTheme = PassageTheme.LOREM_IPSUM,
                    palette = clayPaletteForTheme(PassageTheme.LOREM_IPSUM),
                    onClick = { onPlayHuntMode(PassageTheme.LOREM_IPSUM) },
                    modifier = Modifier.testTag("hunt_mode_lorem_ipsum")
                )
                HuntModeFullWidthCard(
                    title = "Gibberish",
                    subtitle = "26-letter P&C clusters · ${selectedWords}w · LV $selectedLv",
                    badgeTheme = PassageTheme.GIBBERISH,
                    palette = clayPaletteForTheme(PassageTheme.GIBBERISH),
                    onClick = { onPlayHuntMode(PassageTheme.GIBBERISH) },
                    modifier = Modifier.testTag("hunt_mode_gibberish")
                )
                HuntModeFullWidthCard(
                    title = "Topics",
                    subtitle = "${HuntTopicsCatalog.all.size} knowledge topics · Browse all",
                    badgeTheme = PassageTheme.BIOLOGY,
                    palette = ClayThemePalette(ClayGreenTop, ClayGreen, ClayGreenLip, ClayGreenContainer, OnClayGreenContainer),
                    onClick = onOpenTopics,
                    modifier = Modifier.testTag("hunt_mode_topics")
                )
            }
        }

        // 5. Saved Games (up to 10 local Hunt checkpoints)
        if (savedHuntSummaries.isNotEmpty()) {
            item(key = "hunt_saved_games_kicker") {
                Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                    SectionKicker(
                        text = "Saved Games (${savedHuntSummaries.size}/${HuntAdaptiveEngine.MAX_SAVED_HUNTS})",
                        accentColor = ClayYellowLip
                    )
                }
            }
            items(
                items = savedHuntSummaries,
                key = { "saved_hunt_${it.id}" }
            ) { saved ->
                val mins = saved.elapsedSeconds / 60
                val secs = saved.elapsedSeconds % 60
                val elapsedText = String.format(java.util.Locale.US, "%d:%02d", mins, secs)
                Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                    ClayCard(
                        topColor = ClayWhite,
                        bottomColor = ClayYellowContainer.copy(alpha = 0.32f),
                        lipColor = ClayWhiteLip,
                        cornerRadius = 20.dp,
                        lipHeight = 4.dp,
                        onClick = { onResumeSavedHunt(saved.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("saved_hunt_card_${saved.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = saved.title,
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 15.5.sp,
                                    color = ClayInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${saved.foundCount}/${saved.totalCount} words · $elapsedText · ${saved.mood.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ClayMutedInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                onClick = { onResumeSavedHunt(saved.id) },
                                shape = CircleShape,
                                color = ClayBlueContainer,
                                border = BorderStroke(1.dp, ClayBlue.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("saved_hunt_resume_${saved.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Resume saved Hunt",
                                        tint = OnClayBlueContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Resume",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = OnClayBlueContainer
                                    )
                                }
                            }
                            androidx.compose.material3.IconButton(
                                onClick = { onDeleteSavedHunt(saved.id) },
                                modifier = Modifier.testTag("saved_hunt_delete_${saved.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete saved Hunt",
                                    tint = ClayRed,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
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
    val pureReadsInBatch = preferences.pureReadsInActiveBatch
    val starsInBatch = preferences.starsInActiveBatch
    val focusSpec = remember(currentFocusLevel) { LevelSpec.forCampaignLevel(currentFocusLevel) }
    val batchInfo = remember(currentFocusLevel) { BatchCatalog.infoForLevel(currentFocusLevel) }

    NativeLevelsGrid(
        sectionSubtitle = sectionSubtitle,
        visibleLevelEnd = visibleLevelEnd,
        currentFocusLevel = currentFocusLevel,
        targetWordCount = focusSpec.targetWordCount,
        clearedInBatch = clearedInBatch,
        pureReadsInBatch = pureReadsInBatch,
        starsInBatch = starsInBatch,
        batchNumber = batchInfo.batchNumber,
        batchHeading = batchInfo.heading,
        completedLevels = preferences.completedCampaignLevels,
        pureReadLevels = preferences.pureReadCampaignLevels,
        levelStars = preferences.campaignLevelStars,
        onPlayLevel = onPlayLevel,
        modifier = Modifier.fillMaxSize()
    )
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
private fun HuntQuotaMiniChip(
    label: String,
    value: String,
    bg: Color,
    border: Color,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tint.copy(alpha = 0.85f),
                maxLines = 1
            )
            Text(
                text = value,
                fontFamily = FredokaFontFamily,
                fontSize = 13.sp,
                color = tint,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun HuntModeFullWidthCard(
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
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 66.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ClayThemeBadgeIcon(
                theme = badgeTheme,
                palette = palette,
                selected = false,
                modifier = Modifier.size(44.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    fontFamily = FredokaFontFamily,
                    fontSize = 16.5.sp,
                    lineHeight = 20.sp,
                    color = ClayInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.onContainerColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = "Open $title",
                tint = palette.baseColor,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
