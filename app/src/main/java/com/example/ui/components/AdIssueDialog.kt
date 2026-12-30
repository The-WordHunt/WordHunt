package com.example.ui.components

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ads.AdIssueInfo
import com.example.data.ads.AdUnavailableReason
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueContainer
import com.example.ui.theme.ClayBlueLip
import com.example.ui.theme.ClayBlueTop
import com.example.ui.theme.ClayBorder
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
import com.example.ui.theme.OnClayRedContainer
import com.example.ui.theme.OnClayYellowContainer

@Composable
fun AdIssueDialog(
    issue: AdIssueInfo,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isBlocker = issue.reason == AdUnavailableReason.PRIVATE_DNS_OR_BLOCKER
    val isOffline = issue.reason == AdUnavailableReason.OFFLINE

    val badgeColor = when {
        isBlocker -> ClayRedContainer
        isOffline -> ClayYellowContainer
        else -> ClayBlueContainer
    }
    val badgeBorder = when {
        isBlocker -> ClayRed.copy(alpha = 0.45f)
        isOffline -> ClayYellow.copy(alpha = 0.5f)
        else -> ClayBlue.copy(alpha = 0.45f)
    }
    val iconTint = when {
        isBlocker -> OnClayRedContainer
        isOffline -> OnClayYellowContainer
        else -> OnClayBlueContainer
    }
    val icon = when {
        isBlocker -> Icons.Rounded.Dns
        isOffline -> Icons.Rounded.WifiOff
        else -> Icons.Rounded.OndemandVideo
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ClayCard(
            topColor = ClayWhite,
            bottomColor = ClaySoftTray,
            lipColor = ClayWhiteLip,
            cornerRadius = 26.dp,
            lipHeight = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .testTag("ad_issue_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = badgeColor,
                    border = BorderStroke(1.dp, badgeBorder),
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = issue.title,
                            tint = iconTint,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Text(
                    text = issue.title,
                    fontFamily = FredokaFontFamily,
                    fontSize = 21.sp,
                    color = ClayInk,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = issue.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ClayMutedInk,
                    textAlign = TextAlign.Center
                )

                if (isBlocker) {
                    ClayButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_WIRELESS_SETTINGS).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                )
                            }
                        },
                        topColor = ClayWhite,
                        baseColor = ClaySoftTray,
                        lipColor = ClayBorder,
                        contentColor = ClayInk,
                        cornerRadius = 16.dp,
                        lipHeight = 3.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("ad_issue_network_settings_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = null,
                                tint = ClayInk,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Open Network Settings",
                                fontFamily = FredokaFontFamily,
                                fontSize = 14.5.sp,
                                color = ClayInk
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("ad_issue_dismiss_button")
                    ) {
                        Text(
                            text = "Not Now",
                            fontFamily = FredokaFontFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = ClayMutedInk
                        )
                    }

                    ClayButton(
                        onClick = onRetry,
                        topColor = ClayBlueTop,
                        baseColor = ClayBlue,
                        lipColor = ClayBlueLip,
                        contentColor = Color.White,
                        cornerRadius = 16.dp,
                        lipHeight = 4.dp,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("ad_issue_retry_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Retry",
                                fontFamily = FredokaFontFamily,
                                fontSize = 15.sp,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}
