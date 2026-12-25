package com.example.ui.screens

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.domain.engine.BatchCatalog
import com.example.domain.engine.BatchUnlockStatus
import com.example.domain.model.LevelSpec
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.ClayDialogPill
import com.example.ui.components.SectionKicker
import com.example.ui.components.verticalSpringBounce
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueContainer
import com.example.ui.theme.ClayBorder
import com.example.ui.theme.ClayCardBottom
import com.example.ui.theme.ClayGreen
import com.example.ui.theme.ClayGreenContainer
import com.example.ui.theme.ClayGreenLip
import com.example.ui.theme.ClayGreenTileBottom
import com.example.ui.theme.ClayGreenTileLip
import com.example.ui.theme.ClayGreenTop
import com.example.ui.theme.ClayInk
import com.example.ui.theme.ClayMutedInk
import com.example.ui.theme.ClaySoftTray
import com.example.ui.theme.ClayWhite
import com.example.ui.theme.ClayWhiteLip
import com.example.ui.theme.ClayYellow
import com.example.ui.theme.ClayYellowContainer
import com.example.ui.theme.ClayYellowLip
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.OnClayBlueContainer
import com.example.ui.theme.OnClayGreenContainer
import com.example.ui.theme.OnClayYellowContainer

@Composable
internal fun LevelsBatchesList(
    unlockedCampaignBatches: Int,
    campaignLevelStars: Map<Int, Int>,
    completedCampaignLevels: Set<Int>,
    pureReadCampaignLevels: Set<Int>,
    nextRecommendedCampaignLevel: Int,
    onBatchClick: (BatchUnlockStatus) -> Unit,
    modifier: Modifier = Modifier
) {
    val allStatuses = remember(
        unlockedCampaignBatches,
        campaignLevelStars,
        completedCampaignLevels,
        pureReadCampaignLevels
    ) {
        BatchCatalog.allUnlockStatuses(
            unlockedCampaignBatches = unlockedCampaignBatches,
            storedStars = campaignLevelStars,
            completedLevels = completedCampaignLevels,
            pureReadLevels = pureReadCampaignLevels
        )
    }

    val currentFocusBatch = remember(nextRecommendedCampaignLevel) {
        BatchCatalog.batchNumberForLevel(nextRecommendedCampaignLevel)
    }

    val unlockedCount = remember(allStatuses) {
        allStatuses.count { it.isUnlocked }
    }

    val listState = rememberLazyListState()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .navigationBarsPadding()
                .verticalSpringBounce()
                .testTag("levels_batches_list"),
            contentPadding = PaddingValues(
                start = 18.dp,
                end = 18.dp,
                top = 12.dp,
                // Clearance for the floating green Play Level button + bottom dock
                bottom = 204.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "batches_section_header", contentType = "batches_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SectionKicker(
                        text = "All ${LevelSpec.MAX_CAMPAIGN_BATCHES} Batches",
                        accentColor = ClayGreen
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = ClayGreenContainer,
                        border = BorderStroke(1.dp, ClayGreen.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = "$unlockedCount/${LevelSpec.MAX_CAMPAIGN_BATCHES} Open",
                            style = MaterialTheme.typography.labelSmall,
                            color = OnClayGreenContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            items(
                items = allStatuses,
                key = { it.info.batchNumber },
                contentType = { "batch_card" }
            ) { status ->
                BatchCardItem(
                    status = status,
                    isCurrentBatch = status.info.batchNumber == currentFocusBatch,
                    onClick = { onBatchClick(status) }
                )
            }
        }
    }
}

private val BatchBadgeShape = RoundedCornerShape(14.dp)

@Composable
private fun BatchCardItem(
    status: BatchUnlockStatus,
    isCurrentBatch: Boolean,
    onClick: () -> Unit
) {
    val info = status.info
    val isUnlocked = status.isUnlocked
    val isCompleteBatch = status.clearedInBatch >= LevelSpec.BATCH_SIZE

    val topColor = ClayWhite
    val bottomColor = when {
        isUnlocked && isCurrentBatch -> ClayGreenTileBottom
        isUnlocked -> ClayCardBottom
        else -> ClaySoftTray.copy(alpha = 0.85f)
    }
    val lipColor = when {
        isUnlocked && isCurrentBatch -> ClayGreenTileLip
        else -> ClayWhiteLip
    }
    val borderColor = when {
        isUnlocked && isCurrentBatch -> ClayGreen.copy(alpha = 0.45f)
        else -> ClayBorder.copy(alpha = if (isUnlocked) 0.55f else 0.7f)
    }

    val badgeBg = when {
        !isUnlocked -> ClaySoftTray
        isCompleteBatch -> ClayYellowContainer
        else -> ClayGreenContainer
    }
    val badgeBorder = when {
        !isUnlocked -> ClayBorder
        isCompleteBatch -> ClayYellow.copy(alpha = 0.5f)
        else -> ClayGreen.copy(alpha = 0.35f)
    }
    val badgeTint = when {
        !isUnlocked -> ClayMutedInk
        isCompleteBatch -> OnClayYellowContainer
        else -> OnClayGreenContainer
    }

    ClayCard(
        topColor = topColor,
        bottomColor = bottomColor,
        lipColor = lipColor,
        borderColor = borderColor,
        cornerRadius = 22.dp,
        lipHeight = 4.5.dp,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .testTag("batch_card_${info.batchNumber}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(46.dp)
                        .background(badgeBg, BatchBadgeShape)
                        .border(1.dp, badgeBorder, BatchBadgeShape)
                ) {
                    if (isCompleteBatch && isUnlocked) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Completed",
                            tint = badgeTint,
                            modifier = Modifier.size(22.dp)
                        )
                    } else {
                        Text(
                            text = "${info.batchNumber}",
                            fontFamily = FredokaFontFamily,
                            fontSize = 18.sp,
                            color = badgeTint
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (isUnlocked) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Batch ${info.batchNumber}",
                                style = MaterialTheme.typography.labelMedium,
                                color = OnClayGreenContainer
                            )
                            Text(
                                text = "· Levels ${info.startLevel}–${info.endLevel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = ClayMutedInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = info.heading,
                            fontFamily = FredokaFontFamily,
                            fontSize = 18.sp,
                            color = ClayInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val pureText = if (status.pureReadsInBatch > 0) " · ${status.pureReadsInBatch} Pure" else ""
                        Text(
                            text = "★ ${status.starsInBatch}/${LevelSpec.BATCH_MAX_STARS} · ${status.clearedInBatch}/${LevelSpec.BATCH_SIZE} cleared$pureText",
                            style = MaterialTheme.typography.bodySmall,
                            color = ClayMutedInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = "Batch ${info.batchNumber}",
                            fontFamily = FredokaFontFamily,
                            fontSize = 18.sp,
                            color = ClayMutedInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Levels ${info.startLevel}–${info.endLevel} · Locked",
                            style = MaterialTheme.typography.bodySmall,
                            color = ClayMutedInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .background(
                            color = if (isUnlocked) ClayGreenContainer else ClaySoftTray,
                            shape = CircleShape
                        )
                ) {
                    Icon(
                        imageVector = if (isUnlocked) {
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight
                        } else {
                            Icons.Rounded.Lock
                        },
                        contentDescription = if (isUnlocked) "Open Batch ${info.batchNumber}" else "Locked",
                        tint = if (isUnlocked) OnClayGreenContainer else ClayMutedInk,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (isUnlocked && info.batchNumber < LevelSpec.MAX_CAMPAIGN_BATCHES) {
                val progress = (status.starsInBatch.toFloat() / LevelSpec.BATCH_UNLOCK_STARS_THRESHOLD.toFloat())
                    .coerceIn(0f, 1f)
                val barColor = if (status.starsInBatch >= LevelSpec.BATCH_UNLOCK_STARS_THRESHOLD) {
                    ClayYellowLip
                } else {
                    ClayGreen
                }
                val trackColor = ClaySoftTray
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .drawWithCache {
                            val cr = CornerRadius(size.height * 0.5f, size.height * 0.5f)
                            val fillSize = Size(size.width * progress, size.height)
                            onDrawBehind {
                                drawRoundRect(color = trackColor, size = size, cornerRadius = cr)
                                if (progress > 0f) {
                                    drawRoundRect(color = barColor, size = fillSize, cornerRadius = cr)
                                }
                            }
                        }
                )
            }
        }
    }
}

@Composable
internal fun BatchLockedDialog(
    status: BatchUnlockStatus,
    prevBatchUnlocked: Boolean,
    onOpenPrevBatch: () -> Unit,
    onDismiss: () -> Unit
) {
    val prevNum = status.prevBatchNumber ?: (status.info.batchNumber - 1).coerceAtLeast(1)
    val progress = (status.prevBatchStars.toFloat() / status.requiredPrevStars.coerceAtLeast(1).toFloat())
        .coerceIn(0f, 1f)

    Dialog(onDismissRequest = onDismiss) {
        ClayCard(
            topColor = ClayWhite,
            bottomColor = ClayWhite,
            lipColor = ClayWhiteLip,
            cornerRadius = 26.dp,
            lipHeight = 5.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("batch_locked_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = ClayYellowContainer,
                        border = BorderStroke(1.dp, ClayYellow.copy(alpha = 0.45f)),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = OnClayYellowContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Batch ${status.info.batchNumber} Locked",
                            fontFamily = FredokaFontFamily,
                            fontSize = 20.sp,
                            color = ClayInk
                        )
                        Text(
                            text = "Levels ${status.info.startLevel}–${status.info.endLevel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = ClayMutedInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Text(
                    text = "You need ${status.starsNeeded} stars to open this batch.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ClayInk
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = ClayYellowLip,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Batch $prevNum Stars",
                                style = MaterialTheme.typography.labelMedium,
                                color = ClayMutedInk
                            )
                        }
                        Text(
                            text = "${status.prevBatchStars} / ${status.requiredPrevStars}★",
                            fontFamily = FredokaFontFamily,
                            fontSize = 14.sp,
                            color = ClayInk
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(ClaySoftTray)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction = progress)
                                .height(10.dp)
                                .clip(CircleShape)
                                .background(ClayYellowLip)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ClayDialogPill(
                        label = "Got it",
                        onClick = onDismiss,
                        containerColor = ClayBlueContainer,
                        contentColor = OnClayBlueContainer,
                        borderColor = ClayBlue.copy(alpha = 0.4f),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("batch_locked_ok_button")
                    )

                    if (prevBatchUnlocked) {
                        ClayButton(
                            onClick = onOpenPrevBatch,
                            topColor = ClayGreenTop,
                            baseColor = ClayGreen,
                            lipColor = ClayGreenLip,
                            cornerRadius = 999.dp,
                            lipHeight = 4.dp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("batch_locked_open_prev_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Batch $prevNum",
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 15.sp,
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
    }
}
