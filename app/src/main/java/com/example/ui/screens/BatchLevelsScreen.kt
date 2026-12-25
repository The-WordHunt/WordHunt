package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.domain.engine.BatchCatalog
import com.example.domain.model.LevelSpec
import com.example.domain.model.ReadingPreferences
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCurrencyPill
import com.example.ui.components.EditorialDoubleRule
import com.example.ui.components.HeaderBackButton
import com.example.ui.components.LocalRewardFxController
import com.example.ui.theme.ClayCanvas
import com.example.ui.theme.ClayGreen
import com.example.ui.theme.ClayGreenLip
import com.example.ui.theme.ClayGreenTop
import com.example.ui.theme.ClayInk
import com.example.ui.theme.ClayMutedInk
import com.example.ui.theme.FredokaFontFamily

@Composable
fun BatchLevelsScreen(
    batchNumber: Int,
    preferences: ReadingPreferences,
    onPlayLevel: (Int) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val fxController = LocalRewardFxController.current
    LaunchedEffect(Unit) {
        delay(120L)
        fxController.triggerPendingHudArrival(
            currentCoins = preferences.coins,
            currentDiamonds = preferences.diamonds
        )
    }

    val safeBatch = batchNumber.coerceIn(1, LevelSpec.MAX_CAMPAIGN_BATCHES)
    val status = remember(
        safeBatch,
        preferences.unlockedCampaignBatches,
        preferences.campaignLevelStars,
        preferences.completedCampaignLevels,
        preferences.pureReadCampaignLevels
    ) {
        BatchCatalog.unlockStatus(
            batchNumber = safeBatch,
            unlockedCampaignBatches = preferences.unlockedCampaignBatches,
            storedStars = preferences.campaignLevelStars,
            completedLevels = preferences.completedCampaignLevels,
            pureReadLevels = preferences.pureReadCampaignLevels
        )
    }

    val focusLevel = remember(
        safeBatch,
        preferences.completedCampaignLevels,
        preferences.nextRecommendedCampaignLevel
    ) {
        BatchCatalog.focusLevelForBatch(
            batchNumber = safeBatch,
            completedLevels = preferences.completedCampaignLevels,
            globalNextLevel = preferences.nextRecommendedCampaignLevel
        )
    }

    val showBatchProgress = status.info.endLevel < LevelSpec.MAX_CAMPAIGN_LEVEL
    val pureText = if (status.pureReadsInBatch > 0) " · ${status.pureReadsInBatch} Pure" else ""
    val progressText = if (showBatchProgress) {
        "★ ${status.starsInBatch}/${LevelSpec.BATCH_UNLOCK_STARS_THRESHOLD}★$pureText"
    } else {
        "★ ${status.starsInBatch}/${LevelSpec.BATCH_MAX_STARS}★$pureText"
    }

    Scaffold(
        containerColor = ClayCanvas
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Pinned header matching NewspaperMasthead & SettingsScreen geometry so Back aligns with Settings gear
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(1f)
                        .background(ClayCanvas)
                        .statusBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val wideHeader = maxWidth >= 500.dp

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            HeaderBackButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("batch_grid_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back to all batches",
                                    tint = ClayInk,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(1.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 8.dp)
                            ) {
                                Text(
                                    text = "Batch ${status.info.batchNumber} · ${status.info.heading}",
                                    fontFamily = FredokaFontFamily,
                                    fontSize = if (wideHeader) 21.sp else 18.sp,
                                    color = ClayInk,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("levels_batch_heading")
                                )
                                Text(
                                    text = progressText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ClayMutedInk,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("levels_batch_progress")
                                )
                            }

                            if (wideHeader) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ClayCurrencyPill(
                                        amount = preferences.coins,
                                        isDiamond = false,
                                        compact = true,
                                        registerFxAnchor = true,
                                        modifier = Modifier.testTag("batch_header_coins_pill")
                                    )
                                    ClayCurrencyPill(
                                        amount = preferences.diamonds,
                                        isDiamond = true,
                                        compact = true,
                                        registerFxAnchor = true,
                                        modifier = Modifier.testTag("batch_header_diamonds_pill")
                                    )
                                }
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    ClayCurrencyPill(
                                        amount = preferences.coins,
                                        isDiamond = false,
                                        compact = true,
                                        registerFxAnchor = true,
                                        modifier = Modifier.testTag("batch_header_coins_pill")
                                    )
                                    ClayCurrencyPill(
                                        amount = preferences.diamonds,
                                        isDiamond = true,
                                        compact = true,
                                        registerFxAnchor = true,
                                        modifier = Modifier.testTag("batch_header_diamonds_pill")
                                    )
                                }
                            }
                        }
                    }

                    EditorialDoubleRule(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                            .padding(horizontal = 18.dp)
                    )
                }

                NativeLevelsGrid(
                    batchStartLevel = status.info.startLevel,
                    batchEndLevel = status.info.endLevel,
                    currentFocusLevel = focusLevel,
                    clearedInBatch = status.clearedInBatch,
                    pureReadsInBatch = status.pureReadsInBatch,
                    starsInBatch = status.starsInBatch,
                    batchNumber = status.info.batchNumber,
                    batchHeading = status.info.heading,
                    completedLevels = preferences.completedCampaignLevels,
                    pureReadLevels = preferences.pureReadCampaignLevels,
                    levelStars = preferences.campaignLevelStars,
                    onBackToBatches = onBack,
                    onPlayLevel = onPlayLevel,
                    showHeaderBackButton = false,
                    hasBottomDock = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp)
                    .widthIn(max = 260.dp)
            ) {
                ClayButton(
                    onClick = { onPlayLevel(focusLevel) },
                    topColor = ClayGreenTop,
                    baseColor = ClayGreen,
                    lipColor = ClayGreenLip,
                    cornerRadius = 999.dp,
                    lipHeight = 5.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("play_current_level_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Play Level $focusLevel",
                            fontFamily = FredokaFontFamily,
                            fontSize = 16.5.sp,
                            letterSpacing = 0.2.sp,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
