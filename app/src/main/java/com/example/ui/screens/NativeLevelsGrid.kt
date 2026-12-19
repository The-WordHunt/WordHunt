package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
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
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.withClip
import androidx.core.graphics.withTranslation
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.R
import com.example.domain.model.HuntCoinEconomy
import com.example.domain.model.LevelSpec
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.NewspaperMasthead
import com.example.ui.components.SectionKicker
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueLip
import com.example.ui.theme.ClayBlueTop
import com.example.ui.theme.ClayBorder
import com.example.ui.theme.ClayGreen
import com.example.ui.theme.ClayGreenContainer
import com.example.ui.theme.ClayGreenLip
import com.example.ui.theme.ClayGreenTop
import com.example.ui.theme.ClayInk
import com.example.ui.theme.ClayMutedInk
import com.example.ui.theme.ClayWhite
import com.example.ui.theme.ClayYellow
import com.example.ui.theme.ClayYellowContainer
import com.example.ui.theme.ClayYellowLip
import com.example.ui.theme.ClayYellowTop
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.LexiHuntTheme
import com.example.ui.theme.OnClayGreenContainer
import com.example.ui.theme.OnClayYellowContainer
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val VIEW_TYPE_HEADER = 0
private const val VIEW_TYPE_LEVEL = 1
private const val VIEW_TYPE_FOOTER = 2
private const val GRID_SPAN_COUNT = 4

@Immutable
internal data class LevelsHeaderUiState(
    val sectionSubtitle: String,
    val currentFocusLevel: Int,
    val targetWordCount: Int,
    val coins: Int,
    val starsInBatch: Int,
    val bonusStarsInBatch: Int,
    val showBuyStarBar: Boolean
)

@Immutable
internal data class LevelsFooterUiState(
    val visibleLevelEnd: Int,
    val starsInBatch: Int,
    val bonusStarsInBatch: Int
)

private enum class LevelCellVisualState {
    DEFAULT,
    CLEARED,
    CURRENT
}

@Composable
internal fun NativeLevelsGrid(
    sectionSubtitle: String,
    visibleLevelEnd: Int,
    currentFocusLevel: Int,
    targetWordCount: Int,
    starsInBatch: Int,
    bonusStarsInBatch: Int,
    coins: Int,
    completedLevels: Set<Int>,
    levelStars: Map<Int, Int>,
    onPlayLevel: (Int) -> Unit,
    onBuyBonusStars: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val navBottomPx = WindowInsets.navigationBars.getBottom(density)
    val latestOnPlayLevel by rememberUpdatedState(onPlayLevel)
    val latestOnBuyBonusStars by rememberUpdatedState(onBuyBonusStars)

    val fredokaTypeface = remember(context) {
        runCatching { ResourcesCompat.getFont(context, R.font.fredoka) }.getOrNull()
            ?: Typeface.DEFAULT_BOLD
    }

    val controller = remember(context, fredokaTypeface) {
        NativeLevelsGridController(
            context = context,
            fredokaTypeface = fredokaTypeface,
            onPlayLevel = { level -> latestOnPlayLevel(level) },
            onBuyBonusStars = { count -> latestOnBuyBonusStars(count) }
        )
    }

    DisposableEffect(controller) {
        onDispose { controller.dispose() }
    }

    val showBuyStarBar = visibleLevelEnd < LevelSpec.MAX_CAMPAIGN_LEVEL
    val headerState = remember(
        sectionSubtitle,
        currentFocusLevel,
        targetWordCount,
        coins,
        starsInBatch,
        bonusStarsInBatch,
        showBuyStarBar
    ) {
        LevelsHeaderUiState(
            sectionSubtitle = sectionSubtitle,
            currentFocusLevel = currentFocusLevel,
            targetWordCount = targetWordCount,
            coins = coins,
            starsInBatch = starsInBatch,
            bonusStarsInBatch = bonusStarsInBatch,
            showBuyStarBar = showBuyStarBar
        )
    }

    val footerState = remember(visibleLevelEnd, starsInBatch, bonusStarsInBatch) {
        if (visibleLevelEnd < LevelSpec.MAX_CAMPAIGN_LEVEL) {
            LevelsFooterUiState(
                visibleLevelEnd = visibleLevelEnd,
                starsInBatch = starsInBatch,
                bonusStarsInBatch = bonusStarsInBatch
            )
        } else {
            null
        }
    }

    val bottomPadPx = navBottomPx + with(density) { 136.dp.roundToPx() }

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
                visibleLevelEnd = visibleLevelEnd,
                currentFocusLevel = currentFocusLevel,
                completedLevels = completedLevels,
                levelStars = levelStars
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
    private val onPlayLevel: (Int) -> Unit,
    private val onBuyBonusStars: (Int) -> Unit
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

    private var visibleLevelEnd: Int = 0
    private var currentFocusLevel: Int = 1
    private var completedLevels: Set<Int> = emptySet()
    private var levelStars: Map<Int, Int> = emptyMap()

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
        visibleLevelEnd: Int,
        currentFocusLevel: Int,
        completedLevels: Set<Int>,
        levelStars: Map<Int, Int>
    ) {
        val hadFooter = this.footerState != null
        val hasFooter = footerState != null
        val structureChanged =
            this.visibleLevelEnd != visibleLevelEnd || hadFooter != hasFooter

        val prevFocus = this.currentFocusLevel
        val prevCompleted = this.completedLevels
        val prevStars = this.levelStars

        this.headerState = headerState
        this.footerState = footerState
        this.visibleLevelEnd = visibleLevelEnd
        this.currentFocusLevel = currentFocusLevel
        this.completedLevels = completedLevels
        this.levelStars = levelStars

        if (structureChanged) {
            adapter.notifyDataSetChanged()
            return
        }

        if (prevFocus != currentFocusLevel) {
            if (prevFocus in 1..visibleLevelEnd) {
                adapter.notifyItemChanged(prevFocus)
            }
            if (currentFocusLevel in 1..visibleLevelEnd) {
                adapter.notifyItemChanged(currentFocusLevel)
            }
        }

        if (prevCompleted != completedLevels) {
            val changed = (prevCompleted - completedLevels) + (completedLevels - prevCompleted)
            changed.forEach { lvl ->
                if (lvl in 1..visibleLevelEnd) {
                    adapter.notifyItemChanged(lvl)
                }
            }
        }

        if (prevStars != levelStars) {
            val allKeys = prevStars.keys + levelStars.keys
            allKeys.forEach { lvl ->
                if (prevStars[lvl] != levelStars[lvl] && lvl in 1..visibleLevelEnd) {
                    adapter.notifyItemChanged(lvl)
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
            return 1 + visibleLevelEnd + if (footerState != null) 1 else 0
        }

        override fun getItemViewType(position: Int): Int {
            return when {
                position == 0 -> VIEW_TYPE_HEADER
                position <= visibleLevelEnd -> VIEW_TYPE_LEVEL
                else -> VIEW_TYPE_FOOTER
            }
        }

        override fun getItemId(position: Int): Long {
            return when (getItemViewType(position)) {
                VIEW_TYPE_HEADER -> -1L
                VIEW_TYPE_FOOTER -> -2L
                else -> position.toLong()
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
                                        onPlayCurrent = { onPlayLevel(state.currentFocusLevel) },
                                        onBuyOneStar = { onBuyBonusStars(1) }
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
                val lvl = position
                holder.bind(
                    level = lvl,
                    isCleared = lvl in completedLevels,
                    isCurrent = lvl == currentFocusLevel,
                    earnedStars = levelStars[lvl] ?: 0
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
            earnedStars: Int
        ) {
            boundLevel = level
            cellView.bind(
                level = level,
                isCleared = isCleared,
                isCurrent = isCurrent,
                earnedStars = earnedStars
            )
        }
    }
}

@Composable
private fun LevelsHeaderBlock(
    state: LevelsHeaderUiState,
    onPlayCurrent: () -> Unit,
    onBuyOneStar: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 2.dp, end = 2.dp, top = 14.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ClayCard(
                topColor = ClayWhite,
                bottomColor = androidx.compose.ui.graphics.Color(0xFFEAF7EE),
                lipColor = androidx.compose.ui.graphics.Color(0xFFB3DCBE),
                cornerRadius = 26.dp,
                lipHeight = 6.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Level ${state.currentFocusLevel}",
                                fontFamily = FredokaFontFamily,
                                fontSize = 28.sp,
                                color = ClayInk
                            )
                            Text(
                                text = "Spot ${state.targetWordCount} hidden words to clear this level.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ClayMutedInk
                            )
                        }

                        Image(
                            painter = painterResource(id = R.drawable.img_clay_hero_levels_1796890319371),
                            contentDescription = "Levels 3D clay staircase",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(98.dp)
                                .shadow(4.dp, RoundedCornerShape(20.dp))
                                .clip(RoundedCornerShape(20.dp))
                                .border(1.5.dp, androidx.compose.ui.graphics.Color.White, RoundedCornerShape(20.dp))
                        )
                    }

                    ClayButton(
                        onClick = onPlayCurrent,
                        topColor = ClayGreenTop,
                        baseColor = ClayGreen,
                        lipColor = ClayGreenLip,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("play_current_level_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = androidx.compose.ui.graphics.Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Play Level ${state.currentFocusLevel}",
                                fontFamily = FredokaFontFamily,
                                fontSize = 17.5.sp,
                                letterSpacing = 0.3.sp,
                                color = androidx.compose.ui.graphics.Color.White
                            )
                        }
                    }

                    if (state.showBuyStarBar) {
                        HorizontalDivider(thickness = 1.dp, color = ClayBorder.copy(alpha = 0.5f))
                        val canAfford = state.coins >= HuntCoinEconomy.COINS_PER_STAR
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MonetizationOn,
                                        contentDescription = "Coins",
                                        tint = ClayYellowLip,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "${state.coins} Coins",
                                        fontFamily = FredokaFontFamily,
                                        fontSize = 15.sp,
                                        color = ClayInk
                                    )
                                }
                                val bonusText = if (state.bonusStarsInBatch > 0) " (+${state.bonusStarsInBatch} bonus)" else ""
                                Text(
                                    text = "${state.starsInBatch}/${LevelSpec.BATCH_UNLOCK_STARS_THRESHOLD} ★ batch unlock$bonusText",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ClayMutedInk
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            ClayButton(
                                onClick = onBuyOneStar,
                                enabled = canAfford,
                                topColor = ClayYellowTop,
                                baseColor = ClayYellow,
                                lipColor = ClayYellowLip,
                                cornerRadius = 16.dp,
                                lipHeight = 4.dp,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("buy_bonus_star_button")
                            ) {
                                Text(
                                    text = "+1 ★ (${HuntCoinEconomy.COINS_PER_STAR})",
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 14.sp,
                                    color = if (canAfford) OnClayYellowContainer else ClayMutedInk
                                )
                            }
                        }
                    }
                }
            }

        SectionKicker(text = "Levels", accentColor = ClayGreen)
    }
}

@Composable
private fun LevelsFooterNote(state: LevelsFooterUiState) {
    val bonusSuffix = if (state.bonusStarsInBatch > 0) " · +${state.bonusStarsInBatch} bonus" else ""
    Text(
        text = "Collect ${LevelSpec.BATCH_UNLOCK_STARS_THRESHOLD} stars in the current ${LevelSpec.BATCH_SIZE} levels to unlock the next ${LevelSpec.BATCH_SIZE} levels (${state.starsInBatch}/${LevelSpec.BATCH_UNLOCK_STARS_THRESHOLD} ★$bonusSuffix).",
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
 * Caches pure GPU Paint/shader styles for the 3 puffy clay button states (Default, Cleared, Current).
 * Zero BlurMaskFilter, zero software Bitmap baking, and zero per-frame allocations during 120Hz flings.
 */
private class LevelCellStyleCache(
    context: Context,
    val fredokaTypeface: Typeface
) {
    private val metrics = context.resources.displayMetrics
    private val density = metrics.density
    private val scaledDensity = metrics.scaledDensity

    val bleedXPx: Float = 2.5f * density
    val bleedTopPx: Float = 1.5f * density
    val bleedBottomPx: Float = 7.5f * density
    val pillCornerPx: Float = 19f * density
    val cellTotalHeightPx: Int = (76f * density).roundToInt()
    val pressTranslatePx: Float = 2.2f * density

    val starRadiusPx: Float = 6.5f * density
    val starTextGapPx: Float = 3f * density
    val rowGapPx: Float = 1f * density

    val starPath: Path = createRoundedStarPath(starRadiusPx, starRadiusPx * 0.48f)

    val starGoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ClayYellowLip.toArgb()
        style = Paint.Style.FILL
    }
    val starWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    val starCountPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(fredokaTypeface, Typeface.BOLD)
        textSize = 12.5f * scaledDensity
        textAlign = Paint.Align.LEFT
    }
    val levelNumberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(fredokaTypeface, Typeface.BOLD)
        textSize = 19f * scaledDensity
        textAlign = Paint.Align.CENTER
    }

    val inkDefaultColor = ClayInk.toArgb()
    val inkClearedColor = OnClayGreenContainer.toArgb()
    val inkCurrentColor = Color.WHITE

    private data class CellDrawStyle(
        val fillPaint: Paint,
        val cushionPaint: Paint,
        val rimPaint: Paint,
        val haloShadowPaint: Paint,
        val coreShadowPaint: Paint
    )

    private var cachedWidth: Int = 0
    private var cachedHeight: Int = 0
    private val styleByState = arrayOfNulls<CellDrawStyle>(LevelCellVisualState.entries.size)

    private val haloRect = RectF()
    private val coreRect = RectF()
    private val pillRect = RectF()
    private val rimRect = RectF()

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
        heightPx: Int
    ) {
        if (widthPx <= 0 || heightPx <= 0) return
        if (widthPx != cachedWidth || heightPx != cachedHeight) {
            cachedWidth = widthPx
            cachedHeight = heightPx
            val left = bleedXPx
            val top = bleedTopPx
            val right = (widthPx - bleedXPx).coerceAtLeast(left + 4f)
            val bottom = (heightPx - bleedBottomPx).coerceAtLeast(top + 4f)
            pillRect.set(left, top, right, bottom)

            val rimWidth = 2.4f * density
            val rimInset = rimWidth * 0.5f
            rimRect.set(left + rimInset, top + rimInset, right - rimInset, bottom - rimInset)

            val haloDy = 4.2f * density
            val haloPad = 1.6f * density
            haloRect.set(left - haloPad, top + haloDy, right + haloPad, bottom + haloDy + 0.8f * density)

            val coreDy = 2.8f * density
            val coreInset = 0.4f * density
            coreRect.set(left + coreInset, top + coreDy, right - coreInset, bottom + coreDy)

            for (i in styleByState.indices) {
                styleByState[i] = null
            }
        }

        val style = styleByState[state.ordinal]
            ?: buildDrawStyle(state, pillRect.top, pillRect.bottom).also {
                styleByState[state.ordinal] = it
            }

        val pillH = pillRect.height()
        val pillW = pillRect.width()
        val r = pillCornerPx.coerceAtMost(minOf(pillW, pillH) * 0.5f)
        val haloR = r + 1.2f * density
        val rimR = (r - 1.2f * density).coerceAtLeast(0f)

        // 1. Two lightweight GPU outer drop-shadow layers (soft halo + tight lip shadow)
        canvas.drawRoundRect(haloRect, haloR, haloR, style.haloShadowPaint)
        canvas.drawRoundRect(coreRect, r, r, style.coreShadowPaint)

        // 2. Vertical gradient pill surface fill
        canvas.drawRoundRect(pillRect, r, r, style.fillPaint)

        // 3. Combined top milky highlight + bottom inner clay cushion
        canvas.drawRoundRect(pillRect, r, r, style.cushionPaint)

        // 4. Unified crisp clay rim gradient stroke
        canvas.drawRoundRect(rimRect, rimR, rimR, style.rimPaint)
    }

    private fun buildDrawStyle(
        state: LevelCellVisualState,
        top: Float,
        bottom: Float
    ): CellDrawStyle {
        val skyTint = Color.rgb(0x91, 0xC0, 0xFF)
        val topFillColor: Int
        val bottomFillColor: Int
        val outerGlowColor: Int
        val outerGlowAlpha: Float
        val bottomShadeColor: Int
        val bottomShadeAlpha: Float
        val topHighlightAlpha: Float

        when (state) {
            LevelCellVisualState.CURRENT -> {
                topFillColor = ClayBlueTop.toArgb()
                bottomFillColor = ClayBlue.toArgb()
                outerGlowColor = ClayBlueLip.toArgb()
                outerGlowAlpha = 0.42f
                bottomShadeColor = ClayBlueLip.toArgb()
                bottomShadeAlpha = 0.65f
                topHighlightAlpha = 0.48f
            }
            LevelCellVisualState.CLEARED -> {
                topFillColor = withAlpha(ClayGreenContainer.toArgb(), 0.96f)
                bottomFillColor = withAlpha(Color.rgb(0xCE, 0xEC, 0xD7), 0.96f)
                outerGlowColor = ClayGreenLip.toArgb()
                outerGlowAlpha = 0.34f
                bottomShadeColor = Color.rgb(0x74, 0xC6, 0x8C)
                bottomShadeAlpha = 0.46f
                topHighlightAlpha = 0.88f
            }
            LevelCellVisualState.DEFAULT -> {
                topFillColor = withAlpha(ClayWhite.toArgb(), 0.97f)
                bottomFillColor = withAlpha(Color.rgb(0xF2, 0xF7, 0xFF), 0.96f)
                outerGlowColor = skyTint
                outerGlowAlpha = 0.36f
                bottomShadeColor = skyTint
                bottomShadeAlpha = 0.44f
                topHighlightAlpha = 0.92f
            }
        }

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, top, 0f, bottom, topFillColor, bottomFillColor, Shader.TileMode.CLAMP)
        }
        val cushionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, top, 0f, bottom,
                intArrayOf(
                    withAlpha(Color.WHITE, topHighlightAlpha * 0.54f),
                    withAlpha(Color.WHITE, topHighlightAlpha * 0.12f),
                    Color.TRANSPARENT,
                    Color.TRANSPARENT,
                    withAlpha(bottomShadeColor, bottomShadeAlpha * 0.34f),
                    withAlpha(bottomShadeColor, bottomShadeAlpha * 0.72f)
                ),
                floatArrayOf(0f, 0.20f, 0.38f, 0.72f, 0.90f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.4f * density
            shader = LinearGradient(
                0f, top, 0f, bottom,
                intArrayOf(
                    withAlpha(Color.WHITE, topHighlightAlpha * 0.82f),
                    Color.TRANSPARENT,
                    Color.TRANSPARENT,
                    withAlpha(bottomShadeColor, bottomShadeAlpha * 0.62f)
                ),
                floatArrayOf(0f, 0.34f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        val haloShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(outerGlowColor, outerGlowAlpha * 0.28f)
        }
        val coreShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(outerGlowColor, outerGlowAlpha * 0.52f)
        }

        return CellDrawStyle(fillPaint, cushionPaint, rimPaint, haloShadowPaint, coreShadowPaint)
    }

    private fun withAlpha(argb: Int, alphaFraction: Float): Int {
        val alphaByte = (alphaFraction.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        return (argb and 0x00FFFFFF) or (alphaByte shl 24)
    }

    private fun createRoundedStarPath(outerR: Float, innerR: Float): Path {
        val path = Path()
        val points = 5
        val angleStep = Math.PI / points
        var angle = -Math.PI / 2.0
        for (i in 0 until points * 2) {
            val radius = if (i % 2 == 0) outerR else innerR
            val x = (cos(angle) * radius).toFloat()
            val y = (sin(angle) * radius).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            angle += angleStep
        }
        path.close()
        return path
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
    private var earnedStars: Int = 0
    private var visualState: LevelCellVisualState = LevelCellVisualState.DEFAULT
    private var levelText: String = "1"
    private var starText: String = ""
    private var showStarsRow: Boolean = false

    private val bounceOutInterpolator = OvershootInterpolator(1.5f)

    init {
        isClickable = true
        isFocusable = true
    }

    fun bind(
        level: Int,
        isCleared: Boolean,
        isCurrent: Boolean,
        earnedStars: Int
    ) {
        animate().cancel()
        scaleX = 1f
        scaleY = 1f
        translationY = 0f

        this.level = level
        this.isCleared = isCleared
        this.isCurrent = isCurrent
        this.earnedStars = earnedStars
        this.levelText = level.toString()
        this.showStarsRow = isCleared || earnedStars > 0
        val displayStars = earnedStars.coerceIn(1, 5)
        this.starText = if (showStarsRow) displayStars.toString() else ""
        this.visualState = when {
            isCurrent -> LevelCellVisualState.CURRENT
            isCleared -> LevelCellVisualState.CLEARED
            else -> LevelCellVisualState.DEFAULT
        }
        contentDescription = if (showStarsRow) {
            "Level $level, $displayStars stars"
        } else {
            "Level $level"
        }

        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val exactHeightSpec = MeasureSpec.makeMeasureSpec(styleCache.cellTotalHeightPx, MeasureSpec.EXACTLY)
        super.onMeasure(widthMeasureSpec, exactHeightSpec)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                animate().cancel()
                animate()
                    .scaleX(0.94f)
                    .scaleY(0.94f)
                    .translationY(styleCache.pressTranslatePx)
                    .setDuration(75L)
                    .setInterpolator(null)
                    .start()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                animate().cancel()
                animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .translationY(0f)
                    .setDuration(150L)
                    .setInterpolator(bounceOutInterpolator)
                    .start()
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return

        styleCache.drawCellBackground(canvas, visualState, w, h)

        val pillTop = styleCache.bleedTopPx
        val pillBottom = h - styleCache.bleedBottomPx
        val centerX = w * 0.5f
        val pillCenterY = (pillTop + pillBottom) * 0.5f

        val textColor = when (visualState) {
            LevelCellVisualState.CURRENT -> styleCache.inkCurrentColor
            LevelCellVisualState.CLEARED -> styleCache.inkClearedColor
            LevelCellVisualState.DEFAULT -> styleCache.inkDefaultColor
        }

        val numPaint = styleCache.levelNumberPaint
        numPaint.color = textColor
        val numFm = numPaint.fontMetrics
        val numHeight = numFm.descent - numFm.ascent

        if (!showStarsRow) {
            val baseline = pillCenterY - (numFm.ascent + numFm.descent) * 0.5f
            canvas.drawText(levelText, centerX, baseline, numPaint)
            return
        }

        val sPaint = styleCache.starCountPaint
        sPaint.color = textColor
        val sFm = sPaint.fontMetrics
        val starRowHeight = maxOf(styleCache.starRadiusPx * 2f, sFm.descent - sFm.ascent)
        val totalBlockH = starRowHeight + styleCache.rowGapPx + numHeight
        val blockTop = pillCenterY - totalBlockH * 0.5f

        // Top row: [★] + star count centered horizontally
        val starWidth = styleCache.starRadiusPx * 2f
        val starNumWidth = sPaint.measureText(starText)
        val rowWidth = starWidth + styleCache.starTextGapPx + starNumWidth
        val rowLeft = centerX - rowWidth * 0.5f
        val starCenterX = rowLeft + styleCache.starRadiusPx
        val starCenterY = blockTop + starRowHeight * 0.5f

        val starFill = if (visualState == LevelCellVisualState.CURRENT) {
            styleCache.starWhitePaint
        } else {
            styleCache.starGoldPaint
        }
        canvas.withTranslation(starCenterX, starCenterY) {
            drawPath(styleCache.starPath, starFill)
        }
        val starBaseline = starCenterY - (sFm.ascent + sFm.descent) * 0.5f
        canvas.drawText(
            starText,
            rowLeft + starWidth + styleCache.starTextGapPx,
            starBaseline,
            sPaint
        )

        // Bottom row: level number
        val numTop = blockTop + starRowHeight + styleCache.rowGapPx
        val numBaseline = numTop - numFm.ascent
        canvas.drawText(levelText, centerX, numBaseline, numPaint)
    }
}
