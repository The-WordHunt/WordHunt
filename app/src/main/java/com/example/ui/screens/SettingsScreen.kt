package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.example.BuildConfig
import com.example.R
import com.example.data.ads.RewardedAdState
import com.example.data.remote.cdn.OfflineDictStatus
import com.example.domain.model.HighlighterPreferences
import com.example.domain.model.ReadingFontOption
import com.example.domain.model.ReadingPaperTheme
import com.example.ui.CdnRefreshStatus
import com.example.ui.CdnRefreshUiState
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.ClayIconButton
import com.example.ui.components.EditorialDoubleRule
import com.example.ui.components.HeaderBackButton
import com.example.ui.components.NoOverscroll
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
import com.example.ui.theme.swatchColor
import com.example.ui.theme.toFontFamily
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    isDarkTheme: Boolean,
    activeReadingTheme: ReadingPaperTheme = ReadingPaperTheme.DEFAULT,
    activeReadingFont: ReadingFontOption = ReadingFontOption.DEFAULT,
    highlighterPreferences: HighlighterPreferences = HighlighterPreferences.DEFAULT,
    offlineDictStatus: OfflineDictStatus = OfflineDictStatus(),
    onDownloadOfflineDict: () -> Unit = {},
    onStopOfflineDict: () -> Unit = {},
    onCancelOfflineDict: () -> Unit = {},
    cdnRefreshState: CdnRefreshUiState = CdnRefreshUiState(),
    onRefreshCdnData: (onFeedback: (String) -> Unit) -> Unit = {},
    onToggleDarkTheme: (Boolean) -> Unit,
    onSelectReadingTheme: (ReadingPaperTheme) -> Unit = {},
    onSelectReadingFont: (ReadingFontOption) -> Unit = {},
    onUpdateHighlighterPreferences: (HighlighterPreferences) -> Unit = {},
    rewardedAdState: RewardedAdState = RewardedAdState.Idle,
    onWatchTestAd: (onFeedback: (String) -> Unit) -> Unit = {},
    onReloadTestAd: () -> Unit = {},
    signedInEmail: String? = null,
    onOpenDeleteAccount: () -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var showThemePicker by remember { mutableStateOf(false) }
    var showFontPicker by remember { mutableStateOf(false) }
    var showHighlighterPicker by remember { mutableStateOf(false) }
    var showAttributionDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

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

                        FullWidthHighlighterStyleButton(
                            highlighterPreferences = highlighterPreferences,
                            activeTheme = activeReadingTheme,
                            isDarkTheme = isDarkTheme,
                            onClick = { showHighlighterPicker = true }
                        )

                        // Offline Dictionary packs downloader with live progress bar
                        OfflineDictionaryCard(
                            status = offlineDictStatus,
                            onDownload = onDownloadOfflineDict,
                            onStop = onStopOfflineDict,
                            onCancel = onCancelOfflineDict
                        )

                        // Manual CDN content refresh (checks latest manifest bypassing cache TTL)
                        CdnRefreshCard(
                            state = cdnRefreshState,
                            onRefresh = {
                                onRefreshCdnData { message ->
                                    scope.launch {
                                        snackbarHostState.currentSnackbarData?.dismiss()
                                        snackbarHostState.showSnackbar(
                                            message = message,
                                            duration = SnackbarDuration.Short
                                        )
                                    }
                                }
                            }
                        )

                        // Test Rewarded Ad card (official Google test unit only)
                        val adStatusText = when (rewardedAdState) {
                            RewardedAdState.Idle -> stringResource(R.string.settings_test_ad_status_idle)
                            RewardedAdState.Loading -> stringResource(R.string.settings_test_ad_status_loading)
                            RewardedAdState.Ready -> stringResource(R.string.settings_test_ad_status_ready)
                            RewardedAdState.Showing -> stringResource(R.string.settings_test_ad_status_showing)
                            is RewardedAdState.Unavailable -> rewardedAdState.issue.title
                        }
                        val adStatusColor = when (rewardedAdState) {
                            RewardedAdState.Ready -> OnClayGreenContainer
                            is RewardedAdState.Unavailable -> OnClayRedContainer
                            else -> OnClayBlueContainer
                        }
                        val adStatusBg = when (rewardedAdState) {
                            RewardedAdState.Ready -> ClayGreenContainer
                            is RewardedAdState.Unavailable -> ClayRedContainer
                            else -> ClayBlueContainer
                        }
                        val adStatusBorder = when (rewardedAdState) {
                            RewardedAdState.Ready -> ClayGreen.copy(alpha = 0.4f)
                            is RewardedAdState.Unavailable -> ClayRed.copy(alpha = 0.4f)
                            else -> ClayBlue.copy(alpha = 0.4f)
                        }
                        ClayCard(
                            topColor = ClayWhite,
                            bottomColor = ClayBlueContainer.copy(alpha = 0.42f),
                            lipColor = ClayWhiteLip,
                            cornerRadius = 22.dp,
                            lipHeight = 5.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_test_ad_card")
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
                                        color = adStatusBg,
                                        border = BorderStroke(1.dp, adStatusBorder),
                                        modifier = Modifier.size(46.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.OndemandVideo,
                                                contentDescription = null,
                                                tint = adStatusColor,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_test_ad_title),
                                            fontFamily = FredokaFontFamily,
                                            fontSize = 18.sp,
                                            color = ClayInk
                                        )
                                        Text(
                                            text = stringResource(R.string.settings_test_ad_desc, adStatusText),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ClayMutedInk
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ClayButton(
                                        onClick = {
                                            onWatchTestAd { message ->
                                                scope.launch {
                                                    snackbarHostState.currentSnackbarData?.dismiss()
                                                    snackbarHostState.showSnackbar(
                                                        message = message,
                                                        duration = SnackbarDuration.Short
                                                    )
                                                }
                                            }
                                        },
                                        topColor = ClayBlueTop,
                                        baseColor = ClayBlue,
                                        lipColor = ClayBlueLip,
                                        cornerRadius = 16.dp,
                                        lipHeight = 4.dp,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 50.dp)
                                            .testTag("settings_test_ad_button")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.OndemandVideo,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(19.dp)
                                            )
                                            Text(
                                                text = stringResource(R.string.settings_test_ad_button),
                                                fontFamily = FredokaFontFamily,
                                                fontSize = 15.5.sp,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    ClayButton(
                                        onClick = onReloadTestAd,
                                        topColor = ClayWhite,
                                        baseColor = ClaySoftTray,
                                        lipColor = ClayBorder,
                                        contentColor = ClayInk,
                                        cornerRadius = 16.dp,
                                        lipHeight = 4.dp,
                                        modifier = Modifier
                                            .size(50.dp)
                                            .testTag("settings_test_ad_reload_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = stringResource(R.string.settings_test_ad_reload_desc),
                                            tint = ClayInk,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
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
                                onClick = onOpenDeleteAccount,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 68.dp)
                                    .testTag("settings_delete_account_card")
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
                                            color = ClayInk,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.settings_delete_account_open_row_desc,
                                                signedInEmail
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ClayMutedInk,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = ClayRed,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                        }

                        // Content Attribution row (CC BY-SA 4.0 & open-data credits)
                        ClayCard(
                            topColor = ClayWhite,
                            bottomColor = ClayCardBottom,
                            lipColor = ClayWhiteLip,
                            cornerRadius = 22.dp,
                            lipHeight = 4.dp,
                            onClick = { showAttributionDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 68.dp)
                                .testTag("settings_attribution_card")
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
                                    color = ClayBlueContainer,
                                    border = BorderStroke(1.dp, ClayBlue.copy(alpha = 0.35f)),
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Outlined.Info,
                                            contentDescription = null,
                                            tint = OnClayBlueContainer,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.open_data_credits_title),
                                        fontFamily = FredokaFontFamily,
                                        fontSize = 17.sp,
                                        color = ClayInk,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(R.string.open_data_credits_subtitle),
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

    if (showHighlighterPicker) {
        HighlighterStylePickerDialog(
            activePreferences = highlighterPreferences,
            activeTheme = activeReadingTheme,
            activeFont = activeReadingFont,
            isDarkTheme = isDarkTheme,
            onSave = { updated ->
                onUpdateHighlighterPreferences(updated)
                showHighlighterPicker = false
            },
            onDismiss = { showHighlighterPicker = false }
        )
    }

    if (showAttributionDialog) {
        ContentAttributionDialog(
            onDismiss = { showAttributionDialog = false }
        )
    }
}

@Composable
private fun ContentAttributionDialog(
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ClayCard(
            topColor = ClayWhite,
            bottomColor = ClayCardBottom,
            lipColor = ClayWhiteLip,
            cornerRadius = 28.dp,
            lipHeight = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(horizontal = 20.dp)
                .testTag("settings_attribution_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = ClayBlueContainer,
                        border = BorderStroke(1.dp, ClayBlue.copy(alpha = 0.35f)),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = OnClayBlueContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.open_data_credits_title),
                        fontFamily = FredokaFontFamily,
                        fontSize = 20.sp,
                        color = ClayInk,
                        modifier = Modifier.weight(1f)
                    )
                    ClayIconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("settings_attribution_close_icon")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.open_data_credits_close_cd),
                            tint = ClayMutedInk,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.open_data_credits_summary),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ClayInk
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ClaySoftTray,
                        border = BorderStroke(1.dp, ClayBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.open_data_credits_cc_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = ClayMutedInk,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                ClayButton(
                    onClick = onDismiss,
                    topColor = ClayBlueTop,
                    baseColor = ClayBlue,
                    lipColor = ClayBlueLip,
                    cornerRadius = 16.dp,
                    lipHeight = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("settings_attribution_got_it_button")
                ) {
                    Text(
                        text = stringResource(R.string.open_data_credits_close),
                        fontFamily = FredokaFontFamily,
                        fontSize = 16.sp,
                        color = Color.White
                    )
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
private fun FullWidthHighlighterStyleButton(
    highlighterPreferences: HighlighterPreferences,
    activeTheme: ReadingPaperTheme,
    isDarkTheme: Boolean,
    onClick: () -> Unit
) {
    val safePrefs = remember(highlighterPreferences) { highlighterPreferences.sanitized() }
    val palette = remember(activeTheme, isDarkTheme) {
        activeTheme.resolvePalette(appDarkTheme = isDarkTheme)
    }
    val hintSwatch = remember(safePrefs) {
        com.example.ui.theme.resolveCustomHighlighterColor(
            hue = safePrefs.hintHue,
            tint = safePrefs.hintTint,
            tone = safePrefs.hintTone,
            shade = safePrefs.hintShade
        )
    }
    val revealSwatch = remember(safePrefs) {
        com.example.ui.theme.resolveCustomHighlighterColor(
            hue = safePrefs.revealerHue,
            tint = safePrefs.revealerTint,
            tone = safePrefs.revealerTone,
            shade = safePrefs.revealerShade
        )
    }
    val hintPct = (safePrefs.hintIntensity * 100f).roundToInt()
    val revealPct = (safePrefs.revealerIntensity * 100f).roundToInt()
    val iconTint = if (revealSwatch.luminance() > 0.44f) Color(0xFF10141C) else Color.White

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
            .testTag("settings_highlighter_button")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Dual overlapping color swatch badge showing Hint & Revealer custom colors
            Box(
                modifier = Modifier.size(46.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = hintSwatch,
                    border = BorderStroke(1.5.dp, ClayWhite),
                    modifier = Modifier
                        .size(28.dp)
                        .align(Alignment.TopStart)
                ) {}
                Surface(
                    shape = CircleShape,
                    color = revealSwatch,
                    border = BorderStroke(1.5.dp, ClayWhite),
                    modifier = Modifier
                        .size(28.dp)
                        .align(Alignment.BottomEnd)
                        .offset(x = (-1).dp, y = (-1).dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_highlighter_title),
                    fontFamily = FredokaFontFamily,
                    fontSize = 18.sp,
                    color = ClayInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Hint $hintPct% · Reveal $revealPct% · Device only",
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
private fun CdnRefreshCard(
    state: CdnRefreshUiState,
    onRefresh: () -> Unit
) {
    val isRefreshing = state.isRefreshing
    val isUpdated = state.status == CdnRefreshStatus.UPDATED
    val isError = state.status == CdnRefreshStatus.OFFLINE || state.status == CdnRefreshStatus.ERROR

    val badgeBg = when {
        isUpdated -> ClayGreenContainer
        isError -> ClayRedContainer
        else -> ClayBlueContainer
    }
    val badgeBorder = when {
        isUpdated -> ClayGreen.copy(alpha = 0.4f)
        isError -> ClayRed.copy(alpha = 0.4f)
        else -> ClayBlue.copy(alpha = 0.4f)
    }
    val badgeTint = when {
        isUpdated -> OnClayGreenContainer
        isError -> OnClayRedContainer
        else -> OnClayBlueContainer
    }
    val cardBottomColor = when {
        isUpdated -> ClayGreenContainer.copy(alpha = 0.4f)
        isError -> ClayRedContainer.copy(alpha = 0.35f)
        else -> ClayCardBottom
    }

    val descriptionText = if (!state.contentVersion.isNullOrBlank()) {
        stringResource(R.string.settings_cdn_refresh_desc_version, state.contentVersion)
    } else {
        stringResource(R.string.settings_cdn_refresh_desc)
    }

    val statusLine = when (state.status) {
        CdnRefreshStatus.REFRESHING -> stringResource(R.string.settings_cdn_refresh_checking)
        CdnRefreshStatus.UPDATED -> stringResource(
            R.string.settings_cdn_refresh_success,
            state.contentVersion.orEmpty()
        )
        CdnRefreshStatus.OFFLINE -> stringResource(R.string.settings_cdn_refresh_offline)
        CdnRefreshStatus.ERROR -> stringResource(
            R.string.settings_cdn_refresh_failed,
            state.errorDetail ?: "network error"
        )
        CdnRefreshStatus.IDLE -> null
    }
    val statusLineColor = when {
        isUpdated -> OnClayGreenContainer
        isError -> ClayRed
        else -> OnClayBlueContainer
    }

    ClayCard(
        topColor = ClayWhite,
        bottomColor = cardBottomColor,
        lipColor = ClayWhiteLip,
        cornerRadius = 22.dp,
        lipHeight = 5.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_cdn_refresh_card")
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
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = badgeBg,
                    border = BorderStroke(1.dp, badgeBorder),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        when {
                            isRefreshing -> CircularProgressIndicator(
                                color = badgeTint,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(22.dp)
                            )
                            isUpdated -> Icon(
                                imageVector = Icons.Rounded.CloudDone,
                                contentDescription = null,
                                tint = badgeTint,
                                modifier = Modifier.size(24.dp)
                            )
                            else -> Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = badgeTint,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_cdn_refresh_title),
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
                    if (!statusLine.isNullOrBlank()) {
                        Text(
                            text = statusLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusLineColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("settings_cdn_refresh_status")
                        )
                    }
                }
            }

            ClayButton(
                onClick = onRefresh,
                enabled = !isRefreshing,
                topColor = ClayBlueTop,
                baseColor = ClayBlue,
                lipColor = ClayBlueLip,
                cornerRadius = 16.dp,
                lipHeight = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("settings_cdn_refresh_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Text(
                        text = stringResource(
                            if (isRefreshing) R.string.settings_cdn_refresh_checking
                            else R.string.settings_cdn_refresh_button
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

@Composable
private fun OfflineDictionaryCard(
    status: OfflineDictStatus,
    onDownload: () -> Unit,
    onStop: () -> Unit,
    onCancel: () -> Unit
) {
    val isComplete = status.isStatusLoaded && status.isComplete
    val isDownloading = status.isDownloading
    val hasPartial = status.isStatusLoaded && !isComplete && status.downloadedPacks > 0
    val showProgressAndControls = !isComplete && (isDownloading || hasPartial)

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

    val cardBottomColor = when {
        isComplete -> ClayGreenContainer.copy(alpha = 0.4f)
        isDownloading -> ClayBlueContainer.copy(alpha = 0.35f)
        else -> ClayCardBottom
    }

    val descriptionText = when {
        isDownloading -> stringResource(
            R.string.settings_offline_dict_desc_downloading,
            percent
        )
        !status.isStatusLoaded -> "Checking offline dictionary status…"
        isComplete -> stringResource(R.string.settings_offline_dict_desc_ready)
        hasPartial -> stringResource(
            R.string.settings_offline_dict_desc_partial,
            percent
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
            .heightIn(min = 68.dp)
            .testTag("settings_offline_dict_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = badgeBg,
                    border = BorderStroke(1.dp, badgeBorder),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        when {
                            isComplete -> Icon(
                                imageVector = Icons.Rounded.CloudDone,
                                contentDescription = null,
                                tint = badgeTint,
                                modifier = Modifier.size(24.dp)
                            )
                            isDownloading -> AnimatedCloudDownloadIcon(
                                tint = badgeTint,
                                modifier = Modifier.size(28.dp)
                            )
                            else -> Icon(
                                imageVector = Icons.Rounded.CloudDownload,
                                contentDescription = null,
                                tint = badgeTint,
                                modifier = Modifier.size(24.dp)
                            )
                        }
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
                    if (!showProgressAndControls && !isComplete && status.isStatusLoaded && sizeLabel != null) {
                        Text(
                            text = sizeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = OnClayBlueContainer,
                            maxLines = 1
                        )
                    }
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

                when {
                    isComplete -> Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = ClayGreenContainer,
                        border = BorderStroke(1.dp, ClayGreen.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = stringResource(R.string.settings_offline_dict_btn_ready),
                                tint = OnClayGreenContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.settings_offline_dict_btn_ready),
                                fontFamily = FredokaFontFamily,
                                fontSize = 12.sp,
                                color = OnClayGreenContainer,
                                maxLines = 1
                            )
                        }
                    }

                    status.isStatusLoaded && !showProgressAndControls -> ClayIconButton(
                        onClick = onDownload,
                        topColor = ClayBlueTop,
                        baseColor = ClayBlue,
                        lipColor = ClayBlueLip,
                        size = 48.dp,
                        lipHeight = 4.dp,
                        modifier = Modifier.testTag("settings_offline_dict_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDownload,
                            contentDescription = stringResource(R.string.settings_offline_dict_btn_download),
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = showProgressAndControls,
                enter = expandVertically(
                    animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                    expandFrom = Alignment.Top
                ) + fadeIn(tween(durationMillis = 160)),
                exit = shrinkVertically(
                    animationSpec = tween(durationMillis = 160, easing = FastOutLinearInEasing),
                    shrinkTowards = Alignment.Top
                ) + fadeOut(tween(durationMillis = 140, easing = FastOutLinearInEasing))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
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
                                color = OnClayBlueContainer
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
                            color = ClayBlue,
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Cancel aborts and resets partial dictionary packs back to natural 0% phase.
                        ClayButton(
                            onClick = onCancel,
                            topColor = ClayRedTop,
                            baseColor = ClayRed,
                            lipColor = ClayRedLip,
                            contentColor = Color.White,
                            cornerRadius = 16.dp,
                            lipHeight = 4.dp,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_offline_dict_cancel_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.settings_offline_dict_btn_cancel),
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 15.sp,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Stop pauses keeping partial progress and turns directly into Resume.
                        ClayButton(
                            onClick = { if (isDownloading) onStop() else onDownload() },
                            topColor = if (isDownloading) ClayYellow else ClayBlueTop,
                            baseColor = if (isDownloading) Color(0xFFD99000) else ClayBlue,
                            lipColor = if (isDownloading) Color(0xFFA66B00) else ClayBlueLip,
                            contentColor = Color.White,
                            cornerRadius = 16.dp,
                            lipHeight = 4.dp,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag(
                                    if (isDownloading) "settings_offline_dict_stop_button"
                                    else "settings_offline_dict_resume_button"
                                )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isDownloading) Icons.Rounded.Stop else Icons.Rounded.CloudDownload,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(
                                        if (isDownloading) R.string.settings_offline_dict_btn_stop
                                        else R.string.settings_offline_dict_btn_resume
                                    ),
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

/**
 * Cloud download icon with its inner down-arrow looping smoothly downward while downloading.
 */
@Composable
private fun AnimatedCloudDownloadIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "cloud_arrow_loop")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cloud_arrow_progress"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Crisp rounded cloud outline
        val cloudPath = Path().apply {
            moveTo(w * 0.25f, h * 0.68f)
            cubicTo(w * 0.08f, h * 0.68f, w * 0.06f, h * 0.44f, w * 0.23f, h * 0.41f)
            cubicTo(w * 0.25f, h * 0.20f, w * 0.56f, h * 0.16f, w * 0.64f, h * 0.34f)
            cubicTo(w * 0.85f, h * 0.34f, w * 0.94f, h * 0.54f, w * 0.80f, h * 0.66f)
            cubicTo(w * 0.77f, h * 0.68f, w * 0.74f, h * 0.68f, w * 0.71f, h * 0.68f)
        }
        drawPath(
            path = cloudPath,
            color = tint,
            style = Stroke(
                width = w * 0.095f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        // Looping downward arrow sliding smoothly down from inside the cloud
        val arrowAlpha = when {
            progress < 0.2f -> progress / 0.2f
            progress > 0.75f -> ((1f - progress) / 0.25f).coerceIn(0f, 1f)
            else -> 1f
        }
        val travelY = h * (0.34f + progress * 0.34f)
        val cx = w * 0.50f
        val shaftHalf = h * 0.11f
        val headWing = w * 0.11f
        val arrowColor = tint.copy(alpha = arrowAlpha)
        val strokeW = w * 0.09f

        drawLine(
            color = arrowColor,
            start = Offset(cx, travelY - shaftHalf),
            end = Offset(cx, travelY + shaftHalf * 0.7f),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
        val chevronPath = Path().apply {
            moveTo(cx - headWing, travelY + shaftHalf * 0.1f)
            lineTo(cx, travelY + shaftHalf * 0.95f)
            lineTo(cx + headWing, travelY + shaftHalf * 0.1f)
        }
        drawPath(
            path = chevronPath,
            color = arrowColor,
            style = Stroke(
                width = strokeW,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

private fun formatMegabytes(bytes: Long): String {
    val mb = bytes.coerceAtLeast(0L) / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}

