package com.example.engine.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.example.domain.model.AudioFilterType
import com.example.domain.model.VoiceEffectType
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Pure PCM DSP processor implementing distinct voice character transformations
 * and 12 studio/creative audio effect filters. Works identically in live ExoPlayer
 * preview and offline WAV export mixing.
 */
class VoiceFilterDsp(
    private val sampleRate: Int = 44_100,
    private val channels: Int = 2
) {
    private val safeRate = sampleRate.coerceAtLeast(8_000).toFloat()
    private val safeChannels = channels.coerceIn(1, 2)

    @Volatile
    var voiceEffect: VoiceEffectType = VoiceEffectType.NONE

    @Volatile
    var audioFilter: AudioFilterType = AudioFilterType.NONE

    // Filter state per channel
    private val lpState1 = FloatArray(2)
    private val lpState2 = FloatArray(2)
    private val hpState1 = FloatArray(2)
    private val prevIn = FloatArray(2)
    private val bassLp = FloatArray(2)

    // Delay / echo buffer (max 650ms)
    private val maxDelaySamples = (safeRate * 0.65f).toInt().coerceAtLeast(1024)
    private val delayBufL = FloatArray(maxDelaySamples)
    private val delayBufR = FloatArray(maxDelaySamples)
    private var delayWriteIdx = 0

    // Modulation & vinyl state
    private var phase = 0.0
    private var lfoPhase = 0.0
    private var sampleCounter = 0L
    private val crushHold = FloatArray(2)
    private var rngState = 0x12345678

    fun isActive(): Boolean = voiceEffect != VoiceEffectType.NONE || audioFilter != AudioFilterType.NONE

    fun reset() {
        lpState1.fill(0f)
        lpState2.fill(0f)
        hpState1.fill(0f)
        prevIn.fill(0f)
        bassLp.fill(0f)
        delayBufL.fill(0f)
        delayBufR.fill(0f)
        crushHold.fill(0f)
        delayWriteIdx = 0
        phase = 0.0
        lfoPhase = 0.0
        sampleCounter = 0L
    }

    private fun onePoleAlpha(cutoffHz: Float): Float {
        val rc = 1f / (2f * PI.toFloat() * cutoffHz.coerceIn(20f, safeRate * 0.45f))
        val dt = 1f / safeRate
        return (dt / (rc + dt)).coerceIn(0.001f, 1f)
    }

    private fun nextPseudoRandom(): Float {
        var x = rngState
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        rngState = x
        return ((x and 0xFFFF) / 32768f) - 1f
    }

    /**
     * Processes one interleaved frame (length == [channels]) in normalized [-1f..1f] range in place.
     */
    fun processFrameInPlace(frame: FloatArray) {
        val vfx = voiceEffect
        val afx = audioFilter
        if (vfx == VoiceEffectType.NONE && afx == AudioFilterType.NONE) return

        val twoPiOverSr = (2.0 * PI) / safeRate.toDouble()
        phase += twoPiOverSr
        lfoPhase += twoPiOverSr
        sampleCounter++

        val modRingRobot = sin(phase * 58.0).toFloat()
        val modAlien = sin(phase * 24.0 + 1.8 * sin(lfoPhase * 4.5)).toFloat()
        val modElectric = (if (sin(phase * 85.0) >= 0.0) 1f else -1f) * 0.35f + 0.65f * sin(phase * 170.0).toFloat()
        val modTremoloOld = 0.86f + 0.14f * sin(lfoPhase * 6.2).toFloat()
        val modFunny = 0.80f + 0.25f * sin(lfoPhase * 11.0).toFloat()
        val modGhost = 0.78f + 0.22f * sin(lfoPhase * 2.1).toFloat()

        // 1. Voice character coloring
        for (ch in 0 until min(safeChannels, frame.size)) {
            var s = frame[ch]
            when (vfx) {
                VoiceEffectType.ROBOT -> {
                    s = s * (0.35f + 0.65f * modRingRobot)
                    s = (s * 4f).roundToInt() / 4f
                }
                VoiceEffectType.ALIEN -> {
                    s = s * (0.30f + 0.70f * modAlien)
                }
                VoiceEffectType.ELECTRIC -> {
                    val buzz = s * modElectric
                    s = tanh((buzz * 1.9f).toDouble()).toFloat() * 0.85f
                }
                VoiceEffectType.GHOST -> {
                    s *= modGhost
                }
                VoiceEffectType.OLD_MAN, VoiceEffectType.OLD_WOMAN -> {
                    s *= modTremoloOld
                }
                VoiceEffectType.FUNNY -> {
                    s *= modFunny
                }
                VoiceEffectType.ECHO -> Unit // handled by shared delay line below
                else -> Unit
            }

            // 2. Audio effect filters
            when (afx) {
                AudioFilterType.STUDIO -> {
                    val hpA = onePoleAlpha(95f)
                    hpState1[ch] = hpA * (hpState1[ch] + s - prevIn[ch])
                    prevIn[ch] = s
                    val crisp = s + (s - lpState1[ch]) * 0.28f
                    lpState1[ch] += onePoleAlpha(4200f) * (s - lpState1[ch])
                    s = (hpState1[ch] * 0.25f + crisp * 0.75f)
                    s = tanh((s * 1.25f).toDouble()).toFloat() * 0.92f
                }
                AudioFilterType.TELEPHONE -> {
                    // Narrow bandpass 340Hz - 3200Hz + slight saturation
                    val hpA = onePoleAlpha(340f)
                    hpState1[ch] = hpA * (hpState1[ch] + s - prevIn[ch])
                    prevIn[ch] = s
                    val lpA = onePoleAlpha(3200f)
                    lpState1[ch] += lpA * (hpState1[ch] - lpState1[ch])
                    s = tanh((lpState1[ch] * 1.75f).toDouble()).toFloat() * 0.95f
                }
                AudioFilterType.RADIO -> {
                    val hpA = onePoleAlpha(480f)
                    hpState1[ch] = hpA * (hpState1[ch] + s - prevIn[ch])
                    prevIn[ch] = s
                    val lpA = onePoleAlpha(2700f)
                    lpState1[ch] += lpA * (hpState1[ch] - lpState1[ch])
                    val hiss = nextPseudoRandom() * 0.012f
                    s = tanh((lpState1[ch] * 2.1f).toDouble()).toFloat() * 0.92f + hiss
                }
                AudioFilterType.MEGAPHONE -> {
                    val hpA = onePoleAlpha(620f)
                    hpState1[ch] = hpA * (hpState1[ch] + s - prevIn[ch])
                    prevIn[ch] = s
                    val lpA = onePoleAlpha(2400f)
                    lpState1[ch] += lpA * (hpState1[ch] - lpState1[ch])
                    s = tanh((lpState1[ch] * 3.1f).toDouble()).toFloat() * 0.9f
                }
                AudioFilterType.UNDERWATER -> {
                    val lpA = onePoleAlpha(420f)
                    lpState1[ch] += lpA * (s - lpState1[ch])
                    lpState2[ch] += lpA * (lpState1[ch] - lpState2[ch])
                    val wobble = 0.85f + 0.15f * sin(lfoPhase * 1.8).toFloat()
                    s = lpState2[ch] * wobble * 1.15f
                }
                AudioFilterType.LO_FI -> {
                    val holdStep = max(2, (safeRate / 10_000f).roundToInt())
                    if (sampleCounter % holdStep == 0L) {
                        crushHold[ch] = (s * 18f).roundToInt() / 18f
                    }
                    val lpA = onePoleAlpha(3600f)
                    lpState1[ch] += lpA * (crushHold[ch] - lpState1[ch])
                    s = lpState1[ch] * 0.95f
                }
                AudioFilterType.BASS_BOOST -> {
                    val lpA = onePoleAlpha(190f)
                    bassLp[ch] += lpA * (s - bassLp[ch])
                    s = s * 0.82f + bassLp[ch] * 1.35f
                    s = tanh((s * 1.1f).toDouble()).toFloat() * 0.95f
                }
                AudioFilterType.TREBLE_CRISP -> {
                    val lpA = onePoleAlpha(2200f)
                    lpState1[ch] += lpA * (s - lpState1[ch])
                    val high = s - lpState1[ch]
                    s = s * 0.86f + high * 1.15f
                }
                AudioFilterType.VINYL -> {
                    val lpA = onePoleAlpha(4600f)
                    lpState1[ch] += lpA * (s - lpState1[ch])
                    val crackle = if ((sampleCounter * 1103515245L + 12345L) and 0x7FFFL < 4L) {
                        nextPseudoRandom() * 0.16f
                    } else {
                        nextPseudoRandom() * 0.008f
                    }
                    s = lpState1[ch] + crackle
                }
                else -> Unit
            }

            frame[ch] = s.coerceIn(-1f, 1f)
        }

        // 3. Delay / Reverb tail for Echo, Ghost, Concert Hall, Cave Echo
        val delayMs: Float
        val feedback: Float
        val wet: Float
        when {
            afx == AudioFilterType.CAVE_ECHO -> {
                delayMs = 460f; feedback = 0.52f; wet = 0.45f
            }
            afx == AudioFilterType.CONCERT_HALL -> {
                delayMs = 210f; feedback = 0.36f; wet = 0.32f
            }
            vfx == VoiceEffectType.GHOST -> {
                delayMs = 310f; feedback = 0.48f; wet = 0.42f
            }
            vfx == VoiceEffectType.ECHO -> {
                delayMs = 260f; feedback = 0.42f; wet = 0.38f
            }
            else -> {
                delayMs = 0f; feedback = 0f; wet = 0f
            }
        }

        if (delayMs > 0f) {
            val dSamples = ((delayMs / 1000f) * safeRate).toInt().coerceIn(1, maxDelaySamples - 1)
            val readIdx = (delayWriteIdx - dSamples + maxDelaySamples) % maxDelaySamples
            val dL = delayBufL[readIdx]
            val dR = if (safeChannels > 1) delayBufR[readIdx] else dL
            val inL = frame[0]
            val inR = if (frame.size > 1) frame[1] else inL

            delayBufL[delayWriteIdx] = (inL + dL * feedback).coerceIn(-1f, 1f)
            delayBufR[delayWriteIdx] = (inR + dR * feedback).coerceIn(-1f, 1f)
            delayWriteIdx = (delayWriteIdx + 1) % maxDelaySamples

            frame[0] = (inL * (1f - wet * 0.35f) + dL * wet).coerceIn(-1f, 1f)
            if (frame.size > 1) {
                frame[1] = (inR * (1f - wet * 0.35f) + dR * wet).coerceIn(-1f, 1f)
            }
        }
    }
}

/**
 * Media3 [BaseAudioProcessor] wrapping [VoiceFilterDsp] for real-time ExoPlayer preview.
 */
@OptIn(UnstableApi::class)
class VoiceFilterAudioProcessor : BaseAudioProcessor() {

    @Volatile
    private var voiceEffect: VoiceEffectType = VoiceEffectType.NONE

    @Volatile
    private var audioFilter: AudioFilterType = AudioFilterType.NONE

    @Volatile
    private var dsp: VoiceFilterDsp? = null

    private var frameScratch = FloatArray(2)

    fun updateSettings(voiceEffect: VoiceEffectType, audioFilter: AudioFilterType) {
        this.voiceEffect = voiceEffect
        this.audioFilter = audioFilter
        dsp?.let {
            it.voiceEffect = voiceEffect
            it.audioFilter = audioFilter
        }
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        val ch = inputAudioFormat.channelCount.coerceIn(1, 2)
        frameScratch = FloatArray(ch)
        dsp = VoiceFilterDsp(inputAudioFormat.sampleRate, ch).also {
            it.voiceEffect = voiceEffect
            it.audioFilter = audioFilter
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val activeDsp = dsp
        val channels = inputAudioFormat.channelCount.coerceIn(1, 2)
        val out = replaceOutputBuffer(remaining)

        if (activeDsp == null || !activeDsp.isActive()) {
            out.put(inputBuffer)
            out.flip()
            return
        }

        val frameBytes = channels * 2
        while (inputBuffer.remaining() >= frameBytes) {
            for (ch in 0 until channels) {
                frameScratch[ch] = inputBuffer.getShort() / 32768f
            }
            activeDsp.processFrameInPlace(frameScratch)
            for (ch in 0 until channels) {
                val sample = (frameScratch[ch] * 32767f).roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                out.putShort(sample.toShort())
            }
        }
        while (inputBuffer.hasRemaining()) {
            out.put(inputBuffer.get())
        }
        out.flip()
    }

    override fun onFlush() {
        dsp?.reset()
    }

    override fun onReset() {
        dsp = null
        frameScratch = FloatArray(2)
    }
}
