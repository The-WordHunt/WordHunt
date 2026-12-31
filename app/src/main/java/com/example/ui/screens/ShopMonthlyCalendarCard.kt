package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.CalendarDayState
import com.example.domain.model.MonthlyCalendarState
import com.example.domain.model.MonthlyCheckInSpec
import com.example.domain.model.MonthlyDayReward
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.SectionKicker
import com.example.ui.theme.ClayBorder
import com.example.ui.theme.ClayCardBorder
import com.example.ui.theme.ClayGreen
import com.example.ui.theme.ClayGreenContainer
import com.example.ui.theme.ClayGreenLip
import com.example.ui.theme.ClayGreenTop
import com.example.ui.theme.ClayInk
import com.example.ui.theme.ClayMutedInk
import com.example.ui.theme.ClayRed
import com.example.ui.theme.ClayRedContainer
import com.example.ui.theme.ClaySoftTray
import com.example.ui.theme.ClaySurfaceHigh
import com.example.ui.theme.ClayWhite
import com.example.ui.theme.ClayYellow
import com.example.ui.theme.ClayYellowContainer
import com.example.ui.theme.ClayYellowLip
import com.example.ui.theme.ClayYellowTileBottom
import com.example.ui.theme.ClayYellowTileLip
import com.example.ui.theme.ClayYellowTop
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.OnClayGreenContainer
import com.example.ui.theme.OnClayRedContainer
import com.example.ui.theme.OnClayYellowContainer
import kotlinx.coroutines.delay

@Composable
internal fun ShopMonthlyCalendarCard(
    calendarState: MonthlyCalendarState,
    adRecoveryStatus: com.example.domain.model.MonthlyAdRecoveryStatus = com.example.domain.model.MonthlyAdRecoveryStatus(),
    onClaimToday: (originInWindow: Offset?) -> Unit,
    onMissedDayAdRecovery: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentDay = calendarState.currentDay.coerceIn(1, MonthlyCheckInSpec.CYCLE_LENGTH_DAYS)
    val canClaim = calendarState.canClaimToday

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(canClaim) {
        if (!canClaim) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(30_000L)
            }
        }
    }

    val msPerDay = MonthlyCheckInSpec.MS_PER_DAY
    val nextUtcMidnightMs = ((nowMs / msPerDay) + 1L) * msPerDay
    val remainingMs = (nextUtcMidnightMs - nowMs).coerceAtLeast(0L)
    val remainingHours = remainingMs / 3_600_000L
    val remainingMinutes = (remainingMs % 3_600_000L) / 60_000L
    var claimButtonCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var todayTileCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    ClayCard(
        topColor = ClayWhite,
        bottomColor = ClayYellowTileBottom,
        lipColor = ClayYellowTileLip,
        cornerRadius = 26.dp,
        lipHeight = 6.dp,
        modifier = modifier.testTag("shop_monthly_calendar_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header: kicker only
            SectionKicker(
                text = stringResource(R.string.shop_daily_kicker),
                accentColor = ClayYellowLip
            )

            // Today reward hero row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.verticalGradient(
                                if (canClaim) listOf(ClayYellowTop, ClayYellow)
                                else listOf(ClaySoftTray, ClaySurfaceHigh)
                            )
                        )
                        .border(1.dp, ClayCardBorder, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (canClaim) Icons.Rounded.CardGiftcard else Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = if (canClaim) OnClayYellowContainer else ClayMutedInk,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val rewardTitle = if (canClaim) {
                        "Day $currentDay"
                    } else {
                        "Day $currentDay Claimed"
                    }
                    Text(
                        text = rewardTitle,
                        fontFamily = FredokaFontFamily,
                        fontSize = 19.sp,
                        color = ClayInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (canClaim) {
                            stringResource(R.string.shop_daily_subtitle_ready)
                        } else {
                            stringResource(
                                R.string.shop_daily_subtitle_wait,
                                remainingHours,
                                remainingMinutes
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = ClayMutedInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 5 x 6 Monthly Grid (Days 1..30)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                val rows = calendarState.allDayRewards.chunked(5)
                rows.forEach { rowDays ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        rowDays.forEach { dayReward ->
                            val state = calendarState.dayState(dayReward.day)
                            MonthlyCalendarDayTile(
                                reward = dayReward,
                                state = state,
                                onClick = when (state) {
                                    CalendarDayState.TODAY -> {
                                        { onClaimToday(centerInWindowOf(todayTileCoords)) }
                                    }
                                    CalendarDayState.MISSED_RECOVERABLE -> {
                                        if (adRecoveryStatus.cycleRemaining > 0) {
                                            { onMissedDayAdRecovery(dayReward.day) }
                                        } else {
                                            null
                                        }
                                    }
                                    else -> null
                                },
                                cycleAdCapReached = adRecoveryStatus.cycleRemaining <= 0,
                                modifier = Modifier
                                    .weight(1f)
                                    .then(
                                        if (state == CalendarDayState.TODAY) {
                                            Modifier.onGloballyPositioned { todayTileCoords = it }
                                        } else {
                                            Modifier
                                        }
                                    )
                            )
                        }
                    }
                }
            }

            if (calendarState.missedDays.isNotEmpty()) {
                val hintText = when {
                    adRecoveryStatus.cycleRemaining <= 0 ->
                        stringResource(
                            R.string.shop_daily_missed_cycle_cap,
                            adRecoveryStatus.cycleUsed,
                            adRecoveryStatus.cycleCap
                        )
                    adRecoveryStatus.todayRemaining <= 0 ->
                        stringResource(
                            R.string.shop_daily_missed_daily_cap,
                            adRecoveryStatus.todayUsed,
                            adRecoveryStatus.dailyCap,
                            adRecoveryStatus.cycleUsed,
                            adRecoveryStatus.cycleCap
                        )
                    else ->
                        stringResource(
                            R.string.shop_daily_missed_hint,
                            calendarState.missedDays.size,
                            adRecoveryStatus.todayUsed,
                            adRecoveryStatus.dailyCap,
                            adRecoveryStatus.cycleUsed,
                            adRecoveryStatus.cycleCap
                        )
                }
                Text(
                    text = hintText,
                    style = MaterialTheme.typography.labelSmall,
                    color = OnClayRedContainer,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shop_monthly_missed_hint")
                )
            }

            // Primary Claim CTA
            ClayButton(
                onClick = {
                    if (canClaim) onClaimToday(centerInWindowOf(claimButtonCoords))
                },
                enabled = canClaim,
                topColor = ClayGreenTop,
                baseColor = ClayGreen,
                lipColor = ClayGreenLip,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .onGloballyPositioned { claimButtonCoords = it }
                    .testTag("shop_daily_claim_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (canClaim) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_clay_coin),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = ClayMutedInk,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    val claimLabel = if (canClaim) {
                        "Claim Day $currentDay"
                    } else {
                        stringResource(
                            R.string.shop_daily_claimed_button,
                            remainingHours,
                            remainingMinutes
                        )
                    }
                    Text(
                        text = claimLabel,
                        fontFamily = FredokaFontFamily,
                        fontSize = 15.5.sp,
                        color = if (canClaim) Color.White else ClayMutedInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthlyCalendarDayTile(
    reward: MonthlyDayReward,
    state: CalendarDayState,
    onClick: (() -> Unit)?,
    cycleAdCapReached: Boolean = false,
    modifier: Modifier = Modifier
) {
    val containerColor = when (state) {
        CalendarDayState.CLAIMED -> ClayGreenContainer
        CalendarDayState.TODAY -> ClayYellowContainer
        CalendarDayState.MISSED_RECOVERABLE -> ClayRedContainer
        CalendarDayState.UPCOMING -> ClaySoftTray
    }

    val borderColor = when (state) {
        CalendarDayState.CLAIMED -> ClayGreen.copy(alpha = 0.52f)
        CalendarDayState.TODAY -> ClayYellowLip
        CalendarDayState.MISSED_RECOVERABLE -> ClayRed.copy(alpha = 0.50f)
        CalendarDayState.UPCOMING -> ClayBorder
    }

    val borderWidth = if (state == CalendarDayState.TODAY) 1.75.dp else 1.dp

    val textColor = when (state) {
        CalendarDayState.CLAIMED -> OnClayGreenContainer
        CalendarDayState.TODAY -> OnClayYellowContainer
        CalendarDayState.MISSED_RECOVERABLE -> OnClayRedContainer
        CalendarDayState.UPCOMING -> ClayInk
    }

    val statusDesc = when (state) {
        CalendarDayState.CLAIMED -> "claimed"
        CalendarDayState.TODAY -> "today, tap to claim"
        CalendarDayState.MISSED_RECOVERABLE -> if (cycleAdCapReached) "missed, ad recovery cap reached" else "missed, tap to watch ad and recover"
        CalendarDayState.UPCOMING -> "upcoming"
    }

    val tileModifier = modifier
        .heightIn(min = 50.dp)
        .testTag("shop_calendar_day_${reward.day}")
        .semantics {
            contentDescription = "Day ${reward.day}, $statusDesc"
        }
        .let { base ->
            if (onClick != null) {
                base.clip(RoundedCornerShape(14.dp)).clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onClick
                )
            } else {
                base
            }
        }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(borderWidth, borderColor),
        shadowElevation = if (state == CalendarDayState.TODAY) 2.dp else 0.dp,
        modifier = tileModifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "${reward.day}",
                fontFamily = FredokaFontFamily,
                fontSize = 16.sp,
                lineHeight = 18.sp,
                fontWeight = if (state == CalendarDayState.TODAY) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 1
            )

            when (state) {
                CalendarDayState.CLAIMED -> {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = ClayGreen,
                        modifier = Modifier.size(13.dp)
                    )
                }

                CalendarDayState.MISSED_RECOVERABLE -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        if (!cycleAdCapReached) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = OnClayRedContainer,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                        Text(
                            text = if (cycleAdCapReached) "CAP" else stringResource(R.string.shop_daily_ad_soon_tag),
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (cycleAdCapReached) ClayMutedInk else OnClayRedContainer,
                            maxLines = 1
                        )
                    }
                }

                CalendarDayState.TODAY,
                CalendarDayState.UPCOMING -> Unit
            }
        }
    }
}

private fun centerInWindowOf(coords: LayoutCoordinates?): Offset? {
    val c = coords ?: return null
    if (!c.isAttached) return null
    val pos = c.positionInWindow()
    return Offset(
        x = pos.x + c.size.width * 0.5f,
        y = pos.y + c.size.height * 0.5f
    )
}
