package com.example.ui.components

import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.AudioEngine
import com.example.ui.theme.*

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PianoKeyboardView(
    onNoteOn: (Int, Float) -> Unit,
    onNoteOff: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var baseOctave by remember { mutableIntStateOf(4) } // C4 = MIDI 60
    var activeWaveform by remember { mutableIntStateOf(1) } // Sawtooth default
    var attackMs by remember { mutableFloatStateOf(15f) }
    var decayMs by remember { mutableFloatStateOf(200f) }
    var sustainLevel by remember { mutableFloatStateOf(0.70f) }
    var releaseMs by remember { mutableFloatStateOf(350f) }
    var cutoffHz by remember { mutableFloatStateOf(5000f) }

    val activeNotes = remember { mutableStateMapOf<Int, Boolean>() }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("piano_keyboard_view"),
        colors = CardDefaults.cardColors(containerColor = StudioSurface),
        shape = RoundedCornerShape(12.dp),
        border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(StudioCardBorder))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Synthesizer Header and Waveform Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.GraphicEq, contentDescription = null, tint = MusicCyan, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "8-VOICE POLYSYNTH",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MusicCyan
                    )
                }

                // Waveform Selector Chips
                val waveforms = listOf("SINE", "SAW", "SQR", "TRI")
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    waveforms.forEachIndexed { idx, name ->
                        FilterChip(
                            selected = activeWaveform == idx,
                            onClick = {
                                activeWaveform = idx
                                AudioEngine.setSynthWaveform(idx)
                            },
                            label = { Text(name, fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MusicCyan,
                                selectedLabelColor = StudioBackground,
                                containerColor = StudioSurfaceVariant,
                                labelColor = StudioTextSecondary
                            ),
                            modifier = Modifier.height(30.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // ADSR & Filter Controls Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioSurfaceVariant, RoundedCornerShape(8.dp))
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Octave Shift Buttons
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = { if (baseOctave > 1) baseOctave-- },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioSurface),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Text("-", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = "OCT C$baseOctave",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = StudioTextPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    Button(
                        onClick = { if (baseOctave < 7) baseOctave++ },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioSurface),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Text("+", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Cutoff Slider
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                    Text("Cutoff: ${(cutoffHz / 1000f).toInt()}k", fontSize = 10.sp, color = StudioTextSecondary, modifier = Modifier.width(60.dp))
                    Slider(
                        value = cutoffHz,
                        onValueChange = {
                            cutoffHz = it
                            AudioEngine.setSynthCutoff(it)
                        },
                        valueRange = 200f..14000f,
                        colors = SliderDefaults.colors(thumbColor = MusicCyan, activeTrackColor = MusicCyan),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 2-Octave Touch Keyboard (24 semitones from C to B)
            val baseMidi = baseOctave * 12
            // 14 White keys for 2 octaves
            val whiteKeyOffsets = listOf(0, 2, 4, 5, 7, 9, 11, 12, 14, 16, 17, 19, 21, 23)
            val whiteKeyNames = listOf("C", "D", "E", "F", "G", "A", "B", "C", "D", "E", "F", "G", "A", "B")

            // Black key map: offset from baseMidi and relative position
            val blackKeys = listOf(
                Pair(1, 0),   // C#
                Pair(3, 1),   // D#
                Pair(6, 3),   // F#
                Pair(8, 4),   // G#
                Pair(10, 5),  // A#
                Pair(13, 7),  // C# (octave 2)
                Pair(15, 8),  // D#
                Pair(18, 10), // F#
                Pair(20, 11), // G#
                Pair(22, 12)  // A#
            )

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(125.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, StudioCardBorder, RoundedCornerShape(8.dp))
            ) {
                val totalWidth = maxWidth
                val whiteKeyWidth = totalWidth / 14
                val blackKeyWidth = whiteKeyWidth * 0.65f
                val blackKeyHeight = 78.dp

                // Render White Keys
                Row(modifier = Modifier.fillMaxSize()) {
                    whiteKeyOffsets.forEachIndexed { idx, offset ->
                        val noteNumber = baseMidi + offset
                        val isPressed = activeNotes[noteNumber] == true

                        Box(
                            modifier = Modifier
                                .width(whiteKeyWidth)
                                .fillMaxHeight()
                                .border(0.5.dp, Color(0xFF20222A))
                                .background(if (isPressed) PianoKeyActive else PianoWhiteKey)
                                .pointerInteropFilter { event ->
                                    when (event.action) {
                                        MotionEvent.ACTION_DOWN -> {
                                            activeNotes[noteNumber] = true
                                            onNoteOn(noteNumber, 0.9f)
                                            true
                                        }
                                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                            activeNotes[noteNumber] = false
                                            onNoteOff(noteNumber)
                                            true
                                        }
                                        else -> false
                                    }
                                },
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Text(
                                text = whiteKeyNames[idx],
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isPressed) StudioBackground else Color(0xFF333333),
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                        }
                    }
                }

                // Render Black Keys
                blackKeys.forEach { (offset, whiteIndex) ->
                    val noteNumber = baseMidi + offset
                    val isPressed = activeNotes[noteNumber] == true
                    val leftOffset = whiteKeyWidth * (whiteIndex + 1) - (blackKeyWidth * 0.5f)

                    Box(
                        modifier = Modifier
                            .offset(x = leftOffset)
                            .width(blackKeyWidth)
                            .height(blackKeyHeight)
                            .clip(RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
                            .background(if (isPressed) PianoKeyActive else PianoBlackKey)
                            .border(1.dp, Color(0xFF101216), RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
                            .pointerInteropFilter { event ->
                                when (event.action) {
                                    MotionEvent.ACTION_DOWN -> {
                                        activeNotes[noteNumber] = true
                                        onNoteOn(noteNumber, 0.95f)
                                        true
                                    }
                                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                        activeNotes[noteNumber] = false
                                        onNoteOff(noteNumber)
                                        true
                                    }
                                    else -> false
                                }
                            }
                    )
                }
            }
        }
    }
}
