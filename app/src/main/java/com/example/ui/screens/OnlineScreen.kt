package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.remote.firebase.AuthUser
import com.example.data.remote.firebase.GlobalLeaderboardEntry
import com.example.data.remote.firebase.MultiplayerConstants
import com.example.data.remote.firebase.MultiplayerInviteDoc
import com.example.data.remote.firebase.MultiplayerPackCatalog
import com.example.data.remote.firebase.MultiplayerRoomConfig
import com.example.data.remote.firebase.UsernameSearchResult
import com.example.data.remote.firebase.UsernameTakenException
import com.example.domain.engine.CloudSyncMerger
import com.example.domain.engine.GlobalAttemptAccess
import com.example.domain.engine.GlobalChallengeSpec
import com.example.domain.engine.RankBadgeInfo
import com.example.domain.model.AvatarCatalog
import com.example.domain.model.MultiplayerSpec
import com.example.ui.CloudSyncUiState
import com.example.ui.GlobalLeaderboardUiState
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.EditorialDoubleRule
import com.example.ui.components.SectionKicker
import com.example.ui.components.formatIntegerUs
import com.example.ui.components.verticalSpringBounce
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueContainer
import com.example.ui.theme.ClayBlueLip
import com.example.ui.theme.ClayBlueTop
import com.example.ui.theme.ClayBorder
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
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.OnClayBlueContainer
import com.example.ui.theme.OnClayGreenContainer
import com.example.ui.theme.OnClayRedContainer
import com.example.ui.theme.AvatarArtwork
import com.example.ui.theme.OnClayYellowContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun OnlineTabContent(
    coins: Int,
    diamonds: Int,
    totalSolved: Int,
    clearedLevelsCount: Int,
    dailySolvedDate: String,
    dailyStreak: Int,
    dailyBestAccuracyPct: Int,
    dailyBestSeconds: Int,
    todayDateKey: String = "",
    onPlayDaily: (confirmDiamondSpend: Boolean) -> Unit = {},
    authUser: AuthUser?,
    cloudSyncState: CloudSyncUiState,
    friendSearchResults: List<UsernameSearchResult>,
    isSearchingFriends: Boolean,
    friendSearchError: String?,
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onSyncNowClick: () -> Unit,
    onResolveConflict: (useCloud: Boolean) -> Unit,
    onClaimUsername: (rawUsername: String, onResult: (Result<String>) -> Unit) -> Unit,
    onSearchFriends: (String) -> Unit,
    onClearFriendSearch: () -> Unit,
    pendingInvites: List<MultiplayerInviteDoc> = emptyList(),
    mpErrorMessage: String? = null,
    mpIsBusy: Boolean = false,
    onCreate1v1Duel: () -> Unit = {},
    onCreate2v2TvT: (Int) -> Unit = {},
    onInviteFriendToDuel: (UsernameSearchResult) -> Unit = {},
    onAcceptInvite: (MultiplayerInviteDoc) -> Unit = {},
    onDeclineInvite: (String) -> Unit = {},
    onJoinRoomByCode: (String) -> Unit = {},
    onClearMpError: () -> Unit = {},
    displayName: String = "",
    avatarId: String = AvatarCatalog.DEFAULT_ID,
    rankTier: String = AvatarCatalog.DEFAULT_RANK_TIER,
    onlineWins: Int = 0,
    onlineLosses: Int = 0,
    onlineDraws: Int = 0,
    roomConfig: MultiplayerRoomConfig = MultiplayerRoomConfig(),
    onUpdateRoomConfig: ((MultiplayerRoomConfig) -> MultiplayerRoomConfig) -> Unit = {},
    onUpdateOnlineProfile: (displayName: String, avatarId: String) -> Unit = { _, _ -> },
    globalAttemptAccess: GlobalAttemptAccess = GlobalAttemptAccess(0, GlobalChallengeSpec.MAX_ATTEMPTS_PER_DAY, 1, 0, false, false),
    globalChallengeBestScore: Int = 0,
    globalChallengeMessage: String? = null,
    onClearGlobalMessage: () -> Unit = {},
    rankBadgeInfo: RankBadgeInfo? = null,
    globalLeaderboardState: GlobalLeaderboardUiState = GlobalLeaderboardUiState.Idle,
    onRefreshGlobalLeaderboard: (force: Boolean, limit: Int) -> Unit = { _, _ -> },
    onOpenProfile: () -> Unit = {}
) {
    val activeUsername = when (cloudSyncState) {
        is CloudSyncUiState.Synced -> cloudSyncState.username
        is CloudSyncUiState.Syncing -> if (cloudSyncState.isAccountVerified) cloudSyncState.username else ""
        is CloudSyncUiState.Error -> cloudSyncState.username
        else -> ""
    }.trim()

    val effectiveDisplayName = displayName.ifBlank {
        authUser?.displayName.orEmpty().ifBlank { "Reader" }
    }
    val effectiveAvatarId = AvatarCatalog.sanitizeId(avatarId)
    val effectiveRankTier = rankBadgeInfo?.tierName ?: AvatarCatalog.sanitizeRankTier(rankTier)
    val activeTopicTitle = MultiplayerPackCatalog.options
        .firstOrNull { it.packId == roomConfig.topicId }?.title ?: roomConfig.selectedPack.title

    val isSyncing = cloudSyncState is CloudSyncUiState.Syncing
    var showRetryConfirmDialog by remember { mutableStateOf(false) }

    var nowTickMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            val secs = GlobalChallengeSpec.secondsUntilNextLocalMidnight(nowTickMs)
            val waitMs = if (secs in 1L..60L) (secs + 1L) * 1_000L else 60_000L
            kotlinx.coroutines.delay(waitMs)
            nowTickMs = System.currentTimeMillis()
        }
    }

    val liveDateKey = remember(nowTickMs, todayDateKey) {
        GlobalChallengeSpec.localDateKey(nowTickMs).ifBlank { todayDateKey }
    }
    var isLeaderboardExpanded by remember { mutableStateOf(false) }

    val rolledOverToNewDay = todayDateKey.isNotBlank() && liveDateKey != todayDateKey

    val solvedToday = !rolledOverToNewDay && (
        globalAttemptAccess.isAlreadyCompleted ||
            (liveDateKey.isNotBlank() && dailySolvedDate == liveDateKey)
        )
    val isLocked = !rolledOverToNewDay && !solvedToday && globalAttemptAccess.isLockedOut

    if (showRetryConfirmDialog) {
        val retryCost = globalAttemptAccess.diamondCost
        val hasEnoughDiamonds = diamonds >= retryCost
        Dialog(onDismissRequest = { showRetryConfirmDialog = false }) {
            ClayCard(
                topColor = ClayWhite,
                bottomColor = ClayBlueContainer.copy(alpha = 0.45f),
                lipColor = ClayBlueLip.copy(alpha = 0.30f),
                cornerRadius = 26.dp,
                lipHeight = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp)
                    .testTag("global_retry_confirm_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Retry Daily Challenge?",
                        fontFamily = FredokaFontFamily,
                        fontSize = 20.sp,
                        lineHeight = 25.sp,
                        color = ClayInk,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RetryDiamondStatPill(
                            label = "COST",
                            amount = retryCost,
                            amountColor = ClayInk,
                            bgColor = ClayBlueContainer,
                            borderColor = ClayBlue.copy(alpha = 0.35f),
                            modifier = Modifier.weight(1f)
                        )
                        RetryDiamondStatPill(
                            label = "AVAILABLE",
                            amount = diamonds,
                            amountColor = if (hasEnoughDiamonds) ClayInk else ClayRed,
                            bgColor = if (hasEnoughDiamonds) ClaySoftTray else ClayRedContainer,
                            borderColor = if (hasEnoughDiamonds) ClayBorder else ClayRed.copy(alpha = 0.45f),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ClayButton(
                            onClick = { showRetryConfirmDialog = false },
                            topColor = ClayWhite,
                            baseColor = ClaySoftTray,
                            lipColor = ClayBorder,
                            contentColor = ClayInk,
                            cornerRadius = 18.dp,
                            lipHeight = 4.dp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("global_retry_cancel_button")
                        ) {
                            Text(
                                text = "Cancel",
                                fontFamily = FredokaFontFamily,
                                fontSize = 15.sp,
                                color = ClayInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        ClayButton(
                            onClick = {
                                showRetryConfirmDialog = false
                                onPlayDaily(true)
                            },
                            enabled = hasEnoughDiamonds,
                            topColor = ClayBlueTop,
                            baseColor = ClayBlue,
                            lipColor = ClayBlueLip,
                            contentColor = Color.White,
                            cornerRadius = 18.dp,
                            lipHeight = 4.dp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("global_retry_confirm_button")
                        ) {
                            Text(
                                text = "Spend",
                                fontFamily = FredokaFontFamily,
                                fontSize = 15.sp,
                                color = if (hasEnoughDiamonds) Color.White else ClayMutedInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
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
        // 1. Compact cloud-conflict shortcut & pending invites (Profile & Sign-In live in Profile icon page)
        if (authUser != null && cloudSyncState is CloudSyncUiState.Conflict) {
            item(key = "online_conflict_banner", contentType = "online_banner") {
                Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                    Surface(
                        onClick = onOpenProfile,
                        shape = RoundedCornerShape(16.dp),
                        color = ClayYellowContainer,
                        border = BorderStroke(1.dp, ClayYellow.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("online_conflict_shortcut_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = "Sync conflict",
                                tint = OnClayYellowContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Cloud sync needs your choice — tap to open Profile",
                                style = MaterialTheme.typography.bodySmall,
                                color = OnClayYellowContainer,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Invites are now delivered via root-level GlobalMultiplayerInviteOverlay.

        // 2. Clean Daily Challenge Card + Leaderboard
        item(key = "online_daily_edition", contentType = "online_daily_card") {
            val statusBadgeText = when {
                solvedToday -> "DONE"
                isLocked -> "LOCKED"
                globalAttemptAccess.diamondCost == 0 -> "FREE"
                else -> "RETRY"
            }
            val statusBadgeBg = when {
                solvedToday -> ClayGreenContainer
                isLocked -> ClayRedContainer
                globalAttemptAccess.diamondCost == 0 -> ClayYellowContainer
                else -> ClayBlueContainer
            }
            val statusBadgeInk = when {
                solvedToday -> OnClayGreenContainer
                isLocked -> OnClayRedContainer
                globalAttemptAccess.diamondCost == 0 -> OnClayYellowContainer
                else -> OnClayBlueContainer
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ClayCard(
                    topColor = ClayWhite,
                    bottomColor = ClayRedContainer.copy(alpha = 0.56f),
                    lipColor = ClayRedLip.copy(alpha = 0.35f),
                    cornerRadius = 24.dp,
                    lipHeight = 5.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("online_daily_edition_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = statusBadgeBg,
                            border = BorderStroke(1.dp, statusBadgeInk.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = statusBadgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = statusBadgeInk,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = when {
                                    solvedToday -> "Completed Today!"
                                    isLocked -> "Out of Attempts"
                                    else -> stringResource(id = R.string.daily_challenge_title)
                                },
                                fontFamily = FredokaFontFamily,
                                fontSize = 22.sp,
                                lineHeight = 27.sp,
                                color = ClayInk,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (solvedToday) {
                                Text(
                                    text = "Score $globalChallengeBestScore · ${dailyBestAccuracyPct}% · ${dailyBestSeconds}s",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ClayMutedInk,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        if (globalChallengeMessage != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ClayYellowContainer,
                                border = BorderStroke(1.dp, ClayYellow.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("global_challenge_message_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = globalChallengeMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = OnClayYellowContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = onClearGlobalMessage) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Dismiss message",
                                            tint = OnClayYellowContainer,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }

                        ClayButton(
                            onClick = {
                                if (globalAttemptAccess.diamondCost > 0) {
                                    showRetryConfirmDialog = true
                                } else {
                                    onPlayDaily(false)
                                }
                            },
                            enabled = !solvedToday && !isLocked,
                            topColor = when {
                                solvedToday -> ClayGreenTop
                                isLocked -> ClaySoftTray
                                globalAttemptAccess.diamondCost > 0 -> ClayBlueTop
                                else -> ClayRedTop
                            },
                            baseColor = when {
                                solvedToday -> ClayGreen
                                isLocked -> ClayBorder
                                globalAttemptAccess.diamondCost > 0 -> ClayBlue
                                else -> ClayRed
                            },
                            lipColor = when {
                                solvedToday -> ClayGreenLip
                                isLocked -> ClayBorder
                                globalAttemptAccess.diamondCost > 0 -> ClayBlueLip
                                else -> ClayRedLip
                            },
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
                                    tint = if (isLocked) ClayMutedInk else Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        solvedToday -> "Completed Today"
                                        isLocked -> "Locked until 00:00"
                                        else -> "Play"
                                    },
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 15.5.sp,
                                    letterSpacing = 0.2.sp,
                                    color = if (isLocked) ClayMutedInk else Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                GlobalLeaderboardCard(
                    isSignedIn = authUser != null,
                    currentUid = authUser?.uid,
                    utcDateKey = liveDateKey,
                    state = globalLeaderboardState,
                    isExpanded = isLeaderboardExpanded,
                    onToggleExpanded = {
                        val next = !isLeaderboardExpanded
                        isLeaderboardExpanded = next
                        if (next && authUser != null) {
                            onRefreshGlobalLeaderboard(false, GlobalChallengeSpec.LEADERBOARD_DEFAULT_LIMIT)
                        }
                    },
                    onRefresh = {
                        val activeLimit = when (val st = globalLeaderboardState) {
                            is GlobalLeaderboardUiState.Loaded -> st.loadedLimit
                            is GlobalLeaderboardUiState.Loading -> st.requestedLimit
                            else -> GlobalChallengeSpec.LEADERBOARD_DEFAULT_LIMIT
                        }
                        onRefreshGlobalLeaderboard(true, activeLimit)
                    },
                    onExpandToTop50 = {
                        onRefreshGlobalLeaderboard(false, GlobalChallengeSpec.LEADERBOARD_TOP_LIMIT)
                    },
                    onSignInClick = onOpenProfile
                )
            }
        }

        // 3. Divider + Live 1v1 Free Duel & Live 2v2 Coin-Stake TvT
        item(key = "online_modes_divider", contentType = "online_divider") {
            Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                EditorialDoubleRule(modifier = Modifier.padding(top = 4.dp))
            }
        }

        item(key = "online_multiplayer_kicker", contentType = "online_kicker") {
            Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                SectionKicker(
                    text = stringResource(id = R.string.online_multiplayer_kicker),
                    accentColor = ClayRed
                )
            }
        }

        if (mpErrorMessage != null) {
            item(key = "online_mp_error_banner", contentType = "online_banner") {
                Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ClayRedContainer,
                        border = BorderStroke(1.dp, ClayRed.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("online_mp_error_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = mpErrorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = OnClayRedContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onClearMpError) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss multiplayer error",
                                    tint = OnClayRedContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "online_pvp_duel_card", contentType = "online_mode_card") {
            Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                LivePvpDuelCard(
                    signedIn = authUser != null,
                    hasUsername = activeUsername.isNotBlank(),
                    isCheckingAccount = isSyncing && activeUsername.isBlank(),
                    isBusy = mpIsBusy,
                    errorMessage = null,
                    onCreateDuel = onCreate1v1Duel,
                    onClearError = onClearMpError
                )
            }
        }

        item(key = "online_tvt_card", contentType = "online_mode_card") {
            Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                LiveTvTCard(
                    signedIn = authUser != null,
                    hasUsername = activeUsername.isNotBlank(),
                    isCheckingAccount = isSyncing && activeUsername.isBlank(),
                    isBusy = mpIsBusy,
                    onCreateTvT = { onCreate2v2TvT(0) }
                )
            }
        }
    }
}

@Composable
private fun RetryDiamondStatPill(
    label: String,
    amount: Int,
    amountColor: Color,
    bgColor: Color,
    borderColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = ClayMutedInk,
                letterSpacing = 0.6.sp,
                maxLines = 1
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_clay_diamond),
                    contentDescription = "Diamonds",
                    modifier = Modifier.size(18.dp),
                    contentScale = ContentScale.Fit
                )
                Text(
                    text = formatIntegerUs(amount),
                    fontFamily = FredokaFontFamily,
                    fontSize = 18.sp,
                    color = amountColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
internal fun OnlineSignInCard(
    cloudSyncState: CloudSyncUiState,
    onSignInClick: () -> Unit
) {
    val isSigningIn = cloudSyncState is CloudSyncUiState.Syncing ||
        cloudSyncState is CloudSyncUiState.NeedsUsernameSetup
    val loadingLabel = when (cloudSyncState) {
        is CloudSyncUiState.Syncing -> cloudSyncState.message
        is CloudSyncUiState.NeedsUsernameSetup -> "Opening username setup..."
        else -> ""
    }
    val errorMsg = (cloudSyncState as? CloudSyncUiState.Error)?.message

    ClayCard(
        topColor = ClayWhite,
        bottomColor = ClayRedContainer.copy(alpha = 0.55f),
        lipColor = ClayRedLip.copy(alpha = 0.35f),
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
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(ClayRed)
                        .border(1.dp, ClayRedLip, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = "Online cloud and multiplayer icon",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    SectionKicker(
                        text = stringResource(id = R.string.online_sign_in_kicker),
                        accentColor = ClayRed
                    )
                    Text(
                        text = stringResource(id = R.string.online_sign_in_title),
                        fontFamily = FredokaFontFamily,
                        fontSize = 21.sp,
                        lineHeight = 26.sp,
                        color = ClayInk
                    )
                }
            }

            Text(
                text = stringResource(id = R.string.online_sign_in_desc),
                style = MaterialTheme.typography.bodySmall,
                lineHeight = 19.sp,
                color = ClayMutedInk
            )

            if (errorMsg != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ClayRedContainer,
                    border = BorderStroke(1.dp, ClayRed.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("online_auth_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudOff,
                            contentDescription = "Sign-in error",
                            tint = OnClayRedContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = errorMsg,
                            style = MaterialTheme.typography.bodySmall,
                            color = OnClayRedContainer
                        )
                    }
                }
            }

            ClayButton(
                onClick = onSignInClick,
                enabled = !isSigningIn,
                topColor = ClayBlueTop,
                baseColor = ClayBlue,
                lipColor = ClayBlueLip,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("online_google_sign_in_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (isSigningIn) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = loadingLabel,
                            fontFamily = FredokaFontFamily,
                            fontSize = 16.sp,
                            color = Color.White
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.CloudSync,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(id = R.string.online_google_sign_in),
                            fontFamily = FredokaFontFamily,
                            fontSize = 17.sp,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun OnlineOfflineNoteCard(
    clearedLevels: Int,
    totalSolved: Int,
    coins: Int,
    diamonds: Int
) {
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
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SectionKicker(text = "Saved On This Device", accentColor = ClayBlue)
            Text(
                text = "Levels and cached Hunts stay playable offline anytime. Sign in whenever you want to protect all your progress in the cloud.",
                style = MaterialTheme.typography.bodySmall,
                color = ClayMutedInk
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactInfoPill("Levels", "$clearedLevels", ClayGreenContainer, OnClayGreenContainer, Modifier.weight(1f))
                CompactInfoPill("Solved", "$totalSolved", ClayBlueContainer, OnClayBlueContainer, Modifier.weight(1f))
                CompactInfoPill("Coins", "$coins", ClayYellowContainer, OnClayYellowContainer, Modifier.weight(1f))
                CompactInfoPill("Gems", "$diamonds", ClayRedContainer, OnClayRedContainer, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CompactInfoPill(
    label: String,
    value: String,
    bgColor: Color,
    inkColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontFamily = FredokaFontFamily,
                fontSize = 15.sp,
                color = inkColor,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = inkColor.copy(alpha = 0.85f),
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun CloudConflictCard(
    conflict: CloudSyncUiState.Conflict,
    onUseCloud: () -> Unit,
    onKeepLocal: () -> Unit
) {
    ClayCard(
        topColor = ClayWhite,
        bottomColor = ClayYellowContainer.copy(alpha = 0.72f),
        lipColor = ClayYellowLip.copy(alpha = 0.55f),
        cornerRadius = 24.dp,
        lipHeight = 5.dp,
        modifier = Modifier.testTag("online_conflict_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = "Sync conflict",
                    tint = OnClayYellowContainer,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "Choose Balance to Keep",
                    fontFamily = FredokaFontFamily,
                    fontSize = 18.sp,
                    color = OnClayYellowContainer
                )
            }
            Text(
                text = conflict.summary.ifBlank {
                    "Both this device and your cloud account have offline balance changes. All cleared levels and stars are safely merged either way."
                },
                style = MaterialTheme.typography.bodySmall,
                color = ClayInk
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ClayButton(
                    onClick = onKeepLocal,
                    topColor = ClayGreenTop,
                    baseColor = ClayGreen,
                    lipColor = ClayGreenLip,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("online_conflict_keep_local")
                ) {
                    Text(
                        text = "This Device",
                        fontFamily = FredokaFontFamily,
                        fontSize = 14.5.sp,
                        color = Color.White,
                        maxLines = 1
                    )
                }
                ClayButton(
                    onClick = onUseCloud,
                    topColor = ClayBlueTop,
                    baseColor = ClayBlue,
                    lipColor = ClayBlueLip,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("online_conflict_use_cloud")
                ) {
                    Text(
                        text = "Use Cloud",
                        fontFamily = FredokaFontFamily,
                        fontSize = 14.5.sp,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun OnlineAvatarBadge(
    avatarId: String,
    contentDescription: String,
    size: Dp,
    modifier: Modifier = Modifier,
    ringColor: Color? = null
) {
    val option = AvatarCatalog.fromId(avatarId)
    val effectiveRing = ringColor ?: Color(option.accentHex).copy(alpha = 0.40f)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(option.bgTintHex))
            .then(
                if (ringColor != null) {
                    Modifier.border(2.2.dp, effectiveRing, CircleShape)
                } else {
                    Modifier.border(1.2.dp, effectiveRing, CircleShape)
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        AvatarArtwork(
            avatarId = option.id,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(if (ringColor != null) size - 4.dp else size)
                .clip(CircleShape)
        )
    }
}

@Composable
internal fun OnlineProfileEditorDialog(
    initialDisplayName: String,
    initialAvatarId: String,
    onDismiss: () -> Unit,
    onSave: (displayName: String, avatarId: String) -> Unit
) {
    var nameDraft by remember { mutableStateOf(initialDisplayName) }
    var selectedAvatarId by remember { mutableStateOf(AvatarCatalog.sanitizeId(initialAvatarId)) }
    val sanitizedName = remember(nameDraft) { AvatarCatalog.sanitizeDisplayName(nameDraft) }
    val canSave = sanitizedName.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ClayWhite,
        title = {
            Text(
                text = "Customize Profile",
                fontFamily = FredokaFontFamily,
                color = ClayInk
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OnlineAvatarBadge(
                        avatarId = selectedAvatarId,
                        contentDescription = "Selected avatar preview",
                        size = 56.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = AvatarCatalog.fromId(selectedAvatarId).label,
                            fontFamily = FredokaFontFamily,
                            fontSize = 15.sp,
                            color = ClayInk
                        )
                        Text(
                            text = "Tap an avatar below",
                            style = MaterialTheme.typography.bodySmall,
                            color = ClayMutedInk
                        )
                    }
                }

                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { input ->
                        nameDraft = input.take(AvatarCatalog.MAX_DISPLAY_NAME_LENGTH)
                    },
                    label = { Text("Display Name") },
                    singleLine = true,
                    supportingText = {
                        Text("${nameDraft.length}/${AvatarCatalog.MAX_DISPLAY_NAME_LENGTH}")
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ClayBlue,
                        unfocusedBorderColor = ClayBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("online_profile_name_input")
                )

                Text(
                    text = "Choose Avatar (${AvatarCatalog.ALL.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = ClayInk
                )
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(264.dp)
                ) {
                    items(
                        items = AvatarCatalog.ALL,
                        key = { it.id }
                    ) { option ->
                        val selected = option.id == selectedAvatarId
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { selectedAvatarId = option.id }
                                .padding(vertical = 4.dp)
                                .testTag("online_avatar_option_${option.id}")
                        ) {
                            Box(
                                modifier = Modifier.size(52.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                OnlineAvatarBadge(
                                    avatarId = option.id,
                                    contentDescription = option.label,
                                    size = if (selected) 52.dp else 46.dp,
                                    ringColor = if (selected) ClayBlue else Color(option.accentHex).copy(alpha = 0.25f)
                                )
                            }
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = if (selected) ClayBlue else ClayMutedInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            ClayButton(
                onClick = { if (canSave) onSave(sanitizedName, selectedAvatarId) },
                enabled = canSave,
                topColor = ClayGreenTop,
                baseColor = ClayGreen,
                lipColor = ClayGreenLip,
                modifier = Modifier.testTag("online_profile_save_button")
            ) {
                Text(
                    text = "Save",
                    fontFamily = FredokaFontFamily,
                    fontSize = 15.sp,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("online_profile_cancel_button")
            ) {
                Text("Cancel", color = ClayMutedInk)
            }
        }
    )
}

@Composable
internal fun OnlineProfileSyncCard(
    authUser: AuthUser,
    displayName: String,
    avatarId: String,
    rankTier: String,
    rankBadgeInfo: RankBadgeInfo? = null,
    wins: Int,
    losses: Int,
    draws: Int,
    activeUsername: String,
    cloudSyncState: CloudSyncUiState,
    isSyncing: Boolean,
    onSyncNowClick: () -> Unit,
    onEditProfileClick: () -> Unit,
    onEditUsernameClick: () -> Unit,
    onSignOutClick: () -> Unit
) {
    val (statusLabel, statusBg, statusInk, statusIcon) = when (cloudSyncState) {
        is CloudSyncUiState.Syncing -> Quad(
            "Syncing…",
            ClayBlueContainer,
            OnClayBlueContainer,
            Icons.Rounded.CloudSync
        )
        is CloudSyncUiState.NeedsUsernameSetup -> Quad(
            "Setup Pending",
            ClayYellowContainer,
            OnClayYellowContainer,
            Icons.Rounded.AlternateEmail
        )
        is CloudSyncUiState.Synced -> Quad(
            if (cloudSyncState.restoredFromCloud) "Restored ✓" else "Synced ✓",
            ClayGreenContainer,
            OnClayGreenContainer,
            Icons.Rounded.CloudDone
        )
        is CloudSyncUiState.Conflict -> Quad(
            "Needs Choice",
            ClayYellowContainer,
            OnClayYellowContainer,
            Icons.Rounded.WarningAmber
        )
        is CloudSyncUiState.Error -> Quad(
            "Sync Issue",
            ClayRedContainer,
            OnClayRedContainer,
            Icons.Rounded.CloudOff
        )
        CloudSyncUiState.SignedOut -> Quad(
            "Signed Out",
            ClaySoftTray,
            ClayMutedInk,
            Icons.Rounded.CloudOff
        )
    }

    val syncedTimestampLabel = (cloudSyncState as? CloudSyncUiState.Synced)?.lastSyncedMs
        ?.takeIf { it > 0L }
        ?.let { ms ->
            val fmt = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
            "Last synced ${fmt.format(Date(ms))}"
        }

    ClayCard(
        topColor = ClayWhite,
        bottomColor = ClayBlueContainer.copy(alpha = 0.42f),
        lipColor = ClayBlueLip.copy(alpha = 0.35f),
        cornerRadius = 26.dp,
        lipHeight = 6.dp,
        modifier = Modifier.testTag("online_profile_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SectionKicker(text = "Reader Profile", accentColor = ClayBlue)
                Surface(
                    shape = CircleShape,
                    color = statusBg,
                    border = BorderStroke(1.dp, statusInk.copy(alpha = 0.3f)),
                    modifier = Modifier.testTag("online_sync_status_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = statusLabel,
                            tint = statusInk,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusInk,
                            maxLines = 1
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onEditProfileClick
                        )
                        .testTag("online_profile_avatar_button"),
                    contentAlignment = Alignment.Center
                ) {
                    OnlineAvatarBadge(
                        avatarId = avatarId,
                        contentDescription = "Edit avatar and display name",
                        size = 58.dp
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = displayName,
                        fontFamily = FredokaFontFamily,
                        fontSize = 19.sp,
                        color = ClayInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("online_profile_display_name")
                    )
                    if (activeUsername.isNotBlank()) {
                        Text(
                            text = "@$activeUsername",
                            fontFamily = FredokaFontFamily,
                            fontSize = 14.sp,
                            color = ClayBlue,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("online_active_username_label")
                        )
                    }
                    if (!authUser.email.isNullOrBlank()) {
                        Text(
                            text = authUser.email,
                            style = MaterialTheme.typography.bodySmall,
                            color = ClayMutedInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onEditProfileClick,
                    modifier = Modifier.testTag("online_edit_profile_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit display name and avatar",
                        tint = ClayBlue,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Rank Badge + W/L/D + Edit @handle row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = ClayYellowContainer,
                    border = BorderStroke(1.dp, ClayYellow.copy(alpha = 0.55f)),
                    modifier = Modifier.testTag("online_rank_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = "Rank badge",
                            tint = OnClayYellowContainer,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = rankTier,
                            fontFamily = FredokaFontFamily,
                            fontSize = 12.5.sp,
                            color = OnClayYellowContainer,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = ClaySoftTray,
                    border = BorderStroke(1.dp, ClayBorder),
                    modifier = Modifier.testTag("online_wld_chip")
                ) {
                    Text(
                        text = "${wins}W · ${losses}L · ${draws}D",
                        style = MaterialTheme.typography.labelSmall,
                        color = ClayInk,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                if (activeUsername.isNotBlank()) {
                    Spacer(modifier = Modifier.weight(1f))
                    Surface(
                        onClick = onEditUsernameClick,
                        shape = CircleShape,
                        color = ClayBlueContainer,
                        border = BorderStroke(1.dp, ClayBlue.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("online_edit_username_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Text(
                                text = "@handle",
                                fontFamily = FredokaFontFamily,
                                fontSize = 12.sp,
                                color = OnClayBlueContainer
                            )
                        }
                    }
                }
            }

            if (rankBadgeInfo != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("online_rank_progress_section"),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${rankBadgeInfo.points} Rank pts",
                            style = MaterialTheme.typography.labelSmall,
                            color = ClayInk
                        )
                        Text(
                            text = if (rankBadgeInfo.nextTierName != null && rankBadgeInfo.nextTierThreshold != null) {
                                "Next: ${rankBadgeInfo.nextTierName} (${rankBadgeInfo.nextTierThreshold} pts)"
                            } else {
                                "MAX RANK"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = ClayMutedInk
                        )
                    }
                    LinearProgressIndicator(
                        progress = { rankBadgeInfo.progressFraction },
                        color = ClayYellow,
                        trackColor = ClaySoftTray,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(999.dp))
                    )
                }
            }

            when (cloudSyncState) {
                is CloudSyncUiState.Error -> {
                    Text(
                        text = cloudSyncState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = OnClayRedContainer
                    )
                }
                is CloudSyncUiState.Syncing -> {
                    Text(
                        text = cloudSyncState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = OnClayBlueContainer
                    )
                }
                else -> {
                    if (syncedTimestampLabel != null) {
                        Text(
                            text = syncedTimestampLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = ClaySubtleInk
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ClayButton(
                    onClick = onSyncNowClick,
                    enabled = !isSyncing,
                    topColor = ClayGreenTop,
                    baseColor = ClayGreen,
                    lipColor = ClayGreenLip,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("online_sync_now_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isSyncing) "Syncing…" else "Sync Now",
                            fontFamily = FredokaFontFamily,
                            fontSize = 15.sp,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }

                Surface(
                    onClick = onSignOutClick,
                    shape = RoundedCornerShape(16.dp),
                    color = ClaySoftTray,
                    border = BorderStroke(1.dp, ClayBorder),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("online_sign_out_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = "Sign out",
                            tint = ClayMutedInk,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Sign Out",
                            fontFamily = FredokaFontFamily,
                            fontSize = 14.sp,
                            color = ClayInk,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HostPreInviteSetupCard(
    config: MultiplayerRoomConfig,
    onUpdateConfig: ((MultiplayerRoomConfig) -> MultiplayerRoomConfig) -> Unit
) {
    ClayCard(
        topColor = ClayWhite,
        bottomColor = ClayYellowContainer.copy(alpha = 0.4f),
        lipColor = ClayYellowLip.copy(alpha = 0.45f),
        cornerRadius = 24.dp,
        lipHeight = 5.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("online_host_setup_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionKicker(text = "Pre-Invite Match Setup", accentColor = ClayYellow)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Difficulty Level",
                        style = MaterialTheme.typography.labelLarge,
                        color = ClayInk
                    )
                    Text(
                        text = "Shown on friend invites before Accept",
                        style = MaterialTheme.typography.bodySmall,
                        color = ClayMutedInk
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        onClick = {
                            onUpdateConfig {
                                it.copy(
                                    difficultyLevel = (it.difficultyLevel - 1)
                                        .coerceAtLeast(MultiplayerSpec.MIN_DIFFICULTY_LEVEL)
                                )
                            }
                        },
                        shape = CircleShape,
                        color = ClayWhite,
                        border = BorderStroke(1.dp, ClayBorder),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("online_setup_diff_minus")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Remove,
                                contentDescription = "Decrease match difficulty",
                                tint = ClayInk
                            )
                        }
                    }
                    Text(
                        text = "LV ${config.difficultyLevel}",
                        fontFamily = FredokaFontFamily,
                        fontSize = 17.sp,
                        color = ClayInk,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(54.dp)
                    )
                    Surface(
                        onClick = {
                            onUpdateConfig {
                                it.copy(
                                    difficultyLevel = (it.difficultyLevel + 1)
                                        .coerceAtMost(MultiplayerSpec.MAX_DIFFICULTY_LEVEL)
                                )
                            }
                        },
                        shape = CircleShape,
                        color = ClayWhite,
                        border = BorderStroke(1.dp, ClayBorder),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("online_setup_diff_plus")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Increase match difficulty",
                                tint = ClayInk
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Topic Pack",
                    style = MaterialTheme.typography.labelLarge,
                    color = ClayInk
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MultiplayerPackCatalog.options.forEach { pack ->
                        val selected = config.topicId == pack.packId || config.selectedPack.packId == pack.packId
                        Surface(
                            onClick = {
                                onUpdateConfig {
                                    it.copy(
                                        selectedPack = pack,
                                        topicId = pack.packId
                                    )
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) ClayBlue else ClayWhite,
                            border = BorderStroke(1.dp, if (selected) ClayBlue else ClayBorder),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("online_setup_topic_${pack.packId}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            ) {
                                Text(
                                    text = pack.title,
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 13.5.sp,
                                    color = if (selected) Color.White else ClayInk,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = "Single shared paragraph · Sticky 1-clue · Reveals OFF · Extra hints use doubling Diamonds",
                style = MaterialTheme.typography.bodySmall,
                color = ClayMutedInk
            )
        }
    }
}

@Composable
internal fun UsernamePickerCard(
    currentUsername: String,
    isChangingExisting: Boolean,
    onClaimUsername: (rawUsername: String, onResult: (Result<String>) -> Unit) -> Unit,
    onCancel: (() -> Unit)?
) {
    var draft by remember(currentUsername) { mutableStateOf(currentUsername) }
    var isClaiming by remember { mutableStateOf(false) }
    var feedbackError by remember { mutableStateOf<String?>(null) }

    val normalized = remember(draft) { CloudSyncMerger.normalizeUsername(draft) }
    val isValidFormat = remember(normalized) { CloudSyncMerger.isValidUsername(normalized) }
    val isUnchanged = isChangingExisting && normalized == currentUsername

    fun submitClaim() {
        if (!isValidFormat || isClaiming || isUnchanged) return
        isClaiming = true
        feedbackError = null
        onClaimUsername(normalized) { result ->
            isClaiming = false
            result.onFailure { err ->
                feedbackError = when (err) {
                    is UsernameTakenException -> "@$normalized is already taken. Try another."
                    else -> err.localizedMessage ?: "Couldn't save @$normalized."
                }
            }
        }
    }

    ClayCard(
        topColor = ClayWhite,
        bottomColor = ClayGreenContainer.copy(alpha = 0.45f),
        lipColor = ClayGreenLip.copy(alpha = 0.35f),
        cornerRadius = 24.dp,
        lipHeight = 5.dp,
        modifier = Modifier.testTag("online_username_picker_card")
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
                SectionKicker(
                    text = stringResource(id = R.string.online_username_kicker),
                    accentColor = ClayGreen
                )
                if (onCancel != null) {
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier.testTag("online_username_cancel_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cancel username change",
                            tint = ClayMutedInk,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            Text(
                text = if (isChangingExisting) "Change Your @username" else stringResource(id = R.string.online_username_title),
                fontFamily = FredokaFontFamily,
                fontSize = 18.5.sp,
                color = ClayInk
            )
            Text(
                text = stringResource(id = R.string.online_username_desc),
                style = MaterialTheme.typography.bodySmall,
                color = ClayMutedInk
            )

            OutlinedTextField(
                value = draft,
                onValueChange = { input ->
                    draft = input.lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }.take(20)
                    feedbackError = null
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.AlternateEmail,
                        contentDescription = null,
                        tint = if (isValidFormat) ClayGreen else ClayMutedInk
                    )
                },
                trailingIcon = {
                    if (draft.isNotEmpty() && isValidFormat) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Valid username format",
                            tint = ClayGreen,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                label = { Text("Username") },
                placeholder = { Text("e.g. word_hunter") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { submitClaim() }),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ClayGreen,
                    unfocusedBorderColor = ClayBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("online_username_input")
            )

            val helperText = when {
                feedbackError != null -> feedbackError!!
                draft.isEmpty() -> "3–20 characters: a–z, 0–9, _"
                !isValidFormat -> "Enter at least 3 characters (a–z, 0–9, _)."
                isUnchanged -> "This is already your @username."
                else -> "@$normalized looks good!"
            }
            val helperColor = when {
                feedbackError != null -> OnClayRedContainer
                isValidFormat && !isUnchanged -> OnClayGreenContainer
                else -> ClayMutedInk
            }
            Text(
                text = helperText,
                style = MaterialTheme.typography.bodySmall,
                color = helperColor,
                modifier = Modifier.testTag("online_username_validation_text")
            )

            ClayButton(
                onClick = { submitClaim() },
                enabled = isValidFormat && !isClaiming && !isUnchanged,
                topColor = ClayGreenTop,
                baseColor = ClayGreen,
                lipColor = ClayGreenLip,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("online_claim_username_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (isClaiming) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Checking…",
                            fontFamily = FredokaFontFamily,
                            fontSize = 15.5.sp,
                            color = Color.White
                        )
                    } else {
                        Text(
                            text = stringResource(id = R.string.online_username_claim_button),
                            fontFamily = FredokaFontFamily,
                            fontSize = 16.sp,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FriendSearchCard(
    results: List<UsernameSearchResult>,
    isSearching: Boolean,
    errorMessage: String?,
    hasUsername: Boolean,
    isBusy: Boolean,
    onSearch: (String) -> Unit,
    onClear: () -> Unit,
    onInviteFriend: (UsernameSearchResult) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var hasSearched by remember { mutableStateOf(false) }

    fun triggerSearch() {
        hasSearched = query.trim().isNotEmpty()
        onSearch(query)
    }

    ClayCard(
        topColor = ClayWhite,
        bottomColor = ClaySoftTray,
        lipColor = ClayWhiteLip,
        cornerRadius = 24.dp,
        lipHeight = 5.dp,
        modifier = Modifier.testTag("online_friend_search_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionKicker(
                text = stringResource(id = R.string.online_friend_search_kicker),
                accentColor = ClayBlue
            )
            Text(
                text = stringResource(id = R.string.online_friend_search_title),
                fontFamily = FredokaFontFamily,
                fontSize = 18.sp,
                color = ClayInk
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { input ->
                        query = input.lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }.take(20)
                        if (query.isEmpty()) {
                            hasSearched = false
                            onClear()
                        }
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.PersonSearch,
                            contentDescription = null,
                            tint = ClayBlue
                        )
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    query = ""
                                    hasSearched = false
                                    onClear()
                                },
                                modifier = Modifier.testTag("online_friend_search_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                    tint = ClayMutedInk,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    placeholder = { Text("Enter @username prefix") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        imeAction = ImeAction.Search
                    ),
                    keyboardActions = KeyboardActions(onSearch = { triggerSearch() }),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ClayBlue,
                        unfocusedBorderColor = ClayBorder
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("online_friend_search_input")
                )

                Surface(
                    onClick = { triggerSearch() },
                    shape = RoundedCornerShape(16.dp),
                    color = ClayBlue,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("online_friend_search_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isSearching) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search friends",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            if (errorMessage != null) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = OnClayRedContainer,
                    modifier = Modifier.testTag("online_friend_search_error")
                )
            }

            AnimatedVisibility(visible = results.isNotEmpty() || (hasSearched && !isSearching && errorMessage == null)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(thickness = 1.dp, color = ClayBorder.copy(alpha = 0.7f))
                    if (results.isEmpty()) {
                        Text(
                            text = "No readers found matching \"@$query\".",
                            style = MaterialTheme.typography.bodySmall,
                            color = ClayMutedInk,
                            modifier = Modifier.testTag("online_friend_search_empty")
                        )
                    } else {
                        results.forEach { friend ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = ClayWhite,
                                border = BorderStroke(1.dp, ClayBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("online_friend_result_${friend.username}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OnlineAvatarBadge(
                                        avatarId = friend.avatarId,
                                        contentDescription = "${friend.displayName} avatar",
                                        size = 40.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "@${friend.username}",
                                            fontFamily = FredokaFontFamily,
                                            fontSize = 15.sp,
                                            color = ClayInk,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${friend.displayName} · ${friend.rankTier}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ClayMutedInk,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (hasUsername) {
                                        val inviteEnabled = !isBusy
                                        Surface(
                                            onClick = { onInviteFriend(friend) },
                                            enabled = inviteEnabled,
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (inviteEnabled) ClayGreen else ClaySoftTray,
                                            border = if (inviteEnabled) null else BorderStroke(1.dp, ClayBorder),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("online_invite_friend_${friend.username}")
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                            ) {
                                                Text(
                                                    text = if (isBusy) "Busy…" else "Invite",
                                                    fontFamily = FredokaFontFamily,
                                                    fontSize = 13.5.sp,
                                                    color = if (inviteEnabled) Color.White else ClayMutedInk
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
        }
    }
}

@Composable
private fun PendingInvitesCard(
    invites: List<MultiplayerInviteDoc>,
    isBusy: Boolean,
    onAccept: (MultiplayerInviteDoc) -> Unit,
    onDecline: (String) -> Unit
) {
    ClayCard(
        topColor = ClayWhite,
        bottomColor = ClayGreenContainer.copy(alpha = 0.55f),
        lipColor = ClayGreenLip.copy(alpha = 0.4f),
        cornerRadius = 24.dp,
        lipHeight = 5.dp,
        modifier = Modifier.testTag("online_pending_invites_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionKicker(
                text = "Match Invites (${invites.size})",
                accentColor = ClayGreen
            )
            invites.forEach { invite ->
                val topicLabel = MultiplayerPackCatalog.options
                    .firstOrNull { it.packId == invite.topicId }?.title ?: invite.topicId
                val modeSummary = if (invite.mode == MultiplayerConstants.MODE_TVT_2V2) {
                    "2v2 TvT · Team ${invite.teamSlot}"
                } else {
                    "1v1 PvP Duel"
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ClayWhite,
                    border = BorderStroke(1.dp, ClayGreen.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("online_invite_item_${invite.inviteId}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OnlineAvatarBadge(
                                avatarId = invite.fromAvatarId,
                                contentDescription = "@${invite.fromUsername} avatar",
                                size = 40.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "@${invite.fromUsername} challenged you!",
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 15.5.sp,
                                    color = ClayInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "LV ${invite.difficultyLevel} · $topicLabel · $modeSummary",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ClayMutedInk,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ClayButton(
                                onClick = { onAccept(invite) },
                                enabled = !isBusy,
                                topColor = ClayGreenTop,
                                baseColor = ClayGreen,
                                lipColor = ClayGreenLip,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("online_accept_invite_${invite.inviteId}")
                            ) {
                                Text("Accept", fontFamily = FredokaFontFamily, fontSize = 14.5.sp, color = Color.White)
                            }
                            Surface(
                                onClick = { onDecline(invite.inviteId) },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(14.dp),
                                color = ClaySoftTray,
                                border = BorderStroke(1.dp, ClayBorder),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("online_decline_invite_${invite.inviteId}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                ) {
                                    Text("Decline", fontFamily = FredokaFontFamily, fontSize = 14.sp, color = ClayRed)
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
private fun LivePvpDuelCard(
    signedIn: Boolean,
    hasUsername: Boolean,
    isCheckingAccount: Boolean = false,
    isBusy: Boolean,
    errorMessage: String?,
    onCreateDuel: () -> Unit,
    onClearError: () -> Unit
) {
    val ready = signedIn && hasUsername && !isBusy && !isCheckingAccount

    ClayCard(
        topColor = ClayWhite,
        bottomColor = ClayBlueContainer.copy(alpha = 0.52f),
        lipColor = ClayBlueLip.copy(alpha = 0.35f),
        cornerRadius = 24.dp,
        lipHeight = 5.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("online_live_pvp_card")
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SportsEsports,
                        contentDescription = null,
                        tint = ClayBlue,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = stringResource(id = R.string.online_pvp_title),
                        fontFamily = FredokaFontFamily,
                        fontSize = 18.sp,
                        color = ClayInk
                    )
                }
                Surface(shape = CircleShape, color = ClayGreenContainer) {
                    Text(
                        text = "FREE",
                        fontFamily = FredokaFontFamily,
                        fontSize = 11.5.sp,
                        color = OnClayGreenContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = "Challenge a friend head-to-head. Pick your word count, clues, types & topic.",
                style = MaterialTheme.typography.bodySmall,
                color = ClayMutedInk
            )

            if (errorMessage != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ClayRedContainer,
                    border = BorderStroke(1.dp, ClayRed.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("online_mp_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = OnClayRedContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onClearError) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss multiplayer error",
                                tint = OnClayRedContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            ClayButton(
                onClick = onCreateDuel,
                enabled = ready,
                topColor = ClayBlueTop,
                baseColor = ClayBlue,
                lipColor = ClayBlueLip,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("online_create_pvp_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (isBusy || isCheckingAccount) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = when {
                            !signedIn -> "Sign in to Play"
                            isCheckingAccount -> "Checking account..."
                            !hasUsername -> "Set up @username First"
                            else -> "Create Room"
                        },
                        fontFamily = FredokaFontFamily,
                        fontSize = 15.5.sp,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveTvTCard(
    signedIn: Boolean,
    hasUsername: Boolean,
    isCheckingAccount: Boolean = false,
    isBusy: Boolean,
    onCreateTvT: () -> Unit
) {
    val ready = signedIn && hasUsername && !isBusy && !isCheckingAccount

    ClayCard(
        topColor = ClayWhite,
        bottomColor = ClayRedContainer.copy(alpha = 0.5f),
        lipColor = ClayRedLip.copy(alpha = 0.35f),
        cornerRadius = 24.dp,
        lipHeight = 5.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("online_live_tvt_card")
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = null,
                        tint = ClayRed,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = stringResource(id = R.string.online_tvt_title),
                        fontFamily = FredokaFontFamily,
                        fontSize = 18.sp,
                        color = ClayInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(shape = CircleShape, color = ClayGreenContainer) {
                    Text(
                        text = "FREE",
                        fontFamily = FredokaFontFamily,
                        fontSize = 11.5.sp,
                        color = OnClayGreenContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = "Team up 2 vs 2. Starts automatically as soon as the 4th player joins.",
                style = MaterialTheme.typography.bodySmall,
                color = ClayMutedInk
            )

            ClayButton(
                onClick = onCreateTvT,
                enabled = ready,
                topColor = ClayRedTop,
                baseColor = ClayRed,
                lipColor = ClayRedLip,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("online_create_tvt_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (isBusy || isCheckingAccount) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = when {
                            !signedIn -> "Sign in to Play"
                            isCheckingAccount -> "Checking account..."
                            !hasUsername -> "Set up @username First"
                            else -> "Create Room"
                        },
                        fontFamily = FredokaFontFamily,
                        fontSize = 15.5.sp,
                        color = Color.White
                    )
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)
