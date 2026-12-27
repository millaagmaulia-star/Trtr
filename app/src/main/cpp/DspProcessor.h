#ifndef DSP_PROCESSOR_H
#define DSP_PROCESSOR_H

#include <cmath>
#include <algorithm>
#include <atomic>
#include <vector>
#include <cstring>

#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif

// ============================================================================
// Lock-free Single-Producer Single-Consumer FIFO Ring Buffer
// Real-time audio safe (no dynamic allocations or mutexes)
// ============================================================================
template <typename T, size_t Capacity>
class LockFreeRingBuffer {
public:
    LockFreeRingBuffer() : mHead(0), mTail(0) {
        std::memset(mBuffer, 0, sizeof(mBuffer));
    }

    size_t write(const T* data, size_t count) {
        size_t head = mHead.load(std::memory_order_relaxed);
        size_t tail = mTail.load(std::memory_order_acquire);
        size_t available = Capacity - (head - tail);
        size_t toWrite = std::min(count, available);

        for (size_t i = 0; i < toWrite; ++i) {
            mBuffer[(head + i) % Capacity] = data[i];
        }

        mHead.store(head + toWrite, std::memory_order_release);
        return toWrite;
    }

    size_t read(T* data, size_t count) {
        size_t head = mHead.load(std::memory_order_acquire);
        size_t tail = mTail.load(std::memory_order_relaxed);
        size_t available = head - tail;
        size_t toRead = std::min(count, available);

        for (size_t i = 0; i < toRead; ++i) {
            data[i] = mBuffer[(tail + i) % Capacity];
        }

        mTail.store(tail + toRead, std::memory_order_release);
        return toRead;
    }

    size_t availableRead() const {
        size_t head = mHead.load(std::memory_order_acquire);
        size_t tail = mTail.load(std::memory_order_relaxed);
        return head - tail;
    }

    void clear() {
        mTail.store(mHead.load(std::memory_order_relaxed), std::memory_order_release);
    }

private:
    T mBuffer[Capacity];
    std::atomic<size_t> mHead;
    std::atomic<size_t> mTail;
};

// ============================================================================
// Biquad Filter (Low Shelf, High Shelf, Peaking EQ, Low Pass)
// ============================================================================
class BiquadFilter {
public:
    enum FilterType {
        LOW_SHELF,
        PEAKING,
        HIGH_SHELF,
        LOW_PASS
    };

    BiquadFilter() : b0(1.0f), b1(0.0f), b2(0.0f), a1(0.0f), a2(0.0f),
                     z1(0.0f), z2(0.0f), mSampleRate(48000.0f) {}

    void setSampleRate(float sampleRate) {
        mSampleRate = sampleRate;
    }

    void configure(FilterType type, float frequency, float gainDb, float Q = 0.707f) {
        float A = std::pow(10.0f, gainDb / 40.0f);
        float w0 = 2.0f * (float)M_PI * frequency / mSampleRate;
        float alpha = std::sin(w0) / (2.0f * Q);
        float cosw0 = std::cos(w0);

        float a0 = 1.0f;

        switch (type) {
            case LOW_SHELF: {
                float sqrtA = std::sqrt(A);
                b0 = A * ((A + 1.0f) - (A - 1.0f) * cosw0 + 2.0f * sqrtA * alpha);
                b1 = 2.0f * A * ((A - 1.0f) - (A + 1.0f) * cosw0);
                b2 = A * ((A + 1.0f) - (A - 1.0f) * cosw0 - 2.0f * sqrtA * alpha);
                a0 = (A + 1.0f) + (A - 1.0f) * cosw0 + 2.0f * sqrtA * alpha;
                a1 = -2.0f * ((A - 1.0f) + (A + 1.0f) * cosw0);
                a2 = (A + 1.0f) + (A - 1.0f) * cosw0 - 2.0f * sqrtA * alpha;
                break;
            }
            case PEAKING: {
                b0 = 1.0f + alpha * A;
                b1 = -2.0f * cosw0;
                b2 = 1.0f - alpha * A;
                a0 = 1.0f + alpha / A;
                a1 = -2.0f * cosw0;
                a2 = 1.0f - alpha / A;
                break;
            }
            case HIGH_SHELF: {
                float sqrtA = std::sqrt(A);
                b0 = A * ((A + 1.0f) + (A - 1.0f) * cosw0 + 2.0f * sqrtA * alpha);
                b1 = -2.0f * A * ((A - 1.0f) + (A + 1.0f) * cosw0);
                b2 = A * ((A + 1.0f) + (A - 1.0f) * cosw0 - 2.0f * sqrtA * alpha);
                a0 = (A + 1.0f) - (A - 1.0f) * cosw0 + 2.0f * sqrtA * alpha;
                a1 = 2.0f * ((A - 1.0f) - (A + 1.0f) * cosw0);
                a2 = (A + 1.0f) - (A - 1.0f) * cosw0 - 2.0f * sqrtA * alpha;
                break;
            }
            case LOW_PASS: {
                b0 = (1.0f - cosw0) * 0.5f;
                b1 = 1.0f - cosw0;
                b2 = (1.0f - cosw0) * 0.5f;
                a0 = 1.0f + alpha;
                a1 = -2.0f * cosw0;
                a2 = 1.0f - alpha;
                break;
            }
        }

        // Normalize
        float invA0 = 1.0f / a0;
        b0 *= invA0;
        b1 *= invA0;
        b2 *= invA0;
        a1 *= invA0;
        a2 *= invA0;
    }

    inline float process(float input) {
        float output = b0 * input + z1;
        z1 = b1 * input - a1 * output + z2;
        z2 = b2 * input - a2 * output;
        return output;
    }

    void reset() {
        z1 = 0.0f;
        z2 = 0.0f;
    }

private:
    float b0, b1, b2, a1, a2;
    float z1, z2;
    float mSampleRate;
};

// ============================================================================
// 3-Band Parametric / Shelving Equalizer
// ============================================================================
class ThreeBandEq {
public:
    ThreeBandEq() : mSampleRate(48000.0f) {
        reset();
    }

    void init(float sampleRate) {
        mSampleRate = sampleRate;
        lowShelf.setSampleRate(sampleRate);
        midPeak.setSampleRate(sampleRate);
        highShelf.setSampleRate(sampleRate);
        update(0.0f, 0.0f, 0.0f);
    }

    void update(float lowDb, float midDb, float highDb) {
        lowShelf.configure(BiquadFilter::LOW_SHELF, 120.0f, lowDb, 0.707f);
        midPeak.configure(BiquadFilter::PEAKING, 2500.0f, midDb, 1.2f);
        highShelf.configure(BiquadFilter::HIGH_SHELF, 8000.0f, highDb, 0.707f);
    }

    inline float process(float in) {
        return highShelf.process(midPeak.process(lowShelf.process(in)));
    }

    void reset() {
        lowShelf.reset();
        midPeak.reset();
        highShelf.reset();
    }

private:
    BiquadFilter lowShelf;
    BiquadFilter midPeak;
    BiquadFilter highShelf;
    float mSampleRate;
};

// ============================================================================
// Noise Gate
// ============================================================================
class NoiseGate {
public:
    NoiseGate() : mThresholdLinear(0.005f), mEnvelope(0.0f), mGain(1.0f),
                  mAttackCoeff(0.1f), mReleaseCoeff(0.002f), mEnabled(true) {}

    void setSampleRate(float sampleRate) {
        // Fast attack ~2ms, release ~50ms
        mAttackCoeff = 1.0f - std::exp(-1.0f / (sampleRate * 0.002f));
        mReleaseCoeff = 1.0f - std::exp(-1.0f / (sampleRate * 0.050f));
    }

    void setThresholdDb(float thresholdDb) {
        mThresholdLinear = std::pow(10.0f, thresholdDb / 20.0f);
    }

    void setEnabled(bool enabled) {
        mEnabled = enabled;
    }

    inline float process(float in) {
        if (!mEnabled) return in;

        float absIn = std::fabs(in);
        if (absIn > mEnvelope) {
            mEnvelope += mAttackCoeff * (absIn - mEnvelope);
        } else {
            mEnvelope += mReleaseCoeff * (absIn - mEnvelope);
        }

        float targetGain = (mEnvelope > mThresholdLinear) ? 1.0f : 0.0f;
        if (targetGain > mGain) {
            mGain += mAttackCoeff * (targetGain - mGain);
        } else {
            mGain += mReleaseCoeff * (targetGain - mGain);
        }

        return in * mGain;
    }

private:
    float mThresholdLinear;
    float mEnvelope;
    float mGain;
    float mAttackCoeff;
    float mReleaseCoeff;
    bool mEnabled;
};

// ============================================================================
// Bus Compressor with Sidechain support and Gain Reduction Metering
// ============================================================================
class BusCompressor {
public:
    BusCompressor() : mThresholdDb(-20.0f), mRatio(3.0f), mAttackMs(15.0f),
                      mReleaseMs(100.0f), mMakeupGainDb(0.0f), mMakeupGainLinear(1.0f),
                      mEnvelopeDb(-100.0f), mGainReductionDb(0.0f), mEnabled(true),
                      mSampleRate(48000.0f) {
        updateCoeffs();
    }

    void init(float sampleRate) {
        mSampleRate = sampleRate;
        updateCoeffs();
    }

    void configure(bool enabled, float thresholdDb, float ratio, float attackMs, float releaseMs, float makeupGainDb) {
        mEnabled = enabled;
        mThresholdDb = thresholdDb;
        mRatio = std::max(1.0f, ratio);
        mAttackMs = std::max(0.1f, attackMs);
        mReleaseMs = std::max(1.0f, releaseMs);
        mMakeupGainDb = makeupGainDb;
        mMakeupGainLinear = std::pow(10.0f, makeupGainDb / 20.0f);
        updateCoeffs();
    }

    inline float process(float input, float sidechainInput) {
        if (!mEnabled) {
            mGainReductionDb = 0.0f;
            return input;
        }

        float scAbs = std::fabs(sidechainInput);
        float scDb = (scAbs > 1e-6f) ? 20.0f * std::log10(scAbs) : -120.0f;

        // Detector smoothing
        if (scDb > mEnvelopeDb) {
            mEnvelopeDb += mAttackCoeff * (scDb - mEnvelopeDb);
        } else {
            mEnvelopeDb += mReleaseCoeff * (scDb - mEnvelopeDb);
        }

        // Gain computer
        float overDb = mEnvelopeDb - mThresholdDb;
        float grDb = 0.0f;
        if (overDb > 0.0f) {
            grDb = overDb * (1.0f - 1.0f / mRatio);
        }
        mGainReductionDb = grDb;

        float compressionGain = std::pow(10.0f, -grDb / 20.0f);
        return input * compressionGain * mMakeupGainLinear;
    }

    float getGainReductionDb() const {
        return mGainReductionDb;
    }

private:
    void updateCoeffs() {
        mAttackCoeff = 1.0f - std::exp(-1.0f / (mSampleRate * (mAttackMs * 0.001f)));
        mReleaseCoeff = 1.0f - std::exp(-1.0f / (mSampleRate * (mReleaseMs * 0.001f)));
    }

    float mThresholdDb;
    float mRatio;
    float mAttackMs;
    float mReleaseMs;
    float mMakeupGainDb;
    float mMakeupGainLinear;
    float mEnvelopeDb;
    float mGainReductionDb;
    float mAttackCoeff;
    float mReleaseCoeff;
    bool mEnabled;
    float mSampleRate;
};

// ============================================================================
// True Stereo Reverb with Mid-Side Separation
// Comb & All-pass filter Schroeder model with Center Dry + Wide L/R Wet
// ============================================================================
class CombFilter {
public:
    CombFilter() : mBuffer(nullptr), mBufSize(0), mBufIdx(0), mFeedback(0.7f), mFilterStore(0.0f), mDamp(0.2f) {}

    void init(int size) {
        mBufSize = size;
        mBuffer = new float[size]();
        mBufIdx = 0;
        mFilterStore = 0.0f;
    }

    ~CombFilter() {
        delete[] mBuffer;
    }

    inline float process(float input) {
        float output = mBuffer[mBufIdx];
        mFilterStore = (output * (1.0f - mDamp)) + (mFilterStore * mDamp);
        mBuffer[mBufIdx] = input + (mFilterStore * mFeedback);
        if (++mBufIdx >= mBufSize) mBufIdx = 0;
        return output;
    }

    void setFeedback(float val) { mFeedback = val; }
    void setDamp(float val) { mDamp = val; }
    void clear() {
        if (mBuffer && mBufSize > 0) std::memset(mBuffer, 0, mBufSize * sizeof(float));
        mFilterStore = 0.0f;
    }

private:
    float* mBuffer;
    int mBufSize;
    int mBufIdx;
    float mFeedback;
    float mFilterStore;
    float mDamp;
};

class AllPassFilter {
public:
    AllPassFilter() : mBuffer(nullptr), mBufSize(0), mBufIdx(0), mFeedback(0.5f) {}

    void init(int size) {
        mBufSize = size;
        mBuffer = new float[size]();
        mBufIdx = 0;
    }

    ~AllPassFilter() {
        delete[] mBuffer;
    }

    inline float process(float input) {
        float bufOut = mBuffer[mBufIdx];
        float output = -input + bufOut;
        mBuffer[mBufIdx] = input + (bufOut * mFeedback);
        if (++mBufIdx >= mBufSize) mBufIdx = 0;
        return output;
    }

    void clear() {
        if (mBuffer && mBufSize > 0) std::memset(mBuffer, 0, mBufSize * sizeof(float));
    }

private:
    float* mBuffer;
    int mBufSize;
    int mBufIdx;
    float mFeedback;
};

class MidSideStereoReverb {
public:
    static const int NUM_COMBS = 8;
    static const int NUM_ALLPASS = 4;

    MidSideStereoReverb() : mRoomSize(0.75f), mDamping(0.25f), mWetLevel(0.35f),
                            mDryLevel(1.0f), mWidth(1.2f), mCenterClear(true),
                            mEnabled(true), mInitialized(false) {}

    void init(float sampleRate) {
        float scale = sampleRate / 44100.0f;
        int combTuningL[NUM_COMBS] = {1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617};
        int combTuningR[NUM_COMBS] = {1139, 1211, 1300, 1379, 1445, 1514, 1580, 1640};
        int allPassTuning[NUM_ALLPASS] = {556, 441, 341, 225};

        for (int i = 0; i < NUM_COMBS; ++i) {
            combsL[i].init(static_cast<int>(combTuningL[i] * scale));
            combsR[i].init(static_cast<int>(combTuningR[i] * scale));
        }

        for (int i = 0; i < NUM_ALLPASS; ++i) {
            allPassL[i].init(static_cast<int>(allPassTuning[i] * scale));
            allPassR[i].init(static_cast<int>((allPassTuning[i] + 23) * scale));
        }

        updateParams();
        mInitialized = true;
    }

    void configure(bool enabled, float roomSize, float damping, float wetLevel, float dryLevel, float width, bool centerClear) {
        mEnabled = enabled;
        mRoomSize = std::clamp(roomSize, 0.0f, 0.98f);
        mDamping = std::clamp(damping, 0.0f, 1.0f);
        mWetLevel = std::max(0.0f, wetLevel);
        mDryLevel = std::max(0.0f, dryLevel);
        mWidth = std::clamp(width, 0.0f, 2.5f);
        mCenterClear = centerClear;
        updateParams();
    }

    // Process mono vocal into True Stereo with Mid-Side Separation
    inline void process(float inL, float inR, float& outL, float& outR) {
        if (!mEnabled || !mInitialized) {
            outL = inL;
            outR = inR;
            return;
        }

        float monoIn = (inL + inR) * 0.5f;

        // Comb filters
        float wetL = 0.0f;
        float wetR = 0.0f;
        for (int i = 0; i < NUM_COMBS; ++i) {
            wetL += combsL[i].process(monoIn);
            wetR += combsR[i].process(monoIn);
        }

        // All-pass filters
        for (int i = 0; i < NUM_ALLPASS; ++i) {
            wetL = allPassL[i].process(wetL);
            wetR = allPassR[i].process(wetR);
        }

        // Mid-Side processing on the wet reverb signal
        float midWet = (wetL + wetR) * 0.5f;
        float sideWet = (wetL - wetR) * 0.5f;

        // Apply stereo width to wet reflections
        float widenedSideWet = sideWet * mWidth;

        // Center Clear:
        // When enabled, the dry signal is locked solidly at Center (L=Mid, R=Mid),
        // and the Mid wet reverb is subtly attenuated in the center so the dry vocal
        // cuts through crystal-clear without phase smearing!
        float dryMid = monoIn * mDryLevel;
        float finalMid = mCenterClear ? (dryMid + midWet * 0.5f * mWetLevel) : (dryMid + midWet * mWetLevel);
        float finalSide = (widenedSideWet * mWetLevel);

        outL = finalMid + finalSide;
        outR = finalMid - finalSide;
    }

private:
    void updateParams() {
        for (int i = 0; i < NUM_COMBS; ++i) {
            combsL[i].setFeedback(mRoomSize);
            combsR[i].setFeedback(mRoomSize);
            combsL[i].setDamp(mDamping);
            combsR[i].setDamp(mDamping);
        }
    }

    CombFilter combsL[NUM_COMBS];
    CombFilter combsR[NUM_COMBS];
    AllPassFilter allPassL[NUM_ALLPASS];
    AllPassFilter allPassR[NUM_ALLPASS];

    float mRoomSize;
    float mDamping;
    float mWetLevel;
    float mDryLevel;
    float mWidth;
    bool mCenterClear;
    bool mEnabled;
    bool mInitialized;
};

// ============================================================================
// Brickwall Limiter (-1.0 dBFS ceiling with lookahead-free soft knee)
// ============================================================================
class BrickwallLimiter {
public:
    BrickwallLimiter() : mCeilingLinear(0.89125f), mGain(1.0f), mReleaseCoeff(0.005f),
                        mGainReduction(0.0f), mEnabled(true) {}

    void init(float sampleRate) {
        // Fast release ~25ms
        mReleaseCoeff = 1.0f - std::exp(-1.0f / (sampleRate * 0.025f));
    }

    void configure(bool enabled, float ceilingDb = -1.0f) {
        mEnabled = enabled;
        mCeilingLinear = std::pow(10.0f, ceilingDb / 20.0f);
    }

    inline void process(float& left, float& right) {
        if (!mEnabled) {
            mGainReduction = 0.0f;
            return;
        }

        float peak = std::max(std::fabs(left), std::fabs(right));
        float targetGain = 1.0f;

        if (peak > mCeilingLinear && peak > 1e-6f) {
            targetGain = mCeilingLinear / peak;
        }

        if (targetGain < mGain) {
            // Instant attack to prevent clipping
            mGain = targetGain;
        } else {
            // Smooth release
            mGain += mReleaseCoeff * (targetGain - mGain);
        }

        mGainReduction = 1.0f - mGain;

        left *= mGain;
        right *= mGain;

        // Soft clip safety net in case of extreme transient
        if (left > mCeilingLinear) left = mCeilingLinear;
        else if (left < -mCeilingLinear) left = -mCeilingLinear;

        if (right > mCeilingLinear) right = mCeilingLinear;
        else if (right < -mCeilingLinear) right = -mCeilingLinear;
    }

    float getGainReduction() const {
        return mGainReduction;
    }

private:
    float mCeilingLinear;
    float mGain;
    float mReleaseCoeff;
    float mGainReduction;
    bool mEnabled;
};

#endif // DSP_PROCESSOR_H
