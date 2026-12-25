package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.ui.components.ClayCard
import com.example.ui.components.EditorialDoubleRule
import com.example.ui.components.HeaderBackButton
import com.example.ui.components.NoOverscroll
import com.example.ui.components.verticalSpringBounce
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueContainer
import com.example.ui.theme.ClayBorder
import com.example.ui.theme.ClayCanvas
import com.example.ui.theme.ClayCardBottom
import com.example.ui.theme.ClayInk
import com.example.ui.theme.ClayMutedInk
import com.example.ui.theme.ClaySoftTray
import com.example.ui.theme.ClayWhite
import com.example.ui.theme.ClayWhiteLip
import com.example.ui.theme.ClayYellow
import com.example.ui.theme.ClayYellowContainer
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.OnClayBlueContainer
import com.example.ui.theme.OnClayYellowContainer

@Composable
fun SettingsScreen(
    isDarkTheme: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    Scaffold(
        containerColor = ClayCanvas
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HeaderBackButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.settings_back_content_description),
                        tint = ClayInk,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Text(
                    text = stringResource(R.string.settings_title),
                    fontFamily = FredokaFontFamily,
                    fontSize = 24.sp,
                    color = ClayInk,
                    modifier = Modifier.weight(1f)
                )
            }

            EditorialDoubleRule(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 18.dp)
            )

            NoOverscroll {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .verticalSpringBounce()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                // First full-width button: Dark Theme toggle
                FullWidthDarkThemeToggleButton(
                    isDarkTheme = isDarkTheme,
                    onToggle = { onToggleDarkTheme(!isDarkTheme) }
                )

                // Full-width App Info row
                ClayCard(
                    topColor = ClayWhite,
                    bottomColor = ClayCardBottom,
                    lipColor = ClayWhiteLip,
                    cornerRadius = 22.dp,
                    lipHeight = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_app_info_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = ClaySoftTray,
                            border = BorderStroke(1.dp, ClayBorder),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = null,
                                    tint = ClayMutedInk,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.app_name),
                                fontFamily = FredokaFontFamily,
                                fontSize = 17.sp,
                                color = ClayInk
                            )
                            Text(
                                text = stringResource(R.string.settings_app_version, BuildConfig.VERSION_NAME),
                                style = MaterialTheme.typography.bodySmall,
                                color = ClayMutedInk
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
private fun FullWidthDarkThemeToggleButton(
    isDarkTheme: Boolean,
    onToggle: () -> Unit
) {
    val badgeBg = if (isDarkTheme) ClayBlueContainer else ClayYellowContainer
    val badgeBorder = if (isDarkTheme) ClayBlue.copy(alpha = 0.4f) else ClayYellow.copy(alpha = 0.45f)
    val badgeTint = if (isDarkTheme) OnClayBlueContainer else OnClayYellowContainer
    val badgeIcon = if (isDarkTheme) Icons.Rounded.DarkMode else Icons.Rounded.LightMode
    val stateDesc = if (isDarkTheme) {
        stringResource(R.string.settings_dark_theme_on_desc)
    } else {
        stringResource(R.string.settings_dark_theme_off_desc)
    }

    ClayCard(
        topColor = ClayWhite,
        bottomColor = if (isDarkTheme) ClayBlueContainer.copy(alpha = 0.55f) else ClayCardBottom,
        lipColor = ClayWhiteLip,
        cornerRadius = 22.dp,
        lipHeight = 5.dp,
        onClick = onToggle,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .semantics(mergeDescendants = true) {
                role = Role.Switch
                stateDescription = stateDesc
            }
            .testTag("settings_dark_theme_toggle")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = badgeBg,
                border = BorderStroke(1.dp, badgeBorder),
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = badgeIcon,
                        contentDescription = null,
                        tint = badgeTint,
                        modifier = Modifier.size(23.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_dark_theme_title),
                    fontFamily = FredokaFontFamily,
                    fontSize = 18.sp,
                    color = ClayInk
                )
                Text(
                    text = stateDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = ClayMutedInk
                )
            }

            Switch(
                checked = isDarkTheme,
                onCheckedChange = { onToggle() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = ClayBlue,
                    checkedBorderColor = ClayBlue,
                    uncheckedThumbColor = Color.White,
                    uncheckedTrackColor = ClaySoftTray,
                    uncheckedBorderColor = ClayBorder
                ),
                modifier = Modifier.testTag("settings_dark_theme_switch")
            )
        }
    }
}
