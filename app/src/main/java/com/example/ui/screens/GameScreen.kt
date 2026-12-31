package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.example.R
import com.example.data.remote.WordMeaningState
import com.example.data.remote.firebase.MultiplayerLiveHudState
import com.example.domain.engine.ClueHelperEngine
import com.example.domain.engine.GlobalChallengeEngine
import com.example.domain.engine.GlobalChallengeSpec
import com.example.domain.engine.HuntDifficultyCatalog
import com.example.domain.engine.LevelMasteryTier
import com.example.domain.engine.VsAssistCostQuote
import com.example.domain.model.GameMode
import com.example.domain.model.HuntCoinEconomy
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageSource
import com.example.domain.model.PassageToken
import com.example.domain.model.PuzzleSession
import com.example.domain.model.ReadingPreferences
import com.example.domain.model.SentenceChunk
import com.example.domain.model.TargetWord
import com.example.domain.model.WordClueKind
import com.example.ui.GameUiState
import com.example.ui.LoadingUiState
import com.example.ui.components.BlockingLoadingOverlay
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.ClayCoinIcon
import com.example.ui.components.ClayDialogPill
import com.example.ui.components.ClayDiamondIcon
import com.example.ui.components.LocalRewardFxController
import com.example.ui.components.MinimalPxSlider
import com.example.ui.components.RewardCurrencyType
import com.example.ui.components.RewardFxEvent
import com.example.ui.components.RewardFxHost
import com.example.ui.components.RewardFxMath
import com.example.ui.components.VsModeStickyClueHeader
import com.example.ui.components.claySurface
import com.example.ui.components.isSystemAnimationDisabled
import com.example.ui.components.rememberRewardFxController
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueContainer
import com.example.ui.theme.ClayBlueLip
import com.example.ui.theme.ClayBlueTileBottom
import com.example.ui.theme.ClayBlueTileLip
import com.example.ui.theme.ClayBlueTop
import com.example.ui.theme.ClayBorder
import com.example.ui.theme.ClayCanvas
import com.example.ui.theme.ClayCardBorder
import com.example.ui.theme.ClayGreen
import com.example.ui.theme.ClayGreenContainer
import com.example.ui.theme.ClayGreenLip
import com.example.ui.theme.ClayGreenTileBottom
import com.example.ui.theme.ClayGreenTileLip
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
import com.example.ui.theme.ClayYellowTileBottom
import com.example.ui.theme.ClayYellowTileLip
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.LocalClayDarkTheme
import com.example.ui.theme.NunitoFontFamily
import com.example.ui.theme.OnClayBlueContainer
import com.example.ui.theme.OnClayGreenContainer
import com.example.ui.theme.OnClayRedContainer
import com.example.ui.theme.OnClayYellowContainer
import com.example.ui.theme.resolvePalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val PdfViewerCanvasBg: Color get() = ClaySoftTray

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun GameScreen(
    gameState: GameUiState,
    elapsedSecondsFlow: StateFlow<Int> = remember { MutableStateFlow(gameState.elapsedSeconds) },
    loadingState: LoadingUiState,
    preferences: ReadingPreferences,
    wordMeaningState: WordMeaningState?,
    onBack: () -> Unit,
    onSaveAndExitHunt: () -> Unit = onBack,
    onDiscardAndExitHunt: () -> Unit = onBack,
    onSaveAndExitLevels: () -> Unit = onBack,
    onDiscardAndExitLevels: () -> Unit = onBack,
    onSaveProgress: () -> Unit = {},
    onWordTapped: (PassageToken) -> Unit,
    onWordLongPressed: (PassageToken) -> Unit,
    onDismissWordMeaning: () -> Unit,
    onUseHint: ((Boolean) -> Unit) -> Unit,
    onWatchAdForHint: ((Boolean) -> Unit) -> Unit = { it(false) },
    onUseClueHelper: ((Boolean) -> Unit) -> Unit = { it(false) },
    onUseClueHelperForTarget: (String?, (Boolean) -> Unit) -> Unit = { _, cb -> cb(false) },
    onWatchAdForClueHelper: (String?, (Boolean) -> Unit) -> Unit = { _, cb -> cb(false) },
    onExactReveal: ((Boolean) -> Unit) -> Unit,
    onWatchAdForExactReveal: ((Boolean) -> Unit) -> Unit = { it(false) },
    onNextPassage: () -> Unit,
    onReplayPassage: () -> Unit,
    onDismissBanner: () -> Unit,
    onUpdateFontSize: (Float) -> Unit,
    multiplayerHud: MultiplayerLiveHudState? = null,
    vsHintQuote: VsAssistCostQuote? = null,
    vsClueQuote: VsAssistCostQuote? = null,
    onForfeitMultiplayer: () -> Unit = {},
    onCancelLoading: () -> Unit = {}
) {
    val session = gameState.session
    var showSettingsPopup by remember { mutableStateOf(false) }
    var showIntroWordsPopup by remember { mutableStateOf(false) }
    var showHuntExitDialog by remember { mutableStateOf(false) }
    var showLevelsExitDialog by remember { mutableStateOf(false) }
    var showGlobalExitDialog by remember { mutableStateOf(false) }
    var showMpForfeitDialog by remember { mutableStateOf(false) }
    var lastIntroSessionSignature by remember { mutableStateOf<String?>(null) }
    var foundToastWord by remember { mutableStateOf<String?>(null) }

    val isLiveDuel = multiplayerHud != null
    val levelsFoundCount = session?.takeIf { it.gameMode == GameMode.LEVELS }?.targetWords?.count { it.found } ?: 0
    val interceptHuntExit = !isLiveDuel && session != null && session.gameMode == GameMode.HUNT && !gameState.isCompleted
    val interceptGlobalExit = !isLiveDuel && session != null && session.gameMode == GameMode.DAILY && !gameState.isCompleted
    val interceptLevelsExit = !isLiveDuel &&
        session != null &&
        session.gameMode == GameMode.LEVELS &&
        !gameState.isCompleted &&
        levelsFoundCount >= 1
    val requestBack: () -> Unit = {
        when {
            isLiveDuel && !gameState.isCompleted -> showMpForfeitDialog = true
            interceptGlobalExit -> showGlobalExitDialog = true
            interceptHuntExit -> showHuntExitDialog = true
            interceptLevelsExit -> showLevelsExitDialog = true
            else -> onBack()
        }
    }
    BackHandler(enabled = (isLiveDuel && !gameState.isCompleted) || interceptGlobalExit || interceptHuntExit || interceptLevelsExit) {
        when {
            isLiveDuel -> showMpForfeitDialog = true
            interceptGlobalExit -> showGlobalExitDialog = true
            interceptHuntExit -> showHuntExitDialog = true
            interceptLevelsExit -> showLevelsExitDialog = true
        }
    }

    val wrongShakeX = remember { Animatable(0f) }
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val shouldProtectReading = session != null && !gameState.isCompleted

    DisposableEffect(context, shouldProtectReading) {
        val window = context.findActivity()?.window
        if (shouldProtectReading && window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            if (shouldProtectReading && window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                onSaveProgress()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            onSaveProgress()
        }
    }

    val sessionSignature = remember(session?.document?.id, session?.targetWords?.firstOrNull()?.id) {
        if (session == null) null else "${session.document.id}_${session.targetWords.joinToString(",") { it.id }}"
    }

    LaunchedEffect(sessionSignature, isLiveDuel) {
        if (sessionSignature != null && sessionSignature != lastIntroSessionSignature) {
            lastIntroSessionSignature = sessionSignature
            if (!gameState.isCompleted && !isLiveDuel) {
                showIntroWordsPopup = true
            }
        }
    }

    LaunchedEffect(gameState.lastFoundWord, session?.targetWords?.count { it.found }) {
        val word = gameState.lastFoundWord
        if (word != null) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            foundToastWord = word
            delay(1300)
            foundToastWord = null
        }
    }

    LaunchedEffect(gameState.wrongTokenId) {
        if (gameState.wrongTokenId != null) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            wrongShakeX.snapTo(0f)
            wrongShakeX.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 200
                    -6f at 40
                    6f at 85
                    -4f at 130
                    3f at 170
                    0f at 200
                }
            )
        }
    }

    val isDarkTheme = LocalClayDarkTheme.current
    val activePaperTheme = preferences.activeReadingTheme
    val activeFontOption = preferences.activeReadingFont
    val readerPalette = remember(activePaperTheme, isDarkTheme) {
        activePaperTheme.resolvePalette(appDarkTheme = isDarkTheme)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(readerPalette.backdrop)
    ) {
        if (session == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text("Select a passage to begin.", style = MaterialTheme.typography.bodyLarge, color = readerPalette.ink)
            }
        } else if (multiplayerHud != null) {
            val activeTarget = session.targetWords.getOrNull(
                multiplayerHud.currentRoundIndex.coerceIn(0, (session.targetWords.size - 1).coerceAtLeast(0))
            )
            Column(modifier = Modifier.fillMaxSize()) {
                VsModeStickyClueHeader(
                    hud = multiplayerHud,
                    activeTarget = activeTarget,
                    clueHelperRevealedIds = gameState.clueHelperRevealedIds,
                    hasActiveHint = gameState.hasActiveHint,
                    hintQuote = vsHintQuote,
                    clueQuote = vsClueQuote,
                    onBack = requestBack,
                    onOpenSettings = { showSettingsPopup = true },
                    onUseHint = { onUseHint { } },
                    onUseClueHelper = { onUseClueHelper { } }
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .offset { IntOffset(wrongShakeX.value.roundToInt(), 0) }
                ) {
                    NativePaperPassageReader(
                        session = session,
                        fontSizeSp = preferences.fontSizeSp,
                        paperTheme = activePaperTheme,
                        fontOption = activeFontOption,
                        highlighterPreferences = preferences.highlighterPreferences,
                        activeHintTokenIds = gameState.activeHintTokenIds,
                        wrongTokenId = gameState.wrongTokenId,
                        onWordTapped = onWordTapped,
                        onWordLongPressed = onWordLongPressed,
                        useExternalTopHeader = true,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        } else {
            // Native RecyclerView + StaticLayout Warm Paper Reader with crisp reflowable px text
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset { IntOffset(wrongShakeX.value.roundToInt(), 0) }
            ) {
                NativePaperPassageReader(
                    session = session,
                    fontSizeSp = preferences.fontSizeSp,
                    paperTheme = activePaperTheme,
                    fontOption = activeFontOption,
                    highlighterPreferences = preferences.highlighterPreferences,
                    activeHintTokenIds = gameState.activeHintTokenIds,
                    wrongTokenId = gameState.wrongTokenId,
                    onWordTapped = onWordTapped,
                    onWordLongPressed = onWordLongPressed,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Bouncy Word-Found Celebration Pill
        AnimatedVisibility(
            visible = foundToastWord != null && !gameState.isCompleted,
            enter = scaleIn(
                initialScale = 0.78f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
            ) + fadeIn(),
            exit = scaleOut(targetScale = 0.85f) + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 14.dp)
        ) {
            foundToastWord?.let { word ->
                Surface(
                    shape = CircleShape,
                    color = ClayGreen,
                    border = BorderStroke(1.5.dp, Color.White),
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "FOUND: ${word.uppercase()}",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Status banner auto-dismisses after an ideal readable duration (tapping the pill dismisses immediately)
        val latestOnDismissBanner by rememberUpdatedState(onDismissBanner)
        LaunchedEffect(gameState.statusBanner) {
            val activeBanner = gameState.statusBanner
            if (!activeBanner.isNullOrBlank()) {
                val readDurationMs = ((activeBanner.length * 45L) + 1_800L).coerceIn(3_200L, 5_500L)
                delay(readDurationMs)
                latestOnDismissBanner()
            }
        }
        AnimatedVisibility(
            visible = gameState.statusBanner != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(if (isLiveDuel) Alignment.BottomCenter else Alignment.TopCenter)
                .then(
                    if (isLiveDuel) {
                        Modifier
                            .navigationBarsPadding()
                            .padding(bottom = 20.dp, start = 20.dp, end = 20.dp)
                    } else {
                        Modifier
                            .statusBarsPadding()
                            .padding(top = 66.dp, start = 20.dp, end = 20.dp)
                    }
                )
        ) {
            gameState.statusBanner?.let { banner ->
                Surface(
                    onClick = onDismissBanner,
                    shape = RoundedCornerShape(50),
                    color = ClayWhite.copy(alpha = 0.97f),
                    border = BorderStroke(1.2.dp, ClayBorder),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("game_status_banner")
                        .semantics { contentDescription = "$banner. Tap to dismiss." }
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = banner,
                            style = MaterialTheme.typography.bodySmall,
                            color = ClayInk,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        if (!isLiveDuel) {
            // Floating Top-Left Squishy Clay Back Button
            FloatingCornerCircleButton(
                onClick = requestBack,
                accentTint = ClayBlue,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(start = 12.dp, top = 10.dp)
                    .testTag("game_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = ClayInk,
                    modifier = Modifier.size(22.dp)
                )
            }

            // Floating Top-Right Squishy Clay Settings Gear
            FloatingCornerCircleButton(
                onClick = { showSettingsPopup = true },
                accentTint = ClayRed,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(end = 14.dp, top = 12.dp)
                    .testTag("game_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Words & Game Settings",
                    tint = ClayInk,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        if (loadingState.isLoading) {
            BlockingLoadingOverlay(
                statusText = loadingState.statusText,
                onCancel = onCancelLoading,
                backdropColor = readerPalette.backdrop
            )
        }
    }

    if (showIntroWordsPopup && session != null && !loadingState.isLoading) {
        TargetWordsIntroDialog(
            session = session,
            onDismiss = { showIntroWordsPopup = false }
        )
    }

    val rootFxController = LocalRewardFxController.current

    if (showSettingsPopup && session != null) {
        val liveElapsedSeconds by elapsedSecondsFlow.collectAsStateWithLifecycle()
        GameSettingsGearDialog(
            gameState = gameState,
            elapsedSeconds = multiplayerHud?.elapsedMatchSeconds ?: liveElapsedSeconds,
            session = session,
            preferences = preferences,
            multiplayerHud = multiplayerHud,
            vsHintQuote = vsHintQuote,
            vsClueQuote = vsClueQuote,
            onDismiss = { showSettingsPopup = false },
            onUseHint = {
                onUseHint { succeeded ->
                    if (succeeded) {
                        if (session.gameMode == GameMode.LEVELS) {
                            rootFxController.emit(
                                RewardFxEvent.SpendTick(RewardCurrencyType.COIN, amount = 0)
                            )
                        }
                        showSettingsPopup = false
                    }
                }
            },
            onWatchAdForHint = {
                onWatchAdForHint { succeeded ->
                    if (succeeded) showSettingsPopup = false
                }
            },
            onUseClueHelper = {
                onUseClueHelper { succeeded ->
                    if (succeeded && session.gameMode == GameMode.LEVELS) {
                        rootFxController.emit(
                            RewardFxEvent.SpendTick(RewardCurrencyType.COIN, amount = 0)
                        )
                    }
                }
            },
            onUseClueHelperForTarget = { targetId, onApplied ->
                onUseClueHelperForTarget(targetId) { succeeded ->
                    if (succeeded && session.gameMode == GameMode.LEVELS) {
                        rootFxController.emit(
                            RewardFxEvent.SpendTick(RewardCurrencyType.COIN, amount = 0)
                        )
                    }
                    onApplied(succeeded)
                }
            },
            onWatchAdForClueHelper = { targetId, onApplied ->
                onWatchAdForClueHelper(targetId) { succeeded ->
                    onApplied(succeeded)
                }
            },
            onExactReveal = {
                onExactReveal { succeeded ->
                    if (succeeded) {
                        if (session.gameMode == GameMode.LEVELS) {
                            rootFxController.emit(
                                RewardFxEvent.SpendTick(RewardCurrencyType.COIN, amount = 0)
                            )
                        }
                        showSettingsPopup = false
                    }
                }
            },
            onWatchAdForExactReveal = {
                onWatchAdForExactReveal { succeeded ->
                    if (succeeded) showSettingsPopup = false
                }
            },
            onNextPassage = {
                showSettingsPopup = false
                onNextPassage()
            },
            onFontSizeChange = onUpdateFontSize
        )
    }

    if (wordMeaningState != null && (session?.gameMode == GameMode.HUNT || session?.gameMode == GameMode.LEVELS)) {
        WordMeaningDialog(
            state = wordMeaningState,
            onDismiss = onDismissWordMeaning
        )
    }

    if (gameState.isCompleted && session != null && !isLiveDuel) {
        VictoryDialog(
            gameState = gameState,
            session = session,
            onNextPassage = onNextPassage,
            onReplay = {
                lastIntroSessionSignature = null
                onReplayPassage()
            },
            onBackToLibrary = onBack
        )
    }

    if (showMpForfeitDialog && isLiveDuel && !gameState.isCompleted) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showMpForfeitDialog = false }
        ) {
            ClayCard(
                topColor = ClayWhite,
                bottomColor = ClayWhite,
                lipColor = ClayWhiteLip,
                cornerRadius = 26.dp,
                lipHeight = 5.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("mp_forfeit_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = if (multiplayerHud?.isTvT == true) "Forfeit 2v2 Match?" else "Forfeit Duel?",
                        style = MaterialTheme.typography.titleLarge,
                        color = ClayInk,
                        fontFamily = FredokaFontFamily
                    )
                    Text(
                        text = if (multiplayerHud?.isTvT == true) {
                            "Leaving a live 2v2 match counts as a forfeit for your team."
                        } else {
                            "Leaving a live 1v1 duel counts as a forfeit and awards the match to your friend."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = ClayMutedInk
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ClayDialogPill(
                            label = "Forfeit",
                            onClick = {
                                showMpForfeitDialog = false
                                onForfeitMultiplayer()
                            },
                            containerColor = ClayRedContainer,
                            contentColor = OnClayRedContainer,
                            borderColor = ClayRed.copy(alpha = 0.45f),
                            icon = Icons.Rounded.DeleteOutline,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mp_forfeit_confirm_button")
                        )
                        ClayButton(
                            onClick = { showMpForfeitDialog = false },
                            topColor = ClayBlueTop,
                            baseColor = ClayBlue,
                            lipColor = ClayBlueLip,
                            cornerRadius = 999.dp,
                            lipHeight = 4.dp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mp_forfeit_cancel_button")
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
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Keep Playing",
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 14.5.sp,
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

    if (showGlobalExitDialog && session != null && !gameState.isCompleted) {
        AlertDialog(
            onDismissRequest = { showGlobalExitDialog = false },
            containerColor = ClayWhite,
            title = {
                Text(
                    text = "Leave Global Challenge?",
                    style = MaterialTheme.typography.titleLarge,
                    color = ClayInk
                )
            },
            text = {
                Text(
                    text = "This run already counts as one attempt. If you leave before finishing, your next retry costs 5 💎 (then 10 💎, then locked until 00:00 local time).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ClayMutedInk
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { showGlobalExitDialog = false },
                    modifier = Modifier.testTag("global_exit_stay_button")
                ) {
                    Text("Keep Playing", color = ClayGreen)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showGlobalExitDialog = false
                        onBack()
                    },
                    modifier = Modifier.testTag("global_exit_leave_button")
                ) {
                    Text("Leave Run", color = ClayRed)
                }
            }
        )
    }

    if (showHuntExitDialog && session != null && !gameState.isCompleted) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showHuntExitDialog = false }
        ) {
            ClayCard(
                topColor = ClayWhite,
                bottomColor = ClayWhite,
                lipColor = ClayWhiteLip,
                cornerRadius = 26.dp,
                lipHeight = 5.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hunt_exit_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Leave Hunt?",
                        style = MaterialTheme.typography.titleLarge,
                        color = ClayInk
                    )
                    Text(
                        text = "Save your progress to continue later (up to ${com.example.domain.engine.HuntAdaptiveEngine.MAX_SAVED_HUNTS} saved games), or discard this run.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ClayMutedInk
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ClayButton(
                            onClick = {
                                showHuntExitDialog = false
                                onSaveAndExitHunt()
                            },
                            topColor = ClayGreenTop,
                            baseColor = ClayGreen,
                            lipColor = ClayGreenLip,
                            cornerRadius = 999.dp,
                            lipHeight = 4.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("hunt_exit_save_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BookmarkAdded,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Save & Exit",
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 15.5.sp,
                                    color = Color.White
                                )
                            }
                        }
                        ClayDialogPill(
                            label = "Keep Playing",
                            onClick = { showHuntExitDialog = false },
                            containerColor = ClayBlueContainer,
                            contentColor = OnClayBlueContainer,
                            borderColor = ClayBlue.copy(alpha = 0.45f),
                            icon = Icons.Rounded.PlayArrow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("hunt_exit_keep_playing_button")
                        )
                        ClayDialogPill(
                            label = "Discard & Exit",
                            onClick = {
                                showHuntExitDialog = false
                                onDiscardAndExitHunt()
                            },
                            containerColor = ClayRedContainer,
                            contentColor = OnClayRedContainer,
                            borderColor = ClayRed.copy(alpha = 0.45f),
                            icon = Icons.Rounded.DeleteOutline,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("hunt_exit_discard_button")
                        )
                    }
                }
            }
        }
    }

    if (showLevelsExitDialog && session != null && !gameState.isCompleted) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showLevelsExitDialog = false }
        ) {
            ClayCard(
                topColor = ClayWhite,
                bottomColor = ClayWhite,
                lipColor = ClayWhiteLip,
                cornerRadius = 26.dp,
                lipHeight = 5.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("levels_exit_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Leave Level ${session.levelSpec.levelNumber}?",
                        style = MaterialTheme.typography.titleLarge,
                        color = ClayInk
                    )
                    val totalTargets = session.targetWords.size
                    Text(
                        text = "You found $levelsFoundCount of $totalTargets words. Save your progress to pick up right here later, or exit without saving.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ClayMutedInk
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ClayButton(
                            onClick = {
                                showLevelsExitDialog = false
                                onSaveAndExitLevels()
                            },
                            topColor = ClayGreenTop,
                            baseColor = ClayGreen,
                            lipColor = ClayGreenLip,
                            cornerRadius = 999.dp,
                            lipHeight = 4.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("levels_exit_save_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BookmarkAdded,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Save & Exit",
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 15.5.sp,
                                    color = Color.White
                                )
                            }
                        }
                        ClayDialogPill(
                            label = "Keep Playing",
                            onClick = { showLevelsExitDialog = false },
                            containerColor = ClayBlueContainer,
                            contentColor = OnClayBlueContainer,
                            borderColor = ClayBlue.copy(alpha = 0.45f),
                            icon = Icons.Rounded.PlayArrow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("levels_exit_keep_playing_button")
                        )
                        ClayDialogPill(
                            label = "Don't Save",
                            onClick = {
                                showLevelsExitDialog = false
                                onDiscardAndExitLevels()
                            },
                            containerColor = ClayRedContainer,
                            contentColor = OnClayRedContainer,
                            borderColor = ClayRed.copy(alpha = 0.45f),
                            icon = Icons.Rounded.DeleteOutline,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("levels_exit_dont_save_button")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingCornerCircleButton(
    onClick: () -> Unit,
    accentTint: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.91f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "floating_clay_circle_scale"
    )
    val pressOffsetY by animateDpAsState(
        targetValue = if (isPressed) 2.dp else 0.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "floating_clay_circle_offset"
    )
    val skyTint = remember { Color(0xFF91C0FF) }
    val clayTint = remember(accentTint) { lerp(skyTint, accentTint, 0.24f) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = pressOffsetY.toPx()
            }
            .claySurface(
                cornerRadius = 24.dp,
                topColor = ClayWhite,
                bottomColor = ClayCanvas,
                shadowColor = clayTint,
                borderColor = ClayCardBorder,
                shadowBlurRadius = 12.dp,
                shadowOffsetY = 5.dp,
                shadowAlpha = 0.38f,
                bottomShadeAlpha = 0.44f,
                topHighlightAlpha = 0.92f,
                isLightFill = true,
                borderWidth = 1.1.dp
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        content()
    }
}


@Immutable
internal data class ReadingChunkBlock(
    val sentences: List<SentenceChunk>,
    val startsNewParagraph: Boolean,
    val hasShrinkGapBefore: Boolean,
    val tokenIds: Set<String>
)

/**
 * Automatically splits raw passages (even giant single-paragraph 20,000-word texts)
 * into lazy 4-5 sentence chunks while preserving paragraph breaks cleanly.
 */
internal fun splitSentencesIntoReadingChunks(
    sentences: List<SentenceChunk>,
    maxSentencesPerChunk: Int = 5
): List<ReadingChunkBlock> {
    if (sentences.isEmpty()) return emptyList()
    val safeMax = maxSentencesPerChunk.coerceIn(3, 6)
    val paragraphs = sentences.groupBy { it.paragraphIndex }.values.toList()
    val blocks = mutableListOf<ReadingChunkBlock>()
    var previousGlobalSentenceIdx: Int? = null

    for (paraSentences in paragraphs) {
        val subChunks = if (paraSentences.size <= safeMax) {
            listOf(paraSentences)
        } else {
            val step = if (paraSentences.size % safeMax == 1 && safeMax >= 5) safeMax - 1 else safeMax
            paraSentences.chunked(step)
        }

        subChunks.forEachIndexed { subIdx, slice ->
            val firstIdx = slice.first().index
            val hasShrinkGap = previousGlobalSentenceIdx != null && firstIdx > previousGlobalSentenceIdx + 1
            val chunkTokenIds = buildSet(slice.size * 16) {
                for (sentence in slice) {
                    for (token in sentence.tokens) {
                        add(token.id)
                    }
                }
            }
            blocks.add(
                ReadingChunkBlock(
                    sentences = slice,
                    startsNewParagraph = (subIdx == 0 && blocks.isNotEmpty()),
                    hasShrinkGapBefore = hasShrinkGap,
                    tokenIds = chunkTokenIds
                )
            )
            previousGlobalSentenceIdx = slice.last().index
        }
    }
    return blocks
}

@Composable
private fun TargetWordsIntroDialog(
    session: PuzzleSession,
    onDismiss: () -> Unit
) {
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { latestOnDismiss() } },
            contentAlignment = Alignment.Center
        ) {
            ClayCard(
                cornerRadius = 28.dp,
                lipHeight = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .widthIn(max = 520.dp)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .testTag("target_intro_dialog")
            ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = when (session.gameMode) {
                                GameMode.LEVELS -> "Level ${session.levelSpec.levelNumber}"
                                GameMode.DAILY -> "Daily Challenge · Direct · ${GlobalChallengeSpec.CLUE_COUNT} Clues"
                                GameMode.HUNT -> session.document.theme.label
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = ClayBlue
                        )
                        Text(
                            text = "Words to Hunt (${session.targetWords.size})",
                            style = MaterialTheme.typography.headlineMedium,
                            color = ClayInk
                        )
                    }
                }

                Text(
                    text = if (session.gameMode == GameMode.HUNT || session.gameMode == GameMode.LEVELS) {
                        "Memorize or note these clues, then tap matching words on the page. Tip: Long-press any word anytime to learn its meaning!"
                    } else {
                        "Memorize or note these clues, then tap the matching words inside the reading page. Open the top-right gear anytime to view them again."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = ClayMutedInk
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    session.targetWords.forEachIndexed { idx, target ->
                        TargetWordPopupRow(target = target, index = idx)
                    }
                }

                ClayButton(
                    onClick = onDismiss,
                    topColor = ClayBlueTop,
                    baseColor = ClayBlue,
                    lipColor = ClayBlueLip,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("start_reading_button")
                ) {
                    Text(
                        text = "Start Reading",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun GameSettingsGearDialog(
    gameState: GameUiState,
    elapsedSeconds: Int,
    session: PuzzleSession,
    preferences: ReadingPreferences,
    multiplayerHud: MultiplayerLiveHudState? = null,
    vsHintQuote: VsAssistCostQuote? = null,
    vsClueQuote: VsAssistCostQuote? = null,
    onDismiss: () -> Unit,
    onUseHint: () -> Unit,
    onWatchAdForHint: () -> Unit = {},
    onUseClueHelper: () -> Unit,
    onUseClueHelperForTarget: (String?, (Boolean) -> Unit) -> Unit = { _, cb -> cb(false) },
    onWatchAdForClueHelper: (String?, (Boolean) -> Unit) -> Unit = { _, cb -> cb(false) },
    onExactReveal: () -> Unit,
    onWatchAdForExactReveal: () -> Unit = {},
    onNextPassage: () -> Unit,
    onFontSizeChange: (Float) -> Unit
) {
    val foundCount = session.targetWords.count { it.found }
    val totalCount = session.targetWords.size
    var sliderFontSize by remember {
        mutableFloatStateOf(preferences.fontSizeSp)
    }
    var showConfirmExactReveal by remember { mutableStateOf(false) }
    var clueHelperSelectMode by remember { mutableStateOf(false) }
    var clueSelectInfoMessage by remember { mutableStateOf<String?>(null) }

    val commitFontSizeIfNeeded = { targetSize: Float ->
        if (abs(targetSize - preferences.fontSizeSp) > 0.05f) {
            onFontSizeChange(targetSize)
        }
    }

    val closeDialog = {
        commitFontSizeIfNeeded(sliderFontSize)
        onDismiss()
    }

    val latestCloseDialog by rememberUpdatedState(closeDialog)
    Dialog(
        onDismissRequest = closeDialog,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { latestCloseDialog() } },
            contentAlignment = Alignment.Center
        ) {
            ClayCard(
                cornerRadius = 28.dp,
                lipHeight = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 20.dp)
                    .widthIn(max = 540.dp)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .testTag("settings_popup_dialog")
            ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 640.dp)
                    .clip(RoundedCornerShape(28.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (session.isJourneyMode) {
                                "Level ${session.levelSpec.levelNumber}"
                            } else {
                                session.document.theme.label
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = ClayInk
                        )
                        Text(
                            text = if (session.gameMode == GameMode.LEVELS) {
                                "$foundCount/$totalCount found · ${gameState.score} pts · ${formatElapsed(elapsedSeconds)}"
                            } else {
                                "$foundCount/$totalCount found · ${gameState.score} pts · ${formatElapsed(elapsedSeconds)} · ${session.visibleWordCount}w"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = ClayMutedInk
                        )
                    }
                    IconButton(
                        onClick = closeDialog,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = ClayInk
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .clipToBounds()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {

                if (multiplayerHud != null) {
                    val activeIdx = multiplayerHud.currentRoundIndex
                        .coerceIn(0, (session.targetWords.size - 1).coerceAtLeast(0))
                    val activeTarget = session.targetWords.getOrNull(activeIdx)
                    Text(
                        text = "ACTIVE CLUE (${activeIdx + 1}/${session.targetWords.size.coerceAtLeast(1)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = ClayBlue
                    )
                    if (activeTarget != null) {
                        val isClueSolved = !activeTarget.found && activeTarget.id in gameState.clueHelperRevealedIds
                        TargetWordPopupRow(
                            target = activeTarget,
                            index = activeIdx,
                            solvedClueWord = if (isClueSolved) ClueHelperEngine.buildSolvedClueText(activeTarget) else null,
                            selectableForClue = false,
                            dimmedForClueSelection = false,
                            onSelectForClue = null
                        )
                    }
                } else {
                    Text(
                        text = "TARGET WORDS & CLUES",
                        style = MaterialTheme.typography.labelSmall,
                        color = ClayBlue
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        session.targetWords.forEachIndexed { idx, target ->
                            val isClueSolved = !target.found && target.id in gameState.clueHelperRevealedIds
                            val isEligibleForClue = ClueHelperEngine.isEligibleTarget(
                                target,
                                gameState.clueHelperRevealedIds
                            )
                            val solvedWord = if (isClueSolved) {
                                ClueHelperEngine.buildSolvedClueText(target)
                            } else {
                                null
                            }
                            TargetWordPopupRow(
                                target = target,
                                index = idx,
                                solvedClueWord = solvedWord,
                                selectableForClue = clueHelperSelectMode && isEligibleForClue,
                                dimmedForClueSelection = clueHelperSelectMode && !isEligibleForClue,
                                onSelectForClue = when {
                                    clueHelperSelectMode && isEligibleForClue -> {
                                        {
                                            clueHelperSelectMode = false
                                            if (session.gameMode == GameMode.HUNT && gameState.remainingFreeClueHelpers <= 0) {
                                                onWatchAdForClueHelper(target.id) { _ -> }
                                            } else {
                                                onUseClueHelperForTarget(target.id) { _ -> }
                                            }
                                        }
                                    }
                                    clueHelperSelectMode && !target.found && target.clueKind == WordClueKind.DIRECT -> {
                                        {
                                            clueSelectInfoMessage =
                                                "\"${target.word.uppercase()}\" is already a Direct word. Please tap a highlighted non-direct clue (like Jumbled, Blanks, Synonym, Antonym, Definition, or Context) to reveal its word."
                                        }
                                    }
                                    clueHelperSelectMode && isClueSolved -> {
                                        {
                                            clueSelectInfoMessage =
                                                "This clue is already solved. Please tap another highlighted non-direct clue."
                                        }
                                    }
                                    else -> null
                                }
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = ClayBorder.copy(alpha = 0.6f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = ClayYellowContainer.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, ClayYellow.copy(alpha = 0.55f)),
                            modifier = Modifier.testTag("game_settings_coins_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ClayCoinIcon(size = 15.dp)
                                Text(
                                    text = "${preferences.coins}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OnClayYellowContainer
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = ClayBlueContainer.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, ClayBlue.copy(alpha = 0.45f)),
                            modifier = Modifier.testTag("game_settings_diamonds_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ClayDiamondIcon(size = 14.dp)
                                Text(
                                    text = "${preferences.diamonds}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OnClayBlueContainer
                                )
                            }
                        }
                    }
                }

                val isGlobalDailyMode = session.gameMode == GameMode.DAILY && multiplayerHud == null
                val isHuntMode = (session.gameMode == GameMode.HUNT || session.gameMode == GameMode.DAILY) && multiplayerHud == null
                val hasUnfoundTarget = session.targetWords.any { !it.found }

                if (multiplayerHud != null) {
                    val activeIdx = multiplayerHud.currentRoundIndex
                        .coerceIn(0, (session.targetWords.size - 1).coerceAtLeast(0))
                    val activeTarget = session.targetWords.getOrNull(activeIdx)
                    val isClueSolved = activeTarget != null && activeTarget.id in gameState.clueHelperRevealedIds
                    val canHint = !gameState.isCompleted && activeTarget != null && !gameState.hasActiveHint && vsHintQuote?.allowed != false
                    val canClue = !gameState.isCompleted && activeTarget != null && !isClueSolved && activeTarget.clueKind != WordClueKind.DIRECT && vsClueQuote?.allowed != false
                    val hintLabel = when {
                        gameState.hasActiveHint -> "Find!"
                        vsHintQuote?.usesFreeAllowance == true -> "Hint (Free)"
                        vsHintQuote != null && vsHintQuote.diamondCost > 0 -> "Hint (${vsHintQuote.diamondCost} 💎)"
                        else -> "Hint"
                    }
                    val clueLabel = when {
                        isClueSolved -> "Solved"
                        activeTarget?.clueKind == WordClueKind.DIRECT -> "Direct"
                        vsClueQuote?.usesFreeAllowance == true -> "Clue (Free)"
                        vsClueQuote != null && vsClueQuote.diamondCost > 0 -> "Clue (${vsClueQuote.diamondCost} 💎)"
                        else -> "Clue"
                    }
                    Text(
                        text = "Vs Match LV ${multiplayerHud.difficultyLevel} · Assists stay private · Revealer is OFF.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ClayMutedInk
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PopupClayActionTile(
                            icon = Icons.Rounded.Lightbulb,
                            label = hintLabel,
                            topColor = ClayYellowContainer,
                            bottomColor = ClayYellowTileBottom,
                            lipColor = ClayYellowTileLip,
                            contentTint = OnClayYellowContainer,
                            enabled = canHint,
                            onClick = onUseHint,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hint_button")
                        )
                        PopupClayActionTile(
                            icon = Icons.Rounded.Psychology,
                            label = clueLabel,
                            topColor = ClayGreenContainer,
                            bottomColor = ClayGreenTileBottom,
                            lipColor = ClayGreenTileLip,
                            contentTint = OnClayGreenContainer,
                            enabled = canClue,
                            onClick = {
                                onUseClueHelper()
                                onDismiss()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("clue_helper_button")
                        )
                    }
                } else if (isHuntMode) {
                    val huntLevel = session.levelSpec.levelNumber
                    val coinRange = HuntDifficultyCatalog.coinRangeFor(huntLevel)
                    val quota = gameState.huntAssistQuota
                    val hintsLeft = gameState.remainingFreeHints
                    val cluesLeft = gameState.remainingFreeClueHelpers
                    val revealsLeft = gameState.remainingFreeRevealers
                    val hasEligibleClueTarget = session.targetWords.any {
                        ClueHelperEngine.isEligibleTarget(it, gameState.clueHelperRevealedIds)
                    }
                    val clueLockedByLevel = quota.clueHelpers <= 0
                    val revealLockedByLevel = quota.revealers <= 0
                    val dailyAdCapReached = isGlobalDailyMode &&
                        !GlobalChallengeSpec.canWatchAdAssist(true, gameState.adAssistsUsed)
                    val isHintAdMode = !gameState.isCompleted && hasUnfoundTarget && !gameState.hasActiveHint && hintsLeft == 0
                    val isClueAdMode = !isGlobalDailyMode && !gameState.isCompleted && hasEligibleClueTarget && !clueLockedByLevel && cluesLeft == 0
                    val isRevealAdMode = !gameState.isCompleted && hasUnfoundTarget && !gameState.hasActiveHint && !revealLockedByLevel && revealsLeft == 0
                    val canHint = !gameState.isCompleted && hasUnfoundTarget && !gameState.hasActiveHint &&
                        (hintsLeft > 0 || (isHintAdMode && !dailyAdCapReached))
                    val canClue = !gameState.isCompleted && (
                        clueHelperSelectMode ||
                            (hasEligibleClueTarget && !clueLockedByLevel && (cluesLeft > 0 || isClueAdMode))
                        )
                    val canReveal = !gameState.isCompleted && hasUnfoundTarget && !gameState.hasActiveHint && !revealLockedByLevel &&
                        (revealsLeft > 0 || (isRevealAdMode && !dailyAdCapReached))

                    val hintLabel = when {
                        !hasUnfoundTarget -> "Done"
                        gameState.hasActiveHint -> "Find!"
                        isHintAdMode && dailyAdCapReached -> "Cap ${GlobalChallengeSpec.MAX_AD_ASSISTS_PER_DAY}/${GlobalChallengeSpec.MAX_AD_ASSISTS_PER_DAY}"
                        isHintAdMode -> "Ad +1 Hint"
                        else -> "Hint ($hintsLeft)"
                    }
                    val clueLabel = when {
                        !hasUnfoundTarget -> "Done"
                        clueLockedByLevel -> "LV 1+"
                        clueHelperSelectMode -> "Cancel"
                        !hasEligibleClueTarget -> "No Clues"
                        isClueAdMode -> "Ad +1 Clue"
                        else -> "Clue ($cluesLeft)"
                    }
                    val revealLabel = when {
                        !hasUnfoundTarget -> "Done"
                        revealLockedByLevel -> "LV 5+"
                        gameState.hasActiveHint -> "Find!"
                        isRevealAdMode && dailyAdCapReached -> "Cap ${GlobalChallengeSpec.MAX_AD_ASSISTS_PER_DAY}/${GlobalChallengeSpec.MAX_AD_ASSISTS_PER_DAY}"
                        isRevealAdMode -> "Ad +1 Reveal"
                        else -> "Reveal ($revealsLeft)"
                    }

                    Text(
                        text = when {
                            isGlobalDailyMode ->
                                "Daily Challenge · Direct clues · ${GlobalChallengeSpec.FREE_HINTS} Hints · ${GlobalChallengeSpec.FREE_REVEALERS} Revealers · Ads ${gameState.adAssistsUsed}/${GlobalChallengeSpec.MAX_AD_ASSISTS_PER_DAY}."
                            session.document.source == PassageSource.CUSTOM ->
                                "Hunt LV $huntLevel · Free assists (0 c) · Playground mode (0 c reward)."
                            else ->
                                "Hunt LV $huntLevel · Free assists (0 c) · Coins range ${coinRange.first}–${coinRange.second} c."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = ClayMutedInk
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PopupClayActionTile(
                            icon = if (isHintAdMode) Icons.Rounded.OndemandVideo else Icons.Rounded.Lightbulb,
                            label = hintLabel,
                            topColor = if (isHintAdMode && dailyAdCapReached) ClaySoftTray else ClayYellowContainer,
                            bottomColor = if (isHintAdMode && dailyAdCapReached) ClaySoftTray else ClayYellowTileBottom,
                            lipColor = if (isHintAdMode && dailyAdCapReached) ClayBorder else ClayYellowTileLip,
                            contentTint = if (isHintAdMode && dailyAdCapReached) ClayMutedInk else OnClayYellowContainer,
                            enabled = canHint,
                            onClick = {
                                clueHelperSelectMode = false
                                if (isHintAdMode) onWatchAdForHint() else onUseHint()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag(if (isHintAdMode) "watch_ad_hint_button" else "hint_button")
                        )
                        if (!isGlobalDailyMode) {
                            PopupClayActionTile(
                                icon = when {
                                    clueHelperSelectMode -> Icons.Rounded.Close
                                    isClueAdMode -> Icons.Rounded.OndemandVideo
                                    else -> Icons.Rounded.Psychology
                                },
                                label = clueLabel,
                                topColor = ClayGreenContainer,
                                bottomColor = ClayGreenTileBottom,
                                lipColor = ClayGreenTileLip,
                                contentTint = OnClayGreenContainer,
                                enabled = canClue,
                                onClick = {
                                    clueHelperSelectMode = !clueHelperSelectMode
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag(if (isClueAdMode) "watch_ad_clue_button" else "clue_helper_button")
                            )
                        }
                        PopupClayActionTile(
                            icon = if (isRevealAdMode) Icons.Rounded.OndemandVideo else Icons.Rounded.Visibility,
                            label = revealLabel,
                            topColor = if (isRevealAdMode && dailyAdCapReached) ClaySoftTray else ClayBlueContainer,
                            bottomColor = if (isRevealAdMode && dailyAdCapReached) ClaySoftTray else ClayBlueTileBottom,
                            lipColor = if (isRevealAdMode && dailyAdCapReached) ClayBorder else ClayBlueTileLip,
                            contentTint = if (isRevealAdMode && dailyAdCapReached) ClayMutedInk else OnClayBlueContainer,
                            enabled = canReveal,
                            onClick = {
                                clueHelperSelectMode = false
                                if (isRevealAdMode) onWatchAdForExactReveal() else onExactReveal()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag(if (isRevealAdMode) "watch_ad_revealer_button" else "exact_reveal_button")
                        )
                    }

                    val huntHelperNote = when {
                        clueHelperSelectMode && isClueAdMode ->
                            "Tap a highlighted clue above to watch a test ad and reveal its word."
                        clueHelperSelectMode ->
                            "Tap any highlighted clue above to reveal its exact word."
                        gameState.hasActiveHint ->
                            "Find the highlighted word to unlock the next Hint or Reveal."
                        isGlobalDailyMode && dailyAdCapReached ->
                            "Daily ad cap reached (${GlobalChallengeSpec.MAX_AD_ASSISTS_PER_DAY}/${GlobalChallengeSpec.MAX_AD_ASSISTS_PER_DAY})."
                        isHintAdMode || isClueAdMode || isRevealAdMode ->
                            "Test Ads active · Watch full ad to earn +1 of that assist."
                        else -> null
                    }
                    if (huntHelperNote != null) {
                        Text(
                            text = huntHelperNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = ClayMutedInk
                        )
                    }
                } else if (session.gameMode == GameMode.LEVELS) {
                    val nextHintCost = HuntCoinEconomy.nextLevelsHintCoinCost(gameState.highlighterCount)
                    val nextClueCost = HuntCoinEconomy.nextLevelsClueHelperCoinCost(gameState.clueHelperCount)
                    val nextRevealCost = HuntCoinEconomy.nextLevelsRevealerCoinCost(gameState.revealerCount)
                    val hasEligibleClueTarget = session.targetWords.any {
                        ClueHelperEngine.isEligibleTarget(it, gameState.clueHelperRevealedIds)
                    }
                    val canAffordHint = preferences.coins >= nextHintCost
                    val canAffordClue = preferences.coins >= nextClueCost
                    val canAffordReveal = preferences.coins >= nextRevealCost

                    val canUseHint = !gameState.isCompleted && hasUnfoundTarget && !gameState.hasActiveHint && canAffordHint
                    val canUseClue = !gameState.isCompleted && (
                        clueHelperSelectMode ||
                            (hasEligibleClueTarget && canAffordClue)
                        )
                    val canUseReveal = !gameState.isCompleted && hasUnfoundTarget && !gameState.hasActiveHint && canAffordReveal

                    val hintTitle = when {
                        !hasUnfoundTarget -> "Done"
                        gameState.hasActiveHint -> "Find!"
                        else -> "Hint"
                    }
                    val clueTitle = when {
                        !hasUnfoundTarget -> "Done"
                        clueHelperSelectMode -> "Cancel"
                        !hasEligibleClueTarget -> "No Clues"
                        else -> "Clue"
                    }
                    val revealTitle = when {
                        !hasUnfoundTarget -> "Done"
                        gameState.hasActiveHint -> "Find!"
                        else -> "Reveal"
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LevelsPaidAssistTile(
                            icon = Icons.Rounded.Lightbulb,
                            title = hintTitle,
                            coinCost = nextHintCost,
                            showPrice = hasUnfoundTarget && !gameState.hasActiveHint,
                            affordable = canAffordHint,
                            topColor = ClayYellowContainer,
                            bottomColor = ClayYellowTileBottom,
                            lipColor = ClayYellowTileLip,
                            contentTint = OnClayYellowContainer,
                            enabled = canUseHint,
                            onClick = {
                                clueHelperSelectMode = false
                                onUseHint()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hint_button")
                        )
                        LevelsPaidAssistTile(
                            icon = if (clueHelperSelectMode) Icons.Rounded.Close else Icons.Rounded.Psychology,
                            title = clueTitle,
                            coinCost = nextClueCost,
                            showPrice = hasEligibleClueTarget && !clueHelperSelectMode,
                            affordable = canAffordClue,
                            topColor = ClayGreenContainer,
                            bottomColor = ClayGreenTileBottom,
                            lipColor = ClayGreenTileLip,
                            contentTint = OnClayGreenContainer,
                            enabled = canUseClue,
                            onClick = {
                                clueHelperSelectMode = !clueHelperSelectMode
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("clue_helper_button")
                        )
                        LevelsPaidAssistTile(
                            icon = Icons.Rounded.Visibility,
                            title = revealTitle,
                            coinCost = nextRevealCost,
                            showPrice = hasUnfoundTarget && !gameState.hasActiveHint,
                            affordable = canAffordReveal,
                            topColor = ClayBlueContainer,
                            bottomColor = ClayBlueTileBottom,
                            lipColor = ClayBlueTileLip,
                            contentTint = OnClayBlueContainer,
                            enabled = canUseReveal,
                            onClick = {
                                clueHelperSelectMode = false
                                onExactReveal()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("exact_reveal_button")
                        )
                    }

                    val helperNote = when {
                        clueHelperSelectMode -> "Tap any highlighted clue above to spend $nextClueCost c and reveal its word."
                        gameState.hasActiveHint -> "Find the highlighted word to unlock the next Hint or Reveal."
                        else -> null
                    }
                    if (helperNote != null) {
                        Text(
                            text = helperNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = ClayMutedInk
                        )
                    }
                } else {
                    val nextHintCost = HuntCoinEconomy.nextHintCoinCost(gameState.hintsUsed)
                    val canUseHint = !gameState.isCompleted && hasUnfoundTarget && !gameState.hasActiveHint
                    val hintLabel = when {
                        !hasUnfoundTarget -> "All Found"
                        gameState.hasActiveHint -> "Find Hint"
                        else -> "Hint ($nextHintCost c)"
                    }

                    val revealCost = HuntCoinEconomy.EXACT_REVEAL_DIAMOND_COST
                    val canExactReveal = !gameState.isCompleted && hasUnfoundTarget && !gameState.hasActiveHint
                    val revealLabel = when {
                        !hasUnfoundTarget -> "All Found"
                        gameState.hasActiveHint -> "Find Reveal"
                        else -> "Reveal ($revealCost 💎)"
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PopupClayActionTile(
                            icon = if (canUseHint) Icons.Rounded.MonetizationOn else Icons.Rounded.Lightbulb,
                            label = hintLabel,
                            topColor = ClayYellowContainer,
                            bottomColor = ClayYellowTileBottom,
                            lipColor = ClayYellowTileLip,
                            contentTint = OnClayYellowContainer,
                            enabled = canUseHint,
                            onClick = onUseHint,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hint_button")
                        )

                        PopupClayActionTile(
                            icon = Icons.Rounded.Diamond,
                            label = revealLabel,
                            topColor = ClayBlueContainer,
                            bottomColor = ClayBlueTileBottom,
                            lipColor = ClayBlueTileLip,
                            contentTint = OnClayBlueContainer,
                            enabled = canExactReveal,
                            onClick = { showConfirmExactReveal = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("exact_reveal_button")
                        )
                    }

                    val helperNote = if (gameState.hasActiveHint) {
                        "Find the highlighted word to unlock the next Hint or Reveal."
                    } else {
                        null
                    }
                    if (helperNote != null) {
                        Text(
                            text = helperNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = ClayMutedInk
                        )
                    }
                }

                val isLevelsMode = session.gameMode == GameMode.LEVELS
                val isDailyMode = session.gameMode == GameMode.DAILY
                val showResetFont = sliderFontSize.roundToInt() != 18
                val showNextPassageAction = multiplayerHud == null && !isDailyMode
                if (showResetFont || showNextPassageAction) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (showResetFont) {
                            PopupClayActionTile(
                                icon = Icons.Rounded.RestartAlt,
                                label = "Default 18px",
                                topColor = ClayBlueContainer,
                                bottomColor = ClayBlueTileBottom,
                                lipColor = ClayBlueTileLip,
                                contentTint = ClayBlue,
                                onClick = {
                                    sliderFontSize = 18f
                                    onFontSizeChange(18f)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("font_size_reset_button")
                            )
                        }

                        if (showNextPassageAction) {
                            val canAdvanceLevel = session.levelSpec.levelNumber < preferences.visibleCampaignLevelEnd
                            val nextActionLabel = if (isLevelsMode) "Next Level" else "Next Passage"
                            PopupClayActionTile(
                                icon = Icons.AutoMirrored.Rounded.ArrowForward,
                                label = nextActionLabel,
                                topColor = ClayGreenContainer,
                                bottomColor = ClayGreenTileBottom,
                                lipColor = ClayGreenTileLip,
                                contentTint = OnClayGreenContainer,
                                enabled = !isLevelsMode || canAdvanceLevel,
                                onClick = onNextPassage,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("next_passage_button")
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = ClayBorder.copy(alpha = 0.6f))

                MinimalPxSlider(
                    value = sliderFontSize,
                    onValueChange = { sliderFontSize = it },
                    onValueChangeFinished = { commitFontSizeIfNeeded(sliderFontSize) },
                    label = "Text size",
                    modifier = Modifier.testTag("font_size_slider")
                )
                }
            }
            }
        }
    }

    if (showConfirmExactReveal) {
        val revealCost = HuntCoinEconomy.EXACT_REVEAL_DIAMOND_COST
        AlertDialog(
            onDismissRequest = { showConfirmExactReveal = false },
            containerColor = ClayWhite,
            title = {
                Text(
                    text = "Exact Word Reveal",
                    style = MaterialTheme.typography.titleLarge,
                    color = ClayInk
                )
            },
            text = {
                Text(
                    text = "Spend $revealCost 💎 to highlight the exact location of the next hidden word? This counts as using a hint.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ClayMutedInk
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showConfirmExactReveal = false },
                    modifier = Modifier.testTag("confirm_exact_reveal_cancel")
                ) {
                    Text(
                        text = "Cancel",
                        style = MaterialTheme.typography.labelLarge,
                        color = ClayMutedInk
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmExactReveal = false
                        onExactReveal()
                    },
                    modifier = Modifier.testTag("confirm_exact_reveal_accept")
                ) {
                    Text(
                        text = "Reveal (-$revealCost 💎)",
                        style = MaterialTheme.typography.labelLarge,
                        color = ClayBlue
                    )
                }
            },
            modifier = Modifier.testTag("confirm_exact_reveal_dialog")
        )
    }

    val activeClueInfoMessage = clueSelectInfoMessage
    if (activeClueInfoMessage != null) {
        AlertDialog(
            onDismissRequest = { clueSelectInfoMessage = null },
            containerColor = ClayWhite,
            title = {
                Text(
                    text = "Pick a Non-Direct Clue",
                    style = MaterialTheme.typography.titleLarge,
                    color = ClayInk
                )
            },
            text = {
                Text(
                    text = activeClueInfoMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ClayMutedInk
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { clueSelectInfoMessage = null },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("clue_select_info_ok_button")
                ) {
                    Text(
                        text = "Got It",
                        style = MaterialTheme.typography.labelLarge,
                        color = ClayGreen
                    )
                }
            },
            modifier = Modifier.testTag("clue_select_info_dialog")
        )
    }
}

@Composable
private fun TargetWordPopupRow(
    target: TargetWord,
    index: Int,
    solvedClueWord: String? = null,
    selectableForClue: Boolean = false,
    dimmedForClueSelection: Boolean = false,
    onSelectForClue: (() -> Unit)? = null
) {
    val badgeColor = when (index % 4) {
        0 -> ClayBlue
        1 -> ClayRed
        2 -> ClayYellowLip
        else -> ClayGreen
    }
    val bg = when {
        target.found -> ClayGreenContainer
        selectableForClue -> ClayGreenContainer.copy(alpha = 0.45f)
        solvedClueWord != null -> ClayYellowContainer.copy(alpha = 0.55f)
        else -> ClaySoftTray
    }
    val textColor = if (target.found) OnClayGreenContainer else ClayInk
    val borderStroke = BorderStroke(
        width = if (selectableForClue) 2.dp else 1.dp,
        color = when {
            target.found -> ClayGreen.copy(alpha = 0.35f)
            selectableForClue -> ClayGreen
            solvedClueWord != null -> ClayYellow.copy(alpha = 0.55f)
            else -> ClayBorder.copy(alpha = 0.5f)
        }
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = borderStroke,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (onSelectForClue != null) 48.dp else 0.dp)
            .alpha(if (dimmedForClueSelection) 0.55f else 1f)
            .then(
                if (onSelectForClue != null) {
                    Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onSelectForClue
                        )
                        .testTag("select_clue_target_${target.id}")
                } else {
                    Modifier
                }
            )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (target.found) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Found",
                        tint = ClayGreen,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Surface(
                        shape = CircleShape,
                        color = badgeColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = target.clueKind.tag,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }

                Text(
                    text = if (target.found) target.word.uppercase() else target.clueDisplay,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (target.found || target.clueKind == WordClueKind.DIRECT || target.clueKind == WordClueKind.JUMBLED || target.clueKind == WordClueKind.BLANKS) {
                        FontWeight.SemiBold
                    } else {
                        FontWeight.Normal
                    },
                    color = textColor,
                    textDecoration = if (target.found) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (selectableForClue) {
                    Surface(
                        shape = CircleShape,
                        color = ClayGreen
                    ) {
                        Text(
                            text = "TAP",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = ClayWhite,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (solvedClueWord != null && !target.found) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ClayYellowContainer,
                    border = BorderStroke(1.dp, ClayYellow.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("clue_helper_boost_${target.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Psychology,
                            contentDescription = "Clue solved",
                            tint = ClayYellowLip,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Solved: $solvedClueWord",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = OnClayYellowContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PopupClayActionTile(
    icon: ImageVector,
    label: String,
    topColor: Color,
    bottomColor: Color,
    lipColor: Color,
    contentTint: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ClayCard(
        topColor = if (enabled) topColor else ClaySoftTray,
        bottomColor = if (enabled) bottomColor else ClaySoftTray,
        lipColor = if (enabled) lipColor else ClayWhiteLip,
        cornerRadius = 18.dp,
        lipHeight = 4.dp,
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 50.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (enabled) contentTint else contentTint.copy(alpha = 0.35f),
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) contentTint else contentTint.copy(alpha = 0.4f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LevelsPaidAssistTile(
    icon: ImageVector,
    title: String,
    coinCost: Int,
    showPrice: Boolean,
    affordable: Boolean,
    topColor: Color,
    bottomColor: Color,
    lipColor: Color,
    contentTint: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ClayCard(
        topColor = if (enabled) topColor else ClaySoftTray,
        bottomColor = if (enabled) bottomColor else ClaySoftTray,
        lipColor = if (enabled) lipColor else ClayWhiteLip,
        cornerRadius = 18.dp,
        lipHeight = 4.dp,
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(58.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = if (showPrice) "$title for $coinCost coins" else title,
                    tint = if (enabled) contentTint else contentTint.copy(alpha = 0.38f),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (enabled) contentTint else contentTint.copy(alpha = 0.42f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (showPrice) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    ClayCoinIcon(size = 13.dp)
                    Text(
                        text = "$coinCost",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            !affordable -> ClayRed
                            enabled -> contentTint
                            else -> contentTint.copy(alpha = 0.42f)
                        },
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun VictoryDialog(
    gameState: GameUiState,
    session: PuzzleSession,
    onNextPassage: () -> Unit,
    onReplay: () -> Unit,
    onBackToLibrary: () -> Unit
) {
    val context = LocalContext.current
    val animationsDisabled = remember(context) { isSystemAnimationDisabled(context) }
    val rootFxController = LocalRewardFxController.current
    val dialogFxController = rememberRewardFxController()

    val totalTaps = (session.targetWords.size + gameState.mistakes).coerceAtLeast(1)
    val accuracyPct = ((session.targetWords.size.toFloat() / totalTaps.toFloat()) * 100).toInt()
    val isLevels = session.gameMode == GameMode.LEVELS
    val isDaily = session.gameMode == GameMode.DAILY
    val isCustomPlayground = session.gameMode == GameMode.HUNT && session.document.source == PassageSource.CUSTOM
    val hasAccBonus = accuracyPct >= LevelSpec.HIGH_ACCURACY_BONUS_THRESHOLD
    val hasNoHintBonus = gameState.hintsUsed == 0
    val earnedStars = gameState.lastLevelStarsEarned.coerceIn(0, 5)
    val masteryTier = gameState.lastLevelMasteryTier

    val confettiConfig = remember(
        isLevels,
        gameState.lastLevelIsBestKept,
        masteryTier,
        gameState.unlockedNewBatch,
        isCustomPlayground
    ) {
        RewardFxMath.victoryConfettiConfig(
            isLevels = isLevels,
            isBestKept = gameState.lastLevelIsBestKept,
            isPerfect = masteryTier == LevelMasteryTier.PERFECT,
            unlockedNewBatch = gameState.unlockedNewBatch,
            isCustomPlayground = isCustomPlayground
        )
    }

    val cardScale = remember { Animatable(if (animationsDisabled) 1f else 0.90f) }
    val trophyScale = remember { Animatable(if (animationsDisabled) 1f else 0.48f) }
    val trophyOffsetY = remember { Animatable(if (animationsDisabled) 0f else 18f) }
    val masteryScale = remember { Animatable(if (animationsDisabled) 1f else 0.62f) }
    val masteryAlpha = remember { Animatable(if (animationsDisabled) 1f else 0f) }
    val starScales = remember { List(5) { Animatable(if (animationsDisabled) 1f else 0f) } }
    val starRotations = remember { List(5) { Animatable(if (animationsDisabled) 0f else -14f) } }

    var dialogWidthPx by remember { mutableFloatStateOf(0f) }
    var dialogHeightPx by remember { mutableFloatStateOf(0f) }
    var didFireConfetti by remember { mutableStateOf(false) }
    var didQueueHudArrival by remember { mutableStateOf(false) }

    LaunchedEffect(gameState.coinsEarned, gameState.diamondsEarned) {
        if (didQueueHudArrival) return@LaunchedEffect
        if (gameState.coinsEarned > 0 || gameState.diamondsEarned > 0) {
            didQueueHudArrival = true
            rootFxController.queueHudArrival(
                coins = gameState.coinsEarned,
                diamonds = gameState.diamondsEarned
            )
        }
    }

    LaunchedEffect(animationsDisabled) {
        if (animationsDisabled) return@LaunchedEffect
        launch {
            cardScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        launch {
            trophyScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.50f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        launch {
            trophyOffsetY.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.62f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        if (isLevels && earnedStars > 0) {
            for (idx in 0 until earnedStars) {
                launch {
                    delay(RewardFxMath.STAR_POP_INITIAL_DELAY_MS + idx * RewardFxMath.STAR_POP_STAGGER_MS)
                    launch {
                        starScales[idx].animateTo(
                            targetValue = 1f,
                            animationSpec = spring(
                                dampingRatio = 0.44f,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
                    }
                    starRotations[idx].animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = 0.54f,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                }
            }
            if (masteryTier != LevelMasteryTier.NONE) {
                launch {
                    delay(RewardFxMath.MASTERY_BADGE_DELAY_MS)
                    launch {
                        masteryAlpha.animateTo(1f, animationSpec = tween(durationMillis = 160))
                    }
                    masteryScale.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = 0.52f,
                            stiffness = Spring.StiffnessMedium
                        )
                    )
                }
            }
        }
    }

    LaunchedEffect(dialogWidthPx, dialogHeightPx, animationsDisabled) {
        if (animationsDisabled || didFireConfetti || dialogWidthPx <= 0f || dialogHeightPx <= 0f) {
            return@LaunchedEffect
        }
        didFireConfetti = true
        val cx = dialogWidthPx * 0.5f
        val cy = dialogHeightPx * 0.28f
        dialogFxController.emit(
            RewardFxEvent.BurstConfetti(
                originX = cx,
                originY = cy,
                intensity = confettiConfig.intensity,
                goldenTint = confettiConfig.goldenTint
            )
        )
        if (gameState.coinsEarned > 0 || gameState.diamondsEarned > 0) {
            launch {
                delay(220L)
                val burstOriginY = dialogHeightPx * 0.44f
                if (gameState.coinsEarned > 0) {
                    dialogFxController.emit(
                        RewardFxEvent.BurstCurrency(
                            type = RewardCurrencyType.COIN,
                            amount = gameState.coinsEarned,
                            originX = cx - 28f,
                            originY = burstOriginY,
                            withSparkles = true
                        )
                    )
                }
                if (gameState.diamondsEarned > 0) {
                    dialogFxController.emit(
                        RewardFxEvent.BurstCurrency(
                            type = RewardCurrencyType.DIAMOND,
                            amount = gameState.diamondsEarned,
                            originX = cx + 28f,
                            originY = burstOriginY,
                            withSparkles = true
                        )
                    )
                }
            }
        }
        if (confettiConfig.doubleBurst) {
            delay(210L)
            dialogFxController.emit(
                RewardFxEvent.BurstConfetti(
                    originX = dialogWidthPx * 0.34f,
                    originY = dialogHeightPx * 0.24f,
                    intensity = confettiConfig.intensity,
                    goldenTint = true
                )
            )
            dialogFxController.emit(
                RewardFxEvent.BurstConfetti(
                    originX = dialogWidthPx * 0.66f,
                    originY = dialogHeightPx * 0.24f,
                    intensity = confettiConfig.intensity,
                    goldenTint = true
                )
            )
        }
    }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        val dialogView = LocalView.current
        SideEffect {
            val dialogWindow = (dialogView.parent as? DialogWindowProvider)?.window
            if (dialogWindow != null) {
                WindowCompat.setDecorFitsSystemWindows(dialogWindow, false)
                dialogWindow.setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT
                )
                dialogWindow.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                dialogWindow.setDimAmount(0f)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val attrs = dialogWindow.attributes
                    attrs.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    dialogWindow.attributes = attrs
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val attrs = dialogWindow.attributes
                    attrs.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    dialogWindow.attributes = attrs
                }
            }
        }
        RewardFxHost(
            controller = dialogFxController,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.48f))
                .onGloballyPositioned { coords ->
                    dialogWidthPx = coords.size.width.toFloat()
                    dialogHeightPx = coords.size.height.toFloat()
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = ClayWhite,
                    shadowElevation = 12.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 420.dp)
                        .graphicsLayer {
                            scaleX = cardScale.value
                            scaleY = cardScale.value
                        }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 22.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_clay_victory_trophy_1796890320756),
                                contentDescription = "Victory clay trophy",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(84.dp)
                                    .graphicsLayer {
                                        scaleX = trophyScale.value
                                        scaleY = trophyScale.value
                                        translationY = trophyOffsetY.value
                                    }
                                    .clip(RoundedCornerShape(20.dp))
                            )
                            Surface(
                                shape = CircleShape,
                                color = ClayGreenContainer,
                                border = BorderStroke(
                                    1.dp,
                                    ClayGreen.copy(alpha = 0.45f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Cleared badge",
                                        tint = ClayGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "CLEARED",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = OnClayGreenContainer
                                    )
                                }
                            }
                            Text(
                                text = when (session.gameMode) {
                                    GameMode.LEVELS -> "Level ${session.levelSpec.levelNumber} Cleared!"
                                    GameMode.DAILY -> "Global Challenge Complete!"
                                    GameMode.HUNT -> "Hunt Edition Completed!"
                                },
                                style = MaterialTheme.typography.headlineMedium,
                                color = ClayInk,
                                textAlign = TextAlign.Center
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            val victorySubtitle = when {
                                isLevels && gameState.unlockedNewBatch ->
                                    "${LevelSpec.BATCH_UNLOCK_STARS_THRESHOLD}★ reached! The next ${LevelSpec.BATCH_SIZE} levels are now open."
                                isLevels && gameState.lastLevelCappedByRevealer ->
                                    "Cleared! Using Revealer caps this level at 2★. Replay without Revealer to earn 5★."
                                isLevels && gameState.lastLevelIsBestKept ->
                                    "Best Kept: ${gameState.lastLevelBestStars}★ (${gameState.lastLevelBestAccuracyPct}%) · Replay awarded 0 c / 0 💎."
                                isLevels -> null
                                isDaily ->
                                    "Solved ${session.targetWords.size} clues in ${formatElapsed(gameState.elapsedSeconds)} · Score synced to Daily Top 50."
                                session.document.source == PassageSource.CUSTOM ->
                                    "All ${session.targetWords.size} words found in \"${session.document.title}\". Custom pasted text doesn't award coins."
                                else ->
                                    "All ${session.targetWords.size} words found in \"${session.document.title}\"."
                            }
                            if (victorySubtitle != null) {
                                Text(
                                    text = victorySubtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ClayMutedInk
                                )
                            }
                            if (isLevels && earnedStars > 0) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = ClayYellowContainer.copy(alpha = 0.72f),
                                    border = BorderStroke(1.dp, ClayYellow.copy(alpha = 0.55f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("victory_level_stars")
                                        .semantics { contentDescription = "$earnedStars out of 5 stars" }
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 10.dp, horizontal = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            for (idx in 0 until 5) {
                                                val filled = idx < earnedStars
                                                Icon(
                                                    imageVector = if (filled) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                                    contentDescription = null,
                                                    tint = if (filled) ClayYellow else ClayMutedInk.copy(alpha = 0.34f),
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .graphicsLayer {
                                                            if (filled) {
                                                                scaleX = starScales[idx].value
                                                                scaleY = starScales[idx].value
                                                                rotationZ = starRotations[idx].value
                                                            }
                                                        }
                                                )
                                            }
                                        }
                                        if (masteryTier != LevelMasteryTier.NONE) {
                                            val tierColor = when (masteryTier) {
                                                LevelMasteryTier.PERFECT -> ClayGreen
                                                LevelMasteryTier.CLEAN -> ClayBlue
                                                LevelMasteryTier.SHARP -> ClayYellowLip
                                                else -> OnClayYellowContainer
                                            }
                                            Surface(
                                                shape = CircleShape,
                                                color = tierColor.copy(alpha = 0.14f),
                                                border = BorderStroke(1.dp, tierColor.copy(alpha = 0.45f)),
                                                modifier = Modifier
                                                    .graphicsLayer {
                                                        scaleX = masteryScale.value
                                                        scaleY = masteryScale.value
                                                        alpha = masteryAlpha.value
                                                    }
                                                    .testTag("victory_level_mastery_tier")
                                            ) {
                                                Text(
                                                    text = masteryTier.label,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = tierColor,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(thickness = 1.dp, color = ClayBorder.copy(alpha = 0.6f))
                            StatLine("Score", "${gameState.score} pts", ClayBlue)
                val huntBreakdown = gameState.lastHuntRewardBreakdown
                if (session.gameMode == GameMode.HUNT && session.document.source == PassageSource.CUSTOM) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ClaySoftTray,
                        border = BorderStroke(1.dp, ClayBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("victory_hunt_playground_badge")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                        ) {
                            ClayCoinIcon(size = 22.dp)
                            Text(
                                text = "Playground · 0 Coins",
                                fontFamily = FredokaFontFamily,
                                fontSize = 17.sp,
                                color = ClayMutedInk
                            )
                        }
                    }
                    StatLine("Accuracy", "$accuracyPct%", ClayGreen)
                    StatLine("Time", formatElapsed(gameState.elapsedSeconds), ClayYellowLip)
                    StatLine("Free Assists", "H ${gameState.freeHintsUsed} · C ${gameState.freeClueHelpersUsed} · R ${gameState.freeRevealersUsed}", ClayBlue)
                } else if (huntBreakdown != null && session.gameMode == GameMode.HUNT) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ClayYellowContainer,
                        border = BorderStroke(1.2.dp, ClayYellow.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("victory_hunt_coins_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                        ) {
                            ClayCoinIcon(size = 28.dp, contentDescription = "Coins earned")
                            Text(
                                text = "+${huntBreakdown.netCoins} Coins",
                                fontFamily = FredokaFontFamily,
                                fontSize = 22.sp,
                                color = OnClayYellowContainer
                            )
                        }
                    }
                    StatLine(
                        "Accuracy ($accuracyPct%)",
                        "${formatScorePt(huntBreakdown.accuracyPts)} / 50",
                        ClayGreen
                    )
                    StatLine(
                        "Assists (H ${huntBreakdown.freeHintsUsed} · C ${huntBreakdown.freeClueHelpersUsed} · R ${huntBreakdown.freeRevealersUsed})",
                        "${formatScorePt(huntBreakdown.assistPts)} / 50",
                        ClayBlue
                    )
                    if (huntBreakdown.adAssistsUsed > 0) {
                        StatLine(
                            "Ad Penalty (${huntBreakdown.adAssistsUsed}×)",
                            "-${formatScorePt(huntBreakdown.adPenaltyPts)} pts",
                            ClayRed
                        )
                    }
                    StatLine(
                        "Range ${huntBreakdown.worstCoins}–${huntBreakdown.bestCoins} c",
                        "+${huntBreakdown.netCoins} c",
                        ClayYellowLip
                    )
                    StatLine("Time", formatElapsed(gameState.elapsedSeconds), ClayMutedInk)
                } else if (isLevels) {
                    if (gameState.lastLevelIsBestKept) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = ClaySoftTray,
                            border = BorderStroke(1.dp, ClayBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("victory_level_best_kept_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                            ) {
                                Text(
                                    text = "Best Kept: ${gameState.lastLevelBestStars}★ (${gameState.lastLevelBestAccuracyPct}%)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ClayMutedInk
                                )
                            }
                        }
                        StatLine("Reward", "0 c · 0 💎", ClayMutedInk)
                    } else if (gameState.coinsEarned > 0 || gameState.diamondsEarned > 0) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = ClayYellowContainer,
                            border = BorderStroke(1.2.dp, ClayYellow.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("victory_level_rewards_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)
                            ) {
                                if (gameState.coinsEarned > 0) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        ClayCoinIcon(size = 24.dp, contentDescription = "Coins earned")
                                        Text(
                                            text = "+${gameState.coinsEarned}",
                                            fontFamily = FredokaFontFamily,
                                            fontSize = 20.sp,
                                            color = OnClayYellowContainer
                                        )
                                    }
                                }
                                if (gameState.diamondsEarned > 0) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        ClayDiamondIcon(size = 22.dp, contentDescription = "Diamonds earned")
                                        Text(
                                            text = "+${gameState.diamondsEarned}",
                                            fontFamily = FredokaFontFamily,
                                            fontSize = 20.sp,
                                            color = OnClayBlueContainer
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        StatLine("Reward", "0 c · 0 💎 (Stars only)", ClayMutedInk)
                    }
                    if (gameState.lastLevelMasteryDiamonds > 0 && gameState.diamondsEarned > gameState.lastLevelMasteryDiamonds) {
                        StatLine("Incl. Mastery", "+${gameState.lastLevelMasteryDiamonds} 💎", ClayBlue)
                    }
                    StatLine("Accuracy", "$accuracyPct%", ClayGreen)
                    StatLine("Time", formatElapsed(gameState.elapsedSeconds), ClayYellowLip)
                    StatLine(
                        "Assists",
                        "H ${gameState.highlighterCount} · C ${gameState.clueHelperCount} · R ${gameState.revealerCount}",
                        ClayRed
                    )
                } else if (isDaily) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ClayYellowContainer,
                        border = BorderStroke(1.2.dp, ClayYellow.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("victory_daily_coins_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                        ) {
                            ClayCoinIcon(size = 28.dp, contentDescription = "Coins earned")
                            Text(
                                text = "+${gameState.coinsEarned} Coins",
                                fontFamily = FredokaFontFamily,
                                fontSize = 22.sp,
                                color = OnClayYellowContainer
                            )
                        }
                    }
                    StatLine("Accuracy", "$accuracyPct%", ClayGreen)
                    StatLine("Time", formatElapsed(gameState.elapsedSeconds), ClayYellowLip)
                    StatLine(
                        "Assists",
                        "H ${gameState.freeHintsUsed} · R ${gameState.freeRevealersUsed}",
                        ClayBlue
                    )
                    StatLine("Reward Range", "${GlobalChallengeSpec.MIN_COINS_REWARD}–${GlobalChallengeSpec.MAX_COINS_REWARD} c", ClayMutedInk)
                } else {
                    if (gameState.coinsEarned > 0) {
                        val tags = buildList {
                            if (hasNoHintBonus) add("no hint ×1.5")
                            if (hasAccBonus) add("acc ×1.25")
                        }
                        val coinsLabel = if (tags.isEmpty()) {
                            "+${gameState.coinsEarned}"
                        } else {
                            "+${gameState.coinsEarned} (${tags.joinToString(", ")})"
                        }
                        StatLine("Coins Earned", coinsLabel, ClayYellowLip)
                    }
                    if (gameState.diamondsEarned > 0) {
                        StatLine("Diamonds Earned", "+${gameState.diamondsEarned} 💎", ClayBlue)
                    }
                    StatLine("Accuracy", "$accuracyPct%", ClayGreen)
                    StatLine("Time", formatElapsed(gameState.elapsedSeconds), ClayYellowLip)
                    StatLine("Hints Used", "${gameState.hintsUsed}", ClayRed)
                }
                        Spacer(modifier = Modifier.height(4.dp))
                        if (isDaily) {
                            ClayButton(
                                onClick = onBackToLibrary,
                                topColor = ClayGreenTop,
                                baseColor = ClayGreen,
                                lipColor = ClayGreenLip,
                                cornerRadius = 16.dp,
                                lipHeight = 4.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("victory_global_done_button")
                            ) {
                                Text(
                                    text = "View Leaderboard",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White
                                )
                            }
                        } else {
                            val primaryLabel = if (isLevels) "Next Level" else "Next Passage"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    TextButton(
                                        onClick = onReplay,
                                        modifier = Modifier.testTag("victory_replay_button")
                                    ) {
                                        Text(stringResource(R.string.action_play_again), color = ClayBlue)
                                    }
                                    TextButton(
                                        onClick = onBackToLibrary,
                                        modifier = Modifier.testTag("victory_library_button")
                                    ) {
                                        Text("Home", color = ClayMutedInk)
                                    }
                                }
                                ClayButton(
                                    onClick = onNextPassage,
                                    topColor = ClayGreenTop,
                                    baseColor = ClayGreen,
                                    lipColor = ClayGreenLip,
                                    cornerRadius = 16.dp,
                                    lipHeight = 4.dp,
                                    modifier = Modifier.testTag("victory_next_button")
                                ) {
                                    Text(
                                        text = primaryLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White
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
private fun StatLine(label: String, value: String, valueColor: Color = ClayInk) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = ClayMutedInk
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = valueColor
        )
    }
}

private fun formatElapsed(seconds: Int): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return "%02d:%02d".format(mins, secs)
}

private fun formatScorePt(value: Double): String {
    val rounded = (value * 10.0).roundToInt() / 10.0
    return if (rounded % 1.0 == 0.0) {
        rounded.toInt().toString()
    } else {
        "%.1f".format(rounded)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordMeaningDialog(
    state: WordMeaningState,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { latestOnDismiss() } },
            contentAlignment = Alignment.Center
        ) {
            ClayCard(
                cornerRadius = 26.dp,
                lipHeight = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .widthIn(max = 480.dp)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .testTag("word_meaning_dialog")
            ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ClayBlueContainer,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (state is WordMeaningState.NotFound && state.isLikelyProperNoun) {
                                        Icons.Rounded.Public
                                    } else {
                                        Icons.AutoMirrored.Rounded.MenuBook
                                    },
                                    contentDescription = if (state is WordMeaningState.NotFound && state.isLikelyProperNoun) {
                                        "Proper Noun Lookup"
                                    } else {
                                        "Word Dictionary"
                                    },
                                    tint = ClayBlue,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = state.word,
                                fontFamily = FredokaFontFamily,
                                fontSize = 23.sp,
                                color = ClayInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitle = when (state) {
                                is WordMeaningState.Ready -> when {
                                    !state.phonetic.isNullOrBlank() -> state.phonetic
                                    state.meanings.size <= 1 && !state.partOfSpeech.isNullOrBlank() -> state.partOfSpeech
                                    else -> null
                                }
                                is WordMeaningState.NotFound -> if (state.isLikelyProperNoun) {
                                    "Name / Historical Term"
                                } else {
                                    "No Dictionary Entry"
                                }
                                is WordMeaningState.Loading -> null
                            }
                            if (subtitle != null) {
                                Text(
                                    text = subtitle,
                                    fontFamily = NunitoFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = ClayBlue
                                )
                            }
                        }
                    }
                }

                if (state is WordMeaningState.Ready && state.isRefreshingDetails) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            color = ClayBlue,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Loading more details...",
                            fontFamily = NunitoFontFamily,
                            fontSize = 12.sp,
                            color = ClayMutedInk
                        )
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = ClayBorder.copy(alpha = 0.6f))

                when (state) {
                    is WordMeaningState.Loading -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                color = ClayBlue,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Looking up dictionary meaning...",
                                fontFamily = NunitoFontFamily,
                                fontSize = 15.sp,
                                color = ClayMutedInk
                            )
                        }
                    }
                    is WordMeaningState.Ready -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 420.dp)
                                .verticalScroll(rememberScrollState())
                                .testTag("word_meaning_scroll_body"),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (state.meanings.isNotEmpty()) {
                                state.meanings.forEachIndexed { groupIdx, group ->
                                    if (groupIdx > 0) {
                                        HorizontalDivider(
                                            thickness = 1.dp,
                                            color = ClayBorder.copy(alpha = 0.35f)
                                        )
                                    }
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = ClayBlueContainer.copy(alpha = 0.72f)
                                        ) {
                                            Text(
                                                text = group.partOfSpeech,
                                                fontFamily = FredokaFontFamily,
                                                fontSize = 12.sp,
                                                color = OnClayBlueContainer,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                            )
                                        }

                                        group.senses.forEachIndexed { senseIdx, sense ->
                                            Column(
                                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                val prefix = if (group.senses.size > 1) "${senseIdx + 1}. " else ""
                                                Text(
                                                    text = "$prefix${sense.definition}",
                                                    fontFamily = NunitoFontFamily,
                                                    fontSize = 15.sp,
                                                    lineHeight = 22.sp,
                                                    color = ClayInk
                                                )
                                                if (!sense.example.isNullOrBlank()) {
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = ClaySoftTray.copy(alpha = 0.75f),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(start = 6.dp)
                                                    ) {
                                                        Text(
                                                            text = "“${sense.example}”",
                                                            fontFamily = NunitoFontFamily,
                                                            fontStyle = FontStyle.Italic,
                                                            fontSize = 13.5.sp,
                                                            lineHeight = 19.sp,
                                                            color = ClayMutedInk,
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = state.definition,
                                    fontFamily = NunitoFontFamily,
                                    fontSize = 15.5.sp,
                                    lineHeight = 22.sp,
                                    color = ClayInk
                                )
                            }

                            if (state.synonyms.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Similar Words",
                                        fontFamily = FredokaFontFamily,
                                        fontSize = 12.sp,
                                        color = OnClayGreenContainer
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        state.synonyms.take(10).forEach { syn ->
                                            Surface(
                                                shape = CircleShape,
                                                color = ClayGreenContainer
                                            ) {
                                                Text(
                                                    text = syn,
                                                    fontFamily = FredokaFontFamily,
                                                    fontSize = 12.sp,
                                                    color = OnClayGreenContainer,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (state.antonyms.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Opposite Words",
                                        fontFamily = FredokaFontFamily,
                                        fontSize = 12.sp,
                                        color = OnClayRedContainer
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        state.antonyms.take(10).forEach { ant ->
                                            Surface(
                                                shape = CircleShape,
                                                color = ClayRedContainer
                                            ) {
                                                Text(
                                                    text = ant,
                                                    fontFamily = FredokaFontFamily,
                                                    fontSize = 12.sp,
                                                    color = OnClayRedContainer,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    is WordMeaningState.NotFound -> {
                        val infoTitle = if (state.isLikelyProperNoun) {
                            "Not a standard dictionary word"
                        } else {
                            "No dictionary entry found"
                        }
                        val infoBody = when {
                            state.isLikelyProperNoun && !state.articleTitle.isNullOrBlank() ->
                                "\"${state.word}\" looks like a proper noun, place, person, or historical name from \"${state.articleTitle}\". Check Wikipedia or the web to learn its story."
                            state.isLikelyProperNoun ->
                                "\"${state.word}\" looks like a proper noun, place, person, or historical name. Check Wikipedia or the web to learn its story."
                            else ->
                                "No offline or live dictionary entry was found for \"${state.word}\". It may be a rare, historical, or non-standard spelling — try searching below."
                        }
                        val wikiUrl = "https://en.wikipedia.org/wiki/Special:Search?search=${Uri.encode(state.word)}"
                        val webQuery = if (state.isLikelyProperNoun && !state.articleTitle.isNullOrBlank()) {
                            "${state.word} ${state.articleTitle}"
                        } else {
                            "${state.word} meaning"
                        }
                        val webSearchUrl = "https://www.google.com/search?q=${Uri.encode(webQuery)}"

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = ClayBlueContainer.copy(alpha = 0.42f),
                                border = BorderStroke(1.dp, ClayBlue.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Info,
                                        contentDescription = null,
                                        tint = ClayBlue,
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(18.dp)
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = infoTitle,
                                            fontFamily = FredokaFontFamily,
                                            fontSize = 14.sp,
                                            color = ClayInk
                                        )
                                        Text(
                                            text = infoBody,
                                            fontFamily = NunitoFontFamily,
                                            fontSize = 13.5.sp,
                                            lineHeight = 19.sp,
                                            color = ClayMutedInk
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ClayDialogPill(
                                    label = "Wikipedia",
                                    onClick = { openExternalLookupUrl(context, wikiUrl) },
                                    containerColor = ClayGreenContainer,
                                    contentColor = OnClayGreenContainer,
                                    borderColor = ClayGreen.copy(alpha = 0.4f),
                                    icon = Icons.Rounded.Public,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("meaning_wikipedia_button")
                                )
                                ClayDialogPill(
                                    label = "Web Search",
                                    onClick = { openExternalLookupUrl(context, webSearchUrl) },
                                    containerColor = ClayYellowContainer,
                                    contentColor = OnClayYellowContainer,
                                    borderColor = ClayYellow.copy(alpha = 0.5f),
                                    icon = Icons.Rounded.Search,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("meaning_web_search_button")
                                )
                            }

                            if (!state.sourceUrl.isNullOrBlank()) {
                                TextButton(
                                    onClick = { openExternalLookupUrl(context, state.sourceUrl) },
                                    modifier = Modifier
                                        .align(Alignment.CenterHorizontally)
                                        .heightIn(min = 48.dp)
                                        .testTag("meaning_source_article_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.OpenInNew,
                                        contentDescription = null,
                                        tint = ClayBlue,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Open Source Article",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = ClayBlue
                                    )
                                }
                            }
                        }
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
                        .testTag("meaning_got_it_button")
                ) {
                    Text(
                        text = "Got It",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            }
            }
        }
    }
}

private fun openExternalLookupUrl(context: Context, url: String) {
    val parsed = runCatching { Uri.parse(url) }.getOrNull()
    if (parsed == null || (parsed.scheme != "https" && parsed.scheme != "http")) return
    val intent = Intent(Intent.ACTION_VIEW, parsed).apply {
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
        .onFailure {
            Toast.makeText(context, "No browser app found to open this link.", Toast.LENGTH_SHORT).show()
        }
}

