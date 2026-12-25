package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.example.ui.components.NoOverscroll
import com.example.ui.components.SectionKicker
import com.example.ui.components.verticalSpringBounce
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueContainer
import com.example.ui.theme.ClayBlueLip
import com.example.ui.theme.ClayBlueTop
import com.example.ui.theme.ClayCanvas
import com.example.ui.theme.ClayGreen
import com.example.ui.theme.ClayGreenContainer
import com.example.ui.theme.ClayGreenLip
import com.example.ui.theme.ClayGreenTop
import com.example.ui.theme.ClayInk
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
    BackHandler(onBack = onBack)

    val groupedCategories = remember {
        HuntTopicsCatalog.all.groupBy { it.category }.entries.toList()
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HeaderBackButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("topics_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = ClayInk,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        SectionKicker(
                            text = "Explore ${HuntTopicsCatalog.all.size} Topics",
                            accentColor = ClayGreen
                        )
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

                NoOverscroll {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp)
                            .align(Alignment.CenterHorizontally)
                            .verticalSpringBounce(),
                        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 36.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        groupedCategories.forEach { (category, topicsInCategory) ->
                            item(key = "header_$category", contentType = "topic_header") {
                                val accent = when (topicsInCategory.firstOrNull()?.colorSlot ?: 0) {
                                    1 -> ClayRed
                                    2 -> ClayYellowLip
                                    3 -> ClayGreen
                                    else -> ClayBlue
                                }
                                SectionKicker(
                                    text = "$category (${topicsInCategory.size})",
                                    accentColor = accent,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                                )
                            }
                            items(
                                items = topicsInCategory,
                                key = { it.id },
                                contentType = { "topic_card" }
                            ) { topic ->
                                HuntTopicRowCard(
                                    topic = topic,
                                    onClick = { onSelectTopic(topic) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("topic_card_${topic.id}")
                                )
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
private fun HuntTopicRowCard(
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
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ClayThemeBadgeIcon(
                theme = topic.fallbackTheme,
                palette = palette,
                selected = false,
                modifier = Modifier.size(44.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = topic.title,
                    fontFamily = FredokaFontFamily,
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    color = ClayInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = topic.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.onContainerColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = "Open ${topic.title}",
                tint = palette.baseColor,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
