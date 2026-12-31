package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.data.remote.firebase.UsernameTakenException
import com.example.domain.engine.CloudSyncMerger
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayCard
import com.example.ui.components.EditorialDoubleRule
import com.example.ui.components.HeaderBackButton
import com.example.ui.components.NoOverscroll
import com.example.ui.components.SectionKicker
import com.example.ui.components.verticalSpringBounce
import com.example.ui.theme.ClayBlue
import com.example.ui.theme.ClayBlueContainer
import com.example.ui.theme.ClayBorder
import com.example.ui.theme.ClayCanvas
import com.example.ui.theme.ClayGreen
import com.example.ui.theme.ClayGreenContainer
import com.example.ui.theme.ClayGreenLip
import com.example.ui.theme.ClayGreenTop
import com.example.ui.theme.ClayInk
import com.example.ui.theme.ClayMutedInk
import com.example.ui.theme.ClaySoftTray
import com.example.ui.theme.ClayWhite
import com.example.ui.theme.ClayWhiteLip
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.OnClayBlueContainer
import com.example.ui.theme.OnClayGreenContainer
import com.example.ui.theme.OnClayRedContainer

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UsernameSetupScreen(
    selectedEmail: String,
    selectedDisplayName: String,
    isSwitchingAccount: Boolean,
    onConfirmUsername: (rawUsername: String, onResult: (Result<String>) -> Unit) -> Unit,
    onChangeAccount: () -> Unit,
    onBack: () -> Unit
) {
    var draft by remember(selectedEmail) { mutableStateOf("") }
    var isClaiming by remember { mutableStateOf(false) }
    var feedbackError by remember(selectedEmail) { mutableStateOf<String?>(null) }
    var suggestionSeed by remember(selectedEmail) { mutableIntStateOf(0) }

    val isBusy = isClaiming || isSwitchingAccount
    val normalized = remember(draft) { CloudSyncMerger.normalizeUsername(draft) }
    val isValidFormat = remember(normalized) { CloudSyncMerger.isValidUsername(normalized) }
    val suggestions = remember(selectedDisplayName, selectedEmail, suggestionSeed) {
        CloudSyncMerger.suggestUsernames(
            displayName = selectedDisplayName,
            email = selectedEmail,
            seed = suggestionSeed,
            count = 6
        )
    }

    BackHandler(enabled = !isBusy, onBack = onBack)

    fun submit() {
        if (!isValidFormat || isBusy) return
        isClaiming = true
        feedbackError = null
        onConfirmUsername(normalized) { result ->
            isClaiming = false
            result.onFailure { err ->
                feedbackError = when (err) {
                    is UsernameTakenException -> "@$normalized is already taken. Try one of the suggestions below."
                    else -> err.localizedMessage ?: "Couldn't create account with @$normalized. Try again."
                }
            }
        }
    }

    Scaffold(
        containerColor = ClayCanvas
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .navigationBarsPadding()
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(1f)
                    .background(ClayCanvas)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HeaderBackButton(
                    onClick = { if (!isBusy) onBack() },
                    modifier = Modifier.testTag("username_setup_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.username_setup_back_cd),
                        tint = ClayInk,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Text(
                    text = stringResource(R.string.username_setup_page_title),
                    fontFamily = FredokaFontFamily,
                    fontSize = 23.sp,
                    color = ClayInk,
                    modifier = Modifier.weight(1f)
                )
            }

            EditorialDoubleRule(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .zIndex(1f)
                    .background(ClayCanvas)
                    .padding(horizontal = 18.dp)
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clipToBounds(),
                contentAlignment = Alignment.TopCenter
            ) {
                NoOverscroll {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                            .verticalSpringBounce()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SectionKicker(
                                text = stringResource(R.string.username_setup_page_kicker),
                                accentColor = ClayGreen
                            )
                            Text(
                                text = stringResource(R.string.username_setup_page_heading),
                                fontFamily = FredokaFontFamily,
                                fontSize = 24.sp,
                                color = ClayInk
                            )
                            Text(
                                text = stringResource(R.string.username_setup_page_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = ClayMutedInk
                            )
                        }

                        // Change Account button placed directly ABOVE the username input box
                        ClayCard(
                            topColor = ClayWhite,
                            bottomColor = ClayGreenContainer.copy(alpha = 0.34f),
                            lipColor = ClayGreenLip.copy(alpha = 0.32f),
                            cornerRadius = 26.dp,
                            lipHeight = 6.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("username_setup_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    color = ClaySoftTray,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, ClayBorder.copy(alpha = 0.85f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(ClayBlueContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Email,
                                                contentDescription = null,
                                                tint = OnClayBlueContainer,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = selectedDisplayName.ifBlank {
                                                    stringResource(R.string.username_setup_google_account_fallback)
                                                },
                                                style = MaterialTheme.typography.labelLarge,
                                                color = ClayInk,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (selectedEmail.isNotBlank()) {
                                                Text(
                                                    text = selectedEmail,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = ClayMutedInk,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }

                                Surface(
                                    onClick = { if (!isBusy) onChangeAccount() },
                                    enabled = !isBusy,
                                    color = ClayBlueContainer,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, ClayBlue.copy(alpha = 0.28f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("username_setup_change_account_button")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        if (isSwitchingAccount) {
                                            CircularProgressIndicator(
                                                color = OnClayBlueContainer,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = stringResource(R.string.username_setup_switching_account),
                                                fontFamily = FredokaFontFamily,
                                                fontSize = 14.5.sp,
                                                color = OnClayBlueContainer
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.SwitchAccount,
                                                contentDescription = null,
                                                tint = OnClayBlueContainer,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = stringResource(R.string.username_setup_change_account),
                                                fontFamily = FredokaFontFamily,
                                                fontSize = 14.5.sp,
                                                color = OnClayBlueContainer
                                            )
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = draft,
                                    onValueChange = { input ->
                                        draft = input.lowercase()
                                            .filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }
                                            .take(20)
                                        feedbackError = null
                                    },
                                    enabled = !isBusy,
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.AlternateEmail,
                                            contentDescription = null,
                                            tint = if (isValidFormat) ClayGreen else ClayMutedInk
                                        )
                                    },
                                    trailingIcon = {
                                        if (draft.isNotEmpty() && isValidFormat && feedbackError == null) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Valid username format",
                                                tint = ClayGreen,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    },
                                    label = { Text(stringResource(R.string.username_setup_input_label)) },
                                    placeholder = { Text(stringResource(R.string.username_setup_input_placeholder)) },
                                    singleLine = true,
                                    isError = feedbackError != null,
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.None,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(onDone = { submit() }),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = ClayGreen,
                                        unfocusedBorderColor = ClayBorder
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("username_setup_input")
                                )

                                val helperText = when {
                                    feedbackError != null -> feedbackError!!
                                    draft.isEmpty() -> stringResource(R.string.username_setup_helper_empty)
                                    !isValidFormat -> stringResource(R.string.username_setup_helper_short)
                                    else -> stringResource(R.string.username_setup_helper_ready, normalized)
                                }
                                val helperColor = when {
                                    feedbackError != null -> OnClayRedContainer
                                    isValidFormat -> OnClayGreenContainer
                                    else -> ClayMutedInk
                                }
                                Text(
                                    text = helperText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = helperColor,
                                    modifier = Modifier.testTag("username_setup_helper_text")
                                )

                                ClayButton(
                                    onClick = { submit() },
                                    enabled = isValidFormat && !isBusy,
                                    topColor = ClayGreenTop,
                                    baseColor = ClayGreen,
                                    lipColor = ClayGreenLip,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("username_setup_create_button")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        if (isClaiming) {
                                            CircularProgressIndicator(
                                                color = Color.White,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = stringResource(R.string.username_setup_creating),
                                                fontFamily = FredokaFontFamily,
                                                fontSize = 15.5.sp,
                                                color = Color.White
                                            )
                                        } else {
                                            Text(
                                                text = stringResource(R.string.username_setup_create_button),
                                                fontFamily = FredokaFontFamily,
                                                fontSize = 16.sp,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Local smart suggestions (zero Firestore reads)
                        AnimatedVisibility(visible = suggestions.isNotEmpty()) {
                            ClayCard(
                                topColor = ClayWhite,
                                bottomColor = ClayWhite,
                                lipColor = ClayWhiteLip,
                                cornerRadius = 22.dp,
                                lipHeight = 5.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("username_setup_suggestions_card")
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
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.AutoAwesome,
                                                contentDescription = null,
                                                tint = ClayBlue,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = stringResource(R.string.username_setup_suggestions_title),
                                                fontFamily = FredokaFontFamily,
                                                fontSize = 16.sp,
                                                color = ClayInk
                                            )
                                        }

                                        TextButton(
                                            onClick = { suggestionSeed += 1 },
                                            enabled = !isBusy,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("username_setup_shuffle_suggestions_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = null,
                                                tint = ClayBlue,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = stringResource(R.string.username_setup_shuffle),
                                                fontFamily = FredokaFontFamily,
                                                fontSize = 13.5.sp,
                                                color = ClayBlue
                                            )
                                        }
                                    }

                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        suggestions.forEach { candidate ->
                                            val isSelected = normalized == candidate
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = if (isSelected) ClayGreenContainer else ClaySoftTray,
                                                border = BorderStroke(
                                                    width = if (isSelected) 1.5.dp else 1.dp,
                                                    color = if (isSelected) ClayGreen else ClayBorder
                                                ),
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .clickable(
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = null,
                                                        enabled = !isBusy
                                                    ) {
                                                        draft = candidate
                                                        feedbackError = null
                                                    }
                                                    .testTag("username_suggestion_$candidate")
                                            ) {
                                                Text(
                                                    text = "@$candidate",
                                                    fontFamily = FredokaFontFamily,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                    color = if (isSelected) OnClayGreenContainer else ClayInk,
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Text(
                            text = stringResource(R.string.username_setup_no_account_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = ClayMutedInk,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
            }
        }
    }
}
