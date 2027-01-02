package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.remote.firebase.MultiplayerConstants
import com.example.data.remote.firebase.MultiplayerInviteDoc
import com.example.data.remote.firebase.MultiplayerPackCatalog
import com.example.domain.model.AvatarCatalog
import com.example.domain.model.VsModeConstants
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.formatIntegerUs
import com.example.ui.theme.AvatarArtwork
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueContainer
import com.example.ui.theme.ClayBlueLip
import com.example.ui.theme.ClayBorder
import com.example.ui.theme.ClayGreen
import com.example.ui.theme.ClayGreenLip
import com.example.ui.theme.ClayGreenTop
import com.example.ui.theme.ClayInk
import com.example.ui.theme.ClayMutedInk
import com.example.ui.theme.ClayRed
import com.example.ui.theme.ClayRedContainer
import com.example.ui.theme.ClayRedLip
import com.example.ui.theme.ClaySoftTray
import com.example.ui.theme.ClayWhite
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.OnClayBlueContainer
import com.example.ui.theme.OnClayRedContainer

/**
 * Root-level in-app invite UI.
 * - Outside active gameplay (`isInGame = false`): shows a Claymorphism pop-up dialog detailing
 *   mode, inviter, word count, clue count, clue types, and topic.
 * - During active gameplay (`isInGame = true`): shows a compact non-blocking top banner so the
 *   player's puzzle taps are never interrupted.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GlobalMultiplayerInviteOverlay(
    invite: MultiplayerInviteDoc,
    isInGame: Boolean,
    isBusy: Boolean,
    onAccept: (MultiplayerInviteDoc) -> Unit,
    onDecline: (String) -> Unit,
    onDismissTemporarily: (String) -> Unit
) {
    val isTvT = invite.mode == MultiplayerConstants.MODE_TVT_2V2
    val accent = if (isTvT) ClayRed else ClayBlue
    val accentContainer = if (isTvT) ClayRedContainer else ClayBlueContainer
    val onAccentContainer = if (isTvT) OnClayRedContainer else OnClayBlueContainer
    val accentLip = if (isTvT) ClayRedLip else ClayBlueLip
    val topicTitle = MultiplayerPackCatalog.options
        .firstOrNull { it.packId == invite.topicId }?.title ?: invite.topicId
    val clueTypeSummary = VsModeConstants.formatClueTypesSummary(invite.clueTypes)
    val avatarOption = AvatarCatalog.fromId(invite.fromAvatarId)

    if (isInGame) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = ClayWhite,
                border = BorderStroke(1.5.dp, accent.copy(alpha = 0.55f)),
                shadowElevation = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .testTag("global_invite_game_banner")
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isTvT) Icons.Rounded.Groups else Icons.Rounded.SportsEsports,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "@${invite.fromUsername} invited you (${if (isTvT) "2v2" else "1v1"}) · ${formatIntegerUs(invite.wordCount)}w · ${invite.clueCount} clues",
                        style = MaterialTheme.typography.bodySmall,
                        color = ClayInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { onDismissTemporarily(invite.inviteId) },
                        modifier = Modifier.testTag("global_invite_banner_dismiss")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Hide invite banner",
                            tint = ClayMutedInk,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    } else {
        Dialog(onDismissRequest = { onDismissTemporarily(invite.inviteId) }) {
            ClayCard(
                topColor = ClayWhite,
                bottomColor = accentContainer.copy(alpha = 0.42f),
                lipColor = accentLip.copy(alpha = 0.30f),
                cornerRadius = 26.dp,
                lipHeight = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 380.dp)
                    .testTag("global_invite_popup_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = CircleShape,
                        color = accentContainer,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = if (isTvT) "2v2 INVITE · TEAM ${invite.teamSlot}" else "1v1 DUEL INVITE",
                            fontFamily = FredokaFontFamily,
                            fontSize = 11.5.sp,
                            color = onAccentContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color(avatarOption.bgTintHex))
                                .border(2.dp, accent.copy(alpha = 0.5f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            AvatarArtwork(
                                avatarId = avatarOption.id,
                                contentDescription = "${invite.fromUsername} avatar",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                            )
                        }
                        Column {
                            Text(
                                text = "@${invite.fromUsername}",
                                fontFamily = FredokaFontFamily,
                                fontSize = 19.sp,
                                color = ClayInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "invited you to play",
                                style = MaterialTheme.typography.bodySmall,
                                color = ClayMutedInk
                            )
                        }
                    }

                    // Match Details pills (Word count, Clue count, Clue types, Topic)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        InviteDetailPill(label = "WORDS", value = formatIntegerUs(invite.wordCount))
                        InviteDetailPill(label = "CLUES", value = "${invite.clueCount}")
                        InviteDetailPill(label = "TYPES", value = clueTypeSummary)
                        InviteDetailPill(label = "TOPIC", value = topicTitle)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ClayButton(
                            onClick = { onDecline(invite.inviteId) },
                            enabled = !isBusy,
                            topColor = ClayWhite,
                            baseColor = ClaySoftTray,
                            lipColor = ClayBorder,
                            contentColor = ClayRed,
                            cornerRadius = 18.dp,
                            lipHeight = 4.dp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("global_invite_decline_button")
                        ) {
                            Text(
                                text = "Decline",
                                fontFamily = FredokaFontFamily,
                                fontSize = 15.sp,
                                color = ClayRed,
                                maxLines = 1
                            )
                        }
                        ClayButton(
                            onClick = { onAccept(invite) },
                            enabled = !isBusy,
                            topColor = ClayGreenTop,
                            baseColor = ClayGreen,
                            lipColor = ClayGreenLip,
                            contentColor = Color.White,
                            cornerRadius = 18.dp,
                            lipHeight = 4.dp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("global_invite_accept_button")
                        ) {
                            Text(
                                text = "Accept",
                                fontFamily = FredokaFontFamily,
                                fontSize = 15.sp,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InviteDetailPill(
    label: String,
    value: String
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ClaySoftTray,
        border = BorderStroke(1.dp, ClayBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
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
                fontSize = 13.5.sp,
                color = ClayInk,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
