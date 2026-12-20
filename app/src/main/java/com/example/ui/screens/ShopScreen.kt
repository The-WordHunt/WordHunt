package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.EconomyGuardrails
import com.example.domain.model.HuntCoinEconomy
import com.example.domain.model.LevelSpec
import com.example.domain.model.ReadingPreferences
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.CollectibleGadgetVaultCard
import com.example.ui.components.CollectibleResourcesRow
import com.example.ui.components.EconomyStageBannerCard
import com.example.ui.components.EditorialDoubleRule
import com.example.ui.components.HeaderBackButton
import com.example.ui.components.MultiplayerFairPlayRulesCard
import com.example.ui.components.SeasonalEditionVaultCard
import com.example.ui.components.SectionKicker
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
import com.example.ui.theme.ClaySoftTray
import com.example.ui.theme.ClaySubtleInk
import com.example.ui.theme.ClayWhite
import com.example.ui.theme.ClayWhiteLip
import com.example.ui.theme.ClayYellow
import com.example.ui.theme.ClayYellowContainer
import com.example.ui.theme.ClayYellowLip
import com.example.ui.theme.ClayYellowTop
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.OnClayBlueContainer
import com.example.ui.theme.OnClayGreenContainer
import com.example.ui.theme.OnClayYellowContainer
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale

private val DiamondPackCounts = listOf(1)

@Composable
fun ShopScreen(
    preferences: ReadingPreferences,
    feedbackMessage: String?,
    onBack: () -> Unit,
    onClaimDailyCoins: () -> Unit,
    onUnlockNextBatch: () -> Unit,
    onBuyDiamonds: (Int) -> Unit,
    onDismissFeedback: () -> Unit
) {
    BackHandler(onBack = onBack)

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedbackMessage) {
        if (!feedbackMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(
                message = feedbackMessage,
                duration = SnackbarDuration.Short
            )
            onDismissFeedback()
        }
    }

    // Lightweight countdown ticker so the 24-hour daily reward refreshes live while Shop is open.
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(preferences.lastDailyCoinsClaimMs) {
        nowMs = System.currentTimeMillis()
        while (HuntCoinEconomy.remainingDailyClaimCooldownMs(preferences.lastDailyCoinsClaimMs, nowMs) > 0L) {
            delay(30_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val remainingCooldownMs = HuntCoinEconomy.remainingDailyClaimCooldownMs(
        lastClaimMs = preferences.lastDailyCoinsClaimMs,
        nowMs = nowMs
    )
    val canClaimDaily = remainingCooldownMs == 0L
    val remainingTotalMinutes = ((remainingCooldownMs + 59_999L) / 60_000L).coerceAtLeast(1L)
    val remainingHours = remainingTotalMinutes / 60L
    val remainingMinutes = remainingTotalMinutes % 60L
    val allBatchesUnlocked = preferences.visibleCampaignLevelEnd >= LevelSpec.MAX_CAMPAIGN_LEVEL
    val nextCheckInDay = HuntCoinEconomy.nextCheckInDay(
        previousStreakDay = preferences.checkInStreakDay,
        lastClaimMs = preferences.lastDailyCoinsClaimMs,
        nowMs = nowMs
    )
    val nextCheckInCoins = HuntCoinEconomy.checkInCoinsForDay(nextCheckInDay)
    val nextCheckInDiamonds = HuntCoinEconomy.checkInDiamondsForDay(nextCheckInDay)
    val completedCheckInDays = if (canClaimDaily && nextCheckInDay == 1) 0 else preferences.checkInStreakDay.coerceIn(0, 7)

    val numberFormat = remember { NumberFormat.getIntegerInstance(Locale.US) }
    val formatCount: (Int) -> String = remember(numberFormat) { { value -> numberFormat.format(value) } }

    Scaffold(
        containerColor = ClayCanvas,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = ClayInk,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.testTag("shop_feedback_snackbar")
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .navigationBarsPadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .align(Alignment.CenterHorizontally)
                    .statusBarsPadding()
                    .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                HeaderBackButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("shop_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.shop_back_content_description),
                        tint = ClayInk,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = stringResource(R.string.shop_title),
                        fontFamily = FredokaFontFamily,
                        fontSize = 24.sp,
                        color = ClayInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.shop_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = ClayMutedInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(Brush.verticalGradient(listOf(ClayYellowTop, ClayYellow)))
                        .border(1.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(15.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Storefront,
                        contentDescription = null,
                        tint = OnClayYellowContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .widthIn(max = 720.dp)
                    .align(Alignment.CenterHorizontally),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Section 1 — Top Balance Summary
                item(key = "shop_balances") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionKicker(
                            text = stringResource(R.string.shop_balance_kicker),
                            accentColor = ClayYellowLip
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ShopBalanceTile(
                                icon = Icons.Rounded.MonetizationOn,
                                label = stringResource(R.string.shop_balance_coins_label),
                                value = formatCount(preferences.coins),
                                subtitle = stringResource(R.string.shop_balance_coins_hint),
                                topColor = ClayYellowContainer,
                                bottomColor = Color(0xFFFFF0C2),
                                lipColor = Color(0xFFEBD07A),
                                accentColor = ClayYellowLip,
                                textColor = OnClayYellowContainer,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("shop_balance_coins")
                            )
                            ShopBalanceTile(
                                icon = Icons.Rounded.Diamond,
                                label = stringResource(R.string.shop_balance_diamonds_label),
                                value = formatCount(preferences.diamonds),
                                subtitle = stringResource(R.string.shop_balance_diamonds_hint),
                                topColor = ClayBlueContainer,
                                bottomColor = Color(0xFFD6E6FE),
                                lipColor = Color(0xFFA9C7F5),
                                accentColor = ClayBlueLip,
                                textColor = OnClayBlueContainer,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("shop_balance_diamonds")
                            )
                            ShopBalanceTile(
                                icon = Icons.Rounded.WorkspacePremium,
                                label = stringResource(R.string.shop_balance_pure_reads_label),
                                value = formatCount(preferences.pureReadCount),
                                subtitle = stringResource(
                                    R.string.shop_balance_pure_reads_hint,
                                    HuntCoinEconomy.PURE_READ_MILESTONE_INTERVAL
                                ),
                                topColor = ClayGreenContainer,
                                bottomColor = Color(0xFFD2EEDB),
                                lipColor = Color(0xFFA4D8B4),
                                accentColor = ClayGreenLip,
                                textColor = OnClayGreenContainer,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("shop_balance_pure_reads")
                            )
                        }
                    }
                }

                // Section 2 — 7-Day Check-In Streak
                item(key = "shop_daily_reward") {
                    ClayCard(
                        topColor = ClayWhite,
                        bottomColor = Color(0xFFFFF4D1),
                        lipColor = Color(0xFFEBD07A),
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
                                    color = if (canClaimDaily) ClayGreenContainer else ClaySoftTray,
                                    border = BorderStroke(
                                        1.dp,
                                        if (canClaimDaily) ClayGreen.copy(alpha = 0.45f) else ClayBorder
                                    )
                                ) {
                                    Text(
                                        text = if (canClaimDaily) "DAY $nextCheckInDay/7" else "24H",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (canClaimDaily) OnClayGreenContainer else ClayMutedInk,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(
                                            Brush.verticalGradient(listOf(ClayYellowTop, ClayYellow))
                                        )
                                        .border(1.dp, Color.White.copy(alpha = 0.8f), RoundedCornerShape(16.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (canClaimDaily) Icons.Rounded.CardGiftcard else Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        tint = OnClayYellowContainer,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    val rewardTitle = if (nextCheckInDiamonds > 0) {
                                        "Day $nextCheckInDay: +${formatCount(nextCheckInCoins)}c +${nextCheckInDiamonds} 💎"
                                    } else {
                                        "Day $nextCheckInDay: +${formatCount(nextCheckInCoins)} Coins"
                                    }
                                    Text(
                                        text = rewardTitle,
                                        fontFamily = FredokaFontFamily,
                                        fontSize = 19.sp,
                                        color = ClayInk
                                    )
                                    Text(
                                        text = if (canClaimDaily) {
                                            stringResource(R.string.shop_daily_subtitle_ready)
                                        } else {
                                            stringResource(
                                                R.string.shop_daily_subtitle_wait,
                                                remainingHours,
                                                remainingMinutes
                                            )
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ClayMutedInk
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                HuntCoinEconomy.DAILY_CHECKIN_COINS.forEachIndexed { idx, coins ->
                                    val dayNum = idx + 1
                                    val isClaimed = dayNum <= completedCheckInDays
                                    val isToday = canClaimDaily && dayNum == nextCheckInDay
                                    val hasDiamond = dayNum == 7
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = when {
                                            isClaimed -> ClayGreenContainer
                                            isToday -> ClayYellowContainer
                                            else -> ClaySoftTray
                                        },
                                        border = BorderStroke(
                                            width = if (isToday) 1.5.dp else 1.dp,
                                            color = when {
                                                isClaimed -> ClayGreen.copy(alpha = 0.5f)
                                                isToday -> ClayYellowLip
                                                else -> ClayBorder
                                            }
                                        ),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(vertical = 7.dp, horizontal = 2.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = "D$dayNum",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 10.sp,
                                                color = when {
                                                    isClaimed -> OnClayGreenContainer
                                                    isToday -> OnClayYellowContainer
                                                    else -> ClayMutedInk
                                                }
                                            )
                                            if (isClaimed) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = "Day $dayNum claimed",
                                                    tint = ClayGreen,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            } else {
                                                Text(
                                                    text = if (hasDiamond) "${coins}+💎" else "$coins",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontSize = if (hasDiamond) 8.5.sp else 10.sp,
                                                    color = if (isToday) OnClayYellowContainer else ClayInk,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            ClayButton(
                                onClick = onClaimDailyCoins,
                                enabled = canClaimDaily,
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
                                    Icon(
                                        imageVector = if (canClaimDaily) Icons.Rounded.MonetizationOn else Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        tint = if (canClaimDaily) Color.White else ClayMutedInk,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    val claimLabel = when {
                                        canClaimDaily && nextCheckInDiamonds > 0 ->
                                            "Claim Day $nextCheckInDay (+${formatCount(nextCheckInCoins)}c +${nextCheckInDiamonds} 💎)"
                                        canClaimDaily ->
                                            "Claim Day $nextCheckInDay (+${formatCount(nextCheckInCoins)} Coins)"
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
                                        color = if (canClaimDaily) Color.White else ClayMutedInk,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Section 3 — Early Batch Unlock (2,500 Coins) & Diamonds
                item(key = "shop_buy_with_coins_unlock") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionKicker(
                            text = stringResource(R.string.shop_buy_with_coins_kicker),
                            accentColor = ClayBlue
                        )

                        ClayCard(
                            topColor = ClayWhite,
                            bottomColor = ClayGreenContainer.copy(alpha = 0.45f),
                            lipColor = Color(0xFFA4D8B4),
                            cornerRadius = 24.dp,
                            lipHeight = 5.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Brush.verticalGradient(listOf(ClayGreenTop, ClayGreen))),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.LockOpen,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.shop_batch_unlock_title),
                                            fontFamily = FredokaFontFamily,
                                            fontSize = 18.sp,
                                            color = ClayInk
                                        )
                                        Text(
                                            text = if (allBatchesUnlocked) {
                                                stringResource(
                                                    R.string.shop_batch_all_unlocked,
                                                    formatCount(LevelSpec.MAX_CAMPAIGN_LEVEL)
                                                )
                                            } else {
                                                stringResource(
                                                    R.string.shop_batch_unlock_desc,
                                                    LevelSpec.BATCH_UNLOCK_CLEAR_THRESHOLD,
                                                    preferences.clearedInActiveBatch,
                                                    formatCount(HuntCoinEconomy.BATCH_EARLY_UNLOCK_COINS)
                                                )
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ClayMutedInk
                                        )
                                    }
                                }

                                val unlockCost = HuntCoinEconomy.BATCH_EARLY_UNLOCK_COINS
                                val canUnlockEarly = !allBatchesUnlocked && preferences.coins >= unlockCost
                                ShopPackButton(
                                    packLabel = if (allBatchesUnlocked) {
                                        "All Levels Open"
                                    } else {
                                        "Unlock Next ${LevelSpec.BATCH_SIZE} Levels"
                                    },
                                    priceLabel = if (allBatchesUnlocked) {
                                        "Complete"
                                    } else {
                                        stringResource(R.string.shop_pack_coins_price, formatCount(unlockCost))
                                    },
                                    enabled = canUnlockEarly,
                                    topColor = ClayGreenTop,
                                    baseColor = ClayGreen,
                                    lipColor = ClayGreenLip,
                                    onClick = onUnlockNextBatch,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("shop_unlock_next_batch_button")
                                )
                            }
                        }
                    }
                }

                item(key = "shop_buy_with_coins_diamonds") {
                    ClayCard(
                        topColor = ClayWhite,
                        bottomColor = ClayBlueContainer.copy(alpha = 0.52f),
                        lipColor = Color(0xFFA9C7F5),
                        cornerRadius = 24.dp,
                        lipHeight = 5.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Brush.verticalGradient(listOf(ClayBlueTop, ClayBlue))),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Diamond,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.shop_diamonds_section_title),
                                        fontFamily = FredokaFontFamily,
                                        fontSize = 18.sp,
                                        color = ClayInk
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.shop_diamonds_rate,
                                            formatCount(HuntCoinEconomy.COINS_PER_DIAMOND),
                                            EconomyGuardrails.MAX_WEEKLY_DIAMOND_CONVERSIONS
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ClayMutedInk
                                    )
                                }
                            }

                            val weeklyRemaining = preferences.weeklyDiamondConversionsRemaining(nowMs)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                DiamondPackCounts.forEach { count ->
                                    val cost = count * HuntCoinEconomy.COINS_PER_DIAMOND
                                    val canBuyThisWeek = weeklyRemaining >= count
                                    val enabled = canBuyThisWeek && preferences.coins >= cost
                                    ShopPackButton(
                                        packLabel = if (canBuyThisWeek) {
                                            stringResource(R.string.shop_pack_diamonds_label, count)
                                        } else {
                                            stringResource(R.string.shop_pack_diamonds_used_week)
                                        },
                                        priceLabel = if (canBuyThisWeek) {
                                            stringResource(R.string.shop_pack_coins_price, formatCount(cost))
                                        } else {
                                            stringResource(R.string.shop_pack_diamonds_resets)
                                        },
                                        enabled = enabled,
                                        topColor = ClayBlueTop,
                                        baseColor = ClayBlue,
                                        lipColor = ClayBlueLip,
                                        onClick = { onBuyDiamonds(count) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("shop_buy_diamond_$count")
                                    )
                                }
                            }
                        }
                    }
                }

                // Section 3B — Progressive Economy Stage, Collectible Vault & Fair-Play Guardrails
                item(key = "shop_economy_stage") {
                    EconomyStageBannerCard(preferences = preferences)
                }

                item(key = "shop_collectible_resources") {
                    CollectibleResourcesRow(preferences = preferences)
                }

                item(key = "shop_gadget_vault") {
                    CollectibleGadgetVaultCard(preferences = preferences)
                }

                item(key = "shop_fair_play_rules") {
                    MultiplayerFairPlayRulesCard()
                }

                item(key = "shop_seasonal_edition_vault") {
                    val seasonInfo = remember(nowMs) { EconomyGuardrails.currentSeasonInfo(nowMs) }
                    SeasonalEditionVaultCard(seasonInfo = seasonInfo)
                }

                // Section 4 — Real-Money Store Placeholder (Future Play Billing)
                item(key = "shop_real_money_divider") {
                    EditorialDoubleRule(modifier = Modifier.padding(top = 4.dp))
                }

                item(key = "shop_real_money_store") {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.testTag("shop_coming_soon_section")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionKicker(
                                text = stringResource(R.string.shop_real_money_kicker),
                                accentColor = ClayMutedInk
                            )
                            Surface(
                                shape = CircleShape,
                                color = ClaySoftTray,
                                border = BorderStroke(1.dp, ClayBorder)
                            ) {
                                Text(
                                    text = stringResource(R.string.shop_coming_soon_badge).uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ClayMutedInk,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        ClayCard(
                            topColor = ClayWhite,
                            bottomColor = ClaySoftTray,
                            lipColor = ClayWhiteLip,
                            cornerRadius = 24.dp,
                            lipHeight = 4.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = ClayMutedInk,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.shop_real_money_title),
                                            fontFamily = FredokaFontFamily,
                                            fontSize = 18.sp,
                                            color = ClayInk
                                        )
                                        Text(
                                            text = stringResource(R.string.shop_real_money_subtitle),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ClayMutedInk
                                        )
                                    }
                                }

                                StorePreviewRow(
                                    icon = Icons.Rounded.MonetizationOn,
                                    iconTint = ClayYellowLip,
                                    iconBg = ClayYellowContainer,
                                    title = stringResource(R.string.shop_store_coins_pack_title),
                                    description = stringResource(R.string.shop_store_coins_pack_desc),
                                    badgeText = stringResource(R.string.shop_coming_soon_badge)
                                )
                                StorePreviewRow(
                                    icon = Icons.Rounded.LockOpen,
                                    iconTint = ClayGreenLip,
                                    iconBg = ClayGreenContainer,
                                    title = stringResource(R.string.shop_store_unlock_pack_title),
                                    description = stringResource(R.string.shop_store_unlock_pack_desc),
                                    badgeText = stringResource(R.string.shop_coming_soon_badge)
                                )
                                StorePreviewRow(
                                    icon = Icons.Rounded.Diamond,
                                    iconTint = ClayBlueLip,
                                    iconBg = ClayBlueContainer,
                                    title = stringResource(R.string.shop_store_diamonds_pack_title),
                                    description = stringResource(R.string.shop_store_diamonds_pack_desc),
                                    badgeText = stringResource(R.string.shop_coming_soon_badge)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShopBalanceTile(
    icon: ImageVector,
    label: String,
    value: String,
    subtitle: String,
    topColor: Color,
    bottomColor: Color,
    lipColor: Color,
    accentColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    ClayCard(
        topColor = topColor,
        bottomColor = bottomColor,
        lipColor = lipColor,
        cornerRadius = 20.dp,
        lipHeight = 4.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = textColor.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Text(
                text = value,
                fontFamily = FredokaFontFamily,
                fontSize = 15.5.sp,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = textColor.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ShopPackButton(
    packLabel: String,
    priceLabel: String,
    enabled: Boolean,
    topColor: Color,
    baseColor: Color,
    lipColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ClayButton(
        onClick = onClick,
        enabled = enabled,
        topColor = topColor,
        baseColor = baseColor,
        lipColor = lipColor,
        cornerRadius = 18.dp,
        lipHeight = 4.dp,
        modifier = modifier.heightIn(min = 58.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
        ) {
            Text(
                text = packLabel,
                fontFamily = FredokaFontFamily,
                fontSize = 16.sp,
                color = if (enabled) Color.White else ClayMutedInk,
                maxLines = 1
            )
            Text(
                text = priceLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (enabled) Color.White.copy(alpha = 0.92f) else ClaySubtleInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StorePreviewRow(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    description: String,
    badgeText: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ClayCanvas.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, ClayBorder),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(0.84f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = title,
                    fontFamily = FredokaFontFamily,
                    fontSize = 15.sp,
                    color = ClayInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = ClayMutedInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = CircleShape,
                color = ClaySoftTray,
                border = BorderStroke(1.dp, ClayBorder)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = ClayMutedInk,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}
