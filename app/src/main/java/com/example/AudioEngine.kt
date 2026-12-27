package com.example

import android.util.Log

/**
 * Singleton JNI bridge to the C++ low-latency audio engine (Google Oboe).
 * Operates at 48000 Hz, with lock-free real-time audio callback.
 */
object AudioEngine {
    private const val TAG = "AudioEngine-Bridge"
    private var nativeEnginePtr: Long = 0L

    init {
        try {
            System.loadLibrary("rsdawroid-native")
            Log.i(TAG, "rsdawroid-native C++ library loaded successfully")
        } catch (e: UnsatisfiedLinkError) {
            Log.e(TAG, "Failed to load rsdawroid-native library", e)
        }
    }

    @Synchronized
    fun initialize(): Boolean {
        if (nativeEnginePtr == 0L) {
            nativeEnginePtr = nativeCreateEngine()
            Log.i(TAG, "Native engine created with pointer: $nativeEnginePtr")
        }
        return nativeEnginePtr != 0L
    }

    @Synchronized
    fun start(): Boolean {
        initialize()
        return if (nativeEnginePtr != 0L) {
            nativeStart(nativeEnginePtr)
        } else false
    }

    @Synchronized
    fun stop() {
        if (nativeEnginePtr != 0L) {
            nativeStop(nativeEnginePtr)
        }
    }

    @Synchronized
    fun destroy() {
        if (nativeEnginePtr != 0L) {
            nativeDestroyEngine(nativeEnginePtr)
            nativeEnginePtr = 0L
        }
    }

    fun setAudioDeviceId(deviceId: Int) {
        if (nativeEnginePtr != 0L) nativeSetAudioDeviceId(nativeEnginePtr, deviceId)
    }

    // Vocal Bus Controls
    fun setVocalGain(gain: Float) {
        if (nativeEnginePtr != 0L) nativeSetVocalGain(nativeEnginePtr, gain)
    }

    fun setVocalMute(mute: Boolean) {
        if (nativeEnginePtr != 0L) nativeSetVocalMute(nativeEnginePtr, mute)
    }

    fun setVocalSolo(solo: Boolean) {
        if (nativeEnginePtr != 0L) nativeSetVocalSolo(nativeEnginePtr, solo)
    }

    fun configureNoiseGate(enabled: Boolean, thresholdDb: Float) {
        if (nativeEnginePtr != 0L) nativeConfigureNoiseGate(nativeEnginePtr, enabled, thresholdDb)
    }

    fun configureVocalEq(lowDb: Float, midDb: Float, highDb: Float) {
        if (nativeEnginePtr != 0L) nativeConfigureVocalEq(nativeEnginePtr, lowDb, midDb, highDb)
    }

    fun configureVocalCompressor(enabled: Boolean, thresholdDb: Float, ratio: Float, makeupDb: Float) {
        if (nativeEnginePtr != 0L) nativeConfigureVocalCompressor(nativeEnginePtr, enabled, thresholdDb, ratio, makeupDb)
    }

    fun configureVocalReverb(
        enabled: Boolean,
        roomSize: Float,
        damping: Float,
        wetLevel: Float,
        dryLevel: Float,
        width: Float,
        centerClear: Boolean
    ) {
        if (nativeEnginePtr != 0L) {
            nativeConfigureVocalReverb(
                nativeEnginePtr, enabled, roomSize, damping, wetLevel, dryLevel, width, centerClear
            )
        }
    }

    // Music Bus Controls
    fun setMusicGain(gain: Float) {
        if (nativeEnginePtr != 0L) nativeSetMusicGain(nativeEnginePtr, gain)
    }

    fun setMusicMute(mute: Boolean) {
        if (nativeEnginePtr != 0L) nativeSetMusicMute(nativeEnginePtr, mute)
    }

    fun setMusicSolo(solo: Boolean) {
        if (nativeEnginePtr != 0L) nativeSetMusicSolo(nativeEnginePtr, solo)
    }

    fun configureAutoDucking(enabled: Boolean, thresholdDb: Float, duckingDb: Float) {
        if (nativeEnginePtr != 0L) nativeConfigureAutoDucking(nativeEnginePtr, enabled, thresholdDb, duckingDb)
    }

    // Master Bus Controls
    fun setMasterGain(gain: Float) {
        if (nativeEnginePtr != 0L) nativeSetMasterGain(nativeEnginePtr, gain)
    }

    fun setMasterWidth(width: Float) {
        if (nativeEnginePtr != 0L) nativeSetMasterWidth(nativeEnginePtr, width)
    }

    fun configureMasterEq(lowDb: Float, midDb: Float, highDb: Float) {
        if (nativeEnginePtr != 0L) nativeConfigureMasterEq(nativeEnginePtr, lowDb, midDb, highDb)
    }

    fun configureLimiter(enabled: Boolean, ceilingDb: Float) {
        if (nativeEnginePtr != 0L) nativeConfigureLimiter(nativeEnginePtr, enabled, ceilingDb)
    }

    // YouTube Karaoke PCM Feed
    fun writeYouTubePcm(data: FloatArray, numSamples: Int) {
        if (nativeEnginePtr != 0L) nativeWriteYouTubePcm(nativeEnginePtr, data, numSamples)
    }

    // Virtual Instrument (PolySynth)
    fun synthNoteOn(note: Int, velocity: Float) {
        if (nativeEnginePtr != 0L) nativeSynthNoteOn(nativeEnginePtr, note, velocity)
    }

    fun synthNoteOff(note: Int) {
        if (nativeEnginePtr != 0L) nativeSynthNoteOff(nativeEnginePtr, note)
    }

    fun synthAllNotesOff() {
        if (nativeEnginePtr != 0L) nativeSynthAllNotesOff(nativeEnginePtr)
    }

    fun setSynthWaveform(waveform: Int) {
        if (nativeEnginePtr != 0L) nativeSetSynthWaveform(nativeEnginePtr, waveform)
    }

    fun setSynthAdsr(a: Float, d: Float, s: Float, r: Float) {
        if (nativeEnginePtr != 0L) nativeSetSynthAdsr(nativeEnginePtr, a, d, s, r)
    }

    fun setSynthCutoff(cutoff: Float) {
        if (nativeEnginePtr != 0L) nativeSetSynthCutoff(nativeEnginePtr, cutoff)
    }

    // WAV Recording
    fun startRecording(filePath: String): Boolean {
        return if (nativeEnginePtr != 0L) nativeStartRecording(nativeEnginePtr, filePath) else false
    }

    fun stopRecording() {
        if (nativeEnginePtr != 0L) nativeStopRecording(nativeEnginePtr)
    }

    // Real-Time Metering
    fun getVocalPeak(): Float = if (nativeEnginePtr != 0L) nativeGetVocalPeak(nativeEnginePtr) else 0f
    fun getVocalRms(): Float = if (nativeEnginePtr != 0L) nativeGetVocalRms(nativeEnginePtr) else 0f
    fun getVocalGainReductionDb(): Float = if (nativeEnginePtr != 0L) nativeGetVocalGainReductionDb(nativeEnginePtr) else 0f

    fun getMusicPeak(): Float = if (nativeEnginePtr != 0L) nativeGetMusicPeak(nativeEnginePtr) else 0f
    fun getMusicRms(): Float = if (nativeEnginePtr != 0L) nativeGetMusicRms(nativeEnginePtr) else 0f
    fun getAutoDuckingGainDb(): Float = if (nativeEnginePtr != 0L) nativeGetAutoDuckingGainDb(nativeEnginePtr) else 0f

    fun getMasterPeakL(): Float = if (nativeEnginePtr != 0L) nativeGetMasterPeakL(nativeEnginePtr) else 0f
    fun getMasterPeakR(): Float = if (nativeEnginePtr != 0L) nativeGetMasterPeakR(nativeEnginePtr) else 0f
    fun getMasterRmsL(): Float = if (nativeEnginePtr != 0L) nativeGetMasterRmsL(nativeEnginePtr) else 0f
    fun getMasterRmsR(): Float = if (nativeEnginePtr != 0L) nativeGetMasterRmsR(nativeEnginePtr) else 0f
    fun getLimiterGainReduction(): Float = if (nativeEnginePtr != 0L) nativeGetLimiterGainReduction(nativeEnginePtr) else 0f

    // Native declarations
    private external fun nativeCreateEngine(): Long
    private external fun nativeDestroyEngine(enginePtr: Long)
    private external fun nativeStart(enginePtr: Long): Boolean
    private external fun nativeStop(enginePtr: Long)
    private external fun nativeSetAudioDeviceId(enginePtr: Long, deviceId: Int)

    private external fun nativeSetVocalGain(enginePtr: Long, gain: Float)
    private external fun nativeSetVocalMute(enginePtr: Long, mute: Boolean)
    private external fun nativeSetVocalSolo(enginePtr: Long, solo: Boolean)
    private external fun nativeConfigureNoiseGate(enginePtr: Long, enabled: Boolean, thresholdDb: Float)
    private external fun nativeConfigureVocalEq(enginePtr: Long, lowDb: Float, midDb: Float, highDb: Float)
    private external fun nativeConfigureVocalCompressor(enginePtr: Long, enabled: Boolean, thresholdDb: Float, ratio: Float, makeupDb: Float)
    private external fun nativeConfigureVocalReverb(
        enginePtr: Long,
        enabled: Boolean,
        roomSize: Float,
        damping: Float,
        wetLevel: Float,
        dryLevel: Float,
        width: Float,
        centerClear: Boolean
    )

    private external fun nativeSetMusicGain(enginePtr: Long, gain: Float)
    private external fun nativeSetMusicMute(enginePtr: Long, mute: Boolean)
    private external fun nativeSetMusicSolo(enginePtr: Long, solo: Boolean)
    private external fun nativeConfigureAutoDucking(enginePtr: Long, enabled: Boolean, thresholdDb: Float, duckingDb: Float)

    private external fun nativeSetMasterGain(enginePtr: Long, gain: Float)
    private external fun nativeSetMasterWidth(enginePtr: Long, width: Float)
    private external fun nativeConfigureMasterEq(enginePtr: Long, lowDb: Float, midDb: Float, highDb: Float)
    private external fun nativeConfigureLimiter(enginePtr: Long, enabled: Boolean, ceilingDb: Float)

    private external fun nativeWriteYouTubePcm(enginePtr: Long, data: FloatArray, numSamples: Int)
    private external fun nativeSynthNoteOn(enginePtr: Long, note: Int, velocity: Float)
    private external fun nativeSynthNoteOff(enginePtr: Long, note: Int)
    private external fun nativeSynthAllNotesOff(enginePtr: Long)
    private external fun nativeSetSynthWaveform(enginePtr: Long, waveform: Int)
    private external fun nativeSetSynthAdsr(enginePtr: Long, a: Float, d: Float, s: Float, r: Float)
    private external fun nativeSetSynthCutoff(enginePtr: Long, cutoff: Float)

    private external fun nativeStartRecording(enginePtr: Long, filePath: String): Boolean
    private external fun nativeStopRecording(enginePtr: Long)

    private external fun nativeGetVocalPeak(enginePtr: Long): Float
    private external fun nativeGetVocalRms(enginePtr: Long): Float
    private external fun nativeGetVocalGainReductionDb(enginePtr: Long): Float
    private external fun nativeGetMusicPeak(enginePtr: Long): Float
    private external fun nativeGetMusicRms(enginePtr: Long): Float
    private external fun nativeGetAutoDuckingGainDb(enginePtr: Long): Float
    private external fun nativeGetMasterPeakL(enginePtr: Long): Float
    private external fun nativeGetMasterPeakR(enginePtr: Long): Float
    private external fun nativeGetMasterRmsL(enginePtr: Long): Float
    private external fun nativeGetMasterRmsR(enginePtr: Long): Float
    private external fun nativeGetLimiterGainReduction(enginePtr: Long): Float
}
