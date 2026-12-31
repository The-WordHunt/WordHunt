package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.domain.model.AvatarCatalog
import com.example.ui.components.ClayCard
import com.example.ui.components.EditorialDoubleRule
import com.example.ui.components.HeaderBackButton
import com.example.ui.components.NoOverscroll
import com.example.ui.components.formatIntegerUs
import com.example.ui.components.verticalSpringBounce
import com.example.ui.theme.AvatarArtwork
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueContainer
import com.example.ui.theme.ClayCanvas
import com.example.ui.theme.ClayCardBottom
import com.example.ui.theme.ClayGreen
import com.example.ui.theme.ClayGreenContainer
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
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Pure math helpers for the 5-second hold-to-delete button and pixel-dust dissolve particle grid.
 */
object DeleteAccountHoldMath {
    const val HOLD_DURATION_MS: Long = 5_000L
    const val DUST_DURATION_MS: Int = 1_650
    const val TARGET_MAX_PARTICLES: Int = 2_200

    fun progressFromElapsedMs(elapsedMs: Long, durationMs: Long = HOLD_DURATION_MS): Float {
        if (durationMs <= 0L) return 1f
        return (elapsedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }

    fun remainingSecondsCeil(progress: Float, durationMs: Long = HOLD_DURATION_MS): Int {
        val clamped = progress.coerceIn(0f, 1f)
        val remMs = ((1f - clamped) * durationMs.toFloat()).coerceAtLeast(0f)
        return ceil(remMs / 1000f).toInt().coerceIn(0, (durationMs / 1000L).toInt())
    }

    /** Inflates the button smoothly from 1.0x up to ~1.08x as the user keeps holding. */
    fun inflateScale(progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        return 1f + p * 0.08f
    }

    /** Horizontal micro-jitter amplitude (in dp) that kicks in after 35% hold progress. */
    fun shakeAmplitudeDp(progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        if (p <= 0.35f) return 0f
        val ramp = (p - 0.35f) / 0.65f
        return ramp * 3.8f
    }

    /** Picks a sampling step size so pixel count stays smooth (~60fps) on any screen resolution. */
    fun computeDustStepPx(width: Int, height: Int, maxParticles: Int = TARGET_MAX_PARTICLES): Int {
        if (width <= 0 || height <= 0 || maxParticles <= 0) return 12
        val raw = sqrt((width.toLong() * height.toLong()).toDouble() / maxParticles.toDouble())
        return max(8, ceil(raw).toInt())
    }
}

private enum class DeleteCurtainPhase {
    IDLE,
    HOLDING,
    REAUTH_PROMPT,
    DELETING_FAREWELL,
    FAREWELL_DONE
}

data class DeleteAccountCurtainData(
    val farewellTitle: String,
    val farewellBody: String
)

private val DeleteCurtainTop = ClayRedTop
private val DeleteCurtainMid = ClayRed
private val DeleteCurtainDeep = Color(0xFF9F161D)

private const val REAUTH_PROMPT_READ_MS = 1_500L
private const val FAREWELL_MIN_DISPLAY_MS = 1_500L

private data class DeleteSnapshot(
    val email: String,
    val username: String,
    val displayName: String,
    val avatarId: String,
    val rankTier: String,
    val coins: Int,
    val diamonds: Int,
    val clearedLevelsCount: Int,
    val dailyStreak: Int,
    val totalSolved: Int
)

@Composable
fun DeleteAccountScreen(
    signedInEmail: String,
    username: String,
    displayName: String,
    avatarId: String,
    rankTier: String,
    coins: Int,
    diamonds: Int,
    clearedLevelsCount: Int,
    dailyStreak: Int,
    totalSolved: Int,
    isDeletingAccount: Boolean,
    needsRecentLogin: Boolean = false,
    onDeleteCloudAccount: (onResult: (Result<Unit>) -> Unit) -> Unit,
    onStartCurtainExit: (DeleteAccountCurtainData) -> Unit,
    onBack: () -> Unit
) {
    // Freeze the cloud snapshot shown on screen so clearing authUser on deletion success
    // doesn't blank out the page before the farewell curtain lifts.
    val snapshot = remember {
        DeleteSnapshot(
            email = signedInEmail.ifBlank { "Google Account" },
            username = username.trim(),
            displayName = displayName.ifBlank { "Reader" },
            avatarId = AvatarCatalog.sanitizeId(avatarId),
            rankTier = AvatarCatalog.sanitizeRankTier(rankTier),
            coins = coins,
            diamonds = diamonds,
            clearedLevelsCount = clearedLevelsCount,
            dailyStreak = dailyStreak,
            totalSolved = totalSolved
        )
    }

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val defaultErrText = stringResource(R.string.delete_account_fallback_error)
    val farewellName = if (snapshot.username.isNotBlank()) "@${snapshot.username}" else snapshot.displayName
    val farewellTitle = stringResource(R.string.delete_account_curtain_farewell_title, farewellName)
    val farewellBody = stringResource(R.string.delete_account_curtain_farewell_body)

    var errorMessage by remember { mutableStateOf<String?>(null) }
    var curtainPhase by remember { mutableStateOf(DeleteCurtainPhase.IDLE) }
    var holdProgress by remember { mutableFloatStateOf(0f) }
    var isHoldingButton by remember { mutableStateOf(false) }
    var releasedEarly by remember { mutableStateOf(false) }
    var shakePhase by remember { mutableFloatStateOf(0f) }
    var buttonTopLeftInRoot by remember { mutableStateOf(Offset.Zero) }
    var buttonSizePx by remember { mutableStateOf(IntSize.Zero) }
    var rootOriginInWindow by remember { mutableStateOf(Offset.Zero) }
    var handedOffToRootCurtain by remember { mutableStateOf(false) }

    val floodProgress = remember { Animatable(0f) }

    val canGoBack = !isDeletingAccount && curtainPhase == DeleteCurtainPhase.IDLE
    BackHandler(enabled = true) {
        if (canGoBack) onBack()
    }

    fun recedeFloodWithError(message: String?) {
        scope.launch {
            errorMessage = message
            floodProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
            )
            holdProgress = 0f
            curtainPhase = DeleteCurtainPhase.IDLE
        }
    }

    fun startDeletionAfterFloodFull() {
        if (isDeletingAccount || handedOffToRootCurtain) return
        if (curtainPhase == DeleteCurtainPhase.REAUTH_PROMPT ||
            curtainPhase == DeleteCurtainPhase.DELETING_FAREWELL ||
            curtainPhase == DeleteCurtainPhase.FAREWELL_DONE
        ) {
            return
        }
        errorMessage = null
        val requiresChooser = needsRecentLogin
        curtainPhase = if (requiresChooser) {
            DeleteCurtainPhase.REAUTH_PROMPT
        } else {
            DeleteCurtainPhase.DELETING_FAREWELL
        }
        val phaseStartMs = System.currentTimeMillis()

        scope.launch {
            floodProgress.snapTo(1f)
            if (requiresChooser) {
                delay(REAUTH_PROMPT_READ_MS)
            }
            onDeleteCloudAccount { result ->
                if (result.isSuccess) {
                    scope.launch {
                        if (requiresChooser) {
                            curtainPhase = DeleteCurtainPhase.FAREWELL_DONE
                            delay(FAREWELL_MIN_DISPLAY_MS)
                        } else {
                            curtainPhase = DeleteCurtainPhase.FAREWELL_DONE
                            val elapsed = System.currentTimeMillis() - phaseStartMs
                            val remaining = (FAREWELL_MIN_DISPLAY_MS - elapsed).coerceAtLeast(0L)
                            if (remaining > 0L) delay(remaining)
                        }
                        handedOffToRootCurtain = true
                        onStartCurtainExit(
                            DeleteAccountCurtainData(
                                farewellTitle = farewellTitle,
                                farewellBody = farewellBody
                            )
                        )
                    }
                } else {
                    val msg = result.exceptionOrNull()?.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: defaultErrText
                    recedeFloodWithError(msg)
                }
            }
        }
    }

    fun triggerAccessibleDeletion() {
        if (isDeletingAccount || curtainPhase != DeleteCurtainPhase.IDLE) return
        errorMessage = null
        releasedEarly = false
        curtainPhase = DeleteCurtainPhase.HOLDING
        scope.launch {
            floodProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
            )
            holdProgress = 1f
            startDeletionAfterFloodFull()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ClayCanvas)
            .onGloballyPositioned { coords ->
                rootOriginInWindow = coords.boundsInRoot().topLeft
            }
    ) {
        Scaffold(containerColor = ClayCanvas) { innerPadding ->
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
                        onClick = { if (canGoBack) onBack() },
                        modifier = Modifier.testTag("delete_account_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.delete_account_back_cd),
                            tint = ClayInk,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Text(
                        text = stringResource(R.string.delete_account_page_title),
                        fontFamily = FredokaFontFamily,
                        fontSize = 23.sp,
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
                                .padding(horizontal = 18.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            DeleteWarningHero(snapshot = snapshot)

                            DeleteSnapshotVisualCard(snapshot = snapshot)

                            DeleteOutcomeChecklistCard()

                            errorMessage?.let { err ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = ClayRedContainer,
                                    border = BorderStroke(1.dp, ClayRed.copy(alpha = 0.5f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("delete_account_error_banner")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CloudOff,
                                            contentDescription = null,
                                            tint = OnClayRedContainer,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = err,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = OnClayRedContainer
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(2.dp))

                            Text(
                                text = stringResource(R.string.delete_account_hold_instruction),
                                style = MaterialTheme.typography.bodySmall,
                                color = ClayMutedInk,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp)
                            )

                            HoldToDeleteButton(
                                isHolding = isHoldingButton,
                                isLocked = curtainPhase != DeleteCurtainPhase.IDLE && curtainPhase != DeleteCurtainPhase.HOLDING,
                                releasedEarly = releasedEarly,
                                rawProgress = holdProgress,
                                shakePhase = shakePhase,
                                onBoundsChanged = { topLeft, size ->
                                    buttonTopLeftInRoot = topLeft - rootOriginInWindow
                                    buttonSizePx = size
                                },
                                onPressStart = {
                                    if (isDeletingAccount || curtainPhase != DeleteCurtainPhase.IDLE) return@HoldToDeleteButton
                                    errorMessage = null
                                    releasedEarly = false
                                    isHoldingButton = true
                                    curtainPhase = DeleteCurtainPhase.HOLDING
                                },
                                onProgressUpdate = { nextProgress, nextShake ->
                                    holdProgress = nextProgress
                                    shakePhase = nextShake
                                    scope.launch { floodProgress.snapTo(nextProgress) }
                                },
                                onReleaseEarly = {
                                    if (!isHoldingButton || curtainPhase != DeleteCurtainPhase.HOLDING) return@HoldToDeleteButton
                                    isHoldingButton = false
                                    releasedEarly = true
                                    scope.launch {
                                        floodProgress.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = 0.78f,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                        holdProgress = 0f
                                        if (!isHoldingButton && curtainPhase == DeleteCurtainPhase.HOLDING) {
                                            curtainPhase = DeleteCurtainPhase.IDLE
                                        }
                                    }
                                },
                                onHoldComplete = {
                                    isHoldingButton = false
                                    holdProgress = 1f
                                    startDeletionAfterFloodFull()
                                },
                                onAccessibleAction = ::triggerAccessibleDeletion
                            )

                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }
                }
            }
        }

        // Full-screen radial red flood emerging from the exact center of the delete button.
        val currentFlood = floodProgress.value
        val showOverlay = currentFlood > 0.002f || curtainPhase != DeleteCurtainPhase.IDLE
        if (showOverlay) {
            val isFullRedLocked = curtainPhase == DeleteCurtainPhase.REAUTH_PROMPT ||
                curtainPhase == DeleteCurtainPhase.DELETING_FAREWELL ||
                curtainPhase == DeleteCurtainPhase.FAREWELL_DONE
            val buttonCenter = if (buttonSizePx.width > 0 && buttonSizePx.height > 0) {
                Offset(
                    x = buttonTopLeftInRoot.x + buttonSizePx.width / 2f,
                    y = buttonTopLeftInRoot.y + buttonSizePx.height / 2f
                )
            } else {
                Offset.Unspecified
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(10f)
                    .then(
                        if (isFullRedLocked) {
                            Modifier.pointerInput(Unit) { detectTapGestures { } }
                        } else {
                            Modifier
                        }
                    )
                    .testTag("delete_account_red_flood_overlay")
            ) {
                if (currentFlood >= 0.999f || isFullRedLocked) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(DeleteCurtainTop, DeleteCurtainMid, DeleteCurtainDeep)
                                )
                            )
                    )
                } else {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val origin = if (buttonCenter != Offset.Unspecified) {
                            buttonCenter
                        } else {
                            Offset(size.width / 2f, size.height * 0.85f)
                        }
                        val dxMax = max(origin.x, size.width - origin.x)
                        val dyMax = max(origin.y, size.height - origin.y)
                        val maxRadius = hypot(dxMax, dyMax) + 40f
                        val minStartRadius = (buttonSizePx.height / 2f).coerceAtLeast(24f)
                        val radius = minStartRadius + (maxRadius - minStartRadius) * currentFlood.coerceIn(0f, 1f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(DeleteCurtainTop, DeleteCurtainMid, DeleteCurtainDeep),
                                center = origin,
                                radius = radius.coerceAtLeast(1f)
                            ),
                            radius = radius,
                            center = origin
                        )
                    }
                }

                // Floating countdown pill stays crisp above the expanding red flood without touching underneath.
                if (isHoldingButton && !isFullRedLocked && buttonSizePx.width > 0 && buttonSizePx.height > 0) {
                    val remainingSec = DeleteAccountHoldMath.remainingSecondsCeil(holdProgress)
                    val scale = DeleteAccountHoldMath.inflateScale(holdProgress)
                    val shakeAmp = DeleteAccountHoldMath.shakeAmplitudeDp(holdProgress)
                    val shakeOffsetX = shakeAmp * sin(shakePhase.toDouble()).toFloat()
                    val btnWidthDp = with(density) { buttonSizePx.width.toDp() }
                    val btnHeightDp = with(density) { buttonSizePx.height.toDp() }

                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    x = buttonTopLeftInRoot.x.roundToInt(),
                                    y = buttonTopLeftInRoot.y.roundToInt()
                                )
                            }
                            .size(width = btnWidthDp, height = btnHeightDp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = shakeOffsetX * density.density
                            }
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(
                                width = 2.dp,
                                color = Color.White.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(18.dp)
                            )
                            .testTag("delete_account_floating_countdown"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteForever,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                            Text(
                                text = stringResource(R.string.delete_account_hold_active, remainingSec),
                                fontFamily = FredokaFontFamily,
                                fontSize = 16.5.sp,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Full-screen message shown after the red flood hits 100% at the 5-second mark.
                if (isFullRedLocked) {
                    AnimatedContent(
                        targetState = curtainPhase,
                        transitionSpec = {
                            fadeIn(tween(260)) togetherWith fadeOut(tween(180))
                        },
                        label = "delete_curtain_content"
                    ) { phase ->
                        when (phase) {
                            DeleteCurtainPhase.REAUTH_PROMPT -> {
                                DeleteAccountReauthCurtainContent(email = snapshot.email)
                            }
                            DeleteCurtainPhase.DELETING_FAREWELL,
                            DeleteCurtainPhase.FAREWELL_DONE -> {
                                DeleteAccountFarewellCurtainContent(
                                    title = farewellTitle,
                                    body = farewellBody,
                                    showProgress = phase == DeleteCurtainPhase.DELETING_FAREWELL
                                )
                            }
                            else -> Unit
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeleteWarningHero(snapshot: DeleteSnapshot) {
    ClayCard(
        topColor = ClayWhite,
        bottomColor = ClayRedContainer.copy(alpha = 0.52f),
        lipColor = ClayRedLip.copy(alpha = 0.35f),
        cornerRadius = 24.dp,
        lipHeight = 5.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(ClaySoftTray)
                        .border(2.dp, ClayRed.copy(alpha = 0.65f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    AvatarArtwork(
                        avatarId = snapshot.avatarId,
                        contentDescription = snapshot.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.delete_account_warning_kicker),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = ClayRed,
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        text = snapshot.displayName,
                        fontFamily = FredokaFontFamily,
                        fontSize = 20.sp,
                        color = ClayInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            if (snapshot.username.isNotBlank()) append("@${snapshot.username} · ")
                            append(snapshot.email)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = ClayMutedInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = ClayRed,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.delete_account_warning_heading),
                    fontFamily = FredokaFontFamily,
                    fontSize = 15.5.sp,
                    color = OnClayRedContainer
                )
            }
        }
    }
}

@Composable
private fun DeleteSnapshotVisualCard(snapshot: DeleteSnapshot) {
    ClayCard(
        topColor = ClayWhite,
        bottomColor = ClayCardBottom,
        lipColor = ClayWhiteLip,
        cornerRadius = 22.dp,
        lipHeight = 5.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("delete_account_snapshot_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.delete_account_snapshot_label),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = ClayMutedInk
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CurrencySnapshotTile(
                    iconRes = R.drawable.ic_clay_coin,
                    label = "Coins",
                    value = formatIntegerUs(snapshot.coins),
                    bgColor = ClayYellowContainer,
                    borderColor = ClayYellow.copy(alpha = 0.5f),
                    textColor = OnClayYellowContainer,
                    modifier = Modifier.weight(1f)
                )
                CurrencySnapshotTile(
                    iconRes = R.drawable.ic_clay_diamond,
                    label = "Diamonds",
                    value = formatIntegerUs(snapshot.diamonds),
                    bgColor = ClayBlueContainer,
                    borderColor = ClayBlue.copy(alpha = 0.45f),
                    textColor = OnClayBlueContainer,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MiniStatChip("LEVELS", "${snapshot.clearedLevelsCount}", Modifier.weight(1f))
                MiniStatChip("STREAK", "${snapshot.dailyStreak}d", Modifier.weight(1f))
                MiniStatChip("SOLVED", "${snapshot.totalSolved}", Modifier.weight(1f))
                MiniStatChip("RANK", snapshot.rankTier, Modifier.weight(1.2f))
            }
        }
    }
}

@Composable
private fun CurrencySnapshotTile(
    iconRes: Int,
    label: String,
    value: String,
    bgColor: Color,
    borderColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Image(
                painter = painterResource(id = iconRes),
                contentDescription = label,
                modifier = Modifier.size(26.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = value,
                    fontFamily = FredokaFontFamily,
                    fontSize = 18.sp,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = textColor.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@Composable
private fun MiniStatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ClaySoftTray,
        border = BorderStroke(1.dp, ClayWhiteLip),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                fontFamily = FredokaFontFamily,
                fontSize = 14.sp,
                color = ClayInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = ClayMutedInk,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DeleteOutcomeChecklistCard() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = ClayRedContainer.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, ClayRed.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteForever,
                        contentDescription = null,
                        tint = OnClayRedContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.delete_account_cloud_removed_title),
                        fontFamily = FredokaFontFamily,
                        fontSize = 15.sp,
                        color = OnClayRedContainer
                    )
                }
                Text(
                    text = stringResource(R.string.delete_account_cloud_removed_items),
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 19.sp,
                    color = ClayInk.copy(alpha = 0.88f)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = ClayGreenContainer.copy(alpha = 0.62f),
            border = BorderStroke(1.dp, ClayGreen.copy(alpha = 0.42f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = OnClayGreenContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.delete_account_local_safe_title),
                        fontFamily = FredokaFontFamily,
                        fontSize = 15.sp,
                        color = OnClayGreenContainer
                    )
                }
                Text(
                    text = stringResource(R.string.delete_account_local_safe_desc),
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 19.sp,
                    color = ClayInk.copy(alpha = 0.88f)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = OnClayGreenContainer,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Option A: Cloud-only deletion",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = OnClayGreenContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun HoldToDeleteButton(
    isHolding: Boolean,
    isLocked: Boolean,
    releasedEarly: Boolean,
    rawProgress: Float,
    shakePhase: Float,
    onBoundsChanged: (topLeft: Offset, size: IntSize) -> Unit,
    onPressStart: () -> Unit,
    onProgressUpdate: (progress: Float, shakePhase: Float) -> Unit,
    onReleaseEarly: () -> Unit,
    onHoldComplete: () -> Unit,
    onAccessibleAction: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var lastHapticSecond by remember { mutableIntStateOf(-1) }
    val a11yActionLabel = stringResource(R.string.delete_account_a11y_action)

    val scale by animateFloatAsState(
        targetValue = if (isLocked) 1.0f else DeleteAccountHoldMath.inflateScale(rawProgress),
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "hold_inflate"
    )

    val shakeAmp = if (isHolding) DeleteAccountHoldMath.shakeAmplitudeDp(rawProgress) else 0f
    val shakeOffsetX = shakeAmp * sin(shakePhase.toDouble()).toFloat()
    val remainingSec = DeleteAccountHoldMath.remainingSecondsCeil(rawProgress)
    val latestProgress by rememberUpdatedState(rawProgress)

    LaunchedEffect(isHolding, isLocked) {
        if (!isHolding || isLocked) {
            lastHapticSecond = -1
            return@LaunchedEffect
        }
        val startNanos = withFrameNanos { it }
        var completed = false
        while (isHolding && !completed) {
            val nowNanos = withFrameNanos { it }
            val elapsedMs = (nowNanos - startNanos) / 1_000_000L
            val nextProgress = DeleteAccountHoldMath.progressFromElapsedMs(elapsedMs)
            onProgressUpdate(nextProgress, elapsedMs / 30f)

            val secMark = (elapsedMs / 1_000L).toInt()
            if (secMark > lastHapticSecond && secMark < 5) {
                lastHapticSecond = secMark
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }

            if (nextProgress >= 1f) {
                completed = true
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onHoldComplete()
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    onBoundsChanged(coords.boundsInRoot().topLeft, coords.size)
                }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = shakeOffsetX * density
                }
                .heightIn(min = 58.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    if (isHolding || isLocked) Color(0xFF6B1418) else ClayRedLip
                )
                .padding(bottom = if (isHolding) 2.dp else 5.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.verticalGradient(listOf(ClayRedTop, ClayRed))
                )
                .border(
                    width = if (isHolding) 2.dp else 1.dp,
                    color = if (isHolding) Color.White.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(18.dp)
                )
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    if (!isLocked) {
                        customActions = listOf(
                            CustomAccessibilityAction(label = a11yActionLabel) {
                                onAccessibleAction()
                                true
                            }
                        )
                    }
                }
                .pointerInput(isLocked) {
                    if (isLocked) return@pointerInput
                    detectTapGestures(
                        onPress = {
                            onPressStart()
                            tryAwaitRelease()
                            if (latestProgress < 1f) {
                                onReleaseEarly()
                            }
                        }
                    )
                }
                .testTag("delete_account_hold_button"),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteForever,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(21.dp)
                )
                Text(
                    text = if (isHolding) {
                        stringResource(R.string.delete_account_hold_active, remainingSec)
                    } else {
                        stringResource(R.string.delete_account_hold_idle)
                    },
                    fontFamily = FredokaFontFamily,
                    fontSize = 16.5.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (releasedEarly && !isHolding && !isLocked) {
            Text(
                text = stringResource(R.string.delete_account_hold_early_release),
                style = MaterialTheme.typography.labelSmall,
                color = ClayRed,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("delete_account_early_release_hint")
            )
        }
    }
}

@Composable
private fun DeleteAccountReauthCurtainContent(email: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CircleShape,
            color = Color.White.copy(alpha = 0.18f),
            border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.4f)),
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.AccountCircle,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(40.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(22.dp))
        Text(
            text = stringResource(R.string.delete_account_curtain_verify_kicker),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp,
            color = Color.White.copy(alpha = 0.78f)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.delete_account_curtain_verify_title),
            fontFamily = FredokaFontFamily,
            fontSize = 27.sp,
            lineHeight = 32.sp,
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.delete_account_curtain_verify_body),
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.9f),
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 360.dp)
        )
        Spacer(modifier = Modifier.height(18.dp))
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White.copy(alpha = 0.18f),
            border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.55f))
        ) {
            Text(
                text = email,
                fontFamily = FredokaFontFamily,
                fontSize = 18.sp,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp)
            )
        }
        Spacer(modifier = Modifier.height(26.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = stringResource(R.string.delete_account_curtain_opening_chooser),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
fun DeleteAccountFarewellCurtainContent(
    title: String,
    body: String,
    showProgress: Boolean = false,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(DeleteCurtainTop, DeleteCurtainMid, DeleteCurtainDeep)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.18f),
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.4f)),
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.WavingHand,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(22.dp))
            Text(
                text = title,
                fontFamily = FredokaFontFamily,
                fontSize = 29.sp,
                lineHeight = 35.sp,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.9f),
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 360.dp)
            )
            if (showProgress) {
                Spacer(modifier = Modifier.height(26.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.delete_account_deleting),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }
}
