package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.PassageFontOption
import com.example.domain.model.PassageToken
import com.example.domain.model.PuzzleSession
import com.example.domain.model.ReadingPreferences
import com.example.domain.model.ShrinkLevel
import com.example.domain.model.TargetWord
import com.example.domain.model.WordClueKind
import com.example.ui.GameUiState
import com.example.ui.LoadingUiState
import com.example.ui.components.ArcTimerBadge
import com.example.ui.components.ChunkyCenterButton
import com.example.ui.components.CurvedCrimsonHeader
import com.example.ui.components.HeaderBackButton
import com.example.ui.components.ReadingSettingsSheet
import com.example.ui.components.SoftSideDockButton
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.ErrorCrimsonContainer
import com.example.ui.theme.FoundEmerald
import com.example.ui.theme.FoundEmeraldContainer
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.HintGoldContainer
import com.example.ui.theme.InkDark
import com.example.ui.theme.OnFoundEmeraldContainer
import com.example.ui.theme.SoftTileSurface
import com.example.ui.theme.WarmGoldAccent
import com.example.ui.theme.toFontFamily

private const val TOKEN_ANNOTATION_TAG = "LEXI_TOKEN"

@OptIn(ExperimentalLayoutApi::class)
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
    var showFontSheet by remember { mutableStateOf(false) }
    var isTargetBankExpanded by remember { mutableStateOf(true) }
    val haptic = LocalHapticFeedback.current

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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (session != null) {
                GameHtmlDockBar(
                    shrinkLevel = session.shrinkLevel,
                    isCompleted = gameState.isCompleted,
                    onOpenFonts = { showFontSheet = true },
                    onShrink = onShrinkPassage,
                    onRestoreFull = onRestoreFullText,
                    onUseHint = onUseHint
                )
            }
        }
    ) { innerPadding ->
        if (session == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text("Select a passage to begin.", style = MaterialTheme.typography.bodyLarge)
            }
            return@Scaffold
        }

        val foundCount = session.targetWords.count { it.found }
        val totalCount = session.targetWords.size

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .widthIn(max = 720.dp)
        ) {
            // Top Crimson Header + White Upward Arch + Floating Timer Badge (HTML `.rh` + `.tm`)
            Box(modifier = Modifier.fillMaxWidth()) {
                CurvedCrimsonHeader(archHeight = 28.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 18.dp)
                            .padding(top = 10.dp, bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Top Row: Back Button | Level & Score | Found + Next Passage + Collapse
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            HeaderBackButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("game_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = if (session.isJourneyMode) {
                                        "Level ${session.levelSpec.levelNumber}"
                                    } else {
                                        session.document.theme.shortLabel
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White
                                )
                                Text(
                                    text = "$foundCount/$totalCount found · ${gameState.score} pts" +
                                        if (gameState.streak >= 2) " · ${gameState.streak}x" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.88f)
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                IconButton(
                                    onClick = onNextPassage,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("next_passage_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = stringResource(R.string.action_next_passage),
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { isTargetBankExpanded = !isTargetBankExpanded },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isTargetBankExpanded) {
                                            Icons.Rounded.ExpandLess
                                        } else {
                                            Icons.Rounded.ExpandMore
                                        },
                                        contentDescription = if (isTargetBankExpanded) "Collapse clues" else "Expand clues",
                                        tint = Color.White
                                    )
                                }
                            }
                        }

                        // Target Word & Clue Pills (`.cp`)
                        AnimatedVisibility(visible = isTargetBankExpanded) {
                            val longClues = session.targetWords.filter {
                                !it.found && (it.clueKind == WordClueKind.DEFINITION || it.clueKind == WordClueKind.CONTEXT || it.clueDisplay.length > 20)
                            }
                            val chipTargets = session.targetWords.filter { it !in longClues }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 175.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (chipTargets.isNotEmpty()) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        chipTargets.forEach { target ->
                                            CrimsonHeaderWordPill(target = target)
                                        }
                                    }
                                }
                                longClues.forEach { target ->
                                    CrimsonHeaderClueRow(target = target)
                                }
                            }
                        }
                    }
                }

                // Centered Outlined Timer Pill straddling the arch seam (`.tm`)
                ArcTimerBadge(
                    text = formatElapsed(gameState.elapsedSeconds),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 2.dp)
                )
            }

            AnimatedVisibility(
                visible = gameState.statusBanner != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                gameState.statusBanner?.let { banner ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = SoftTileSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = banner,
                                style = MaterialTheme.typography.bodySmall,
                                color = InkDark,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = onDismissBanner,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    text = "OK",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CrimsonPrimary
                                )
                            }
                        }
                    }
                }
            }

            // Crisp Light Reading Canvas (`.rt`)
            val scrollState = rememberScrollState()
            Box(modifier = Modifier.weight(1f)) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 24.dp, vertical = 14.dp)
                ) {
                    PassageReadingArea(
                        session = session,
                        preferences = preferences,
                        hintedSentenceIndex = gameState.hintedSentenceIndex,
                        wrongTokenId = gameState.wrongTokenId,
                        onWordTapped = onWordTapped,
                        onRestoreFullText = onRestoreFullText
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }

                if (loadingState.isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.88f)),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = CrimsonPrimary,
                            strokeWidth = 3.dp
                        )
                    }
                }
            }
        }
    }

    if (showFontSheet) {
        ReadingSettingsSheet(
            preferences = preferences,
            onFontSizeChange = onUpdateFontSize,
            onFontOptionChange = onUpdateFontOption,
            onDismiss = { showFontSheet = false }
        )
    }

    if (gameState.isCompleted && session != null) {
        VictoryDialog(
            gameState = gameState,
            session = session,
            onNextPassage = onNextPassage,
            onReplay = onReplayPassage,
            onBackToLibrary = onBack
        )
    }
}

/**
 * Matches HTML `#reader .bar`:
 * Left = `Aa` Tilted Font Picker button, Center = Chunky Shrink / Restore button, Right = Hint button.
 */
@Composable
private fun GameHtmlDockBar(
    shrinkLevel: ShrinkLevel,
    isCompleted: Boolean,
    onOpenFonts: () -> Unit,
    onShrink: () -> Unit,
    onRestoreFull: () -> Unit,
    onUseHint: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SoftSideDockButton(
            onClick = onOpenFonts,
            modifier = Modifier.testTag("game_settings_button")
        ) {
            Text(
                text = "Aa",
                fontFamily = FredokaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = InkDark
            )
        }

        if (shrinkLevel == ShrinkLevel.FOCUSED) {
            ChunkyCenterButton(
                onClick = onRestoreFull,
                modifier = Modifier.testTag("restore_full_button")
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.UnfoldMore,
                        contentDescription = stringResource(R.string.action_restore),
                        tint = CrimsonPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "FULL",
                        fontFamily = FredokaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = InkDark
                    )
                }
            }
        } else {
            ChunkyCenterButton(
                onClick = onShrink,
                enabled = !isCompleted,
                modifier = Modifier.testTag("shrink_button")
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.Compress,
                        contentDescription = stringResource(R.string.action_shrink),
                        tint = CrimsonPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = if (shrinkLevel == ShrinkLevel.FULL) "SHRINK" else "SHRINK+",
                        fontFamily = FredokaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = InkDark
                    )
                    if (shrinkLevel == ShrinkLevel.FULL) {
                        Text(
                            text = "AD",
                            fontFamily = FredokaFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        SoftSideDockButton(
            onClick = onUseHint,
            enabled = !isCompleted,
            modifier = Modifier.testTag("hint_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Lightbulb,
                contentDescription = stringResource(R.string.action_hint),
                tint = AntiqueGold,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun CrimsonHeaderWordPill(target: TargetWord) {
    val bgColor = if (target.found) Color.White else Color.White.copy(alpha = 0.25f)
    val textColor = if (target.found) InkDark else Color.White

    Surface(
        shape = RoundedCornerShape(50),
        color = bgColor,
        border = if (target.found) BorderStroke(1.4.dp, InkDark) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (target.found) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Found",
                    tint = FoundEmerald,
                    modifier = Modifier.size(14.dp)
                )
            } else if (target.clueKind != WordClueKind.DIRECT) {
                Text(
                    text = target.clueKind.tag,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = WarmGoldAccent
                )
            }
            Text(
                text = if (target.found) target.word.uppercase() else target.clueDisplay,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = textColor,
                textDecoration = if (target.found) TextDecoration.LineThrough else TextDecoration.None
            )
        }
    }
}

@Composable
private fun CrimsonHeaderClueRow(target: TargetWord) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.18f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = WarmGoldAccent
            ) {
                Text(
                    text = target.clueKind.tag,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = InkDark,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
            Text(
                text = target.clueDisplay,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PassageReadingArea(
    session: PuzzleSession,
    preferences: ReadingPreferences,
    hintedSentenceIndex: Int?,
    wrongTokenId: String?,
    onWordTapped: (PassageToken) -> Unit,
    onRestoreFullText: () -> Unit
) {
    val foundNormWords = remember(session.targetWords) {
        session.targetWords.filter { it.found }.map { it.normalizedWord }.toSet()
    }

    val tokenLookup = remember(session.visibleSentences) {
        session.visibleSentences
            .flatMap { it.tokens }
            .associateBy { it.id }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant

    val annotatedPassage: AnnotatedString = remember(
        session.visibleSentences,
        foundNormWords,
        hintedSentenceIndex,
        wrongTokenId
    ) {
        buildAnnotatedString {
            var lastParagraphIdx = -1
            var lastSentenceIdx = -1

            session.visibleSentences.forEach { sentence ->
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
                        val isFound = token.normalizedWord in foundNormWords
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

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (session.shrinkLevel == ShrinkLevel.FULL) {
                    "${session.document.theme.shortLabel} · ${session.visibleWordCount} words"
                } else {
                    "${session.visibleWordCount}/${session.fullWordCount} words · ${session.shrinkLevel.label}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = mutedColor
            )

            if (session.shrinkLevel != ShrinkLevel.FULL) {
                Surface(
                    onClick = onRestoreFullText,
                    shape = RoundedCornerShape(50),
                    color = SoftTileSurface,
                    modifier = Modifier.testTag("restore_pill_button")
                ) {
                    Text(
                        text = "Restore full",
                        style = MaterialTheme.typography.labelSmall,
                        color = CrimsonPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Text(
            text = session.document.title,
            style = MaterialTheme.typography.headlineMedium,
            color = InkDark
        )

        HorizontalDivider(
            thickness = 2.dp,
            color = CrimsonPrimary,
            modifier = Modifier.width(36.dp)
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = annotatedPassage,
            fontFamily = preferences.fontOption.toFontFamily(),
            fontSize = preferences.fontSizeSp.sp,
            lineHeight = (preferences.fontSizeSp * 1.68f).sp,
            color = InkDark,
            onTextLayout = { layout -> textLayoutResult = layout },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("passage_interactive_text")
                .pointerInput(annotatedPassage) {
                    detectTapGestures { tapOffset ->
                        val layout = textLayoutResult ?: return@detectTapGestures
                        val charIndex = layout.getOffsetForPosition(tapOffset)
                        val annotation = annotatedPassage
                            .getStringAnnotations(TOKEN_ANNOTATION_TAG, charIndex, charIndex)
                            .firstOrNull()
                        if (annotation != null) {
                            tokenLookup[annotation.item]?.let(onWordTapped)
                        }
                    }
                }
        )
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

    AlertDialog(
        onDismissRequest = {},
        containerColor = Color.White,
        shape = RoundedCornerShape(28.dp),
        title = {
            Text(
                text = if (session.isJourneyMode) {
                    "Level ${session.levelSpec.levelNumber} Cleared!"
                } else {
                    "Passage Completed!"
                },
                style = MaterialTheme.typography.headlineMedium,
                color = InkDark
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "All ${session.targetWords.size} words found in \"${session.document.title}\".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                StatLine("Score", "${gameState.score} pts")
                StatLine("Accuracy", "$accuracyPct%")
                StatLine("Time", formatElapsed(gameState.elapsedSeconds))
                StatLine("Best Streak", "${gameState.bestStreak}x")
                StatLine("Shrinks Used", "${gameState.shrinkCount}")
            }
        },
        confirmButton = {
            Surface(
                onClick = onNextPassage,
                shape = RoundedCornerShape(16.dp),
                color = CrimsonPrimary,
                border = BorderStroke(1.8.dp, InkDark),
                modifier = Modifier
                    .height(44.dp)
                    .testTag("victory_next_button")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    Text(
                        text = if (session.isJourneyMode) "Next Level" else "Next Passage",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = onReplay,
                    modifier = Modifier.testTag("victory_replay_button")
                ) {
                    Text(stringResource(R.string.action_play_again))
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
