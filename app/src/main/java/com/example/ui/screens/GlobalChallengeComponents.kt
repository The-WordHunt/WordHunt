package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.firebase.GlobalLeaderboardEntry
import com.example.ui.GlobalLeaderboardUiState
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueContainer
import com.example.ui.theme.ClayBorder
import com.example.ui.theme.ClayGreen
import com.example.ui.theme.ClayGreenContainer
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
import java.util.Locale

@Composable
internal fun GlobalMetaChip(
    text: String,
    bgColor: Color,
    inkColor: Color
) {
    Surface(
        shape = CircleShape,
        color = bgColor,
        border = BorderStroke(1.dp, inkColor.copy(alpha = 0.25f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = inkColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
internal fun AttemptPill(
    label: String,
    state: String,
    modifier: Modifier = Modifier
) {
    val bgColor = when (state) {
        "next" -> ClayBlueContainer
        "used" -> ClaySoftTray
        else -> ClayWhite
    }
    val inkColor = when (state) {
        "next" -> OnClayBlueContainer
        "used" -> ClayMutedInk
        else -> ClayInk
    }
    val borderColor = when (state) {
        "next" -> ClayBlue.copy(alpha = 0.55f)
        "used" -> ClayBorder
        else -> ClayBorder
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
    ) {
        Text(
            text = if (state == "used") "✓ $label" else label,
            style = MaterialTheme.typography.labelSmall,
            color = inkColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
        )
    }
}

@Composable
internal fun GlobalLeaderboardCard(
    isSignedIn: Boolean,
    currentUid: String?,
    utcDateKey: String,
    state: GlobalLeaderboardUiState,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    onRefresh: () -> Unit,
    onExpandToTop50: () -> Unit,
    onSignInClick: () -> Unit
) {
    val activeLimit = when (state) {
        is GlobalLeaderboardUiState.Loaded -> state.loadedLimit
        is GlobalLeaderboardUiState.Loading -> state.requestedLimit
        else -> 20
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("global_leaderboard_card")
    ) {
        ClayButton(
            onClick = onToggleExpanded,
            topColor = ClayWhite,
            baseColor = ClaySoftTray,
            lipColor = ClayBorder,
            contentColor = ClayBlue,
            cornerRadius = 22.dp,
            lipHeight = 5.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("global_leaderboard_toggle_button")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.EmojiEvents,
                    contentDescription = "Daily Leaderboard trophy",
                    tint = ClayYellow,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (utcDateKey.isNotBlank()) "DAILY TOP $activeLimit · $utcDateKey" else "DAILY TOP $activeLimit",
                    fontFamily = FredokaFontFamily,
                    fontSize = 14.sp,
                    letterSpacing = 0.5.sp,
                    color = ClayBlue,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically(
                animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                expandFrom = Alignment.Top
            ) + fadeIn(tween(durationMillis = 160)),
            exit = shrinkVertically(
                animationSpec = tween(durationMillis = 160, easing = FastOutLinearInEasing),
                shrinkTowards = Alignment.Top
            ) + fadeOut(tween(durationMillis = 140, easing = FastOutLinearInEasing))
        ) {
            ClayCard(
                topColor = ClayWhite,
                bottomColor = ClaySoftTray.copy(alpha = 0.85f),
                lipColor = ClayWhiteLip,
                cornerRadius = 22.dp,
                lipHeight = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isSignedIn) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Today's Standings",
                                style = MaterialTheme.typography.labelLarge,
                                color = ClayMutedInk
                            )
                            IconButton(
                                onClick = onRefresh,
                                modifier = Modifier.testTag("global_leaderboard_refresh_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh daily leaderboard",
                                    tint = ClayBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    when {
                        !isSignedIn -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                            Text(
                                text = "Sign in with Google to view today's Daily Leaderboard and submit your run.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ClayMutedInk,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            TextButton(
                                onClick = onSignInClick,
                                modifier = Modifier.testTag("global_leaderboard_signin_button")
                            ) {
                                Text("Sign In", color = ClayBlue)
                            }
                        }
                    }
                    state is GlobalLeaderboardUiState.Loading -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = ClayBlue,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Loading today's Top ${state.requestedLimit}...",
                                style = MaterialTheme.typography.bodySmall,
                                color = ClayMutedInk
                            )
                        }
                    }
                    state is GlobalLeaderboardUiState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ClayRedContainer,
                            border = BorderStroke(1.dp, ClayRed.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudOff,
                                    contentDescription = "Leaderboard error",
                                    tint = OnClayRedContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OnClayRedContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onRefresh) {
                                    Text("Retry", color = OnClayRedContainer)
                                }
                            }
                        }
                    }
                    state is GlobalLeaderboardUiState.Loaded -> {
                        if (state.entries.isEmpty()) {
                            Text(
                                text = "No entries yet today. Finish today's Daily Challenge to claim #1!",
                                style = MaterialTheme.typography.bodySmall,
                                color = ClayMutedInk,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        } else {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                state.entries.forEachIndexed { index, entry ->
                                    val isMe = currentUid != null && entry.uid == currentUid
                                    GlobalLeaderboardRow(
                                        rankLabel = "#${index + 1}",
                                        entry = entry,
                                        isCurrentUser = isMe
                                    )
                                }
                                if (state.myEntry != null && state.myRank == null) {
                                    HorizontalDivider(
                                        color = ClayBorder,
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    )
                                    Text(
                                        text = "Your Entry (Outside Top ${state.loadedLimit})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ClayMutedInk
                                    )
                                    GlobalLeaderboardRow(
                                        rankLabel = "You",
                                        entry = state.myEntry,
                                        isCurrentUser = true
                                    )
                                }
                                if (state.canExpandToTop50) {
                                    TextButton(
                                        onClick = onExpandToTop50,
                                        modifier = Modifier
                                            .align(Alignment.CenterHorizontally)
                                            .testTag("global_leaderboard_show_top50_button")
                                    ) {
                                        Text("Show Top 50", color = ClayBlue)
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        Text(
                            text = "Tap refresh to load today's leaderboard.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ClayMutedInk
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun GlobalLeaderboardRow(
    rankLabel: String,
    entry: GlobalLeaderboardEntry,
    isCurrentUser: Boolean
) {
    val bgColor = when {
        isCurrentUser -> ClayGreenContainer.copy(alpha = 0.72f)
        rankLabel == "#1" -> ClayYellowContainer.copy(alpha = 0.78f)
        else -> ClayWhite
    }
    val borderColor = when {
        isCurrentUser -> ClayGreen.copy(alpha = 0.5f)
        rankLabel == "#1" -> ClayYellow.copy(alpha = 0.6f)
        else -> ClayBorder
    }
    val rankInk = when {
        isCurrentUser -> OnClayGreenContainer
        rankLabel == "#1" -> OnClayYellowContainer
        else -> ClayInk
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = rankLabel,
                fontFamily = FredokaFontFamily,
                fontSize = 13.5.sp,
                color = rankInk,
                modifier = Modifier.width(34.dp),
                maxLines = 1
            )
            OnlineAvatarBadge(
                avatarId = entry.avatarId,
                contentDescription = "${entry.displayName} avatar",
                size = 32.dp
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = if (isCurrentUser) "${entry.displayName} (You)" else entry.displayName,
                        fontFamily = FredokaFontFamily,
                        fontSize = 13.5.sp,
                        color = ClayInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = CircleShape,
                        color = ClayYellowContainer
                    ) {
                        Text(
                            text = entry.rankTier,
                            style = MaterialTheme.typography.labelSmall,
                            color = OnClayYellowContainer,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
                Text(
                    text = "@${entry.username} · ${entry.accuracyPct}% · ${formatLeaderboardTime(entry.elapsedSeconds)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ClayMutedInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "${entry.score}",
                fontFamily = FredokaFontFamily,
                fontSize = 14.sp,
                color = ClayBlue,
                maxLines = 1
            )
        }
    }
}

private fun formatLeaderboardTime(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
