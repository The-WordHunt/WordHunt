package com.example.ui.screens

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.withClip
import androidx.core.graphics.withTranslation
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.R
import com.example.domain.engine.BatchCatalog
import com.example.domain.engine.LevelStarRating
import com.example.domain.model.LevelSpec
import com.example.ui.components.HeaderBackButton
import com.example.ui.components.SectionKicker
import com.example.ui.components.createSpringBounceEdgeEffectFactory
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueLip
import com.example.ui.theme.ClayBorder
import com.example.ui.theme.ClayGreen
import com.example.ui.theme.ClayGreenContainer
import com.example.ui.theme.ClayGreenTileLip
import com.example.ui.theme.ClayInk
import com.example.ui.theme.ClayMutedInk
import com.example.ui.theme.ClayWhite
import com.example.ui.theme.ClayWhiteLip
import com.example.ui.theme.ClayYellowLip
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.LexiHuntTheme
import com.example.ui.theme.LocalClayDarkTheme
import com.example.ui.theme.OnClayGreenContainer
import com.example.ui.theme.activeClayPalette
import kotlin.math.abs
import kotlin.math.roundToInt

private const val VIEW_TYPE_HEADER = 0
private const val VIEW_TYPE_LEVEL = 1
private const val VIEW_TYPE_FOOTER = 2
private const val GRID_SPAN_COUNT = 4

@Immutable
internal data class LevelsHeaderUiState(
    val batchNumber: Int = 1,
    val batchHeading: String = BatchCatalog.batchHeadingForNumber(1),
    val batchStartLevel: Int = 1,
    val batchEndLevel: Int = LevelSpec.BATCH_SIZE,
    val clearedInBatch: Int = 0,
    val starsInBatch: Int = 0,
    val showBatchProgress: Boolean = true,
    val showBackButton: Boolean = true
)

@Immutable
internal data class LevelsFooterUiState(
    val batchNumber: Int,
    val batchEndLevel: Int,
    val clearedInBatch: Int,
    val starsInBatch: Int
)

private enum class LevelCellVisualState {
    DEFAULT,
    CLEARED,
    CURRENT
}

@Composable
internal fun NativeLevelsGrid(
    batchStartLevel: Int = 1,
    batchEndLevel: Int = LevelSpec.BATCH_SIZE,
    currentFocusLevel: Int,
    clearedInBatch: Int,
    starsInBatch: Int = 0,
    batchNumber: Int = 1,
    batchHeading: String = BatchCatalog.batchHeadingForNumber(1),
    completedLevels: Set<Int>,
    levelStars: Map<Int, Int> = emptyMap(),
    onBackToBatches: (() -> Unit)? = null,
    onPlayLevel: (Int) -> Unit,
    showHeaderBackButton: Boolean = true,
    hasBottomDock: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val navBottomPx = WindowInsets.navigationBars.getBottom(density)
    val latestOnPlayLevel by rememberUpdatedState(onPlayLevel)
    val latestOnBackToBatches by rememberUpdatedState(onBackToBatches)

    val fredokaTypeface = remember(context) {
        runCatching { ResourcesCompat.getFont(context, R.font.fredoka) }.getOrNull()
            ?: Typeface.DEFAULT_BOLD
    }

    val controller = remember(context, fredokaTypeface) {
        NativeLevelsGridController(
            context = context,
            fredokaTypeface = fredokaTypeface,
            onBackToBatches = { latestOnBackToBatches?.invoke() },
            onPlayLevel = { level -> latestOnPlayLevel(level) }
        )
    }

    DisposableEffect(controller) {
        onDispose { controller.dispose() }
    }

    val showBatchProgress = batchEndLevel < LevelSpec.MAX_CAMPAIGN_LEVEL
    val headerState = remember(
        batchNumber,
        batchHeading,
        batchStartLevel,
        batchEndLevel,
        clearedInBatch,
        starsInBatch,
        showBatchProgress,
        showHeaderBackButton
    ) {
        LevelsHeaderUiState(
            batchNumber = batchNumber,
            batchHeading = batchHeading,
            batchStartLevel = batchStartLevel,
            batchEndLevel = batchEndLevel,
            clearedInBatch = clearedInBatch,
            starsInBatch = starsInBatch,
            showBatchProgress = showBatchProgress,
            showBackButton = showHeaderBackButton
        )
    }

    val footerState = remember(batchNumber, batchEndLevel, clearedInBatch, starsInBatch) {
        if (batchEndLevel < LevelSpec.MAX_CAMPAIGN_LEVEL) {
            LevelsFooterUiState(
                batchNumber = batchNumber,
                batchEndLevel = batchEndLevel,
                clearedInBatch = clearedInBatch,
                starsInBatch = starsInBatch
            )
        } else {
            null
        }
    }

    // Reserve clearance for the floating Play Level pill (and bottom dock when embedded in HomeScreen).
    val bottomClearanceDp = if (hasBottomDock) 216.dp else 104.dp
    val bottomPadPx = navBottomPx + with(density) { bottomClearanceDp.roundToPx() }
    val isDarkTheme = LocalClayDarkTheme.current

    AndroidView(
        modifier = modifier.clipToBounds(),
        factory = { viewContext ->
            PagerFriendlyGridRecyclerView(viewContext).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                clipToPadding = false
                clipChildren = true
                itemAnimator = null
                setHasFixedSize(false)
                setItemViewCacheSize(24)
                recycledViewPool.setMaxRecycledViews(VIEW_TYPE_LEVEL, 40)
                overScrollMode = View.OVER_SCROLL_ALWAYS
                edgeEffectFactory = createSpringBounceEdgeEffectFactory(viewContext)
                isVerticalScrollBarEnabled = true

                val gridManager = GridLayoutManager(viewContext, GRID_SPAN_COUNT).apply {
                    spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                        override fun getSpanSize(position: Int): Int {
                            return when (controller.adapter.getItemViewType(position)) {
                                VIEW_TYPE_HEADER, VIEW_TYPE_FOOTER -> GRID_SPAN_COUNT
                                else -> 1
                            }
                        }
                    }
                    isItemPrefetchEnabled = true
                    initialPrefetchItemCount = 12
                }
                layoutManager = gridManager
                addItemDecoration(controller.gridDecoration)
                adapter = controller.adapter
                onPreMeasureWidth = { widthPx ->
                    controller.updateContainerPadding(this, widthPx, bottomPadPx)
                }
            }
        },
        update = { recyclerView ->
            controller.updateContainerPadding(recyclerView, recyclerView.width, bottomPadPx)
            controller.bindState(
                headerState = headerState,
                footerState = footerState,
                batchStartLevel = batchStartLevel,
                batchEndLevel = batchEndLevel,
                currentFocusLevel = currentFocusLevel,
                completedLevels = completedLevels,
                levelStars = levelStars,
                isDarkTheme = isDarkTheme
            )
        }
    )
}

/**
 * Allows HorizontalPager in HomeScreen to seamlessly intercept horizontal tab swipes
 * while keeping vertical grid scrolling/flinging fast and uninterrupted.
 */
private class PagerFriendlyGridRecyclerView(context: Context) : RecyclerView(context) {
    private var downX = 0f
    private var downY = 0f
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    var onPreMeasureWidth: ((Int) -> Unit)? = null

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val widthPx = MeasureSpec.getSize(widthSpec)
        if (widthPx > 0) {
            onPreMeasureWidth?.invoke(widthPx)
        }
        super.onMeasure(widthSpec, heightSpec)
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x
                downY = e.y
                parent?.requestDisallowInterceptTouchEvent(false)
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = abs(e.x - downX)
                val dy = abs(e.y - downY)
                if (dx > touchSlop && dx > dy * 1.15f) {
                    parent?.requestDisallowInterceptTouchEvent(false)
                    return false
                }
            }
        }
        return super.onInterceptTouchEvent(e)
    }
}

private class NativeLevelsGridController(
    context: Context,
    fredokaTypeface: Typeface,
    private val onBackToBatches: () -> Unit,
    private val onPlayLevel: (Int) -> Unit
) {
    private val metrics = context.resources.displayMetrics
    private val styleCache = LevelCellStyleCache(context, fredokaTypeface)

    private val baseSidePadPx = dpToPx(16f)
    private val maxContentWidthPx = dpToPx(720f)
    private val gapUnitPx = dpToPx(1f).coerceAtLeast(1)
    private val rowGapPx = dpToPx(2f)

    private var lastWidthPx: Int = -1
    private var lastBottomPadPx: Int = -1

    var headerState by mutableStateOf<LevelsHeaderUiState?>(null)
        private set
    var footerState by mutableStateOf<LevelsFooterUiState?>(null)
        private set

    private var batchStartLevel: Int = 1
    private var batchEndLevel: Int = LevelSpec.BATCH_SIZE
    private var currentFocusLevel: Int = 1
    private var completedLevels: Set<Int> = emptySet()
    private var levelStars: Map<Int, Int> = emptyMap()

    private val levelCount: Int
        get() = (batchEndLevel - batchStartLevel + 1).coerceAtLeast(0)

    private fun levelForAdapterPosition(position: Int): Int =
        batchStartLevel + (position - 1)

    private fun adapterPositionForLevel(level: Int): Int =
        (level - batchStartLevel) + 1

    val adapter = LevelsGridAdapter()

    val gridDecoration = object : RecyclerView.ItemDecoration() {
        override fun getItemOffsets(
            outRect: Rect,
            view: View,
            parent: RecyclerView,
            state: RecyclerView.State
        ) {
            val position = parent.getChildAdapterPosition(view)
            if (position == RecyclerView.NO_POSITION) return
            if (adapter.getItemViewType(position) != VIEW_TYPE_LEVEL) {
                outRect.set(0, 0, 0, 0)
                return
            }
            val spanIndex = (view.layoutParams as? GridLayoutManager.LayoutParams)
                ?.spanIndex
                ?.takeIf { it in 0 until GRID_SPAN_COUNT }
                ?: ((position - 1).coerceAtLeast(0) % GRID_SPAN_COUNT)
            // Exact constant (left + right = 3 * gapUnitPx) guarantees identical pixel width across all 4 columns
            outRect.left = spanIndex * gapUnitPx
            outRect.right = (GRID_SPAN_COUNT - 1 - spanIndex) * gapUnitPx
            outRect.top = 0
            outRect.bottom = rowGapPx
        }
    }

    fun updateContainerPadding(recyclerView: RecyclerView, widthPx: Int, bottomPadPx: Int) {
        if (widthPx <= 0) return
        val cappedWidth = minOf(widthPx, maxContentWidthPx)
        val extraCenterPad = ((widthPx - cappedWidth) / 2).coerceAtLeast(0)
        val horizontalPad = baseSidePadPx + extraCenterPad
        if (
            widthPx == lastWidthPx &&
            bottomPadPx == lastBottomPadPx &&
            recyclerView.paddingLeft == horizontalPad &&
            recyclerView.paddingRight == horizontalPad &&
            recyclerView.paddingBottom == bottomPadPx
        ) {
            return
        }
        val widthChanged = lastWidthPx != widthPx
        lastWidthPx = widthPx
        lastBottomPadPx = bottomPadPx
        recyclerView.setPadding(horizontalPad, 0, horizontalPad, bottomPadPx)
        if (widthChanged && !recyclerView.isInLayout) {
            recyclerView.invalidateItemDecorations()
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    fun bindState(
        headerState: LevelsHeaderUiState,
        footerState: LevelsFooterUiState?,
        batchStartLevel: Int,
        batchEndLevel: Int,
        currentFocusLevel: Int,
        completedLevels: Set<Int>,
        levelStars: Map<Int, Int>,
        isDarkTheme: Boolean
    ) {
        val themeChanged = styleCache.updateTheme(isDarkTheme)
        val hadFooter = this.footerState != null
        val hasFooter = footerState != null
        val structureChanged =
            themeChanged ||
                this.batchStartLevel != batchStartLevel ||
                this.batchEndLevel != batchEndLevel ||
                hadFooter != hasFooter

        val prevHeader = this.headerState
        val prevFocus = this.currentFocusLevel
        val prevCompleted = this.completedLevels
        val prevStars = this.levelStars

        this.headerState = headerState
        this.footerState = footerState
        this.batchStartLevel = batchStartLevel
        this.batchEndLevel = batchEndLevel
        this.currentFocusLevel = currentFocusLevel
        this.completedLevels = completedLevels
        this.levelStars = levelStars

        if (structureChanged) {
            adapter.notifyDataSetChanged()
            return
        }

        if (prevHeader != headerState) {
            adapter.notifyItemChanged(0)
        }

        if (prevFocus != currentFocusLevel) {
            if (prevFocus in batchStartLevel..batchEndLevel) {
                adapter.notifyItemChanged(adapterPositionForLevel(prevFocus))
            }
            if (currentFocusLevel in batchStartLevel..batchEndLevel) {
                adapter.notifyItemChanged(adapterPositionForLevel(currentFocusLevel))
            }
        }

        if (prevCompleted != completedLevels) {
            val changed = (prevCompleted - completedLevels) + (completedLevels - prevCompleted)
            changed.forEach { lvl ->
                if (lvl in batchStartLevel..batchEndLevel) {
                    adapter.notifyItemChanged(adapterPositionForLevel(lvl))
                }
            }
        }

        if (prevStars != levelStars) {
            val allKeys = prevStars.keys + levelStars.keys
            allKeys.forEach { lvl ->
                if (prevStars[lvl] != levelStars[lvl] && lvl in batchStartLevel..batchEndLevel) {
                    adapter.notifyItemChanged(adapterPositionForLevel(lvl))
                }
            }
        }
    }

    fun dispose() {
        styleCache.clear()
    }

    private fun dpToPx(dp: Float): Int = (dp * metrics.density).roundToInt()

    inner class LevelsGridAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        init {
            setHasStableIds(true)
        }

        override fun getItemCount(): Int {
            return 1 + levelCount + if (footerState != null) 1 else 0
        }

        override fun getItemViewType(position: Int): Int {
            return when {
                position == 0 -> VIEW_TYPE_HEADER
                position <= levelCount -> VIEW_TYPE_LEVEL
                else -> VIEW_TYPE_FOOTER
            }
        }

        override fun getItemId(position: Int): Long {
            return when (getItemViewType(position)) {
                VIEW_TYPE_HEADER -> -1L
                VIEW_TYPE_FOOTER -> -2L
                else -> levelForAdapterPosition(position).toLong()
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            return when (viewType) {
                VIEW_TYPE_HEADER -> {
                    val composeView = ComposeView(parent.context).apply {
                        layoutParams = RecyclerView.LayoutParams(
                            RecyclerView.LayoutParams.MATCH_PARENT,
                            RecyclerView.LayoutParams.WRAP_CONTENT
                        )
                        setContent {
                            val state = headerState
                            if (state != null) {
                                LexiHuntTheme {
                                    LevelsHeaderBlock(
                                        state = state,
                                        onBackToBatches = onBackToBatches
                                    )
                                }
                            }
                        }
                    }
                    HeaderViewHolder(composeView)
                }
                VIEW_TYPE_FOOTER -> {
                    val composeView = ComposeView(parent.context).apply {
                        layoutParams = RecyclerView.LayoutParams(
                            RecyclerView.LayoutParams.MATCH_PARENT,
                            RecyclerView.LayoutParams.WRAP_CONTENT
                        )
                        setContent {
                            val state = footerState
                            if (state != null) {
                                LexiHuntTheme {
                                    LevelsFooterNote(state = state)
                                }
                            }
                        }
                    }
                    FooterViewHolder(composeView)
                }
                else -> {
                    val cellView = ClayLevelCellView(parent.context, styleCache).apply {
                        layoutParams = GridLayoutManager.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            styleCache.cellTotalHeightPx
                        )
                    }
                    LevelCellViewHolder(cellView, onPlayLevel)
                }
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            if (holder is LevelCellViewHolder) {
                val lvl = levelForAdapterPosition(position)
                val stars = LevelStarRating.effectiveStarsForLevel(
                    levelNumber = lvl,
                    storedStars = levelStars,
                    completedLevels = completedLevels
                )
                holder.bind(
                    level = lvl,
                    isCleared = lvl in completedLevels,
                    isCurrent = lvl == currentFocusLevel,
                    stars = stars
                )
            }
        }
    }

    private class HeaderViewHolder(composeView: ComposeView) : RecyclerView.ViewHolder(composeView)
    private class FooterViewHolder(composeView: ComposeView) : RecyclerView.ViewHolder(composeView)

    private class LevelCellViewHolder(
        private val cellView: ClayLevelCellView,
        private val onPlayLevel: (Int) -> Unit
    ) : RecyclerView.ViewHolder(cellView) {
        private var boundLevel: Int = 0

        init {
            cellView.setOnClickListener {
                if (boundLevel > 0) {
                    onPlayLevel(boundLevel)
                }
            }
        }

        fun bind(
            level: Int,
            isCleared: Boolean,
            isCurrent: Boolean,
            stars: Int
        ) {
            boundLevel = level
            cellView.bind(
                level = level,
                isCleared = isCleared,
                isCurrent = isCurrent,
                stars = stars
            )
        }
    }
}

@Composable
private fun LevelsHeaderBlock(
    state: LevelsHeaderUiState,
    onBackToBatches: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = 2.dp,
                end = 2.dp,
                top = if (state.showBackButton) 12.dp else 14.dp,
                bottom = 10.dp
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.showBackButton) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HeaderBackButton(
                    onClick = onBackToBatches,
                    modifier = Modifier.testTag("batch_grid_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to all batches",
                        tint = ClayInk,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Batch ${state.batchNumber} · ${state.batchHeading}",
                        fontFamily = FredokaFontFamily,
                        fontSize = 20.sp,
                        color = ClayInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("levels_batch_heading")
                    )
                    val progressText = if (state.showBatchProgress) {
                        "Levels ${state.batchStartLevel}–${state.batchEndLevel} · ★ ${state.starsInBatch}/${LevelSpec.BATCH_UNLOCK_STARS_THRESHOLD}★"
                    } else {
                        "Levels ${state.batchStartLevel}–${state.batchEndLevel} · ★ ${state.starsInBatch}/${LevelSpec.BATCH_MAX_STARS}★"
                    }
                    Text(
                        text = progressText,
                        style = MaterialTheme.typography.bodySmall,
                        color = ClayMutedInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("levels_batch_progress")
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SectionKicker(
                text = "Levels ${state.batchStartLevel}–${state.batchEndLevel}",
                accentColor = ClayGreen
            )
            if (!state.showBackButton) {
                Text(
                    text = "${state.clearedInBatch}/${LevelSpec.BATCH_SIZE} cleared",
                    style = MaterialTheme.typography.bodySmall,
                    color = ClayMutedInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun LevelsFooterNote(state: LevelsFooterUiState) {
    Text(
        text = "Earn ${LevelSpec.BATCH_UNLOCK_STARS_THRESHOLD}★ of ${LevelSpec.BATCH_MAX_STARS}★ in Batch ${state.batchNumber} to unlock Batch ${state.batchNumber + 1} (${state.starsInBatch}/${LevelSpec.BATCH_UNLOCK_STARS_THRESHOLD}★). Replay any level to improve ★.",
        style = MaterialTheme.typography.bodySmall,
        color = ClayMutedInk,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 20.dp)
            .testTag("levels_batch_unlock_note")
    )
}

/**
 * Caches flat GPU Paint styles for the 3 Duolingo-style level tile states (Default, Cleared, Current).
 * Renders 2 flat passes (stationary bottom lip + solid flat face) plus an optional crisp 1.dp border
 * on neutral/cleared tiles. Zero shadows, zero gradients, zero blur, and zero per-frame allocations.
 */
private class LevelCellStyleCache(
    context: Context,
    fredokaTypeface: Typeface
) {
    private val metrics = context.resources.displayMetrics
    private val density = metrics.density
    private val scaledDensity = metrics.scaledDensity

    val bleedXPx: Float = 2.5f * density
    val bleedTopPx: Float = 1.5f * density
    val lipHeightPx: Float = 3.5f * density
    val bleedBottomPx: Float = 6.5f * density
    val borderWidthPx: Float = 1f * density
    val pillCornerPx: Float = 19f * density
    val cellTotalHeightPx: Int = (76f * density).roundToInt()

    val badgeRadiusPx: Float = 6.2f * density
    val rowGapPx: Float = 2f * density

    val checkPath: Path = Path().apply {
        moveTo(-5.2f * density, 0.4f * density)
        lineTo(-1.6f * density, 4.0f * density)
        lineTo(5.6f * density, -3.6f * density)
    }

    val checkGreenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ClayGreen.toArgb()
        style = Paint.Style.STROKE
        strokeWidth = 2.4f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val checkWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2.4f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val levelNumberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(fredokaTypeface, Typeface.BOLD)
        textSize = 19f * scaledDensity
        textAlign = Paint.Align.CENTER
    }

    var inkDefaultColor = ClayInk.toArgb()
        private set
    var inkClearedColor = OnClayGreenContainer.toArgb()
        private set
    val inkCurrentColor = Color.WHITE
    private var cachedIsDark: Boolean = activeClayPalette.isDark

    fun updateTheme(isDark: Boolean): Boolean {
        if (cachedIsDark == isDark) return false
        cachedIsDark = isDark
        inkDefaultColor = ClayInk.toArgb()
        inkClearedColor = OnClayGreenContainer.toArgb()
        clear()
        return true
    }

    private data class CellDrawStyle(
        val lipPaint: Paint,
        val fillPaint: Paint,
        val borderPaint: Paint?
    )

    private var cachedWidth: Int = 0
    private var cachedHeight: Int = 0
    private val styleByState = arrayOfNulls<CellDrawStyle>(LevelCellVisualState.entries.size)

    private val lipRect = RectF()
    private val faceRect = RectF()
    private val borderRect = RectF()
    private var baseLeft = 0f
    private var baseTop = 0f
    private var baseRight = 0f
    private var baseBottom = 0f

    fun clear() {
        cachedWidth = 0
        cachedHeight = 0
        for (i in styleByState.indices) {
            styleByState[i] = null
        }
    }

    fun drawCellBackground(
        canvas: Canvas,
        state: LevelCellVisualState,
        widthPx: Int,
        heightPx: Int,
        pressOffsetPx: Float
    ) {
        if (widthPx <= 0 || heightPx <= 0) return
        if (widthPx != cachedWidth || heightPx != cachedHeight) {
            cachedWidth = widthPx
            cachedHeight = heightPx
            baseLeft = bleedXPx
            baseTop = bleedTopPx
            baseRight = (widthPx - bleedXPx).coerceAtLeast(baseLeft + 4f)
            baseBottom = (heightPx - bleedBottomPx).coerceAtLeast(baseTop + 4f)
            // Stationary Duolingo-style bottom lip stays anchored at +lipHeightPx
            lipRect.set(baseLeft, baseTop + lipHeightPx, baseRight, baseBottom + lipHeightPx)
            for (i in styleByState.indices) {
                styleByState[i] = null
            }
        }

        val style = styleByState[state.ordinal]
            ?: buildDrawStyle(state).also {
                styleByState[state.ordinal] = it
            }

        val clampedOffset = pressOffsetPx.coerceIn(0f, lipHeightPx)
        faceRect.set(baseLeft, baseTop + clampedOffset, baseRight, baseBottom + clampedOffset)

        val pillW = faceRect.width()
        val pillH = faceRect.height()
        val r = pillCornerPx.coerceAtMost(minOf(pillW, pillH) * 0.5f)

        // 1. Stationary solid darker bottom lip
        canvas.drawRoundRect(lipRect, r, r, style.lipPaint)

        // 2. Flat solid top face translating smoothly onto the lip on press
        canvas.drawRoundRect(faceRect, r, r, style.fillPaint)

        // Crisp 1.dp flat border on neutral/cleared tiles (zero gradient, zero bevel)
        val borderPaint = style.borderPaint
        if (borderPaint != null) {
            val inset = borderWidthPx * 0.5f
            borderRect.set(
                faceRect.left + inset,
                faceRect.top + inset,
                faceRect.right - inset,
                faceRect.bottom - inset
            )
            val borderR = (r - inset).coerceAtLeast(0f)
            canvas.drawRoundRect(borderRect, borderR, borderR, borderPaint)
        }
    }

    private fun buildDrawStyle(state: LevelCellVisualState): CellDrawStyle {
        val isDark = cachedIsDark
        val fillColor: Int
        val lipColor: Int
        val borderColor: Int?

        when (state) {
            LevelCellVisualState.CURRENT -> {
                fillColor = ClayBlue.toArgb()
                lipColor = ClayBlueLip.toArgb()
                borderColor = null
            }
            LevelCellVisualState.CLEARED -> {
                fillColor = ClayGreenContainer.toArgb()
                lipColor = if (isDark) darkenColor(fillColor, 0.34f) else ClayGreenTileLip.toArgb()
                borderColor = ClayGreenTileLip.toArgb()
            }
            LevelCellVisualState.DEFAULT -> {
                fillColor = ClayWhite.toArgb()
                lipColor = ClayWhiteLip.toArgb()
                borderColor = ClayBorder.toArgb()
            }
        }

        val lipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lipColor
            style = Paint.Style.FILL
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillColor
            style = Paint.Style.FILL
        }
        val borderPaint = borderColor?.let { outline ->
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = outline
                style = Paint.Style.STROKE
                strokeWidth = borderWidthPx
            }
        }

        return CellDrawStyle(lipPaint, fillPaint, borderPaint)
    }

    private fun darkenColor(argb: Int, factor: Float): Int {
        val mult = (1f - factor).coerceIn(0f, 1f)
        val r = (Color.red(argb) * mult).roundToInt().coerceIn(0, 255)
        val g = (Color.green(argb) * mult).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(argb) * mult).roundToInt().coerceIn(0, 255)
        return Color.argb(Color.alpha(argb), r, g, b)
    }
}

@SuppressLint("ViewConstructor")
private class ClayLevelCellView(
    context: Context,
    private val styleCache: LevelCellStyleCache
) : View(context) {

    private var level: Int = 1
    private var isCleared: Boolean = false
    private var isCurrent: Boolean = false
    private var stars: Int = 0
    private var visualState: LevelCellVisualState = LevelCellVisualState.DEFAULT
    private var levelText: String = "1"
    private var showBadgeRow: Boolean = false
    private var starsText: String = ""
    private var pressProgress: Float = 0f
    private var pressAnimator: ValueAnimator? = null

    private val starTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 9.5f * context.resources.displayMetrics.scaledDensity
        typeface = Typeface.DEFAULT_BOLD
    }

    private val pressInterpolator = DecelerateInterpolator()

    init {
        isClickable = true
        isFocusable = true
    }

    fun bind(
        level: Int,
        isCleared: Boolean,
        isCurrent: Boolean,
        stars: Int
    ) {
        pressAnimator?.cancel()
        pressAnimator = null
        pressProgress = 0f

        this.level = level
        this.isCleared = isCleared
        this.isCurrent = isCurrent
        this.stars = stars.coerceIn(0, LevelStarRating.MAX_STARS)
        this.levelText = level.toString()
        this.showBadgeRow = isCleared || this.stars > 0
        this.starsText = if (this.stars > 0) {
            "★".repeat(this.stars)
        } else {
            ""
        }
        this.visualState = when {
            isCurrent -> LevelCellVisualState.CURRENT
            isCleared -> LevelCellVisualState.CLEARED
            else -> LevelCellVisualState.DEFAULT
        }
        contentDescription = when {
            this.stars > 0 -> "Level $level, ${this.stars} out of 5 stars"
            isCleared -> "Level $level, Cleared"
            else -> "Level $level"
        }

        invalidate()
    }

    override fun onDetachedFromWindow() {
        pressAnimator?.cancel()
        pressAnimator = null
        pressProgress = 0f
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val exactHeightSpec = MeasureSpec.makeMeasureSpec(styleCache.cellTotalHeightPx, MeasureSpec.EXACTLY)
        super.onMeasure(widthMeasureSpec, exactHeightSpec)
    }

    private fun animatePressTo(target: Float, durationMs: Long) {
        pressAnimator?.cancel()
        if (pressProgress == target) return
        pressAnimator = ValueAnimator.ofFloat(pressProgress, target).apply {
            duration = durationMs
            interpolator = pressInterpolator
            addUpdateListener { anim ->
                pressProgress = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> animatePressTo(1f, 55L)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> animatePressTo(0f, 85L)
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return

        val pressOffsetPx = styleCache.lipHeightPx * pressProgress
        styleCache.drawCellBackground(canvas, visualState, w, h, pressOffsetPx)

        val pillTop = styleCache.bleedTopPx
        val pillBottom = h - styleCache.bleedBottomPx
        val centerX = w * 0.5f
        val pillCenterY = (pillTop + pillBottom) * 0.5f + pressOffsetPx

        val textColor = when (visualState) {
            LevelCellVisualState.CURRENT -> styleCache.inkCurrentColor
            LevelCellVisualState.CLEARED -> styleCache.inkClearedColor
            LevelCellVisualState.DEFAULT -> styleCache.inkDefaultColor
        }

        val numPaint = styleCache.levelNumberPaint
        numPaint.color = textColor
        val numFm = numPaint.fontMetrics
        val numHeight = numFm.descent - numFm.ascent

        if (!showBadgeRow) {
            val baseline = pillCenterY - (numFm.ascent + numFm.descent) * 0.5f
            canvas.drawText(levelText, centerX, baseline, numPaint)
            return
        }

        val badgeRowHeight = styleCache.badgeRadiusPx * 2f
        val totalBlockH = badgeRowHeight + styleCache.rowGapPx + numHeight
        val blockTop = pillCenterY - totalBlockH * 0.5f
        val badgeCenterY = blockTop + badgeRowHeight * 0.5f

        if (starsText.isNotEmpty()) {
            starTextPaint.color = if (visualState == LevelCellVisualState.CURRENT) {
                Color.WHITE
            } else {
                ClayYellowLip.toArgb()
            }
            val sFm = starTextPaint.fontMetrics
            val sBaseline = badgeCenterY - (sFm.ascent + sFm.descent) * 0.5f
            canvas.drawText(starsText, centerX, sBaseline, starTextPaint)
        } else {
            val strokePaint = if (visualState == LevelCellVisualState.CURRENT) {
                styleCache.checkWhitePaint
            } else {
                styleCache.checkGreenPaint
            }
            canvas.withTranslation(centerX, badgeCenterY) {
                drawPath(styleCache.checkPath, strokePaint)
            }
        }

        val numTop = blockTop + badgeRowHeight + styleCache.rowGapPx
        val numBaseline = numTop - numFm.ascent
        canvas.drawText(levelText, centerX, numBaseline, numPaint)
    }
}
