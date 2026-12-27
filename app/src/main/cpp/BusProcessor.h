#ifndef BUS_PROCESSOR_H
#define BUS_PROCESSOR_H

#include <cmath>
#include <atomic>
#include <algorithm>
#include "DspProcessor.h"

// ============================================================================
// VOCAL BUS PROCESSOR
// Rantai DSP: Noise Gate -> 3-Band EQ -> Compressor -> Mid-Side Stereo Reverb
// ============================================================================
class VocalBusProcessor {
public:
    VocalBusProcessor() : mGain(1.0f), mMuted(false), mSolo(false),
                          mPeakRms(0.0f), mPeakValue(0.0f), mSidechainLevel(0.0f) {}

    void init(float sampleRate) {
        mGate.setSampleRate(sampleRate);
        mGate.setThresholdDb(-45.0f);
        mEq.init(sampleRate);
        mCompressor.init(sampleRate);
        mCompressor.configure(true, -20.0f, 3.0f, 15.0f, 100.0f, 2.0f);
        mReverb.init(sampleRate);
        mReverb.configure(true, 0.70f, 0.30f, 0.35f, 1.0f, 1.3f, true);
    }

    void setGain(float gain) { mGain.store(std::max(0.0f, gain)); }
    void setMute(bool mute) { mMuted.store(mute); }
    void setSolo(bool solo) { mSolo.store(solo); }

    void configureGate(bool enabled, float thresholdDb) {
        mGate.setEnabled(enabled);
        mGate.setThresholdDb(thresholdDb);
    }

    void configureEq(float lowDb, float midDb, float highDb) {
        mEq.update(lowDb, midDb, highDb);
    }

    void configureCompressor(bool enabled, float thresholdDb, float ratio, float makeupDb) {
        mCompressor.configure(enabled, thresholdDb, ratio, 15.0f, 120.0f, makeupDb);
    }

    void configureReverb(bool enabled, float roomSize, float damping, float wetLevel, float dryLevel, float width, bool centerClear) {
        mReverb.configure(enabled, roomSize, damping, wetLevel, dryLevel, width, centerClear);
    }

    // Process mono mic input into stereo vocal bus output
    void process(const float* micInput, float* outL, float* outR, int numFrames) {
        bool muted = mMuted.load();
        float gain = muted ? 0.0f : mGain.load();

        float maxPeak = 0.0f;
        float sumSquares = 0.0f;

        for (int i = 0; i < numFrames; ++i) {
            float inSample = micInput ? micInput[i] : 0.0f;

            // 1. Noise Gate
            float gated = mGate.process(inSample);

            // 2. 3-Band EQ
            float eqOut = mEq.process(gated);

            // 3. Bus Compressor (vocal self-sidechained)
            float compOut = mCompressor.process(eqOut, eqOut);

            // 4. True Stereo Reverb with Mid-Side Separation
            float revL = 0.0f;
            float revR = 0.0f;
            mReverb.process(compOut, compOut, revL, revR);

            // 5. Apply Bus Fader Gain
            float finalL = revL * gain;
            float finalR = revR * gain;

            outL[i] = finalL;
            outR[i] = finalR;

            float absVal = std::max(std::fabs(finalL), std::fabs(finalR));
            if (absVal > maxPeak) maxPeak = absVal;
            sumSquares += absVal * absVal;
        }

        // Metering calculations
        float rms = (numFrames > 0) ? std::sqrt(sumSquares / numFrames) : 0.0f;
        mPeakValue.store(maxPeak);
        mPeakRms.store(rms);

        // Sidechain vocal energy for Auto-Ducking
        mSidechainLevel.store(rms);
    }

    float getPeak() const { return mPeakValue.load(); }
    float getRms() const { return mPeakRms.load(); }
    float getSidechainLevel() const { return mSidechainLevel.load(); }
    float getGainReductionDb() const { return mCompressor.getGainReductionDb(); }
    bool isMuted() const { return mMuted.load(); }
    bool isSolo() const { return mSolo.load(); }

private:
    NoiseGate mGate;
    ThreeBandEq mEq;
    BusCompressor mCompressor;
    MidSideStereoReverb mReverb;

    std::atomic<float> mGain;
    std::atomic<bool> mMuted;
    std::atomic<bool> mSolo;

    std::atomic<float> mPeakRms;
    std::atomic<float> mPeakValue;
    std::atomic<float> mSidechainLevel;
};

// ============================================================================
// MUSIC BUS PROCESSOR
// Rantai: Synth + YouTube Karaoke PCM Stream + Auto-Ducking sidechain
// ============================================================================
class MusicBusProcessor {
public:
    MusicBusProcessor() : mGain(1.0f), mMuted(false), mSolo(false),
                          mAutoDuckingEnabled(true), mDuckingThresholdDb(-32.0f),
                          mDuckingAmountDb(-6.0f), mCurrentDuckingGain(1.0f),
                          mAttackCoeff(0.01f), mReleaseCoeff(0.001f),
                          mPeakValue(0.0f), mPeakRms(0.0f) {}

    void init(float sampleRate) {
        // Auto-ducking attack ~20ms, release ~250ms
        mAttackCoeff = 1.0f - std::exp(-1.0f / (sampleRate * 0.020f));
        mReleaseCoeff = 1.0f - std::exp(-1.0f / (sampleRate * 0.250f));
    }

    void setGain(float gain) { mGain.store(std::max(0.0f, gain)); }
    void setMute(bool mute) { mMuted.store(mute); }
    void setSolo(bool solo) { mSolo.store(solo); }

    void configureAutoDucking(bool enabled, float thresholdDb, float duckingDb) {
        mAutoDuckingEnabled.store(enabled);
        mDuckingThresholdDb.store(thresholdDb);
        mDuckingAmountDb.store(std::clamp(duckingDb, -18.0f, 0.0f));
    }

    // Process Music Bus with auto-ducking sidechain from Vocal Bus
    void process(float* bufferL, float* bufferR, int numFrames, float vocalSidechainRms) {
        bool muted = mMuted.load();
        float baseGain = muted ? 0.0f : mGain.load();

        bool duckingEnabled = mAutoDuckingEnabled.load();
        float threshLinear = std::pow(10.0f, mDuckingThresholdDb.load() / 20.0f);
        float duckTargetDb = (duckingEnabled && vocalSidechainRms > threshLinear) ? mDuckingAmountDb.load() : 0.0f;
        float duckTargetGain = std::pow(10.0f, duckTargetDb / 20.0f);

        float maxPeak = 0.0f;
        float sumSquares = 0.0f;

        for (int i = 0; i < numFrames; ++i) {
            // Smooth ducking envelope
            if (duckTargetGain < mCurrentDuckingGain) {
                mCurrentDuckingGain += mAttackCoeff * (duckTargetGain - mCurrentDuckingGain);
            } else {
                mCurrentDuckingGain += mReleaseCoeff * (duckTargetGain - mCurrentDuckingGain);
            }

            float finalGain = baseGain * mCurrentDuckingGain;

            bufferL[i] *= finalGain;
            bufferR[i] *= finalGain;

            float absVal = std::max(std::fabs(bufferL[i]), std::fabs(bufferR[i]));
            if (absVal > maxPeak) maxPeak = absVal;
            sumSquares += absVal * absVal;
        }

        mPeakValue.store(maxPeak);
        mPeakRms.store((numFrames > 0) ? std::sqrt(sumSquares / numFrames) : 0.0f);
    }

    float getPeak() const { return mPeakValue.load(); }
    float getRms() const { return mPeakRms.load(); }
    float getCurrentDuckingDb() const {
        return (mCurrentDuckingGain > 1e-4f) ? 20.0f * std::log10(mCurrentDuckingGain) : -60.0f;
    }
    bool isMuted() const { return mMuted.load(); }
    bool isSolo() const { return mSolo.load(); }
    bool isDuckingActive() const { return mAutoDuckingEnabled.load(); }

private:
    std::atomic<float> mGain;
    std::atomic<bool> mMuted;
    std::atomic<bool> mSolo;

    std::atomic<bool> mAutoDuckingEnabled;
    std::atomic<float> mDuckingThresholdDb;
    std::atomic<float> mDuckingAmountDb;
    float mCurrentDuckingGain;
    float mAttackCoeff;
    float mReleaseCoeff;

    std::atomic<float> mPeakValue;
    std::atomic<float> mPeakRms;
};

// ============================================================================
// MASTER BUS (MAIN OUT) PROCESSOR
// Vocal Bus + Music Bus -> Master 3-Band EQ -> Stereo Widener -> Brickwall Limiter
// ============================================================================
class MasterBusProcessor {
public:
    MasterBusProcessor() : mGain(1.0f), mStereoWidth(1.0f),
                           mPeakL(0.0f), mPeakR(0.0f), mRmsL(0.0f), mRmsR(0.0f) {}

    void init(float sampleRate) {
        mEqL.init(sampleRate);
        mEqR.init(sampleRate);
        mLimiter.init(sampleRate);
        mLimiter.configure(true, -1.0f); // -1.0 dBFS ceiling
    }

    void setGain(float gain) { mGain.store(std::max(0.0f, gain)); }
    void setStereoWidth(float width) { mStereoWidth.store(std::clamp(width, 0.0f, 2.0f)); }
    void configureEq(float lowDb, float midDb, float highDb) {
        mEqL.update(lowDb, midDb, highDb);
        mEqR.update(lowDb, midDb, highDb);
    }
    void configureLimiter(bool enabled, float ceilingDb) {
        mLimiter.configure(enabled, ceilingDb);
    }

    void process(float* left, float* right, int numFrames) {
        float gain = mGain.load();
        float width = mStereoWidth.load();

        float peakL = 0.0f, peakR = 0.0f;
        float sumSqL = 0.0f, sumSqR = 0.0f;

        for (int i = 0; i < numFrames; ++i) {
            // 1. Master EQ
            float eqL = mEqL.process(left[i]);
            float eqR = mEqR.process(right[i]);

            // 2. Stereo Widener (Mid-Side matrix)
            float mid = (eqL + eqR) * 0.5f;
            float side = (eqL - eqR) * 0.5f;
            side *= width;

            float wideL = (mid + side) * gain;
            float wideR = (mid - side) * gain;

            // 3. Brickwall Limiter (-1.0 dBFS ceiling)
            mLimiter.process(wideL, wideR);

            left[i] = wideL;
            right[i] = wideR;

            float absL = std::fabs(wideL);
            float absR = std::fabs(wideR);
            if (absL > peakL) peakL = absL;
            if (absR > peakR) peakR = absR;
            sumSqL += absL * absL;
            sumSqR += absR * absR;
        }

        mPeakL.store(peakL);
        mPeakR.store(peakR);
        mRmsL.store((numFrames > 0) ? std::sqrt(sumSqL / numFrames) : 0.0f);
        mRmsR.store((numFrames > 0) ? std::sqrt(sumSqR / numFrames) : 0.0f);
    }

    float getPeakL() const { return mPeakL.load(); }
    float getPeakR() const { return mPeakR.load(); }
    float getRmsL() const { return mRmsL.load(); }
    float getRmsR() const { return mRmsR.load(); }
    float getGainReduction() const { return mLimiter.getGainReduction(); }

private:
    ThreeBandEq mEqL;
    ThreeBandEq mEqR;
    BrickwallLimiter mLimiter;

    std::atomic<float> mGain;
    std::atomic<float> mStereoWidth;

    std::atomic<float> mPeakL;
    std::atomic<float> mPeakR;
    std::atomic<float> mRmsL;
    std::atomic<float> mRmsR;
};

#endif // BUS_PROCESSOR_H
