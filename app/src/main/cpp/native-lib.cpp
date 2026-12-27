#include <jni.h>
#include <string>
#include "AudioEngine.h"

static inline AudioEngine* getEngine(jlong ptr) {
    return reinterpret_cast<AudioEngine*>(ptr);
}

extern "C" {

// ============================================================================
// Core Audio Engine Lifecycle
// ============================================================================
JNIEXPORT jlong JNICALL
Java_com_example_AudioEngine_nativeCreateEngine(JNIEnv*, jobject) {
    auto* engine = new AudioEngine();
    return reinterpret_cast<jlong>(engine);
}

JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeDestroyEngine(JNIEnv*, jobject, jlong ptr) {
    auto* engine = getEngine(ptr);
    delete engine;
}

JNIEXPORT jboolean JNICALL
Java_com_example_AudioEngine_nativeStart(JNIEnv*, jobject, jlong ptr) {
    auto* engine = getEngine(ptr);
    return engine ? engine->start() : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeStop(JNIEnv*, jobject, jlong ptr) {
    auto* engine = getEngine(ptr);
    if (engine) engine->stop();
}

JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeSetAudioDeviceId(JNIEnv*, jobject, jlong ptr, jint deviceId) {
    auto* engine = getEngine(ptr);
    if (engine) engine->setAudioDeviceId(deviceId);
}

// ============================================================================
// Vocal Bus Controls
// ============================================================================
JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeSetVocalGain(JNIEnv*, jobject, jlong ptr, jfloat gain) {
    auto* engine = getEngine(ptr);
    if (engine) engine->getVocalBus().setGain(gain);
}

JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeSetVocalMute(JNIEnv*, jobject, jlong ptr, jboolean mute) {
    auto* engine = getEngine(ptr);
    if (engine) engine->getVocalBus().setMute(mute);
}

JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeSetVocalSolo(JNIEnv*, jobject, jlong ptr, jboolean solo) {
    auto* engine = getEngine(ptr);
    if (engine) engine->getVocalBus().setSolo(solo);
}

JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeConfigureNoiseGate(JNIEnv*, jobject, jlong ptr, jboolean en, jfloat th) {
    auto* engine = getEngine(ptr);
    if (engine) engine->getVocalBus().configureGate(en, th);
}

JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeConfigureVocalEq(JNIEnv*, jobject, jlong ptr, jfloat l, jfloat m, jfloat h) {
    auto* engine = getEngine(ptr);
    if (engine) engine->getVocalBus().configureEq(l, m, h);
}

JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeConfigureVocalCompressor(JNIEnv*, jobject, jlong ptr, jboolean en, jfloat th, jfloat ratio, jfloat make) {
    auto* engine = getEngine(ptr);
    if (engine) engine->getVocalBus().configureCompressor(en, th, ratio, make);
}

JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeConfigureVocalReverb(
    JNIEnv*, jobject, jlong ptr, jboolean en, jfloat room, jfloat damp,
    jfloat wet, jfloat dry, jfloat width, jboolean centerClear
) {
    auto* engine = getEngine(ptr);
    if (engine) engine->getVocalBus().configureReverb(en, room, damp, wet, dry, width, centerClear);
}

// ============================================================================
// Music Bus Controls
// ============================================================================
JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeSetMusicGain(JNIEnv*, jobject, jlong ptr, jfloat gain) {
    auto* engine = getEngine(ptr);
    if (engine) engine->getMusicBus().setGain(gain);
}

JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeSetMusicMute(JNIEnv*, jobject, jlong ptr, jboolean mute) {
    auto* engine = getEngine(ptr);
    if (engine) engine->getMusicBus().setMute(mute);
}

JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeSetMusicSolo(JNIEnv*, jobject, jlong ptr, jboolean solo) {
    auto* engine = getEngine(ptr);
    if (engine) engine->getMusicBus().setSolo(solo);
}

JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeConfigureAutoDucking(JNIEnv*, jobject, jlong ptr, jboolean en, jfloat th, jfloat duckDb) {
    auto* engine = getEngine(ptr);
    if (engine) engine->getMusicBus().configureAutoDucking(en, th, duckDb);
}

// ============================================================================
// Master Bus Controls
// ============================================================================
JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeSetMasterGain(JNIEnv*, jobject, jlong ptr, jfloat gain) {
    auto* engine = getEngine(ptr);
    if (engine) engine->getMasterBus().setGain(gain);
}

JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeSetMasterWidth(JNIEnv*, jobject, jlong ptr, jfloat width) {
    auto* engine = getEngine(ptr);
    if (engine) engine->getMasterBus().setStereoWidth(width);
}

JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeConfigureMasterEq(JNIEnv*, jobject, jlong ptr, jfloat l, jfloat m, jfloat h) {
    auto* engine = getEngine(ptr);
    if (engine) engine->getMasterBus().configureEq(l, m, h);
}

JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeConfigureLimiter(JNIEnv*, jobject, jlong ptr, jboolean en, jfloat ceil) {
    auto* engine = getEngine(ptr);
    if (engine) engine->getMasterBus().configureLimiter(en, ceil);
}

// ============================================================================
// YouTube Karaoke PCM Feed
// ============================================================================
JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeWriteYouTubePcm(JNIEnv* env, jobject, jlong ptr, jfloatArray data, jint numSamples) {
    auto* engine = getEngine(ptr);
    if (!engine || !data || numSamples <= 0) return;

    jfloat* elements = env->GetFloatArrayElements(data, nullptr);
    if (elements) {
        engine->writeYouTubePcm(elements, numSamples);
        env->ReleaseFloatArrayElements(data, elements, JNI_ABORT);
    }
}

// ============================================================================
// PolySynth Virtual Instrument
// ============================================================================
JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeSynthNoteOn(JNIEnv*, jobject, jlong ptr, jint note, jfloat vel) {
    auto* engine = getEngine(ptr);
    if (engine) engine->synthNoteOn(note, vel);
}

JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeSynthNoteOff(JNIEnv*, jobject, jlong ptr, jint note) {
    auto* engine = getEngine(ptr);
    if (engine) engine->synthNoteOff(note);
}

JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeSynthAllNotesOff(JNIEnv*, jobject, jlong ptr) {
    auto* engine = getEngine(ptr);
    if (engine) engine->synthAllNotesOff();
}

JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeSetSynthWaveform(JNIEnv*, jobject, jlong ptr, jint wave) {
    auto* engine = getEngine(ptr);
    if (engine) engine->setSynthWaveform(wave);
}

JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeSetSynthAdsr(JNIEnv*, jobject, jlong ptr, jfloat a, jfloat d, jfloat s, jfloat r) {
    auto* engine = getEngine(ptr);
    if (engine) engine->setSynthAdsr(a, d, s, r);
}

JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeSetSynthCutoff(JNIEnv*, jobject, jlong ptr, jfloat cutoff) {
    auto* engine = getEngine(ptr);
    if (engine) engine->setSynthCutoff(cutoff);
}

// ============================================================================
// Multi-Track / Master WAV Recording
// ============================================================================
JNIEXPORT jboolean JNICALL
Java_com_example_AudioEngine_nativeStartRecording(JNIEnv* env, jobject, jlong ptr, jstring pathStr) {
    auto* engine = getEngine(ptr);
    if (!engine || !pathStr) return JNI_FALSE;

    const char* nativePath = env->GetStringUTFChars(pathStr, nullptr);
    bool ok = engine->startRecording(nativePath);
    env->ReleaseStringUTFChars(pathStr, nativePath);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_AudioEngine_nativeStopRecording(JNIEnv*, jobject, jlong ptr) {
    auto* engine = getEngine(ptr);
    if (engine) engine->stopRecording();
}

// ============================================================================
// Real-time Metering
// ============================================================================
JNIEXPORT jfloat JNICALL
Java_com_example_AudioEngine_nativeGetVocalPeak(JNIEnv*, jobject, jlong ptr) {
    auto* engine = getEngine(ptr);
    return engine ? engine->getVocalBus().getPeak() : 0.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_example_AudioEngine_nativeGetVocalRms(JNIEnv*, jobject, jlong ptr) {
    auto* engine = getEngine(ptr);
    return engine ? engine->getVocalBus().getRms() : 0.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_example_AudioEngine_nativeGetVocalGainReductionDb(JNIEnv*, jobject, jlong ptr) {
    auto* engine = getEngine(ptr);
    return engine ? engine->getVocalBus().getGainReductionDb() : 0.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_example_AudioEngine_nativeGetMusicPeak(JNIEnv*, jobject, jlong ptr) {
    auto* engine = getEngine(ptr);
    return engine ? engine->getMusicBus().getPeak() : 0.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_example_AudioEngine_nativeGetMusicRms(JNIEnv*, jobject, jlong ptr) {
    auto* engine = getEngine(ptr);
    return engine ? engine->getMusicBus().getRms() : 0.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_example_AudioEngine_nativeGetAutoDuckingGainDb(JNIEnv*, jobject, jlong ptr) {
    auto* engine = getEngine(ptr);
    return engine ? engine->getMusicBus().getCurrentDuckingDb() : 0.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_example_AudioEngine_nativeGetMasterPeakL(JNIEnv*, jobject, jlong ptr) {
    auto* engine = getEngine(ptr);
    return engine ? engine->getMasterBus().getPeakL() : 0.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_example_AudioEngine_nativeGetMasterPeakR(JNIEnv*, jobject, jlong ptr) {
    auto* engine = getEngine(ptr);
    return engine ? engine->getMasterBus().getPeakR() : 0.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_example_AudioEngine_nativeGetMasterRmsL(JNIEnv*, jobject, jlong ptr) {
    auto* engine = getEngine(ptr);
    return engine ? engine->getMasterBus().getRmsL() : 0.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_example_AudioEngine_nativeGetMasterRmsR(JNIEnv*, jobject, jlong ptr) {
    auto* engine = getEngine(ptr);
    return engine ? engine->getMasterBus().getRmsR() : 0.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_example_AudioEngine_nativeGetLimiterGainReduction(JNIEnv*, jobject, jlong ptr) {
    auto* engine = getEngine(ptr);
    return engine ? engine->getMasterBus().getGainReduction() : 0.0f;
}

// ============================================================================
// Compatibility Forwarders for com.rsdawroid.app.AudioEngine
// ============================================================================
JNIEXPORT jlong JNICALL Java_com_rsdawroid_app_AudioEngine_nativeCreateEngine(JNIEnv* e, jobject t) { return Java_com_example_AudioEngine_nativeCreateEngine(e, t); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeDestroyEngine(JNIEnv* e, jobject t, jlong p) { Java_com_example_AudioEngine_nativeDestroyEngine(e, t, p); }
JNIEXPORT jboolean JNICALL Java_com_rsdawroid_app_AudioEngine_nativeStart(JNIEnv* e, jobject t, jlong p) { return Java_com_example_AudioEngine_nativeStart(e, t, p); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeStop(JNIEnv* e, jobject t, jlong p) { Java_com_example_AudioEngine_nativeStop(e, t, p); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeSetAudioDeviceId(JNIEnv* e, jobject t, jlong p, jint id) { Java_com_example_AudioEngine_nativeSetAudioDeviceId(e, t, p, id); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeSetVocalGain(JNIEnv* e, jobject t, jlong p, jfloat g) { Java_com_example_AudioEngine_nativeSetVocalGain(e, t, p, g); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeSetVocalMute(JNIEnv* e, jobject t, jlong p, jboolean m) { Java_com_example_AudioEngine_nativeSetVocalMute(e, t, p, m); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeSetVocalSolo(JNIEnv* e, jobject t, jlong p, jboolean s) { Java_com_example_AudioEngine_nativeSetVocalSolo(e, t, p, s); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeConfigureNoiseGate(JNIEnv* e, jobject t, jlong p, jboolean en, jfloat th) { Java_com_example_AudioEngine_nativeConfigureNoiseGate(e, t, p, en, th); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeConfigureVocalEq(JNIEnv* e, jobject t, jlong p, jfloat l, jfloat m, jfloat h) { Java_com_example_AudioEngine_nativeConfigureVocalEq(e, t, p, l, m, h); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeConfigureVocalCompressor(JNIEnv* e, jobject t, jlong p, jboolean en, jfloat th, jfloat r, jfloat mk) { Java_com_example_AudioEngine_nativeConfigureVocalCompressor(e, t, p, en, th, r, mk); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeConfigureVocalReverb(JNIEnv* e, jobject t, jlong p, jboolean en, jfloat rm, jfloat dm, jfloat wt, jfloat dr, jfloat wd, jboolean cc) { Java_com_example_AudioEngine_nativeConfigureVocalReverb(e, t, p, en, rm, dm, wt, dr, wd, cc); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeSetMusicGain(JNIEnv* e, jobject t, jlong p, jfloat g) { Java_com_example_AudioEngine_nativeSetMusicGain(e, t, p, g); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeSetMusicMute(JNIEnv* e, jobject t, jlong p, jboolean m) { Java_com_example_AudioEngine_nativeSetMusicMute(e, t, p, m); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeSetMusicSolo(JNIEnv* e, jobject t, jlong p, jboolean s) { Java_com_example_AudioEngine_nativeSetMusicSolo(e, t, p, s); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeConfigureAutoDucking(JNIEnv* e, jobject t, jlong p, jboolean en, jfloat th, jfloat dk) { Java_com_example_AudioEngine_nativeConfigureAutoDucking(e, t, p, en, th, dk); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeSetMasterGain(JNIEnv* e, jobject t, jlong p, jfloat g) { Java_com_example_AudioEngine_nativeSetMasterGain(e, t, p, g); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeSetMasterWidth(JNIEnv* e, jobject t, jlong p, jfloat w) { Java_com_example_AudioEngine_nativeSetMasterWidth(e, t, p, w); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeConfigureMasterEq(JNIEnv* e, jobject t, jlong p, jfloat l, jfloat m, jfloat h) { Java_com_example_AudioEngine_nativeConfigureMasterEq(e, t, p, l, m, h); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeConfigureLimiter(JNIEnv* e, jobject t, jlong p, jboolean en, jfloat cl) { Java_com_example_AudioEngine_nativeConfigureLimiter(e, t, p, en, cl); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeWriteYouTubePcm(JNIEnv* e, jobject t, jlong p, jfloatArray d, jint n) { Java_com_example_AudioEngine_nativeWriteYouTubePcm(e, t, p, d, n); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeSynthNoteOn(JNIEnv* e, jobject t, jlong p, jint nt, jfloat vl) { Java_com_example_AudioEngine_nativeSynthNoteOn(e, t, p, nt, vl); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeSynthNoteOff(JNIEnv* e, jobject t, jlong p, jint nt) { Java_com_example_AudioEngine_nativeSynthNoteOff(e, t, p, nt); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeSynthAllNotesOff(JNIEnv* e, jobject t, jlong p) { Java_com_example_AudioEngine_nativeSynthAllNotesOff(e, t, p); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeSetSynthWaveform(JNIEnv* e, jobject t, jlong p, jint w) { Java_com_example_AudioEngine_nativeSetSynthWaveform(e, t, p, w); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeSetSynthAdsr(JNIEnv* e, jobject t, jlong p, jfloat a, jfloat d, jfloat s, jfloat r) { Java_com_example_AudioEngine_nativeSetSynthAdsr(e, t, p, a, d, s, r); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeSetSynthCutoff(JNIEnv* e, jobject t, jlong p, jfloat c) { Java_com_example_AudioEngine_nativeSetSynthCutoff(e, t, p, c); }
JNIEXPORT jboolean JNICALL Java_com_rsdawroid_app_AudioEngine_nativeStartRecording(JNIEnv* e, jobject t, jlong p, jstring s) { return Java_com_example_AudioEngine_nativeStartRecording(e, t, p, s); }
JNIEXPORT void JNICALL Java_com_rsdawroid_app_AudioEngine_nativeStopRecording(JNIEnv* e, jobject t, jlong p) { Java_com_example_AudioEngine_nativeStopRecording(e, t, p); }
JNIEXPORT jfloat JNICALL Java_com_rsdawroid_app_AudioEngine_nativeGetVocalPeak(JNIEnv* e, jobject t, jlong p) { return Java_com_example_AudioEngine_nativeGetVocalPeak(e, t, p); }
JNIEXPORT jfloat JNICALL Java_com_rsdawroid_app_AudioEngine_nativeGetVocalRms(JNIEnv* e, jobject t, jlong p) { return Java_com_example_AudioEngine_nativeGetVocalRms(e, t, p); }
JNIEXPORT jfloat JNICALL Java_com_rsdawroid_app_AudioEngine_nativeGetVocalGainReductionDb(JNIEnv* e, jobject t, jlong p) { return Java_com_example_AudioEngine_nativeGetVocalGainReductionDb(e, t, p); }
JNIEXPORT jfloat JNICALL Java_com_rsdawroid_app_AudioEngine_nativeGetMusicPeak(JNIEnv* e, jobject t, jlong p) { return Java_com_example_AudioEngine_nativeGetMusicPeak(e, t, p); }
JNIEXPORT jfloat JNICALL Java_com_rsdawroid_app_AudioEngine_nativeGetMusicRms(JNIEnv* e, jobject t, jlong p) { return Java_com_example_AudioEngine_nativeGetMusicRms(e, t, p); }
JNIEXPORT jfloat JNICALL Java_com_rsdawroid_app_AudioEngine_nativeGetAutoDuckingGainDb(JNIEnv* e, jobject t, jlong p) { return Java_com_example_AudioEngine_nativeGetAutoDuckingGainDb(e, t, p); }
JNIEXPORT jfloat JNICALL Java_com_rsdawroid_app_AudioEngine_nativeGetMasterPeakL(JNIEnv* e, jobject t, jlong p) { return Java_com_example_AudioEngine_nativeGetMasterPeakL(e, t, p); }
JNIEXPORT jfloat JNICALL Java_com_rsdawroid_app_AudioEngine_nativeGetMasterPeakR(JNIEnv* e, jobject t, jlong p) { return Java_com_example_AudioEngine_nativeGetMasterPeakR(e, t, p); }
JNIEXPORT jfloat JNICALL Java_com_rsdawroid_app_AudioEngine_nativeGetMasterRmsL(JNIEnv* e, jobject t, jlong p) { return Java_com_example_AudioEngine_nativeGetMasterRmsL(e, t, p); }
JNIEXPORT jfloat JNICALL Java_com_rsdawroid_app_AudioEngine_nativeGetMasterRmsR(JNIEnv* e, jobject t, jlong p) { return Java_com_example_AudioEngine_nativeGetMasterRmsR(e, t, p); }
JNIEXPORT jfloat JNICALL Java_com_rsdawroid_app_AudioEngine_nativeGetLimiterGainReduction(JNIEnv* e, jobject t, jlong p) { return Java_com_example_AudioEngine_nativeGetLimiterGainReduction(e, t, p); }

} // extern "C"
