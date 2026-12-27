package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.audio.AudioCaptureRouter
import com.example.audio.UsbAudioDetector
import com.example.midi.MidiHandler
import com.example.service.AudioForegroundService
import com.example.service.FloatingMixerService
import com.example.ui.components.BusMixerConsole
import com.example.ui.components.PianoKeyboardView
import com.example.ui.components.TransportBar
import com.example.ui.components.YouTubeKaraokePanel
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.StudioBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    private lateinit var usbAudioDetector: UsbAudioDetector
    private lateinit var audioCaptureRouter: AudioCaptureRouter
    private lateinit var midiHandler: MidiHandler
    private var mediaProjectionManager: MediaProjectionManager? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        usbAudioDetector = UsbAudioDetector(this)
        audioCaptureRouter = AudioCaptureRouter(this)
        midiHandler = MidiHandler(this)
        mediaProjectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager

        // Initialize Native C++ Audio Engine
        AudioEngine.initialize()

        // Start hardware detectors
        usbAudioDetector.start()
        midiHandler.start()

        setContent {
            MyApplicationTheme {
                MainStudioScreen(
                    usbAudioDetector = usbAudioDetector,
                    audioCaptureRouter = audioCaptureRouter,
                    midiHandler = midiHandler,
                    mediaProjectionManager = mediaProjectionManager
                )
            }
        }
    }

    override fun onDestroy() {
        usbAudioDetector.stop()
        audioCaptureRouter.stopCapture()
        midiHandler.stop()
        super.onDestroy()
    }
}

@Composable
fun MainStudioScreen(
    usbAudioDetector: UsbAudioDetector,
    audioCaptureRouter: AudioCaptureRouter,
    midiHandler: MidiHandler,
    mediaProjectionManager: MediaProjectionManager?
) {
    val context = LocalContext.current
    val audioDeviceStatus by usbAudioDetector.deviceStatus.collectAsState()
    val midiStatus by midiHandler.midiDeviceStatus.collectAsState()
    val isCapturingAudio by audioCaptureRouter.isCapturing.collectAsState()
    val isTestTrackPlaying by audioCaptureRouter.isTestTrackPlaying.collectAsState()

    var isPlaying by remember { mutableStateOf(false) }
    var isRecording by remember { mutableStateOf(false) }

    // Real-time audio meters
    var vocalPeak by remember { mutableFloatStateOf(0f) }
    var vocalRms by remember { mutableFloatStateOf(0f) }
    var vocalGrDb by remember { mutableFloatStateOf(0f) }
    var musicPeak by remember { mutableFloatStateOf(0f) }
    var musicRms by remember { mutableFloatStateOf(0f) }
    var autoDuckingDb by remember { mutableFloatStateOf(0f) }
    var masterPeakL by remember { mutableFloatStateOf(0f) }
    var masterPeakR by remember { mutableFloatStateOf(0f) }
    var limiterGr by remember { mutableFloatStateOf(0f) }

    // Permission launcher for microphone recording
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            Toast.makeText(context, "Microphone access granted for Vocal Bus", Toast.LENGTH_SHORT).show()
            AudioEngine.start()
            isPlaying = true
        } else {
            Toast.makeText(context, "Microphone permission needed for Vocal Input", Toast.LENGTH_LONG).show()
        }
    }

    // MediaProjection screen audio capture launcher
    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null && mediaProjectionManager != null) {
            try {
                val projection = mediaProjectionManager.getMediaProjection(result.resultCode, result.data!!)
                if (projection != null) {
                    audioCaptureRouter.startCapture(projection)
                    Toast.makeText(context, "YouTube Karaoke audio routed to Music Bus!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "MediaProjection was null", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Failed to start audio playback capture: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Overlay permission launcher for Floating Mixer
    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Settings.canDrawOverlays(context)) {
            FloatingMixerService.startService(context)
        } else {
            Toast.makeText(context, "Overlay permission is needed for LIVE FLOAT HUD", Toast.LENGTH_LONG).show()
        }
    }

    // Check mic permission on first launch
    LaunchedEffect(Unit) {
        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            AudioEngine.start()
            isPlaying = true
            AudioForegroundService.startService(context)
        }
    }

    // Metering polling coroutine loop (~30 fps)
    LaunchedEffect(isPlaying) {
        while (isActive) {
            vocalPeak = AudioEngine.getVocalPeak()
            vocalRms = AudioEngine.getVocalRms()
            vocalGrDb = AudioEngine.getVocalGainReductionDb()
            musicPeak = AudioEngine.getMusicPeak()
            musicRms = AudioEngine.getMusicRms()
            autoDuckingDb = AudioEngine.getAutoDuckingGainDb()
            masterPeakL = AudioEngine.getMasterPeakL()
            masterPeakR = AudioEngine.getMasterPeakR()
            limiterGr = AudioEngine.getLimiterGainReduction()
            delay(35)
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = StudioBackground
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(StudioBackground)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Telemetry and Transport Bar
            TransportBar(
                audioDeviceStatus = audioDeviceStatus,
                midiDeviceStatus = midiStatus,
                isPlaying = isPlaying,
                isRecording = isRecording,
                onTogglePlay = {
                    if (isPlaying) {
                        AudioEngine.stop()
                        isPlaying = false
                        AudioForegroundService.stopService(context)
                    } else {
                        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (!hasMic) {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        } else {
                            AudioEngine.start()
                            isPlaying = true
                            AudioForegroundService.startService(context)
                        }
                    }
                },
                onToggleRecord = {
                    if (isRecording) {
                        AudioEngine.stopRecording()
                        isRecording = false
                        Toast.makeText(context, "Recording saved to Music/rsDAWroid", Toast.LENGTH_LONG).show()
                    } else {
                        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "rsDAWroid")
                        if (!dir.exists()) dir.mkdirs()
                        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                        val wavFile = File(dir, "rsDAWroid_master_$timeStamp.wav")

                        val success = AudioEngine.startRecording(wavFile.absolutePath)
                        if (success) {
                            isRecording = true
                            Toast.makeText(context, "Recording Master WAV started!", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Failed to start WAV recorder", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onLaunchLiveFloat = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        )
                        overlayPermissionLauncher.launch(intent)
                    } else {
                        FloatingMixerService.startService(context)
                        Toast.makeText(context, "LIVE FLOAT HUD Launched!", Toast.LENGTH_SHORT).show()
                    }
                },
                onExportWav = {
                    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "rsDAWroid")
                    val files = dir.listFiles { _, name -> name.endsWith(".wav") }
                    val count = files?.size ?: 0
                    Toast.makeText(context, "Folder Music/rsDAWroid has $count recorded WAV files", Toast.LENGTH_LONG).show()
                }
            )

            // 2. YouTube Karaoke Panel (collapsible WebView player with audio routing)
            YouTubeKaraokePanel(
                isCapturingAudio = isCapturingAudio,
                onStartAudioCapture = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && mediaProjectionManager != null) {
                        val captureIntent = mediaProjectionManager.createScreenCaptureIntent()
                        mediaProjectionLauncher.launch(captureIntent)
                    } else {
                        Toast.makeText(context, "Internal audio capture requires Android 10+", Toast.LENGTH_SHORT).show()
                    }
                },
                isTestTrackPlaying = isTestTrackPlaying,
                onToggleTestTrack = { audioCaptureRouter.toggleTestBackingTrack() }
            )

            // 3. Sub-Group Bus Mixer & DSP Rack Console (Vocal Bus, Music Bus, Master Bus)
            BusMixerConsole(
                vocalPeak = vocalPeak,
                vocalRms = vocalRms,
                vocalGrDb = vocalGrDb,
                musicPeak = musicPeak,
                musicRms = musicRms,
                autoDuckingDb = autoDuckingDb,
                masterPeakL = masterPeakL,
                masterPeakR = masterPeakR,
                limiterGr = limiterGr
            )

            // 4. Virtual Instrument PolySynth & On-Screen Touch Keyboard
            PianoKeyboardView(
                onNoteOn = { note, velocity ->
                    midiHandler.triggerNoteOn(note, velocity)
                },
                onNoteOff = { note ->
                    midiHandler.triggerNoteOff(note)
                }
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
