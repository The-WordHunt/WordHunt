package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.Difficulty
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageSource
import com.example.domain.model.ReadingPreferences
import com.example.domain.model.TargetDisplayMode
import com.example.ui.LoadingUiState
import com.example.ui.components.ReadingSettingsSheet
import com.example.ui.components.TopicSearchSheet

@Composable
fun HomeScreen(
    curatedPassages: List<PassageDocument>,
    recentCachedPassages: List<PassageDocument>,
    preferences: ReadingPreferences,
    loadingState: LoadingUiState,
    onPlayPassage: (PassageDocument) -> Unit,
    onFetchSource: (PassageSource, String?) -> Unit,
    onOpenPasteText: () -> Unit,
    onUpdateFontSize: (Float) -> Unit,
    onUpdateUseSerif: (Boolean) -> Unit,
    onUpdateDifficulty: (Difficulty) -> Unit,
    onUpdateDisplayMode: (TargetDisplayMode) -> Unit
) {
    var showSettingsSheet by remember { mutableStateOf(false) }
    var activeTopicSheetSource by remember { mutableStateOf<PassageSource?>(null) }

    val featuredPassage = remember(curatedPassages) {
        curatedPassages.firstOrNull()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            MinimalMasthead(onOpenSettings = { showSettingsSheet = true })
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 660.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                if (featuredPassage != null) {
                    item {
                        MinimalFeaturedSection(
                            featured = featuredPassage,
                            onPlay = { onPlayPassage(featuredPassage) }
                        )
                    }
                }

                item {
                    MinimalPreferencesBar(
                        preferences = preferences,
                        onDisplayModeChange = onUpdateDisplayMode,
                        onDifficultyChange = onUpdateDifficulty
                    )
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        MinimalSectionLabel(text = "EXPLORE SOURCES")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MinimalSourceTile(
                                title = PassageSource.WIKIPEDIA.label,
                                caption = "Encyclopedia",
                                icon = Icons.Rounded.Public,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("source_card_wikipedia"),
                                onClick = { activeTopicSheetSource = PassageSource.WIKIPEDIA }
                            )
                            MinimalSourceTile(
                                title = PassageSource.LITERATURE.label,
                                caption = "Public Domain",
                                icon = Icons.AutoMirrored.Rounded.MenuBook,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("source_card_literature"),
                                onClick = { activeTopicSheetSource = PassageSource.LITERATURE }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MinimalSourceTile(
                                title = PassageSource.RESEARCH.label,
                                caption = "arXiv Papers",
                                icon = Icons.Rounded.Science,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("source_card_research"),
                                onClick = { activeTopicSheetSource = PassageSource.RESEARCH }
                            )
                            MinimalSourceTile(
                                title = PassageSource.NEWS.label,
                                caption = "Wikinews",
                                icon = Icons.Rounded.Newspaper,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("source_card_news"),
                                onClick = { activeTopicSheetSource = PassageSource.NEWS }
                            )
                        }
                        MinimalPasteActionRow(onClick = onOpenPasteText)
                    }
                }

                if (recentCachedPassages.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            MinimalSectionLabel(text = "RECENTLY FETCHED")
                            Spacer(modifier = Modifier.height(2.dp))
                            recentCachedPassages.take(3).forEachIndexed { idx, doc ->
                                MinimalPassageRow(
                                    document = doc,
                                    onClick = { onPlayPassage(doc) }
                                )
                                if (idx < minOf(recentCachedPassages.size, 3) - 1) {
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    MinimalSectionLabel(text = "CURATED LIBRARY")
                }

                itemsIndexed(curatedPassages, key = { _, doc -> doc.id }) { index, doc ->
                    Column {
                        MinimalPassageRow(
                            document = doc,
                            onClick = { onPlayPassage(doc) }
                        )
                        if (index < curatedPassages.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.navigationBarsPadding().height(12.dp))
                }
            }

            if (loadingState.isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.9f))
                        .clickable(enabled = false) {},
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.5.dp
                        )
                        Text(
                            text = "Fetching ${loadingState.loadingSource?.label ?: "passage"}…",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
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

    activeTopicSheetSource?.let { selectedSource ->
        TopicSearchSheet(
            source = selectedSource,
            onLaunchRandom = {
                activeTopicSheetSource = null
                onFetchSource(selectedSource, null)
            },
            onLaunchTopic = { topic ->
                activeTopicSheetSource = null
                onFetchSource(selectedSource, topic)
            },
            onDismiss = { activeTopicSheetSource = null }
        )
    }
}

@Composable
private fun MinimalMasthead(onOpenSettings: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier
                .size(48.dp)
                .testTag("home_settings_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = stringResource(R.string.label_reading_settings),
                tint = MaterialTheme.colorScheme.onBackground
            )
        }
    }
}

@Composable
private fun MinimalFeaturedSection(
    featured: PassageDocument,
    onPlay: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Image(
            painter = painterResource(id = R.drawable.img_editorial_hero),
            contentDescription = "LexiHunt reading artwork",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(124.dp)
                .clip(RoundedCornerShape(14.dp))
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "FEATURED PASSAGE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = featured.title,
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = androidx.compose.ui.unit.TextUnit(28f, androidx.compose.ui.unit.TextUnitType.Sp),
                    lineHeight = androidx.compose.ui.unit.TextUnit(34f, androidx.compose.ui.unit.TextUnitType.Sp)
                ),
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "${featured.subtitle} · ${featured.wordCount} words",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Button(
            onClick = onPlay,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary
            ),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
            modifier = Modifier
                .height(48.dp)
                .testTag("play_featured_button")
        ) {
            Text(
                text = "Start Reading",
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun MinimalPreferencesBar(
    preferences: ReadingPreferences,
    onDisplayModeChange: (TargetDisplayMode) -> Unit,
    onDifficultyChange: (Difficulty) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MinimalSectionLabel(text = "PUZZLE STYLE")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TargetDisplayMode.entries.forEach { mode ->
                val selected = preferences.displayMode == mode
                MinimalSegmentedPill(
                    label = when (mode) {
                        TargetDisplayMode.DIRECT -> "Words"
                        TargetDisplayMode.BLANKS -> "Blanks"
                        TargetDisplayMode.CLUES -> "Clues"
                    },
                    selected = selected,
                    onClick = { onDisplayModeChange(mode) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_mode_${mode.name.lowercase()}")
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Difficulty.entries.forEach { diff ->
                val selected = preferences.difficulty == diff
                MinimalSegmentedPill(
                    label = "${diff.label} · ${diff.targetCount}",
                    selected = selected,
                    onClick = { onDifficultyChange(diff) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_diff_${diff.name.lowercase()}")
                )
            }
        }
    }
}

@Composable
private fun MinimalSegmentedPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier.height(40.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MinimalSourceTile(
    title: String,
    caption: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MinimalPasteActionRow(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("paste_text_button")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ContentPaste,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.action_paste_text),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Play with your own article or notes",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun MinimalPassageRow(
    document: PassageDocument,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 4.dp)
            .testTag("passage_card_${document.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "${document.source.badge.uppercase()} · ${document.wordCount} WORDS",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = document.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = document.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = "Open ${document.title}",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun MinimalSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.Bold
    )
}
