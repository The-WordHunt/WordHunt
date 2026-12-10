package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.engine.TextCleaner
import com.example.ui.components.EditorialDoubleRule
import com.example.ui.components.HeaderBackButton
import com.example.ui.components.SectionKicker
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EditorialInk
import com.example.ui.theme.EditorialNavy
import com.example.ui.theme.FoundEmerald
import com.example.ui.theme.MutedInk
import com.example.ui.theme.NewsprintBackground
import com.example.ui.theme.WarmOutline

@Composable
fun PasteTextScreen(
    onBack: () -> Unit,
    onStartCustomPuzzle: (title: String, rawText: String, onError: (String) -> Unit) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val wordCount = remember(body) { TextCleaner.countWords(body) }

    Scaffold(
        containerColor = NewsprintBackground
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    HeaderBackButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("paste_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = EditorialInk,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        SectionKicker(text = "Reader Submission Desk", accentColor = CrimsonPrimary)
                        Text(
                            text = stringResource(R.string.action_paste_text),
                            style = MaterialTheme.typography.headlineMedium,
                            color = EditorialInk
                        )
                    }
                }
                EditorialDoubleRule()
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Paste any article, chapter, or essay. URLs, markdown links, and bracketed citations are stripped automatically.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedInk
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Headline (optional)") },
                    placeholder = { Text("e.g., Sunday Feature") },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EditorialInk,
                        unfocusedBorderColor = WarmOutline,
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White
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
                    placeholder = { Text("Paste at least 40 words...") },
                    shape = RoundedCornerShape(8.dp),
                    minLines = 10,
                    maxLines = 20,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EditorialInk,
                        unfocusedBorderColor = WarmOutline,
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_body_input")
                )

                Text(
                    text = if (wordCount < 40) "$wordCount / 40 words minimum" else "$wordCount words · Ready for Hunt",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (wordCount >= 40) FoundEmerald else MutedInk
                )

                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = CrimsonPrimary
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = {
                        onStartCustomPuzzle(title, body) { msg ->
                            errorMsg = msg
                        }
                    },
                    enabled = wordCount >= 40,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EditorialInk,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("start_custom_puzzle_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_start_puzzle).uppercase(),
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
    }
}
