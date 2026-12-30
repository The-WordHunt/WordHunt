package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.firebase.MultiplayerConstants
import com.example.data.remote.firebase.MultiplayerPackCatalog
import com.example.data.remote.firebase.MultiplayerPackOption
import com.example.data.remote.firebase.MultiplayerRoomConfig
import com.example.domain.model.VsModeConstants
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.NoOverscroll
import com.example.ui.components.SectionKicker
import com.example.ui.components.formatIntegerUs
import com.example.ui.components.verticalSpringBounce
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueContainer
import com.example.ui.theme.ClayBlueLip
import com.example.ui.theme.ClayBlueTop
import com.example.ui.theme.ClayBorder
import com.example.ui.theme.ClayCanvas
import com.example.ui.theme.ClayGreen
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
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.OnClayBlueContainer
import com.example.ui.theme.OnClayRedContainer
import kotlin.math.roundToInt

private const val ALL_CATEGORIES_KEY = "__ALL__"

@Composable
fun CreateMultiplayerRoomScreen(
    mode: String,
    initialConfig: MultiplayerRoomConfig,
    isBusy: Boolean,
    errorMessage: String?,
    onClearError: () -> Unit,
    onCreateRoom: (
        wordCount: Int,
        clueCount: Int,
        clueTypes: List<String>,
        topicId: String
    ) -> Unit,
    onBack: () -> Unit
) {
    val isTvT = mode == MultiplayerConstants.MODE_TVT_2V2
    val accent = if (isTvT) ClayRed else ClayBlue
    val accentTop = if (isTvT) ClayRedTop else ClayBlueTop
    val accentLip = if (isTvT) ClayRedLip else ClayBlueLip
    val accentContainer = if (isTvT) ClayRedContainer else ClayBlueContainer
    val onAccentContainer = if (isTvT) OnClayRedContainer else OnClayBlueContainer

    var selectedWordCount by remember {
        mutableIntStateOf(
            VsModeConstants.clampCustomWordCount(initialConfig.wordCount)
                .takeIf { it in VsModeConstants.CUSTOM_WORD_COUNT_PRESETS }
                ?: VsModeConstants.DEFAULT_CUSTOM_WORDS
        )
    }
    var selectedClueCount by remember {
        mutableIntStateOf(VsModeConstants.clampCustomClueCount(initialConfig.clueCount))
    }
    var selectedClueTypes by remember {
        mutableStateOf(VsModeConstants.sanitizeClueTypes(initialConfig.clueTypes))
    }
    var selectedTopicId by remember {
        mutableStateOf(
            MultiplayerPackCatalog.options.firstOrNull { it.packId == initialConfig.topicId }?.packId
                ?: MultiplayerPackCatalog.defaultOption.packId
        )
    }
    var topicSearchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(ALL_CATEGORIES_KEY) }

    val selectedTopicOption = remember(selectedTopicId) {
        MultiplayerPackCatalog.options.firstOrNull { it.packId == selectedTopicId }
            ?: MultiplayerPackCatalog.defaultOption
    }

    val filteredTopics = remember(topicSearchQuery, selectedCategory) {
        val q = topicSearchQuery.trim()
        MultiplayerPackCatalog.options.filter { pack ->
            val catOk = selectedCategory == ALL_CATEGORIES_KEY || pack.category == selectedCategory
            val queryOk = q.isEmpty() ||
                pack.title.contains(q, ignoreCase = true) ||
                pack.subtitle.contains(q, ignoreCase = true) ||
                pack.category.contains(q, ignoreCase = true)
            catOk && queryOk
        }
    }
    val topicRows = remember(filteredTopics) { filteredTopics.chunked(2) }

    BackHandler(enabled = !isBusy) { onBack() }

    fun toggleClueType(typeCode: String) {
        selectedClueTypes = if (typeCode == "MIXED") {
            listOf("MIXED")
        } else {
            val withoutMixed = selectedClueTypes.filter { it != "MIXED" }.toMutableList()
            if (typeCode in withoutMixed) {
                withoutMixed.remove(typeCode)
            } else {
                withoutMixed.add(typeCode)
            }
            if (withoutMixed.isEmpty()) listOf("MIXED") else withoutMixed
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ClayCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter)
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ClayCanvas)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    enabled = !isBusy,
                    modifier = Modifier.testTag("mp_create_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = ClayInk
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isTvT) "Create 2v2 Room" else "Create 1v1 Room",
                        fontFamily = FredokaFontFamily,
                        fontSize = 21.sp,
                        color = ClayInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isTvT) {
                            "Auto-starts when all 4 players join"
                        } else {
                            "Auto-starts when opponent accepts"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = ClayMutedInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = accentContainer,
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isTvT) Icons.Rounded.Groups else Icons.Rounded.SportsEsports,
                            contentDescription = null,
                            tint = onAccentContainer,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (isTvT) "2v2" else "1v1",
                            fontFamily = FredokaFontFamily,
                            fontSize = 12.sp,
                            color = onAccentContainer
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
            ) {
                NoOverscroll {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalSpringBounce(),
                        contentPadding = PaddingValues(
                            start = 18.dp,
                            end = 18.dp,
                            top = 8.dp,
                            bottom = 24.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                    if (errorMessage != null) {
                        item(key = "create_error_banner") {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = ClayRedContainer,
                                border = BorderStroke(1.dp, ClayRed.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("mp_create_error_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = errorMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = OnClayRedContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = onClearError) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Dismiss error",
                                            tint = OnClayRedContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 1. Word Count (symmetrical 4 x 3 grid: 500..5000, 6k..15k)
                    item(key = "create_word_count") {
                        ClayCard(
                            topColor = ClayWhite,
                            bottomColor = ClaySoftTray,
                            lipColor = ClayWhiteLip,
                            cornerRadius = 22.dp,
                            lipHeight = 4.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SectionKicker(
                                        text = "Word Count",
                                        accentColor = accent,
                                        modifier = Modifier.weight(1f)
                                    )
                                    SummaryValuePill(
                                        text = "${formatIntegerUs(selectedWordCount)} words",
                                        containerColor = accentContainer,
                                        contentColor = onAccentContainer,
                                        borderColor = accent.copy(alpha = 0.35f)
                                    )
                                }
                                val wordRows = VsModeConstants.CUSTOM_WORD_COUNT_PRESETS.chunked(4)
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    wordRows.forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            rowItems.forEach { words ->
                                                SelectableClayChip(
                                                    label = VsModeConstants.formatWordCountChipLabel(words),
                                                    selected = selectedWordCount == words,
                                                    accent = accent,
                                                    onClick = { selectedWordCount = words },
                                                    testTag = "mp_create_words_$words",
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2. Clue Count (tactile detent slider + ±1 steppers, range 4..30)
                    item(key = "create_clue_count") {
                        ClueCountSliderCard(
                            value = selectedClueCount,
                            minValue = VsModeConstants.MIN_CUSTOM_CLUES,
                            maxValue = VsModeConstants.MAX_CUSTOM_CLUES,
                            accent = accent,
                            accentContainer = accentContainer,
                            onAccentContainer = onAccentContainer,
                            onValueChange = { next ->
                                selectedClueCount = VsModeConstants.clampCustomClueCount(next)
                            }
                        )
                    }

                    // 3. Clue Types (8 chips in crisp symmetrical 2 x 4 grid)
                    item(key = "create_clue_types") {
                        ClayCard(
                            topColor = ClayWhite,
                            bottomColor = ClaySoftTray,
                            lipColor = ClayWhiteLip,
                            cornerRadius = 22.dp,
                            lipHeight = 4.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val badgeText = if ("MIXED" in selectedClueTypes) {
                                    "Mixed"
                                } else {
                                    "${selectedClueTypes.size} selected"
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SectionKicker(
                                        text = "Clue Types",
                                        accentColor = accent,
                                        modifier = Modifier.weight(1f)
                                    )
                                    SummaryValuePill(
                                        text = badgeText,
                                        containerColor = accentContainer,
                                        contentColor = onAccentContainer,
                                        borderColor = accent.copy(alpha = 0.35f)
                                    )
                                }
                                val typeRows = (listOf("MIXED") + VsModeConstants.INDIVIDUAL_CLUE_TYPES)
                                    .chunked(2)
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    typeRows.forEach { pair ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            pair.forEach { code ->
                                                SelectableClayChip(
                                                    label = VsModeConstants.formatClueTypeLabel(code),
                                                    selected = code in selectedClueTypes,
                                                    accent = accent,
                                                    onClick = { toggleClueType(code) },
                                                    testTag = "mp_create_type_${code.lowercase()}",
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            if (pair.size == 1) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 4. Topics header, search & category filters (all 50 Hunt tab topics)
                    item(key = "create_topic_header") {
                        ClayCard(
                            topColor = ClayWhite,
                            bottomColor = ClaySoftTray,
                            lipColor = ClayWhiteLip,
                            cornerRadius = 22.dp,
                            lipHeight = 4.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SectionKicker(
                                        text = "Topic (${MultiplayerPackCatalog.options.size})",
                                        accentColor = accent
                                    )
                                    Spacer(modifier = Modifier.weight(1f))
                                    SummaryValuePill(
                                        text = selectedTopicOption.title,
                                        containerColor = accentContainer,
                                        contentColor = onAccentContainer,
                                        borderColor = accent.copy(alpha = 0.35f)
                                    )
                                }

                                OutlinedTextField(
                                    value = topicSearchQuery,
                                    onValueChange = { topicSearchQuery = it },
                                    singleLine = true,
                                    placeholder = {
                                        Text(
                                            text = "Search ${MultiplayerPackCatalog.options.size} Hunt topics…",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ClayMutedInk
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = null,
                                            tint = ClayMutedInk,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    trailingIcon = if (topicSearchQuery.isNotEmpty()) {
                                        {
                                            IconButton(onClick = { topicSearchQuery = "" }) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Clear search",
                                                    tint = ClayMutedInk,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    } else {
                                        null
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = accent,
                                        unfocusedBorderColor = ClayBorder,
                                        focusedContainerColor = ClayWhite,
                                        unfocusedContainerColor = ClayWhite
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("mp_create_topic_search")
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CategoryFilterChip(
                                        label = "All (${MultiplayerPackCatalog.options.size})",
                                        selected = selectedCategory == ALL_CATEGORIES_KEY,
                                        accent = accent,
                                        onClick = { selectedCategory = ALL_CATEGORIES_KEY },
                                        testTag = "mp_create_cat_all"
                                    )
                                    MultiplayerPackCatalog.categories.forEach { cat ->
                                        CategoryFilterChip(
                                            label = cat,
                                            selected = selectedCategory == cat,
                                            accent = accent,
                                            onClick = { selectedCategory = cat },
                                            testTag = "mp_create_cat_${cat.lowercase().replace(Regex("[^a-z0-9]+"), "_")}"
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (topicRows.isEmpty()) {
                        item(key = "create_topic_empty") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = ClayWhite,
                                border = BorderStroke(1.dp, ClayBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No topics match \"$topicSearchQuery\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ClayMutedInk,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 18.dp, horizontal = 14.dp)
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = topicRows,
                            key = { _, pair -> pair.joinToString("_") { it.packId } }
                        ) { _, pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEach { pack ->
                                    TopicGridCard(
                                        pack = pack,
                                        selected = selectedTopicId == pack.packId,
                                        accent = accent,
                                        accentContainer = accentContainer,
                                        onClick = { selectedTopicId = pack.packId },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                        item(key = "create_submit_button") {
                            Spacer(modifier = Modifier.height(6.dp))
                            ClayButton(
                                onClick = {
                                    onCreateRoom(
                                        selectedWordCount,
                                        selectedClueCount,
                                        selectedClueTypes,
                                        selectedTopicId
                                    )
                                },
                                enabled = !isBusy,
                                topColor = accentTop,
                                baseColor = accent,
                                lipColor = accentLip,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("mp_create_submit_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    if (isBusy) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Creating Room…",
                                            fontFamily = FredokaFontFamily,
                                            fontSize = 16.sp,
                                            color = Color.White
                                        )
                                    } else {
                                        Text(
                                            text = if (isTvT) "Create 2v2 Room" else "Create 1v1 Room",
                                            fontFamily = FredokaFontFamily,
                                            fontSize = 16.sp,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryValuePill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Text(
            text = text,
            fontFamily = FredokaFontFamily,
            fontSize = 12.sp,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .widthIn(max = 170.dp)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ClueCountSliderCard(
    value: Int,
    minValue: Int,
    maxValue: Int,
    accent: Color,
    accentContainer: Color,
    onAccentContainer: Color,
    onValueChange: (Int) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val range = (maxValue - minValue).coerceAtLeast(1)
    val fraction = ((value - minValue).toFloat() / range.toFloat()).coerceIn(0f, 1f)
    val tierLabel = when {
        value <= 8 -> "Quick"
        value <= 15 -> "Standard"
        value <= 22 -> "Deep"
        else -> "Marathon"
    }
    val milestones = remember(minValue, maxValue) {
        listOf(4, 10, 15, 20, 25, 30).filter { it in minValue..maxValue }
    }

    fun updateFromFraction(rawFraction: Float) {
        val clamped = rawFraction.coerceIn(0f, 1f)
        val stepped = (minValue + (clamped * range)).roundToInt().coerceIn(minValue, maxValue)
        if (stepped != value) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onValueChange(stepped)
        }
    }

    val thumbRadiusPx = with(LocalDensity.current) { 14.dp.toPx() }

    ClayCard(
        topColor = ClayWhite,
        bottomColor = ClaySoftTray,
        lipColor = ClayWhiteLip,
        cornerRadius = 22.dp,
        lipHeight = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionKicker(
                    text = "Clue Count",
                    accentColor = accent,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = tierLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = ClayMutedInk,
                    modifier = Modifier.padding(end = 8.dp)
                )
                SummaryValuePill(
                    text = "$value clues",
                    containerColor = accentContainer,
                    contentColor = onAccentContainer,
                    borderColor = accent.copy(alpha = 0.35f)
                )
            }

            // Tactile detent slider flanked by circular ±1 steppers
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = {
                        if (value > minValue) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onValueChange(value - 1)
                        }
                    },
                    enabled = value > minValue,
                    shape = CircleShape,
                    color = ClayWhite,
                    border = BorderStroke(1.dp, if (value > minValue) accent.copy(alpha = 0.45f) else ClayBorder),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("mp_create_clues_minus")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = "Decrease clues",
                            tint = if (value > minValue) accent else ClayMutedInk.copy(alpha = 0.45f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .semantics {
                                contentDescription = "Clue count slider, $value clues"
                                progressBarRangeInfo = ProgressBarRangeInfo(
                                    current = value.toFloat(),
                                    range = minValue.toFloat()..maxValue.toFloat(),
                                    steps = (range - 1).coerceAtLeast(0)
                                )
                                setProgress { target ->
                                    val next = target.roundToInt().coerceIn(minValue, maxValue)
                                    onValueChange(next)
                                    true
                                }
                            }
                            .pointerInput(minValue, maxValue) {
                                detectTapGestures { offset ->
                                    val usable = (size.width - thumbRadiusPx * 2f).coerceAtLeast(1f)
                                    updateFromFraction((offset.x - thumbRadiusPx) / usable)
                                }
                            }
                            .pointerInput(minValue, maxValue) {
                                detectHorizontalDragGestures { change, _ ->
                                    change.consume()
                                    val usable = (size.width - thumbRadiusPx * 2f).coerceAtLeast(1f)
                                    updateFromFraction((change.position.x - thumbRadiusPx) / usable)
                                }
                            }
                            .testTag("mp_create_clues_slider")
                    ) {
                        val trackHeight = 14.dp.toPx()
                        val trackTop = (size.height - trackHeight) / 2f
                        val usableWidth = (size.width - thumbRadiusPx * 2f).coerceAtLeast(1f)
                        val startX = thumbRadiusPx
                        val thumbX = startX + usableWidth * fraction
                        val centerY = size.height / 2f

                        // Recessed track background
                        drawRoundRect(
                            color = ClayBorder.copy(alpha = 0.55f),
                            topLeft = Offset(startX - trackHeight / 2f, trackTop),
                            size = Size(usableWidth + trackHeight, trackHeight),
                            cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                        )
                        // Active filled progress bar
                        val fillWidth = (thumbX - startX + trackHeight / 2f).coerceAtLeast(trackHeight)
                        drawRoundRect(
                            color = accent,
                            topLeft = Offset(startX - trackHeight / 2f, trackTop),
                            size = Size(fillWidth, trackHeight),
                            cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                        )

                        // Milestone detent dots along the track
                        milestones.forEach { m ->
                            val mf = (m - minValue).toFloat() / range.toFloat()
                            val mx = startX + usableWidth * mf
                            drawCircle(
                                color = if (mf <= fraction) Color.White.copy(alpha = 0.85f) else ClayWhite.copy(alpha = 0.9f),
                                radius = 2.6.dp.toPx(),
                                center = Offset(mx, centerY)
                            )
                        }

                        // Soft contact shadow under 3D Clay thumb
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.16f),
                            radius = thumbRadiusPx + 1.dp.toPx(),
                            center = Offset(thumbX, centerY + 2.5.dp.toPx())
                        )
                        // Outer white clay puck rim
                        drawCircle(
                            color = ClayWhite,
                            radius = thumbRadiusPx,
                            center = Offset(thumbX, centerY)
                        )
                        drawCircle(
                            color = accent,
                            radius = thumbRadiusPx,
                            center = Offset(thumbX, centerY),
                            style = Stroke(width = 3.dp.toPx())
                        )
                        // Crisp grip lines inside thumb
                        val gripH = 4.5.dp.toPx()
                        for (dx in listOf(-3.2f, 0f, 3.2f)) {
                            val gx = thumbX + dx.dp.toPx()
                            drawLine(
                                color = accent.copy(alpha = 0.7f),
                                start = Offset(gx, centerY - gripH),
                                end = Offset(gx, centerY + gripH),
                                strokeWidth = 1.6.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // Milestone labels underneath slider
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        milestones.forEach { m ->
                            val isActive = value == m
                            Text(
                                text = m.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 10.5.sp,
                                color = if (isActive) accent else ClayMutedInk
                            )
                        }
                    }
                }

                Surface(
                    onClick = {
                        if (value < maxValue) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onValueChange(value + 1)
                        }
                    },
                    enabled = value < maxValue,
                    shape = CircleShape,
                    color = ClayWhite,
                    border = BorderStroke(1.dp, if (value < maxValue) accent.copy(alpha = 0.45f) else ClayBorder),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("mp_create_clues_plus")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Increase clues",
                            tint = if (value < maxValue) accent else ClayMutedInk.copy(alpha = 0.45f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectableClayChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val bg by animateColorAsState(
        targetValue = if (selected) accent else ClayWhite,
        animationSpec = tween(130),
        label = "chip_bg"
    )
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) accent else ClayBorder),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                fontFamily = FredokaFontFamily,
                fontSize = 13.5.sp,
                color = if (selected) Color.White else ClayInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun CategoryFilterChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) accent else ClayWhite,
        border = BorderStroke(1.dp, if (selected) accent else ClayBorder),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                fontFamily = FredokaFontFamily,
                fontSize = 12.5.sp,
                color = if (selected) Color.White else ClayInk,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TopicGridCard(
    pack: MultiplayerPackOption,
    selected: Boolean,
    accent: Color,
    accentContainer: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dotColor = when (pack.colorSlot % 4) {
        0 -> ClayBlue
        1 -> ClayRed
        2 -> ClayYellow
        else -> ClayGreen
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) accentContainer else ClayWhite,
        border = BorderStroke(
            width = if (selected) 1.6.dp else 1.dp,
            color = if (selected) accent else ClayBorder
        ),
        modifier = modifier
            .heightIn(min = 66.dp)
            .testTag("mp_create_topic_${pack.packId}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (selected) accent else dotColor)
                )
                Text(
                    text = pack.title,
                    fontFamily = FredokaFontFamily,
                    fontSize = 13.sp,
                    color = ClayInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Selected topic",
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = pack.subtitle,
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp,
                color = ClayMutedInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
