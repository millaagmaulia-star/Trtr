package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.os.Build
import android.util.Log
import com.example.AudioEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * Routes YouTube / Media audio playback into the C++ Music Bus.
 * Uses MediaProjection + AudioPlaybackCaptureConfiguration on Android 10+ (API 29+)
 * to capture internal PCM audio without acoustic feedback or duplication.
 */
class AudioCaptureRouter(private val context: Context) {
    private val TAG = "AudioCaptureRouter"
    private var captureJob: Job? = null
    private var audioRecord: AudioRecord? = null

    private val _isCapturing = MutableStateFlow(false)
    val isCapturing: StateFlow<Boolean> = _isCapturing.asStateFlow()

    private val _streamMeter = MutableStateFlow(0f)
    val streamMeter: StateFlow<Float> = _streamMeter.asStateFlow()

    @SuppressLint("MissingPermission")
    fun startCapture(mediaProjection: MediaProjection) {
        if (_isCapturing.value) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val captureConfig = AudioPlaybackCaptureConfiguration.Builder(mediaProjection)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                    .build()

                val sampleRate = 48000
                val channelMask = AudioFormat.CHANNEL_IN_STEREO
                val encoding = AudioFormat.ENCODING_PCM_16BIT
                val minBufSize = AudioRecord.getMinBufferSize(sampleRate, channelMask, encoding)
                val bufferSize = (minBufSize * 2).coerceAtLeast(4096)

                val audioFormat = AudioFormat.Builder()
                    .setEncoding(encoding)
                    .setSampleRate(sampleRate)
                    .setChannelMask(channelMask)
                    .build()

                val record = AudioRecord.Builder()
                    .setAudioPlaybackCaptureConfig(captureConfig)
                    .setAudioFormat(audioFormat)
                    .setBufferSizeInBytes(bufferSize)
                    .build()

                if (record.state != AudioRecord.STATE_INITIALIZED) {
                    Log.e(TAG, "AudioRecord for playback capture failed to initialize")
                    record.release()
                    return
                }

                record.startRecording()
                audioRecord = record
                _isCapturing.value = true

                captureJob = CoroutineScope(Dispatchers.IO).launch {
                    val pcmBuffer = ShortArray(1024)
                    val floatBuffer = FloatArray(1024)

                    while (isActive && _isCapturing.value) {
                        val shortsRead = record.read(pcmBuffer, 0, pcmBuffer.size)
                        if (shortsRead > 0) {
                            var peak = 0f
                            for (i in 0 until shortsRead) {
                                val floatVal = pcmBuffer[i] / 32768.0f
                                floatBuffer[i] = floatVal
                                val absVal = abs(floatVal)
                                if (absVal > peak) peak = absVal
                            }
                            _streamMeter.value = peak

                            // Feed directly into C++ Music Bus lock-free ring buffer
                            AudioEngine.writeYouTubePcm(floatBuffer, shortsRead)
                        }
                    }
                }

                Log.i(TAG, "Internal AudioPlaybackCapture running at $sampleRate Hz")
            } catch (e: Exception) {
                Log.e(TAG, "Error starting playback capture", e)
            }
        } else {
            Log.w(TAG, "AudioPlaybackCapture requires Android 10+ (API 29)")
        }
    }

    fun stopCapture() {
        _isCapturing.value = false
        captureJob?.cancel()
        captureJob = null

        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping audioRecord", e)
        }
        audioRecord = null
        _streamMeter.value = 0f
        Log.i(TAG, "Audio playback capture stopped")
    }

    private var testTrackJob: Job? = null
    private val _isTestTrackPlaying = MutableStateFlow(false)
    val isTestTrackPlaying: StateFlow<Boolean> = _isTestTrackPlaying.asStateFlow()

    /**
     * Synthesizes a test 4-chord progression (Am - F - C - G) to verify
     * the Music Bus and Auto-Ducking without needing an external stream.
     */
    fun toggleTestBackingTrack() {
        if (_isTestTrackPlaying.value) {
            _isTestTrackPlaying.value = false
            testTrackJob?.cancel()
            testTrackJob = null
        } else {
            _isTestTrackPlaying.value = true
            testTrackJob = CoroutineScope(Dispatchers.Default).launch {
                val sampleRate = 48000
                val chunkSize = 960
                val buffer = FloatArray(chunkSize * 2)

                // Chord frequencies: Am (220, 261, 329), F (174, 220, 261), C (130, 164, 196), G (196, 246, 293)
                val chords = listOf(
                    floatArrayOf(220.0f, 261.63f, 329.63f),
                    floatArrayOf(174.61f, 220.0f, 261.63f),
                    floatArrayOf(130.81f, 164.81f, 196.0f),
                    floatArrayOf(196.0f, 246.94f, 293.66f)
                )

                var chordIndex = 0
                var sampleCounter = 0
                var phase1 = 0.0
                var phase2 = 0.0
                var phase3 = 0.0
                val chordDurationSamples = sampleRate * 2 // 2 seconds per chord

                while (isActive && _isTestTrackPlaying.value) {
                    val currentChord = chords[chordIndex]
                    val inc1 = 2.0 * Math.PI * currentChord[0] / sampleRate
                    val inc2 = 2.0 * Math.PI * currentChord[1] / sampleRate
                    val inc3 = 2.0 * Math.PI * currentChord[2] / sampleRate

                    for (i in 0 until chunkSize) {
                        val s1 = Math.sin(phase1)
                        val s2 = Math.sin(phase2)
                        val s3 = Math.sin(phase3)
                        val mix = ((s1 + s2 * 0.8 + s3 * 0.7) * 0.15).toFloat()

                        buffer[i * 2] = mix     // Left
                        buffer[i * 2 + 1] = mix // Right

                        phase1 += inc1
                        phase2 += inc2
                        phase3 += inc3

                        sampleCounter++
                        if (sampleCounter >= chordDurationSamples) {
                            sampleCounter = 0
                            chordIndex = (chordIndex + 1) % chords.size
                        }
                    }

                    AudioEngine.writeYouTubePcm(buffer, chunkSize * 2)
                    delay(20) // ~20ms chunk
                }
            }
        }
    }
}
