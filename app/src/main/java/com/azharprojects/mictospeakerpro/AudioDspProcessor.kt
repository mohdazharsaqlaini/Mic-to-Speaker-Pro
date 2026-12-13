package com.azharprojects.mictospeakerpro

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class NoiseReductionMode {
    OFF, NORMAL, STRONG
}

enum class VoiceEffectMode {
    NORMAL, DEEP_BASS, HIGH_PITCH, ROBOT
}

class AudioDspProcessor(private val sampleRate: Int = 48000) {

    @Volatile
    var gain: Float = 1.0f

    @Volatile
    var noiseMode: NoiseReductionMode = NoiseReductionMode.NORMAL

    @Volatile
    var voiceMode: VoiceEffectMode = VoiceEffectMode.NORMAL

    @Volatile
    var feedbackGuardEnabled: Boolean = true

    @Volatile
    var echoEnabled: Boolean = false

    @Volatile
    var echoDelayMs: Int = 220

    @Volatile
    var echoFeedback: Float = 0.35f

    private val maxDelaySamples = (sampleRate * 0.6f).toInt()
    private val echoBuffer = FloatArray(maxDelaySamples)
    private var echoWriteIndex = 0

    // Pitch shifter ring buffer (4096 samples)
    private val pitchBufSize = 4096
    private val pitchBuffer = FloatArray(pitchBufSize)
    private var pitchWritePos = 0
    private var pitchReadPos = 0f
    private var robotPhase = 0.0

    private var prevSample = 0f
    private var envelope = 0f

    fun reset() {
        echoBuffer.fill(0f)
        pitchBuffer.fill(0f)
        echoWriteIndex = 0
        pitchWritePos = 0
        pitchReadPos = 0f
        robotPhase = 0.0
        prevSample = 0f
        envelope = 0f
    }

    fun processBuffer(buffer: ShortArray, count: Int, isMuted: Boolean): Float {
        if (isMuted) {
            for (i in 0 until count) {
                buffer[i] = 0
            }
            return 0f
        }

        val delaySamples = ((echoDelayMs / 1000f) * sampleRate)
            .toInt()
            .coerceIn(1, maxDelaySamples - 1)

        val noiseThreshold = when (noiseMode) {
            NoiseReductionMode.OFF -> 0f
            NoiseReductionMode.NORMAL -> 320f
            NoiseReductionMode.STRONG -> 850f
        }

        val pitchRatio = when (voiceMode) {
            VoiceEffectMode.DEEP_BASS -> 0.78f
            VoiceEffectMode.HIGH_PITCH -> 1.32f
            else -> 1.0f
        }

        var peak = 0

        for (i in 0 until count) {
            var sample = buffer[i].toFloat()

            // 1. Noise Reduction
            if (noiseThreshold > 0f) {
                val absVal = abs(sample)
                envelope = 0.92f * envelope + 0.08f * absVal
                if (envelope < noiseThreshold) {
                    val attenuation = (envelope / noiseThreshold).coerceIn(0.05f, 1.0f)
                    sample *= attenuation
                }
            }

            // 2. Voice Changer (Pitch Shift / Robot Modulation)
            if (voiceMode == VoiceEffectMode.DEEP_BASS || voiceMode == VoiceEffectMode.HIGH_PITCH) {
                pitchBuffer[pitchWritePos] = sample
                val idx0 = pitchReadPos.toInt() and (pitchBufSize - 1)
                val idx1 = (idx0 + 1) and (pitchBufSize - 1)
                val frac = pitchReadPos - pitchReadPos.toInt()
                sample = pitchBuffer[idx0] * (1f - frac) + pitchBuffer[idx1] * frac

                pitchWritePos = (pitchWritePos + 1) and (pitchBufSize - 1)
                pitchReadPos += pitchRatio
                if (pitchReadPos >= pitchBufSize) pitchReadPos -= pitchBufSize
            } else if (voiceMode == VoiceEffectMode.ROBOT) {
                val mod = sin(2.0 * Math.PI * 55.0 * robotPhase / sampleRate).toFloat()
                sample *= (0.65f + 0.35f * mod)
                robotPhase += 1.0
            }

            // 3. Apply Mic Gain
            sample *= gain

            // 4. Feedback Guard
            if (feedbackGuardEnabled) {
                sample = 0.72f * sample + 0.28f * prevSample
            }
            prevSample = sample

            // 5. Real-time Echo / Reverb
            if (echoEnabled) {
                var readIndex = echoWriteIndex - delaySamples
                if (readIndex < 0) readIndex += maxDelaySamples

                val delayedSample = echoBuffer[readIndex]
                val wetOutput = sample + (delayedSample * echoFeedback)

                echoBuffer[echoWriteIndex] = (sample + delayedSample * (echoFeedback * 0.85f))
                    .coerceIn(-32768f, 32767f)

                echoWriteIndex++
                if (echoWriteIndex >= maxDelaySamples) echoWriteIndex = 0
                sample = wetOutput
            } else {
                echoBuffer[echoWriteIndex] = 0f
                echoWriteIndex = (echoWriteIndex + 1) % maxDelaySamples
            }

            // 6. Soft Limiter
            val limited = min(32767, max(-32768, sample.toInt()))
            buffer[i] = limited.toShort()

            val absOut = abs(limited)
            if (absOut > peak) peak = absOut
        }

        return min(1.0f, peak / 32768f)
    }
}
