package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.example.ui.components.formatIntegerUs
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueContainer
import com.example.ui.theme.ClayBlueLip
import com.example.ui.theme.ClayBlueTileLip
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
import com.example.ui.theme.OnClayBlueContainer
import com.example.ui.theme.OnClayGreenContainer
import com.example.ui.theme.OnClayRedContainer
import com.example.ui.theme.OnClayYellowContainer
import kotlinx.coroutines.delay

@Composable
internal fun ShopMonthlyCalendarCard(
    calendarState: MonthlyCalendarState,
    onClaimToday: () -> Unit,
    onMissedDayAdRecovery: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentDay = calendarState.currentDay.coerceIn(1, MonthlyCheckInSpec.CYCLE_LENGTH_DAYS)
    val todayReward = MonthlyCheckInSpec.rewardForDay(currentDay)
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

    val claimedFraction by animateFloatAsState(
        targetValue = (calendarState.claimedCount.toFloat() / MonthlyCheckInSpec.CYCLE_LENGTH_DAYS.toFloat())
            .coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 420),
        label = "monthly_calendar_progress"
    )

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
            // Header: kicker + Cycle/Day pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionKicker(
                    text = stringResource(R.string.shop_daily_kicker),
                    accentColor = ClayYellowLip
                )
                Surface(
                    shape = CircleShape,
                    color = if (canClaim) ClayGreenContainer else ClaySoftTray,
                    border = BorderStroke(
                        1.dp,
                        if (canClaim) ClayGreen.copy(alpha = 0.45f) else ClayBorder
                    )
                ) {
                    Text(
                        text = stringResource(
                            R.string.shop_daily_cycle_badge,
                            calendarState.cycleNumber,
                            currentDay,
                            MonthlyCheckInSpec.CYCLE_LENGTH_DAYS
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (canClaim) OnClayGreenContainer else ClayMutedInk,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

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
                    val rewardTitle = when {
                        canClaim && todayReward.diamonds > 0 ->
                            "Day $currentDay: +${formatIntegerUs(todayReward.coins)}c +${todayReward.diamonds} 💎"
                        canClaim ->
                            "Day $currentDay: +${formatIntegerUs(todayReward.coins)} Coins"
                        else ->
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

            // Day 30 Grand Prize Progress Bar
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ClayWhite.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, ClayBorder.copy(alpha = 0.85f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("shop_monthly_progress_bar")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = ClayYellowLip,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.shop_daily_progress_label),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = ClayInk
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = ClayBlueContainer,
                            border = BorderStroke(1.dp, ClayBlueTileLip)
                        ) {
                            Text(
                                text = stringResource(R.string.shop_daily_progress_reward),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = OnClayBlueContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(ClaySurfaceHigh)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(claimedFraction.coerceAtLeast(if (calendarState.claimedCount > 0) 0.04f else 0f))
                                .clip(CircleShape)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(ClayYellowTop, ClayYellow, ClayGreenTop)
                                    )
                                )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(
                                R.string.shop_daily_progress_count,
                                calendarState.claimedCount,
                                MonthlyCheckInSpec.CYCLE_LENGTH_DAYS
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = ClayMutedInk
                        )
                        Text(
                            text = "D7 · D14 · D21 · D30",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = ClayMutedInk
                        )
                    }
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
                                    CalendarDayState.TODAY -> onClaimToday
                                    CalendarDayState.MISSED_RECOVERABLE -> {
                                        { onMissedDayAdRecovery(dayReward.day) }
                                    }
                                    else -> null
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Compact Legend
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CalendarLegendDot(
                    color = ClayGreen,
                    label = stringResource(R.string.shop_daily_legend_claimed)
                )
                CalendarLegendDot(
                    color = ClayYellowLip,
                    label = stringResource(R.string.shop_daily_legend_today)
                )
                CalendarLegendDot(
                    color = ClayRed,
                    label = stringResource(R.string.shop_daily_legend_missed)
                )
                CalendarLegendDot(
                    color = ClayBlue,
                    label = stringResource(R.string.shop_daily_legend_bonus)
                )
            }

            if (calendarState.missedDays.isNotEmpty()) {
                Text(
                    text = stringResource(
                        R.string.shop_daily_missed_hint,
                        calendarState.missedDays.size
                    ),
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
                    if (canClaim) onClaimToday()
                },
                enabled = canClaim,
                topColor = ClayGreenTop,
                baseColor = ClayGreen,
                lipColor = ClayGreenLip,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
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
                    val claimLabel = when {
                        canClaim && todayReward.diamonds > 0 ->
                            "Claim Day $currentDay (+${formatIntegerUs(todayReward.coins)}c +${todayReward.diamonds} 💎)"
                        canClaim ->
                            "Claim Day $currentDay (+${formatIntegerUs(todayReward.coins)} Coins)"
                        else ->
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
    modifier: Modifier = Modifier
) {
    val isGrandDay = reward.day == MonthlyCheckInSpec.CYCLE_LENGTH_DAYS
    val hasDiamonds = reward.diamonds > 0

    val containerColor = when (state) {
        CalendarDayState.CLAIMED -> ClayGreenContainer
        CalendarDayState.TODAY -> ClayYellowContainer
        CalendarDayState.MISSED_RECOVERABLE -> ClayRedContainer
        CalendarDayState.UPCOMING -> when {
            isGrandDay || hasDiamonds -> ClayBlueContainer
            reward.isMilestone -> ClayYellowContainer.copy(alpha = 0.72f)
            else -> ClaySoftTray
        }
    }

    val borderColor = when (state) {
        CalendarDayState.CLAIMED -> ClayGreen.copy(alpha = 0.52f)
        CalendarDayState.TODAY -> ClayYellowLip
        CalendarDayState.MISSED_RECOVERABLE -> ClayRed.copy(alpha = 0.50f)
        CalendarDayState.UPCOMING -> when {
            isGrandDay -> ClayBlue
            hasDiamonds -> ClayBlueTileLip
            reward.isMilestone -> ClayYellowTileLip
            else -> ClayBorder
        }
    }

    val borderWidth = if (state == CalendarDayState.TODAY || isGrandDay) 1.75.dp else 1.dp

    val topTextColor = when (state) {
        CalendarDayState.CLAIMED -> OnClayGreenContainer
        CalendarDayState.TODAY -> OnClayYellowContainer
        CalendarDayState.MISSED_RECOVERABLE -> OnClayRedContainer
        CalendarDayState.UPCOMING -> when {
            isGrandDay || hasDiamonds -> OnClayBlueContainer
            reward.isMilestone -> OnClayYellowContainer
            else -> ClayMutedInk
        }
    }

    val statusDesc = when (state) {
        CalendarDayState.CLAIMED -> "claimed"
        CalendarDayState.TODAY -> "today, tap to claim ${reward.label}"
        CalendarDayState.MISSED_RECOVERABLE -> "missed, tap for ad recovery soon"
        CalendarDayState.UPCOMING -> "upcoming ${reward.label}"
    }

    val tileModifier = modifier
        .heightIn(min = 56.dp)
        .testTag("shop_calendar_day_${reward.day}")
        .semantics {
            contentDescription = "Day ${reward.day}, $statusDesc"
        }
        .let { base ->
            if (onClick != null) {
                base.clip(RoundedCornerShape(14.dp)).clickable(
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
        Box(modifier = Modifier.fillMaxWidth()) {
            // Subtle milestone corner indicator
            if (reward.isMilestone && state != CalendarDayState.CLAIMED) {
                Icon(
                    imageVector = if (hasDiamonds) Icons.Rounded.Diamond else Icons.Rounded.Star,
                    contentDescription = null,
                    tint = if (hasDiamonds) ClayBlue else ClayYellowLip,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-3).dp, y = 3.dp)
                        .size(9.dp)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "D${reward.day}",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    fontWeight = if (state == CalendarDayState.TODAY || reward.isMilestone) {
                        FontWeight.Bold
                    } else {
                        FontWeight.Medium
                    },
                    color = topTextColor,
                    maxLines = 1
                )

                when (state) {
                    CalendarDayState.CLAIMED -> {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(ClayGreen.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = ClayGreen,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    CalendarDayState.MISSED_RECOVERABLE -> {
                        Surface(
                            shape = CircleShape,
                            color = ClayRed.copy(alpha = 0.16f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = OnClayRedContainer,
                                    modifier = Modifier.size(10.dp)
                                )
                                Text(
                                    text = stringResource(R.string.shop_daily_ad_soon_tag),
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = OnClayRedContainer,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    CalendarDayState.TODAY,
                    CalendarDayState.UPCOMING -> {
                        Text(
                            text = if (hasDiamonds) "${reward.coins}c" else "${reward.coins}",
                            fontFamily = FredokaFontFamily,
                            fontSize = 11.5.sp,
                            lineHeight = 12.sp,
                            color = if (state == CalendarDayState.TODAY) OnClayYellowContainer else ClayInk,
                            maxLines = 1
                        )
                        if (hasDiamonds) {
                            Text(
                                text = "+${reward.diamonds}💎",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 10.sp,
                                color = OnClayBlueContainer,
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
private fun CalendarLegendDot(
    color: Color,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = ClayMutedInk,
            maxLines = 1
        )
    }
}
