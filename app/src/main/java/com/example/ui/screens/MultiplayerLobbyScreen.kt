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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.firebase.MultiplayerPackCatalog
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
import com.example.ui.theme.avatarDrawableRes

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
    var copiedCodeBanner by remember { mutableStateOf(false) }
    var inviteQuery by remember { mutableStateOf("") }
    var selectedInviteTeam by remember { mutableStateOf("B") }
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current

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
    val activeDiff = room?.passage?.difficultyLevel ?: room?.difficultyLevel ?: config.difficultyLevel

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
                        text = "LV $activeDiff · $activeTopicTitle · Sticky 1-Clue",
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
                        // 1. Room Code Card
                        item(key = "mp_room_code_card", contentType = "mp_room_code") {
                            ClayCard(
                                topColor = ClayWhite,
                                bottomColor = ClayBlueContainer.copy(alpha = 0.5f),
                                lipColor = ClayBlueLip.copy(alpha = 0.35f),
                                cornerRadius = 24.dp,
                                lipHeight = 5.dp,
                                modifier = Modifier.testTag("mp_lobby_room_code_card")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        SectionKicker(text = "Room Code", accentColor = ClayBlue)
                                        Text(
                                            text = room.roomCode,
                                            fontFamily = FredokaFontFamily,
                                            fontSize = 30.sp,
                                            letterSpacing = 4.sp,
                                            color = ClayInk,
                                            modifier = Modifier.testTag("mp_lobby_room_code_text")
                                        )
                                        if (copiedCodeBanner) {
                                            Text(
                                                text = "Copied!",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = OnClayGreenContainer
                                            )
                                        }
                                    }
                                    Surface(
                                        onClick = {
                                            clipboardManager.setText(AnnotatedString(room.roomCode))
                                            copiedCodeBanner = true
                                        },
                                        shape = RoundedCornerShape(16.dp),
                                        color = ClayBlue,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("mp_lobby_copy_code_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentCopy,
                                                contentDescription = "Copy room code",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "Copy",
                                                fontFamily = FredokaFontFamily,
                                                fontSize = 14.sp,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        }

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
                                            LobbyPlayerRow(
                                                label = p?.let {
                                                    if (it.uid == myUid) "${it.displayName} (You)" else it.displayName
                                                } ?: "Open Team A slot",
                                                handle = p?.let { "@${it.username}" } ?: "Invite to Team A below",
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
                                                swapTestTag = p?.let { "mp_lobby_swap_${it.username}" }
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        SectionKicker(
                                            text = "Team B (${teamBPlayers.size}/2)",
                                            accentColor = ClayRed
                                        )
                                        repeat(2) { slotIdx ->
                                            val p = teamBPlayers.getOrNull(slotIdx)
                                            LobbyPlayerRow(
                                                label = p?.let {
                                                    if (it.uid == myUid) "${it.displayName} (You)" else it.displayName
                                                } ?: "Open Team B slot",
                                                handle = p?.let { "@${it.username}" } ?: "Invite to Team B below",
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
                                                swapTestTag = p?.let { "mp_lobby_swap_${it.username}" }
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
                                            label = opponent?.displayName ?: "Waiting for friend…",
                                            handle = opponent?.let { "@${it.username}" } ?: "Invite by @username below",
                                            avatarId = opponent?.avatarId,
                                            isHostBadge = opponent != null && room.hostUid == opponent.uid,
                                            isVerified = opponent?.passageHashVerified == true,
                                            isReady = opponent?.ready == true,
                                            isLoadingStage = isLoadingStage,
                                            isEmpty = opponent == null,
                                            teamAccent = ClayRed
                                        )
                                    }
                                }
                            }
                        }

                        // 4. Invite friend slot (host only while room isn't full)
                        if (isHost && players.size < room.requiredPlayers && room.status == MultiplayerRoomStatus.LOBBY) {
                            item(key = "mp_invite_card", contentType = "mp_invite") {
                                ClayCard(
                                    topColor = ClayWhite,
                                    bottomColor = ClayYellowContainer.copy(alpha = 0.45f),
                                    lipColor = ClayYellow.copy(alpha = 0.35f),
                                    cornerRadius = 24.dp,
                                    lipHeight = 5.dp,
                                    modifier = Modifier.testTag("mp_lobby_invite_card")
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        SectionKicker(
                                            text = if (room.isTvT) "Invite Friends (up to 3)" else "Invite a Friend",
                                            accentColor = ClayYellow
                                        )
                                        if (room.isTvT) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Slot:",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = ClayInk
                                                )
                                                listOf("A" to ClayBlue, "B" to ClayRed).forEach { (slot, accent) ->
                                                    val chosen = selectedInviteTeam == slot
                                                    Surface(
                                                        onClick = { selectedInviteTeam = slot },
                                                        shape = CircleShape,
                                                        color = if (chosen) accent else ClayWhite,
                                                        border = BorderStroke(1.dp, if (chosen) accent else ClayBorder),
                                                        modifier = Modifier
                                                            .heightIn(min = 48.dp)
                                                            .testTag("mp_lobby_invite_slot_$slot")
                                                    ) {
                                                        Box(
                                                            contentAlignment = Alignment.Center,
                                                            modifier = Modifier.padding(horizontal = 16.dp)
                                                        ) {
                                                            Text(
                                                                text = "Team $slot",
                                                                fontFamily = FredokaFontFamily,
                                                                fontSize = 13.5.sp,
                                                                color = if (chosen) Color.White else ClayInk
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedTextField(
                                                value = inviteQuery,
                                                onValueChange = { input ->
                                                    inviteQuery = input.lowercase()
                                                        .filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }
                                                        .take(20)
                                                    if (inviteQuery.isEmpty()) onClearFriendSearch()
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Rounded.PersonSearch,
                                                        contentDescription = null,
                                                        tint = ClayBlue
                                                    )
                                                },
                                                placeholder = { Text("Search @username") },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(
                                                    capitalization = KeyboardCapitalization.None,
                                                    imeAction = ImeAction.Search
                                                ),
                                                keyboardActions = KeyboardActions(onSearch = { onSearchFriends(inviteQuery) }),
                                                shape = RoundedCornerShape(16.dp),
                                                colors = OutlinedTextFieldDefaults.colors(
                                                    focusedBorderColor = ClayBlue,
                                                    unfocusedBorderColor = ClayBorder
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("mp_lobby_invite_input")
                                            )
                                            Surface(
                                                onClick = { onSearchFriends(inviteQuery) },
                                                shape = RoundedCornerShape(16.dp),
                                                color = ClayBlue,
                                                modifier = Modifier
                                                    .size(52.dp)
                                                    .testTag("mp_lobby_invite_search_button")
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    if (isSearchingFriends) {
                                                        CircularProgressIndicator(
                                                            color = Color.White,
                                                            strokeWidth = 2.dp,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    } else {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Search,
                                                            contentDescription = "Search friends to invite",
                                                            tint = Color.White
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (inviteFeedback != null) {
                                            Text(
                                                text = inviteFeedback,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = OnClayGreenContainer,
                                                modifier = Modifier.testTag("mp_lobby_invite_feedback")
                                            )
                                        }
                                        AnimatedVisibility(visible = friendSearchResults.isNotEmpty()) {
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                friendSearchResults.forEach { friend ->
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
                                                                Image(
                                                                    painter = painterResource(id = avatarDrawableRes(avatarOption.id)),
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
                                                                    text = "${friend.displayName} · ${friend.rankTier}",
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                    color = ClayMutedInk,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                            Surface(
                                                                onClick = {
                                                                    val slot = if (room.isTvT) selectedInviteTeam else "B"
                                                                    onInviteFriendToSlot(friend, slot)
                                                                },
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
                                                                        text = if (room.isTvT) "Team $selectedInviteTeam" else "Invite",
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

                        // 5. Match Config Card (LV 0–10 + Topic — single shared paragraph)
                        item(key = "mp_config_card", contentType = "mp_config") {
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
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    SectionKicker(
                                        text = if (isHost) "Match Setup (Host)" else "Match Settings",
                                        accentColor = ClayRed
                                    )

                                    if (isHost && room.status == MultiplayerRoomStatus.LOBBY) {
                                        // Difficulty LV 0..10 stepper
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column {
                                                Text(
                                                    text = "Difficulty Level",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = ClayInk
                                                )
                                                Text(
                                                    text = "LV ${config.difficultyLevel} (${MultiplayerSpec.MIN_DIFFICULTY_LEVEL}–${MultiplayerSpec.MAX_DIFFICULTY_LEVEL})",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = ClayMutedInk
                                                )
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                                        .testTag("mp_diff_minus")
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Remove,
                                                            contentDescription = "Decrease difficulty",
                                                            tint = ClayInk
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = "LV ${config.difficultyLevel}",
                                                    fontFamily = FredokaFontFamily,
                                                    fontSize = 17.sp,
                                                    color = ClayInk,
                                                    modifier = Modifier.width(52.dp),
                                                    textAlign = TextAlign.Center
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
                                                        .testTag("mp_diff_plus")
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Add,
                                                            contentDescription = "Increase difficulty",
                                                            tint = ClayInk
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        // Topic Pack picker
                                        Text(
                                            text = "Passage Topic Pack",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = ClayInk
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            MultiplayerPackCatalog.options.forEach { pack ->
                                                val selected = config.selectedPack.packId == pack.packId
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
                                                    color = if (selected) ClayBlueContainer else ClayWhite,
                                                    border = BorderStroke(
                                                        width = if (selected) 1.5.dp else 1.dp,
                                                        color = if (selected) ClayBlue else ClayBorder
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 48.dp)
                                                        .testTag("mp_pack_${pack.packId}")
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.SportsEsports,
                                                            contentDescription = null,
                                                            tint = if (selected) ClayBlue else ClayMutedInk,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = pack.title,
                                                                fontFamily = FredokaFontFamily,
                                                                fontSize = 14.5.sp,
                                                                color = ClayInk
                                                            )
                                                            Text(
                                                                text = pack.subtitle,
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = ClayMutedInk
                                                            )
                                                        }
                                                        if (selected) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.CheckCircle,
                                                                contentDescription = "Selected pack",
                                                                tint = ClayBlue,
                                                                modifier = Modifier.size(20.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        Text(
                                            text = "LV $activeDiff · $activeTopicTitle",
                                            fontFamily = FredokaFontFamily,
                                            fontSize = 16.sp,
                                            color = ClayInk
                                        )
                                        Text(
                                            text = if (isHost) {
                                                "Synchronizing identical single-paragraph passage & clues…"
                                            } else {
                                                "Single shared paragraph · Sticky 1-clue buzzer · SHA-256 verified"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ClayMutedInk
                                        )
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
                    shadowElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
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
                                                else -> "Waiting for Players (${players.size}/${room.requiredPlayers})"
                                            },
                                            fontFamily = FredokaFontFamily,
                                            fontSize = 16.sp,
                                            color = Color.White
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
    swapTestTag: String? = null
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isEmpty) ClaySoftTray else ClayWhite,
        border = BorderStroke(1.dp, if (isVerified) ClayGreen else ClayBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isEmpty || avatarId == null) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(ClayBorder.copy(alpha = 0.7f))
                        .border(1.5.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "?",
                        fontFamily = FredokaFontFamily,
                        fontSize = 17.sp,
                        color = ClayMutedInk
                    )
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
                    Image(
                        painter = painterResource(id = avatarDrawableRes(avatarOption.id)),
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
}
