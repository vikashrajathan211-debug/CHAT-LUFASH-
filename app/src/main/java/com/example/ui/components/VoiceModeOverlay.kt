package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalLufashColors
import com.example.voice.VoiceUiState

/**
 * Subtle animated sound-wave bars displayed while the expressive Indian female voice is active.
 */
@Composable
fun VoiceSoundWaveIndicator(
    isActive: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    barCount: Int = 5,
    maxHeight: Dp = 18.dp,
    barWidth: Dp = 3.dp
) {
    val transition = rememberInfiniteTransition(label = "voice_wave")
    val heights = List(barCount) { index ->
        val animated by transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = 420 + (index % 3) * 140,
                    delayMillis = index * 70,
                    easing = FastOutSlowInEasing
                ),
                repeatMode = RepeatMode.Reverse
            ),
            label = "wave_bar_$index"
        )
        if (isActive) animated else 0.25f
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        heights.forEach { fraction ->
            Box(
                modifier = Modifier
                    .width(barWidth)
                    .height(maxHeight * fraction)
                    .clip(RoundedCornerShape(50))
                    .background(color)
            )
        }
    }
}

@Composable
fun VoiceModeOverlay(
    voiceState: VoiceUiState,
    isAiThinking: Boolean,
    latestAssistantReply: String,
    hasMicPermission: Boolean,
    onRequestPermission: () -> Unit,
    onToggleListen: () -> Unit,
    onStopPlayback: () -> Unit,
    onDismiss: () -> Unit,
    onPausePlayback: () -> Unit = {},
    onResumePlayback: () -> Unit = {},
    onReplayPlayback: () -> Unit = {}
) {
    val lufashColors = LocalLufashColors.current
    val infiniteTransition = rememberInfiniteTransition(label = "voice_orb")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val statusText = when {
        !hasMicPermission -> stringResource(R.string.voice_permission_needed)
        !voiceState.isRecognitionAvailable -> stringResource(R.string.voice_unavailable)
        voiceState.isListening -> stringResource(R.string.voice_listening)
        voiceState.isSynthesizing -> "Preparing expressive female voice…"
        voiceState.isPaused -> "Playback paused"
        voiceState.isSpeaking -> stringResource(R.string.voice_speaking)
        isAiThinking -> stringResource(R.string.voice_thinking)
        else -> stringResource(R.string.voice_tap_to_speak)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0C))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp)
    ) {
        // Top header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LufashLogo(size = 28.dp, showBorder = true)
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.voice_mode_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(0xFFECECEC)
                )
            }
            Surface(
                color = Color(0xFF18181B),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, lufashColors.border)
            ) {
                Text(
                    text = "${voiceState.activeLanguageCode} · ${voiceState.activeEmotion.displayLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFD4D4D8),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        // Center pulsing orb + waveform + live transcript
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val activeScale = when {
                voiceState.isListening -> 0.95f + voiceState.amplitude * 0.35f
                voiceState.isSpeaking || voiceState.isSynthesizing || isAiThinking -> pulse
                else -> 0.94f
            }

            Box(
                modifier = Modifier.size(220.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val baseRadius = (size.minDimension / 2f) * 0.72f * activeScale
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(
                                    alpha = if (voiceState.isListening || voiceState.isSpeaking || voiceState.isSynthesizing) 0.26f else 0.10f
                                ),
                                Color.Transparent
                            )
                        ),
                        radius = baseRadius * 1.45f
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFFFFFF),
                                Color(0xFFD4D4D8),
                                Color(0xFF52525B)
                            )
                        ),
                        radius = baseRadius * 0.85f
                    )
                }
                if (voiceState.isSynthesizing) {
                    CircularProgressIndicator(
                        color = Color(0xFF0D0D0D),
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(32.dp)
                    )
                } else if (voiceState.isSpeaking) {
                    VoiceSoundWaveIndicator(
                        isActive = true,
                        color = Color(0xFF0D0D0D),
                        barCount = 5,
                        maxHeight = 32.dp,
                        barWidth = 4.dp
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = statusText,
                style = MaterialTheme.typography.titleMedium,
                color = Color(0xFFECECEC),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = voiceState.engineLabel,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF71717A),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(14.dp))

            val transcript = when {
                voiceState.partialTranscript.isNotBlank() -> voiceState.partialTranscript
                voiceState.error != null -> voiceState.error
                (voiceState.isSpeaking || voiceState.isSynthesizing) && latestAssistantReply.isNotBlank() -> latestAssistantReply
                else -> ""
            }
            if (transcript.isNotBlank()) {
                Text(
                    text = transcript,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (voiceState.error != null) MaterialTheme.colorScheme.error else Color(0xFFA1A1AA),
                    textAlign = TextAlign.Center,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }

            if (!hasMicPermission) {
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = onRequestPermission,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF0D0D0D)
                    ),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.testTag("voice_grant_permission_button")
                ) {
                    Text(stringResource(R.string.voice_grant_permission))
                }
            }
        }

        // Bottom controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Primary mic toggle
            IconButton(
                onClick = {
                    if (!hasMicPermission) onRequestPermission() else onToggleListen()
                },
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(if (voiceState.isListening) Color.White else Color(0xFF27272A))
                    .border(1.dp, lufashColors.borderStrong, CircleShape)
                    .testTag("voice_toggle_mic_button")
            ) {
                Icon(
                    imageVector = if (voiceState.isListening) Icons.Outlined.Mic else Icons.Outlined.MicOff,
                    contentDescription = if (voiceState.isListening) "Stop listening" else "Start listening",
                    tint = if (voiceState.isListening) Color(0xFF0D0D0D) else Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }

            // Pause/Resume + Stop when active
            if (voiceState.isSpeaking || voiceState.isPaused || voiceState.isSynthesizing) {
                if (!voiceState.isSynthesizing) {
                    IconButton(
                        onClick = {
                            if (voiceState.isPaused) onResumePlayback() else onPausePlayback()
                        },
                        modifier = Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF27272A))
                            .border(1.dp, lufashColors.borderStrong, CircleShape)
                            .testTag("voice_pause_resume_button")
                    ) {
                        Icon(
                            imageVector = if (voiceState.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = if (voiceState.isPaused) "Resume playback" else "Pause playback",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onStopPlayback,
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF3F3F46))
                        .testTag("voice_stop_playback_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = stringResource(R.string.voice_stop_playback),
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            } else if (voiceState.canReplay) {
                IconButton(
                    onClick = onReplayPlayback,
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF27272A))
                        .border(1.dp, lufashColors.borderStrong, CircleShape)
                        .testTag("voice_replay_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Replay,
                        contentDescription = "Replay last response",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            // Close Voice Mode
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFEF4444).copy(alpha = 0.2f))
                    .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.4f), CircleShape)
                    .testTag("voice_close_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.cd_close),
                    tint = Color(0xFFFCA5A5),
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}
