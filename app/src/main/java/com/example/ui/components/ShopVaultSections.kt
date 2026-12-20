package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Hexagon
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.domain.model.CollectibleGadget
import com.example.domain.model.EconomyGuardrails
import com.example.domain.model.EconomyStage
import com.example.domain.model.GadgetCatalog
import com.example.domain.model.GadgetCategory
import com.example.domain.model.ReadingPreferences
import com.example.domain.model.SeasonalEditionInfo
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
import com.example.ui.theme.ClayRedLip
import com.example.ui.theme.ClaySoftTray
import com.example.ui.theme.ClayWhite
import com.example.ui.theme.ClayWhiteLip
import com.example.ui.theme.ClayYellow
import com.example.ui.theme.ClayYellowContainer
import com.example.ui.theme.ClayYellowLip
import com.example.ui.theme.ClayYellowTop
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.OnClayBlueContainer
import com.example.ui.theme.OnClayGreenContainer
import com.example.ui.theme.OnClayRedContainer
import com.example.ui.theme.OnClayYellowContainer

@Composable
fun EconomyStageBannerCard(
    preferences: ReadingPreferences,
    modifier: Modifier = Modifier
) {
    val currentStage = preferences.economyStage
    val nextStage = EconomyGuardrails.nextStageAfter(currentStage)

    ClayCard(
        topColor = ClayWhite,
        bottomColor = ClayBlueContainer.copy(alpha = 0.45f),
        lipColor = Color(0xFFA9C7F5),
        cornerRadius = 24.dp,
        lipHeight = 5.dp,
        modifier = modifier.testTag("shop_economy_stage_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionKicker(
                    text = stringResource(R.string.shop_stage_kicker),
                    accentColor = ClayBlue
                )
                Surface(
                    shape = CircleShape,
                    color = ClayBlueContainer,
                    border = BorderStroke(1.dp, ClayBlue.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = currentStage.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = OnClayBlueContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = currentStage.shortSummary,
                fontFamily = FredokaFontFamily,
                fontSize = 17.sp,
                color = ClayInk
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                EconomyStage.entries.forEach { stage ->
                    val unlocked = stage.order <= currentStage.order
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = when {
                            stage == currentStage -> ClayBlueContainer
                            unlocked -> ClayGreenContainer
                            else -> ClaySoftTray
                        },
                        border = BorderStroke(
                            width = if (stage == currentStage) 1.5.dp else 1.dp,
                            color = when {
                                stage == currentStage -> ClayBlue
                                unlocked -> ClayGreen.copy(alpha = 0.5f)
                                else -> ClayBorder
                            }
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (unlocked) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = when {
                                    stage == currentStage -> ClayBlueLip
                                    unlocked -> ClayGreenLip
                                    else -> ClayMutedInk
                                },
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = " ${stage.label.take(4)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = if (unlocked) ClayInk else ClayMutedInk,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Text(
                text = if (nextStage != null) {
                    stringResource(
                        R.string.shop_stage_next_hint,
                        nextStage.label,
                        nextStage.unlockRequirement,
                        preferences.totalSolved
                    )
                } else {
                    stringResource(R.string.shop_stage_max_hint)
                },
                style = MaterialTheme.typography.bodySmall,
                color = ClayMutedInk
            )
        }
    }
}

@Composable
fun CollectibleResourcesRow(
    preferences: ReadingPreferences,
    modifier: Modifier = Modifier
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
    ) {
        SectionKicker(
            text = stringResource(R.string.shop_vault_resources_kicker),
            accentColor = ClayGreen
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CompactVaultTile(
                icon = Icons.Rounded.Hexagon,
                label = stringResource(R.string.shop_resource_shards_label),
                value = "${preferences.upgradeShards}",
                subtitle = stringResource(R.string.shop_resource_shards_hint),
                topColor = ClayBlueContainer,
                bottomColor = Color(0xFFDCE9FE),
                lipColor = Color(0xFFA9C7F5),
                accentColor = ClayBlueLip,
                textColor = OnClayBlueContainer,
                modifier = Modifier
                    .weight(1f)
                    .testTag("shop_resource_shards")
            )
            CompactVaultTile(
                icon = Icons.Rounded.ConfirmationNumber,
                label = stringResource(R.string.shop_resource_tickets_label),
                value = "${preferences.knockoutTickets}",
                subtitle = stringResource(
                    R.string.shop_resource_ticket_pieces_hint,
                    preferences.knockoutTicketPieces,
                    EconomyGuardrails.TICKET_PIECES_PER_TICKET
                ),
                topColor = ClayGreenContainer,
                bottomColor = Color(0xFFD5F0DD),
                lipColor = Color(0xFFA4D8B4),
                accentColor = ClayGreenLip,
                textColor = OnClayGreenContainer,
                modifier = Modifier
                    .weight(1f)
                    .testTag("shop_resource_tickets")
            )
            CompactVaultTile(
                icon = Icons.Rounded.Inventory2,
                label = stringResource(R.string.shop_resource_gadgets_label),
                value = "${preferences.totalGadgetChargesCollected}",
                subtitle = stringResource(
                    R.string.shop_resource_gadgets_hint,
                    EconomyGuardrails.MAX_GADGET_CHARGES
                ),
                topColor = ClayYellowContainer,
                bottomColor = Color(0xFFFFF1C7),
                lipColor = Color(0xFFEBD07A),
                accentColor = ClayYellowLip,
                textColor = OnClayYellowContainer,
                modifier = Modifier
                    .weight(1f)
                    .testTag("shop_resource_gadgets")
            )
        }
    }
}

@Composable
fun CollectibleGadgetVaultCard(
    preferences: ReadingPreferences,
    modifier: Modifier = Modifier
) {
    val playerStage = preferences.economyStage

    ClayCard(
        topColor = ClayWhite,
        bottomColor = ClayCanvas,
        lipColor = ClayWhiteLip,
        cornerRadius = 24.dp,
        lipHeight = 5.dp,
        modifier = modifier.testTag("shop_gadget_vault_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionKicker(
                    text = stringResource(R.string.shop_gadget_vault_kicker),
                    accentColor = ClayYellowLip
                )
                Surface(
                    shape = CircleShape,
                    color = ClayYellowContainer,
                    border = BorderStroke(1.dp, ClayYellow.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = stringResource(R.string.shop_mp_only_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = OnClayYellowContainer,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = stringResource(
                    R.string.shop_gadget_vault_note,
                    EconomyGuardrails.MAX_GADGET_CHARGES,
                    EconomyGuardrails.OVERFLOW_RECYCLE_COINS,
                    EconomyGuardrails.OVERFLOW_RECYCLE_SHARDS
                ),
                style = MaterialTheme.typography.bodySmall,
                color = ClayMutedInk
            )

            GadgetCategory.entries.forEachIndexed { catIdx, category ->
                if (catIdx > 0) {
                    HorizontalDivider(thickness = 1.dp, color = ClayBorder.copy(alpha = 0.65f))
                }
                val items = GadgetCatalog.all.filter { it.category == category }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = categoryIcon(category),
                        contentDescription = null,
                        tint = categoryTint(category),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = category.label,
                        fontFamily = FredokaFontFamily,
                        fontSize = 15.sp,
                        color = ClayInk
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items.forEach { gadget ->
                        val count = preferences.gadgetCharges[gadget.id] ?: 0
                        val stageUnlocked = gadget.unlockStage.order <= playerStage.order
                        CollectibleGadgetRow(
                            gadget = gadget,
                            chargeCount = count,
                            stageUnlocked = stageUnlocked
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectibleGadgetRow(
    gadget: CollectibleGadget,
    chargeCount: Int,
    stageUnlocked: Boolean
) {
    val isFull = chargeCount >= gadget.maxCharges
    val accentBg = categoryBg(gadget.category)
    val accentTint = categoryTint(gadget.category)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (chargeCount > 0) ClayWhite else ClayCanvas.copy(alpha = 0.72f),
        border = BorderStroke(
            width = 1.dp,
            color = if (isFull) ClayGreen.copy(alpha = 0.6f) else ClayBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (stageUnlocked || chargeCount > 0) 1f else 0.78f)
            .testTag("vault_gadget_${gadget.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(accentBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = categoryIcon(gadget.category),
                    contentDescription = gadget.name,
                    tint = accentTint,
                    modifier = Modifier.size(19.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = gadget.name,
                        fontFamily = FredokaFontFamily,
                        fontSize = 14.5.sp,
                        color = ClayInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = gadget.tier.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.5.sp,
                        color = ClayMutedInk
                    )
                }
                Text(
                    text = if (stageUnlocked || chargeCount > 0) {
                        gadget.summary
                    } else {
                        "Stage: ${gadget.unlockStage.label} (${gadget.unlockStage.unlockRequirement})"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.5.sp,
                    color = ClayMutedInk,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = CircleShape,
                color = when {
                    isFull -> ClayGreenContainer
                    chargeCount > 0 -> accentBg
                    else -> ClaySoftTray
                },
                border = BorderStroke(
                    1.dp,
                    if (isFull) ClayGreen.copy(alpha = 0.5f) else ClayBorder
                )
            ) {
                Text(
                    text = "$chargeCount/${gadget.maxCharges}",
                    fontFamily = FredokaFontFamily,
                    fontSize = 12.sp,
                    color = when {
                        isFull -> OnClayGreenContainer
                        chargeCount > 0 -> ClayInk
                        else -> ClayMutedInk
                    },
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun MultiplayerFairPlayRulesCard(
    modifier: Modifier = Modifier
) {
    ClayCard(
        topColor = ClayWhite,
        bottomColor = ClayGreenContainer.copy(alpha = 0.35f),
        lipColor = Color(0xFFA4D8B4),
        cornerRadius = 24.dp,
        lipHeight = 5.dp,
        modifier = modifier.testTag("shop_fair_play_rules_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.verticalGradient(listOf(ClayGreenTop, ClayGreen))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.shop_rules_title),
                        fontFamily = FredokaFontFamily,
                        fontSize = 17.sp,
                        color = ClayInk
                    )
                    Text(
                        text = stringResource(R.string.shop_rules_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = ClayMutedInk
                    )
                }
            }

            RuleBulletRow(
                icon = Icons.Rounded.Shield,
                text = stringResource(
                    R.string.shop_rule_close_loss,
                    EconomyGuardrails.CLOSE_LOSS_REBATE_PERCENT,
                    EconomyGuardrails.CLOSE_LOSS_ACCURACY_THRESHOLD
                )
            )
            RuleBulletRow(
                icon = Icons.Rounded.Lock,
                text = stringResource(R.string.shop_rule_anti_cheat)
            )
            RuleBulletRow(
                icon = Icons.Rounded.Schedule,
                text = stringResource(
                    R.string.shop_rule_queues,
                    EconomyGuardrails.LAUNCH_STAKE_TIERS_COINS.joinToString("c / ") + "c",
                    EconomyGuardrails.LAUNCH_TEAM_FORMAT,
                    EconomyGuardrails.KNOCKOUT_SCHEDULE_LABEL
                )
            )
            RuleBulletRow(
                icon = Icons.Rounded.Tune,
                text = stringResource(
                    R.string.shop_rule_rake,
                    EconomyGuardrails.stakeFeePercent(50),
                    EconomyGuardrails.stakeFeePercent(200),
                    EconomyGuardrails.stakeFeePercent(500),
                    EconomyGuardrails.stakeFeePercent(1_000)
                )
            )
        }
    }
}

@Composable
fun SeasonalEditionVaultCard(
    seasonInfo: SeasonalEditionInfo,
    modifier: Modifier = Modifier
) {
    ClayCard(
        topColor = ClayWhite,
        bottomColor = ClayRedContainer.copy(alpha = 0.4f),
        lipColor = ClayWhiteLip,
        cornerRadius = 24.dp,
        lipHeight = 5.dp,
        modifier = modifier.testTag("shop_seasonal_vault_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionKicker(
                    text = stringResource(R.string.shop_season_kicker, seasonInfo.durationWeeks),
                    accentColor = ClayRed
                )
                Surface(
                    shape = CircleShape,
                    color = ClayRedContainer,
                    border = BorderStroke(1.dp, ClayRed.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = stringResource(R.string.shop_season_days_left, seasonInfo.daysRemaining),
                        style = MaterialTheme.typography.labelSmall,
                        color = OnClayRedContainer,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = seasonInfo.title,
                    fontFamily = FredokaFontFamily,
                    fontSize = 18.sp,
                    color = ClayInk
                )
                Text(
                    text = stringResource(R.string.shop_season_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = ClayMutedInk
                )
            }

            SeasonalPreviewRow(
                icon = Icons.Rounded.Palette,
                iconBg = ClayYellowContainer,
                iconTint = ClayYellowLip,
                title = stringResource(R.string.shop_season_cosmetics_title),
                description = stringResource(R.string.shop_season_cosmetics_desc)
            )
            SeasonalPreviewRow(
                icon = Icons.Rounded.AutoAwesome,
                iconBg = ClayBlueContainer,
                iconTint = ClayBlueLip,
                title = stringResource(R.string.shop_season_pass_title),
                description = stringResource(R.string.shop_season_pass_desc)
            )
        }
    }
}

@Composable
private fun CompactVaultTile(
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
        cornerRadius = 18.dp,
        lipHeight = 4.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accentColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 9.5.sp,
                color = textColor.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Text(
                text = value,
                fontFamily = FredokaFontFamily,
                fontSize = 16.sp,
                color = textColor,
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 9.5.sp,
                color = textColor.copy(alpha = 0.74f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun RuleBulletRow(
    icon: ImageVector,
    text: String
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ClayGreenLip,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = ClayInk,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SeasonalPreviewRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    description: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ClayCanvas.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, ClayBorder),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(0.88f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(iconBg)
                    .border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = title,
                    fontFamily = FredokaFontFamily,
                    fontSize = 14.5.sp,
                    color = ClayInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.5.sp,
                    color = ClayMutedInk,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = CircleShape,
                color = ClaySoftTray,
                border = BorderStroke(1.dp, ClayBorder)
            ) {
                Text(
                    text = stringResource(R.string.shop_coming_soon_badge),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = ClayMutedInk,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

private fun categoryIcon(category: GadgetCategory): ImageVector = when (category) {
    GadgetCategory.VISION_CLUE -> Icons.Rounded.Radar
    GadgetCategory.TEMPO -> Icons.Rounded.Bolt
    GadgetCategory.TEAM_SYNERGY -> Icons.Rounded.Groups
    GadgetCategory.PRE_MATCH_META -> Icons.Rounded.Shield
}

private fun categoryTint(category: GadgetCategory): Color = when (category) {
    GadgetCategory.VISION_CLUE -> ClayBlueLip
    GadgetCategory.TEMPO -> ClayYellowLip
    GadgetCategory.TEAM_SYNERGY -> ClayGreenLip
    GadgetCategory.PRE_MATCH_META -> ClayRedLip
}

private fun categoryBg(category: GadgetCategory): Color = when (category) {
    GadgetCategory.VISION_CLUE -> ClayBlueContainer
    GadgetCategory.TEMPO -> ClayYellowContainer
    GadgetCategory.TEAM_SYNERGY -> ClayGreenContainer
    GadgetCategory.PRE_MATCH_META -> ClayRedContainer
}
