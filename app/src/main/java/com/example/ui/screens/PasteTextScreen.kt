package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.engine.HuntDifficultyCatalog
import com.example.domain.engine.TextCleaner
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.HeaderBackButton
import com.example.ui.components.NoOverscroll
import com.example.ui.components.SectionKicker
import com.example.ui.components.verticalSpringBounce
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueLip
import com.example.ui.theme.ClayBlueTop
import com.example.ui.theme.ClayBorder
import com.example.ui.theme.ClayCanvas
import com.example.ui.theme.ClayGreen
import com.example.ui.theme.ClayInk
import com.example.ui.theme.ClayMutedInk
import com.example.ui.theme.ClayRed
import com.example.ui.theme.ClayWhite

@Composable
fun PasteTextScreen(
    customLevel: Int = 0,
    onBack: () -> Unit,
    onStartCustomPuzzle: (title: String, rawText: String, onError: (String) -> Unit) -> Unit
) {
    BackHandler(onBack = onBack)

    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val safeLevel = HuntDifficultyCatalog.clampLevel(customLevel)
    val minWords = remember(safeLevel) { HuntDifficultyCatalog.minCustomWordsFor(safeLevel) }
    var wordCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(body) {
        if (body.isBlank()) {
            wordCount = 0
            return@LaunchedEffect
        }
        delay(90L)
        wordCount = withContext(Dispatchers.Default) {
            TextCleaner.countWords(body)
        }
    }

    Scaffold(
        containerColor = ClayCanvas
    ) { innerPadding ->
        NoOverscroll {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = innerPadding.calculateBottomPadding())
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalSpringBounce()
                    .verticalScroll(rememberScrollState())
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
                    modifier = Modifier.testTag("paste_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = ClayInk,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    SectionKicker(text = "LV $safeLevel · Playground (0 Coins)", accentColor = ClayBlue)
                    Text(
                        text = stringResource(R.string.action_paste_text),
                        style = MaterialTheme.typography.headlineMedium,
                        color = ClayInk
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ClayCard(
                    cornerRadius = 24.dp,
                    lipHeight = 5.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_clay_paste_note_1796890319155),
                                contentDescription = "Custom passage clay icon",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(16.dp))
                            )
                            Text(
                                text = "Paste any article, chapter, or essay. URLs, markdown links, and citations are cleaned automatically.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ClayMutedInk,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Headline (optional)") },
                            placeholder = { Text("e.g., Sunday Feature") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ClayBlue,
                                unfocusedBorderColor = ClayBorder,
                                focusedContainerColor = ClayWhite,
                                unfocusedContainerColor = ClayWhite
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_title_input")
                        )

                        OutlinedTextField(
                            value = body,
                            onValueChange = {
                                body = it
                                errorMsg = null
                            },
                            label = { Text("Passage Text") },
                            placeholder = { Text("Paste at least $minWords words...") },
                            shape = RoundedCornerShape(16.dp),
                            minLines = 10,
                            maxLines = 20,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ClayBlue,
                                unfocusedBorderColor = ClayBorder,
                                focusedContainerColor = ClayWhite,
                                unfocusedContainerColor = ClayWhite
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_body_input")
                        )

                        Text(
                            text = if (wordCount < minWords) {
                                "$wordCount / $minWords words minimum (LV $safeLevel)"
                            } else {
                                "$wordCount words · Ready for Hunt (Playground · 0 Coins)"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (wordCount >= minWords) ClayGreen else ClayMutedInk
                        )

                        if (errorMsg != null) {
                            Text(
                                text = errorMsg.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = ClayRed
                            )
                        }

                        ClayButton(
                            onClick = {
                                onStartCustomPuzzle(title, body) { msg ->
                                    errorMsg = msg
                                }
                            },
                            enabled = wordCount >= minWords,
                            topColor = ClayBlueTop,
                            baseColor = ClayBlue,
                            lipColor = ClayBlueLip,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("start_custom_puzzle_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.action_start_puzzle).uppercase(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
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
