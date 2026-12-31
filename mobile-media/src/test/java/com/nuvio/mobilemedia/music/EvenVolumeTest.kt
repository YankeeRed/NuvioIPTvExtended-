/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import android.app.Application
import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.test.core.app.ApplicationProvider
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class EvenVolumeTest {
    private val rate = 44_100
    private val levels = SongLevels(ApplicationProvider.getApplicationContext<Application>().getSharedPreferences("levels_test", Context.MODE_PRIVATE))

    private fun tone(loud: Double, seconds: Int): ByteBuffer = ByteBuffer.allocateDirect(rate * seconds * 4).order(ByteOrder.nativeOrder()).apply {
        repeat(rate * seconds) { i -> val v = (loud * 32767 * sin(2 * PI * 440 * i / rate)).toInt().toShort(); putShort(v); putShort(v) }
        flip()
    }

    /** The level of the last second that comes out, in dB. */
    private fun EvenVolume.play(sound: ByteBuffer): Double {
        // A tenth of a second at a time, like a player does.
        val last = ArrayDeque<Double>()
        while (sound.hasRemaining()) {
            val piece = sound.slice().order(ByteOrder.nativeOrder()).apply { limit(minOf(rate / 10 * 4, remaining())) }
            sound.position(sound.position() + piece.remaining())
            queueInput(piece)
            val out = getOutput()
            var sum = 0.0
            val count = out.remaining() / 2
            while (out.hasRemaining()) { val v = out.getShort() / 32768.0; sum += v * v }
            last.addLast(sum / count)
            if (last.size > 10) last.removeFirst()
        }
        return 10 * log10(last.average())
    }

    private fun processor(on: Boolean = true) = EvenVolume(levels) { on }.apply {
        configure(AudioProcessor.AudioFormat(rate, 2, C.ENCODING_PCM_16BIT))
        flush()
    }

    @Test
    fun aLoudAndAQuietSongEndUpTheSame() {
        val loud = processor().run { song("loud"); play(tone(.9, 20)) }
        val quiet = processor().run { song("quiet"); play(tone(.12, 20)) }
        assertTrue("$loud against $quiet", abs(loud - quiet) < 1.5)
    }

    @Test
    fun aKnownSongStartsRight() {
        assertNull(levels.of("again"))
        processor().run { song("again"); play(tone(.9, 40)) }
        assertNotNull(levels.of("again"))
        val again = processor()
        again.song("again")
        val first = again.play(tone(.9, 1))
        assertEquals(-16.0, first, 1.0)
    }

    @Test
    fun switchedOffNothingChanges() {
        val sound = tone(.5, 2)
        val copy = ByteArray(sound.remaining()).also { sound.duplicate().get(it) }
        val same = processor(on = false)
        same.song("off")
        same.queueInput(sound)
        val out = same.getOutput()
        assertEquals(copy.toList(), ByteArray(out.remaining()).also { out.get(it) }.toList())
    }

    @Test
    fun blendedSongsAreAsLoudTogetherAsOne() {
        for (at in listOf(0f, .25f, .5f, .8f, 1f)) assertEquals(1f, fadeIn(at) * fadeIn(at) + fadeIn(1 - at) * fadeIn(1 - at), .001f)
    }
}
