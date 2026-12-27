#ifndef POLY_SYNTH_H
#define POLY_SYNTH_H

#include <cmath>
#include <atomic>
#include <algorithm>
#include "DspProcessor.h"

// ============================================================================
// 8-Voice Polyphonic Virtual Instrument Synthesizer
// Lock-free, real-time safe for live MIDI performance
// ============================================================================

enum WaveformType {
    WAVE_SINE = 0,
    WAVE_SAW = 1,
    WAVE_SQUARE = 2,
    WAVE_TRIANGLE = 3
};

enum EnvelopeState {
    ENV_IDLE = 0,
    ENV_ATTACK,
    ENV_DECAY,
    ENV_SUSTAIN,
    ENV_RELEASE
};

struct SynthVoice {
    bool active = false;
    int noteNumber = -1;
    float velocity = 0.0f;
    float phase = 0.0f;
    float phaseIncrement = 0.0f;
    uint32_t noteAge = 0;

    // ADSR State
    EnvelopeState envState = ENV_IDLE;
    float envLevel = 0.0f;

    // Per-voice filter
    BiquadFilter filter;

    void reset() {
        active = false;
        noteNumber = -1;
        velocity = 0.0f;
        phase = 0.0f;
        phaseIncrement = 0.0f;
        envState = ENV_IDLE;
        envLevel = 0.0f;
        filter.reset();
    }
};

class PolySynth {
public:
    static const int MAX_VOICES = 8;

    PolySynth() : mSampleRate(48000.0f), mWaveform(WAVE_SAW),
                  mAttackMs(10.0f), mDecayMs(150.0f), mSustainLevel(0.7f), mReleaseMs(300.0f),
                  mFilterCutoff(4500.0f), mMasterGain(0.7f), mAgeCounter(0) {
        for (int i = 0; i < MAX_VOICES; ++i) {
            mVoices[i].reset();
        }
    }

    void init(float sampleRate) {
        mSampleRate = sampleRate;
        for (int i = 0; i < MAX_VOICES; ++i) {
            mVoices[i].filter.setSampleRate(sampleRate);
            mVoices[i].filter.configure(BiquadFilter::LOW_PASS, mFilterCutoff.load(), 0.0f, 1.0f);
        }
        updateEnvelopeCoefficients();
    }

    void setWaveform(int waveform) {
        mWaveform.store(std::clamp(waveform, 0, 3));
    }

    void setAdsr(float attackMs, float decayMs, float sustainLevel, float releaseMs) {
        mAttackMs.store(std::max(1.0f, attackMs));
        mDecayMs.store(std::max(5.0f, decayMs));
        mSustainLevel.store(std::clamp(sustainLevel, 0.0f, 1.0f));
        mReleaseMs.store(std::max(10.0f, releaseMs));
        updateEnvelopeCoefficients();
    }

    void setFilterCutoff(float cutoffHz) {
        mFilterCutoff.store(std::clamp(cutoffHz, 80.0f, 18000.0f));
        for (int i = 0; i < MAX_VOICES; ++i) {
            mVoices[i].filter.configure(BiquadFilter::LOW_PASS, mFilterCutoff.load(), 0.0f, 1.2f);
        }
    }

    void setMasterGain(float gain) {
        mMasterGain.store(std::max(0.0f, gain));
    }

    void noteOn(int noteNumber, float velocity) {
        if (noteNumber < 0 || noteNumber > 127) return;

        // Find existing voice with same note, or free voice, or steal oldest voice
        int voiceIndex = -1;
        uint32_t oldestAge = 0xFFFFFFFF;
        int oldestIndex = 0;

        for (int i = 0; i < MAX_VOICES; ++i) {
            if (mVoices[i].active && mVoices[i].noteNumber == noteNumber) {
                voiceIndex = i;
                break;
            }
            if (!mVoices[i].active && voiceIndex == -1) {
                voiceIndex = i;
            }
            if (mVoices[i].noteAge < oldestAge) {
                oldestAge = mVoices[i].noteAge;
                oldestIndex = i;
            }
        }

        if (voiceIndex == -1) {
            voiceIndex = oldestIndex; // Voice stealing
        }

        SynthVoice& voice = mVoices[voiceIndex];
        voice.active = true;
        voice.noteNumber = noteNumber;
        voice.velocity = std::clamp(velocity, 0.01f, 1.0f);
        voice.noteAge = ++mAgeCounter;

        // Calculate pitch frequency: f = 440 * 2^((note - 69) / 12)
        float freq = 440.0f * std::pow(2.0f, (noteNumber - 69.0f) / 12.0f);
        voice.phaseIncrement = (freq * 2.0f * (float)M_PI) / mSampleRate;

        // Reset phase gently if not active previously
        if (voice.envState == ENV_IDLE || voice.envState == ENV_RELEASE) {
            voice.phase = 0.0f;
            voice.envLevel = 0.0f;
        }
        voice.envState = ENV_ATTACK;
        voice.filter.configure(BiquadFilter::LOW_PASS, mFilterCutoff.load(), 0.0f, 1.2f);
    }

    void noteOff(int noteNumber) {
        for (int i = 0; i < MAX_VOICES; ++i) {
            if (mVoices[i].active && mVoices[i].noteNumber == noteNumber) {
                mVoices[i].envState = ENV_RELEASE;
            }
        }
    }

    void allNotesOff() {
        for (int i = 0; i < MAX_VOICES; ++i) {
            if (mVoices[i].active) {
                mVoices[i].envState = ENV_RELEASE;
            }
        }
    }

    // Render polyphonic audio into stereo buffer (interleaved or mixed)
    void render(float* buffer, int numFrames, int channels) {
        int wave = mWaveform.load();
        float attRate = mAttackRate;
        float decRate = mDecayRate;
        float susLvl = mSustainLevel.load();
        float relRate = mReleaseRate;
        float masterGain = mMasterGain.load();

        for (int f = 0; f < numFrames; ++f) {
            float sampleSum = 0.0f;

            for (int v = 0; v < MAX_VOICES; ++v) {
                SynthVoice& voice = mVoices[v];
                if (!voice.active) continue;

                // Envelope processing
                switch (voice.envState) {
                    case ENV_ATTACK:
                        voice.envLevel += attRate;
                        if (voice.envLevel >= 1.0f) {
                            voice.envLevel = 1.0f;
                            voice.envState = ENV_DECAY;
                        }
                        break;
                    case ENV_DECAY:
                        voice.envLevel -= decRate;
                        if (voice.envLevel <= susLvl) {
                            voice.envLevel = susLvl;
                            voice.envState = ENV_SUSTAIN;
                        }
                        break;
                    case ENV_SUSTAIN:
                        voice.envLevel = susLvl;
                        break;
                    case ENV_RELEASE:
                        voice.envLevel -= relRate;
                        if (voice.envLevel <= 0.0f) {
                            voice.envLevel = 0.0f;
                            voice.envState = ENV_IDLE;
                            voice.active = false;
                        }
                        break;
                    case ENV_IDLE:
                    default:
                        voice.active = false;
                        break;
                }

                if (!voice.active) continue;

                // Oscillator waveform generator
                float rawSample = 0.0f;
                float normPhase = voice.phase / (2.0f * (float)M_PI);

                switch (wave) {
                    case WAVE_SINE:
                        rawSample = std::sin(voice.phase);
                        break;
                    case WAVE_SAW:
                        // Sawtooth: 2 * (t - floor(t + 0.5))
                        rawSample = 2.0f * (normPhase - std::floor(normPhase + 0.5f));
                        break;
                    case WAVE_SQUARE:
                        rawSample = (std::sin(voice.phase) >= 0.0f) ? 0.7f : -0.7f;
                        break;
                    case WAVE_TRIANGLE: {
                        float tri = 2.0f * (normPhase - std::floor(normPhase + 0.5f));
                        rawSample = 2.0f * std::fabs(tri) - 1.0f;
                        break;
                    }
                }

                // Advance oscillator phase
                voice.phase += voice.phaseIncrement;
                if (voice.phase >= 2.0f * (float)M_PI) {
                    voice.phase -= 2.0f * (float)M_PI;
                }

                // Apply ADSR and velocity
                float voicedSample = rawSample * voice.envLevel * voice.velocity;

                // Apply per-voice Low-Pass Filter
                sampleSum += voice.filter.process(voicedSample);
            }

            sampleSum *= masterGain * 0.35f; // Headroom scaling for 8 polyphony

            // Accumulate into stereo buffer
            if (channels == 2) {
                buffer[f * 2]     += sampleSum;
                buffer[f * 2 + 1] += sampleSum;
            } else {
                buffer[f] += sampleSum;
            }
        }
    }

private:
    void updateEnvelopeCoefficients() {
        float attSamples = (mAttackMs.load() * 0.001f) * mSampleRate;
        float decSamples = (mDecayMs.load() * 0.001f) * mSampleRate;
        float relSamples = (mReleaseMs.load() * 0.001f) * mSampleRate;

        mAttackRate = (attSamples > 1.0f) ? (1.0f / attSamples) : 1.0f;
        mDecayRate = (decSamples > 1.0f) ? ((1.0f - mSustainLevel.load()) / decSamples) : 0.01f;
        mReleaseRate = (relSamples > 1.0f) ? (mSustainLevel.load() / relSamples) : 0.01f;
    }

    SynthVoice mVoices[MAX_VOICES];
    float mSampleRate;
    std::atomic<int> mWaveform;
    std::atomic<float> mAttackMs;
    std::atomic<float> mDecayMs;
    std::atomic<float> mSustainLevel;
    std::atomic<float> mReleaseMs;
    std::atomic<float> mFilterCutoff;
    std::atomic<float> mMasterGain;
    uint32_t mAgeCounter;

    float mAttackRate = 0.01f;
    float mDecayRate = 0.005f;
    float mReleaseRate = 0.002f;
};

#endif // POLY_SYNTH_H
