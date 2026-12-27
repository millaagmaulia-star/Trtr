package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.AudioEngine
import com.example.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun BusMixerConsole(
    vocalPeak: Float,
    vocalRms: Float,
    vocalGrDb: Float,
    musicPeak: Float,
    musicRms: Float,
    autoDuckingDb: Float,
    masterPeakL: Float,
    masterPeakR: Float,
    limiterGr: Float,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("VOCAL BUS", "MUSIC BUS", "MASTER OUT")

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("bus_mixer_console"),
        colors = CardDefaults.cardColors(containerColor = StudioSurface),
        shape = RoundedCornerShape(12.dp),
        border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(StudioCardBorder))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Tab Selector
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = StudioSurfaceVariant,
                contentColor = StudioTextPrimary,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        color = when (selectedTab) {
                            0 -> VocalAmber
                            1 -> MusicCyan
                            else -> MasterRed
                        }
                    )
                },
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .height(44.dp)
            ) {
                tabs.forEachIndexed { index, title ->
                    val color = when (index) {
                        0 -> VocalAmber
                        1 -> MusicCyan
                        else -> MasterRed
                    }
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = {
                            Text(
                                text = title,
                                fontSize = 12.sp,
                                fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal,
                                color = if (selectedTab == index) color else StudioTextSecondary
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            when (selectedTab) {
                0 -> VocalBusView(vocalPeak = vocalPeak, vocalRms = vocalRms, vocalGrDb = vocalGrDb)
                1 -> MusicBusView(musicPeak = musicPeak, musicRms = musicRms, autoDuckingDb = autoDuckingDb)
                2 -> MasterBusView(
                    masterPeakL = masterPeakL,
                    masterPeakR = masterPeakR,
                    limiterGr = limiterGr
                )
            }
        }
    }
}

// ============================================================================
// VOCAL BUS VIEW
// ============================================================================
@Composable
fun VocalBusView(vocalPeak: Float, vocalRms: Float, vocalGrDb: Float) {
    var faderVal by remember { mutableFloatStateOf(0.85f) }
    var isMuted by remember { mutableStateOf(false) }
    var isSolo by remember { mutableStateOf(false) }

    // Gate
    var gateEnabled by remember { mutableStateOf(true) }
    var gateThresh by remember { mutableFloatStateOf(-45f) }

    // 3-Band EQ
    var eqLow by remember { mutableFloatStateOf(1.0f) }
    var eqMid by remember { mutableFloatStateOf(1.5f) }
    var eqHigh by remember { mutableFloatStateOf(2.5f) }

    // Compressor
    var compEnabled by remember { mutableStateOf(true) }
    var compThresh by remember { mutableFloatStateOf(-20f) }
    var compRatio by remember { mutableFloatStateOf(3.0f) }
    var compMakeup by remember { mutableFloatStateOf(2.0f) }

    // Mid-Side Reverb
    var revEnabled by remember { mutableStateOf(true) }
    var revRoom by remember { mutableFloatStateOf(0.70f) }
    var revWet by remember { mutableFloatStateOf(0.35f) }
    var revWidth by remember { mutableFloatStateOf(1.30f) }
    var centerClear by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Strip Header & Fader Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioSurfaceVariant, RoundedCornerShape(8.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VuMeterVertical(
                peak = vocalPeak,
                rms = vocalRms,
                accentColor = VocalAmber,
                modifier = Modifier
                    .width(28.dp)
                    .height(130.dp)
            )

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "VOCAL BUS FADER",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = VocalAmber
                    )
                    Text(
                        text = "${(faderVal * 100).toInt()}%  (${String.format("%.1f", (faderVal - 0.85f) * 20)} dB)",
                        fontSize = 11.sp,
                        color = StudioTextPrimary
                    )
                }

                Slider(
                    value = faderVal,
                    onValueChange = {
                        faderVal = it
                        AudioEngine.setVocalGain(it * 1.2f)
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = VocalAmber,
                        activeTrackColor = VocalAmber,
                        inactiveTrackColor = StudioCardBorder
                    ),
                    modifier = Modifier.testTag("vocal_fader_slider")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            isMuted = !isMuted
                            AudioEngine.setVocalMute(isMuted)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isMuted) MasterRed else StudioSurface
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                    ) {
                        Text(if (isMuted) "MUTED" else "MUTE", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            isSolo = !isSolo
                            AudioEngine.setVocalSolo(isSolo)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSolo) VocalAmber else StudioSurface
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                    ) {
                        Text(
                            "SOLO",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSolo) StudioBackground else StudioTextPrimary
                        )
                    }
                }
            }
        }

        // DSP Module: Noise Gate
        DspCard(title = "1. NOISE GATE", accentColor = VocalAmber) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Threshold: ${gateThresh.toInt()} dB", fontSize = 12.sp, color = StudioTextSecondary)
                Switch(
                    checked = gateEnabled,
                    onCheckedChange = {
                        gateEnabled = it
                        AudioEngine.configureNoiseGate(it, gateThresh)
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = VocalAmber, checkedTrackColor = VocalAmber.copy(0.3f))
                )
            }
            Slider(
                value = gateThresh,
                onValueChange = {
                    gateThresh = it
                    AudioEngine.configureNoiseGate(gateEnabled, it)
                },
                valueRange = -60f..-20f,
                colors = SliderDefaults.colors(thumbColor = VocalAmber, activeTrackColor = VocalAmber)
            )
        }

        // DSP Module: 3-Band Parametric / Shelving EQ
        DspCard(title = "2. 3-BAND VOCAL EQ", accentColor = VocalAmber) {
            EqBandSlider("Low (120 Hz)", eqLow) {
                eqLow = it
                AudioEngine.configureVocalEq(eqLow, eqMid, eqHigh)
            }
            EqBandSlider("Mid Presence (2.5 kHz)", eqMid) {
                eqMid = it
                AudioEngine.configureVocalEq(eqLow, eqMid, eqHigh)
            }
            EqBandSlider("Air / High (8.0 kHz)", eqHigh) {
                eqHigh = it
                AudioEngine.configureVocalEq(eqLow, eqMid, eqHigh)
            }
        }

        // DSP Module: Bus Compressor
        DspCard(title = "3. VOCAL BUS COMPRESSOR", accentColor = VocalAmber) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "GR: -${String.format("%.1f", vocalGrDb)} dB",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (vocalGrDb > 1f) MasterRed else StudioTextSecondary
                )
                Switch(
                    checked = compEnabled,
                    onCheckedChange = {
                        compEnabled = it
                        AudioEngine.configureVocalCompressor(it, compThresh, compRatio, compMakeup)
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = VocalAmber, checkedTrackColor = VocalAmber.copy(0.3f))
                )
            }
            EqBandSlider("Threshold: ${compThresh.toInt()} dB", compThresh, -40f..0f) {
                compThresh = it
                AudioEngine.configureVocalCompressor(compEnabled, compThresh, compRatio, compMakeup)
            }
            EqBandSlider("Ratio: ${String.format("%.1f", compRatio)}:1", compRatio, 1.5f..8.0f) {
                compRatio = it
                AudioEngine.configureVocalCompressor(compEnabled, compThresh, compRatio, compMakeup)
            }
            EqBandSlider("Makeup: +${String.format("%.1f", compMakeup)} dB", compMakeup, 0f..10f) {
                compMakeup = it
                AudioEngine.configureVocalCompressor(compEnabled, compThresh, compRatio, compMakeup)
            }
        }

        // DSP Module: True Stereo Reverb with Mid-Side Separation
        DspCard(title = "4. MID-SIDE STEREO REVERB", accentColor = VocalAmber) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Center Clear (M/S)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StudioTextPrimary)
                    Text("Locks dry vocal in Center (L=R), wet in Wide Sides", fontSize = 10.sp, color = StudioTextMuted)
                }
                Switch(
                    checked = centerClear,
                    onCheckedChange = {
                        centerClear = it
                        AudioEngine.configureVocalReverb(revEnabled, revRoom, 0.3f, revWet, 1.0f, revWidth, it)
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = VocalAmber, checkedTrackColor = VocalAmber.copy(0.3f))
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Reverb Mid-Side Canvas Visualizer
            ReverbStereoVisualizer(
                width = revWidth,
                wet = revWet,
                centerClear = centerClear,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(65.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            EqBandSlider("Room Size: ${(revRoom * 100).toInt()}%", revRoom, 0.1f..0.95f) {
                revRoom = it
                AudioEngine.configureVocalReverb(revEnabled, revRoom, 0.3f, revWet, 1.0f, revWidth, centerClear)
            }
            EqBandSlider("Wet Mix: ${(revWet * 100).toInt()}%", revWet, 0.0f..1.0f) {
                revWet = it
                AudioEngine.configureVocalReverb(revEnabled, revRoom, 0.3f, revWet, 1.0f, revWidth, centerClear)
            }
            EqBandSlider("Stereo Width: ${String.format("%.1f", revWidth)}x", revWidth, 0.5f..2.5f) {
                revWidth = it
                AudioEngine.configureVocalReverb(revEnabled, revRoom, 0.3f, revWet, 1.0f, revWidth, centerClear)
            }
        }
    }
}

// ============================================================================
// MUSIC BUS VIEW
// ============================================================================
@Composable
fun MusicBusView(musicPeak: Float, musicRms: Float, autoDuckingDb: Float) {
    var faderVal by remember { mutableFloatStateOf(0.80f) }
    var isMuted by remember { mutableStateOf(false) }
    var isSolo by remember { mutableStateOf(false) }

    var autoDuckingEnabled by remember { mutableStateOf(true) }
    var duckThresh by remember { mutableFloatStateOf(-32f) }
    var duckDepth by remember { mutableFloatStateOf(-6.0f) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Strip Header & Fader Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioSurfaceVariant, RoundedCornerShape(8.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VuMeterVertical(
                peak = musicPeak,
                rms = musicRms,
                accentColor = MusicCyan,
                modifier = Modifier
                    .width(28.dp)
                    .height(130.dp)
            )

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "MUSIC BUS FADER",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MusicCyan
                    )
                    Text(
                        text = "${(faderVal * 100).toInt()}%  (${String.format("%.1f", (faderVal - 0.80f) * 20)} dB)",
                        fontSize = 11.sp,
                        color = StudioTextPrimary
                    )
                }

                Slider(
                    value = faderVal,
                    onValueChange = {
                        faderVal = it
                        AudioEngine.setMusicGain(it * 1.2f)
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = MusicCyan,
                        activeTrackColor = MusicCyan,
                        inactiveTrackColor = StudioCardBorder
                    ),
                    modifier = Modifier.testTag("music_fader_slider")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            isMuted = !isMuted
                            AudioEngine.setMusicMute(isMuted)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isMuted) MasterRed else StudioSurface
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                    ) {
                        Text(if (isMuted) "MUTED" else "MUTE", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            isSolo = !isSolo
                            AudioEngine.setMusicSolo(isSolo)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSolo) MusicCyan else StudioSurface
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                    ) {
                        Text(
                            "SOLO",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSolo) StudioBackground else StudioTextPrimary
                        )
                    }
                }
            }
        }

        // Auto-Ducking Sidechain Section
        DspCard(title = "AUTO-DUCKING (SIDECHAIN FROM VOCAL BUS)", accentColor = MusicCyan) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Auto-Ducking Active", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StudioTextPrimary)
                    Text("Lowers music volume when singing/speaking", fontSize = 10.sp, color = StudioTextMuted)
                }
                Switch(
                    checked = autoDuckingEnabled,
                    onCheckedChange = {
                        autoDuckingEnabled = it
                        AudioEngine.configureAutoDucking(it, duckThresh, duckDepth)
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = MusicCyan, checkedTrackColor = MusicCyan.copy(0.3f))
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Dynamic Ducking Attenuation Meter
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioSurface, RoundedCornerShape(6.dp))
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Ducking Attenuation:", fontSize = 11.sp, color = StudioTextSecondary)
                Text(
                    text = "${String.format("%.1f", autoDuckingDb)} dB",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (autoDuckingDb < -1.0f) MusicCyan else StudioTextMuted
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            EqBandSlider("Trigger Sensitivity: ${duckThresh.toInt()} dB", duckThresh, -50f..-15f) {
                duckThresh = it
                AudioEngine.configureAutoDucking(autoDuckingEnabled, duckThresh, duckDepth)
            }

            EqBandSlider("Ducking Depth: ${String.format("%.1f", duckDepth)} dB", duckDepth, -14f..-2f) {
                duckDepth = it
                AudioEngine.configureAutoDucking(autoDuckingEnabled, duckThresh, duckDepth)
            }
        }

        // Music Sources Summary
        DspCard(title = "CONNECTED MUSIC SOURCES", accentColor = MusicCyan) {
            Text("• Virtual PolySynth: Active (8-Voice Polyphony via MIDI / Piano)", fontSize = 11.sp, color = StudioTextPrimary)
            Text("• YouTube Karaoke Stream: Routed via Internal AudioCapture", fontSize = 11.sp, color = StudioTextPrimary)
            Text("• Backing Track Player: Ready for WAV Import", fontSize = 11.sp, color = StudioTextPrimary)
        }
    }
}

// ============================================================================
// MASTER BUS VIEW
// ============================================================================
@Composable
fun MasterBusView(masterPeakL: Float, masterPeakR: Float, limiterGr: Float) {
    var masterFader by remember { mutableFloatStateOf(0.90f) }
    var masterWidth by remember { mutableFloatStateOf(1.0f) }

    var mEqLow by remember { mutableFloatStateOf(0.5f) }
    var mEqMid by remember { mutableFloatStateOf(0.0f) }
    var mEqHigh by remember { mutableFloatStateOf(1.0f) }

    var limiterEnabled by remember { mutableStateOf(true) }
    var limiterCeil by remember { mutableFloatStateOf(-1.0f) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Dual Stereo VU Meters & Master Fader
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioSurfaceVariant, RoundedCornerShape(8.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Dual L / R meter
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                VuMeterVertical(
                    peak = masterPeakL,
                    rms = masterPeakL * 0.7f,
                    accentColor = MasterRed,
                    modifier = Modifier
                        .width(16.dp)
                        .height(130.dp)
                )
                VuMeterVertical(
                    peak = masterPeakR,
                    rms = masterPeakR * 0.7f,
                    accentColor = MasterRed,
                    modifier = Modifier
                        .width(16.dp)
                        .height(130.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "MASTER MAIN OUT",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MasterRed
                    )
                    Text(
                        text = "${(masterFader * 100).toInt()}%",
                        fontSize = 11.sp,
                        color = StudioTextPrimary
                    )
                }

                Slider(
                    value = masterFader,
                    onValueChange = {
                        masterFader = it
                        AudioEngine.setMasterGain(it)
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = MasterRed,
                        activeTrackColor = MasterRed,
                        inactiveTrackColor = StudioCardBorder
                    ),
                    modifier = Modifier.testTag("master_fader_slider")
                )

                // Stereo Widener Slider
                Text(
                    text = "Stereo Width: ${(masterWidth * 100).toInt()}%",
                    fontSize = 11.sp,
                    color = StudioTextSecondary
                )
                Slider(
                    value = masterWidth,
                    onValueChange = {
                        masterWidth = it
                        AudioEngine.setMasterWidth(it)
                    },
                    valueRange = 0.0f..2.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = MusicCyan,
                        activeTrackColor = MusicCyan,
                        inactiveTrackColor = StudioCardBorder
                    )
                )
            }
        }

        // Master 3-Band EQ
        DspCard(title = "MASTER 3-BAND MASTERING EQ", accentColor = MasterRed) {
            EqBandSlider("Bass Sub (120 Hz)", mEqLow) {
                mEqLow = it
                AudioEngine.configureMasterEq(mEqLow, mEqMid, mEqHigh)
            }
            EqBandSlider("Mid Focus (2.5 kHz)", mEqMid) {
                mEqMid = it
                AudioEngine.configureMasterEq(mEqLow, mEqMid, mEqHigh)
            }
            EqBandSlider("High Brilliance (8.0 kHz)", mEqHigh) {
                mEqHigh = it
                AudioEngine.configureMasterEq(mEqLow, mEqMid, mEqHigh)
            }
        }

        // Brickwall Limiter
        DspCard(title = "BRICKWALL PEAK LIMITER (-1.0 dBFS CEILING)", accentColor = MasterRed) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Ceiling: -1.0 dBFS True Peak", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StudioTextPrimary)
                    Text("Prevents clipping distortion on Live Stream & DACs", fontSize = 10.sp, color = StudioTextMuted)
                }
                Switch(
                    checked = limiterEnabled,
                    onCheckedChange = {
                        limiterEnabled = it
                        AudioEngine.configureLimiter(it, limiterCeil)
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = MasterRed, checkedTrackColor = MasterRed.copy(0.3f))
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Limiter Gain Reduction Meter Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioSurface, RoundedCornerShape(6.dp))
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Limiter GR: ", fontSize = 11.sp, color = StudioTextSecondary)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(StudioSurfaceVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(limiterGr.coerceIn(0f, 1f))
                            .background(MasterRed)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${(limiterGr * 100).toInt()}%",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (limiterGr > 0.05f) MasterRed else StudioTextMuted
                )
            }
        }
    }
}

// ============================================================================
// HELPER COMPONENTS & VISUALIZERS
// ============================================================================
@Composable
fun DspCard(title: String, accentColor: Color, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = StudioSurfaceVariant),
        shape = RoundedCornerShape(8.dp),
        border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(StudioCardBorder))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = title,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Spacer(modifier = Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
fun EqBandSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float> = -12f..12f, onValueChange: (Float) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = StudioTextSecondary,
            modifier = Modifier.width(130.dp)
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = StudioTextPrimary,
                activeTrackColor = VocalAmberLight,
                inactiveTrackColor = StudioCardBorder
            ),
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "${if (value > 0) "+" else ""}${String.format("%.1f", value)}",
            fontSize = 10.sp,
            color = StudioTextPrimary,
            modifier = Modifier.width(36.dp)
        )
    }
}

@Composable
fun VuMeterVertical(peak: Float, rms: Float, accentColor: Color, modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF0A0C0E))
    ) {
        val width = size.width
        val height = size.height

        val clampedPeak = peak.coerceIn(0f, 1f)
        val clampedRms = rms.coerceIn(0f, 1f)

        // Draw segmented meter
        val segments = 24
        val segHeight = height / segments

        for (i in 0 until segments) {
            val segY = height - (i + 1) * segHeight
            val segThreshold = (i.toFloat() / segments)

            val isRmsLit = clampedRms >= segThreshold
            val isPeakLit = clampedPeak >= segThreshold

            val segColor = when {
                i > segments * 0.85 -> VuRed
                i > segments * 0.65 -> VuYellow
                else -> VuGreen
            }

            val finalColor = if (isRmsLit) {
                segColor
            } else if (isPeakLit) {
                segColor.copy(alpha = 0.5f)
            } else {
                Color(0xFF1E222A)
            }

            drawRoundRect(
                color = finalColor,
                topLeft = Offset(2f, segY + 1f),
                size = Size(width - 4f, segHeight - 2f),
                cornerRadius = CornerRadius(2f, 2f)
            )
        }
    }
}

@Composable
fun ReverbStereoVisualizer(width: Float, wet: Float, centerClear: Boolean, modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF0A0B0E))
            .border(1.dp, StudioCardBorder, RoundedCornerShape(6.dp))
    ) {
        val w = size.width
        val h = size.height
        val centerX = w * 0.5f
        val centerY = h * 0.5f

        // Draw Center Dry Vocal Pillar
        val dryPillarWidth = if (centerClear) 8f else 18f
        drawRect(
            color = VocalAmber,
            topLeft = Offset(centerX - dryPillarWidth * 0.5f, 10f),
            size = Size(dryPillarWidth, h - 20f)
        )

        // Draw Left & Right Reverb Wings
        val wingSpan = (w * 0.42f) * (width / 2.0f).coerceIn(0.2f, 1.0f)
        val wetAlpha = (wet * 0.8f).coerceIn(0.1f, 0.9f)

        // Left Reverb Wing
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(MusicCyan.copy(alpha = wetAlpha), Color.Transparent),
                center = Offset(centerX - wingSpan * 0.6f, centerY),
                radius = wingSpan
            ),
            topLeft = Offset(centerX - wingSpan, 8f),
            size = Size(wingSpan, h - 16f)
        )

        // Right Reverb Wing
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(MusicCyan.copy(alpha = wetAlpha), Color.Transparent),
                center = Offset(centerX + wingSpan * 0.6f, centerY),
                radius = wingSpan
            ),
            topLeft = Offset(centerX, 8f),
            size = Size(wingSpan, h - 16f)
        )
    }
}
