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
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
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
import com.example.domain.model.Difficulty
import com.example.domain.model.PassageToken
import com.example.domain.model.PuzzleSession
import com.example.domain.model.ReadingPreferences
import com.example.domain.model.ShrinkLevel
import com.example.domain.model.TargetDisplayMode
import com.example.domain.model.TargetWord
import com.example.ui.GameUiState
import com.example.ui.LoadingUiState
import com.example.ui.components.ReadingSettingsSheet
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.ErrorCrimsonContainer
import com.example.ui.theme.FoundEmerald
import com.example.ui.theme.FoundEmeraldContainer
import com.example.ui.theme.HintGoldContainer
import com.example.ui.theme.LoraFontFamily
import com.example.ui.theme.OnFoundEmeraldContainer
import com.example.ui.theme.PlusJakartaFontFamily

private const val TOKEN_ANNOTATION_TAG = "LEXI_TOKEN"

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
    onUpdateUseSerif: (Boolean) -> Unit,
    onUpdateDifficulty: (Difficulty) -> Unit,
    onUpdateDisplayMode: (TargetDisplayMode) -> Unit
) {
    val session = gameState.session
    var showSettingsSheet by remember { mutableStateOf(false) }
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
        topBar = {
            MinimalGameTopBar(
                sourceLabel = session?.document?.source?.badge ?: "LexiHunt",
                onBack = onBack,
                onOpenSettings = { showSettingsSheet = true }
            )
        },
        bottomBar = {
            if (session != null) {
                MinimalBottomBar(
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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .widthIn(max = 700.dp)
        ) {
            MinimalStickyTargets(
                session = session,
                score = gameState.score,
                streak = gameState.streak,
                elapsedSeconds = gameState.elapsedSeconds,
                expanded = isTargetBankExpanded,
                onToggleExpand = { isTargetBankExpanded = !isTargetBankExpanded }
            )

            AnimatedVisibility(
                visible = gameState.statusBanner != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                gameState.statusBanner?.let { banner ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = banner,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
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

            val scrollState = rememberScrollState()
            Box(modifier = Modifier.weight(1f)) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 24.dp, vertical = 20.dp)
                ) {
                    MinimalPassageProse(
                        session = session,
                        preferences = preferences,
                        hintedSentenceIndex = gameState.hintedSentenceIndex,
                        wrongTokenId = gameState.wrongTokenId,
                        onWordTapped = onWordTapped
                    )
                    Spacer(modifier = Modifier.height(28.dp))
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

    if (showSettingsSheet) {
        ReadingSettingsSheet(
            preferences = preferences,
            onFontSizeChange = onUpdateFontSize,
            onUseSerifChange = onUpdateUseSerif,
            onDifficultyChange = onUpdateDifficulty,
            onDisplayModeChange = onUpdateDisplayMode,
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (gameState.isCompleted && session != null) {
        MinimalVictoryDialog(
            gameState = gameState,
            session = session,
            onNextPassage = onNextPassage,
            onReplay = onReplayPassage,
            onBackToLibrary = onBack
        )
    }
}

@Composable
private fun MinimalGameTopBar(
    sourceLabel: String,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .size(48.dp)
                .testTag("game_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back to library",
                tint = MaterialTheme.colorScheme.onBackground
            )
        }

        Text(
            text = sourceLabel.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )

        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier
                .size(48.dp)
                .testTag("game_settings_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = stringResource(R.string.label_reading_settings),
                tint = MaterialTheme.colorScheme.onBackground
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MinimalStickyTargets(
    session: PuzzleSession,
    score: Int,
    streak: Int,
    elapsedSeconds: Int,
    expanded: Boolean,
    onToggleExpand: () -> Unit
) {
    val foundCount = session.targetWords.count { it.found }
    val totalCount = session.targetWords.size.coerceAtLeast(1)
    val progress = foundCount.toFloat() / totalCount.toFloat()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$foundCount/$totalCount found",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "$score pts",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (streak >= 2) {
                    Text(
                        text = "${streak}x",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatElapsed(elapsedSeconds),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(
                    onClick = onToggleExpand,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse target words" else "Expand target words",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        LinearProgressIndicator(
            progress = { progress },
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .clip(CircleShape)
        )

        AnimatedVisibility(visible = expanded) {
            if (session.displayMode == TargetDisplayMode.CLUES) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 140.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    session.targetWords.forEach { target ->
                        MinimalClueRow(target = target)
                    }
                }
            } else {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    session.targetWords.forEach { target ->
                        MinimalWordPill(
                            target = target,
                            displayMode = session.displayMode
                        )
                    }
                }
            }
        }
    }
    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun MinimalWordPill(
    target: TargetWord,
    displayMode: TargetDisplayMode
) {
    val labelText = when {
        target.found -> target.word
        displayMode == TargetDisplayMode.BLANKS -> target.blankedDisplay
        else -> target.word
    }

    Surface(
        shape = CircleShape,
        color = if (target.found) FoundEmeraldContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (target.found) FoundEmerald.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant
        )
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
            }
            Text(
                text = labelText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (target.found) FontWeight.Normal else FontWeight.SemiBold,
                color = if (target.found) OnFoundEmeraldContainer else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (target.found) TextDecoration.LineThrough else TextDecoration.None
            )
        }
    }
}

@Composable
private fun MinimalClueRow(target: TargetWord) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (target.found) FoundEmerald else MaterialTheme.colorScheme.primary)
        )
        Text(
            text = if (target.found) "${target.word} — ${target.contextClue}" else target.contextClue,
            style = MaterialTheme.typography.bodySmall,
            color = if (target.found) OnFoundEmeraldContainer else MaterialTheme.colorScheme.onSurface,
            textDecoration = if (target.found) TextDecoration.LineThrough else TextDecoration.None
        )
    }
}

@Composable
private fun MinimalPassageProse(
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
                                color = primaryColor.copy(alpha = 0.7f),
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
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = if (session.shrinkLevel == ShrinkLevel.FULL) {
                "${session.document.subtitle} · ${session.visibleWordCount} words"
            } else {
                "${session.visibleWordCount}/${session.fullWordCount} words · ${session.shrinkLevel.label}"
            },
            style = MaterialTheme.typography.bodySmall,
            color = mutedColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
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
            fontFamily = if (preferences.useSerif) LoraFontFamily else PlusJakartaFontFamily,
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
private fun MinimalBottomBar(
    shrinkLevel: ShrinkLevel,
    isCompleted: Boolean,
    onUseHint: () -> Unit,
    onShrink: () -> Unit,
    onRestoreFull: () -> Unit,
    onNextPassage: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onUseHint,
                enabled = !isCompleted,
                shape = CircleShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("hint_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lightbulb,
                    contentDescription = stringResource(R.string.action_hint),
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_hint), maxLines = 1)
            }

            if (shrinkLevel == ShrinkLevel.FOCUSED) {
                OutlinedButton(
                    onClick = onRestoreFull,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("restore_full_button")
                ) {
                    Icon(Icons.Rounded.UnfoldMore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_restore), maxLines = 1)
                }
            } else {
                Button(
                    onClick = onShrink,
                    enabled = !isCompleted,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("shrink_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Compress,
                        contentDescription = stringResource(R.string.action_shrink),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (shrinkLevel == ShrinkLevel.FULL) "Shrink · Ad" else "Shrink More",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (shrinkLevel == ShrinkLevel.CONDENSED) {
                IconButton(
                    onClick = onRestoreFull,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("restore_icon_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.UnfoldMore,
                        contentDescription = stringResource(R.string.action_restore),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            IconButton(
                onClick = onNextPassage,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("next_passage_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.action_next_passage),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }
    }
}

@Composable
private fun MinimalVictoryDialog(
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
                text = "Passage Completed",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
            Button(
                onClick = onNextPassage,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier.testTag("victory_next_button")
            ) {
                Text(stringResource(R.string.action_next_passage))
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
                    Text("Library")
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
