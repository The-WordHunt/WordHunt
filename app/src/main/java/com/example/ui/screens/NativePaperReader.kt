package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.text.LineBreaker
import android.os.Build
import android.text.Layout
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.CharacterStyle
import android.text.style.MetricAffectingSpan
import android.text.style.UpdateAppearance
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.withClip
import androidx.core.graphics.withTranslation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.R
import com.example.domain.engine.PuzzleGenerator
import com.example.domain.model.GameMode
import com.example.domain.model.PassageTheme
import com.example.domain.model.PassageToken
import com.example.domain.model.PuzzleSession
import com.example.domain.model.ReadingFontOption
import com.example.domain.model.ReadingPaperTheme
import com.example.ui.theme.LocalClayDarkTheme
import com.example.ui.theme.fontResId
import com.example.ui.theme.resolvePalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

private const val PAYLOAD_HIGHLIGHT_ONLY = "highlight_only"

@Immutable
internal data class NativePreparedChunk(
    val index: Int,
    val block: ReadingChunkBlock,
    val title: String?,
    val isFirst: Boolean,
    val isLast: Boolean,
    val continuesSameParagraphBelow: Boolean,
    val baseSpanned: SpannableString,
    val tokenSpans: List<TokenCharSpan>,
    val spanByTokenId: Map<String, TokenCharSpan>
)

private data class NativeChunkColors(
    val paperWarm: Int,
    val paperEdge: Int,
    val charcoalInk: Int,
    val foundFg: Int,
    val wrongFg: Int,
    val hintBg: Int,
    val hintBorder: Int,
    val hintBorderWidthDp: Float,
    val hintFg: Int,
    val hintBold: Boolean,
    val revealerBg: Int,
    val revealerBorder: Int,
    val revealerBorderWidthDp: Float,
    val revealerFg: Int,
    val revealerBold: Boolean,
    val gapMarkerFg: Int
)

/**
 * Draw-only span: changes ink color, weight, and underline purely at draw time
 * without touching StaticLayout text measurement, preventing any line wrap shift.
 */
private class DrawOnlyInkSpan(
    private val color: Int,
    private val isBold: Boolean,
    private val isUnderline: Boolean
) : CharacterStyle(), UpdateAppearance {
    override fun updateDrawState(tp: TextPaint) {
        tp.color = color
        if (isBold) tp.isFakeBoldText = true
        if (isUnderline) tp.isUnderlineText = true
    }
}

private class BoldItalicColorSpan(
    private val color: Int,
    private val isBold: Boolean,
    private val isItalic: Boolean
) : MetricAffectingSpan() {
    override fun updateDrawState(tp: TextPaint) {
        tp.color = color
        if (isBold) tp.isFakeBoldText = true
        if (isItalic) tp.textSkewX = -0.22f
    }

    override fun updateMeasureState(tp: TextPaint) {
        if (isBold) tp.isFakeBoldText = true
        if (isItalic) tp.textSkewX = -0.22f
    }
}

private fun buildNativePreparedChunks(
    chunks: List<ReadingChunkBlock>,
    title: String,
    gapColorArgb: Int,
    charcoalInkArgb: Int
): List<NativePreparedChunk> {
    if (chunks.isEmpty()) return emptyList()
    return chunks.mapIndexed { idx, block ->
        val spans = ArrayList<TokenCharSpan>(block.sentences.size * 22)
        val spanMap = HashMap<String, TokenCharSpan>(block.sentences.size * 22)
        val ssb = SpannableStringBuilder()
        var lastSentenceIdx = -1

        if (block.hasShrinkGapBefore) {
            val start = ssb.length
            ssb.append("[ ... ] ")
            ssb.setSpan(
                BoldItalicColorSpan(color = gapColorArgb, isBold = true, isItalic = true),
                start,
                ssb.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }

        for (sentence in block.sentences) {
            if (lastSentenceIdx != -1) {
                ssb.append(" ")
                if (sentence.index > lastSentenceIdx + 1) {
                    val start = ssb.length
                    ssb.append("[ ... ] ")
                    ssb.setSpan(
                        BoldItalicColorSpan(color = gapColorArgb, isBold = true, isItalic = true),
                        start,
                        ssb.length,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
            }

            for (token in sentence.tokens) {
                val startIdx = ssb.length
                ssb.append(token.text)
                val endIdx = ssb.length
                val span = TokenCharSpan(tokenId = token.id, start = startIdx, end = endIdx)
                spanMap[token.id] = span
                if (token.isWord) {
                    spans.add(span)
                }
            }

            lastSentenceIdx = sentence.index
        }

        val prevWasDivider = idx > 0 && chunks[idx - 1].sentences.any { s ->
            s.tokens.joinToString("") { it.text }.trim() == "———"
        }
        val firstSentenceText = block.sentences.firstOrNull()?.tokens?.joinToString("") { it.text }?.trim().orEmpty()
        val isDividerChunk = firstSentenceText == "———" && block.sentences.size == 1
        val isDigestHeadlineChunk = prevWasDivider &&
            !isDividerChunk &&
            block.sentences.size == 1 &&
            block.startsNewParagraph &&
            firstSentenceText.length in 6..160 &&
            !firstSentenceText.endsWith(".")

        if (isDividerChunk || isDigestHeadlineChunk) {
            ssb.setSpan(
                DrawOnlyInkSpan(
                    color = if (isDividerChunk) gapColorArgb else charcoalInkArgb,
                    isBold = true,
                    isUnderline = false
                ),
                0,
                ssb.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }

        val continuesBelow = idx + 1 < chunks.size && !chunks[idx + 1].blockStartsNewParagraphCompat()
        NativePreparedChunk(
            index = idx,
            block = block,
            title = if (idx == 0 && title.isNotBlank()) title else null,
            isFirst = idx == 0,
            isLast = idx == chunks.lastIndex,
            continuesSameParagraphBelow = continuesBelow,
            baseSpanned = SpannableString(ssb),
            tokenSpans = spans,
            spanByTokenId = spanMap
        )
    }
}

private fun ReadingChunkBlock.blockStartsNewParagraphCompat(): Boolean = startsNewParagraph

@Composable
internal fun NativePaperPassageReader(
    session: PuzzleSession,
    fontSizeSp: Float,
    paperTheme: ReadingPaperTheme = ReadingPaperTheme.DEFAULT,
    fontOption: ReadingFontOption = ReadingFontOption.DEFAULT,
    highlighterPreferences: com.example.domain.model.HighlighterPreferences = com.example.domain.model.HighlighterPreferences.DEFAULT,
    activeHintTokenIds: Set<String>,
    wrongTokenId: String?,
    onWordTapped: (PassageToken) -> Unit,
    onWordLongPressed: (PassageToken) -> Unit,
    useExternalTopHeader: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val statusTopPx = WindowInsets.statusBars.getTop(density)
    val navBottomPx = WindowInsets.navigationBars.getBottom(density)

    val isDarkTheme = LocalClayDarkTheme.current
    val resolvedPalette = remember(paperTheme, isDarkTheme) {
        paperTheme.resolvePalette(appDarkTheme = isDarkTheme)
    }
    val safeHighlighter = remember(highlighterPreferences) {
        highlighterPreferences.sanitized()
    }
    val resolvedHint = remember(safeHighlighter, resolvedPalette) {
        com.example.ui.theme.resolveHighlighterStyle(
            hue = safeHighlighter.hintHue,
            tint = safeHighlighter.hintTint,
            tone = safeHighlighter.hintTone,
            shade = safeHighlighter.hintShade,
            intensity = safeHighlighter.hintIntensity,
            paperPalette = resolvedPalette,
            isRevealer = false
        )
    }
    val resolvedRevealer = remember(safeHighlighter, resolvedPalette) {
        com.example.ui.theme.resolveHighlighterStyle(
            hue = safeHighlighter.revealerHue,
            tint = safeHighlighter.revealerTint,
            tone = safeHighlighter.revealerTone,
            shade = safeHighlighter.revealerShade,
            intensity = safeHighlighter.revealerIntensity,
            paperPalette = resolvedPalette,
            isRevealer = true
        )
    }
    val colors = remember(resolvedPalette, resolvedHint, resolvedRevealer) {
        NativeChunkColors(
            paperWarm = resolvedPalette.paperBg.toArgb(),
            paperEdge = resolvedPalette.paperEdge.toArgb(),
            charcoalInk = resolvedPalette.ink.toArgb(),
            foundFg = resolvedPalette.foundFg.toArgb(),
            wrongFg = resolvedPalette.wrongFg.toArgb(),
            hintBg = resolvedHint.fillColor.toArgb(),
            hintBorder = resolvedHint.borderColor.toArgb(),
            hintBorderWidthDp = resolvedHint.borderWidthDp,
            hintFg = resolvedHint.textColor.toArgb(),
            hintBold = resolvedHint.isBoldText,
            revealerBg = resolvedRevealer.fillColor.toArgb(),
            revealerBorder = resolvedRevealer.borderColor.toArgb(),
            revealerBorderWidthDp = resolvedRevealer.borderWidthDp,
            revealerFg = resolvedRevealer.textColor.toArgb(),
            revealerBold = resolvedRevealer.isBoldText,
            gapMarkerFg = resolvedPalette.gapMarkerFg.toArgb()
        )
    }
    val isExactReveal = activeHintTokenIds.size == 1

    val effectiveFontSizeSp = fontSizeSp * fontOption.sizeScale
    val baseTypeface = remember(context, fontOption) {
        runCatching { ResourcesCompat.getFont(context, fontOption.fontResId()) }.getOrNull()
            ?: Typeface.SANS_SERIF
    }

    val readingChunks = remember(session.visibleSentences) {
        splitSentencesIntoReadingChunks(session.visibleSentences, maxSentencesPerChunk = 5)
    }

    val displayTitle = if (session.document.theme == PassageTheme.WORD_SWARM) "" else session.document.title
    val preparedChunks = remember(readingChunks, displayTitle, colors) {
        buildNativePreparedChunks(
            chunks = readingChunks,
            title = displayTitle,
            gapColorArgb = colors.gapMarkerFg,
            charcoalInkArgb = colors.charcoalInk
        )
    }

    val targetNormKeys = remember(session.targetWords) {
        session.targetWords.map { it.normalizedWord }.distinct()
    }

    val tokenLookupAndTargetIndex = remember(session.visibleSentences, targetNormKeys) {
        val lookup = HashMap<String, PassageToken>(session.visibleSentences.size * 18)
        val byNorm = HashMap<String, MutableList<String>>(session.visibleSentences.size * 6)
        for (sentence in session.visibleSentences) {
            for (token in sentence.tokens) {
                lookup[token.id] = token
                if (token.isWord && token.normalizedWord.isNotBlank()) {
                    byNorm.getOrPut(token.normalizedWord) { ArrayList(2) }.add(token.id)
                }
            }
        }
        val byTarget = HashMap<String, List<String>>(targetNormKeys.size)
        for (targetNorm in targetNormKeys) {
            val matched = ArrayList<String>(4)
            for ((wordNorm, ids) in byNorm) {
                if (PuzzleGenerator.matchesTarget(targetNorm, wordNorm)) {
                    matched.addAll(ids)
                }
            }
            byTarget[targetNorm] = matched
        }
        lookup to byTarget
    }

    val tokenLookup = tokenLookupAndTargetIndex.first
    val tokenIdsByTargetNorm = tokenLookupAndTargetIndex.second

    val foundNormWords = remember(session.targetWords) {
        session.targetWords.filter { it.found }.map { it.normalizedWord }.toSet()
    }

    val foundTokenIds = remember(tokenIdsByTargetNorm, foundNormWords) {
        if (foundNormWords.isEmpty()) {
            emptySet()
        } else {
            buildSet {
                for (foundNorm in foundNormWords) {
                    tokenIdsByTargetNorm[foundNorm]?.let(::addAll)
                }
            }
        }
    }

    val allowLongPress = session.gameMode == GameMode.HUNT || session.gameMode == GameMode.LEVELS
    val latestOnWordTapped by rememberUpdatedState(onWordTapped)
    val latestOnWordLongPressed by rememberUpdatedState(onWordLongPressed)

    val controller = remember(context, colors, baseTypeface) {
        NativeReaderController(
            context = context,
            colors = colors,
            baseTypeface = baseTypeface,
            onTokenTapped = { token -> latestOnWordTapped(token) },
            onTokenLongPressed = { token -> latestOnWordLongPressed(token) }
        )
    }

    DisposableEffect(controller) {
        onDispose { controller.dispose() }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("passage_interactive_text")
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                RecyclerView(viewContext).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    layoutManager = LinearLayoutManager(viewContext)
                    itemAnimator = null
                    clipToPadding = false
                    setHasFixedSize(false)
                    setItemViewCacheSize(10)
                    overScrollMode = View.OVER_SCROLL_ALWAYS
                    isVerticalScrollBarEnabled = true
                    adapter = controller.adapter
                    addOnLayoutChangeListener { _, left, _, right, _, _, _, _, _ ->
                        controller.onContainerWidthChanged(right - left)
                    }
                }
            },
            update = { recyclerView ->
                val padTop = if (useExternalTopHeader) {
                    with(density) { 8.dp.roundToPx() }
                } else {
                    statusTopPx + with(density) { 66.dp.roundToPx() }
                }
                val padBottom = navBottomPx + with(density) { 28.dp.roundToPx() }
                if (recyclerView.paddingTop != padTop || recyclerView.paddingBottom != padBottom) {
                    recyclerView.setPadding(0, padTop, 0, padBottom)
                }
                if (recyclerView.adapter !== controller.adapter) {
                    recyclerView.adapter = controller.adapter
                }
                controller.bindState(
                    recyclerView = recyclerView,
                    sessionKey = "${session.document.id}_${session.shrinkLevel}",
                    chunks = preparedChunks,
                    tokenLookup = tokenLookup,
                    foundTokenIds = foundTokenIds,
                    hintTokenIds = activeHintTokenIds,
                    isExactReveal = isExactReveal,
                    wrongTokenId = wrongTokenId,
                    fontSizeSp = effectiveFontSizeSp,
                    allowLongPress = allowLongPress
                )
            }
        )
    }
}

private data class CachedChunkLayout(
    val highlightSig: Int,
    val foundIds: Set<String>,
    val hintIds: Set<String>,
    val wrongId: String?,
    val titleLayout: StaticLayout?,
    val bodyLayout: StaticLayout
)

private class NativeReaderController(
    context: Context,
    private val colors: NativeChunkColors,
    private val baseTypeface: Typeface,
    private val onTokenTapped: (PassageToken) -> Unit,
    private val onTokenLongPressed: (PassageToken) -> Unit
) {
    private val metrics = context.resources.displayMetrics
    private val boldTypeface: Typeface = Typeface.create(baseTypeface, Typeface.BOLD)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var prebuildJob: Job? = null

    private val layoutCache = ConcurrentHashMap<Int, CachedChunkLayout>(128)

    private var currentSessionKey: String = ""
    private var chunks: List<NativePreparedChunk> = emptyList()
    private var tokenLookup: Map<String, PassageToken> = emptyMap()
    private var foundTokenIds: Set<String> = emptySet()
    private var hintTokenIds: Set<String> = emptySet()
    private var isExactReveal: Boolean = false
    private var wrongTokenId: String? = null
    private var fontSizeSp: Float = 18f
    private var allowLongPress: Boolean = true
    private var containerWidthPx: Int = 0
    private var cachedTextWidthPx: Int = 0

    private val mainBodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colors.charcoalInk
        typeface = baseTypeface
        letterSpacing = 0.01f
    }
    private val mainTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colors.charcoalInk
        typeface = boldTypeface
        letterSpacing = 0.006f
    }

    private var perChunkFound: Array<Set<String>> = emptyArray()
    private var perChunkHints: Array<Set<String>> = emptyArray()
    private var perChunkWrong: Array<String?> = emptyArray()
    private var perChunkHighlightSig: IntArray = IntArray(0)

    val outerSideMarginPx: Int = dpToPx(14f)
    val maxSheetWidthPx: Int = dpToPx(680f)
    val cornerRadiusPx: Float = dpToPxF(16f)
    val edgeStrokePx: Float = dpToPxF(1f)
    val firstTopPadPx: Int = dpToPx(24f)
    val paraTopPadPx: Int = dpToPx(14f)
    val lastBottomPadPx: Int = dpToPx(26f)
    val titleBottomGapPx: Int = dpToPx(12f)
    val tapToleranceXPx: Float = dpToPxF(3.5f)
    val tapToleranceYPx: Float = 0f

    val highlightPadXPx: Float = dpToPxF(2.5f)
    val highlightPadYPx: Float = dpToPxF(1.5f)
    val highlightRadiusPx: Float = dpToPxF(5f)

    val adapter = ChunkAdapter()

    fun innerSidePadPx(): Int {
        // Adapt side padding slightly when font size grows very large so long words keep room
        val extraScale = ((fontSizeSp - 26f).coerceIn(0f, 8f) / 8f)
        val padDp = 24f - extraScale * 10f
        return dpToPx(padDp)
    }

    fun intraParagraphBottomPadPx(): Int {
        return computeBodySpacingAdd(mainBodyPaint).roundToInt().coerceAtLeast(0)
    }

    private fun computeBodySpacingAdd(paint: TextPaint): Float {
        val natural = paint.fontSpacing
        val target = paint.textSize * 1.46f
        return (target - natural).coerceAtLeast(0f)
    }

    private fun computeTitleSpacingAdd(paint: TextPaint): Float {
        val natural = paint.fontSpacing
        val target = paint.textSize * 1.26f
        return (target - natural).coerceAtLeast(0f)
    }

    fun onContainerWidthChanged(newWidthPx: Int) {
        if (newWidthPx <= 0 || newWidthPx == containerWidthPx) return
        containerWidthPx = newWidthPx
        val newTextWidth = computeTextWidthPx(newWidthPx)
        if (newTextWidth != cachedTextWidthPx && newTextWidth > 0) {
            cachedTextWidthPx = newTextWidth
            layoutCache.clear()
            launchBackgroundPrebuild()
        }
    }

    fun bindState(
        recyclerView: RecyclerView,
        sessionKey: String,
        chunks: List<NativePreparedChunk>,
        tokenLookup: Map<String, PassageToken>,
        foundTokenIds: Set<String>,
        hintTokenIds: Set<String>,
        isExactReveal: Boolean,
        wrongTokenId: String?,
        fontSizeSp: Float,
        allowLongPress: Boolean
    ) {
        val sessionChanged = sessionKey != currentSessionKey || chunks.size != this.chunks.size
        val fontChanged = kotlin.math.abs(fontSizeSp - this.fontSizeSp) > 0.05f
        val highlightsChanged = sessionChanged ||
            foundTokenIds != this.foundTokenIds ||
            hintTokenIds != this.hintTokenIds ||
            isExactReveal != this.isExactReveal ||
            wrongTokenId != this.wrongTokenId

        this.currentSessionKey = sessionKey
        this.chunks = chunks
        this.tokenLookup = tokenLookup
        this.foundTokenIds = foundTokenIds
        this.hintTokenIds = hintTokenIds
        this.isExactReveal = isExactReveal
        this.wrongTokenId = wrongTokenId
        this.fontSizeSp = fontSizeSp
        this.allowLongPress = allowLongPress

        if (sessionChanged || fontChanged) {
            updatePaintSizes(fontSizeSp)
        }

        val oldSigs = perChunkHighlightSig
        if (highlightsChanged) {
            recomputePerChunkHighlights()
        }

        if (sessionChanged) {
            layoutCache.clear()
            resetAdapterForNewSession()
            recyclerView.scrollToPosition(0)
            launchBackgroundPrebuild()
        } else if (fontChanged) {
            layoutCache.clear()
            adapter.notifyItemRangeChanged(0, chunks.size)
            launchBackgroundPrebuild()
        } else if (highlightsChanged) {
            for (i in chunks.indices) {
                val prevSig = if (i < oldSigs.size) oldSigs[i] else 0
                if (prevSig != perChunkHighlightSig[i]) {
                    layoutCache.remove(i)
                    adapter.notifyItemChanged(i, PAYLOAD_HIGHLIGHT_ONLY)
                }
            }
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun resetAdapterForNewSession() {
        adapter.notifyDataSetChanged()
    }

    private fun updatePaintSizes(sizeSp: Float) {
        val bodyPx = sizeSp * metrics.scaledDensity
        val titlePx = (sizeSp + 4f) * metrics.scaledDensity
        mainBodyPaint.textSize = bodyPx
        mainTitlePaint.textSize = titlePx
        cachedTextWidthPx = computeTextWidthPx(containerWidthPx)
    }

    private fun computeTextWidthPx(containerW: Int): Int {
        if (containerW <= 0) return 0
        val availableSheet = (containerW - outerSideMarginPx * 2).coerceAtLeast(1)
        val sheetW = minOf(availableSheet, maxSheetWidthPx)
        return (sheetW - innerSidePadPx() * 2).coerceAtLeast(48)
    }

    private fun recomputePerChunkHighlights() {
        val count = chunks.size
        val nextFound = Array<Set<String>>(count) { emptySet() }
        val nextHints = Array<Set<String>>(count) { emptySet() }
        val nextWrong = arrayOfNulls<String>(count)
        val nextSigs = IntArray(count)

        for (i in 0 until count) {
            val tokenIds = chunks[i].block.tokenIds
            val f = if (foundTokenIds.isEmpty()) emptySet() else tokenIds.intersect(foundTokenIds)
            val h = if (hintTokenIds.isEmpty()) emptySet() else tokenIds.intersect(hintTokenIds)
            val w = if (wrongTokenId != null && wrongTokenId in tokenIds) wrongTokenId else null
            nextFound[i] = f
            nextHints[i] = h
            nextWrong[i] = w
            var sig = f.hashCode()
            sig = 31 * sig + h.hashCode()
            sig = 31 * sig + (if (isExactReveal) 1 else 0)
            sig = 31 * sig + (w?.hashCode() ?: 0)
            nextSigs[i] = sig
        }
        perChunkFound = nextFound
        perChunkHints = nextHints
        perChunkWrong = nextWrong
        perChunkHighlightSig = nextSigs
    }

    private fun launchBackgroundPrebuild() {
        prebuildJob?.cancel()
        val snapshotChunks = chunks
        val widthPx = cachedTextWidthPx
        if (snapshotChunks.isEmpty() || widthPx <= 0) return

        val bgBodyPaint = TextPaint(mainBodyPaint)
        val bgTitlePaint = TextPaint(mainTitlePaint)
        val snapshotFound = perChunkFound
        val snapshotHints = perChunkHints
        val snapshotWrong = perChunkWrong
        val snapshotSigs = perChunkHighlightSig

        prebuildJob = scope.launch {
            val bodyAdd = computeBodySpacingAdd(bgBodyPaint)
            val titleAdd = computeTitleSpacingAdd(bgTitlePaint)
            for (i in snapshotChunks.indices) {
                val sig = if (i < snapshotSigs.size) snapshotSigs[i] else 0
                val existing = layoutCache[i]
                if (existing != null && existing.highlightSig == sig) continue

                val chunk = snapshotChunks[i]
                val chunkFound = if (i < snapshotFound.size) snapshotFound[i] else emptySet()
                val chunkHints = if (i < snapshotHints.size) snapshotHints[i] else emptySet()
                val chunkWrong = if (i < snapshotWrong.size) snapshotWrong[i] else null
                val styled = buildStyledCharSequence(
                    chunk = chunk,
                    found = chunkFound,
                    hints = chunkHints,
                    exactRevealMode = isExactReveal,
                    wrong = chunkWrong
                )
                val titleLayout = chunk.title?.let {
                    buildStaticLayout(it, bgTitlePaint, widthPx, spacingAdd = titleAdd)
                }
                val bodyLayout = buildStaticLayout(styled, bgBodyPaint, widthPx, spacingAdd = bodyAdd)
                layoutCache[i] = CachedChunkLayout(sig, chunkFound, chunkHints, chunkWrong, titleLayout, bodyLayout)
            }
        }
    }

    fun getOrBuildLayouts(index: Int, textWidthPx: Int): CachedChunkLayout? {
        val chunk = chunks.getOrNull(index) ?: return null
        val sig = if (index < perChunkHighlightSig.size) perChunkHighlightSig[index] else 0
        val cached = layoutCache[index]
        if (cached != null && cached.highlightSig == sig && cached.bodyLayout.width == textWidthPx) {
            return cached
        }
        val chunkFound = if (index < perChunkFound.size) perChunkFound[index] else emptySet()
        val chunkHints = if (index < perChunkHints.size) perChunkHints[index] else emptySet()
        val chunkWrong = if (index < perChunkWrong.size) perChunkWrong[index] else null
        val styled = buildStyledCharSequence(
            chunk = chunk,
            found = chunkFound,
            hints = chunkHints,
            exactRevealMode = isExactReveal,
            wrong = chunkWrong
        )
        val titleLayout = chunk.title?.let {
            buildStaticLayout(it, mainTitlePaint, textWidthPx, spacingAdd = computeTitleSpacingAdd(mainTitlePaint))
        }
        val bodyLayout = buildStaticLayout(styled, mainBodyPaint, textWidthPx, spacingAdd = computeBodySpacingAdd(mainBodyPaint))
        val built = CachedChunkLayout(sig, chunkFound, chunkHints, chunkWrong, titleLayout, bodyLayout)
        layoutCache[index] = built
        return built
    }

    private fun buildStyledCharSequence(
        chunk: NativePreparedChunk,
        found: Set<String>,
        hints: Set<String>,
        exactRevealMode: Boolean,
        wrong: String?
    ): CharSequence {
        if (found.isEmpty() && hints.isEmpty() && wrong == null) {
            return chunk.baseSpanned
        }
        val ssb = SpannableStringBuilder(chunk.baseSpanned)
        if (hints.isNotEmpty()) {
            val fg = if (exactRevealMode) colors.revealerFg else colors.hintFg
            val bold = if (exactRevealMode) colors.revealerBold else colors.hintBold
            for (hintId in hints) {
                if (hintId in found) continue
                val span = chunk.spanByTokenId[hintId] ?: continue
                ssb.setSpan(
                    DrawOnlyInkSpan(color = fg, isBold = bold, isUnderline = false),
                    span.start,
                    span.end,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }
        for (foundId in found) {
            val span = chunk.spanByTokenId[foundId] ?: continue
            ssb.setSpan(
                DrawOnlyInkSpan(color = colors.foundFg, isBold = true, isUnderline = false),
                span.start,
                span.end,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        if (wrong != null) {
            chunk.spanByTokenId[wrong]?.let { span ->
                ssb.setSpan(
                    DrawOnlyInkSpan(color = colors.wrongFg, isBold = true, isUnderline = true),
                    span.start,
                    span.end,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }
        return ssb
    }

    private fun buildStaticLayout(
        text: CharSequence,
        paint: TextPaint,
        widthPx: Int,
        spacingAdd: Float
    ): StaticLayout {
        val builder = StaticLayout.Builder.obtain(text, 0, text.length, paint, widthPx.coerceAtLeast(1))
            .setLineSpacing(spacingAdd, 1f)
            .setIncludePad(false)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY)
        } else {
            applyLegacyHighQualityBreakStrategy(builder)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            builder.setUseLineSpacingFromFallbacks(true)
        }
        return builder.build()
    }

    @SuppressLint("WrongConstant")
    private fun applyLegacyHighQualityBreakStrategy(builder: StaticLayout.Builder) {
        builder.setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
    }

    fun handleWordInteraction(
        chunkIndex: Int,
        renderedBodyLayout: StaticLayout?,
        bodyX: Float,
        bodyY: Float,
        isLongPress: Boolean,
        view: View
    ) {
        val chunk = chunks.getOrNull(chunkIndex) ?: return
        val bodyLayout = layoutCache[chunkIndex]?.bodyLayout ?: renderedBodyLayout ?: return
        val tokenId = resolveTappedTokenIdFromStaticLayout(
            layout = bodyLayout,
            tapX = bodyX,
            tapY = bodyY,
            tokenSpans = chunk.tokenSpans,
            maxTolerancePx = tapToleranceXPx,
            verticalTolerancePx = tapToleranceYPx
        ) ?: return
        val token = tokenLookup[tokenId] ?: return
        if (isLongPress) {
            if (!allowLongPress) return
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onTokenLongPressed(token)
        } else {
            onTokenTapped(token)
        }
    }

    fun dispose() {
        prebuildJob?.cancel()
        scope.cancel()
        layoutCache.clear()
    }

    fun isExactRevealMode(): Boolean = isExactReveal
    private fun dpToPx(dp: Float): Int = (dp * metrics.density).roundToInt()
    internal fun dpToPxF(dp: Float): Float = dp * metrics.density

    inner class ChunkAdapter : RecyclerView.Adapter<ChunkViewHolder>() {
        override fun getItemCount(): Int = chunks.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChunkViewHolder {
            val view = PaperChunkView(parent.context, this@NativeReaderController).apply {
                layoutParams = RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT,
                    RecyclerView.LayoutParams.WRAP_CONTENT
                )
            }
            return ChunkViewHolder(view)
        }

        override fun onBindViewHolder(holder: ChunkViewHolder, position: Int) {
            holder.chunkView.bind(position, chunks[position], forceRemeasure = true)
        }

        override fun onBindViewHolder(holder: ChunkViewHolder, position: Int, payloads: MutableList<Any>) {
            if (payloads.contains(PAYLOAD_HIGHLIGHT_ONLY)) {
                holder.chunkView.bind(position, chunks[position], forceRemeasure = false)
            } else {
                onBindViewHolder(holder, position)
            }
        }
    }

    class ChunkViewHolder(val chunkView: PaperChunkView) : RecyclerView.ViewHolder(chunkView)

    @SuppressLint("ViewConstructor")
    class PaperChunkView(
        context: Context,
        private val controller: NativeReaderController
    ) : View(context) {

        private var chunkIndex: Int = -1
        private var chunkData: NativePreparedChunk? = null
        private var currentLayouts: CachedChunkLayout? = null
        private var lastTextWidthPx: Int = 0
        private var sheetLeft: Float = 0f
        private var sheetRight: Float = 0f
        private var textLeft: Float = 0f
        private var titleTop: Float = 0f
        private var bodyTop: Float = 0f

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = controller.colors.paperWarm
            style = Paint.Style.FILL
        }
        private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = controller.colors.paperEdge
            style = Paint.Style.STROKE
            strokeWidth = controller.edgeStrokePx
        }
        private val clipPath = Path()
        private val sheetRect = RectF()
        private val highlightRect = RectF()
        private val highlightFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val highlightStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
        private var cornerRadii = FloatArray(8)

        private val gestureDetector = GestureDetector(
            context,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDown(e: MotionEvent): Boolean = true

                override fun onSingleTapUp(e: MotionEvent): Boolean {
                    val idx = chunkIndex
                    if (idx < 0) return false
                    performClick()
                    controller.handleWordInteraction(
                        chunkIndex = idx,
                        renderedBodyLayout = currentLayouts?.bodyLayout,
                        bodyX = e.x - textLeft,
                        bodyY = e.y - bodyTop,
                        isLongPress = false,
                        view = this@PaperChunkView
                    )
                    return true
                }

                override fun onLongPress(e: MotionEvent) {
                    val idx = chunkIndex
                    if (idx < 0) return
                    controller.handleWordInteraction(
                        chunkIndex = idx,
                        renderedBodyLayout = currentLayouts?.bodyLayout,
                        bodyX = e.x - textLeft,
                        bodyY = e.y - bodyTop,
                        isLongPress = true,
                        view = this@PaperChunkView
                    )
                }
            }
        )

        override fun performClick(): Boolean {
            return super.performClick()
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            return gestureDetector.onTouchEvent(event)
        }

        fun bind(index: Int, chunk: NativePreparedChunk, forceRemeasure: Boolean) {
            chunkIndex = index
            chunkData = chunk
            if (forceRemeasure || lastTextWidthPx <= 0) {
                requestLayout()
            } else {
                currentLayouts = controller.getOrBuildLayouts(index, lastTextWidthPx)
            }
            invalidate()
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val totalWidth = MeasureSpec.getSize(widthMeasureSpec).coerceAtLeast(1)
            val availSheetW = (totalWidth - controller.outerSideMarginPx * 2).coerceAtLeast(1)
            val sheetW = minOf(availSheetW, controller.maxSheetWidthPx)
            val sLeft = (totalWidth - sheetW) * 0.5f
            sheetLeft = sLeft
            sheetRight = sLeft + sheetW

            val sidePad = controller.innerSidePadPx()
            textLeft = sLeft + sidePad
            val textWidthPx = (sheetW - sidePad * 2).coerceAtLeast(48)
            lastTextWidthPx = textWidthPx

            val chunk = chunkData
            val layouts = if (chunk != null) controller.getOrBuildLayouts(chunkIndex, textWidthPx) else null
            currentLayouts = layouts

            val topPad = when {
                chunk == null -> 0
                chunk.isFirst -> controller.firstTopPadPx
                chunk.block.startsNewParagraph -> controller.paraTopPadPx
                else -> 0
            }
            val bottomPad = when {
                chunk == null -> 0
                chunk.isLast -> controller.lastBottomPadPx
                chunk.continuesSameParagraphBelow -> controller.intraParagraphBottomPadPx()
                else -> 0
            }

            titleTop = topPad.toFloat()
            val titleH = layouts?.titleLayout?.let { it.height + controller.titleBottomGapPx } ?: 0
            bodyTop = (topPad + titleH).toFloat()
            val bodyH = layouts?.bodyLayout?.height ?: 0
            val totalHeight = (topPad + titleH + bodyH + bottomPad).coerceAtLeast(1)

            setMeasuredDimension(totalWidth, totalHeight)
        }

        override fun onDraw(canvas: Canvas) {
            val chunk = chunkData ?: return
            val layouts = currentLayouts ?: return
            val h = height.toFloat()

            sheetRect.set(sheetLeft, 0f, sheetRight, h)
            if (chunk.isFirst || chunk.isLast) {
                val rTop = if (chunk.isFirst) controller.cornerRadiusPx else 0f
                val rBottom = if (chunk.isLast) controller.cornerRadiusPx else 0f
                cornerRadii[0] = rTop
                cornerRadii[1] = rTop
                cornerRadii[2] = rTop
                cornerRadii[3] = rTop
                cornerRadii[4] = rBottom
                cornerRadii[5] = rBottom
                cornerRadii[6] = rBottom
                cornerRadii[7] = rBottom
                clipPath.reset()
                clipPath.addRoundRect(sheetRect, cornerRadii, Path.Direction.CW)
                canvas.withClip(clipPath) {
                    drawRect(sheetRect, bgPaint)
                }
            } else {
                canvas.drawRect(sheetRect, bgPaint)
            }

            // Crisp outer paper border without horizontal seams between chunks
            canvas.drawLine(sheetLeft, 0f, sheetLeft, h, edgePaint)
            canvas.drawLine(sheetRight, 0f, sheetRight, h, edgePaint)
            if (chunk.isFirst) {
                canvas.drawLine(sheetLeft, 0f, sheetRight, 0f, edgePaint)
            }
            if (chunk.isLast) {
                canvas.drawLine(sheetLeft, h, sheetRight, h, edgePaint)
            }

            layouts.titleLayout?.let { tLayout ->
                canvas.withTranslation(textLeft, titleTop) {
                    tLayout.draw(this)
                }
            }

            canvas.withTranslation(textLeft, bodyTop) {
                val bodyLayout = layouts.bodyLayout
                if (layouts.hintIds.isNotEmpty()) {
                    val useRevealerStyle = layouts.hintIds.size == 1 && controller.isExactRevealMode()
                    highlightFillPaint.color = if (useRevealerStyle) controller.colors.revealerBg else controller.colors.hintBg
                    val borderWidthDp = if (useRevealerStyle) controller.colors.revealerBorderWidthDp else controller.colors.hintBorderWidthDp
                    val strokePaint = if (borderWidthDp > 0f) {
                        highlightStrokePaint.color = if (useRevealerStyle) controller.colors.revealerBorder else controller.colors.hintBorder
                        highlightStrokePaint.strokeWidth = controller.dpToPxF(borderWidthDp)
                        highlightStrokePaint
                    } else {
                        null
                    }
                    for (hintId in layouts.hintIds) {
                        chunk.spanByTokenId[hintId]?.let { span ->
                            drawTokenHighlight(this, bodyLayout, span, highlightFillPaint, strokePaint = strokePaint)
                        }
                    }
                }
                bodyLayout.draw(this)
            }
        }

        private fun drawTokenHighlight(
            canvas: Canvas,
            layout: StaticLayout,
            span: TokenCharSpan,
            fillPaint: Paint,
            strokePaint: Paint?
        ) {
            val textLength = layout.text.length
            if (textLength == 0 || layout.lineCount == 0) return
            val safeStart = span.start.coerceIn(0, textLength)
            val safeEnd = span.end.coerceIn(safeStart, textLength)
            if (safeStart >= safeEnd) return

            val startLine = layout.getLineForOffset(safeStart)
            val endLine = layout.getLineForOffset((safeEnd - 1).coerceAtLeast(safeStart))
            val padX = controller.highlightPadXPx
            val padY = controller.highlightPadYPx
            val radius = controller.highlightRadiusPx

            for (line in startLine..endLine) {
                val lineStart = layout.getLineStart(line)
                val lineEnd = layout.getLineEnd(line)
                val segStart = maxOf(safeStart, lineStart)
                val segEnd = minOf(safeEnd, lineEnd)
                if (segStart >= segEnd) continue

                val x0 = layout.getPrimaryHorizontal(segStart)
                val x1 = if (segEnd < lineEnd) {
                    layout.getPrimaryHorizontal(segEnd)
                } else {
                    layout.getLineRight(line)
                }
                val baseline = layout.getLineBaseline(line).toFloat()
                val top = baseline + layout.getLineAscent(line) - padY
                val bottom = baseline + layout.getLineDescent(line) + padY
                highlightRect.set(
                    minOf(x0, x1) - padX,
                    top,
                    maxOf(x0, x1) + padX,
                    bottom
                )
                canvas.drawRoundRect(highlightRect, radius, radius, fillPaint)
                if (strokePaint != null) {
                    canvas.drawRoundRect(highlightRect, radius, radius, strokePaint)
                }
            }
        }
    }
}
