package com.example.ui.screens

import android.graphics.Color as AndroidColor
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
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

private data class DustParticle(
    val x: Float,
    val y: Float,
    val size: Float,
    val color: Color,
    val vx: Float,
    val vy: Float,
    val startAt: Float,
    val life: Float,
    val swirlAmp: Float,
    val swirlFreq: Float
)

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
    onDissolveComplete: () -> Unit,
    onBack: () -> Unit
) {
    // Freeze the cloud snapshot shown on screen so clearing authUser on deletion success
    // doesn't blank out the page before the pixel-dust dissolve plays.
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
    val graphicsLayer = rememberGraphicsLayer()
    val canvasBg = ClayCanvas
    val defaultErrText = stringResource(R.string.delete_account_fallback_error)

    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isDissolving by remember { mutableStateOf(false) }
    var dustParticles by remember { mutableStateOf<List<DustParticle>>(emptyList()) }
    val dustProgress = remember { Animatable(0f) }

    val canGoBack = !isDeletingAccount && !isDissolving
    BackHandler(enabled = true) {
        if (canGoBack) onBack()
    }

    fun startDeletion() {
        if (isDeletingAccount || isDissolving) return
        errorMessage = null
        onDeleteCloudAccount { result ->
            if (result.isSuccess) {
                scope.launch {
                    val captured = runCatching { graphicsLayer.toImageBitmap() }.getOrNull()
                    dustParticles = buildDustParticles(
                        bitmap = captured,
                        backgroundColor = canvasBg
                    )
                    isDissolving = true
                    dustProgress.snapTo(0f)
                    dustProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = DeleteAccountHoldMath.DUST_DURATION_MS,
                            easing = LinearEasing
                        )
                    )
                    onDissolveComplete()
                }
            } else {
                errorMessage = result.exceptionOrNull()?.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: defaultErrText
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ClayCanvas)
    ) {
        // Live page layer recorded into graphicsLayer for pixel-accurate dust capture.
        if (!isDissolving) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        graphicsLayer.record {
                            this@drawWithContent.drawContent()
                        }
                        drawLayer(graphicsLayer)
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

                                    if (needsRecentLogin) {
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = ClayYellowContainer,
                                            border = BorderStroke(1.dp, ClayYellow.copy(alpha = 0.65f)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("delete_account_reauth_notice")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                                verticalAlignment = Alignment.Top,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.VerifiedUser,
                                                    contentDescription = null,
                                                    tint = OnClayYellowContainer,
                                                    modifier = Modifier
                                                        .padding(top = 1.dp)
                                                        .size(20.dp)
                                                )
                                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text(
                                                        text = stringResource(R.string.delete_account_reauth_title),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = OnClayYellowContainer
                                                    )
                                                    Text(
                                                        text = stringResource(
                                                            R.string.delete_account_reauth_body,
                                                            snapshot.email
                                                        ),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = OnClayYellowContainer
                                                    )
                                                }
                                            }
                                        }
                                    }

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
                                        isDeleting = isDeletingAccount,
                                        onHoldComplete = ::startDeletion
                                    )

                                    Spacer(modifier = Modifier.height(10.dp))
                                }
                            }
                        }
                    }
                }
            }
        } else {
            PixelDustDissolveOverlay(
                particles = dustParticles,
                progress = dustProgress.value,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("delete_account_dust_overlay")
            )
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
    isDeleting: Boolean,
    onHoldComplete: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var isHolding by remember { mutableStateOf(false) }
    var rawProgress by remember { mutableFloatStateOf(0f) }
    var releasedEarly by remember { mutableStateOf(false) }
    var lastHapticSecond by remember { mutableIntStateOf(-1) }
    var shakePhase by remember { mutableFloatStateOf(0f) }
    val a11yActionLabel = stringResource(R.string.delete_account_a11y_action)

    val displayProgress by animateFloatAsState(
        targetValue = if (isDeleting) 1f else rawProgress,
        animationSpec = if (isHolding || isDeleting) {
            tween(durationMillis = 30, easing = LinearEasing)
        } else {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        },
        label = "hold_fill"
    )
    val scale by animateFloatAsState(
        targetValue = if (isDeleting) 1.0f else DeleteAccountHoldMath.inflateScale(rawProgress),
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "hold_inflate"
    )

    val shakeAmp = if (isHolding) DeleteAccountHoldMath.shakeAmplitudeDp(rawProgress) else 0f
    val shakeOffsetX = shakeAmp * sin(shakePhase.toDouble()).toFloat()
    val remainingSec = DeleteAccountHoldMath.remainingSecondsCeil(rawProgress)

    LaunchedEffect(isHolding, isDeleting) {
        if (!isHolding || isDeleting) {
            if (!isDeleting) {
                rawProgress = 0f
                lastHapticSecond = -1
            }
            return@LaunchedEffect
        }
        releasedEarly = false
        val startNanos = withFrameNanos { it }
        var completed = false
        while (isHolding && !completed) {
            val nowNanos = withFrameNanos { it }
            val elapsedMs = (nowNanos - startNanos) / 1_000_000L
            val nextProgress = DeleteAccountHoldMath.progressFromElapsedMs(elapsedMs)
            rawProgress = nextProgress
            shakePhase = (elapsedMs / 30f)

            val secMark = (elapsedMs / 1_000L).toInt()
            if (secMark > lastHapticSecond && secMark < 5) {
                lastHapticSecond = secMark
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }

            if (nextProgress >= 1f) {
                completed = true
                isHolding = false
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
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = shakeOffsetX * density
                }
                .heightIn(min = 58.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    if (isHolding || isDeleting) Color(0xFF6B1418) else ClayRedLip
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
                    if (!isDeleting) {
                        customActions = listOf(
                            CustomAccessibilityAction(label = a11yActionLabel) {
                                onHoldComplete()
                                true
                            }
                        )
                    }
                }
                .pointerInput(isDeleting) {
                    if (isDeleting) return@pointerInput
                    detectTapGestures(
                        onPress = {
                            releasedEarly = false
                            isHolding = true
                            val released = tryAwaitRelease()
                            if (released && isHolding && rawProgress < 1f) {
                                isHolding = false
                                releasedEarly = true
                            } else if (!released && isHolding && rawProgress < 1f) {
                                isHolding = false
                            }
                        }
                    )
                }
                .testTag("delete_account_hold_button"),
            contentAlignment = Alignment.Center
        ) {
            // Sweeping dark-crimson fill bar showing exact 5-second progress.
            if (displayProgress > 0.005f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .align(Alignment.CenterStart)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(displayProgress.coerceIn(0f, 1f))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color(0xFF8E0F1A),
                                        Color(0xFFB71422),
                                        Color(0xFFFF6B6B).copy(alpha = 0.9f)
                                    )
                                )
                            )
                    )
                }
            }

            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isDeleting) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.delete_account_deleting),
                        fontFamily = FredokaFontFamily,
                        fontSize = 16.sp,
                        color = Color.White,
                        maxLines = 1
                    )
                } else {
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
        }

        if (releasedEarly && !isHolding && !isDeleting) {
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
private fun PixelDustDissolveOverlay(
    particles: List<DustParticle>,
    progress: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (particles.isEmpty()) return@Canvas
        for (p in particles) {
            val localT = ((progress - p.startAt) / p.life).coerceIn(0f, 1f)
            if (localT <= 0f) {
                drawRect(
                    color = p.color,
                    topLeft = Offset(p.x, p.y),
                    size = Size(p.size, p.size)
                )
            } else if (localT < 1f) {
                val eased = localT * localT
                val swirl = sin((localT * p.swirlFreq * PI).toDouble()).toFloat() * p.swirlAmp * localT
                val drawX = p.x + p.vx * eased + swirl
                val drawY = p.y + p.vy * eased
                val alpha = (1f - localT).coerceIn(0f, 1f)
                val shrunk = (p.size * (1f - localT * 0.55f)).coerceAtLeast(1.5f)
                drawRect(
                    color = p.color.copy(alpha = p.color.alpha * alpha),
                    topLeft = Offset(drawX, drawY),
                    size = Size(shrunk, shrunk)
                )
            }
        }
    }
}

private fun buildDustParticles(
    bitmap: ImageBitmap?,
    backgroundColor: Color
): List<DustParticle> {
    val rng = Random(42_917)
    val out = ArrayList<DustParticle>(DeleteAccountHoldMath.TARGET_MAX_PARTICLES)

    if (bitmap != null && bitmap.width > 0 && bitmap.height > 0) {
        val w = bitmap.width
        val h = bitmap.height
        val step = DeleteAccountHoldMath.computeDustStepPx(w, h)
        val pixels = runCatching { bitmap.toPixelMap() }.getOrNull()
        if (pixels != null) {
            val bgR = (backgroundColor.red * 255f).toInt()
            val bgG = (backgroundColor.green * 255f).toInt()
            val bgB = (backgroundColor.blue * 255f).toInt()

            var y = 0
            while (y < h) {
                var x = 0
                while (x < w) {
                    val sampleX = (x + step / 2).coerceAtMost(w - 1)
                    val sampleY = (y + step / 2).coerceAtMost(h - 1)
                    val c = pixels[sampleX, sampleY]
                    val cr = (c.red * 255f).toInt()
                    val cg = (c.green * 255f).toInt()
                    val cb = (c.blue * 255f).toInt()
                    val diff = abs(cr - bgR) + abs(cg - bgG) + abs(cb - bgB)
                    if (c.alpha > 0.15f && diff > 14) {
                        val normX = x.toFloat() / w.toFloat()
                        val normY = y.toFloat() / h.toFloat()
                        val waveDelay = (normX * 0.24f + normY * 0.26f + rng.nextFloat() * 0.14f)
                            .coerceIn(0f, 0.56f)
                        out.add(
                            DustParticle(
                                x = x.toFloat(),
                                y = y.toFloat(),
                                size = step.toFloat() * (0.95f + rng.nextFloat() * 0.18f),
                                color = Color(
                                    AndroidColor.argb(
                                        (c.alpha * 255f).toInt().coerceIn(0, 255),
                                        cr,
                                        cg,
                                        cb
                                    )
                                ),
                                vx = 60f + rng.nextFloat() * 290f,
                                vy = -45f - rng.nextFloat() * 240f,
                                startAt = waveDelay,
                                life = (0.36f + rng.nextFloat() * 0.24f).coerceAtMost(1f - waveDelay),
                                swirlAmp = 10f + rng.nextFloat() * 32f,
                                swirlFreq = 1.4f + rng.nextFloat() * 2.2f
                            )
                        )
                    }
                    x += step
                }
                y += step
            }
        }
    }

    // Fallback procedural clay-colored dust specks if bitmap capture was unavailable.
    if (out.isEmpty()) {
        val fallbackPalette = listOf(ClayRed, ClayYellow, ClayBlue, ClayWhite, ClayMutedInk)
        repeat(420) {
            val px = rng.nextFloat() * 1000f
            val py = rng.nextFloat() * 1800f
            val delay = rng.nextFloat() * 0.45f
            out.add(
                DustParticle(
                    x = px,
                    y = py,
                    size = 10f + rng.nextFloat() * 10f,
                    color = fallbackPalette[it % fallbackPalette.size],
                    vx = 80f + rng.nextFloat() * 240f,
                    vy = -60f - rng.nextFloat() * 220f,
                    startAt = delay,
                    life = 0.5f,
                    swirlAmp = 14f + rng.nextFloat() * 24f,
                    swirlFreq = 2f
                )
            )
        }
    }
    return out
}
