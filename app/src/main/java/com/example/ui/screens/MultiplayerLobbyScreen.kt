package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.remote.firebase.MultiplayerPackCatalog
import com.example.domain.model.VsModeConstants
import com.example.ui.components.formatIntegerUs
import com.example.data.remote.firebase.MultiplayerPlayerDoc
import com.example.data.remote.firebase.MultiplayerRoomConfig
import com.example.data.remote.firebase.MultiplayerRoomDoc
import com.example.data.remote.firebase.MultiplayerRoomStatus
import com.example.data.remote.firebase.UsernameSearchResult
import com.example.domain.model.AvatarCatalog
import com.example.domain.model.MultiplayerSpec
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.NoOverscroll
import com.example.ui.components.SectionKicker
import com.example.ui.components.verticalSpringBounce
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
import com.example.ui.theme.ClaySoftTray
import com.example.ui.theme.ClayWhite
import com.example.ui.theme.ClayWhiteLip
import com.example.ui.theme.ClayYellow
import com.example.ui.theme.ClayYellowContainer
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.OnClayBlueContainer
import com.example.ui.theme.OnClayGreenContainer
import com.example.ui.theme.OnClayRedContainer
import com.example.ui.theme.OnClayYellowContainer
import com.example.ui.theme.AvatarArtwork

@Composable
fun MultiplayerLobbyScreen(
    room: MultiplayerRoomDoc?,
    players: List<MultiplayerPlayerDoc>,
    myUid: String,
    config: MultiplayerRoomConfig,
    loadingMessage: String?,
    errorMessage: String?,
    inviteFeedback: String?,
    countdownSeconds: Int?,
    isBusy: Boolean,
    friendSearchResults: List<UsernameSearchResult>,
    isSearchingFriends: Boolean,
    onSearchFriends: (String) -> Unit,
    onClearFriendSearch: () -> Unit,
    onInviteFriend: (UsernameSearchResult) -> Unit,
    onUpdateConfig: ((MultiplayerRoomConfig) -> MultiplayerRoomConfig) -> Unit,
    onHostStartDuel: () -> Unit,
    onGuestRetryLoad: () -> Unit,
    onClearError: () -> Unit,
    onLeaveLobby: () -> Unit,
    onInviteFriendToSlot: (UsernameSearchResult, String) -> Unit = { friend, _ -> onInviteFriend(friend) },
    onSwapTeam: (targetUid: String, toTeam: String) -> Unit = { _, _ -> },
    @Suppress("UNUSED_PARAMETER") userCoins: Int = 0
) {
    var showLeaveDialog by remember { mutableStateOf(false) }
    var inviteQuery by remember { mutableStateOf("") }
    var inviteDialogTeamSlot by remember { mutableStateOf<String?>(null) }

    BackHandler {
        showLeaveDialog = true
    }

    val isTvT = room?.isTvT == true
    val isHost = room != null && room.hostUid == myUid
    val isLoadingStage = room?.status == MultiplayerRoomStatus.LOADING
    val canStartDuel = isHost && room != null && room.isFullForMode && !isBusy &&
        room.status == MultiplayerRoomStatus.LOBBY

    val activeTopicId = room?.passage?.packId?.takeIf { it.isNotBlank() }
        ?: room?.topicId?.takeIf { it.isNotBlank() }
        ?: config.topicId
    val activeTopicTitle = MultiplayerPackCatalog.options
        .firstOrNull { it.packId == activeTopicId }?.title ?: config.selectedPack.title
    val activeWordCount = room?.wordCount ?: config.wordCount
    val activeClueCount = room?.clueCount ?: config.clueCount
    val activeClueTypesLabel = VsModeConstants.formatClueTypesSummary(room?.clueTypes ?: config.clueTypes)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ClayCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter)
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = { showLeaveDialog = true },
                    modifier = Modifier.testTag("mp_lobby_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Leave lobby",
                        tint = ClayInk
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isTvT) "2v2 Team Match" else "1v1 Vs Duel",
                        fontFamily = FredokaFontFamily,
                        fontSize = 21.sp,
                        color = ClayInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${formatIntegerUs(activeWordCount)}w · $activeClueCount clues · $activeTopicTitle",
                        style = MaterialTheme.typography.bodySmall,
                        color = ClayMutedInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = if (isTvT) ClayRedContainer else ClayBlueContainer,
                    border = BorderStroke(
                        1.dp,
                        if (isTvT) ClayRed.copy(alpha = 0.45f) else ClayBlue.copy(alpha = 0.45f)
                    )
                ) {
                    Text(
                        text = if (isTvT) "2v2 TVT" else "1v1 PVP",
                        fontFamily = FredokaFontFamily,
                        fontSize = 12.sp,
                        color = if (isTvT) OnClayRedContainer else OnClayBlueContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            NoOverscroll {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalSpringBounce(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (room == null) {
                        item(key = "mp_lobby_empty", contentType = "mp_empty") {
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
                                        .padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(color = ClayBlue, strokeWidth = 3.dp)
                                    Text(
                                        text = "Connecting to match room…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = ClayMutedInk
                                    )
                                }
                            }
                        }
                    } else {
                        // Room code card intentionally hidden (room-code flow deferred).

                        // 2. Status / Error banners
                        if (errorMessage != null) {
                            item(key = "mp_error_banner", contentType = "mp_banner") {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = ClayRedContainer,
                                    border = BorderStroke(1.dp, ClayRed.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("mp_lobby_error_banner")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = errorMessage,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = OnClayRedContainer,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (!isHost && room.status == MultiplayerRoomStatus.LOADING) {
                                            TextButton(
                                                onClick = onGuestRetryLoad,
                                                modifier = Modifier.testTag("mp_lobby_retry_load_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Refresh,
                                                    contentDescription = "Retry passage download",
                                                    tint = ClayBlue,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Retry", color = ClayBlue)
                                            }
                                        } else {
                                            IconButton(onClick = onClearError) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Dismiss error",
                                                    tint = OnClayRedContainer,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (loadingMessage != null) {
                            item(key = "mp_loading_banner", contentType = "mp_banner") {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = ClayBlueContainer,
                                    border = BorderStroke(1.dp, ClayBlue.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("mp_lobby_loading_banner")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            color = ClayBlue,
                                            strokeWidth = 2.5.dp,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = loadingMessage,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = OnClayBlueContainer
                                        )
                                    }
                                }
                            }
                        }

                        // 3. Player Slots (unified 1v1 & 2v2 Team A vs Team B)
                        item(key = "mp_players_card", contentType = "mp_players") {
                            ClayCard(
                                topColor = ClayWhite,
                                bottomColor = ClaySoftTray,
                                lipColor = ClayWhiteLip,
                                cornerRadius = 24.dp,
                                lipHeight = 5.dp
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    SectionKicker(
                                        text = "Players (${players.size}/${room.requiredPlayers})",
                                        accentColor = if (room.isTvT) ClayRed else ClayGreen
                                    )
                                    if (room.isTvT) {
                                        val teamAPlayers = players.filter { room.teamOf(it.uid) == "A" }
                                        val teamBPlayers = players.filter { room.teamOf(it.uid) == "B" }
                                        SectionKicker(
                                            text = "Team A (${teamAPlayers.size}/2)",
                                            accentColor = ClayBlue
                                        )
                                        repeat(2) { slotIdx ->
                                            val p = teamAPlayers.getOrNull(slotIdx)
                                            val canInviteHere = isHost && p == null && room.status == MultiplayerRoomStatus.LOBBY
                                            LobbyPlayerRow(
                                                label = p?.let {
                                                    if (it.uid == myUid) "${it.displayName} (You)" else it.displayName
                                                } ?: "Empty Slot",
                                                handle = p?.let { "@${it.username}" }
                                                    ?: if (canInviteHere) "Tap to search & invite" else "Waiting for player…",
                                                avatarId = p?.avatarId,
                                                isHostBadge = p != null && room.hostUid == p.uid,
                                                isVerified = p?.passageHashVerified == true,
                                                isReady = p?.ready == true,
                                                isLoadingStage = isLoadingStage,
                                                isEmpty = p == null,
                                                teamAccent = ClayBlue,
                                                canSwap = isHost && p != null && room.status == MultiplayerRoomStatus.LOBBY && teamBPlayers.size < 2,
                                                onSwapClick = {
                                                    if (p != null) onSwapTeam(p.uid, "B")
                                                },
                                                swapTestTag = p?.let { "mp_lobby_swap_${it.username}" },
                                                onSlotClick = if (canInviteHere) {
                                                    {
                                                        inviteQuery = ""
                                                        onClearFriendSearch()
                                                        inviteDialogTeamSlot = "A"
                                                    }
                                                } else null,
                                                slotTestTag = if (canInviteHere) "mp_lobby_empty_slot_A_$slotIdx" else null
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        SectionKicker(
                                            text = "Team B (${teamBPlayers.size}/2)",
                                            accentColor = ClayRed
                                        )
                                        repeat(2) { slotIdx ->
                                            val p = teamBPlayers.getOrNull(slotIdx)
                                            val canInviteHere = isHost && p == null && room.status == MultiplayerRoomStatus.LOBBY
                                            LobbyPlayerRow(
                                                label = p?.let {
                                                    if (it.uid == myUid) "${it.displayName} (You)" else it.displayName
                                                } ?: "Empty Slot",
                                                handle = p?.let { "@${it.username}" }
                                                    ?: if (canInviteHere) "Tap to search & invite" else "Waiting for player…",
                                                avatarId = p?.avatarId,
                                                isHostBadge = p != null && room.hostUid == p.uid,
                                                isVerified = p?.passageHashVerified == true,
                                                isReady = p?.ready == true,
                                                isLoadingStage = isLoadingStage,
                                                isEmpty = p == null,
                                                teamAccent = ClayRed,
                                                canSwap = isHost && p != null && room.status == MultiplayerRoomStatus.LOBBY && teamAPlayers.size < 2,
                                                onSwapClick = {
                                                    if (p != null) onSwapTeam(p.uid, "A")
                                                },
                                                swapTestTag = p?.let { "mp_lobby_swap_${it.username}" },
                                                onSlotClick = if (canInviteHere) {
                                                    {
                                                        inviteQuery = ""
                                                        onClearFriendSearch()
                                                        inviteDialogTeamSlot = "B"
                                                    }
                                                } else null,
                                                slotTestTag = if (canInviteHere) "mp_lobby_empty_slot_B_$slotIdx" else null
                                            )
                                        }
                                        if (!room.isFullForMode && players.size == room.requiredPlayers) {
                                            Text(
                                                text = "Balance teams to 2 vs 2 before starting.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = OnClayRedContainer
                                            )
                                        }
                                    } else {
                                        val me = players.firstOrNull { it.uid == myUid }
                                        val opponent = players.firstOrNull { it.uid != myUid }
                                        val canInviteP2 = isHost && opponent == null && room.status == MultiplayerRoomStatus.LOBBY
                                        LobbyPlayerRow(
                                            label = me?.let { "${it.displayName} (You)" } ?: "You",
                                            handle = me?.let { "@${it.username}" }.orEmpty(),
                                            avatarId = me?.avatarId,
                                            isHostBadge = room.hostUid == myUid,
                                            isVerified = me?.passageHashVerified == true,
                                            isReady = me?.ready == true,
                                            isLoadingStage = isLoadingStage,
                                            isEmpty = false,
                                            teamAccent = ClayBlue
                                        )
                                        LobbyPlayerRow(
                                            label = opponent?.displayName ?: "Player 2 Slot",
                                            handle = opponent?.let { "@${it.username}" }
                                                ?: if (canInviteP2) "Tap to search & invite friend" else "Waiting for opponent…",
                                            avatarId = opponent?.avatarId,
                                            isHostBadge = opponent != null && room.hostUid == opponent.uid,
                                            isVerified = opponent?.passageHashVerified == true,
                                            isReady = opponent?.ready == true,
                                            isLoadingStage = isLoadingStage,
                                            isEmpty = opponent == null,
                                            teamAccent = ClayRed,
                                            onSlotClick = if (canInviteP2) {
                                                {
                                                    inviteQuery = ""
                                                    onClearFriendSearch()
                                                    inviteDialogTeamSlot = "B"
                                                }
                                            } else null,
                                            slotTestTag = if (canInviteP2) "mp_lobby_empty_slot_p2" else null
                                        )
                                    }
                                    if (inviteFeedback != null) {
                                        Text(
                                            text = inviteFeedback,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = OnClayGreenContainer,
                                            modifier = Modifier.testTag("mp_lobby_invite_feedback")
                                        )
                                    }
                                }
                            }
                        }

                        // 4. Read-only Locked Match Settings Summary Card
                        item(key = "mp_config_card", contentType = "mp_config") {
                            @OptIn(ExperimentalLayoutApi::class)
                            ClayCard(
                                topColor = ClayWhite,
                                bottomColor = ClaySoftTray,
                                lipColor = ClayWhiteLip,
                                cornerRadius = 24.dp,
                                lipHeight = 5.dp
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    SectionKicker(
                                        text = "Match Settings",
                                        accentColor = ClayRed
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        LobbySettingPill("WORDS", formatIntegerUs(activeWordCount))
                                        LobbySettingPill("CLUES", "$activeClueCount")
                                        LobbySettingPill("TYPES", activeClueTypesLabel)
                                        LobbySettingPill("TOPIC", activeTopicTitle)
                                    }
                                }
                            }
                        }

                        item(key = "mp_bottom_spacer", contentType = "mp_spacer") {
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            }

            // Bottom Primary CTA Bar
            if (room != null) {
                Surface(
                    color = ClayWhite,
                    shadowElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(thickness = 1.dp, color = ClayBorder)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 12.dp)
                        ) {
                        if (isHost) {
                            ClayButton(
                                onClick = onHostStartDuel,
                                enabled = canStartDuel,
                                topColor = ClayGreenTop,
                                baseColor = ClayGreen,
                                lipColor = ClayGreenLip,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("mp_lobby_start_duel_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    if (isBusy || room.status == MultiplayerRoomStatus.LOADING) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.5.dp,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Verifying Passage…",
                                            fontFamily = FredokaFontFamily,
                                            fontSize = 16.sp,
                                            color = Color.White
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            tint = Color.White
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = when {
                                                room.isFullForMode && room.isTvT -> "Start 2v2 Match"
                                                room.isFullForMode -> "Start 1v1 Duel"
                                                else -> "Waiting (${players.size}/${room.requiredPlayers}) · Auto-starts when full"
                                            },
                                            fontFamily = FredokaFontFamily,
                                            fontSize = 15.sp,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = ClayBlueContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shield,
                                        contentDescription = null,
                                        tint = OnClayBlueContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = when (room.status) {
                                            MultiplayerRoomStatus.LOADING -> "Verifying passage hash…"
                                            MultiplayerRoomStatus.COUNTDOWN -> "Starting match!"
                                            else -> "Waiting for host to start match…"
                                        },
                                        fontFamily = FredokaFontFamily,
                                        fontSize = 15.sp,
                                        color = OnClayBlueContainer
                                    )
                                }
                            }
                        }
                        }
                    }
                }
            }
        }

        // Synchronized 3-2-1 Countdown Overlay
        if (countdownSeconds != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ClayInk.copy(alpha = 0.72f))
                    .testTag("mp_countdown_overlay"),
                contentAlignment = Alignment.Center
            ) {
                ClayCard(
                    topColor = ClayWhite,
                    bottomColor = ClayBlueContainer,
                    lipColor = ClayBlueLip,
                    cornerRadius = 32.dp,
                    lipHeight = 8.dp
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 44.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SectionKicker(text = "Same Passage · Same Clues", accentColor = ClayBlue)
                        Text(
                            text = if (countdownSeconds <= 0) "GO!" else countdownSeconds.toString(),
                            fontFamily = FredokaFontFamily,
                            fontSize = 72.sp,
                            color = ClayBlue
                        )
                        Text(
                            text = "Match starting in sync…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ClayMutedInk
                        )
                    }
                }
            }
        }
    }

    val targetSlot = inviteDialogTeamSlot
    if (targetSlot != null && room != null && isHost && room.status == MultiplayerRoomStatus.LOBBY) {
        SlotInviteSearchDialog(
            teamLabel = if (room.isTvT) "Team $targetSlot" else "Player 2",
            accent = if (targetSlot == "A") ClayBlue else ClayRed,
            query = inviteQuery,
            onQueryChange = { input ->
                inviteQuery = input.lowercase()
                    .filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }
                    .take(20)
                if (inviteQuery.isEmpty()) onClearFriendSearch()
            },
            isSearching = isSearchingFriends,
            results = friendSearchResults,
            onSearch = { onSearchFriends(inviteQuery) },
            onInvite = { friend ->
                onInviteFriendToSlot(friend, targetSlot)
                inviteDialogTeamSlot = null
            },
            onDismiss = { inviteDialogTeamSlot = null }
        )
    }

    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            containerColor = ClayWhite,
            title = { Text("Leave Match Lobby?", color = ClayInk, fontFamily = FredokaFontFamily) },
            text = {
                Text(
                    text = if (isHost) {
                        "Leaving now cancels this room for all players."
                    } else {
                        "You can rejoin later if invited again."
                    },
                    color = ClayMutedInk
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveDialog = false
                        onLeaveLobby()
                    },
                    modifier = Modifier.testTag("mp_lobby_confirm_leave_button")
                ) {
                    Text("Leave", color = ClayRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }) {
                    Text("Stay", color = ClayBlue)
                }
            }
        )
    }
}

@Composable
private fun LobbySettingPill(
    label: String,
    value: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ClaySoftTray,
        border = BorderStroke(1.dp, ClayBorder)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = ClayMutedInk,
                letterSpacing = 0.5.sp,
                maxLines = 1
            )
            Text(
                text = value,
                fontFamily = FredokaFontFamily,
                fontSize = 13.sp,
                color = ClayInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SlotInviteSearchDialog(
    teamLabel: String,
    accent: Color,
    query: String,
    onQueryChange: (String) -> Unit,
    isSearching: Boolean,
    results: List<UsernameSearchResult>,
    onSearch: () -> Unit,
    onInvite: (UsernameSearchResult) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        ClayCard(
            topColor = ClayWhite,
            bottomColor = ClaySoftTray,
            lipColor = ClayWhiteLip,
            cornerRadius = 26.dp,
            lipHeight = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp)
                .testTag("mp_slot_invite_dialog")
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
                    Text(
                        text = "Invite to $teamLabel",
                        fontFamily = FredokaFontFamily,
                        fontSize = 19.sp,
                        color = ClayInk
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close invite search",
                            tint = ClayMutedInk
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.PersonSearch,
                                contentDescription = null,
                                tint = accent
                            )
                        },
                        placeholder = { Text("Search @username") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            imeAction = ImeAction.Search
                        ),
                        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent,
                            unfocusedBorderColor = ClayBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mp_lobby_invite_input")
                    )
                    Surface(
                        onClick = onSearch,
                        shape = RoundedCornerShape(16.dp),
                        color = accent,
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("mp_lobby_invite_search_button")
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
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }
                if (results.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        results.forEach { friend ->
                            val avatarOption = AvatarCatalog.fromId(friend.avatarId)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = ClayWhite,
                                border = BorderStroke(1.dp, ClayBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(Color(avatarOption.bgTintHex))
                                            .border(
                                                1.5.dp,
                                                Color(avatarOption.accentHex).copy(alpha = 0.45f),
                                                CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AvatarArtwork(
                                            avatarId = avatarOption.id,
                                            contentDescription = "${friend.displayName} avatar",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                        )
                                    }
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
                                            text = friend.displayName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ClayMutedInk,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Surface(
                                        onClick = { onInvite(friend) },
                                        shape = RoundedCornerShape(14.dp),
                                        color = ClayGreen,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("mp_lobby_send_invite_${friend.username}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Send,
                                                contentDescription = "Send match invite",
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Invite",
                                                fontFamily = FredokaFontFamily,
                                                fontSize = 13.5.sp,
                                                color = Color.White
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

@Composable
private fun LobbyPlayerRow(
    label: String,
    handle: String,
    avatarId: String?,
    isHostBadge: Boolean,
    isVerified: Boolean,
    isReady: Boolean,
    isLoadingStage: Boolean,
    isEmpty: Boolean,
    teamAccent: Color = ClayBlue,
    canSwap: Boolean = false,
    onSwapClick: () -> Unit = {},
    swapTestTag: String? = null,
    onSlotClick: (() -> Unit)? = null,
    slotTestTag: String? = null
) {
    val cardModifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 56.dp)
        .let { base -> if (slotTestTag != null) base.testTag(slotTestTag) else base }

    val innerContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isEmpty || avatarId == null) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(if (onSlotClick != null) teamAccent.copy(alpha = 0.14f) else ClayBorder.copy(alpha = 0.7f))
                        .border(1.5.dp, if (onSlotClick != null) teamAccent.copy(alpha = 0.5f) else Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (onSlotClick != null) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Invite player to slot",
                            tint = teamAccent,
                            modifier = Modifier.size(22.dp)
                        )
                    } else {
                        Text(
                            text = "?",
                            fontFamily = FredokaFontFamily,
                            fontSize = 17.sp,
                            color = ClayMutedInk
                        )
                    }
                }
            } else {
                val avatarOption = AvatarCatalog.fromId(avatarId)
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color(avatarOption.bgTintHex))
                        .border(1.5.dp, teamAccent.copy(alpha = 0.65f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    AvatarArtwork(
                        avatarId = avatarOption.id,
                        contentDescription = "$label avatar",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    fontFamily = FredokaFontFamily,
                    fontSize = 15.sp,
                    color = if (isEmpty) ClayMutedInk else ClayInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (handle.isNotBlank()) {
                    Text(
                        text = handle,
                        style = MaterialTheme.typography.bodySmall,
                        color = ClayMutedInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (canSwap) {
                IconButton(
                    onClick = onSwapClick,
                    modifier = Modifier.let { base ->
                        if (swapTestTag != null) base.testTag(swapTestTag) else base
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = "Swap player team",
                        tint = teamAccent
                    )
                }
            }
            when {
                isVerified -> {
                    Surface(shape = CircleShape, color = ClayGreenContainer) {
                        Text(
                            text = "SHA-256 ✓",
                            style = MaterialTheme.typography.labelSmall,
                            color = OnClayGreenContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                isLoadingStage && !isEmpty -> {
                    Surface(shape = CircleShape, color = ClayBlueContainer) {
                        Text(
                            text = "Loading…",
                            style = MaterialTheme.typography.labelSmall,
                            color = OnClayBlueContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                isHostBadge -> {
                    Surface(shape = CircleShape, color = ClayYellowContainer) {
                        Text(
                            text = "Host",
                            style = MaterialTheme.typography.labelSmall,
                            color = OnClayYellowContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                isReady && !isEmpty -> {
                    Surface(shape = CircleShape, color = ClayGreenContainer) {
                        Text(
                            text = "Ready",
                            style = MaterialTheme.typography.labelSmall,
                            color = OnClayGreenContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }

    val surfaceColor = when {
        isEmpty && onSlotClick != null -> teamAccent.copy(alpha = 0.06f)
        isEmpty -> ClaySoftTray
        else -> ClayWhite
    }
    val surfaceBorder = when {
        isVerified -> BorderStroke(1.dp, ClayGreen)
        isEmpty && onSlotClick != null -> BorderStroke(1.5.dp, teamAccent.copy(alpha = 0.45f))
        else -> BorderStroke(1.dp, ClayBorder)
    }

    if (onSlotClick != null) {
        Surface(
            onClick = onSlotClick,
            shape = RoundedCornerShape(16.dp),
            color = surfaceColor,
            border = surfaceBorder,
            modifier = cardModifier
        ) {
            innerContent()
        }
    } else {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = surfaceColor,
            border = surfaceBorder,
            modifier = cardModifier
        ) {
            innerContent()
        }
    }
}
