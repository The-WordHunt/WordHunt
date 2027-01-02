package com.example.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.local.SavedLevelSummary
import com.example.data.remote.firebase.MultiplayerConstants
import com.example.data.remote.firebase.MultiplayerPackCatalog
import com.example.domain.engine.VsAssistType
import com.example.ui.components.AdIssueDialog
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.ClayDialogPill
import com.example.ui.screens.BatchLevelsScreen
import com.example.ui.screens.CreateMultiplayerRoomScreen
import com.example.ui.screens.DeleteAccountCurtainData
import com.example.ui.screens.DeleteAccountFarewellCurtainContent
import com.example.ui.screens.DeleteAccountScreen
import com.example.ui.screens.GameScreen
import com.example.ui.screens.GlobalMultiplayerInviteOverlay
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MultiplayerLobbyScreen
import com.example.ui.screens.MultiplayerResultScreen
import com.example.ui.screens.PasteTextScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ShopScreen
import com.example.ui.screens.TopicsScreen
import com.example.ui.screens.UsernameSetupScreen
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueLip
import com.example.ui.theme.ClayBlueTop
import com.example.ui.theme.ClayInk
import com.example.ui.theme.ClayMutedInk
import com.example.ui.theme.ClayRed
import com.example.ui.theme.ClayRedContainer
import com.example.ui.theme.ClayWhite
import com.example.ui.theme.ClayWhiteLip
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.OnClayRedContainer

const val ROUTE_HOME = "home"
const val ROUTE_GAME = "game"
const val ROUTE_PASTE = "paste"
const val ROUTE_TOPICS = "topics"
const val ROUTE_SHOP = "shop"
const val ROUTE_SETTINGS = "settings"
const val ROUTE_DELETE_ACCOUNT = "delete_account"
const val ROUTE_PROFILE = "profile"
const val ROUTE_USERNAME_SETUP = "username_setup"
const val ROUTE_BATCH_LEVELS = "batch_levels"
const val ROUTE_MP_CREATE = "mp_create/{mode}"
const val ROUTE_MP_LOBBY = "mp_lobby"
const val ROUTE_MP_RESULT = "mp_result"

private fun routeMpCreate(mode: String): String = "mp_create/$mode"

private data class OfflineGateDialogState(
    val featureLabel: String
)

@Composable
fun LexiHuntApp(
    viewModel: LexiHuntViewModel = viewModel()
) {
    val navController = rememberNavController()
    val preferences by viewModel.readingPreferences.collectAsStateWithLifecycle()
    val mpNavigationEvent by viewModel.mpNavigationEvent.collectAsStateWithLifecycle()
    val authUser by viewModel.authUser.collectAsStateWithLifecycle()
    val cloudSyncState by viewModel.cloudSyncState.collectAsStateWithLifecycle()
    val isDeletingAccount by viewModel.isDeletingAccount.collectAsStateWithLifecycle()
    val adIssueDialog by viewModel.adIssueDialog.collectAsStateWithLifecycle()
    val rewardedAdState by viewModel.rewardedAdState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var offlineGateState by remember { mutableStateOf<OfflineGateDialogState?>(null) }
    var pendingResumeLevel by remember { mutableStateOf<SavedLevelSummary?>(null) }
    var isSwitchingSetupAccount by remember { mutableStateOf(false) }
    val mpPendingInvites by viewModel.mpPendingInvites.collectAsStateWithLifecycle()
    val mpActiveRoom by viewModel.mpActiveRoom.collectAsStateWithLifecycle()
    val mpIsBusy by viewModel.mpIsBusy.collectAsStateWithLifecycle()
    var dismissedInviteIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var deleteCurtainData by remember { mutableStateOf<DeleteAccountCurtainData?>(null) }
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentBackStackEntry?.destination?.route

    LaunchedEffect(cloudSyncState, currentRoute, isDeletingAccount, isSwitchingSetupAccount) {
        if (isDeletingAccount) return@LaunchedEffect
        when (cloudSyncState) {
            is CloudSyncUiState.NeedsUsernameSetup -> {
                isSwitchingSetupAccount = false
                if (currentRoute != ROUTE_USERNAME_SETUP) {
                    navController.safeNavigateSingleTop(ROUTE_USERNAME_SETUP)
                }
            }
            is CloudSyncUiState.Synced,
            is CloudSyncUiState.Conflict -> {
                isSwitchingSetupAccount = false
                if (currentRoute == ROUTE_USERNAME_SETUP) {
                    navController.popBackStack(ROUTE_USERNAME_SETUP, inclusive = true)
                }
            }
            CloudSyncUiState.SignedOut -> {
                if (currentRoute == ROUTE_USERNAME_SETUP && !isSwitchingSetupAccount) {
                    navController.popBackStack(ROUTE_USERNAME_SETUP, inclusive = true)
                }
            }
            is CloudSyncUiState.Error -> {
                isSwitchingSetupAccount = false
                if (currentRoute == ROUTE_USERNAME_SETUP) {
                    navController.popBackStack(ROUTE_USERNAME_SETUP, inclusive = true)
                }
            }
            is CloudSyncUiState.Syncing -> Unit
        }
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onAppForegrounded()
                Lifecycle.Event.ON_STOP -> viewModel.flushPendingCloudSync()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(mpNavigationEvent) {
        val target = mpNavigationEvent ?: return@LaunchedEffect
        viewModel.consumeMpNavigationEvent()
        when (target) {
            ROUTE_MP_LOBBY -> navController.navigate(ROUTE_MP_LOBBY) {
                popUpTo(ROUTE_HOME)
                launchSingleTop = true
            }
            ROUTE_GAME -> navController.navigate(ROUTE_GAME) {
                popUpTo(ROUTE_HOME)
                launchSingleTop = true
            }
            ROUTE_MP_RESULT -> navController.navigate(ROUTE_MP_RESULT) {
                popUpTo(ROUTE_HOME)
                launchSingleTop = true
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    NavHost(
        navController = navController,
        startDestination = ROUTE_HOME,
        enterTransition = { fadeIn(animationSpec = tween(durationMillis = 200)) },
        exitTransition = { fadeOut(animationSpec = tween(durationMillis = 180)) },
        popEnterTransition = { fadeIn(animationSpec = tween(durationMillis = 200)) },
        popExitTransition = { fadeOut(animationSpec = tween(durationMillis = 180)) }
    ) {
        composable(ROUTE_HOME) { homeEntry ->
            val loadingState by viewModel.loadingState.collectAsStateWithLifecycle()
            val savedHuntSummaries by viewModel.savedHuntSummaries.collectAsStateWithLifecycle()
            val friendSearchResults by viewModel.friendSearchResults.collectAsStateWithLifecycle()
            val isSearchingFriends by viewModel.isSearchingFriends.collectAsStateWithLifecycle()
            val friendSearchError by viewModel.friendSearchError.collectAsStateWithLifecycle()
            val mpPendingInvites by viewModel.mpPendingInvites.collectAsStateWithLifecycle()
            val mpRoomConfig by viewModel.mpRoomConfig.collectAsStateWithLifecycle()
            val mpErrorMessage by viewModel.mpErrorMessage.collectAsStateWithLifecycle()
            val mpIsBusy by viewModel.mpIsBusy.collectAsStateWithLifecycle()
            val globalLeaderboardState by viewModel.globalLeaderboardState.collectAsStateWithLifecycle()
            val globalChallengeMessage by viewModel.globalChallengeMessage.collectAsStateWithLifecycle()
            val globalAttemptAccess = remember(preferences.globalChallengeDate, preferences.globalChallengeAttempts, preferences.globalChallengeCompleted) {
                viewModel.globalAttemptAccess(preferences)
            }
            val rankBadgeInfo = remember(preferences.campaignLevelStars, preferences.wins, preferences.onlinePoints, preferences.dailyStreak) {
                viewModel.currentRankBadge(preferences)
            }
            HomeScreen(
                curatedPassages = viewModel.curatedPassages,
                preferences = preferences,
                loadingState = loadingState,
                todayDateKey = viewModel.todayDateKey(),
                onPlayHuntMode = { theme ->
                    viewModel.playHuntMode(theme) {
                        navController.safeNavigateSingleTop(ROUTE_GAME)
                    }
                },
                onOpenTopics = {
                    navController.safeNavigate(ROUTE_TOPICS, homeEntry)
                },
                onPlayCampaignLevel = { level ->
                    viewModel.openCampaignLevel(
                        level = level,
                        onHasSavedProgress = { summary ->
                            pendingResumeLevel = summary
                        },
                        onReady = {
                            navController.safeNavigateSingleTop(ROUTE_GAME)
                        }
                    )
                },
                onOpenBatchLevels = { batchNumber ->
                    navController.safeNavigate("$ROUTE_BATCH_LEVELS/$batchNumber", homeEntry)
                },
                onPlayDailyChallenge = { confirmDiamondSpend ->
                    viewModel.playDailyChallenge(confirmDiamondSpend = confirmDiamondSpend) {
                        navController.safeNavigateSingleTop(ROUTE_GAME)
                    }
                },
                onPlaySpecificPassage = { doc ->
                    viewModel.playSpecificPassage(doc) {
                        navController.safeNavigateSingleTop(ROUTE_GAME)
                    }
                },
                onStartInlineCustomText = { title, rawBody, onError ->
                    viewModel.startCustomTextPassage(
                        title = title,
                        rawText = rawBody,
                        onReady = {
                            navController.safeNavigateSingleTop(ROUTE_GAME)
                        },
                        onError = onError
                    )
                },
                onOpenPasteText = {
                    navController.safeNavigate(ROUTE_PASTE, homeEntry)
                },
                onOpenShop = {
                    navController.safeNavigate(ROUTE_SHOP, homeEntry)
                },
                onOpenSettings = {
                    navController.safeNavigate(ROUTE_SETTINGS, homeEntry)
                },
                onOpenProfile = {
                    navController.safeNavigate(ROUTE_PROFILE, homeEntry)
                },
                onUpdateCustomLevel = viewModel::setCustomLevel,
                onUpdateHuntMood = viewModel::setHuntMood,
                savedHuntSummaries = savedHuntSummaries,
                onResumeSavedHunt = { savedId ->
                    viewModel.resumeSavedHunt(savedId) {
                        navController.safeNavigateSingleTop(ROUTE_GAME)
                    }
                },
                onDeleteSavedHunt = viewModel::deleteSavedHunt,
                authUser = authUser,
                cloudSyncState = cloudSyncState,
                friendSearchResults = friendSearchResults,
                isSearchingFriends = isSearchingFriends,
                friendSearchError = friendSearchError,
                onSignInGoogle = { viewModel.signInWithGoogle(context) },
                onSignOutGoogle = { viewModel.signOutGoogle(context) },
                onSyncCloudNow = { viewModel.syncCloudNow(force = true) },
                onResolveCloudConflict = viewModel::resolveCloudConflict,
                onClaimUsername = viewModel::claimUsername,
                onSearchFriends = viewModel::searchFriendsByUsername,
                onClearFriendSearch = viewModel::clearFriendSearch,
                mpPendingInvites = mpPendingInvites,
                mpErrorMessage = mpErrorMessage,
                mpIsBusy = mpIsBusy,
                onCreate1v1Duel = {
                    viewModel.clearMpError()
                    navController.safeNavigate(routeMpCreate(MultiplayerConstants.MODE_PVP_1V1), homeEntry)
                },
                onCreate2v2TvT = {
                    viewModel.clearMpError()
                    navController.safeNavigate(routeMpCreate(MultiplayerConstants.MODE_TVT_2V2), homeEntry)
                },
                onInviteFriendToDuel = { friend -> viewModel.send1v1Invite(friend) },
                onAcceptInvite = viewModel::accept1v1Invite,
                onDeclineInvite = viewModel::decline1v1Invite,
                onJoinRoomByCode = viewModel::joinDuelRoomByCode,
                onClearMpError = viewModel::clearMpError,
                mpRoomConfig = mpRoomConfig,
                onUpdateMpRoomConfig = viewModel::updateMpRoomConfig,
                onUpdateOnlineProfile = viewModel::updateOnlineProfile,
                globalAttemptAccess = globalAttemptAccess,
                globalChallengeMessage = globalChallengeMessage,
                onClearGlobalMessage = viewModel::clearGlobalChallengeMessage,
                rankBadgeInfo = rankBadgeInfo,
                globalLeaderboardState = globalLeaderboardState,
                onRefreshGlobalLeaderboard = { force, limit ->
                    viewModel.refreshGlobalLeaderboard(force = force, requestedLimit = limit)
                },
                onCancelLoading = viewModel::cancelPendingLoad
            )
        }

        composable(ROUTE_TOPICS) { topicsEntry ->
            val loadingState by viewModel.loadingState.collectAsStateWithLifecycle()
            TopicsScreen(
                customLevel = preferences.customLevel,
                loadingState = loadingState,
                onBack = { navController.safePopBack(topicsEntry) },
                onSelectTopic = { topic ->
                    viewModel.playHuntTopic(
                        topic = topic,
                        onOfflineUnavailable = { offlineGateState = OfflineGateDialogState(it) }
                    ) {
                        navController.safeNavigateSingleTop(ROUTE_GAME)
                    }
                },
                onCancelLoading = viewModel::cancelPendingLoad
            )
        }

        composable(ROUTE_GAME) { gameEntry ->
            val gameState by viewModel.gameState.collectAsStateWithLifecycle()
            val loadingState by viewModel.loadingState.collectAsStateWithLifecycle()
            val wordMeaningState by viewModel.wordMeaningState.collectAsStateWithLifecycle()
            val mpLiveHud by viewModel.mpLiveHud.collectAsStateWithLifecycle()
            GameScreen(
                gameState = gameState,
                elapsedSecondsFlow = viewModel.elapsedSeconds,
                loadingState = loadingState,
                preferences = preferences,
                wordMeaningState = wordMeaningState,
                onBack = {
                    viewModel.saveActiveUnfinishedLevelIfNeeded()
                    navController.safePopToHome(gameEntry)
                },
                onSaveAndExitHunt = {
                    viewModel.saveActiveHuntAndExit {
                        navController.safePopToHome()
                    }
                },
                onDiscardAndExitHunt = {
                    viewModel.discardActiveHuntAndExit {
                        navController.safePopToHome()
                    }
                },
                onSaveAndExitLevels = {
                    viewModel.saveActiveLevelAndExit {
                        navController.safePopToHome()
                    }
                },
                onDiscardAndExitLevels = {
                    viewModel.discardActiveLevelAndExit {
                        navController.safePopToHome()
                    }
                },
                onSaveProgress = viewModel::saveActiveUnfinishedLevelIfNeeded,
                onWordTapped = viewModel::onWordTapped,
                onWordLongPressed = viewModel::onWordLongPressed,
                onDismissWordMeaning = viewModel::dismissWordMeaning,
                onUseHint = { onResult -> viewModel.onUseHint(onResult) },
                onWatchAdForHint = { onResult ->
                    viewModel.onWatchAdForHint(context.findActivity(), onResult)
                },
                onUseClueHelper = { onResult -> viewModel.onUseClueHelper(onResult) },
                onUseClueHelperForTarget = { targetId, onResult ->
                    viewModel.onUseClueHelperForTarget(targetId, onResult)
                },
                onWatchAdForClueHelper = { targetId, onResult ->
                    viewModel.onWatchAdForClueHelper(context.findActivity(), targetId, onResult)
                },
                onExactReveal = { onResult -> viewModel.onExactReveal(onResult) },
                onWatchAdForExactReveal = { onResult ->
                    viewModel.onWatchAdForExactReveal(context.findActivity(), onResult)
                },
                onNextPassage = viewModel::loadNextPassage,
                onReplayPassage = viewModel::replayCurrentPassage,
                onDismissBanner = viewModel::dismissBanner,
                onUpdateFontSize = viewModel::setFontSize,
                onCancelLoading = viewModel::cancelPendingLoad,
                multiplayerHud = mpLiveHud,
                vsHintQuote = remember(mpLiveHud?.roomId, mpLiveHud?.currentRoundIndex, gameState.hintsUsed, gameState.freeHintsUsed) {
                    viewModel.mpQuoteNextAssist(VsAssistType.HINT)
                },
                vsClueQuote = remember(mpLiveHud?.roomId, mpLiveHud?.currentRoundIndex, gameState.clueHelperCount, gameState.freeClueHelpersUsed) {
                    viewModel.mpQuoteNextAssist(VsAssistType.CLUE_HELPER)
                },
                onForfeitMultiplayer = viewModel::forfeitActiveMultiplayerMatch
            )
        }

        composable(
            route = ROUTE_MP_CREATE,
            arguments = listOf(navArgument("mode") { type = NavType.StringType })
        ) { createEntry ->
            val modeArg = createEntry.arguments?.getString("mode")
                ?.takeIf { it == MultiplayerConstants.MODE_TVT_2V2 }
                ?: MultiplayerConstants.MODE_PVP_1V1
            val mpRoomConfig by viewModel.mpRoomConfig.collectAsStateWithLifecycle()
            val mpErrorMessage by viewModel.mpErrorMessage.collectAsStateWithLifecycle()
            val mpCreateBusy by viewModel.mpIsBusy.collectAsStateWithLifecycle()
            CreateMultiplayerRoomScreen(
                mode = modeArg,
                initialConfig = mpRoomConfig,
                isBusy = mpCreateBusy,
                errorMessage = mpErrorMessage,
                onClearError = viewModel::clearMpError,
                onCreateRoom = { words, clues, types, topicId ->
                    viewModel.updateMpRoomConfig { prev ->
                        prev.copy(
                            mode = modeArg,
                            wordCount = words,
                            clueCount = clues,
                            clueTypes = types,
                            topicId = topicId,
                            selectedPack = MultiplayerPackCatalog.options
                                .firstOrNull { p -> p.packId == topicId }
                                ?: prev.selectedPack,
                            displayMode = types.singleOrNull() ?: "MIXED"
                        )
                    }
                    if (modeArg == MultiplayerConstants.MODE_TVT_2V2) {
                        viewModel.create2v2TvTRoom(0)
                    } else {
                        viewModel.create1v1DuelRoom()
                    }
                },
                onBack = { navController.safePopBack(createEntry) }
            )
        }

        composable(ROUTE_MP_LOBBY) {
            val authUser by viewModel.authUser.collectAsStateWithLifecycle()
            val mpActiveRoom by viewModel.mpActiveRoom.collectAsStateWithLifecycle()
            val mpActiveRoomPlayers by viewModel.mpActiveRoomPlayers.collectAsStateWithLifecycle()
            val mpRoomConfig by viewModel.mpRoomConfig.collectAsStateWithLifecycle()
            val mpLoadingMessage by viewModel.mpLoadingMessage.collectAsStateWithLifecycle()
            val mpErrorMessage by viewModel.mpErrorMessage.collectAsStateWithLifecycle()
            val mpInviteFeedback by viewModel.mpInviteFeedback.collectAsStateWithLifecycle()
            val mpCountdownSeconds by viewModel.mpCountdownSeconds.collectAsStateWithLifecycle()
            val mpIsBusy by viewModel.mpIsBusy.collectAsStateWithLifecycle()
            val friendSearchResults by viewModel.friendSearchResults.collectAsStateWithLifecycle()
            val isSearchingFriends by viewModel.isSearchingFriends.collectAsStateWithLifecycle()
            MultiplayerLobbyScreen(
                room = mpActiveRoom,
                players = mpActiveRoomPlayers,
                myUid = authUser?.uid.orEmpty(),
                config = mpRoomConfig,
                loadingMessage = mpLoadingMessage,
                errorMessage = mpErrorMessage,
                inviteFeedback = mpInviteFeedback,
                countdownSeconds = mpCountdownSeconds,
                isBusy = mpIsBusy,
                friendSearchResults = friendSearchResults,
                isSearchingFriends = isSearchingFriends,
                onSearchFriends = viewModel::searchFriendsByUsername,
                onClearFriendSearch = viewModel::clearFriendSearch,
                onInviteFriend = viewModel::send1v1Invite,
                onInviteFriendToSlot = { friend, slot -> viewModel.sendMpInvite(friend, slot) },
                onSwapTeam = viewModel::swapMpPlayerTeam,
                userCoins = preferences.coins,
                onUpdateConfig = viewModel::updateMpRoomConfig,
                onHostStartDuel = viewModel::hostStartLoadingMpPassage,
                onGuestRetryLoad = viewModel::retryGuestMpPassageLoad,
                onClearError = viewModel::clearMpError,
                onLeaveLobby = {
                    viewModel.leaveOrCancelMpRoom()
                    navController.safePopToHome()
                }
            )
        }

        composable(ROUTE_MP_RESULT) {
            val mpResultSummary by viewModel.mpResultSummary.collectAsStateWithLifecycle()
            MultiplayerResultScreen(
                summary = mpResultSummary,
                onRematch = { viewModel.requestMpRematch() },
                onBackToOnline = {
                    viewModel.exitMpResults()
                    navController.safePopToHome()
                }
            )
        }

        composable(ROUTE_PASTE) { pasteEntry ->
            PasteTextScreen(
                customLevel = preferences.customLevel,
                onBack = { navController.safePopBack(pasteEntry) },
                onStartCustomPuzzle = { title, body, onError ->
                    viewModel.startCustomTextPassage(
                        title = title,
                        rawText = body,
                        onReady = {
                            navController.safeNavigateSingleTop(ROUTE_GAME) {
                                popUpTo(ROUTE_HOME)
                            }
                        },
                        onError = onError
                    )
                }
            )
        }

        composable(ROUTE_SHOP) { shopEntry ->
            val shopFeedbackMessage by viewModel.shopFeedbackMessage.collectAsStateWithLifecycle()
            ShopScreen(
                preferences = preferences,
                feedbackMessage = shopFeedbackMessage,
                onBack = {
                    viewModel.clearShopFeedback()
                    navController.safePopBack(shopEntry)
                },
                onClaimMonthlyDay = { onClaimed ->
                    viewModel.claimMonthlyCalendarDay(onClaimed = onClaimed)
                },
                onMissedDayAdRecovery = { day ->
                    viewModel.onMissedDayAdRecovery(day = day, activity = context.findActivity())
                },
                onUnlockNextBatch = viewModel::purchaseEarlyBatchUnlock,
                onPurchaseDiamondBundle = { bundle, onPurchased ->
                    viewModel.purchaseDiamondBundle(bundle = bundle, onPurchased = onPurchased)
                },
                onDismissFeedback = viewModel::clearShopFeedback
            )
        }

        composable(
            route = "$ROUTE_BATCH_LEVELS/{batchNumber}",
            arguments = listOf(navArgument("batchNumber") { type = NavType.IntType }),
            enterTransition = {
                slideIntoContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Left,
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                ) + fadeIn(animationSpec = tween(durationMillis = 220))
            },
            exitTransition = {
                slideOutOfContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Left,
                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
                ) + fadeOut(animationSpec = tween(durationMillis = 180))
            },
            popEnterTransition = {
                slideIntoContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Right,
                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
                ) + fadeIn(animationSpec = tween(durationMillis = 200))
            },
            popExitTransition = {
                slideOutOfContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Right,
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                ) + fadeOut(animationSpec = tween(durationMillis = 200))
            }
        ) { backStackEntry ->
            val batchNum = backStackEntry.arguments?.getInt("batchNumber") ?: 1
            BatchLevelsScreen(
                batchNumber = batchNum,
                preferences = preferences,
                onPlayLevel = { level ->
                    viewModel.openCampaignLevel(
                        level = level,
                        onHasSavedProgress = { summary ->
                            pendingResumeLevel = summary
                        },
                        onReady = {
                            navController.safeNavigateSingleTop(ROUTE_GAME)
                        }
                    )
                },
                onBack = { navController.safePopBack(backStackEntry) }
            )
        }

        composable(ROUTE_SETTINGS) { settingsEntry ->
            val offlineDictStatus by viewModel.offlineDictStatus.collectAsStateWithLifecycle()
            val cdnRefreshState by viewModel.cdnRefreshState.collectAsStateWithLifecycle()
            val authUser by viewModel.authUser.collectAsStateWithLifecycle()
            val isDeletingAccount by viewModel.isDeletingAccount.collectAsStateWithLifecycle()
            LaunchedEffect(Unit) {
                viewModel.refreshOfflineDictStatus(allowManifestRefresh = true)
                viewModel.refreshCachedCdnVersion()
            }
            SettingsScreen(
                isDarkTheme = preferences.darkThemeEnabled,
                activeReadingTheme = preferences.activeReadingTheme,
                activeReadingFont = preferences.activeReadingFont,
                highlighterPreferences = preferences.highlighterPreferences,
                offlineDictStatus = offlineDictStatus,
                onDownloadOfflineDict = viewModel::startOfflineDictionaryDownload,
                onStopOfflineDict = viewModel::stopOfflineDictionaryDownload,
                onCancelOfflineDict = viewModel::cancelOfflineDictionaryDownload,
                cdnRefreshState = cdnRefreshState,
                onRefreshCdnData = viewModel::refreshCdnDataFromSettings,
                onToggleDarkTheme = viewModel::setDarkThemeEnabled,
                onSelectReadingTheme = viewModel::selectReadingTheme,
                onSelectReadingFont = viewModel::selectReadingFont,
                onUpdateHighlighterPreferences = viewModel::setHighlighterPreferences,
                rewardedAdState = rewardedAdState,
                onWatchTestAd = { onFeedback ->
                    viewModel.onWatchTestAdFromSettings(context.findActivity(), onFeedback)
                },
                onReloadTestAd = {
                    viewModel.preloadRewardedAd(force = true)
                },
                signedInEmail = authUser?.email?.ifBlank { authUser?.displayName.orEmpty() },
                onOpenDeleteAccount = {
                    navController.safeNavigate(ROUTE_DELETE_ACCOUNT, settingsEntry)
                },
                onBack = {
                    navController.safePopBack(settingsEntry)
                }
            )
        }

        composable(ROUTE_DELETE_ACCOUNT) { deleteEntry ->
            val authUserLocal by viewModel.authUser.collectAsStateWithLifecycle()
            val isDeletingAccount by viewModel.isDeletingAccount.collectAsStateWithLifecycle()
            val activeUsername = when (val cs = cloudSyncState) {
                is CloudSyncUiState.Synced -> cs.username
                is CloudSyncUiState.Syncing -> cs.username
                is CloudSyncUiState.Error -> cs.username
                else -> ""
            }
            val rankBadgeInfo = remember(preferences.campaignLevelStars, preferences.wins, preferences.onlinePoints, preferences.dailyStreak) {
                viewModel.currentRankBadge(preferences)
            }
            DeleteAccountScreen(
                signedInEmail = authUserLocal?.email.orEmpty(),
                username = activeUsername,
                displayName = preferences.displayName.ifBlank { authUserLocal?.displayName.orEmpty() },
                avatarId = preferences.avatarId,
                rankTier = rankBadgeInfo?.tierName ?: preferences.rankTier,
                coins = preferences.coins,
                diamonds = preferences.diamonds,
                clearedLevelsCount = preferences.completedCampaignLevels.size,
                dailyStreak = preferences.dailyStreak,
                totalSolved = preferences.totalSolved,
                isDeletingAccount = isDeletingAccount,
                needsRecentLogin = viewModel.needsRecentLoginForAccountDelete(),
                onDeleteCloudAccount = { onResult ->
                    viewModel.deleteAccountAndCloudData(context, onResult)
                },
                onStartCurtainExit = { curtainData ->
                    deleteCurtainData = curtainData
                    navController.navigate(ROUTE_PROFILE) {
                        popUpTo(ROUTE_HOME) { inclusive = false }
                        launchSingleTop = true
                    }
                },
                onBack = {
                    navController.safePopBack(deleteEntry)
                }
            )
        }

        composable(ROUTE_PROFILE) { profileEntry ->
            val rankBadgeInfo = remember(preferences.campaignLevelStars, preferences.wins, preferences.onlinePoints, preferences.dailyStreak) {
                viewModel.currentRankBadge(preferences)
            }
            ProfileScreen(
                coins = preferences.coins,
                diamonds = preferences.diamonds,
                totalSolved = preferences.totalSolved,
                clearedLevelsCount = preferences.completedCampaignLevels.size,
                dailyStreak = preferences.dailyStreak,
                authUser = authUser,
                displayName = preferences.displayName,
                avatarId = preferences.avatarId,
                rankTier = preferences.rankTier,
                rankBadgeInfo = rankBadgeInfo,
                onlineWins = preferences.wins,
                onlineLosses = preferences.losses,
                onlineDraws = preferences.draws,
                cloudSyncState = cloudSyncState,
                onSignInClick = { viewModel.signInWithGoogle(context) },
                onSignOutClick = { viewModel.signOutGoogle(context) },
                onSyncNowClick = { viewModel.syncCloudNow(force = true) },
                onResolveConflict = viewModel::resolveCloudConflict,
                onClaimUsername = viewModel::claimUsername,
                onUpdateOnlineProfile = viewModel::updateOnlineProfile,
                onBack = { navController.safePopBack(profileEntry) }
            )
        }

        composable(ROUTE_USERNAME_SETUP) { setupEntry ->
            val pending = cloudSyncState as? CloudSyncUiState.NeedsUsernameSetup
            UsernameSetupScreen(
                selectedEmail = pending?.email.orEmpty().ifBlank { authUser?.email.orEmpty() },
                selectedDisplayName = pending?.displayName.orEmpty().ifBlank { authUser?.displayName.orEmpty() },
                isSwitchingAccount = isSwitchingSetupAccount,
                onConfirmUsername = viewModel::claimUsername,
                onChangeAccount = {
                    isSwitchingSetupAccount = true
                    viewModel.abandonPendingUsernameSetup(
                        context = context,
                        reopenPicker = true,
                        onPickerComplete = { success ->
                            if (!success) {
                                isSwitchingSetupAccount = false
                                navController.safePopBack(setupEntry)
                            }
                        }
                    )
                },
                onBack = {
                    isSwitchingSetupAccount = false
                    viewModel.abandonPendingUsernameSetup(
                        context = context,
                        reopenPicker = false,
                        onComplete = {
                            navController.safePopBack(setupEntry)
                        }
                    )
                }
            )
        }
    }

    val activeGlobalInvite = remember(mpPendingInvites, dismissedInviteIds, authUser, mpActiveRoom, currentRoute) {
        if (
            authUser == null ||
            mpActiveRoom != null ||
            currentRoute == ROUTE_USERNAME_SETUP ||
            currentRoute == ROUTE_DELETE_ACCOUNT
        ) {
            null
        } else {
            val nowMs = System.currentTimeMillis()
            mpPendingInvites.firstOrNull { invite ->
                invite.inviteId !in dismissedInviteIds &&
                    invite.status == "PENDING" &&
                    invite.expiresAtMs > nowMs
            }
        }
    }
    if (activeGlobalInvite != null) {
        GlobalMultiplayerInviteOverlay(
            invite = activeGlobalInvite,
            isInGame = currentRoute == ROUTE_GAME,
            isBusy = mpIsBusy,
            onAccept = { invite ->
                dismissedInviteIds = dismissedInviteIds + invite.inviteId
                viewModel.accept1v1Invite(invite)
            },
            onDecline = { inviteId ->
                dismissedInviteIds = dismissedInviteIds + inviteId
                viewModel.decline1v1Invite(inviteId)
            },
            onDismissTemporarily = { inviteId ->
                dismissedInviteIds = dismissedInviteIds + inviteId
            }
        )
    }

    deleteCurtainData?.let { curtain ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(50f)
        ) {
            val density = LocalDensity.current
            val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
            val offsetY = remember(curtain) { Animatable(0f) }

            LaunchedEffect(curtain, heightPx) {
                // Allow ProfileScreen underneath a couple frames to render before lifting the curtain.
                delay(90L)
                offsetY.animateTo(
                    targetValue = -heightPx,
                    animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
                )
                deleteCurtainData = null
            }

            DeleteAccountFarewellCurtainContent(
                title = curtain.farewellTitle,
                body = curtain.farewellBody,
                showProgress = false,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationY = offsetY.value }
                    .testTag("delete_account_exit_curtain")
            )
        }
    }
    }

    offlineGateState?.let { gateState ->
        AlertDialog(
            onDismissRequest = { offlineGateState = null },
            containerColor = ClayWhite,
            title = {
                Text(
                    text = "Internet Required",
                    style = MaterialTheme.typography.titleLarge,
                    color = ClayInk
                )
            },
            text = {
                Text(
                    text = "${gateState.featureLabel} isn't cached on this device yet. Connect to the internet once to download it — after that it will also play offline.\n\nAlready-cached Topics, Real Words, Pseudo, Gibberish, Paste Your Own Text, and Levels remain playable offline.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ClayMutedInk
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { offlineGateState = null },
                    modifier = Modifier.testTag("offline_online_mode_ok_button")
                ) {
                    Text(
                        text = "OK",
                        style = MaterialTheme.typography.labelLarge,
                        color = ClayBlue
                    )
                }
            },
            modifier = Modifier.testTag("offline_online_mode_dialog")
        )
    }

    pendingResumeLevel?.let { summary ->
        val mins = summary.elapsedSeconds / 60
        val secs = summary.elapsedSeconds % 60
        val formattedTime = String.format(java.util.Locale.US, "%d:%02d", mins, secs)
        Dialog(
            onDismissRequest = { pendingResumeLevel = null }
        ) {
            ClayCard(
                topColor = ClayWhite,
                bottomColor = ClayWhite,
                lipColor = ClayWhiteLip,
                cornerRadius = 26.dp,
                lipHeight = 5.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("resume_or_restart_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Unfinished Level ${summary.levelNumber}",
                        style = MaterialTheme.typography.titleLarge,
                        color = ClayInk
                    )
                    Text(
                        text = "Found ${summary.foundCount}/${summary.totalCount} words · $formattedTime elapsed · ${summary.hintsUsed} hints.\n\nRestarting gives new words and resets progress.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ClayMutedInk
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ClayDialogPill(
                            label = "Restart",
                            onClick = {
                                val level = summary.levelNumber
                                pendingResumeLevel = null
                                viewModel.restartCampaignLevel(level) {
                                    navController.safeNavigateSingleTop(ROUTE_GAME)
                                }
                            },
                            containerColor = ClayRedContainer,
                            contentColor = OnClayRedContainer,
                            borderColor = ClayRed.copy(alpha = 0.45f),
                            icon = Icons.Rounded.RestartAlt,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("resume_dialog_restart_button")
                        )
                        ClayButton(
                            onClick = {
                                val level = summary.levelNumber
                                pendingResumeLevel = null
                                viewModel.resumeCampaignLevel(level) {
                                    navController.safeNavigateSingleTop(ROUTE_GAME)
                                }
                            },
                            topColor = ClayBlueTop,
                            baseColor = ClayBlue,
                            lipColor = ClayBlueLip,
                            cornerRadius = 999.dp,
                            lipHeight = 4.dp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("resume_dialog_resume_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Resume",
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 15.sp,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    adIssueDialog?.let { issue ->
        AdIssueDialog(
            issue = issue,
            onRetry = viewModel::retryPendingAdAction,
            onDismiss = viewModel::dismissAdIssueDialog
        )
    }
}

private fun NavHostController.safeNavigate(
    route: String,
    sourceEntry: NavBackStackEntry,
    builder: NavOptionsBuilder.() -> Unit = {}
) {
    if (!sourceEntry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
    if (currentDestination?.route == route) return
    navigate(route) {
        launchSingleTop = true
        builder()
    }
}

private fun NavHostController.safeNavigateSingleTop(
    route: String,
    builder: NavOptionsBuilder.() -> Unit = {}
) {
    if (currentDestination?.route == route) return
    navigate(route) {
        launchSingleTop = true
        builder()
    }
}

private fun NavHostController.safePopBack(sourceEntry: NavBackStackEntry) {
    if (!sourceEntry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
    if (currentDestination?.route == ROUTE_HOME) return
    if (previousBackStackEntry == null) return
    popBackStack()
}

private fun NavHostController.safePopToHome(sourceEntry: NavBackStackEntry? = null) {
    if (sourceEntry != null && !sourceEntry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
    if (currentDestination?.route == ROUTE_HOME) return
    if (previousBackStackEntry == null) return
    popBackStack(ROUTE_HOME, inclusive = false)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
