package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.ZoomOutMap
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.remote.WordMeaningState
import com.example.domain.engine.PuzzleGenerator
import com.example.domain.engine.StarRatingEngine
import com.example.domain.model.GameMode
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageToken
import com.example.domain.model.PuzzleSession
import com.example.domain.model.ReadingPreferences
import com.example.domain.model.SentenceChunk
import com.example.domain.model.ShrinkLevel
import com.example.domain.model.TargetWord
import com.example.domain.model.WordClueKind
import com.example.ui.GameUiState
import com.example.ui.LoadingUiState
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.GoogleClayBeads
import com.example.ui.components.MinimalPxSlider
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueContainer
import com.example.ui.theme.ClayBlueLip
import com.example.ui.theme.ClayBlueTop
import com.example.ui.theme.ClayBorder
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
import com.example.ui.theme.ClayYellowLip
import com.example.ui.theme.ClayYellowTop
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.NunitoFontFamily
import com.example.ui.theme.OnClayBlueContainer
import com.example.ui.theme.OnClayGreenContainer
import com.example.ui.theme.OnClayRedContainer
import com.example.ui.theme.OnClayYellowContainer
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.ReadingCharcoalInk
import com.example.ui.theme.ReadingPaperEdge
import com.example.ui.theme.ReadingPaperWarm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

private val PdfViewerCanvasBg = Color(0xFFE8EEF9)

@Composable
fun GameScreen(
    gameState: GameUiState,
    elapsedSecondsFlow: StateFlow<Int> = remember { MutableStateFlow(gameState.elapsedSeconds) },
    loadingState: LoadingUiState,
    preferences: ReadingPreferences,
    wordMeaningState: WordMeaningState?,
    onBack: () -> Unit,
    onWordTapped: (PassageToken) -> Unit,
    onWordLongPressed: (PassageToken) -> Unit,
    onDismissWordMeaning: () -> Unit,
    onUseHint: () -> Unit,
    onShrinkPassage: () -> Unit,
    onRestoreFullText: () -> Unit,
    onNextPassage: () -> Unit,
    onReplayPassage: () -> Unit,
    onDismissBanner: () -> Unit,
    onUpdateFontSize: (Float) -> Unit
) {
    val session = gameState.session
    var showSettingsPopup by remember { mutableStateOf(false) }
    var showIntroWordsPopup by remember { mutableStateOf(false) }
    var lastIntroSessionSignature by remember { mutableStateOf<String?>(null) }
    var zoomResetTrigger by remember { mutableStateOf(0) }
    var currentScale by remember { mutableFloatStateOf(1f) }
    var foundToastWord by remember { mutableStateOf<String?>(null) }

    val wrongShakeX = remember { Animatable(0f) }
    val haptic = LocalHapticFeedback.current

    val sessionSignature = remember(session?.document?.id, session?.targetWords?.firstOrNull()?.id) {
        if (session == null) null else "${session.document.id}_${session.targetWords.joinToString(",") { it.id }}"
    }

    LaunchedEffect(sessionSignature) {
        if (sessionSignature != null && sessionSignature != lastIntroSessionSignature) {
            lastIntroSessionSignature = sessionSignature
            if (!gameState.isCompleted) {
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PdfViewerCanvasBg)
    ) {
        if (session == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text("Select a passage to begin.", style = MaterialTheme.typography.bodyLarge, color = ClayInk)
            }
        } else {
            // Distraction-Free Zoomable & Pannable White PDF Pages (Nixie One) with shake feedback
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset { IntOffset(wrongShakeX.value.roundToInt(), 0) }
            ) {
                PdfStackedPagesViewer(
                    session = session,
                    fontSizeSp = preferences.fontSizeSp,
                    activeHintTokenIds = gameState.activeHintTokenIds,
                    wrongTokenId = gameState.wrongTokenId,
                    zoomResetTrigger = zoomResetTrigger,
                    onScaleChanged = { currentScale = it },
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

        // Status banner if needed
        AnimatedVisibility(
            visible = gameState.statusBanner != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 66.dp, start = 20.dp, end = 20.dp)
        ) {
            gameState.statusBanner?.let { banner ->
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ClayWhite.copy(alpha = 0.97f),
                    border = BorderStroke(1.2.dp, ClayBorder),
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = banner,
                            style = MaterialTheme.typography.bodySmall,
                            color = ClayInk,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        TextButton(
                            onClick = onDismissBanner,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text("OK", style = MaterialTheme.typography.labelSmall, color = ClayBlue)
                        }
                    }
                }
            }
        }

        // Floating Top-Left Squishy Clay Back Button
        FloatingCornerCircleButton(
            onClick = onBack,
            accentTint = ClayBlue,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 14.dp, top = 12.dp)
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

        if (loadingState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PdfViewerCanvasBg.copy(alpha = 0.88f)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = ClayBlue, strokeWidth = 3.dp)
            }
        }
    }

    if (showIntroWordsPopup && session != null && !loadingState.isLoading) {
        TargetWordsIntroDialog(
            session = session,
            onDismiss = { showIntroWordsPopup = false }
        )
    }

    if (showSettingsPopup && session != null) {
        val liveElapsedSeconds by elapsedSecondsFlow.collectAsStateWithLifecycle()
        GameSettingsGearDialog(
            gameState = gameState,
            elapsedSeconds = liveElapsedSeconds,
            session = session,
            preferences = preferences,
            currentScale = currentScale,
            onDismiss = { showSettingsPopup = false },
            onUseHint = {
                onUseHint()
                showSettingsPopup = false
            },
            onShrinkPassage = {
                onShrinkPassage()
                showSettingsPopup = false
            },
            onRestoreFullText = {
                onRestoreFullText()
                showSettingsPopup = false
            },
            onNextPassage = {
                showSettingsPopup = false
                onNextPassage()
            },
            onResetZoom = {
                zoomResetTrigger++
                showSettingsPopup = false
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

    if (gameState.isCompleted && session != null) {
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
        targetValue = if (isPressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "floating_clay_circle"
    )

    Box(
        modifier = modifier
            .size(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .padding(bottom = 3.dp)
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = 3.dp)
                .shadow(6.dp, CircleShape, ambientColor = ClayWhiteLip, spotColor = ClayWhiteLip)
                .clip(CircleShape)
                .background(ClayWhiteLip)
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(ClayWhite, Color(0xFFF3F7FF))))
                .border(1.5.dp, accentTint.copy(alpha = 0.25f), CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                )
        ) {
            content()
        }
    }
}

@Immutable
private data class ImmutableTokenLookup(
    val map: Map<String, PassageToken>
)

@Immutable
private data class ChunkHighlights(
    val foundIds: Set<String> = emptySet(),
    val hintIds: Set<String> = emptySet(),
    val wrongTokenId: String? = null
) {
    val isEmpty: Boolean
        get() = foundIds.isEmpty() && hintIds.isEmpty() && wrongTokenId == null
}

@Immutable
private data class PreparedReadingChunk(
    val block: ReadingChunkBlock,
    val baseText: AnnotatedString,
    val tokenSpans: List<TokenCharSpan>,
    val spanByTokenId: Map<String, TokenCharSpan>
)

private fun prepareReadingChunk(block: ReadingChunkBlock): PreparedReadingChunk {
    val spans = ArrayList<TokenCharSpan>(block.sentences.size * 22)
    val spanMap = HashMap<String, TokenCharSpan>(block.sentences.size * 22)
    val base = buildAnnotatedString {
        var lastSentenceIdx = -1

        if (block.hasShrinkGapBefore) {
            withStyle(
                SpanStyle(
                    color = ClayBlue.copy(alpha = 0.78f),
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.SemiBold
                )
            ) {
                append("[ ... ] ")
            }
        }

        for (sentence in block.sentences) {
            if (lastSentenceIdx != -1) {
                append(" ")
                if (sentence.index > lastSentenceIdx + 1) {
                    withStyle(
                        SpanStyle(
                            color = ClayBlue.copy(alpha = 0.78f),
                            fontStyle = FontStyle.Italic,
                            fontWeight = FontWeight.SemiBold
                        )
                    ) {
                        append("[ ... ] ")
                    }
                }
            }

            for (token in sentence.tokens) {
                val startIdx = length
                append(token.text)
                val endIdx = length
                val span = TokenCharSpan(tokenId = token.id, start = startIdx, end = endIdx)
                spanMap[token.id] = span
                if (token.isWord) {
                    spans.add(span)
                }
            }

            lastSentenceIdx = sentence.index
        }
    }
    return PreparedReadingChunk(
        block = block,
        baseText = base,
        tokenSpans = spans,
        spanByTokenId = spanMap
    )
}

@Composable
private fun PdfStackedPagesViewer(
    session: PuzzleSession,
    fontSizeSp: Float,
    activeHintTokenIds: Set<String>,
    wrongTokenId: String?,
    zoomResetTrigger: Int,
    onScaleChanged: (Float) -> Unit,
    onWordTapped: (PassageToken) -> Unit,
    onWordLongPressed: (PassageToken) -> Unit,
    modifier: Modifier = Modifier
) {
    var scale by remember(session.document.id, session.shrinkLevel) { mutableFloatStateOf(1f) }
    var panX by remember(session.document.id, session.shrinkLevel) { mutableFloatStateOf(0f) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    val listState = rememberLazyListState()

    LaunchedEffect(zoomResetTrigger) {
        if (zoomResetTrigger > 0) {
            scale = 1f
            panX = 0f
            onScaleChanged(1f)
        }
    }

    val readingChunks = remember(session.visibleSentences) {
        splitSentencesIntoReadingChunks(session.visibleSentences, maxSentencesPerChunk = 5)
    }

    val initialPreparedChunks = remember(readingChunks) {
        readingChunks.take(10).map(::prepareReadingChunk)
    }
    val preparedChunks by produceState(
        initialValue = initialPreparedChunks,
        key1 = readingChunks
    ) {
        value = initialPreparedChunks
        if (readingChunks.size > initialPreparedChunks.size) {
            value = withContext(Dispatchers.Default) {
                readingChunks.map(::prepareReadingChunk)
            }
        }
    }

    val foundNormWords = remember(session.targetWords) {
        session.targetWords.filter { it.found }.map { it.normalizedWord }.toSet()
    }

    val foundTokenIds = remember(session.visibleSentences, foundNormWords) {
        if (foundNormWords.isEmpty()) {
            emptySet()
        } else {
            buildSet {
                for (sentence in session.visibleSentences) {
                    for (token in sentence.tokens) {
                        if (token.isWord && foundNormWords.any { PuzzleGenerator.matchesTarget(it, token.normalizedWord) }) {
                            add(token.id)
                        }
                    }
                }
            }
        }
    }

    val tokenLookup = remember(session.visibleSentences) {
        val map = buildMap {
            for (sentence in session.visibleSentences) {
                for (token in sentence.tokens) {
                    put(token.id, token)
                }
            }
        }
        ImmutableTokenLookup(map)
    }

    fun clampPanX(rawX: Float, targetScale: Float): Float {
        if (viewportSize.width == 0 || targetScale <= 1f) return 0f
        val extraWidth = viewportSize.width * (targetScale - 1f)
        return rawX.coerceIn(-extraWidth, 0f)
    }

    LaunchedEffect(viewportSize, scale) {
        if (viewportSize != IntSize.Zero) {
            panX = clampPanX(panX, scale)
        }
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { viewportSize = it }
            .pointerInput(session.document.id, session.shrinkLevel) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var gestureActive = false
                    var totalPan = Offset.Zero
                    var totalZoom = 1f
                    val touchSlop = viewConfiguration.touchSlop

                    do {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.count { it.pressed }
                        // Fast path: let LazyColumn own 1-finger vertical scroll & fling natively
                        if (pointerCount == 1 && scale <= 1.01f && !gestureActive) {
                            continue
                        }

                        val canceled = event.changes.any { it.isConsumed }
                        if (!canceled) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()

                            if (!gestureActive) {
                                totalZoom *= zoomChange
                                totalPan += panChange
                                val centroidSize = event.calculateCentroidSize(useCurrent = false)
                                val zoomMotion = abs(1f - totalZoom) * centroidSize
                                val isPinching = pointerCount > 1 && (zoomMotion > touchSlop || abs(1f - totalZoom) > 0.02f)
                                val isZoomedHorizontalPan = scale > 1.02f &&
                                    abs(totalPan.x) > touchSlop &&
                                    abs(totalPan.x) > abs(totalPan.y) * 1.15f
                                if (isPinching || isZoomedHorizontalPan) {
                                    gestureActive = true
                                }
                            }

                            if (gestureActive) {
                                val nextScale = (scale * zoomChange).coerceIn(1f, 2.8f)
                                val centroid = event.calculateCentroid(useCurrent = false)
                                val factor = nextScale / scale
                                val rawNextX = if (centroid != Offset.Unspecified) {
                                    centroid.x - (centroid.x - panX) * factor + panChange.x
                                } else {
                                    panX + panChange.x
                                }
                                scale = nextScale
                                panX = clampPanX(rawNextX, nextScale)
                                onScaleChanged(nextScale)

                                if (pointerCount > 1 && panChange.y != 0f) {
                                    listState.dispatchRawDelta(-panChange.y / nextScale)
                                }
                                event.changes.forEach {
                                    if (it.positionChanged()) it.consume()
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 66.dp, bottom = 28.dp, start = 14.dp, end = 14.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = scale
                    scaleY = scale
                    translationX = panX
                }
        ) {
            val totalChunkCount = readingChunks.size
            val allowLongPress = session.gameMode == GameMode.HUNT || session.gameMode == GameMode.LEVELS
            itemsIndexed(
                items = preparedChunks,
                key = { chunkIndex, _ -> "${session.document.id}_${session.shrinkLevel}_$chunkIndex" },
                contentType = { _, _ -> "reading_chunk" }
            ) { chunkIndex, preparedChunk ->
                val chunkBlock = preparedChunk.block
                val chunkHighlights = remember(foundTokenIds, activeHintTokenIds, wrongTokenId, chunkBlock) {
                    val found = if (foundTokenIds.isEmpty()) emptySet() else chunkBlock.tokenIds.intersect(foundTokenIds)
                    val hints = if (activeHintTokenIds.isEmpty()) emptySet() else chunkBlock.tokenIds.intersect(activeHintTokenIds)
                    val wrong = if (wrongTokenId != null && wrongTokenId in chunkBlock.tokenIds) wrongTokenId else null
                    ChunkHighlights(foundIds = found, hintIds = hints, wrongTokenId = wrong)
                }

                ContinuousReadingChunk(
                    title = if (chunkIndex == 0) session.document.title else null,
                    isFirst = chunkIndex == 0,
                    isLast = chunkIndex == totalChunkCount - 1,
                    prepared = preparedChunk,
                    highlights = chunkHighlights,
                    tokenLookup = tokenLookup,
                    fontSizeSp = fontSizeSp,
                    allowLongPressMeaning = allowLongPress,
                    onWordTapped = onWordTapped,
                    onWordLongPressed = onWordLongPressed,
                    modifier = Modifier.widthIn(max = 680.dp)
                )
            }
        }
    }
}

@Composable
private fun ContinuousReadingChunk(
    title: String?,
    isFirst: Boolean,
    isLast: Boolean,
    prepared: PreparedReadingChunk,
    highlights: ChunkHighlights,
    tokenLookup: ImmutableTokenLookup,
    fontSizeSp: Float,
    allowLongPressMeaning: Boolean,
    onWordTapped: (PassageToken) -> Unit,
    onWordLongPressed: (PassageToken) -> Unit,
    modifier: Modifier = Modifier
) {
    val block = prepared.block
    val annotatedPage = remember(prepared, highlights) {
        if (highlights.isEmpty) {
            prepared.baseText
        } else {
            val builder = AnnotatedString.Builder(prepared.baseText)
            for (hintId in highlights.hintIds) {
                val span = prepared.spanByTokenId[hintId] ?: continue
                builder.addStyle(SpanStyle(background = ClayYellowContainer), span.start, span.end)
            }
            for (foundId in highlights.foundIds) {
                val span = prepared.spanByTokenId[foundId] ?: continue
                builder.addStyle(
                    SpanStyle(
                        background = ClayGreenContainer,
                        color = OnClayGreenContainer,
                        fontWeight = FontWeight.Bold
                    ),
                    span.start,
                    span.end
                )
            }
            highlights.wrongTokenId?.let { wrongId ->
                prepared.spanByTokenId[wrongId]?.let { span ->
                    builder.addStyle(
                        SpanStyle(
                            background = ClayRed.copy(alpha = 0.26f),
                            color = OnClayRedContainer,
                            fontWeight = FontWeight.Bold
                        ),
                        span.start,
                        span.end
                    )
                }
            }
            builder.toAnnotatedString()
        }
    }

    var textLayoutResult by remember(prepared, fontSizeSp) { mutableStateOf<TextLayoutResult?>(null) }
    val haptic = LocalHapticFeedback.current
    val tapTolerancePx = with(LocalDensity.current) { 12.dp.toPx() }
    val latestLayout by rememberUpdatedState(textLayoutResult)
    val latestTokenSpans by rememberUpdatedState(prepared.tokenSpans)
    val latestTokenLookup by rememberUpdatedState(tokenLookup)
    val latestOnWordTapped by rememberUpdatedState(onWordTapped)
    val latestOnWordLongPressed by rememberUpdatedState(onWordLongPressed)
    val latestAllowLongPress by rememberUpdatedState(allowLongPressMeaning)
    val latestTapTolerancePx by rememberUpdatedState(tapTolerancePx)

    val topPadding = when {
        isFirst -> 24.dp
        block.startsNewParagraph -> 14.dp
        else -> 0.dp
    }
    val bottomPadding = if (isLast) 26.dp else 0.dp

    val containerModifier = if (isFirst || isLast) {
        val cornerShape = remember(isFirst, isLast) {
            RoundedCornerShape(
                topStart = if (isFirst) 16.dp else 0.dp,
                topEnd = if (isFirst) 16.dp else 0.dp,
                bottomStart = if (isLast) 16.dp else 0.dp,
                bottomEnd = if (isLast) 16.dp else 0.dp
            )
        }
        modifier.fillMaxWidth().clip(cornerShape)
    } else {
        modifier.fillMaxWidth()
    }

    Box(
        modifier = containerModifier
            .background(ReadingPaperWarm)
            .drawBehind {
                val strokePx = 1.dp.toPx()
                // Crisp outer sheet edge without horizontal seams between chunks
                drawLine(
                    color = ReadingPaperEdge,
                    start = Offset(0f, 0f),
                    end = Offset(0f, size.height),
                    strokeWidth = strokePx
                )
                drawLine(
                    color = ReadingPaperEdge,
                    start = Offset(size.width, 0f),
                    end = Offset(size.width, size.height),
                    strokeWidth = strokePx
                )
                if (isFirst) {
                    drawLine(
                        color = ReadingPaperEdge,
                        start = Offset(0f, 0f),
                        end = Offset(size.width, 0f),
                        strokeWidth = strokePx
                    )
                }
                if (isLast) {
                    drawLine(
                        color = ReadingPaperEdge,
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = strokePx
                    )
                }
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = topPadding, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (title != null) {
                Text(
                    text = title,
                    fontFamily = PlusJakartaSansFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = (fontSizeSp + 4f).sp,
                    lineHeight = ((fontSizeSp + 4f) * 1.28f).sp,
                    letterSpacing = 0.1.sp,
                    color = ReadingCharcoalInk
                )
            }

            Text(
                text = annotatedPage,
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = fontSizeSp.sp,
                lineHeight = (fontSizeSp * 1.6f).sp,
                letterSpacing = 0.15.sp,
                textAlign = TextAlign.Start,
                color = ReadingCharcoalInk,
                onTextLayout = { layout -> textLayoutResult = layout },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("passage_interactive_text")
                    .pointerInput(allowLongPressMeaning) {
                        detectTapGestures(
                            onLongPress = if (latestAllowLongPress) {
                                { pressOffset ->
                                    val layout = latestLayout ?: return@detectTapGestures
                                    val pressedId = resolveTappedTokenIdFromLayout(
                                        layout = layout,
                                        tapX = pressOffset.x,
                                        tapY = pressOffset.y,
                                        tokenSpans = latestTokenSpans,
                                        maxTolerancePx = latestTapTolerancePx
                                    ) ?: return@detectTapGestures
                                    latestTokenLookup.map[pressedId]?.let { token ->
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        latestOnWordLongPressed(token)
                                    }
                                }
                            } else {
                                null
                            },
                            onTap = { tapOffset ->
                                val layout = latestLayout ?: return@detectTapGestures
                                val tappedId = resolveTappedTokenIdFromLayout(
                                    layout = layout,
                                    tapX = tapOffset.x,
                                    tapY = tapOffset.y,
                                    tokenSpans = latestTokenSpans,
                                    maxTolerancePx = latestTapTolerancePx
                                ) ?: return@detectTapGestures
                                latestTokenLookup.map[tappedId]?.let(latestOnWordTapped)
                            }
                        )
                    }
            )
        }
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
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ClayCard(
            cornerRadius = 28.dp,
            lipHeight = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 520.dp)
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (session.gameMode) {
                                GameMode.LEVELS -> "Level ${session.levelSpec.levelNumber}"
                                GameMode.DAILY -> "Daily Edition · ${session.levelSpec.tierName}"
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
                    GoogleClayBeads()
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

@Composable
private fun GameSettingsGearDialog(
    gameState: GameUiState,
    elapsedSeconds: Int,
    session: PuzzleSession,
    preferences: ReadingPreferences,
    currentScale: Float,
    onDismiss: () -> Unit,
    onUseHint: () -> Unit,
    onShrinkPassage: () -> Unit,
    onRestoreFullText: () -> Unit,
    onNextPassage: () -> Unit,
    onResetZoom: () -> Unit,
    onFontSizeChange: (Float) -> Unit
) {
    val foundCount = session.targetWords.count { it.found }
    val totalCount = session.targetWords.size

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ClayCard(
            cornerRadius = 28.dp,
            lipHeight = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 20.dp)
                .widthIn(max = 540.dp)
                .testTag("settings_popup_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = ClayInk
                        )
                    }
                }

                Text(
                    text = "TARGET WORDS & CLUES",
                    style = MaterialTheme.typography.labelSmall,
                    color = ClayBlue
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    session.targetWords.forEachIndexed { idx, target ->
                        TargetWordPopupRow(target = target, index = idx)
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = ClayBorder.copy(alpha = 0.6f))

                Text(
                    text = "CLAY TOOLS & ACTIONS",
                    style = MaterialTheme.typography.labelSmall,
                    color = ClayRed
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PopupClayActionTile(
                        icon = Icons.Rounded.Lightbulb,
                        label = "Hint (${gameState.hintsUsed}/${StarRatingEngine.MAX_LEVEL_HINTS})",
                        topColor = ClayYellowContainer,
                        bottomColor = Color(0xFFFFEEBD),
                        lipColor = Color(0xFFE7CA74),
                        contentTint = OnClayYellowContainer,
                        enabled = !gameState.isCompleted && gameState.hintsUsed < StarRatingEngine.MAX_LEVEL_HINTS,
                        onClick = onUseHint,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("hint_button")
                    )

                    if (session.shrinkLevel != ShrinkLevel.FOCUSED && gameState.shrinkCount < StarRatingEngine.MAX_LEVEL_SHRINKS) {
                        PopupClayActionTile(
                            icon = Icons.Rounded.Compress,
                            label = "Shrink (${gameState.shrinkCount}/${StarRatingEngine.MAX_LEVEL_SHRINKS})",
                            topColor = ClayRedContainer,
                            bottomColor = Color(0xFFF9D7D4),
                            lipColor = Color(0xFFE5AAA5),
                            contentTint = OnClayRedContainer,
                            enabled = !gameState.isCompleted,
                            onClick = onShrinkPassage,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("shrink_button")
                        )
                    } else {
                        PopupClayActionTile(
                            icon = Icons.Rounded.UnfoldMore,
                            label = "Full Text",
                            topColor = ClayRedContainer,
                            bottomColor = Color(0xFFF9D7D4),
                            lipColor = Color(0xFFE5AAA5),
                            contentTint = OnClayRedContainer,
                            onClick = onRestoreFullText,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("restore_full_button")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (session.shrinkLevel == ShrinkLevel.CONDENSED) {
                        PopupClayActionTile(
                            icon = Icons.Rounded.UnfoldMore,
                            label = "Restore Full",
                            topColor = ClayRedContainer,
                            bottomColor = Color(0xFFF9D7D4),
                            lipColor = Color(0xFFE5AAA5),
                            contentTint = OnClayRedContainer,
                            onClick = onRestoreFullText,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("restore_full_button")
                        )
                    }

                    if (currentScale > 1.04f) {
                        PopupClayActionTile(
                            icon = Icons.Rounded.ZoomOutMap,
                            label = "Reset ${(currentScale * 100).roundToInt()}%",
                            topColor = ClayBlueContainer,
                            bottomColor = Color(0xFFD5E5FE),
                            lipColor = Color(0xFFA7C5F5),
                            contentTint = ClayBlue,
                            onClick = onResetZoom,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pdf_zoom_reset_button")
                        )
                    }

                    PopupClayActionTile(
                        icon = Icons.AutoMirrored.Rounded.ArrowForward,
                        label = "Next Passage",
                        topColor = ClayGreenContainer,
                        bottomColor = Color(0xFFD2EEDB),
                        lipColor = Color(0xFFA4D8B4),
                        contentTint = OnClayGreenContainer,
                        onClick = onNextPassage,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("next_passage_button")
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = ClayBorder.copy(alpha = 0.6f))

                MinimalPxSlider(
                    value = preferences.fontSizeSp,
                    onValueChange = onFontSizeChange,
                    label = "Text size",
                    modifier = Modifier.testTag("font_size_slider")
                )
            }
        }
    }
}

@Composable
private fun TargetWordPopupRow(target: TargetWord, index: Int) {
    val badgeColor = when (index % 4) {
        0 -> ClayBlue
        1 -> ClayRed
        2 -> ClayYellowLip
        else -> ClayGreen
    }
    val bg = if (target.found) ClayGreenContainer else ClaySoftTray
    val textColor = if (target.found) OnClayGreenContainer else ClayInk

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(1.dp, if (target.found) ClayGreen.copy(alpha = 0.35f) else ClayBorder.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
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
private fun VictoryDialog(
    gameState: GameUiState,
    session: PuzzleSession,
    onNextPassage: () -> Unit,
    onReplay: () -> Unit,
    onBackToLibrary: () -> Unit
) {
    val totalTaps = (session.targetWords.size + gameState.mistakes).coerceAtLeast(1)
    val accuracyPct = ((session.targetWords.size.toFloat() / totalTaps.toFloat()) * 100).toInt()
    val isLevels = session.gameMode == GameMode.LEVELS
    val isDaily = session.gameMode == GameMode.DAILY
    val starsEarned = gameState.earnedStars.coerceIn(0, StarRatingEngine.MAX_STARS_PER_LEVEL)
    val starsText = if (starsEarned > 0) {
        "${"★".repeat(starsEarned)}${"☆".repeat(StarRatingEngine.MAX_STARS_PER_LEVEL - starsEarned)}  ($starsEarned/5)"
    } else {
        "No Stars Yet"
    }

    AlertDialog(
        onDismissRequest = {},
        containerColor = ClayWhite,
        shape = RoundedCornerShape(28.dp),
        title = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_clay_victory_trophy_1796890320756),
                    contentDescription = "Victory clay trophy",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(84.dp)
                        .clip(RoundedCornerShape(20.dp))
                )
                if (isLevels) {
                    Text(
                        text = starsText,
                        style = MaterialTheme.typography.labelLarge,
                        color = ClayYellowLip
                    )
                }
                Text(
                    text = when (session.gameMode) {
                        GameMode.LEVELS -> "Level ${session.levelSpec.levelNumber} Cleared!"
                        GameMode.DAILY -> "Daily Edition Complete!"
                        GameMode.HUNT -> "Hunt Edition Completed!"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = ClayInk,
                    textAlign = TextAlign.Center
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = when {
                        isLevels && gameState.unlockedNewBatch ->
                            "${LevelSpec.BATCH_UNLOCK_STARS_THRESHOLD} stars collected! The next ${LevelSpec.BATCH_SIZE} levels are now open."
                        isLevels ->
                            "Earned $starsEarned of 5 stars toward unlocking the next ${LevelSpec.BATCH_SIZE} levels. Replay anytime for 5★!"
                        isDaily ->
                            "You solved today's front-page dispatch in ${formatElapsed(gameState.elapsedSeconds)}."
                        else ->
                            "All ${session.targetWords.size} words found in \"${session.document.title}\"."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = ClayMutedInk
                )
                HorizontalDivider(thickness = 1.dp, color = ClayBorder.copy(alpha = 0.6f))
                StatLine("Score", "${gameState.score} pts", ClayBlue)
                StatLine("Accuracy", "$accuracyPct%", ClayGreen)
                StatLine("Time", formatElapsed(gameState.elapsedSeconds), ClayYellowLip)
                StatLine("Hints Used", "${gameState.hintsUsed}/${StarRatingEngine.MAX_LEVEL_HINTS}", ClayRed)
                StatLine("Shrinks Used", "${gameState.shrinkCount}/${StarRatingEngine.MAX_LEVEL_SHRINKS}", ClayInk)
            }
        },
        confirmButton = {
            val primaryAction = onNextPassage
            val primaryLabel = when {
                isLevels -> "Next Level"
                isDaily -> "Replay Daily"
                else -> "Next Passage"
            }
            ClayButton(
                onClick = primaryAction,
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
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
        }
    )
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

@Composable
private fun WordMeaningDialog(
    state: WordMeaningState,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ClayCard(
            cornerRadius = 26.dp,
            lipHeight = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .widthIn(max = 460.dp)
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
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                    contentDescription = "Word Dictionary",
                                    tint = ClayBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = state.word,
                                fontFamily = FredokaFontFamily,
                                fontSize = 23.sp,
                                color = ClayInk
                            )
                            if (state is WordMeaningState.Ready && state.partOfSpeech != null) {
                                Text(
                                    text = state.partOfSpeech,
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 12.5.sp,
                                    color = ClayBlue
                                )
                            }
                        }
                    }

                    if (state is WordMeaningState.Ready) {
                        Surface(
                            shape = CircleShape,
                            color = if (state.isOffline) ClayGreenContainer else ClayBlueContainer
                        ) {
                            Text(
                                text = if (state.isOffline) "OFFLINE" else "DICTIONARY",
                                fontFamily = FredokaFontFamily,
                                fontSize = 11.sp,
                                color = if (state.isOffline) OnClayGreenContainer else OnClayBlueContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = ClayBorder.copy(alpha = 0.6f))

                when (state) {
                    is WordMeaningState.Loading -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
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
                        Text(
                            text = state.definition,
                            fontFamily = NunitoFontFamily,
                            fontSize = 16.sp,
                            lineHeight = 23.sp,
                            color = ClayInk
                        )
                        if (state.synonym != null || state.antonym != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                state.synonym?.let { syn ->
                                    Surface(
                                        shape = CircleShape,
                                        color = ClayGreenContainer,
                                        modifier = Modifier.weight(1f, fill = false)
                                    ) {
                                        Text(
                                            text = "Similar: $syn",
                                            fontFamily = FredokaFontFamily,
                                            fontSize = 12.5.sp,
                                            color = OnClayGreenContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                                state.antonym?.let { ant ->
                                    Surface(
                                        shape = CircleShape,
                                        color = ClayRedContainer,
                                        modifier = Modifier.weight(1f, fill = false)
                                    ) {
                                        Text(
                                            text = "Opposite: $ant",
                                            fontFamily = FredokaFontFamily,
                                            fontSize = 12.5.sp,
                                            color = OnClayRedContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    is WordMeaningState.NotFound -> {
                        Text(
                            text = "No offline or live dictionary entry found right now for \"${state.word}\". Try again when connected!",
                            fontFamily = NunitoFontFamily,
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
                            color = ClayMutedInk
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

