package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.AudioDeviceStatus
import com.example.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun TransportBar(
    audioDeviceStatus: AudioDeviceStatus,
    midiDeviceStatus: String,
    isPlaying: Boolean,
    isRecording: Boolean,
    onTogglePlay: () -> Unit,
    onToggleRecord: () -> Unit,
    onLaunchLiveFloat: () -> Unit,
    onExportWav: () -> Unit,
    modifier: Modifier = Modifier
) {
    var bpm by remember { mutableIntStateOf(120) }
    var metronomeOn by remember { mutableStateOf(false) }
    var recordSeconds by remember { mutableIntStateOf(0) }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordSeconds = 0
            while (true) {
                delay(1000)
                recordSeconds++
            }
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("transport_bar"),
        colors = CardDefaults.cardColors(containerColor = StudioSurface),
        shape = RoundedCornerShape(12.dp),
        border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(StudioCardBorder))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            // Audio Hardware Telemetry & Status Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioSurfaceVariant, RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // USB Soundcard Status
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (audioDeviceStatus.isUsbSoundcard) VuGreen else VocalAmber)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = audioDeviceStatus.deviceName,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = StudioTextPrimary
                    )
                }

                // Sample Rate & Buffer Latency
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${audioDeviceStatus.sampleRate} Hz  |  ${audioDeviceStatus.estimatedLatencyMs} ms (${audioDeviceStatus.bufferSizeFrames} f)",
                        fontSize = 10.sp,
                        color = MusicCyan,
                        fontWeight = FontWeight.Medium
                    )
                }

                // MIDI Status
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Piano, contentDescription = null, tint = StudioTextMuted, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (midiDeviceStatus.contains("Connected")) "MIDI: ON" else "MIDI: VIRTUAL",
                        fontSize = 10.sp,
                        color = if (midiDeviceStatus.contains("Connected")) VuGreen else StudioTextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Transport Controls Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // BPM & Metronome
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { if (bpm > 40) bpm-- },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Text("-", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = StudioTextSecondary)
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "$bpm",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = StudioTextPrimary
                        )
                        Text(text = "BPM", fontSize = 9.sp, color = StudioTextMuted)
                    }

                    IconButton(
                        onClick = { if (bpm < 240) bpm++ },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Text("+", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = StudioTextSecondary)
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    IconButton(
                        onClick = { metronomeOn = !metronomeOn },
                        modifier = Modifier
                            .size(36.dp)
                            .background(if (metronomeOn) MusicCyan.copy(0.2f) else Color.Transparent, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccessTime,
                            contentDescription = "Metronome",
                            tint = if (metronomeOn) MusicCyan else StudioTextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Play / Stop Button & Record Button
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    // Play/Stop Engine Button
                    Button(
                        onClick = onTogglePlay,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isPlaying) StudioSurfaceVariant else VuGreen
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(42.dp)
                            .testTag("transport_play_btn")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = if (isPlaying) VuGreen else StudioBackground,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isPlaying) "RUNNING" else "START",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isPlaying) StudioTextPrimary else StudioBackground
                        )
                    }

                    // Record Button with Timer
                    Button(
                        onClick = onToggleRecord,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isRecording) MasterRedDark else MasterRed
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(42.dp)
                            .testTag("transport_record_btn")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isRecording) {
                                val min = recordSeconds / 60
                                val sec = recordSeconds % 60
                                String.format("REC %02d:%02d", min, sec)
                            } else "REC WAV",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                // Live Float Mode Button & Export
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = onLaunchLiveFloat,
                        colors = ButtonDefaults.buttonColors(containerColor = VocalAmber),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(42.dp)
                            .testTag("live_float_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PictureInPicture,
                            contentDescription = null,
                            tint = StudioBackground,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "LIVE FLOAT",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = StudioBackground
                        )
                    }

                    IconButton(
                        onClick = onExportWav,
                        modifier = Modifier
                            .size(42.dp)
                            .background(StudioSurfaceVariant, RoundedCornerShape(8.dp))
                    ) {
                        Icon(
                            imageVector = Icons.Default.FileDownload,
                            contentDescription = "Export WAV",
                            tint = StudioTextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
