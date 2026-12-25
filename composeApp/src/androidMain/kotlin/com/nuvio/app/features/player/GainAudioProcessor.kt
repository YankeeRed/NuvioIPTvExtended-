@file:androidx.annotation.OptIn(UnstableApi::class)

package com.nuvio.app.features.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.tanh

/**
 * Boosts 16-bit and float PCM by the amplification [gainDbProvider] returns. A limiter turns the
 * boost down for passages with no room left and the last peaks are rounded off, so quiet dialogue
 * gets all of it and loud scenes get louder without crackling. It stays active for PCM even at
 * 0 dB, where it only copies, so a new gain applies to the next buffer without reconfiguring the
 * audio sink. Encoded passthrough audio is left alone.
 */
internal class GainAudioProcessor(
    private val gainDbProvider: () -> Int,
) : BaseAudioProcessor() {

    private var appliedDb = AUDIO_AMPLIFICATION_MIN_DB
    private var scale = 1f
    private val limiter = PeakLimiter(ceiling = LIMITER_CEILING)
    private var frame = FloatArray(0)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        return when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT,
            C.ENCODING_PCM_FLOAT -> inputAudioFormat
            else -> AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return

        val gainDb = gainDbProvider()
        if (gainDb != appliedDb) {
            appliedDb = gainDb
            scale = audioAmplificationGain(gainDb).toFloat()
        }

        val outputBuffer = replaceOutputBuffer(inputBuffer.remaining())
        if (scale == 1f || inputAudioFormat.channelCount <= 0) {
            outputBuffer.put(inputBuffer)
        } else {
            boost(inputBuffer, outputBuffer)
        }
        outputBuffer.flip()
    }

    private fun boost(inputBuffer: ByteBuffer, outputBuffer: ByteBuffer) {
        inputBuffer.order(ByteOrder.nativeOrder())
        outputBuffer.order(ByteOrder.nativeOrder())
        limiter.configure(inputAudioFormat.sampleRate)
        val channels = inputAudioFormat.channelCount
        if (frame.size != channels) frame = FloatArray(channels)
        val isFloat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val frameBytes = channels * if (isFloat) 4 else 2

        while (inputBuffer.remaining() >= frameBytes) {
            var peak = 0f
            for (channel in 0 until channels) {
                val sample = (if (isFloat) inputBuffer.float else inputBuffer.short / PCM16_SCALE) * scale
                frame[channel] = if (sample.isFinite()) sample else 0f
                peak = max(peak, abs(frame[channel]))
            }
            // One gain for all channels keeps the stereo image.
            val limit = limiter.gainFor(peak)
            for (channel in 0 until channels) {
                val processed = roundOff(frame[channel] * limit)
                if (isFloat) {
                    outputBuffer.putFloat(processed)
                } else {
                    outputBuffer.putShort(
                        (processed * PCM16_SCALE).roundToInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            .toShort(),
                    )
                }
            }
        }

        if (inputBuffer.hasRemaining()) {
            outputBuffer.put(inputBuffer)
        }
    }

    override fun onFlush() = limiter.reset()

    override fun onReset() = limiter.reset()

    internal companion object {
        private const val PCM16_SCALE = 32768f
        // Above full scale: what is left over is rounded off instead of held back.
        private const val LIMITER_CEILING = 1.8f
        private const val KNEE = 0.6f
        private const val HEADROOM = 0.38f

        /** Unchanged up to [KNEE], then bends toward, and never reaches, full scale. */
        internal fun roundOff(sample: Float): Float {
            val level = abs(sample)
            if (level <= KNEE) return sample
            val bent = KNEE + HEADROOM * tanh((level - KNEE) / HEADROOM)
            return if (sample < 0f) -bent else bent
        }
    }
}
