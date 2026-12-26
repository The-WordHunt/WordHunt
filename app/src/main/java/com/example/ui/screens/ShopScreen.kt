package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MonetizationOn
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.domain.model.DiamondBundle
import com.example.domain.model.HuntCoinEconomy
import com.example.domain.model.LevelSpec
import com.example.domain.model.ReadingFontOption
import com.example.domain.model.ReadingPaperTheme
import com.example.domain.model.ReadingPreferences
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.EditorialDoubleRule
import com.example.ui.components.HeaderBackButton
import com.example.ui.components.LocalRewardFxController
import com.example.ui.components.NoOverscroll
import com.example.ui.components.RewardCurrencyType
import com.example.ui.components.RewardFxEvent
import com.example.ui.components.RewardFxMath
import com.example.ui.components.SectionKicker
import com.example.ui.components.formatIntegerUs
import com.example.ui.components.isSystemAnimationDisabled
import com.example.ui.components.verticalSpringBounce
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueContainer
import com.example.ui.theme.ClayBlueLip
import com.example.ui.theme.ClayBlueTileBottom
import com.example.ui.theme.ClayBlueTileLip
import com.example.ui.theme.ClayBlueTop
import com.example.ui.theme.ClayBorder
import com.example.ui.theme.ClayCanvas
import com.example.ui.theme.ClayGreen
import com.example.ui.theme.ClayGreenContainer
import com.example.ui.theme.ClayGreenLip
import com.example.ui.theme.ClayGreenTileLip
import com.example.ui.theme.ClayGreenTop
import com.example.ui.theme.ClayInk
import com.example.ui.theme.ClayMutedInk
import com.example.ui.theme.ClaySoftTray
import com.example.ui.theme.ClaySubtleInk
import com.example.ui.theme.ClaySurfaceHigh
import com.example.ui.theme.ClayWhite
import com.example.ui.theme.ClayWhiteLip
import com.example.ui.theme.ClayYellowContainer
import com.example.ui.theme.ClayYellowLip
import com.example.ui.theme.ClayYellowTileBottom
import com.example.ui.theme.ClayYellowTileLip
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.OnClayBlueContainer
import com.example.ui.theme.OnClayGreenContainer
import com.example.ui.theme.OnClayYellowContainer

@Composable
fun ShopScreen(
    preferences: ReadingPreferences,
    feedbackMessage: String?,
    onBack: () -> Unit,
    onClaimMonthlyDay: (onClaimed: (coinsAwarded: Int, diamondsAwarded: Int) -> Unit) -> Unit,
    onMissedDayAdRecovery: (Int) -> Unit,
    onUnlockNextBatch: () -> Unit,
    onPurchaseDiamondBundle: (DiamondBundle, onPurchased: (DiamondBundle) -> Unit) -> Unit,
    onSelectReadingTheme: (ReadingPaperTheme, onPurchased: (Int) -> Unit) -> Unit = { _, _ -> },
    onSelectReadingFont: (ReadingFontOption, onPurchased: (Int) -> Unit) -> Unit = { _, _ -> },
    onDismissFeedback: () -> Unit
) {
    BackHandler(onBack = onBack)

    val fxController = LocalRewardFxController.current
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

    val allBatchesUnlocked = preferences.visibleCampaignLevelEnd >= LevelSpec.MAX_CAMPAIGN_LEVEL
    val formatCount: (Int) -> String = ::formatIntegerUs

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
            // Top bar (aligned pixel-for-pixel with Settings gear in NewspaperMasthead)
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
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clipToBounds()
            ) {
                NoOverscroll {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp)
                            .align(Alignment.TopCenter)
                            .verticalSpringBounce(),
                        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 36.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                    // Section 1 — 2-Currency Balance Hub (Coins & Diamonds only)
                    item(key = "shop_balances", contentType = "shop_balances") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionKicker(
                                text = stringResource(R.string.shop_balance_kicker),
                                accentColor = ClayYellowLip
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ShopBalanceTile(
                                    iconRes = R.drawable.ic_clay_coin,
                                    label = stringResource(R.string.shop_balance_coins_label),
                                    value = formatCount(preferences.coins),
                                    subtitle = stringResource(R.string.shop_balance_coins_hint),
                                    topColor = ClayYellowContainer,
                                    bottomColor = ClayYellowTileBottom,
                                    lipColor = ClayYellowTileLip,
                                    textColor = OnClayYellowContainer,
                                    fxCurrencyType = RewardCurrencyType.COIN,
                                    numericAmount = preferences.coins,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("shop_balance_coins")
                                )
                                ShopBalanceTile(
                                    iconRes = R.drawable.ic_clay_diamond,
                                    label = stringResource(R.string.shop_balance_diamonds_label),
                                    value = formatCount(preferences.diamonds),
                                    subtitle = stringResource(R.string.shop_balance_diamonds_hint),
                                    topColor = ClayBlueContainer,
                                    bottomColor = ClayBlueTileBottom,
                                    lipColor = ClayBlueTileLip,
                                    textColor = OnClayBlueContainer,
                                    fxCurrencyType = RewardCurrencyType.DIAMOND,
                                    numericAmount = preferences.diamonds,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("shop_balance_diamonds")
                                )
                            }

                            // Compact Pure Read milestone progress strip
                            PureReadMilestoneStrip(
                                pureReadCount = preferences.pureReadCount,
                                interval = HuntCoinEconomy.PURE_READ_MILESTONE_INTERVAL
                            )
                        }
                    }

                    // Section 2 — 30-Day Rolling Monthly Reward Calendar
                    item(key = "shop_daily_reward", contentType = "shop_daily_reward") {
                        val monthlyState = remember(
                            preferences.monthlyCycleNumber,
                            preferences.monthlyCycleStartEpochDay,
                            preferences.monthlyClaimedDays,
                            preferences.monthlyLastClaimEpochDay
                        ) {
                            preferences.monthlyCalendarState()
                        }
                        ShopMonthlyCalendarCard(
                            calendarState = monthlyState,
                            onClaimToday = { origin ->
                                onClaimMonthlyDay { coinsReward, diamondsReward ->
                                    if (coinsReward > 0) {
                                        fxController.emit(
                                            RewardFxEvent.BurstCurrency(
                                                type = RewardCurrencyType.COIN,
                                                amount = coinsReward,
                                                originInWindow = origin,
                                                withSparkles = true
                                            )
                                        )
                                    }
                                    if (diamondsReward > 0) {
                                        fxController.emit(
                                            RewardFxEvent.BurstCurrency(
                                                type = RewardCurrencyType.DIAMOND,
                                                amount = diamondsReward,
                                                originInWindow = origin,
                                                withSparkles = true
                                            )
                                        )
                                    }
                                }
                            },
                            onMissedDayAdRecovery = onMissedDayAdRecovery
                        )
                    }

                    // Section 3 — Discounted Diamond Bundles (Coins -> Diamonds)
                    item(key = "shop_buy_with_coins_diamonds", contentType = "shop_diamonds_card") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionKicker(
                                text = stringResource(R.string.shop_buy_with_coins_kicker),
                                accentColor = ClayBlue
                            )

                            ClayCard(
                                topColor = ClayWhite,
                                bottomColor = ClayBlueContainer.copy(alpha = 0.45f),
                                lipColor = ClayBlueTileLip,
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
                                                .size(42.dp)
                                                .clip(RoundedCornerShape(13.dp))
                                                .background(ClayBlueContainer)
                                                .border(1.dp, ClayBlueTileLip, RoundedCornerShape(13.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Image(
                                                painter = painterResource(id = R.drawable.ic_clay_diamond),
                                                contentDescription = null,
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.shop_diamonds_section_title),
                                                fontFamily = FredokaFontFamily,
                                                fontSize = 19.sp,
                                                color = ClayInk
                                            )
                                            Text(
                                                text = stringResource(R.string.shop_diamonds_bundle_subtitle),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = ClayMutedInk
                                            )
                                        }
                                    }

                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        val bundleRows = HuntCoinEconomy.DIAMOND_BUNDLES.chunked(2)
                                        bundleRows.forEach { rowBundles ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                rowBundles.forEach { bundle ->
                                                    DiamondBundleGridTile(
                                                        bundle = bundle,
                                                        currentCoins = preferences.coins,
                                                        onPurchase = { origin ->
                                                            onPurchaseDiamondBundle(bundle) { purchased ->
                                                                fxController.emit(
                                                                    RewardFxEvent.SpendTick(
                                                                        type = RewardCurrencyType.COIN,
                                                                        amount = purchased.coinCost
                                                                    )
                                                                )
                                                                fxController.emit(
                                                                    RewardFxEvent.BurstCurrency(
                                                                        type = RewardCurrencyType.DIAMOND,
                                                                        amount = purchased.diamonds,
                                                                        originInWindow = origin,
                                                                        withSparkles = true
                                                                    )
                                                                )
                                                            }
                                                        },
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

                    // Section 4 — Reading Cosmetics (Paper Themes & Fonts)
                    item(key = "shop_reading_cosmetics", contentType = "shop_cosmetics_card") {
                        ShopCosmeticsSection(
                            preferences = preferences,
                            onSelectTheme = { theme ->
                                onSelectReadingTheme(theme) { coinsSpent ->
                                    if (coinsSpent > 0) {
                                        fxController.emit(
                                            RewardFxEvent.SpendTick(
                                                type = RewardCurrencyType.COIN,
                                                amount = coinsSpent
                                            )
                                        )
                                    }
                                }
                            },
                            onSelectFont = { font ->
                                onSelectReadingFont(font) { coinsSpent ->
                                    if (coinsSpent > 0) {
                                        fxController.emit(
                                            RewardFxEvent.SpendTick(
                                                type = RewardCurrencyType.COIN,
                                                amount = coinsSpent
                                            )
                                        )
                                    }
                                }
                            }
                        )
                    }

                    // Section 5 — Star-Gated Batch Unlock Info
                    item(key = "shop_buy_with_coins_unlock", contentType = "shop_unlock_card") {
                        ClayCard(
                            topColor = ClayWhite,
                            bottomColor = ClayGreenContainer.copy(alpha = 0.42f),
                            lipColor = ClayGreenTileLip,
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
                                                    LevelSpec.BATCH_UNLOCK_STARS_THRESHOLD,
                                                    LevelSpec.BATCH_MAX_STARS,
                                                    preferences.starsInActiveBatch
                                                )
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ClayMutedInk
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (allBatchesUnlocked) ClayGreenContainer else ClaySoftTray,
                                    border = BorderStroke(
                                        1.dp,
                                        if (allBatchesUnlocked) ClayGreen.copy(alpha = 0.45f) else ClayBorder
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("shop_batch_unlock_star_gate_info")
                                ) {
                                    Text(
                                        text = if (allBatchesUnlocked) {
                                            "All ${formatCount(LevelSpec.MAX_CAMPAIGN_LEVEL)} Levels Open"
                                        } else {
                                            "★ ${preferences.starsInActiveBatch} / ${LevelSpec.BATCH_UNLOCK_STARS_THRESHOLD}★ · Earned only in Levels"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (allBatchesUnlocked) OnClayGreenContainer else ClayInk,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 12.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Section 5 — Real-Money Store Placeholder (Future Play Billing)
                    item(key = "shop_real_money_divider", contentType = "shop_divider") {
                        EditorialDoubleRule(modifier = Modifier.padding(top = 4.dp))
                    }

                    item(key = "shop_real_money_store", contentType = "shop_store_preview") {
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
}
}

@Composable
private fun ShopBalanceTile(
    iconRes: Int,
    label: String,
    value: String,
    subtitle: String,
    topColor: Color,
    bottomColor: Color,
    lipColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
    fxCurrencyType: RewardCurrencyType? = null,
    numericAmount: Int? = null
) {
    val fx = LocalRewardFxController.current
    val context = LocalContext.current
    val animationsDisabled = remember(context) { isSystemAnimationDisabled(context) }

    var lastSettled by remember { mutableIntStateOf(numericAmount ?: 0) }
    var displayedInt by remember { mutableIntStateOf(numericAmount ?: 0) }

    LaunchedEffect(numericAmount, animationsDisabled) {
        if (numericAmount == null) return@LaunchedEffect
        if (animationsDisabled || lastSettled == numericAmount) {
            displayedInt = numericAmount
            lastSettled = numericAmount
            return@LaunchedEffect
        }
        val from = lastSettled
        val to = numericAmount
        val progress = Animatable(0f)
        val durationMs = if (to > from) 420 else 260
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
        ) {
            displayedInt = RewardFxMath.interpolateCountUp(from, to, this.value)
        }
        displayedInt = numericAmount
        lastSettled = numericAmount
    }

    val shownValue = if (numericAmount != null) formatIntegerUs(displayedInt) else value

    ClayCard(
        topColor = topColor,
        bottomColor = bottomColor,
        lipColor = lipColor,
        cornerRadius = 22.dp,
        lipHeight = 5.dp,
        modifier = modifier
            .graphicsLayer {
                if (fxCurrencyType != null) {
                    val s = fx.pillScale(fxCurrencyType)
                    scaleX = s
                    scaleY = s
                }
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                painter = painterResource(id = iconRes),
                contentDescription = label,
                modifier = Modifier.size(34.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = textColor.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = shownValue,
                    fontFamily = FredokaFontFamily,
                    fontSize = 22.sp,
                    lineHeight = 24.sp,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics {
                        contentDescription = "$value $label"
                    }
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = textColor.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PureReadMilestoneStrip(
    pureReadCount: Int,
    interval: Int
) {
    val safeInterval = interval.coerceAtLeast(1)
    val mod = pureReadCount.coerceAtLeast(0) % safeInterval
    val progress = mod.toFloat() / safeInterval.toFloat()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ClayGreenContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, ClayGreenTileLip),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("shop_pure_read_strip")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WorkspacePremium,
                contentDescription = null,
                tint = OnClayGreenContainer,
                modifier = Modifier.size(18.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.shop_pure_read_strip_title),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = OnClayGreenContainer,
                        maxLines = 1
                    )
                    Text(
                        text = stringResource(R.string.shop_pure_read_strip_progress, mod, safeInterval),
                        style = MaterialTheme.typography.labelSmall,
                        color = OnClayGreenContainer.copy(alpha = 0.85f),
                        maxLines = 1
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(ClayWhite.copy(alpha = 0.55f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress.coerceAtLeast(if (mod > 0) 0.05f else 0f))
                            .clip(CircleShape)
                            .background(ClayGreen)
                    )
                }
            }
        }
    }
}

@Composable
private fun DiamondBundleGridTile(
    bundle: DiamondBundle,
    currentCoins: Int,
    onPurchase: (originInWindow: Offset?) -> Unit,
    modifier: Modifier = Modifier
) {
    val canAfford = currentCoins >= bundle.coinCost
    val hasDiscount = bundle.discountPct > 0
    val originalCost = bundle.diamonds * HuntCoinEconomy.COINS_PER_DIAMOND
    val shortfall = (bundle.coinCost - currentCoins).coerceAtLeast(0)
    var buyButtonCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val diamondTitle = if (bundle.diamonds == 1) {
        stringResource(R.string.shop_bundle_title_singular)
    } else {
        stringResource(R.string.shop_bundle_title, bundle.diamonds)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (hasDiscount) ClayBlueContainer else ClaySoftTray,
        border = BorderStroke(
            width = if (hasDiscount) 1.5.dp else 1.dp,
            color = if (hasDiscount) ClayBlue.copy(alpha = 0.55f) else ClayBorder
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top badge slot keeps all 4 tiles evenly aligned
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                if (hasDiscount) {
                    Surface(
                        shape = CircleShape,
                        color = ClayGreenContainer,
                        border = BorderStroke(1.dp, ClayGreen.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = stringResource(R.string.shop_bundle_discount_pill, bundle.discountPct),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = OnClayGreenContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                            maxLines = 1
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(ClayWhite)
                    .border(
                        1.dp,
                        if (hasDiscount) ClayBlueTileLip else ClayBorder,
                        RoundedCornerShape(16.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_clay_diamond),
                    contentDescription = null,
                    modifier = Modifier.size(34.dp)
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = diamondTitle,
                    fontFamily = FredokaFontFamily,
                    fontSize = 15.5.sp,
                    color = if (hasDiscount) OnClayBlueContainer else ClayInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = if (hasDiscount) formatIntegerUs(originalCost) else "",
                    style = MaterialTheme.typography.labelSmall.copy(
                        textDecoration = if (hasDiscount) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = ClaySubtleInk,
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }

            ClayButton(
                onClick = {
                    val c = buyButtonCoords
                    val origin = if (c != null && c.isAttached) {
                        val pos = c.positionInWindow()
                        Offset(pos.x + c.size.width * 0.5f, pos.y + c.size.height * 0.5f)
                    } else {
                        null
                    }
                    onPurchase(origin)
                },
                enabled = canAfford,
                topColor = ClayBlueTop,
                baseColor = ClayBlue,
                lipColor = ClayBlueLip,
                cornerRadius = 15.dp,
                lipHeight = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .onGloballyPositioned { buyButtonCoords = it }
                    .testTag("shop_buy_diamond_${bundle.diamonds}")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_clay_coin),
                        contentDescription = null,
                        modifier = Modifier
                            .size(16.dp)
                            .alpha(if (canAfford) 1f else 0.55f)
                    )
                    Text(
                        text = formatIntegerUs(bundle.coinCost),
                        fontFamily = FredokaFontFamily,
                        fontSize = 14.sp,
                        color = if (canAfford) Color.White else ClayMutedInk,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
            }

            if (!canAfford) {
                Text(
                    text = stringResource(R.string.shop_bundle_not_enough_coins, formatIntegerUs(shortfall)),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 9.5.sp,
                    color = ClayMutedInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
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
