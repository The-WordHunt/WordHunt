package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.remote.firebase.MultiplayerLiveHudState
import com.example.domain.engine.ClueHelperEngine
import com.example.domain.engine.VsAssistCostQuote
import com.example.domain.model.TargetWord
import com.example.domain.model.WordClueKind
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

/**
 * Sticky single-clue header for live PvP (`1v1`) and TvT (`2v2`) matches.
 *
 * Displays:
 * - Compact score row: Back/Forfeit, increasing `mm:ss` timer, Team A / You vs Team B / Rival scores, Settings gear.
 * - Single active clue card (`Clue X/Y`) with private **Hint** & **Clue Helper** chips (`Revealer` omitted/OFF).
 * - Animated **grace countdown banner** when either team locks the current clue first.
 */
@Composable
internal fun VsModeStickyClueHeader(
    hud: MultiplayerLiveHudState,
    activeTarget: TargetWord?,
    clueHelperRevealedIds: Set<String>,
    hasActiveHint: Boolean,
    hintQuote: VsAssistCostQuote?,
    clueQuote: VsAssistCostQuote?,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onUseHint: () -> Unit,
    onUseClueHelper: () -> Unit,
    modifier: Modifier = Modifier
) {
    val totalRounds = hud.totalRounds.coerceAtLeast(1)
    val displayRound = (hud.currentRoundIndex + 1).coerceIn(1, totalRounds)
    val isClueSolvedByHelper = activeTarget != null && activeTarget.id in clueHelperRevealedIds
    val canUseClueHelper = activeTarget != null &&
        !isClueSolvedByHelper &&
        activeTarget.clueKind != WordClueKind.DIRECT &&
        clueQuote?.allowed != false
    val canUseHint = activeTarget != null && !hasActiveHint && hintQuote?.allowed != false

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ClaySoftTray.copy(alpha = 0.94f))
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("game_mp_sticky_header"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Row 1: Back, live increasing timer + compact team scores, Settings
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = ClayWhite,
                border = BorderStroke(1.dp, ClayBorder),
                shadowElevation = 2.dp,
                modifier = Modifier.size(48.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("game_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Leave or forfeit match",
                        tint = ClayInk,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ClayWhite,
                border = BorderStroke(
                    1.2.dp,
                    if (hud.isTvT) ClayRed.copy(alpha = 0.45f) else ClayBlue.copy(alpha = 0.45f)
                ),
                shadowElevation = 3.dp,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("game_mp_live_hud")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = "Elapsed match time",
                            tint = ClayBlue,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = formatMatchElapsed(hud.elapsedMatchSeconds),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = FredokaFontFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = ClayInk,
                            modifier = Modifier.testTag("game_mp_elapsed_timer")
                        )
                        Text(
                            text = "·",
                            style = MaterialTheme.typography.labelMedium,
                            color = ClayMutedInk
                        )
                        val myLabel = if (hud.isTvT) "A ${hud.teamAScore}" else "You ${hud.myScore}"
                        val oppLabel = if (hud.isTvT) "B ${hud.teamBScore}" else "Rival ${hud.opponentScore}"
                        Text(
                            text = myLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (hud.isTvT && hud.myTeam != "A") ClayRed else ClayBlue,
                            maxLines = 1
                        )
                        Text(
                            text = "vs",
                            style = MaterialTheme.typography.labelSmall,
                            color = ClayMutedInk
                        )
                        Text(
                            text = oppLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (hud.isTvT && hud.myTeam == "B") ClayBlue else ClayRed,
                            maxLines = 1
                        )
                    }
                    if (hud.isTvT && hud.teammateStatus.isNotBlank()) {
                        Text(
                            text = hud.teammateStatus,
                            style = MaterialTheme.typography.labelSmall,
                            color = ClayMutedInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("game_mp_teammate_status")
                        )
                    } else if (!hud.isTvT) {
                        Text(
                            text = "LV ${hud.difficultyLevel} · ${hud.opponentName} · ${hud.myFound}/${hud.myTotal} locked",
                            style = MaterialTheme.typography.labelSmall,
                            color = ClayMutedInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = ClayWhite,
                border = BorderStroke(1.dp, ClayBorder),
                shadowElevation = 2.dp,
                modifier = Modifier.size(48.dp)
            ) {
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("game_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Match settings and font size",
                        tint = ClayInk,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // Row 2: Single Sticky Clue Card with private Hint & Clue Helper actions (no Revealer)
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = ClayWhite,
            border = BorderStroke(1.5.dp, ClayWhiteLip),
            shadowElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("game_mp_sticky_clue_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnimatedContent(
                    targetState = Triple(displayRound, activeTarget?.id.orEmpty(), isClueSolvedByHelper),
                    transitionSpec = {
                        (slideInHorizontally { it / 4 } + fadeIn()) togetherWith
                            (slideOutHorizontally { -it / 4 } + fadeOut())
                    },
                    label = "sticky_clue_transition",
                    modifier = Modifier.weight(1f)
                ) { (roundNum, _, solved) ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = ClayBlueContainer
                            ) {
                                Text(
                                    text = "CLUE $roundNum/$totalRounds",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = OnClayBlueContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                            if (activeTarget != null) {
                                Text(
                                    text = activeTarget.clueKind.name.replace('_', ' '),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ClayMutedInk,
                                    maxLines = 1
                                )
                            }
                        }
                        val clueText = when {
                            activeTarget == null -> "Preparing clue…"
                            solved -> ClueHelperEngine.buildSolvedClueText(activeTarget)
                            else -> activeTarget.clueDisplay
                        }
                        Text(
                            text = clueText,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FredokaFontFamily
                            ),
                            color = if (solved) ClayGreen else ClayInk,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("game_mp_sticky_clue_text")
                        )
                    }
                }

                // Private Hint chip (Free -> doubling Diamonds)
                VsCompactAssistPill(
                    icon = Icons.Rounded.Lightbulb,
                    badge = assistBadgeText(hintQuote, disabledLabel = if (hasActiveHint) "Active" else "—"),
                    containerColor = ClayYellowContainer,
                    contentColor = OnClayYellowContainer,
                    borderColor = ClayYellow.copy(alpha = 0.55f),
                    enabled = canUseHint,
                    onClick = onUseHint,
                    contentDesc = "Use private hint",
                    testTag = "vs_sticky_hint_button"
                )

                // Private Clue Helper chip (Free -> doubling Diamonds)
                VsCompactAssistPill(
                    icon = Icons.Rounded.Psychology,
                    badge = assistBadgeText(
                        clueQuote,
                        disabledLabel = when {
                            isClueSolvedByHelper -> "Done"
                            activeTarget?.clueKind == WordClueKind.DIRECT -> "Direct"
                            else -> "—"
                        }
                    ),
                    containerColor = ClayGreenContainer,
                    contentColor = OnClayGreenContainer,
                    borderColor = ClayGreen.copy(alpha = 0.55f),
                    enabled = canUseClueHelper,
                    onClick = onUseClueHelper,
                    contentDesc = "Use private clue helper",
                    testTag = "vs_sticky_clue_helper_button"
                )
            }
        }

        // Row 3: Animated Grace Countdown Banner
        AnimatedVisibility(
            visible = hud.graceSecondsRemaining > 0,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            val isStealChance = hud.graceForMyTeam
            val bannerBg = if (isStealChance) ClayRedContainer else ClayGreenContainer
            val bannerFg = if (isStealChance) OnClayRedContainer else OnClayGreenContainer
            val bannerBorder = if (isStealChance) ClayRed.copy(alpha = 0.6f) else ClayGreen.copy(alpha = 0.6f)
            val bannerText = if (isStealChance) {
                "Rival found! ${hud.graceSecondsRemaining}s left for a clean steal!"
            } else {
                "Found! Rival gets +${hud.graceSecondsRemaining}s bonus"
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = bannerBg,
                border = BorderStroke(1.2.dp, bannerBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("game_mp_grace_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = bannerFg,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = bannerText,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = bannerFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Optional reconnect indicator
        val someoneReconnecting = hud.opponentReconnecting || hud.teammateReconnecting
        AnimatedVisibility(visible = someoneReconnecting) {
            val reconnectLabel = when {
                hud.teammateReconnecting && hud.opponentReconnecting -> "Players Reconnecting…"
                hud.teammateReconnecting -> "Teammate Reconnecting…"
                else -> "Opponent Reconnecting…"
            }
            Surface(
                shape = CircleShape,
                color = ClayYellowContainer,
                border = BorderStroke(1.dp, ClayYellow.copy(alpha = 0.6f)),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .testTag("game_mp_reconnecting_badge")
            ) {
                Text(
                    text = reconnectLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = OnClayYellowContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun VsCompactAssistPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    badge: String,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    contentDesc: String,
    testTag: String
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        color = if (enabled) containerColor else ClaySoftTray,
        border = BorderStroke(1.dp, if (enabled) borderColor else ClayBorder),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .semantics { contentDescription = "$contentDesc ($badge)" }
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) contentColor else ClayMutedInk,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (enabled) contentColor else ClayMutedInk,
                maxLines = 1
            )
        }
    }
}

private fun assistBadgeText(quote: VsAssistCostQuote?, disabledLabel: String): String = when {
    quote == null || !quote.allowed -> disabledLabel
    quote.usesFreeAllowance || quote.diamondCost <= 0 -> "Free"
    else -> "${quote.diamondCost}💎"
}

private fun formatMatchElapsed(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
