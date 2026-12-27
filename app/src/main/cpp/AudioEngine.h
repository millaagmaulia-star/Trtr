#ifndef AUDIO_ENGINE_H
#define AUDIO_ENGINE_H

#include <oboe/Oboe.h>
#include <android/log.h>
#include <atomic>
#include <thread>
#include <fstream>
#include <string>
#include <vector>
#include "DspProcessor.h"
#include "PolySynth.h"
#include "BusProcessor.h"

#define LOG_TAG "rsDAWroid-AudioEngine"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

class AudioEngine : public oboe::AudioStreamDataCallback,
                    public oboe::AudioStreamErrorCallback {
public:
    static const int SAMPLE_RATE = 48000;
    static const int CHANNELS = 2;
    static const int MAX_BUFFER_FRAMES = 1024;

    AudioEngine() : mOutputStream(nullptr), mInputStream(nullptr),
                    mIsRunning(false), mIsRecording(false),
                    mDeviceId(oboe::kUnspecified), mRecordThreadRunning(false),
                    mTotalRecordedFrames(0) {}

    ~AudioEngine() {
        stop();
    }

    bool start() {
        if (mIsRunning.load()) return true;

        LOGI("Starting rsDAWroid Audio Engine at %d Hz...", SAMPLE_RATE);

        // 1. Initialize DSP components
        mVocalBus.init((float)SAMPLE_RATE);
        mMusicBus.init((float)SAMPLE_RATE);
        mMasterBus.init((float)SAMPLE_RATE);
        mSynth.init((float)SAMPLE_RATE);

        // 2. Build Output Stream (Low Latency, Exclusive)
        oboe::AudioStreamBuilder outBuilder;
        outBuilder.setDirection(oboe::Direction::Output)
                  ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
                  ->setSharingMode(oboe::SharingMode::Exclusive)
                  ->setFormat(oboe::AudioFormat::Float)
                  ->setChannelCount(CHANNELS)
                  ->setSampleRate(SAMPLE_RATE)
                  ->setDataCallback(this)
                  ->setErrorCallback(this);

        if (mDeviceId != oboe::kUnspecified) {
            outBuilder.setDeviceId(mDeviceId);
        }

        oboe::Result result = outBuilder.openStream(mOutputStream);
        if (result != oboe::Result::OK) {
            LOGE("Failed to open output stream: %s", oboe::convertToText(result));
            return false;
        }

        // 3. Build Input Stream for Mic / USB Soundcard input
        oboe::AudioStreamBuilder inBuilder;
        inBuilder.setDirection(oboe::Direction::Input)
                 ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
                 ->setSharingMode(oboe::SharingMode::Exclusive)
                 ->setFormat(oboe::AudioFormat::Float)
                 ->setChannelCount(1) // Mono microphone input
                 ->setSampleRate(SAMPLE_RATE);

        if (mDeviceId != oboe::kUnspecified) {
            inBuilder.setDeviceId(mDeviceId);
        }

        oboe::Result inResult = inBuilder.openStream(mInputStream);
        if (inResult == oboe::Result::OK) {
            mInputStream->requestStart();
            LOGI("Input stream started successfully");
        } else {
            LOGE("Input stream failed to open (mic permission or device unavailable): %s",
                 oboe::convertToText(inResult));
        }

        // 4. Start Output Stream
        result = mOutputStream->requestStart();
        if (result != oboe::Result::OK) {
            LOGE("Failed to start output stream: %s", oboe::convertToText(result));
            mOutputStream->close();
            mOutputStream.reset();
            return false;
        }

        mIsRunning.store(true);
        LOGI("rsDAWroid Audio Engine is running in Low-Latency mode!");
        return true;
    }

    void stop() {
        if (!mIsRunning.load()) return;

        mIsRunning.store(false);
        stopRecording();

        if (mInputStream) {
            mInputStream->stop();
            mInputStream->close();
            mInputStream.reset();
        }

        if (mOutputStream) {
            mOutputStream->stop();
            mOutputStream->close();
            mOutputStream.reset();
        }

        LOGI("rsDAWroid Audio Engine stopped.");
    }

    void setAudioDeviceId(int deviceId) {
        mDeviceId = deviceId;
        if (mIsRunning.load()) {
            stop();
            start();
        }
    }

    // Real-time lock-free audio callback
    oboe::DataCallbackResult onAudioReady(oboe::AudioStream *oboeStream, void *audioData, int32_t numFrames) override {
        float* outInterleaved = static_cast<float*>(audioData);
        int framesToProcess = std::min(numFrames, MAX_BUFFER_FRAMES);

        // Temporary buffers (stack allocated, zero heap allocation)
        float micBuffer[MAX_BUFFER_FRAMES] = {0.0f};
        float vocalL[MAX_BUFFER_FRAMES] = {0.0f};
        float vocalR[MAX_BUFFER_FRAMES] = {0.0f};
        float musicL[MAX_BUFFER_FRAMES] = {0.0f};
        float musicR[MAX_BUFFER_FRAMES] = {0.0f};
        float masterL[MAX_BUFFER_FRAMES] = {0.0f};
        float masterR[MAX_BUFFER_FRAMES] = {0.0f};

        // 1. Read microphone / USB Soundcard input
        if (mInputStream) {
            auto readResult = mInputStream->read(micBuffer, framesToProcess, 0);
            if (readResult.value() < framesToProcess) {
                // If underrun, zero remainder
                for (int i = std::max(0, readResult.value()); i < framesToProcess; ++i) {
                    micBuffer[i] = 0.0f;
                }
            }
        }

        // 2. Process Vocal Bus (Noise Gate -> 3-Band EQ -> Compressor -> Mid-Side Reverb)
        mVocalBus.process(micBuffer, vocalL, vocalR, framesToProcess);
        float vocalSidechain = mVocalBus.getSidechainLevel();

        // 3. Render Virtual Instrument (PolySynth) into Music Bus
        mSynth.render(musicL, framesToProcess, 1);
        for (int i = 0; i < framesToProcess; ++i) {
            musicR[i] = musicL[i];
        }

        // 4. Mix YouTube Karaoke PCM stream from lock-free ring buffer
        float ytInterleaved[MAX_BUFFER_FRAMES * 2];
        size_t ytSamplesRead = mYouTubeRingBuffer.read(ytInterleaved, framesToProcess * 2);
        int ytFramesRead = static_cast<int>(ytSamplesRead / 2);

        for (int i = 0; i < ytFramesRead; ++i) {
            musicL[i] += ytInterleaved[i * 2];
            musicR[i] += ytInterleaved[i * 2 + 1];
        }

        // 5. Process Music Bus with Auto-Ducking
        mMusicBus.process(musicL, musicR, framesToProcess, vocalSidechain);

        // 6. Bus Summing with Solo Logic
        bool vocalSolo = mVocalBus.isSolo();
        bool musicSolo = mMusicBus.isSolo();

        for (int i = 0; i < framesToProcess; ++i) {
            float vL = (musicSolo && !vocalSolo) ? 0.0f : vocalL[i];
            float vR = (musicSolo && !vocalSolo) ? 0.0f : vocalR[i];
            float mL = (vocalSolo && !musicSolo) ? 0.0f : musicL[i];
            float mR = (vocalSolo && !musicSolo) ? 0.0f : musicR[i];

            masterL[i] = vL + mL;
            masterR[i] = vR + mR;
        }

        // 7. Process Master Bus (Master EQ, Stereo Widener, Brickwall Limiter)
        mMasterBus.process(masterL, masterR, framesToProcess);

        // 8. Interleave to final audio stream output
        for (int i = 0; i < framesToProcess; ++i) {
            outInterleaved[i * 2]     = masterL[i];
            outInterleaved[i * 2 + 1] = masterR[i];
        }

        // 9. Write to Record Ring Buffer if recording is active
        if (mIsRecording.load()) {
            mRecordRingBuffer.write(outInterleaved, framesToProcess * 2);
        }

        return oboe::DataCallbackResult::Continue;
    }

    void onErrorAfterClose(oboe::AudioStream *oboeStream, oboe::Result error) override {
        LOGE("Audio stream closed with error: %s", oboe::convertToText(error));
        if (error == oboe::Result::ErrorDisconnected) {
            // Re-open on device reconnect
            mIsRunning.store(false);
            start();
        }
    }

    // YouTube Karaoke PCM Feed (called from Kotlin AudioCaptureRouter)
    void writeYouTubePcm(const float* data, int numSamples) {
        mYouTubeRingBuffer.write(data, numSamples);
    }

    // Virtual Instrument MIDI Controls
    void synthNoteOn(int note, float velocity) { mSynth.noteOn(note, velocity); }
    void synthNoteOff(int note) { mSynth.noteOff(note); }
    void synthAllNotesOff() { mSynth.allNotesOff(); }
    void setSynthWaveform(int wave) { mSynth.setWaveform(wave); }
    void setSynthAdsr(float a, float d, float s, float r) { mSynth.setAdsr(a, d, s, r); }
    void setSynthCutoff(float cutoff) { mSynth.setFilterCutoff(cutoff); }
    void setSynthMasterGain(float gain) { mSynth.setMasterGain(gain); }

    // Vocal Bus Controls
    VocalBusProcessor& getVocalBus() { return mVocalBus; }
    MusicBusProcessor& getMusicBus() { return mMusicBus; }
    MasterBusProcessor& getMasterBus() { return mMasterBus; }

    // Multi-track / Master WAV Recording
    bool startRecording(const std::string& filePath) {
        if (mIsRecording.load()) return true;

        mRecordFilePath = filePath;
        mRecordRingBuffer.clear();
        mTotalRecordedFrames = 0;
        mRecordThreadRunning.store(true);
        mIsRecording.store(true);

        mRecordThread = std::thread(&AudioEngine::recordWorker, this);
        LOGI("Recording started to %s", filePath.c_str());
        return true;
    }

    void stopRecording() {
        if (!mIsRecording.load()) return;

        mIsRecording.store(false);
        mRecordThreadRunning.store(false);
        if (mRecordThread.joinable()) {
            mRecordThread.join();
        }
        LOGI("Recording stopped. Total frames: %lu", (unsigned long)mTotalRecordedFrames);
    }

    bool isRecording() const { return mIsRecording.load(); }
    bool isRunning() const { return mIsRunning.load(); }

private:
    // Background worker writing recorded audio to 24-bit or 16-bit PCM WAV
    void recordWorker() {
        std::ofstream wavFile(mRecordFilePath, std::ios::binary);
        if (!wavFile.is_open()) {
            LOGE("Failed to open WAV file: %s", mRecordFilePath.c_str());
            return;
        }

        // Write placeholder 44-byte WAV header
        uint8_t header[44] = {0};
        wavFile.write(reinterpret_cast<const char*>(header), 44);

        std::vector<int16_t> pcm16Chunk(4096);
        std::vector<float> floatChunk(4096);

        while (mRecordThreadRunning.load() || mRecordRingBuffer.availableRead() > 0) {
            size_t available = mRecordRingBuffer.availableRead();
            if (available == 0) {
                std::this_thread::sleep_for(std::chrono::milliseconds(10));
                continue;
            }

            size_t toRead = std::min(available, floatChunk.size());
            size_t readCount = mRecordRingBuffer.read(floatChunk.data(), toRead);

            for (size_t i = 0; i < readCount; ++i) {
                float sample = std::clamp(floatChunk[i], -1.0f, 1.0f);
                pcm16Chunk[i] = static_cast<int16_t>(sample * 32767.0f);
            }

            wavFile.write(reinterpret_cast<const char*>(pcm16Chunk.data()), readCount * sizeof(int16_t));
            mTotalRecordedFrames += (readCount / CHANNELS);
        }

        // Finalize standard RIFF WAVE Header
        uint32_t dataBytes = mTotalRecordedFrames * CHANNELS * sizeof(int16_t);
        uint32_t riffChunkSize = 36 + dataBytes;
        uint32_t byteRate = SAMPLE_RATE * CHANNELS * sizeof(int16_t);
        uint16_t blockAlign = CHANNELS * sizeof(int16_t);
        uint16_t bitsPerSample = 16;
        uint16_t audioFormat = 1; // PCM
        uint16_t numChannels = CHANNELS;
        uint32_t sampleRate = SAMPLE_RATE;

        wavFile.seekp(0);
        wavFile.write("RIFF", 4);
        wavFile.write(reinterpret_cast<const char*>(&riffChunkSize), 4);
        wavFile.write("WAVE", 4);
        wavFile.write("fmt ", 4);
        uint32_t subchunk1Size = 16;
        wavFile.write(reinterpret_cast<const char*>(&subchunk1Size), 4);
        wavFile.write(reinterpret_cast<const char*>(&audioFormat), 2);
        wavFile.write(reinterpret_cast<const char*>(&numChannels), 2);
        wavFile.write(reinterpret_cast<const char*>(&sampleRate), 4);
        wavFile.write(reinterpret_cast<const char*>(&byteRate), 4);
        wavFile.write(reinterpret_cast<const char*>(&blockAlign), 2);
        wavFile.write(reinterpret_cast<const char*>(&bitsPerSample), 2);
        wavFile.write("data", 4);
        wavFile.write(reinterpret_cast<const char*>(&dataBytes), 4);

        wavFile.close();
        LOGI("WAV file successfully written: %u bytes", dataBytes);
    }

    std::shared_ptr<oboe::AudioStream> mOutputStream;
    std::shared_ptr<oboe::AudioStream> mInputStream;

    VocalBusProcessor mVocalBus;
    MusicBusProcessor mMusicBus;
    MasterBusProcessor mMasterBus;
    PolySynth mSynth;

    LockFreeRingBuffer<float, 65536> mYouTubeRingBuffer;
    LockFreeRingBuffer<float, 262144> mRecordRingBuffer;

    std::atomic<bool> mIsRunning;
    std::atomic<bool> mIsRecording;
    int32_t mDeviceId;

    std::string mRecordFilePath;
    std::thread mRecordThread;
    std::atomic<bool> mRecordThreadRunning;
    uint64_t mTotalRecordedFrames;
};

#endif // AUDIO_ENGINE_H
