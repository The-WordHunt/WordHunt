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
import androidx.compose.material.icons.rounded.FontDownload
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
import com.example.ui.components.CurvedCrimsonHeader
import com.example.ui.components.ReadingSettingsSheet
import com.example.ui.components.TactileSquircleButton
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.ErrorCrimsonContainer
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.FoundEmerald
import com.example.ui.theme.FoundEmeraldContainer
import com.example.ui.theme.HintGoldContainer
import com.example.ui.theme.OnFoundEmeraldContainer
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
                GameTactileBottomBar(
                    shrinkLevel = session.shrinkLevel,
                    isCompleted = gameState.isCompleted,
                    onUseHint = onUseHint,
                    onShrink = onShrinkPassage,
                    onRestoreFull = onRestoreFullText,
                    onNextPassage = onNextPassage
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
            // Curved Crimson Header + Floating Timer Pill straddling the curved arc seam!
            Box(modifier = Modifier.fillMaxWidth()) {
                CurvedCrimsonHeader(curveDepth = 26.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 20.dp)
                            .padding(top = 8.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Top Row: Tactile Back Button | Level / Score | Total & Font Button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TactileSquircleButton(
                                onClick = onBack,
                                containerColor = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("game_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = EspressoInk,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = if (session.isJourneyMode) {
                                        "LEVEL ${session.levelSpec.levelNumber}"
                                    } else {
                                        session.document.theme.shortLabel.uppercase()
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${gameState.score} pts" + if (gameState.streak >= 2) " · ${gameState.streak}x" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "$foundCount/$totalCount",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                IconButton(
                                    onClick = { showFontSheet = true },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("game_settings_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FontDownload,
                                        contentDescription = stringResource(R.string.label_reading_settings),
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { isTargetBankExpanded = !isTargetBankExpanded },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isTargetBankExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = if (isTargetBankExpanded) "Collapse clues" else "Expand clues",
                                        tint = Color.White
                                    )
                                }
                            }
                        }

                        // Target Words / Clues Pills inside Crimson Header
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

                // Timer Pill straddling the curved arc seam just like the screenshot's "01:09" badge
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = banner,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onDismissBanner,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text("OK", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // Off-White Full-Length Reading Canvas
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
                        onWordTapped = onWordTapped
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }

                if (loadingState.isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.85f)),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.5.dp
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

@Composable
private fun CrimsonHeaderWordPill(target: TargetWord) {
    val bgColor = if (target.found) Color.White else Color.White.copy(alpha = 0.22f)
    val textColor = if (target.found) EspressoInk else Color.White

    Surface(
        shape = CircleShape,
        color = bgColor,
        border = if (target.found) BorderStroke(1.2.dp, EspressoInk) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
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
                    color = HintGoldContainer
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
        shape = RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = 0.16f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = HintGoldContainer
            ) {
                Text(
                    text = target.clueKind.tag,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = EspressoInk,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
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
    onWordTapped: (PassageToken) -> Unit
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
        verticalArrangement = Arrangement.spacedBy(12.dp)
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

        Text(
            text = session.document.title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )

        HorizontalDivider(
            thickness = 1.5.dp,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(36.dp)
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = annotatedPassage,
            fontFamily = preferences.fontOption.toFontFamily(),
            fontSize = preferences.fontSizeSp.sp,
            lineHeight = (preferences.fontSizeSp * 1.72f).sp,
            color = MaterialTheme.colorScheme.onBackground,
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
private fun GameTactileBottomBar(
    shrinkLevel: ShrinkLevel,
    isCompleted: Boolean,
    onUseHint: () -> Unit,
    onShrink: () -> Unit,
    onRestoreFull: () -> Unit,
    onNextPassage: () -> Unit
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
        TactileSquircleButton(
            onClick = onUseHint,
            enabled = !isCompleted,
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .size(54.dp)
                .testTag("hint_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Lightbulb,
                contentDescription = stringResource(R.string.action_hint),
                tint = MaterialTheme.colorScheme.tertiary
            )
        }

        if (shrinkLevel == ShrinkLevel.FOCUSED) {
            TactileSquircleButton(
                onClick = onRestoreFull,
                containerColor = MaterialTheme.colorScheme.surface,
                cornerRadius = 20.dp,
                modifier = Modifier
                    .width(164.dp)
                    .height(58.dp)
                    .testTag("restore_full_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.UnfoldMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.action_restore),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = EspressoInk
                    )
                }
            }
        } else {
            TactileSquircleButton(
                onClick = onShrink,
                enabled = !isCompleted,
                containerColor = MaterialTheme.colorScheme.surface,
                cornerRadius = 20.dp,
                modifier = Modifier
                    .width(164.dp)
                    .height(58.dp)
                    .testTag("shrink_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Compress,
                        contentDescription = stringResource(R.string.action_shrink),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (shrinkLevel == ShrinkLevel.FULL) "Shrink · Ad" else "Shrink+",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = EspressoInk
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (shrinkLevel == ShrinkLevel.CONDENSED) {
                TactileSquircleButton(
                    onClick = onRestoreFull,
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .size(54.dp)
                        .testTag("restore_icon_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.UnfoldMore,
                        contentDescription = stringResource(R.string.action_restore),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            TactileSquircleButton(
                onClick = onNextPassage,
                containerColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .size(54.dp)
                    .testTag("next_passage_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.action_next_passage),
                    tint = EspressoInk
                )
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
    val totalTaps = (session.targetWords.size + gameState.mistakes).coerceAtLeast(1)
    val accuracyPct = ((session.targetWords.size.toFloat() / totalTaps.toFloat()) * 100).toInt()

    AlertDialog(
        onDismissRequest = {},
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = if (session.isJourneyMode) {
                    "Level ${session.levelSpec.levelNumber} Cleared!"
                } else {
                    "Passage Completed!"
                },
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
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
            TactileSquircleButton(
                onClick = onNextPassage,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.White,
                borderColor = EspressoInk,
                cornerRadius = 14.dp,
                modifier = Modifier
                    .height(44.dp)
                    .testTag("victory_next_button")
            ) {
                Text(
                    text = if (session.isJourneyMode) "Next Level" else "Next Passage",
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
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun formatElapsed(seconds: Int): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return "%02d:%02d".format(mins, secs)
}
