package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.firebase.MultiplayerConstants
import com.example.data.remote.firebase.MultiplayerPackCatalog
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
import com.example.ui.theme.ClayInk
import com.example.ui.theme.ClayMutedInk
import com.example.ui.theme.ClayRed
import com.example.ui.theme.ClayRedContainer
import com.example.ui.theme.ClayRedLip
import com.example.ui.theme.ClayRedTop
import com.example.ui.theme.ClaySoftTray
import com.example.ui.theme.ClayWhite
import com.example.ui.theme.ClayWhiteLip
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.OnClayBlueContainer
import com.example.ui.theme.OnClayRedContainer

@OptIn(ExperimentalLayoutApi::class)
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
        mutableIntStateOf(
            VsModeConstants.clampCustomClueCount(initialConfig.clueCount)
                .takeIf { it in VsModeConstants.CUSTOM_CLUE_COUNT_PRESETS }
                ?: VsModeConstants.DEFAULT_CUSTOM_CLUES
        )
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

            NoOverscroll {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalSpringBounce(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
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

                    // 1. Word Count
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
                                SectionKicker(text = "Word Count", accentColor = accent)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    VsModeConstants.CUSTOM_WORD_COUNT_PRESETS.forEach { words ->
                                        val selected = selectedWordCount == words
                                        SelectableClayChip(
                                            label = "${formatIntegerUs(words)} words",
                                            selected = selected,
                                            accent = accent,
                                            onClick = { selectedWordCount = words },
                                            testTag = "mp_create_words_$words"
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 2. Clue Count
                    item(key = "create_clue_count") {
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
                                SectionKicker(text = "Clue Count", accentColor = accent)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    VsModeConstants.CUSTOM_CLUE_COUNT_PRESETS.forEach { count ->
                                        val selected = selectedClueCount == count
                                        SelectableClayChip(
                                            label = "$count clues",
                                            selected = selected,
                                            accent = accent,
                                            onClick = { selectedClueCount = count },
                                            testTag = "mp_create_clues_$count"
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 3. Clue Types (multi-select or Mixed)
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
                                SectionKicker(text = "Clue Types", accentColor = accent)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val allTypes = listOf("MIXED") + VsModeConstants.INDIVIDUAL_CLUE_TYPES
                                    allTypes.forEach { code ->
                                        val selected = code in selectedClueTypes
                                        SelectableClayChip(
                                            label = VsModeConstants.formatClueTypeLabel(code),
                                            selected = selected,
                                            accent = accent,
                                            onClick = { toggleClueType(code) },
                                            testTag = "mp_create_type_${code.lowercase()}"
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 4. Topic Pack
                    item(key = "create_topic_pack") {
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
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SectionKicker(text = "Topic", accentColor = accent)
                                MultiplayerPackCatalog.options.forEach { pack ->
                                    val selected = selectedTopicId == pack.packId
                                    Surface(
                                        onClick = { selectedTopicId = pack.packId },
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (selected) accentContainer else ClayWhite,
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) accent else ClayBorder
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("mp_create_topic_${pack.packId}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = pack.title,
                                                    fontFamily = FredokaFontFamily,
                                                    fontSize = 14.5.sp,
                                                    color = ClayInk
                                                )
                                                Text(
                                                    text = pack.subtitle,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = ClayMutedInk
                                                )
                                            }
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CheckCircle,
                                                    contentDescription = "Selected topic",
                                                    tint = accent,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "create_bottom_spacer") {
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }
            }

            // Bottom Create button
            Surface(
                color = ClayWhite,
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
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

@Composable
private fun SelectableClayChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accent else ClayWhite,
        border = BorderStroke(1.dp, if (selected) accent else ClayBorder),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                fontFamily = FredokaFontFamily,
                fontSize = 13.5.sp,
                color = if (selected) Color.White else ClayInk,
                maxLines = 1
            )
        }
    }
}
