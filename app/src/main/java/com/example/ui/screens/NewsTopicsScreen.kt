package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.engine.HuntNewsCatalog
import com.example.domain.engine.HuntNewsTopic
import com.example.ui.LoadingUiState
import com.example.ui.components.ClayCard
import com.example.ui.components.ClayThemeBadgeIcon
import com.example.ui.components.ClayThemePalette
import com.example.ui.components.HeaderBackButton
import com.example.ui.components.SectionKicker
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueContainer
import com.example.ui.theme.ClayBlueLip
import com.example.ui.theme.ClayBlueTop
import com.example.ui.theme.ClayBorder
import com.example.ui.theme.ClayCanvas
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
import com.example.ui.theme.ClayWhite
import com.example.ui.theme.ClayWhiteLip
import com.example.ui.theme.ClayYellow
import com.example.ui.theme.ClayYellowContainer
import com.example.ui.theme.ClayYellowLip
import com.example.ui.theme.ClayYellowTop
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.OnClayBlueContainer
import com.example.ui.theme.OnClayGreenContainer
import com.example.ui.theme.OnClayRedContainer
import com.example.ui.theme.OnClayYellowContainer

@Composable
fun NewsTopicsScreen(
    customLevel: Int,
    loadingState: LoadingUiState,
    isSyncingNewsPacks: Boolean = false,
    onBack: () -> Unit,
    onSelectDeepRead: () -> Unit = {},
    onSelectNewsTopic: (HuntNewsTopic) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    val listState = rememberLazyListState()

    val categories = remember {
        listOf("All") + HuntNewsCatalog.all.map { it.category }.distinct()
    }

    LaunchedEffect(selectedCategory) {
        listState.scrollToItem(0)
    }

    val filteredTopics = remember(searchQuery, selectedCategory) {
        val q = searchQuery.trim()
        HuntNewsCatalog.all.filter { topic ->
            val matchesCategory = selectedCategory == "All" || topic.category == selectedCategory
            val matchesQuery = q.isEmpty() ||
                topic.title.contains(q, ignoreCase = true) ||
                topic.subtitle.contains(q, ignoreCase = true) ||
                topic.category.contains(q, ignoreCase = true) ||
                topic.fallbackKeywords.any { it.contains(q, ignoreCase = true) }
            matchesCategory && matchesQuery
        }
    }

    val groupedCategories = remember(filteredTopics) {
        filteredTopics.groupBy { it.category }.entries.toList()
    }

    Scaffold(
        containerColor = ClayCanvas
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .align(Alignment.CenterHorizontally)
                        .statusBarsPadding()
                        .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        HeaderBackButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("news_topics_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = ClayInk,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            SectionKicker(
                                text = "Live Dispatches · ${HuntNewsCatalog.all.size} Beats",
                                accentColor = ClayRed
                            )
                            Text(
                                text = "Daily News Desk",
                                style = MaterialTheme.typography.headlineMedium,
                                color = ClayInk
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AnimatedVisibility(
                                visible = isSyncingNewsPacks,
                                enter = fadeIn(),
                                exit = fadeOut()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(ClayRedContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        color = ClayRed,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .testTag("news_sync_loader")
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = ClayRedContainer,
                                border = BorderStroke(1.dp, ClayRed.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = "LV $customLevel",
                                    fontFamily = FredokaFontFamily,
                                    fontSize = 13.sp,
                                    color = OnClayRedContainer,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search ${HuntNewsCatalog.all.size} news beats...") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = ClayMutedInk
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear search",
                                        tint = ClayMutedInk
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ClayRed,
                            unfocusedBorderColor = ClayBorder,
                            focusedContainerColor = ClayWhite,
                            unfocusedContainerColor = ClayWhite
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("news_topics_search_input")
                    )

                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(items = categories, key = { it }) { category ->
                            val isSelected = category == selectedCategory
                            val chipSlug = category.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(CircleShape)
                                    .clickable { selectedCategory = category }
                                    .semantics {
                                        role = Role.Button
                                        selected = isSelected
                                    }
                                    .testTag("news_category_chip_$chipSlug"),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isSelected) ClayRedContainer else ClayWhite,
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) ClayRed else ClayBorder
                                    )
                                ) {
                                    Text(
                                        text = category,
                                        fontFamily = FredokaFontFamily,
                                        fontSize = 13.sp,
                                        color = if (isSelected) OnClayRedContainer else ClayInk,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .align(Alignment.CenterHorizontally),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (selectedCategory == "All" && searchQuery.isBlank()) {
                        item(key = "daily_deep_read_hero") {
                            DailyDeepReadHeroCard(
                                onClick = onSelectDeepRead,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp)
                                    .testTag("daily_deep_read_card")
                            )
                        }
                    }

                    if (groupedCategories.isEmpty()) {
                        item {
                            ClayCard(cornerRadius = 22.dp, lipHeight = 4.dp) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "No matching news beats found. Try another keyword or switch back to All beats.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = ClayMutedInk
                                    )
                                    if (selectedCategory != "All" || searchQuery.isNotBlank()) {
                                        TextButton(
                                            onClick = {
                                                selectedCategory = "All"
                                                searchQuery = ""
                                            },
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("news_reset_filters_button")
                                        ) {
                                            Text("Show all ${HuntNewsCatalog.all.size} news beats")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        groupedCategories.forEach { (category, topicsInCategory) ->
                            item(key = "news_header_$category") {
                                val accent = when (topicsInCategory.firstOrNull()?.colorSlot ?: 1) {
                                    1 -> ClayRed
                                    2 -> ClayYellowLip
                                    3 -> ClayGreen
                                    else -> ClayBlue
                                }
                                SectionKicker(
                                    text = "$category (${topicsInCategory.size})",
                                    accentColor = accent,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                            val rows = topicsInCategory.chunked(2)
                            items(
                                items = rows,
                                key = { pair -> "news_row_${pair.joinToString("_") { it.id }}" }
                            ) { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    pair.forEach { newsTopic ->
                                        NewsTopicGridCard(
                                            topic = newsTopic,
                                            onClick = { onSelectNewsTopic(newsTopic) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("news_topic_card_${newsTopic.id}")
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

            if (loadingState.isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ClayCanvas.copy(alpha = 0.88f)),
                    contentAlignment = Alignment.Center
                ) {
                    ClayCard(
                        cornerRadius = 22.dp,
                        lipHeight = 5.dp,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(
                                color = ClayRed,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = loadingState.statusText,
                                style = MaterialTheme.typography.titleSmall,
                                color = ClayInk
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NewsTopicGridCard(
    topic: HuntNewsTopic,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = when (topic.colorSlot % 4) {
        1 -> ClayThemePalette(ClayRedTop, ClayRed, ClayRedLip, ClayRedContainer, OnClayRedContainer)
        2 -> ClayThemePalette(ClayYellowTop, ClayYellow, ClayYellowLip, ClayYellowContainer, OnClayYellowContainer, useDarkTextOnFilled = true)
        3 -> ClayThemePalette(ClayGreenTop, ClayGreen, ClayGreenLip, ClayGreenContainer, OnClayGreenContainer)
        else -> ClayThemePalette(ClayBlueTop, ClayBlue, ClayBlueLip, ClayBlueContainer, OnClayBlueContainer)
    }

    ClayCard(
        topColor = ClayWhite,
        bottomColor = palette.containerColor.copy(alpha = 0.48f),
        lipColor = ClayWhiteLip,
        borderColor = Color.White,
        cornerRadius = 20.dp,
        lipHeight = 4.dp,
        onClick = onClick,
        modifier = modifier.heightIn(min = 104.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                ClayThemeBadgeIcon(
                    theme = topic.fallbackTheme,
                    palette = palette,
                    selected = false,
                    modifier = Modifier.size(36.dp)
                )
                Text(
                    text = topic.title,
                    fontFamily = FredokaFontFamily,
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    color = ClayInk,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = topic.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = palette.onContainerColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DailyDeepReadHeroCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ClayCard(
        topColor = ClayBlueTop,
        bottomColor = ClayBlueContainer.copy(alpha = 0.72f),
        lipColor = ClayBlueLip,
        borderColor = Color.White,
        cornerRadius = 22.dp,
        lipHeight = 5.dp,
        onClick = onClick,
        modifier = modifier.heightIn(min = 104.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ClayBlue,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.AutoStories,
                                contentDescription = stringResource(R.string.daily_deep_read_title),
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        SectionKicker(
                            text = stringResource(R.string.daily_deep_read_kicker),
                            accentColor = ClayBlueLip
                        )
                        Text(
                            text = stringResource(R.string.daily_deep_read_title),
                            fontFamily = FredokaFontFamily,
                            fontSize = 18.sp,
                            color = ClayInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = ClayWhite,
                        border = BorderStroke(1.dp, ClayBlue.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = stringResource(R.string.daily_deep_read_badge),
                            fontFamily = FredokaFontFamily,
                            fontSize = 11.sp,
                            color = OnClayBlueContainer,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = OnClayBlueContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = stringResource(R.string.daily_deep_read_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = OnClayBlueContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
