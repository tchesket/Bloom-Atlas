package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.ai.BlossomLlmProvider
import com.example.data.ai.BlossomTalkEngine
import com.example.data.ai.BlossomTalkStatus
import com.example.data.ai.BlossomTalkUiState
import com.example.data.ai.OpenAiKeyStatus

private val TalkBackdrop = Color(0xFF1B1315)
private val TalkRoseAccent = Color(0xFFF3B3BC)
private val TalkSoftCream = Color(0xFFFAF1F2)

/**
 * Minimal floating speech bubble and compact input pill anchored over the lower edge of the 3D
 * studio viewport when Talk to Blossom (Alpha) is opted-in via Settings.
 */
@Composable
fun BlossomTalkOverlay(
    talkState: BlossomTalkUiState,
    voiceEnabled: Boolean,
    heartRateBpm: Float,
    arousalWetness: Float,
    onSendMessage: (String) -> Unit,
    onRetry: () -> Unit,
    onDismissBubble: () -> Unit,
    onToggleVoice: () -> Unit,
    onListeningChanged: (Boolean, String) -> Unit,
    onSpeakingChanged: (Boolean) -> Unit,
    onShowNotice: (String) -> Unit,
    modifier: Modifier = Modifier,
    talkLlmProvider: BlossomLlmProvider = BlossomLlmProvider.OPENAI,
    openAiKeyStatus: OpenAiKeyStatus = OpenAiKeyStatus.SAVED
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val keyboard = LocalSoftwareKeyboardController.current

    val micDeniedMsg = stringResource(R.string.talk_blossom_mic_denied)
    val micUnavailableMsg = stringResource(R.string.talk_blossom_mic_unavailable)

    val latestSend by rememberUpdatedState(onSendMessage)
    val latestListening by rememberUpdatedState(onListeningChanged)
    val latestSpeaking by rememberUpdatedState(onSpeakingChanged)
    val latestNotice by rememberUpdatedState(onShowNotice)

    var draftText by remember { mutableStateOf("") }
    var showRecentHistory by remember { mutableStateOf(false) }

    val voiceBridge = remember(context) {
        BlossomVoiceBridge(
            context = context,
            onListeningUpdate = { active, partial -> latestListening(active, partial) },
            onFinalTranscript = { spoken -> latestSend(spoken) },
            onSpeechPlaybackChanged = { speaking -> latestSpeaking(speaking) },
            onNotice = { msg -> latestNotice(msg) }
        )
    }

    DisposableEffect(voiceBridge, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                voiceBridge.pauseAudio()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            voiceBridge.release()
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceBridge.startDictation(micUnavailableMsg)
        } else {
            onShowNotice(micDeniedMsg)
        }
    }

    // Speak Blossom's newest reply when voice output is enabled.
    val latestReplyToken = talkState.actionBatch?.token ?: 0
    LaunchedEffect(latestReplyToken, talkState.latestReply, voiceEnabled) {
        if (!voiceEnabled) {
            voiceBridge.stopSpeaking()
            return@LaunchedEffect
        }
        val reply = talkState.latestReply
        if (talkState.status == BlossomTalkStatus.ShowingReply && !reply.isNullOrBlank()) {
            voiceBridge.speak(
                reply = reply,
                heartRateBpm = heartRateBpm,
                arousalWetness = arousalWetness
            )
        }
    }

    // Stop speaking if bubble is dismissed.
    LaunchedEffect(talkState.isBubbleVisible) {
        if (!talkState.isBubbleVisible) {
            showRecentHistory = false
        }
    }

    val isListening = talkState.status == BlossomTalkStatus.Listening
    val isThinking = talkState.status == BlossomTalkStatus.Thinking
    val keyReady = talkLlmProvider == BlossomLlmProvider.GEMINI || openAiKeyStatus == OpenAiKeyStatus.SAVED
    val canSubmit = (draftText.trim().isNotEmpty() || !keyReady) && !isThinking

    fun missingKeyGuidance(): String = if (openAiKeyStatus == OpenAiKeyStatus.NEEDS_REENTRY) {
        BlossomTalkEngine.KEY_NEEDS_REENTRY_MESSAGE
    } else {
        BlossomTalkEngine.MISSING_KEY_MESSAGE
    }

    fun submitDraft() {
        if (!keyReady) {
            keyboard?.hide()
            onShowNotice(missingKeyGuidance())
            return
        }
        val clean = draftText.trim()
        if (clean.isEmpty() || isThinking) return
        draftText = ""
        keyboard?.hide()
        onSendMessage(clean)
    }

    fun handleMicTap() {
        if (isListening) {
            voiceBridge.stopDictation()
            return
        }
        if (!keyReady) {
            onShowNotice(missingKeyGuidance())
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            voiceBridge.startDictation(micUnavailableMsg)
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AnimatedVisibility(
            visible = talkState.isBubbleVisible,
            enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 3 },
            exit = fadeOut(tween(140)) + slideOutVertically(tween(140)) { it / 3 }
        ) {
            BlossomSpeechBubble(
                talkState = talkState,
                showRecentHistory = showRecentHistory,
                onToggleHistory = { showRecentHistory = !showRecentHistory },
                onRetry = onRetry,
                onDismiss = {
                    voiceBridge.stopSpeaking()
                    onDismissBubble()
                }
            )
        }

        Surface(
            shape = RoundedCornerShape(28.dp),
            color = TalkBackdrop.copy(alpha = 0.86f),
            border = BorderStroke(
                width = 1.dp,
                color = if (isListening) {
                    MaterialTheme.colorScheme.primary
                } else {
                    TalkRoseAccent.copy(alpha = 0.28f)
                }
            ),
            shadowElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("talk_input_pill")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 48dp Mic toggle button
                val micDesc = stringResource(
                    if (isListening) R.string.cd_talk_mic_stop else R.string.cd_talk_mic_start
                )
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = ::handleMicTap)
                        .testTag("talk_mic_button")
                        .semantics { contentDescription = micDesc },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(
                                if (isListening) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                                } else {
                                    Color.White.copy(alpha = 0.08f)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                            contentDescription = null,
                            tint = if (isListening) TalkRoseAccent else TalkSoftCream.copy(alpha = 0.90f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Compact single-line text input or live partial voice transcript
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (isListening) {
                        Text(
                            text = talkState.partialTranscript.ifBlank {
                                stringResource(R.string.talk_blossom_listening)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontStyle = FontStyle.Italic,
                            color = TalkRoseAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        if (draftText.isEmpty()) {
                            Text(
                                text = stringResource(R.string.talk_blossom_placeholder),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TalkSoftCream.copy(alpha = 0.56f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = draftText,
                            onValueChange = { draftText = it.take(240) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = TalkSoftCream),
                            cursorBrush = SolidColor(TalkRoseAccent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { submitDraft() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("talk_input_field")
                        )
                    }
                }

                // 48dp Voice output mute/unmute button
                val voiceDesc = stringResource(
                    if (voiceEnabled) R.string.cd_talk_voice_on else R.string.cd_talk_voice_off
                )
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable {
                            if (voiceEnabled) voiceBridge.stopSpeaking()
                            onToggleVoice()
                        }
                        .testTag("talk_voice_toggle")
                        .semantics { contentDescription = voiceDesc },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (voiceEnabled) {
                            Icons.AutoMirrored.Filled.VolumeUp
                        } else {
                            Icons.AutoMirrored.Filled.VolumeOff
                        },
                        contentDescription = null,
                        tint = if (voiceEnabled) TalkRoseAccent else TalkSoftCream.copy(alpha = 0.45f),
                        modifier = Modifier.size(19.dp)
                    )
                }

                // 48dp Send action button
                val sendDesc = stringResource(R.string.cd_talk_send)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(enabled = canSubmit, onClick = ::submitDraft)
                        .testTag("talk_send_button")
                        .semantics { contentDescription = sendDesc },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(
                                if (canSubmit) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    Color.White.copy(alpha = 0.08f)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            tint = if (canSubmit) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                TalkSoftCream.copy(alpha = 0.36f)
                            },
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BlossomSpeechBubble(
    talkState: BlossomTalkUiState,
    showRecentHistory: Boolean,
    onToggleHistory: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val pulse = rememberInfiniteTransition(label = "blossom_talk_pulse")
    val pulseAlpha by pulse.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(720),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = TalkBackdrop.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, TalkRoseAccent.copy(alpha = 0.34f)),
        shadowElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("talk_speech_bubble")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Blossom",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TalkRoseAccent
                    )
                    if (talkState.isSpeaking) {
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = null,
                            tint = TalkRoseAccent,
                            modifier = Modifier
                                .size(14.dp)
                                .alpha(pulseAlpha)
                        )
                    }
                    val actionBadge = talkState.latestActionsSummary
                    if (!actionBadge.isNullOrBlank() && talkState.status == BlossomTalkStatus.ShowingReply) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = TalkRoseAccent.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = actionBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = TalkRoseAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (talkState.history.size > 2) {
                    val histDesc = stringResource(R.string.cd_talk_history_toggle)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onToggleHistory)
                            .testTag("talk_history_toggle")
                            .semantics { contentDescription = histDesc },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = null,
                            tint = if (showRecentHistory) TalkRoseAccent else TalkSoftCream.copy(alpha = 0.62f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                val dismissDesc = stringResource(R.string.cd_talk_dismiss_bubble)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss)
                        .testTag("talk_dismiss_bubble")
                        .semantics { contentDescription = dismissDesc },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = null,
                        tint = TalkSoftCream.copy(alpha = 0.70f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            when (val status = talkState.status) {
                BlossomTalkStatus.Thinking -> {
                    Text(
                        text = stringResource(R.string.talk_blossom_thinking),
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        color = TalkSoftCream.copy(alpha = 0.85f),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .alpha(pulseAlpha)
                    )
                }

                is BlossomTalkStatus.Error -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = status.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFFC1C1),
                            modifier = Modifier.weight(1f)
                        )
                        if (status.retryable && !talkState.lastUserMessage.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                                border = BorderStroke(1.dp, TalkRoseAccent.copy(alpha = 0.50f)),
                                modifier = Modifier
                                    .clickable(onClick = onRetry)
                                    .testTag("talk_retry_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = null,
                                        tint = TalkSoftCream,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.talk_blossom_retry),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TalkSoftCream
                                    )
                                }
                            }
                        }
                    }
                }

                BlossomTalkStatus.ShowingReply,
                BlossomTalkStatus.Listening,
                BlossomTalkStatus.Idle -> {
                    val reply = talkState.latestReply
                    if (!reply.isNullOrBlank()) {
                        Text(
                            text = reply,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TalkSoftCream,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                }
            }

            if (showRecentHistory && talkState.history.size > 2) {
                HorizontalDivider(
                    color = TalkRoseAccent.copy(alpha = 0.20f),
                    modifier = Modifier.padding(end = 8.dp, top = 2.dp)
                )
                Column(
                    modifier = Modifier.padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    talkState.history.dropLast(1).takeLast(4).forEach { turn ->
                        val prefix = if (turn.role == "user") "You: " else "Blossom: "
                        Text(
                            text = prefix + turn.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (turn.role == "user") {
                                TalkSoftCream.copy(alpha = 0.65f)
                            } else {
                                TalkRoseAccent.copy(alpha = 0.88f)
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
// AI Studio sync refresh 2026-12-22
