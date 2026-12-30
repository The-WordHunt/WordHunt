package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.data.remote.firebase.AuthUser
import com.example.domain.engine.RankBadgeInfo
import com.example.domain.model.AvatarCatalog
import com.example.ui.CloudSyncUiState
import com.example.ui.shouldShowSignedInProfile
import com.example.ui.components.EditorialDoubleRule
import com.example.ui.components.HeaderBackButton
import com.example.ui.components.NoOverscroll
import com.example.ui.components.verticalSpringBounce
import com.example.ui.theme.ClayBlueContainer
import com.example.ui.theme.ClayBlueLip
import com.example.ui.theme.ClayCanvas
import com.example.ui.theme.ClayGreenContainer
import com.example.ui.theme.ClayGreenLip
import com.example.ui.theme.ClayInk
import com.example.ui.theme.ClayYellowContainer
import com.example.ui.theme.ClayYellowLip
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.OnClayBlueContainer
import com.example.ui.theme.OnClayGreenContainer
import com.example.ui.theme.OnClayYellowContainer

@Composable
fun ProfileScreen(
    coins: Int,
    diamonds: Int,
    totalSolved: Int,
    clearedLevelsCount: Int,
    dailyStreak: Int,
    authUser: AuthUser?,
    displayName: String,
    avatarId: String,
    rankTier: String,
    rankBadgeInfo: RankBadgeInfo?,
    onlineWins: Int,
    onlineLosses: Int,
    onlineDraws: Int,
    cloudSyncState: CloudSyncUiState,
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onSyncNowClick: () -> Unit,
    onResolveConflict: (useCloud: Boolean) -> Unit,
    onClaimUsername: (rawUsername: String, onResult: (Result<String>) -> Unit) -> Unit,
    onUpdateOnlineProfile: (displayName: String, avatarId: String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val activeUsername = when (cloudSyncState) {
        is CloudSyncUiState.Synced -> cloudSyncState.username
        is CloudSyncUiState.Syncing -> cloudSyncState.username
        is CloudSyncUiState.Error -> cloudSyncState.username
        else -> ""
    }.trim()
    val showSignedInProfile = shouldShowSignedInProfile(
        hasAuthUser = authUser != null,
        cloudSyncState = cloudSyncState
    )

    val effectiveDisplayName = displayName.ifBlank {
        authUser?.displayName.orEmpty().ifBlank { "Reader" }
    }
    val effectiveAvatarId = AvatarCatalog.sanitizeId(avatarId)
    val effectiveRankTier = rankBadgeInfo?.tierName ?: AvatarCatalog.sanitizeRankTier(rankTier)
    val isSyncing = cloudSyncState is CloudSyncUiState.Syncing

    var showUsernameEditor by remember { mutableStateOf(false) }
    var showProfileEditor by remember { mutableStateOf(false) }

    if (showProfileEditor) {
        OnlineProfileEditorDialog(
            initialDisplayName = effectiveDisplayName,
            initialAvatarId = effectiveAvatarId,
            onDismiss = { showProfileEditor = false },
            onSave = { newName, newAvatarId ->
                showProfileEditor = false
                onUpdateOnlineProfile(newName, newAvatarId)
            }
        )
    }

    Scaffold(
        containerColor = ClayCanvas
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(1f)
                    .background(ClayCanvas)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HeaderBackButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("profile_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.profile_back_content_description),
                        tint = ClayInk,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Text(
                    text = stringResource(R.string.profile_title),
                    fontFamily = FredokaFontFamily,
                    fontSize = 24.sp,
                    color = ClayInk,
                    modifier = Modifier.weight(1f)
                )
            }

            EditorialDoubleRule(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .zIndex(1f)
                    .background(ClayCanvas)
                    .padding(horizontal = 18.dp)
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clipToBounds(),
                contentAlignment = Alignment.TopCenter
            ) {
                NoOverscroll {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                            .verticalSpringBounce()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (!showSignedInProfile || authUser == null) {
                            OnlineSignInCard(
                                cloudSyncState = cloudSyncState,
                                onSignInClick = onSignInClick
                            )
                            OnlineOfflineNoteCard(
                                clearedLevels = clearedLevelsCount,
                                totalSolved = totalSolved,
                                coins = coins,
                                diamonds = diamonds
                            )
                        } else {
                            if (cloudSyncState is CloudSyncUiState.Conflict) {
                                CloudConflictCard(
                                    conflict = cloudSyncState,
                                    onUseCloud = { onResolveConflict(true) },
                                    onKeepLocal = { onResolveConflict(false) }
                                )
                            }

                            OnlineProfileSyncCard(
                                authUser = authUser,
                                displayName = effectiveDisplayName,
                                avatarId = effectiveAvatarId,
                                rankTier = effectiveRankTier,
                                rankBadgeInfo = rankBadgeInfo,
                                wins = onlineWins,
                                losses = onlineLosses,
                                draws = onlineDraws,
                                activeUsername = activeUsername,
                                cloudSyncState = cloudSyncState,
                                isSyncing = isSyncing,
                                onSyncNowClick = onSyncNowClick,
                                onEditProfileClick = { showProfileEditor = true },
                                onEditUsernameClick = { showUsernameEditor = !showUsernameEditor },
                                onSignOutClick = {
                                    showUsernameEditor = false
                                    showProfileEditor = false
                                    onSignOutClick()
                                }
                            )

                            if (activeUsername.isBlank() || showUsernameEditor) {
                                UsernamePickerCard(
                                    currentUsername = activeUsername,
                                    isChangingExisting = activeUsername.isNotBlank(),
                                    onClaimUsername = { raw, onDone ->
                                        onClaimUsername(raw) { result ->
                                            if (result.isSuccess) {
                                                showUsernameEditor = false
                                            }
                                            onDone(result)
                                        }
                                    },
                                    onCancel = if (activeUsername.isNotBlank()) {
                                        { showUsernameEditor = false }
                                    } else {
                                        null
                                    }
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ClayStatTile(
                                    label = "DAILY STREAK",
                                    value = "${dailyStreak}d",
                                    topColor = ClayYellowContainer,
                                    bottomColor = ClayYellowContainer.copy(alpha = 0.72f),
                                    lipColor = ClayYellowLip.copy(alpha = 0.55f),
                                    valueColor = OnClayYellowContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                ClayStatTile(
                                    label = "SOLVED TOTAL",
                                    value = "$totalSolved",
                                    topColor = ClayBlueContainer,
                                    bottomColor = ClayBlueContainer.copy(alpha = 0.72f),
                                    lipColor = ClayBlueLip.copy(alpha = 0.45f),
                                    valueColor = OnClayBlueContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                ClayStatTile(
                                    label = "CLEARED",
                                    value = "$clearedLevelsCount",
                                    topColor = ClayGreenContainer,
                                    bottomColor = ClayGreenContainer.copy(alpha = 0.72f),
                                    lipColor = ClayGreenLip.copy(alpha = 0.45f),
                                    valueColor = OnClayGreenContainer,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
