package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.engine.PuzzleGenerator
import com.example.domain.model.GameMode
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageFontOption
import com.example.domain.model.PassageToken
import com.example.domain.model.PuzzleSession
import com.example.domain.model.ReadingPreferences
import com.example.domain.model.SentenceChunk
import com.example.domain.model.ShrinkLevel
import com.example.domain.model.TargetWord
import com.example.domain.model.WordClueKind
import com.example.ui.GameUiState
import com.example.ui.LoadingUiState
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EditorialInk
import com.example.ui.theme.EditorialNavy
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.ErrorCrimsonContainer
import com.example.ui.theme.FoundEmerald
import com.example.ui.theme.FoundEmeraldContainer
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.HintGoldContainer
import com.example.ui.theme.InkDark
import com.example.ui.theme.OnFoundEmeraldContainer
import com.example.ui.theme.SoftTileSurface
import com.example.ui.theme.TealAccent
import com.example.ui.theme.toFontFamily
import kotlin.math.abs
import kotlin.math.roundToInt

private const val TOKEN_ANNOTATION_TAG = "LEXI_TOKEN"
private val PdfViewerCanvasBg = Color(0xFFE3E0DA)
private val PdfSheetEdge = Color(0xFFD2CEC5)

@Composable
fun GameScreen(
    gameState: GameUiState,
    loadingState: LoadingUiState,
    preferences: ReadingPreferences,
    onBack: () -> Unit,
    onWordTapped: (PassageToken) -> Unit,
    onUseHint: () -> Unit,
    onShrinkPassage: () -> Unit,
    onRestoreFullText: () -> Unit,
    onNextPassage: () -> Unit,
    onReplayPassage: () -> Unit,
    onDismissBanner: () -> Unit,
    onUpdateFontSize: (Float) -> Unit,
    onUpdateFontOption: (PassageFontOption) -> Unit
) {
    val session = gameState.session
    var showSettingsPopup by remember { mutableStateOf(false) }
    var showIntroWordsPopup by remember { mutableStateOf(false) }
    var lastIntroSessionSignature by remember { mutableStateOf<String?>(null) }
    var zoomResetTrigger by remember { mutableStateOf(0) }
    var currentScale by remember { mutableFloatStateOf(1f) }

    val haptic = LocalHapticFeedback.current

    // Automatically open target words / clues pop-up whenever a fresh puzzle starts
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

    LaunchedEffect(gameState.lastFoundWord) {
        if (gameState.lastFoundWord != null) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    LaunchedEffect(gameState.wrongTokenId) {
        if (gameState.wrongTokenId != null) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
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
                Text("Select a passage to begin.", style = MaterialTheme.typography.bodyLarge, color = InkDark)
            }
        } else {
            // Pure Distraction-Free Zoomable & Pannable PDF Pages
            PdfStackedPagesViewer(
                session = session,
                preferences = preferences,
                hintedSentenceIndex = gameState.hintedSentenceIndex,
                wrongTokenId = gameState.wrongTokenId,
                zoomResetTrigger = zoomResetTrigger,
                onScaleChanged = { currentScale = it },
                onWordTapped = onWordTapped,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Subtle temporary status banner if needed (e.g., offline notice or shrink confirmation)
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
                    color = Color.White.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, PdfSheetEdge),
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = banner,
                            style = MaterialTheme.typography.bodySmall,
                            color = InkDark,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        TextButton(
                            onClick = onDismissBanner,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text("OK", style = MaterialTheme.typography.labelSmall, color = CrimsonPrimary)
                        }
                    }
                }
            }
        }

        // Floating Top-Left Back Arrow (only minimal corner chrome while reading)
        FloatingCornerCircleButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 14.dp, top = 12.dp)
                .testTag("game_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = InkDark,
                modifier = Modifier.size(22.dp)
            )
        }

        // Floating Top-Right Settings Gear (only minimal corner chrome while reading)
        FloatingCornerCircleButton(
            onClick = { showSettingsPopup = true },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(end = 14.dp, top = 12.dp)
                .testTag("game_settings_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = "Words & Game Settings",
                tint = InkDark,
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
                CircularProgressIndicator(color = CrimsonPrimary, strokeWidth = 3.dp)
            }
        }
    }

    // Pop-up 1: Auto Target Words / Definitions Brief when game begins
    if (showIntroWordsPopup && session != null && !loadingState.isLoading) {
        TargetWordsIntroDialog(
            session = session,
            onDismiss = { showIntroWordsPopup = false }
        )
    }

    // Pop-up 2: Settings Gear Pop-up (Words + Clues + Hint + Shrink + Next + Zoom Reset + Fonts)
    if (showSettingsPopup && session != null) {
        GameSettingsGearDialog(
            gameState = gameState,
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
            onFontOptionChange = onUpdateFontOption,
            onFontSizeChange = onUpdateFontSize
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
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.90f),
        contentColor = InkDark,
        border = BorderStroke(1.dp, Color.Black.copy(alpha = 0.12f)),
        shadowElevation = 4.dp,
        modifier = modifier.size(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
private fun PdfStackedPagesViewer(
    session: PuzzleSession,
    preferences: ReadingPreferences,
    hintedSentenceIndex: Int?,
    wrongTokenId: String?,
    zoomResetTrigger: Int,
    onScaleChanged: (Float) -> Unit,
    onWordTapped: (PassageToken) -> Unit,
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

    val pdfPages = remember(session.visibleSentences) {
        splitSentencesIntoPdfPages(session.visibleSentences, targetWordsPerPage = 190)
    }

    val foundNormWords = remember(session.targetWords) {
        session.targetWords.filter { it.found }.map { it.normalizedWord }.toSet()
    }

    val tokenLookup = remember(session.visibleSentences) {
        session.visibleSentences
            .flatMap { it.tokens }
            .associateBy { it.id }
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
                    var pastTouchSlop = false
                    var totalPan = Offset.Zero
                    var totalZoom = 1f
                    val touchSlop = viewConfiguration.touchSlop

                    do {
                        val event = awaitPointerEvent()
                        val canceled = event.changes.any { it.isConsumed }
                        if (!canceled) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val pointerCount = event.changes.count { it.pressed }

                            if (!pastTouchSlop) {
                                totalZoom *= zoomChange
                                totalPan += panChange
                                val centroidSize = event.calculateCentroidSize(useCurrent = false)
                                val zoomMotion = abs(1f - totalZoom) * centroidSize
                                val horizontalPan = abs(totalPan.x)
                                val isZooming = pointerCount > 1 || zoomMotion > touchSlop
                                val isZoomedPan = scale > 1.02f && horizontalPan > touchSlop
                                if (isZooming || isZoomedPan) {
                                    pastTouchSlop = true
                                }
                            }

                            if (pastTouchSlop) {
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

                                if (panChange.y != 0f) {
                                    listState.dispatchRawDelta(-panChange.y / nextScale)
                                }
                                event.changes.forEach {
                                    if (it.positionChanged()) it.consume()
                                }
                            }
                        }
                    } while (!canceled && event.changes.any { it.pressed })
                }
            }
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 64.dp, bottom = 28.dp, start = 14.dp, end = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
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
            itemsIndexed(pdfPages) { pageIndex, pageSentences ->
                PdfSinglePageSheet(
                    title = if (pageIndex == 0) session.document.title else null,
                    pageFooter = if (pdfPages.size > 1) "Page ${pageIndex + 1} of ${pdfPages.size}" else null,
                    sentences = pageSentences,
                    foundNormWords = foundNormWords,
                    tokenLookup = tokenLookup,
                    hintedSentenceIndex = hintedSentenceIndex,
                    wrongTokenId = wrongTokenId,
                    preferences = preferences,
                    onWordTapped = onWordTapped,
                    modifier = Modifier.widthIn(max = 680.dp)
                )
            }
        }
    }
}

@Composable
private fun PdfSinglePageSheet(
    title: String?,
    pageFooter: String?,
    sentences: List<SentenceChunk>,
    foundNormWords: Set<String>,
    tokenLookup: Map<String, PassageToken>,
    hintedSentenceIndex: Int?,
    wrongTokenId: String?,
    preferences: ReadingPreferences,
    onWordTapped: (PassageToken) -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary

    val annotatedPage: AnnotatedString = remember(
        sentences,
        foundNormWords,
        hintedSentenceIndex,
        wrongTokenId
    ) {
        buildAnnotatedString {
            var lastParagraphIdx = -1
            var lastSentenceIdx = -1

            sentences.forEach { sentence ->
                if (lastParagraphIdx != -1) {
                    if (sentence.paragraphIndex != lastParagraphIdx) {
                        append("\n\n")
                    } else {
                        append(" ")
                    }
                    if (sentence.index > lastSentenceIdx + 1) {
                        withStyle(
                            SpanStyle(
                                color = primaryColor.copy(alpha = 0.72f),
                                fontStyle = FontStyle.Italic,
                                fontWeight = FontWeight.SemiBold
                            )
                        ) {
                            append("[ ... ] ")
                        }
                    }
                }

                val isHintedSentence = sentence.index == hintedSentenceIndex
                sentence.tokens.forEach { token ->
                    if (token.isWord) {
                        val isFound = foundNormWords.any {
                            PuzzleGenerator.matchesTarget(it, token.normalizedWord)
                        }
                        val isWrong = token.id == wrongTokenId

                        val spanStyle = when {
                            isFound -> SpanStyle(
                                background = FoundEmeraldContainer,
                                color = OnFoundEmeraldContainer,
                                fontWeight = FontWeight.Bold
                            )
                            isWrong -> SpanStyle(
                                background = ErrorCrimsonContainer,
                                color = ErrorCrimson,
                                fontWeight = FontWeight.Bold
                            )
                            isHintedSentence -> SpanStyle(background = HintGoldContainer)
                            else -> SpanStyle()
                        }

                        pushStringAnnotation(tag = TOKEN_ANNOTATION_TAG, annotation = token.id)
                        withStyle(spanStyle) {
                            append(token.text)
                        }
                        pop()
                    } else {
                        if (isHintedSentence) {
                            withStyle(SpanStyle(background = HintGoldContainer)) {
                                append(token.text)
                            }
                        } else {
                            append(token.text)
                        }
                    }
                }

                lastParagraphIdx = sentence.paragraphIndex
                lastSentenceIdx = sentence.index
            }
        }
    }

    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    Surface(
        shape = RoundedCornerShape(3.dp),
        color = Color.White,
        border = BorderStroke(0.8.dp, PdfSheetEdge),
        shadowElevation = 4.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 26.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (title != null) {
                Text(
                    text = title,
                    fontFamily = preferences.fontOption.toFontFamily(),
                    fontWeight = FontWeight.Bold,
                    fontSize = (preferences.fontSizeSp + 4f).sp,
                    lineHeight = ((preferences.fontSizeSp + 4f) * 1.25f).sp,
                    color = InkDark
                )
            }

            Text(
                text = annotatedPage,
                fontFamily = preferences.fontOption.toFontFamily(),
                fontSize = preferences.fontSizeSp.sp,
                lineHeight = (preferences.fontSizeSp * 1.56f).sp,
                textAlign = TextAlign.Justify,
                color = InkDark,
                onTextLayout = { layout -> textLayoutResult = layout },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("passage_interactive_text")
                    .pointerInput(annotatedPage) {
                        detectTapGestures { tapOffset ->
                            val layout = textLayoutResult ?: return@detectTapGestures
                            val charIndex = layout.getOffsetForPosition(tapOffset)
                            val annotation = annotatedPage
                                .getStringAnnotations(TOKEN_ANNOTATION_TAG, charIndex, charIndex)
                                .firstOrNull()
                            if (annotation != null) {
                                tokenLookup[annotation.item]?.let(onWordTapped)
                            }
                        }
                    }
            )

            if (pageFooter != null) {
                Text(
                    text = pageFooter,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF7B7770),
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

private fun splitSentencesIntoPdfPages(
    sentences: List<SentenceChunk>,
    targetWordsPerPage: Int = 185
): List<List<SentenceChunk>> {
    if (sentences.isEmpty()) return emptyList()
    val paragraphs = sentences.groupBy { it.paragraphIndex }.values.toList()
    val pages = mutableListOf<MutableList<SentenceChunk>>()
    var currentPage = mutableListOf<SentenceChunk>()
    var currentWords = 0

    for (paraSentences in paragraphs) {
        val paraWords = paraSentences.sumOf { it.wordCount }
        if (currentPage.isNotEmpty() && currentWords >= 105 && currentWords + paraWords > targetWordsPerPage + 25) {
            pages.add(currentPage)
            currentPage = mutableListOf()
            currentWords = 0
        }
        currentPage.addAll(paraSentences)
        currentWords += paraWords
    }
    if (currentPage.isNotEmpty()) {
        pages.add(currentPage)
    }
    return pages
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
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color.White,
            shadowElevation = 12.dp,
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
                                GameMode.LEVELS -> "Offline Level ${session.levelSpec.levelNumber} · ${session.document.wordCount} words"
                                GameMode.DAILY -> "Daily Edition · ${session.levelSpec.tierName}"
                                GameMode.HUNT -> session.document.theme.label
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = CrimsonPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Words to Hunt (${session.targetWords.size})",
                            style = MaterialTheme.typography.headlineMedium,
                            color = InkDark
                        )
                    }
                }

                Text(
                    text = "Memorize or note these clues, then tap the matching words directly inside the reading page. Open the top-right gear anytime to view them again.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    session.targetWords.forEach { target ->
                        TargetWordPopupRow(target = target)
                    }
                }

                Button(
                    onClick = onDismiss,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrimsonPrimary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("start_reading_button")
                ) {
                    Text(
                        text = "Start Reading",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun GameSettingsGearDialog(
    gameState: GameUiState,
    session: PuzzleSession,
    preferences: ReadingPreferences,
    currentScale: Float,
    onDismiss: () -> Unit,
    onUseHint: () -> Unit,
    onShrinkPassage: () -> Unit,
    onRestoreFullText: () -> Unit,
    onNextPassage: () -> Unit,
    onResetZoom: () -> Unit,
    onFontOptionChange: (PassageFontOption) -> Unit,
    onFontSizeChange: (Float) -> Unit
) {
    val foundCount = session.targetWords.count { it.found }
    val totalCount = session.targetWords.size

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color.White,
            shadowElevation = 14.dp,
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
                // Header Row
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
                            color = InkDark
                        )
                        Text(
                            text = "$foundCount/$totalCount found · ${gameState.score} pts · ${formatElapsed(gameState.elapsedSeconds)} · ${session.visibleWordCount}w",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = InkDark
                        )
                    }
                }

                // Target Words & Definitions Section
                Text(
                    text = "TARGET WORDS & CLUES",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    session.targetWords.forEach { target ->
                        TargetWordPopupRow(target = target)
                    }
                }

                HorizontalDivider(thickness = 0.6.dp, color = MaterialTheme.colorScheme.outlineVariant)

                // Helper Actions: Hint, Shrink · Ad / Full Text, Next Passage, Reset Zoom
                Text(
                    text = "TOOLS & ACTIONS",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PopupActionTile(
                        icon = Icons.Rounded.Lightbulb,
                        label = "Hint",
                        tint = AntiqueGold,
                        enabled = !gameState.isCompleted,
                        onClick = onUseHint,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("hint_button")
                    )

                    if (session.shrinkLevel != ShrinkLevel.FOCUSED) {
                        PopupActionTile(
                            icon = Icons.Rounded.Compress,
                            label = if (session.shrinkLevel == ShrinkLevel.FULL) "Shrink · Ad" else "Shrink+",
                            tint = CrimsonPrimary,
                            enabled = !gameState.isCompleted,
                            onClick = onShrinkPassage,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("shrink_button")
                        )
                    } else {
                        PopupActionTile(
                            icon = Icons.Rounded.UnfoldMore,
                            label = "Full Text",
                            tint = CrimsonPrimary,
                            onClick = onRestoreFullText,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("restore_full_button")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (session.shrinkLevel == ShrinkLevel.CONDENSED) {
                        PopupActionTile(
                            icon = Icons.Rounded.UnfoldMore,
                            label = "Restore Full",
                            tint = CrimsonPrimary,
                            onClick = onRestoreFullText,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("restore_full_button")
                        )
                    }

                    if (currentScale > 1.04f) {
                        PopupActionTile(
                            icon = Icons.Rounded.ZoomOutMap,
                            label = "Reset ${(currentScale * 100).roundToInt()}%",
                            tint = InkDark,
                            onClick = onResetZoom,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pdf_zoom_reset_button")
                        )
                    }

                    PopupActionTile(
                        icon = Icons.AutoMirrored.Rounded.ArrowForward,
                        label = "Next Passage",
                        tint = CrimsonPrimary,
                        onClick = onNextPassage,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("next_passage_button")
                    )
                }

                HorizontalDivider(thickness = 0.6.dp, color = MaterialTheme.colorScheme.outlineVariant)

                // Typography & Text Size inside the Gear pop-up
                Text(
                    text = "PAGE FONT & SIZE",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PassageFontOption.entries.forEach { option ->
                        val selected = preferences.fontOption == option
                        Surface(
                            onClick = { onFontOptionChange(option) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) TealAccent else SoftTileSurface,
                            border = if (selected) BorderStroke(1.5.dp, InkDark) else null,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("font_card_${option.name.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Abc",
                                    fontFamily = option.toFontFamily(),
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = InkDark
                                )
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkDark
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Text size",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${preferences.fontSizeSp.toInt()} px",
                            style = MaterialTheme.typography.labelMedium,
                            color = CrimsonPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Slider(
                        value = preferences.fontSizeSp,
                        onValueChange = onFontSizeChange,
                        valueRange = 14f..22f,
                        steps = 7,
                        colors = SliderDefaults.colors(
                            thumbColor = CrimsonPrimary,
                            activeTrackColor = CrimsonPrimary
                        ),
                        modifier = Modifier.testTag("font_size_slider")
                    )
                }
            }
        }
    }
}

@Composable
private fun TargetWordPopupRow(target: TargetWord) {
    val bg = if (target.found) FoundEmeraldContainer else SoftTileSurface
    val textColor = if (target.found) OnFoundEmeraldContainer else InkDark

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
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
                    tint = FoundEmerald,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Surface(
                    shape = CircleShape,
                    color = CrimsonPrimary.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = target.clueKind.tag,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = CrimsonPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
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
private fun PopupActionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = SoftTileSurface,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (enabled) tint else tint.copy(alpha = 0.35f),
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (enabled) InkDark else InkDark.copy(alpha = 0.4f),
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
    val starsText = if (gameState.earnedStars > 0) "★".repeat(gameState.earnedStars) else "No Stars Yet"

    AlertDialog(
        onDismissRequest = {},
        containerColor = Color.White,
        shape = RoundedCornerShape(16.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (isLevels) {
                    Text(
                        text = starsText,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (gameState.unlockedNextLevel) AntiqueGold else CrimsonPrimary
                    )
                }
                Text(
                    text = when (session.gameMode) {
                        GameMode.LEVELS -> if (gameState.unlockedNextLevel) {
                            "Level ${session.levelSpec.levelNumber} Cleared!"
                        } else {
                            "Level ${session.levelSpec.levelNumber} Complete"
                        }
                        GameMode.DAILY -> "Daily Edition Complete!"
                        GameMode.HUNT -> "Hunt Edition Completed!"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = EditorialInk
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = when {
                        isLevels && gameState.unlockedNextLevel ->
                            "Great precision! Level ${session.levelSpec.levelNumber + 1} is now unlocked."
                        isLevels ->
                            "Accuracy was $accuracyPct% (${gameState.hintsUsed} hints). Reach ≥${LevelSpec.MIN_UNLOCK_ACCURACY_PCT}% accuracy & ≤${LevelSpec.MAX_UNLOCK_HINTS} hints to unlock Level ${session.levelSpec.levelNumber + 1}."
                        isDaily ->
                            "You solved today's front-page dispatch in ${formatElapsed(gameState.elapsedSeconds)}."
                        else ->
                            "All ${session.targetWords.size} words found in \"${session.document.title}\"."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(thickness = 0.6.dp, color = MaterialTheme.colorScheme.outlineVariant)
                StatLine("Score", "${gameState.score} pts")
                StatLine("Accuracy", "$accuracyPct%")
                StatLine("Time", formatElapsed(gameState.elapsedSeconds))
                StatLine("Hints Used", "${gameState.hintsUsed}")
                StatLine("Shrinks Used", "${gameState.shrinkCount}")
            }
        },
        confirmButton = {
            val primaryAction = if (isLevels && !gameState.unlockedNextLevel) onReplay else onNextPassage
            val primaryLabel = when {
                isLevels && !gameState.unlockedNextLevel -> "Replay to Unlock"
                isLevels -> "Next Level"
                isDaily -> "Replay Daily"
                else -> "Next Passage"
            }
            Surface(
                onClick = primaryAction,
                shape = RoundedCornerShape(8.dp),
                color = EditorialInk,
                modifier = Modifier
                    .height(44.dp)
                    .testTag("victory_next_button")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    Text(
                        text = primaryLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!(isLevels && !gameState.unlockedNextLevel)) {
                    TextButton(
                        onClick = onReplay,
                        modifier = Modifier.testTag("victory_replay_button")
                    ) {
                        Text(stringResource(R.string.action_play_again))
                    }
                }
                TextButton(
                    onClick = onBackToLibrary,
                    modifier = Modifier.testTag("victory_library_button")
                ) {
                    Text("Home")
                }
            }
        }
    )
}

@Composable
private fun StatLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = InkDark
        )
    }
}

private fun formatElapsed(seconds: Int): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return "%02d:%02d".format(mins, secs)
}
