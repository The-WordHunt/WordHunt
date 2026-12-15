package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.engine.HuntTopic
import com.example.domain.engine.HuntTopicsCatalog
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
fun TopicsScreen(
    customLevel: Int,
    loadingState: LoadingUiState,
    onBack: () -> Unit,
    onSelectTopic: (HuntTopic) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }

    val filteredTopics = remember(searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            HuntTopicsCatalog.all
        } else {
            HuntTopicsCatalog.all.filter { topic ->
                topic.title.contains(q, ignoreCase = true) ||
                    topic.subtitle.contains(q, ignoreCase = true) ||
                    topic.category.contains(q, ignoreCase = true)
            }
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
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        HeaderBackButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("topics_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = ClayInk,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            SectionKicker(text = "Explore Topics", accentColor = ClayGreen)
                            Text(
                                text = "Choose a Topic",
                                style = MaterialTheme.typography.headlineMedium,
                                color = ClayInk
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = ClayYellowContainer,
                            border = BorderStroke(1.dp, ClayYellow.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = "LV $customLevel",
                                fontFamily = FredokaFontFamily,
                                fontSize = 13.sp,
                                color = OnClayYellowContainer,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search ${HuntTopicsCatalog.all.size} topics...") },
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
                            focusedBorderColor = ClayBlue,
                            unfocusedBorderColor = ClayBorder,
                            focusedContainerColor = ClayWhite,
                            unfocusedContainerColor = ClayWhite
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("topics_search_input")
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .align(Alignment.CenterHorizontally),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (groupedCategories.isEmpty()) {
                        item {
                            ClayCard(cornerRadius = 22.dp, lipHeight = 4.dp) {
                                Text(
                                    text = "No matching topics found. Try another keyword.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ClayMutedInk,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        }
                    } else {
                        groupedCategories.forEach { (category, topicsInCategory) ->
                            item(key = "header_$category") {
                                val accent = when (topicsInCategory.firstOrNull()?.colorSlot ?: 0) {
                                    1 -> ClayRed
                                    2 -> ClayYellowLip
                                    3 -> ClayGreen
                                    else -> ClayBlue
                                }
                                SectionKicker(
                                    text = category,
                                    accentColor = accent,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                            val rows = topicsInCategory.chunked(2)
                            items(
                                items = rows,
                                key = { pair -> "row_${pair.joinToString("_") { it.id }}" }
                            ) { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    pair.forEach { topic ->
                                        HuntTopicGridCard(
                                            topic = topic,
                                            onClick = { onSelectTopic(topic) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("topic_card_${topic.id}")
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
                                color = ClayBlue,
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
private fun HuntTopicGridCard(
    topic: HuntTopic,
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
