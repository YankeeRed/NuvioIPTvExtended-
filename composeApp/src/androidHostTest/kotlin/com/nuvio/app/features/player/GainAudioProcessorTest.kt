package com.nuvio.app.features.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GainAudioProcessorTest {
    @Test
    fun `quiet dialogue gets the whole boost`() {
        val input = sine(peakDb = -30f)
        assertEquals(18f, rmsDb(boost(18, input)) - rmsDb(input), 0.2f)
    }

    @Test
    fun `loud sound still gets louder and never passes full scale`() {
        listOf(-12f, -6f, 0f).forEach { peak ->
            val input = sine(peak)
            val output = boost(18, input)
            assertTrue(output.all { abs(it) < 1f }, "$peak dB")
            assertTrue(rmsDb(output) - rmsDb(input) > 1f, "$peak dB")
        }
    }

    @Test
    fun `no boost copies the sound`() {
        val input = sine(peakDb = -3f)
        assertContentEquals(input, boost(0, input))
    }

    private fun sine(peakDb: Float) = FloatArray(9_600) { 10f.pow(peakDb / 20f) * sin(2 * PI * 440 * it / 48_000).toFloat() }

    private fun rmsDb(samples: FloatArray) = 20f * log10(sqrt(samples.sumOf { (it * it).toDouble() } / samples.size)).toFloat()

    private fun boost(db: Int, samples: FloatArray): FloatArray {
        val processor = GainAudioProcessor { db }
        processor.configure(AudioProcessor.AudioFormat(48_000, 1, C.ENCODING_PCM_FLOAT))
        processor.flush()
        val input = ByteBuffer.allocateDirect(samples.size * 4).order(ByteOrder.nativeOrder())
        samples.forEach(input::putFloat)
        input.flip()
        processor.queueInput(input)
        val output = processor.output.order(ByteOrder.nativeOrder())
        return FloatArray(output.remaining() / 4) { output.float }
    }
}
