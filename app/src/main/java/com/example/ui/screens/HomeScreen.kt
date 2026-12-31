package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollConfiguration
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MonetizationOn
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.IntState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.local.SavedHuntSummary
import com.example.data.remote.firebase.AuthUser
import com.example.data.remote.firebase.MultiplayerInviteDoc
import com.example.data.remote.firebase.MultiplayerRoomConfig
import com.example.data.remote.firebase.UsernameSearchResult
import com.example.domain.engine.BatchCatalog
import com.example.domain.engine.BatchUnlockStatus
import com.example.domain.engine.GlobalAttemptAccess
import com.example.domain.engine.GlobalChallengeSpec
import com.example.domain.engine.HuntAdaptiveEngine
import com.example.domain.engine.HuntDifficultyCatalog
import com.example.domain.engine.HuntMasteryBadge
import com.example.domain.engine.HuntMood
import com.example.domain.engine.HuntTopicsCatalog
import com.example.domain.engine.RankBadgeInfo
import com.example.domain.engine.TextCleaner
import com.example.domain.model.HuntCoinEconomy
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageTheme
import com.example.domain.model.ReadingPreferences
import com.example.domain.model.TargetDisplayMode
import com.example.ui.CloudSyncUiState
import com.example.ui.GlobalLeaderboardUiState
import com.example.ui.LoadingUiState
import com.example.ui.components.BlockingLoadingOverlay
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.ClayCoinIcon
import com.example.ui.components.ClayDiamondIcon
import androidx.annotation.DrawableRes
import com.example.ui.components.ClayThemePalette
import com.example.ui.components.EditorialDoubleRule
import com.example.ui.components.FloatingNewspaperDock
import com.example.ui.components.HuntLevelArcDialCard
import com.example.ui.components.LocalRewardFxController
import com.example.ui.components.MinimalHairlineSlider
import com.example.ui.components.NewspaperDockItem
import com.example.ui.components.NewspaperMasthead
import com.example.ui.components.SectionKicker
import com.example.ui.components.clayPaletteForTheme
import com.example.ui.components.verticalSpringBounce
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueContainer
import com.example.ui.theme.ClayBlueLip
import com.example.ui.theme.ClayBlueTop
import com.example.ui.theme.ClayBorder
import com.example.ui.theme.ClayCanvas
import com.example.ui.theme.ClayCardBorder
import com.example.ui.theme.ClayCoinPillTop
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
import com.example.ui.theme.LightClayPalette
import com.example.ui.theme.OnClayBlueContainer
import com.example.ui.theme.OnClayGreenContainer
import com.example.ui.theme.OnClayRedContainer
import com.example.ui.theme.OnClayYellowContainer
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    curatedPassages: List<PassageDocument>,
    preferences: ReadingPreferences,
    loadingState: LoadingUiState,
    todayDateKey: String,
    onPlayHuntMode: (PassageTheme) -> Unit,
    onOpenTopics: () -> Unit,
    onPlayCampaignLevel: (Int) -> Unit,
    onOpenBatchLevels: (Int) -> Unit = {},
    onPlayDailyChallenge: (confirmDiamondSpend: Boolean) -> Unit,
    onPlaySpecificPassage: (PassageDocument) -> Unit,
    onStartInlineCustomText: (title: String, rawBody: String, onError: (String) -> Unit) -> Unit,
    onOpenPasteText: () -> Unit,
    onOpenShop: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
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
    onClearMpError: () -> Unit = {},
    mpRoomConfig: MultiplayerRoomConfig = MultiplayerRoomConfig(),
    onUpdateMpRoomConfig: ((MultiplayerRoomConfig) -> MultiplayerRoomConfig) -> Unit = {},
    onUpdateOnlineProfile: (displayName: String, avatarId: String) -> Unit = { _, _ -> },
    globalAttemptAccess: GlobalAttemptAccess = GlobalAttemptAccess(0, GlobalChallengeSpec.MAX_ATTEMPTS_PER_DAY, 1, 0, false, false),
    globalChallengeMessage: String? = null,
    onClearGlobalMessage: () -> Unit = {},
    rankBadgeInfo: RankBadgeInfo? = null,
    globalLeaderboardState: GlobalLeaderboardUiState = GlobalLeaderboardUiState.Idle,
    onRefreshGlobalLeaderboard: (force: Boolean, limit: Int) -> Unit = { _, _ -> },
    onCancelLoading: () -> Unit = {}
) {
    val pagerState = rememberPagerState(initialPage = 1, pageCount = { 3 })
    val coroutineScope = rememberCoroutineScope()
    val fxController = LocalRewardFxController.current
    LaunchedEffect(Unit) {
        delay(120L)
        fxController.triggerPendingHudArrival(
            currentCoins = preferences.coins,
            currentDiamonds = preferences.diamonds
        )
    }
    var pagerScrollJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var lastScrubbedFraction by remember { mutableStateOf<Float?>(null) }
    var directSkipTarget by remember { mutableStateOf<Int?>(null) }
    val dockScrubFlow = remember { kotlinx.coroutines.flow.MutableStateFlow<Float?>(null) }
    LaunchedEffect(pagerState) {
        dockScrubFlow.collectLatest { fraction ->
            if (fraction != null) {
                pagerScrollJob?.cancel()
                directSkipTarget = null
                val targetPage = fraction.roundToInt().coerceIn(0, 2)
                val offsetFraction = (fraction - targetPage).coerceIn(-0.5f, 0.5f)
                pagerState.scrollToPage(targetPage, offsetFraction)
            }
        }
    }
    val selectedTab by remember(pagerState) {
        androidx.compose.runtime.derivedStateOf {
            (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                .coerceIn(0f, 2f)
                .roundToInt()
        }
    }
    LaunchedEffect(pagerState.isScrollInProgress) {
        if (!pagerState.isScrollInProgress) {
            directSkipTarget = null
        }
    }
    var lockedBatchDialogStatus by remember { mutableStateOf<BatchUnlockStatus?>(null) }

    val tabSpringSpec = remember {
        spring<Float>(
            dampingRatio = 0.78f,
            stiffness = 380f
        )
    }

    val smoothAnimateToTab: (Int) -> Unit = remember(pagerState, coroutineScope, tabSpringSpec) {
        { target ->
            val clamped = target.coerceIn(0, 2)
            val startFraction = lastScrubbedFraction
            lastScrubbedFraction = null
            dockScrubFlow.value = null
            pagerScrollJob?.cancel()
            val startPage = startFraction?.roundToInt()?.coerceIn(0, 2) ?: pagerState.currentPage
            directSkipTarget = if (startFraction == null && abs(startPage - clamped) >= 2) clamped else null
            pagerScrollJob = coroutineScope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                if (startFraction != null) {
                    val sPage = startFraction.roundToInt().coerceIn(0, 2)
                    val sOff = (startFraction - sPage).coerceIn(-0.5f, 0.5f)
                    pagerState.scrollToPage(sPage, sOff)
                }
                pagerState.animateScrollToPage(
                    page = clamped,
                    animationSpec = tabSpringSpec
                )
                directSkipTarget = null
            }
        }
    }

    val context = LocalContext.current
    var showExitDialog by remember { mutableStateOf(false) }

    BackHandler {
        if (pagerState.currentPage != 1) {
            smoothAnimateToTab(1)
        } else {
            showExitDialog = true
        }
    }

    val onlineTabLabel = stringResource(id = R.string.online_tab_label)

    val dockItems = remember(onlineTabLabel) {
        listOf(
            NewspaperDockItem(0, "Hunt", Icons.Rounded.Search, ClayBlue, ClayBlueLip, "nav_tab_hunt"),
            NewspaperDockItem(1, "Levels", Icons.Rounded.GridView, ClayGreen, ClayGreenLip, "nav_tab_levels"),
            NewspaperDockItem(2, onlineTabLabel, Icons.Rounded.Groups, ClayRed, ClayRedLip, "nav_tab_online")
        )
    }

    val pagerFlingBehavior = PagerDefaults.flingBehavior(
        state = pagerState,
        snapPositionalThreshold = 0.32f,
        snapAnimationSpec = tabSpringSpec
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ClayCanvas)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            NewspaperMasthead(
                coins = preferences.coins,
                diamonds = preferences.diamonds,
                onOpenSettings = onOpenSettings,
                showProfileIcon = selectedTab == 2,
                profileAvatarId = if (authUser != null) preferences.avatarId else null,
                onOpenProfile = onOpenProfile
            )

            CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 2,
                    flingBehavior = pagerFlingBehavior,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clipToBounds()
                ) { tab ->
                    when (tab) {
                        0 -> HuntTabContent(
                            customLevel = preferences.customLevel,
                            onPlayHuntMode = onPlayHuntMode,
                            onOpenTopics = onOpenTopics,
                            onOpenShop = onOpenShop,
                            onStartInlineCustomText = onStartInlineCustomText,
                            onOpenFullPasteScreen = onOpenPasteText,
                            onUpdateCustomLevel = onUpdateCustomLevel,
                            savedHuntSummaries = savedHuntSummaries,
                            onResumeSavedHunt = onResumeSavedHunt,
                            onDeleteSavedHunt = onDeleteSavedHunt
                        )
                        1 -> LevelsBatchesList(
                            unlockedCampaignBatches = preferences.unlockedCampaignBatches,
                            campaignLevelStars = preferences.campaignLevelStars,
                            completedCampaignLevels = preferences.completedCampaignLevels,
                            nextRecommendedCampaignLevel = preferences.nextRecommendedCampaignLevel,
                            onBatchClick = { status ->
                                if (status.isUnlocked) {
                                    onOpenBatchLevels(status.info.batchNumber)
                                } else {
                                    lockedBatchDialogStatus = status
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                        else -> OnlineTabContent(
                            coins = preferences.coins,
                            diamonds = preferences.diamonds,
                            totalSolved = preferences.totalSolved,
                            clearedLevelsCount = preferences.completedCampaignLevels.size,
                            dailySolvedDate = preferences.dailySolvedDate,
                            dailyStreak = preferences.dailyStreak,
                            dailyBestAccuracyPct = preferences.dailyBestAccuracyPct,
                            dailyBestSeconds = preferences.dailyBestSeconds,
                            todayDateKey = todayDateKey,
                            onPlayDaily = onPlayDailyChallenge,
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
                            onClearMpError = onClearMpError,
                            displayName = preferences.displayName,
                            avatarId = preferences.avatarId,
                            rankTier = preferences.rankTier,
                            onlineWins = preferences.wins,
                            onlineLosses = preferences.losses,
                            onlineDraws = preferences.draws,
                            roomConfig = mpRoomConfig,
                            onUpdateRoomConfig = onUpdateMpRoomConfig,
                            onUpdateOnlineProfile = onUpdateOnlineProfile,
                            globalAttemptAccess = globalAttemptAccess,
                            globalChallengeBestScore = preferences.globalChallengeBestScore,
                            globalChallengeMessage = globalChallengeMessage,
                            onClearGlobalMessage = onClearGlobalMessage,
                            rankBadgeInfo = rankBadgeInfo,
                            globalLeaderboardState = globalLeaderboardState,
                            onRefreshGlobalLeaderboard = onRefreshGlobalLeaderboard,
                            onOpenProfile = onOpenProfile
                        )
                    }
                }
            }
        }

        val floatingPlayLevel = preferences.nextRecommendedCampaignLevel
        val showFloatingPlayPill by remember {
            androidx.compose.runtime.derivedStateOf {
                directSkipTarget == null && (
                    pagerState.currentPage == 1 ||
                        pagerState.targetPage == 1 ||
                        (pagerState.currentPage == 0 && pagerState.currentPageOffsetFraction > 0.04f) ||
                        (pagerState.currentPage == 2 && pagerState.currentPageOffsetFraction < -0.04f)
                    )
            }
        }

        // Floating green Play Level pill driven directly by pager swipe progress
        if (showFloatingPlayPill) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 94.dp)
                    .widthIn(max = 260.dp)
                    .graphicsLayer {
                        val p = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 2f)
                        val vis = (1f - abs(p - 1f) * 2.2f).coerceIn(0f, 1f)
                        alpha = vis
                        val s = 0.92f + 0.08f * vis
                        scaleX = s
                        scaleY = s
                        translationY = (1f - vis) * 18.dp.toPx()
                    }
            ) {
                ClayButton(
                    onClick = {
                        if (selectedTab == 1) {
                            onPlayCampaignLevel(floatingPlayLevel)
                        }
                    },
                    topColor = ClayGreenTop,
                    baseColor = ClayGreen,
                    lipColor = ClayGreenLip,
                    cornerRadius = 999.dp,
                    lipHeight = 5.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("play_current_level_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Play Level $floatingPlayLevel",
                            fontFamily = FredokaFontFamily,
                            fontSize = 16.5.sp,
                            letterSpacing = 0.2.sp,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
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
                directSkipTarget = null
                lastScrubbedFraction = fraction
                dockScrubFlow.value = fraction
            },
            onSelect = smoothAnimateToTab,
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        lockedBatchDialogStatus?.let { lockedStatus ->
            val prevBatchNum = lockedStatus.prevBatchNumber ?: 1
            val prevStatus = remember(
                prevBatchNum,
                preferences.unlockedCampaignBatches,
                preferences.campaignLevelStars,
                preferences.completedCampaignLevels
            ) {
                BatchCatalog.unlockStatus(
                    batchNumber = prevBatchNum,
                    unlockedCampaignBatches = preferences.unlockedCampaignBatches,
                    storedStars = preferences.campaignLevelStars,
                    completedLevels = preferences.completedCampaignLevels
                )
            }
            BatchLockedDialog(
                status = lockedStatus,
                prevBatchUnlocked = prevStatus.isUnlocked,
                onOpenPrevBatch = {
                    lockedBatchDialogStatus = null
                    onOpenBatchLevels(prevBatchNum)
                },
                onDismiss = { lockedBatchDialogStatus = null }
            )
        }

        if (showExitDialog) {
            ExitAppConfirmDialog(
                onCancel = { showExitDialog = false },
                onExit = {
                    showExitDialog = false
                    context.findHostActivity()?.finish()
                }
            )
        }

        if (loadingState.isLoading) {
            BlockingLoadingOverlay(
                statusText = loadingState.statusText,
                onCancel = onCancelLoading
            )
        }
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

@Composable
private fun ExitAppConfirmDialog(
    onCancel: () -> Unit,
    onExit: () -> Unit
) {
    Dialog(onDismissRequest = onCancel) {
        ClayCard(
            topColor = ClayWhite,
            bottomColor = ClaySoftTray,
            lipColor = ClayWhiteLip,
            cornerRadius = 26.dp,
            lipHeight = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("exit_app_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.exit_dialog_title),
                    fontFamily = FredokaFontFamily,
                    fontSize = 22.sp,
                    color = ClayInk,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.exit_dialog_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ClayMutedInk,
                    textAlign = TextAlign.Center
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ClayButton(
                        onClick = onCancel,
                        topColor = ClayWhite,
                        baseColor = ClaySoftTray,
                        lipColor = ClayBorder,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("exit_dialog_cancel_button")
                    ) {
                        Text(
                            text = stringResource(R.string.exit_dialog_cancel),
                            fontFamily = FredokaFontFamily,
                            fontSize = 15.5.sp,
                            color = ClayInk
                        )
                    }
                    ClayButton(
                        onClick = onExit,
                        topColor = ClayRedTop,
                        baseColor = ClayRed,
                        lipColor = ClayRedLip,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("exit_dialog_confirm_button")
                    ) {
                        Text(
                            text = stringResource(R.string.exit_dialog_confirm),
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
private fun HuntTabContent(
    customLevel: Int,
    onPlayHuntMode: (PassageTheme) -> Unit,
    onOpenTopics: () -> Unit,
    onOpenShop: () -> Unit,
    onStartInlineCustomText: (title: String, rawBody: String, onError: (String) -> Unit) -> Unit,
    onOpenFullPasteScreen: () -> Unit,
    onUpdateCustomLevel: (Int) -> Unit,
    savedHuntSummaries: List<SavedHuntSummary>,
    onResumeSavedHunt: (String) -> Unit,
    onDeleteSavedHunt: (String) -> Unit
) {
    // Hold preview level state without reading .intValue in HuntTabContent so dragging the arc
    // dial only recomposes HuntCustomParagraphCard instead of the entire LazyColumn.
    val previewLevelState = remember(customLevel) {
        mutableIntStateOf(customLevel.coerceIn(0, 10))
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .navigationBarsPadding()
            .verticalSpringBounce(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 0. Full-width Clay Shop Card (moved from pinned masthead)
        item(key = "hunt_open_shop_card", contentType = "hunt_shop_card") {
            Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                ClayCard(
                    onClick = onOpenShop,
                    topColor = ClayCoinPillTop,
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
                                .border(1.2.dp, ClayCardBorder, RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Storefront,
                                contentDescription = stringResource(R.string.action_open_shop),
                                tint = LightClayPalette.onYellowContainer,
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
                        }
                    }
                }
            }
        }

        // 1. Uncluttered LV 0–10 Arc Dial Card (stats & earnings live in top-right 'i' popup)
        item(key = "hunt_level_slider_card", contentType = "hunt_arc_dial") {
            HuntLevelArcDialCard(
                currentLevel = customLevel,
                onLevelCommitted = { snapped ->
                    previewLevelState.intValue = snapped
                    if (snapped != customLevel) {
                        onUpdateCustomLevel(snapped)
                    }
                },
                onPreviewLevelChanged = { previewLv ->
                    previewLevelState.intValue = previewLv
                },
                modifier = Modifier.padding(horizontal = 18.dp)
            )
        }

        // 2. Full-Width Play Your Own Paragraph Clay Card (isolated previewLevel read)
        item(key = "hunt_custom_paragraph", contentType = "hunt_custom_paragraph") {
            HuntCustomParagraphCard(
                previewLevelState = previewLevelState,
                onStartInlineCustomText = onStartInlineCustomText,
                onOpenFullPasteScreen = onOpenFullPasteScreen,
                modifier = Modifier.padding(horizontal = 18.dp)
            )
        }

        // 3. Four Hunt Modes as compact Full-Width Stacked Cards
        item(key = "hunt_modes_kicker", contentType = "hunt_kicker") {
            Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                SectionKicker(text = "Hunt Modes", accentColor = ClayBlue)
            }
        }
        item(key = "hunt_mode_item_meaningful", contentType = "hunt_mode_card") {
            Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                HuntModeFullWidthCard(
                    title = "Real Words",
                    subtitle = "Pure vocabulary wall",
                    iconRes = R.drawable.ic_hunt_meaningful_words,
                    palette = clayPaletteForTheme(PassageTheme.WORD_SWARM),
                    onClick = { onPlayHuntMode(PassageTheme.WORD_SWARM) },
                    modifier = Modifier.testTag("hunt_mode_meaningful_words")
                )
            }
        }
        item(key = "hunt_mode_item_lorem", contentType = "hunt_mode_card") {
            Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                HuntModeFullWidthCard(
                    title = "Pseudo",
                    subtitle = "Pronounceable text",
                    iconRes = R.drawable.ic_hunt_lorem_ipsum,
                    palette = clayPaletteForTheme(PassageTheme.LOREM_IPSUM),
                    onClick = { onPlayHuntMode(PassageTheme.LOREM_IPSUM) },
                    modifier = Modifier.testTag("hunt_mode_lorem_ipsum")
                )
            }
        }
        item(key = "hunt_mode_item_gibberish", contentType = "hunt_mode_card") {
            Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                HuntModeFullWidthCard(
                    title = "Gibberish",
                    subtitle = "26-letter clusters",
                    iconRes = R.drawable.ic_hunt_gibberish,
                    palette = clayPaletteForTheme(PassageTheme.GIBBERISH),
                    onClick = { onPlayHuntMode(PassageTheme.GIBBERISH) },
                    modifier = Modifier.testTag("hunt_mode_gibberish")
                )
            }
        }
        item(key = "hunt_mode_item_topics", contentType = "hunt_mode_card") {
            Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                HuntModeFullWidthCard(
                    title = "Topics",
                    subtitle = "${HuntTopicsCatalog.all.size} knowledge topics · Browse all",
                    iconRes = R.drawable.ic_hunt_topics,
                    palette = ClayThemePalette(ClayGreenTop, ClayGreen, ClayGreenLip, ClayGreenContainer, OnClayGreenContainer),
                    onClick = onOpenTopics,
                    modifier = Modifier.testTag("hunt_mode_topics")
                )
            }
        }

        // 5. Saved Games (up to 10 local Hunt checkpoints)
        if (savedHuntSummaries.isNotEmpty()) {
            item(key = "hunt_saved_games_kicker", contentType = "hunt_kicker") {
                Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                    SectionKicker(
                        text = "Saved Games (${savedHuntSummaries.size}/${HuntAdaptiveEngine.MAX_SAVED_HUNTS})",
                        accentColor = ClayYellowLip
                    )
                }
            }
            items(
                items = savedHuntSummaries,
                key = { "saved_hunt_${it.id}" },
                contentType = { "saved_hunt_card" }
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
private fun HuntCustomParagraphCard(
    previewLevelState: IntState,
    onStartInlineCustomText: (title: String, rawBody: String, onError: (String) -> Unit) -> Unit,
    onOpenFullPasteScreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedLv = previewLevelState.intValue
    val minCustomWords = remember(selectedLv) { HuntDifficultyCatalog.minCustomWordsFor(selectedLv) }

    var pasteExpanded by remember { mutableStateOf(false) }
    var customTitle by remember { mutableStateOf("") }
    var customBody by remember { mutableStateOf("") }
    var pasteError by remember { mutableStateOf<String?>(null) }
    var customWordCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(customBody) {
        if (customBody.isBlank()) {
            customWordCount = 0
            return@LaunchedEffect
        }
        delay(90L)
        customWordCount = withContext(Dispatchers.Default) {
            TextCleaner.countWords(customBody)
        }
    }

    val pasteArrowRotation by animateFloatAsState(
        targetValue = if (pasteExpanded) 180f else 0f,
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "paste_arrow_rotation"
    )

    Box(modifier = modifier) {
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
                    .padding(16.dp)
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
                        Text(
                            text = "Play Your Own Paragraph",
                            fontFamily = FredokaFontFamily,
                            fontSize = 17.5.sp,
                            color = ClayInk
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = if (pasteExpanded) "Collapse" else "Expand",
                        tint = ClayInk,
                        modifier = Modifier.graphicsLayer { rotationZ = pasteArrowRotation }
                    )
                }

                AnimatedVisibility(
                    visible = pasteExpanded,
                    enter = expandVertically(
                        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                        expandFrom = Alignment.Top
                    ) + fadeIn(tween(durationMillis = 160)),
                    exit = shrinkVertically(
                        animationSpec = tween(durationMillis = 160, easing = FastOutLinearInEasing),
                        shrinkTowards = Alignment.Top
                    ) + fadeOut(tween(durationMillis = 140, easing = FastOutLinearInEasing))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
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
internal fun ClayStatTile(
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
    @DrawableRes iconRes: Int,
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
            Image(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                modifier = Modifier.size(46.dp)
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
