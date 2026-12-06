package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.ChatMessage
import com.example.data.model.UiState
import com.example.voice.VoiceLocale
import com.example.voice.VoiceUiState
import kotlin.math.roundToInt

@Composable
fun VoiceScreen(
    voiceUiState: VoiceUiState,
    messagesState: UiState<List<ChatMessage>>,
    speechRate: Float,
    onSelectLocale: (VoiceLocale) -> Unit,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onSpeakText: (String, String) -> Unit,
    onStopSpeaking: () -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onSendVoicePrompt: (String) -> Unit
) {
    val context = LocalContext.current
    var transcript by remember { mutableStateOf("") }
    var permissionDeniedNote by remember { mutableStateOf<String?>(null) }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedNote = null
            onStartListening()
        } else {
            permissionDeniedNote = "Microphone permission was denied. Enable Microphone in system settings to use speech input."
        }
    }

    LaunchedEffect(voiceUiState.partialTranscript, voiceUiState.finalTranscript) {
        val latest = voiceUiState.finalTranscript.ifBlank { voiceUiState.partialTranscript }
        if (latest.isNotBlank()) {
            transcript = latest
        }
    }

    val orbScale by animateFloatAsState(
        targetValue = if (voiceUiState.isListening) 1f + (voiceUiState.rmsLevel * 0.25f) else 1f,
        animationSpec = tween(150),
        label = "voiceOrbScale"
    )

    val latestAiReply = (messagesState as? UiState.Success)?.data
        ?.lastOrNull { it.role == "model" && it.text.isNotBlank() }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Text(
                text = "Voice AI Studio",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                text = "Tap the microphone whenever you want to speak in English or বাংলা.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            // Locale Selector
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                VoiceLocale.entries.forEach { locale ->
                    FilterChip(
                        selected = voiceUiState.selectedLocale == locale,
                        onClick = { onSelectLocale(locale) },
                        label = { Text("${locale.label} (${locale.tag})") }
                    )
                }
            }

            // Animated Voice Orb
            Box(
                modifier = Modifier
                    .size(164.dp)
                    .scale(orbScale)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary.copy(
                                    alpha = if (voiceUiState.isListening) 0.45f else 0.18f
                                ),
                                MaterialTheme.colorScheme.surfaceContainer
                            )
                        )
                    )
                    .border(
                        width = if (voiceUiState.isListening) 2.5.dp else 1.dp,
                        color = if (voiceUiState.isListening) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                FloatingActionButton(
                    onClick = {
                        if (voiceUiState.isListening) {
                            onStopListening()
                        } else {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                permissionDeniedNote = null
                                onStartListening()
                            } else {
                                micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    },
                    containerColor = if (voiceUiState.isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .size(76.dp)
                        .testTag("voice_studio_mic_button")
                ) {
                    Icon(
                        imageVector = if (voiceUiState.isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = if (voiceUiState.isListening) "Stop listening" else "Start listening",
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            Text(
                text = if (voiceUiState.isListening) "Listening (${voiceUiState.selectedLocale.label})…" else "Tap microphone to speak",
                style = MaterialTheme.typography.titleSmall,
                color = if (voiceUiState.isListening) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )

            val errorText = permissionDeniedNote ?: voiceUiState.voiceError
            if (!errorText.isNullOrBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            // Transcript Editor + Send
            OutlinedTextField(
                value = transcript,
                onValueChange = { transcript = it },
                label = { Text("Recognized Speech Transcript") },
                placeholder = { Text("Your spoken words appear here—edit or send directly to KADIX AI.") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("voice_transcript_input")
            )

            Button(
                onClick = {
                    val clean = transcript.trim()
                    if (clean.isNotEmpty()) {
                        transcript = ""
                        onSendVoicePrompt(clean)
                    }
                },
                enabled = transcript.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("voice_send_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Ask KADIX AI")
            }

            // Audio Playback Controls for Latest AI Response
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Audio Response Controls",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        text = "Speech Rate: ${(speechRate * 10).roundToInt() / 10f}x",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = speechRate,
                        onValueChange = onSpeechRateChange,
                        valueRange = 0.6f..1.6f
                    )

                    if (latestAiReply != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onSpeakText(latestAiReply.id, latestAiReply.text) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.VolumeUp, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(if (voiceUiState.isSpeaking) "Restart Audio" else "Play Last Reply")
                            }
                            if (voiceUiState.isSpeaking) {
                                OutlinedButton(onClick = onStopSpeaking) {
                                    Icon(Icons.Rounded.Stop, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Stop")
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "Send a voice prompt to hear KADIX AI read the response aloud.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
