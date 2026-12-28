package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.firebase.MultiplayerMatchResultSummary
import com.example.data.remote.firebase.MultiplayerPlayerResultCard
import com.example.data.remote.firebase.MultiplayerRoundDoc
import com.example.domain.model.AvatarCatalog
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
import java.util.Locale

@Composable
fun MultiplayerResultScreen(
    summary: MultiplayerMatchResultSummary?,
    onRematch: () -> Unit,
    onBackToOnline: () -> Unit
) {
    BackHandler { onBackToOnline() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ClayCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        if (summary == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = ClayBlue)
                    Text("Calculating match results…", color = ClayMutedInk)
                }
            }
            return@Box
        }

        val bannerContainer = when {
            summary.waitingForOpponent -> ClayBlueContainer
            summary.isDraw -> ClayYellowContainer
            summary.iWon -> ClayGreenContainer
            else -> ClayRedContainer
        }
        val bannerInk = when {
            summary.waitingForOpponent -> OnClayBlueContainer
            summary.isDraw -> OnClayYellowContainer
            summary.iWon -> OnClayGreenContainer
            else -> OnClayRedContainer
        }

        NoOverscroll {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .align(Alignment.TopCenter)
                    .verticalSpringBounce(),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "mp_result_hero", contentType = "mp_result_hero") {
                    ClayCard(
                        topColor = ClayWhite,
                        bottomColor = bannerContainer.copy(alpha = 0.7f),
                        lipColor = bannerInk.copy(alpha = 0.25f),
                        cornerRadius = 28.dp,
                        lipHeight = 6.dp,
                        modifier = Modifier.testTag("mp_result_hero_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = when {
                                    summary.waitingForOpponent -> Icons.Rounded.HourglassTop
                                    summary.isDraw -> Icons.Rounded.Handshake
                                    else -> Icons.Rounded.EmojiEvents
                                },
                                contentDescription = "Match outcome icon",
                                tint = bannerInk,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = summary.winnerLabel,
                                fontFamily = FredokaFontFamily,
                                fontSize = 28.sp,
                                color = ClayInk,
                                textAlign = TextAlign.Center
                            )
                            val modeTag = if (summary.isTvT) "2v2 TvT" else "1v1 PvP"
                            Text(
                                text = "$modeTag · LV ${summary.difficultyLevel} · Room ${summary.roomCode}",
                                style = MaterialTheme.typography.bodySmall,
                                color = ClayMutedInk
                            )
                            if (summary.tieBreakReason.isNotBlank() && !summary.waitingForOpponent) {
                                Surface(
                                    shape = CircleShape,
                                    color = ClayWhite,
                                    border = BorderStroke(1.dp, ClayBorder)
                                ) {
                                    Text(
                                        text = summary.tieBreakReason,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ClayInk,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }
                            }
                            if (!summary.waitingForOpponent && summary.iWon) {
                                val gotReward = summary.winnerCoinsAwarded > 0 || summary.winnerDiamondsAwarded > 0
                                Surface(
                                    shape = CircleShape,
                                    color = if (gotReward) ClayYellowContainer else ClaySoftTray,
                                    border = BorderStroke(
                                        1.dp,
                                        if (gotReward) ClayYellow.copy(alpha = 0.55f) else ClayBorder
                                    ),
                                    modifier = Modifier.testTag("mp_result_reward_pill")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (gotReward) {
                                            if (summary.winnerCoinsAwarded > 0) {
                                                Icon(
                                                    imageVector = Icons.Rounded.MonetizationOn,
                                                    contentDescription = "Coins earned",
                                                    tint = OnClayYellowContainer,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = "+${summary.winnerCoinsAwarded}c",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = OnClayYellowContainer
                                                )
                                            }
                                            if (summary.winnerDiamondsAwarded > 0) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Diamond,
                                                    contentDescription = "Diamonds earned",
                                                    tint = ClayBlue,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                                Text(
                                                    text = "+${summary.winnerDiamondsAwarded}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = OnClayBlueContainer
                                                )
                                            }
                                        } else {
                                            Text(
                                                text = "Daily reward cap reached",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = ClayMutedInk
                                            )
                                        }
                                    }
                                }
                                if (gotReward) {
                                    Text(
                                        text = "${summary.dailyRewardsRemaining} rewarded win(s) left today",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ClayMutedInk
                                    )
                                }
                            } else if (!summary.waitingForOpponent && summary.isDraw) {
                                Surface(
                                    shape = CircleShape,
                                    color = ClayYellowContainer.copy(alpha = 0.8f),
                                    border = BorderStroke(1.dp, ClayYellow.copy(alpha = 0.45f)),
                                    modifier = Modifier.testTag("mp_result_draw_pill")
                                ) {
                                    Text(
                                        text = "Friendly Draw · No coins lost",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = OnClayYellowContainer,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (summary.isTvT) {
                    item(key = "mp_result_tvt_teams", contentType = "mp_result_teams") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            summary.teamASummary?.let { teamA ->
                                TeamSummaryCard(
                                    label = "Team A",
                                    totalPoints = teamA.totalPoints,
                                    accuracyPct = teamA.combinedAccuracyPct,
                                    hintsUsed = teamA.combinedHintsUsed,
                                    accentColor = ClayBlue,
                                    containerColor = ClayBlueContainer,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("mp_result_team_a_card")
                                )
                            }
                            summary.teamBSummary?.let { teamB ->
                                TeamSummaryCard(
                                    label = "Team B",
                                    totalPoints = teamB.totalPoints,
                                    accuracyPct = teamB.combinedAccuracyPct,
                                    hintsUsed = teamB.combinedHintsUsed,
                                    accentColor = ClayRed,
                                    containerColor = ClayRedContainer,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("mp_result_team_b_card")
                                )
                            }
                        }
                    }

                    item(key = "mp_result_tvt_players_a", contentType = "mp_result_players") {
                        TeamPlayersGroupCard(
                            title = "Team A Players",
                            players = summary.teamAPlayers,
                            accentColor = ClayBlue,
                            modifier = Modifier.testTag("mp_result_team_a_players")
                        )
                    }

                    item(key = "mp_result_tvt_players_b", contentType = "mp_result_players") {
                        TeamPlayersGroupCard(
                            title = "Team B Players",
                            players = summary.teamBPlayers,
                            accentColor = ClayRed,
                            modifier = Modifier.testTag("mp_result_team_b_players")
                        )
                    }
                } else {
                    item(key = "mp_result_comparison", contentType = "mp_result_comparison") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PlayerBreakdownCard(
                                card = summary.me,
                                accentColor = ClayBlue,
                                modifier = Modifier.weight(1f)
                            )
                            summary.opponent?.let { opp ->
                                PlayerBreakdownCard(
                                    card = opp,
                                    accentColor = ClayRed,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // Per-clue round breakdown table
                if (summary.roundBreakdown.isNotEmpty()) {
                    item(key = "mp_result_round_breakdown", contentType = "mp_result_rounds") {
                        RoundBreakdownCard(
                            rounds = summary.roundBreakdown,
                            teamALabel = if (summary.isTvT) "A" else if (summary.me.team == "A") "You" else "Rival",
                            teamBLabel = if (summary.isTvT) "B" else if (summary.me.team == "B") "You" else "Rival",
                            modifier = Modifier.testTag("mp_result_round_breakdown_card")
                        )
                    }
                }

                item(key = "mp_result_actions", contentType = "mp_result_actions") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ClayButton(
                            onClick = onRematch,
                            topColor = ClayGreenTop,
                            baseColor = ClayGreen,
                            lipColor = ClayGreenLip,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mp_result_rematch_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Replay,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (summary.isTvT) "New 2v2 Match" else "Rematch",
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 16.sp,
                                    color = Color.White
                                )
                            }
                        }

                        ClayButton(
                            onClick = onBackToOnline,
                            topColor = ClayBlueTop,
                            baseColor = ClayBlue,
                            lipColor = ClayBlueLip,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mp_result_back_online_button")
                        ) {
                            Text(
                                text = "Back to Online",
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
}

@Composable
private fun RoundBreakdownCard(
    rounds: List<MultiplayerRoundDoc>,
    teamALabel: String,
    teamBLabel: String,
    modifier: Modifier = Modifier
) {
    ClayCard(
        topColor = ClayWhite,
        bottomColor = ClaySoftTray,
        lipColor = ClayWhiteLip,
        cornerRadius = 22.dp,
        lipHeight = 4.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SectionKicker(text = "Clue-by-Clue Breakdown", accentColor = ClayBlue)
            // Table header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Clue",
                    style = MaterialTheme.typography.labelSmall,
                    color = ClayMutedInk,
                    modifier = Modifier.weight(0.9f)
                )
                Text(
                    text = "1st",
                    style = MaterialTheme.typography.labelSmall,
                    color = ClayMutedInk,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(0.9f)
                )
                Text(
                    text = teamALabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = ClayBlue,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1.3f)
                )
                Text(
                    text = teamBLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = ClayRed,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1.3f)
                )
                Text(
                    text = "Grace",
                    style = MaterialTheme.typography.labelSmall,
                    color = ClayMutedInk,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
            }
            HorizontalDivider(thickness = 1.dp, color = ClayBorder.copy(alpha = 0.65f))
            rounds.sortedBy { it.roundIndex }.forEachIndexed { idx, round ->
                val firstTeam = when {
                    round.teamAClaimedAtMs != null && round.teamBClaimedAtMs != null ->
                        if (round.teamAClaimedAtMs <= round.teamBClaimedAtMs) "A" else "B"
                    round.teamALocked -> "A"
                    round.teamBLocked -> "B"
                    else -> null
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "#${round.roundIndex + 1}",
                        fontFamily = FredokaFontFamily,
                        fontSize = 13.5.sp,
                        color = ClayInk,
                        modifier = Modifier.weight(0.9f)
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.weight(0.9f)
                    ) {
                        when (firstTeam) {
                            "A" -> Surface(shape = CircleShape, color = ClayBlueContainer) {
                                Text(
                                    text = "A",
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 11.sp,
                                    color = OnClayBlueContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                            "B" -> Surface(shape = CircleShape, color = ClayRedContainer) {
                                Text(
                                    text = "B",
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 11.sp,
                                    color = OnClayRedContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                            else -> Text(
                                text = "—",
                                style = MaterialTheme.typography.labelSmall,
                                color = ClayMutedInk
                            )
                        }
                    }
                    Text(
                        text = buildString {
                            append("+${round.teamAPoints}")
                            if (round.teamAWrongTaps > 0) append(" (${round.teamAWrongTaps}x)")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = ClayInk,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.weight(1.3f)
                    )
                    Text(
                        text = buildString {
                            append("+${round.teamBPoints}")
                            if (round.teamBWrongTaps > 0) append(" (${round.teamBWrongTaps}x)")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = ClayInk,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.weight(1.3f)
                    )
                    Text(
                        text = if (round.graceSecondsGranted > 0) "+${round.graceSecondsGranted}s" else "—",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (round.graceSecondsGranted > 5) OnClayYellowContainer else ClayMutedInk,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (idx < rounds.lastIndex) {
                    HorizontalDivider(thickness = 0.5.dp, color = ClayBorder.copy(alpha = 0.4f))
                }
            }
        }
    }
}

@Composable
private fun TeamSummaryCard(
    label: String,
    totalPoints: Int,
    accuracyPct: Int,
    hintsUsed: Int,
    accentColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    ClayCard(
        topColor = ClayWhite,
        bottomColor = containerColor.copy(alpha = 0.55f),
        lipColor = accentColor.copy(alpha = 0.3f),
        cornerRadius = 22.dp,
        lipHeight = 4.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SectionKicker(text = label, accentColor = accentColor)
            Text(
                text = "$totalPoints pts",
                fontFamily = FredokaFontFamily,
                fontSize = 24.sp,
                color = accentColor
            )
            BreakdownRow("Accuracy", "$accuracyPct%")
            BreakdownRow("Assists", "$hintsUsed")
        }
    }
}

@Composable
private fun TeamPlayersGroupCard(
    title: String,
    players: List<MultiplayerPlayerResultCard>,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    ClayCard(
        topColor = ClayWhite,
        bottomColor = ClaySoftTray,
        lipColor = accentColor.copy(alpha = 0.25f),
        cornerRadius = 22.dp,
        lipHeight = 4.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionKicker(text = title, accentColor = accentColor)
            players.forEachIndexed { idx, card ->
                val mins = card.elapsedSeconds / 60
                val secs = card.elapsedSeconds % 60
                val timeText = String.format(Locale.US, "%d:%02d", mins, secs)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                            ResultAvatarBadge(
                                avatarId = card.avatarId,
                                contentDescription = "${card.displayName} avatar",
                                size = 34.dp
                            )
                            Text(
                                text = (if (card.username.isNotBlank()) "@${card.username}" else card.displayName) +
                                    if (card.isMe) " (You)" else "",
                                fontFamily = FredokaFontFamily,
                                fontSize = 15.sp,
                                color = ClayInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (card.forfeited) {
                                Surface(shape = RoundedCornerShape(8.dp), color = ClayRedContainer) {
                                    Text(
                                        text = "Forfeited",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = OnClayRedContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = "${card.breakdown.finalPoints} pts",
                            fontFamily = FredokaFontFamily,
                            fontSize = 17.sp,
                            color = accentColor
                        )
                    }
                    Text(
                        text = "${card.foundWords}/${card.totalWords} clues · ${card.accuracyPct}% acc · ${card.hintsUsed} assists · $timeText",
                        style = MaterialTheme.typography.bodySmall,
                        color = ClayMutedInk
                    )
                }
                if (idx < players.lastIndex) {
                    HorizontalDivider(thickness = 1.dp, color = ClayBorder.copy(alpha = 0.55f))
                }
            }
        }
    }
}

@Composable
private fun PlayerBreakdownCard(
    card: MultiplayerPlayerResultCard,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val mins = card.elapsedSeconds / 60
    val secs = card.elapsedSeconds % 60
    val timeText = String.format(Locale.US, "%d:%02d", mins, secs)

    ClayCard(
        topColor = ClayWhite,
        bottomColor = ClaySoftTray,
        lipColor = accentColor.copy(alpha = 0.25f),
        cornerRadius = 22.dp,
        lipHeight = 4.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SectionKicker(
                text = if (card.isMe) "You" else "Rival",
                accentColor = accentColor
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ResultAvatarBadge(
                    avatarId = card.avatarId,
                    contentDescription = "${card.displayName} avatar",
                    size = 36.dp
                )
                Text(
                    text = if (card.username.isNotBlank()) "@${card.username}" else card.displayName,
                    fontFamily = FredokaFontFamily,
                    fontSize = 14.5.sp,
                    color = ClayInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = "${card.breakdown.finalPoints} pts",
                fontFamily = FredokaFontFamily,
                fontSize = 24.sp,
                color = accentColor
            )
            if (card.forfeited) {
                Surface(shape = RoundedCornerShape(8.dp), color = ClayRedContainer) {
                    Text(
                        text = "Forfeited",
                        style = MaterialTheme.typography.labelSmall,
                        color = OnClayRedContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            HorizontalDivider(thickness = 1.dp, color = ClayBorder.copy(alpha = 0.6f))
            BreakdownRow("Found", "${card.foundWords}/${card.totalWords}")
            BreakdownRow("Accuracy", "${card.accuracyPct}%")
            BreakdownRow("Assists", "${card.hintsUsed}")
            BreakdownRow("Time", timeText)
        }
    }
}

@Composable
private fun ResultAvatarBadge(
    avatarId: String,
    contentDescription: String,
    size: Dp
) {
    val option = AvatarCatalog.fromId(avatarId)
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(option.bgTintHex))
            .border(1.5.dp, Color(option.accentHex).copy(alpha = 0.45f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = avatarDrawableRes(option.id)),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size - 4.dp)
                .clip(CircleShape)
        )
    }
}

@Composable
private fun BreakdownRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = ClayMutedInk
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = ClayInk
        )
    }
}
