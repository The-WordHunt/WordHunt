package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.BuildConfig
import com.example.R
import com.example.data.remote.cdn.OfflineDictStatus
import com.example.domain.model.ReadingFontOption
import com.example.domain.model.ReadingPaperTheme
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.EditorialDoubleRule
import com.example.ui.components.HeaderBackButton
import com.example.ui.components.NoOverscroll
import com.example.ui.components.formatIntegerUs
import com.example.ui.components.verticalSpringBounce
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueContainer
import com.example.ui.theme.ClayBlueLip
import com.example.ui.theme.ClayBlueTop
import com.example.ui.theme.ClayBorder
import com.example.ui.theme.ClayCanvas
import com.example.ui.theme.ClayCardBottom
import com.example.ui.theme.ClayGreen
import com.example.ui.theme.ClayGreenContainer
import com.example.ui.theme.ClayGreenLip
import com.example.ui.theme.ClayGreenTop
import com.example.ui.theme.ClayInk
import com.example.ui.theme.ClayMutedInk
import com.example.ui.theme.ClayRed
import com.example.ui.theme.ClayRedContainer
import com.example.ui.theme.ClayRedLip
import com.example.ui.theme.ClayRedTop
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
import com.example.ui.theme.resolvePalette
import com.example.ui.theme.toFontFamily
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    isDarkTheme: Boolean,
    activeReadingTheme: ReadingPaperTheme = ReadingPaperTheme.DEFAULT,
    activeReadingFont: ReadingFontOption = ReadingFontOption.DEFAULT,
    coins: Int = 0,
    diamonds: Int = 0,
    offlineDictStatus: OfflineDictStatus = OfflineDictStatus(),
    onDownloadOfflineDict: () -> Unit = {},
    onCancelOfflineDict: () -> Unit = {},
    onToggleDarkTheme: (Boolean) -> Unit,
    onSelectReadingTheme: (ReadingPaperTheme) -> Unit = {},
    onSelectReadingFont: (ReadingFontOption) -> Unit = {},
    onGrantTestCurrency: () -> Unit = {},
    signedInEmail: String? = null,
    isDeletingAccount: Boolean = false,
    onDeleteCloudAccount: (onResult: (Result<Unit>) -> Unit) -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var showThemePicker by remember { mutableStateOf(false) }
    var showFontPicker by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val boostFeedback = stringResource(R.string.settings_test_boost_feedback)
    val deleteSuccessFeedback = stringResource(R.string.settings_delete_account_success)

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
                    contentColor = ClayCanvas,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.testTag("settings_feedback_snackbar")
                )
            }
        }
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
                    .zIndex(1f)
                    .background(ClayCanvas)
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
                    .zIndex(1f)
                    .background(ClayCanvas)
                    .padding(horizontal = 18.dp)
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clipToBounds(),
                contentAlignment = Alignment.TopCenter
            ) {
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

                        // Reading Theme & Reading Font buttons (free pickers with all unique styles)
                        FullWidthReadingThemeButton(
                            activeTheme = activeReadingTheme,
                            activeFont = activeReadingFont,
                            isDarkTheme = isDarkTheme,
                            onClick = { showThemePicker = true }
                        )

                        FullWidthReadingFontButton(
                            activeTheme = activeReadingTheme,
                            activeFont = activeReadingFont,
                            isDarkTheme = isDarkTheme,
                            onClick = { showFontPicker = true }
                        )

                        // Offline Dictionary packs downloader with live progress bar
                        OfflineDictionaryCard(
                            status = offlineDictStatus,
                            onDownload = onDownloadOfflineDict,
                            onCancel = onCancelOfflineDict
                        )

                        // Test Currency Boost card
                        ClayCard(
                            topColor = ClayWhite,
                            bottomColor = ClayGreenContainer.copy(alpha = 0.45f),
                            lipColor = ClayWhiteLip,
                            cornerRadius = 22.dp,
                            lipHeight = 5.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_test_boost_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = ClayGreenContainer,
                                        border = BorderStroke(1.dp, ClayGreen.copy(alpha = 0.4f)),
                                        modifier = Modifier.size(46.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.AddCircle,
                                                contentDescription = null,
                                                tint = OnClayGreenContainer,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_test_boost_title),
                                            fontFamily = FredokaFontFamily,
                                            fontSize = 18.sp,
                                            color = ClayInk
                                        )
                                        Text(
                                            text = stringResource(R.string.settings_test_boost_desc),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ClayMutedInk
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = ClayYellowContainer,
                                        border = BorderStroke(1.dp, ClayYellow.copy(alpha = 0.45f)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Image(
                                                painter = painterResource(id = R.drawable.ic_clay_coin),
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = formatIntegerUs(coins),
                                                fontFamily = FredokaFontFamily,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = OnClayYellowContainer,
                                                maxLines = 1
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = ClayBlueContainer,
                                        border = BorderStroke(1.dp, ClayBlue.copy(alpha = 0.4f)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Image(
                                                painter = painterResource(id = R.drawable.ic_clay_diamond),
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = formatIntegerUs(diamonds),
                                                fontFamily = FredokaFontFamily,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = OnClayBlueContainer,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }

                                ClayButton(
                                    onClick = {
                                        onGrantTestCurrency()
                                        scope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            snackbarHostState.showSnackbar(
                                                message = boostFeedback,
                                                duration = SnackbarDuration.Short
                                            )
                                        }
                                    },
                                    topColor = ClayGreenTop,
                                    baseColor = ClayGreen,
                                    lipColor = ClayGreenLip,
                                    cornerRadius = 16.dp,
                                    lipHeight = 4.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                        .testTag("settings_test_boost_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_test_boost_button),
                                        fontFamily = FredokaFontFamily,
                                        fontSize = 15.5.sp,
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        if (!signedInEmail.isNullOrBlank()) {
                            ClayCard(
                                topColor = ClayWhite,
                                bottomColor = ClayRedContainer.copy(alpha = 0.4f),
                                lipColor = ClayWhiteLip,
                                cornerRadius = 22.dp,
                                lipHeight = 5.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_delete_account_card")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = ClayRedContainer,
                                            border = BorderStroke(1.dp, ClayRed.copy(alpha = 0.4f)),
                                            modifier = Modifier.size(46.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteForever,
                                                    contentDescription = null,
                                                    tint = OnClayRedContainer,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            }
                                        }

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.settings_delete_account_title),
                                                fontFamily = FredokaFontFamily,
                                                fontSize = 18.sp,
                                                color = ClayInk
                                            )
                                            Text(
                                                text = stringResource(
                                                    R.string.settings_delete_account_desc,
                                                    signedInEmail
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = ClayMutedInk
                                            )
                                        }
                                    }

                                    ClayButton(
                                        onClick = { if (!isDeletingAccount) showDeleteAccountDialog = true },
                                        enabled = !isDeletingAccount,
                                        topColor = ClayRedTop,
                                        baseColor = ClayRed,
                                        lipColor = ClayRedLip,
                                        contentColor = Color.White,
                                        cornerRadius = 16.dp,
                                        lipHeight = 4.dp,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 50.dp)
                                            .testTag("settings_delete_account_button")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (isDeletingAccount) {
                                                CircularProgressIndicator(
                                                    color = Color.White,
                                                    strokeWidth = 2.dp,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteForever,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }
                                            Text(
                                                text = stringResource(
                                                    if (isDeletingAccount) R.string.settings_delete_account_deleting
                                                    else R.string.settings_delete_account_button
                                                ),
                                                fontFamily = FredokaFontFamily,
                                                fontSize = 15.5.sp,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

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

    if (showThemePicker) {
        ReadingThemePickerDialog(
            activeTheme = activeReadingTheme,
            activeFont = activeReadingFont,
            isDarkTheme = isDarkTheme,
            onSelectTheme = onSelectReadingTheme,
            onDismiss = { showThemePicker = false }
        )
    }

    if (showFontPicker) {
        ReadingFontPickerDialog(
            activeTheme = activeReadingTheme,
            activeFont = activeReadingFont,
            isDarkTheme = isDarkTheme,
            onSelectFont = onSelectReadingFont,
            onDismiss = { showFontPicker = false }
        )
    }

    if (showDeleteAccountDialog) {
        AlertDialog(
            onDismissRequest = { if (!isDeletingAccount) showDeleteAccountDialog = false },
            containerColor = ClayWhite,
            titleContentColor = ClayInk,
            textContentColor = ClayMutedInk,
            shape = RoundedCornerShape(24.dp),
            icon = {
                Icon(
                    imageVector = Icons.Rounded.DeleteForever,
                    contentDescription = null,
                    tint = ClayRed,
                    modifier = Modifier.size(30.dp)
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.settings_delete_account_dialog_title),
                    fontFamily = FredokaFontFamily,
                    fontSize = 20.sp,
                    color = ClayInk
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.settings_delete_account_dialog_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ClayMutedInk
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !isDeletingAccount,
                    onClick = {
                        showDeleteAccountDialog = false
                        onDeleteCloudAccount { result ->
                            scope.launch {
                                val message = if (result.isSuccess) {
                                    deleteSuccessFeedback
                                } else {
                                    result.exceptionOrNull()?.localizedMessage
                                        ?: "Failed to delete cloud account. Please try again."
                                }
                                snackbarHostState.showSnackbar(
                                    message = message,
                                    duration = SnackbarDuration.Long
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("settings_delete_account_confirm_button")
                ) {
                    Text(
                        text = stringResource(R.string.settings_delete_account_confirm),
                        fontFamily = FredokaFontFamily,
                        fontWeight = FontWeight.Medium,
                        color = ClayRed
                    )
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isDeletingAccount,
                    onClick = { showDeleteAccountDialog = false },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("settings_delete_account_cancel_button")
                ) {
                    Text(
                        text = stringResource(R.string.settings_delete_account_cancel),
                        fontFamily = FredokaFontFamily,
                        color = ClayMutedInk
                    )
                }
            }
        )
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

@Composable
private fun FullWidthReadingThemeButton(
    activeTheme: ReadingPaperTheme,
    activeFont: ReadingFontOption,
    isDarkTheme: Boolean,
    onClick: () -> Unit
) {
    val palette = remember(activeTheme, isDarkTheme) {
        activeTheme.resolvePalette(appDarkTheme = isDarkTheme)
    }
    ClayCard(
        topColor = ClayWhite,
        bottomColor = ClayCardBottom,
        lipColor = ClayWhiteLip,
        cornerRadius = 22.dp,
        lipHeight = 5.dp,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .testTag("settings_reading_theme_button")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.paperBg,
                border = BorderStroke(1.5.dp, palette.paperEdge),
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "Aa",
                        fontFamily = activeFont.toFontFamily(),
                        fontSize = (16f * activeFont.sizeScale.coerceIn(0.88f, 1.1f)).sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink,
                        maxLines = 1
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_reading_theme_title),
                    fontFamily = FredokaFontFamily,
                    fontSize = 18.sp,
                    color = ClayInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${activeTheme.label} · ${activeTheme.subtitle} (${ReadingPaperTheme.entries.size} styles)",
                    style = MaterialTheme.typography.bodySmall,
                    color = ClayMutedInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = ClayMutedInk,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun FullWidthReadingFontButton(
    activeTheme: ReadingPaperTheme,
    activeFont: ReadingFontOption,
    isDarkTheme: Boolean,
    onClick: () -> Unit
) {
    val palette = remember(activeTheme, isDarkTheme) {
        activeTheme.resolvePalette(appDarkTheme = isDarkTheme)
    }
    ClayCard(
        topColor = ClayWhite,
        bottomColor = ClayCardBottom,
        lipColor = ClayWhiteLip,
        cornerRadius = 22.dp,
        lipHeight = 5.dp,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .testTag("settings_reading_font_button")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ClayGreenContainer,
                border = BorderStroke(1.dp, ClayGreen.copy(alpha = 0.4f)),
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "Aa",
                        fontFamily = activeFont.toFontFamily(),
                        fontSize = (18f * activeFont.sizeScale.coerceIn(0.88f, 1.16f)).sp,
                        color = palette.ink.takeIf { !isDarkTheme && activeTheme == ReadingPaperTheme.WARM_CREAM }
                            ?: OnClayGreenContainer,
                        maxLines = 1
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_reading_font_title),
                    fontFamily = FredokaFontFamily,
                    fontSize = 18.sp,
                    color = ClayInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${activeFont.label} · ${activeFont.subtitle} (${ReadingFontOption.entries.size} fonts)",
                    style = MaterialTheme.typography.bodySmall,
                    color = ClayMutedInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = ClayMutedInk,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun OfflineDictionaryCard(
    status: OfflineDictStatus,
    onDownload: () -> Unit,
    onCancel: () -> Unit
) {
    val isComplete = status.isStatusLoaded && status.isComplete
    val isDownloading = status.isDownloading
    val hasPartial = status.isStatusLoaded && !isComplete && status.downloadedPacks > 0
    val showProgress = isDownloading || (status.isStatusLoaded && status.downloadedPacks > 0)

    val animatedProgress by animateFloatAsState(
        targetValue = status.progressFraction,
        animationSpec = tween(durationMillis = 260),
        label = "offline_dict_progress"
    )
    val displayedProgress = if (isDownloading) animatedProgress else status.progressFraction
    val percent = (displayedProgress * 100f).toInt().coerceIn(0, 100)

    val badgeBg = if (isComplete) ClayGreenContainer else ClayBlueContainer
    val badgeBorder = if (isComplete) ClayGreen.copy(alpha = 0.4f) else ClayBlue.copy(alpha = 0.4f)
    val badgeTint = if (isComplete) OnClayGreenContainer else OnClayBlueContainer
    val badgeIcon = if (isComplete) Icons.Rounded.CloudDone else Icons.Rounded.CloudDownload

    val cardBottomColor = when {
        isComplete -> ClayGreenContainer.copy(alpha = 0.4f)
        isDownloading -> ClayBlueContainer.copy(alpha = 0.35f)
        else -> ClayCardBottom
    }

    val descriptionText = when {
        isDownloading -> stringResource(
            R.string.settings_offline_dict_desc_downloading,
            status.activePackLabel ?: "...",
            status.downloadedPacks,
            status.totalPacks
        )
        !status.isStatusLoaded -> "Checking offline dictionary status..."
        isComplete -> stringResource(
            R.string.settings_offline_dict_desc_ready,
            status.totalPacks
        )
        hasPartial -> stringResource(
            R.string.settings_offline_dict_desc_partial,
            status.downloadedPacks,
            status.totalPacks
        )
        else -> stringResource(R.string.settings_offline_dict_desc_idle)
    }

    val sizeLabel = remember(status.downloadedBytes, status.totalBytes, isComplete) {
        when {
            status.totalBytes > 0L && status.downloadedBytes > 0L && !isComplete ->
                "${formatMegabytes(status.downloadedBytes)} / ${formatMegabytes(status.totalBytes)}"
            status.totalBytes > 0L ->
                formatMegabytes(status.totalBytes)
            status.downloadedBytes > 0L ->
                formatMegabytes(status.downloadedBytes)
            else -> null
        }
    }

    ClayCard(
        topColor = ClayWhite,
        bottomColor = cardBottomColor,
        lipColor = ClayWhiteLip,
        cornerRadius = 22.dp,
        lipHeight = 5.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_offline_dict_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_offline_dict_title),
                        fontFamily = FredokaFontFamily,
                        fontSize = 18.sp,
                        color = ClayInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = descriptionText,
                        style = MaterialTheme.typography.bodySmall,
                        color = ClayMutedInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!status.errorMessage.isNullOrBlank()) {
                        Text(
                            text = status.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = ClayRed,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (showProgress) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$percent%",
                            fontFamily = FredokaFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isComplete) OnClayGreenContainer else OnClayBlueContainer
                        )
                        if (sizeLabel != null) {
                            Text(
                                text = sizeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = ClayMutedInk,
                                maxLines = 1
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { displayedProgress },
                        color = if (isComplete) ClayGreen else ClayBlue,
                        trackColor = ClaySoftTray,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .testTag("settings_offline_dict_progress")
                    )
                }
            } else if (sizeLabel != null && status.isStatusLoaded) {
                Text(
                    text = sizeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = ClayMutedInk,
                    maxLines = 1
                )
            }

            if (isDownloading || (status.isStatusLoaded && !isComplete)) {
                val buttonLabel = when {
                    isDownloading -> stringResource(R.string.settings_offline_dict_btn_cancel)
                    hasPartial -> stringResource(
                        R.string.settings_offline_dict_btn_resume,
                        status.downloadedPacks,
                        status.totalPacks
                    )
                    else -> stringResource(R.string.settings_offline_dict_btn_download)
                }
                val buttonIcon = if (isDownloading) Icons.Rounded.Close else Icons.Rounded.CloudDownload
                val btnTop = if (isDownloading) ClayRedTop else ClayBlueTop
                val btnBase = if (isDownloading) ClayRed else ClayBlue
                val btnLip = if (isDownloading) ClayRedLip else ClayBlueLip

                ClayButton(
                    onClick = if (isDownloading) onCancel else onDownload,
                    topColor = btnTop,
                    baseColor = btnBase,
                    lipColor = btnLip,
                    contentColor = Color.White,
                    cornerRadius = 16.dp,
                    lipHeight = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_offline_dict_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = buttonIcon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                        Text(
                            text = buttonLabel,
                            fontFamily = FredokaFontFamily,
                            fontSize = 15.5.sp,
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

private fun formatMegabytes(bytes: Long): String {
    val mb = bytes.coerceAtLeast(0L) / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}

