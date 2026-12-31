/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import android.content.Context
import android.content.SharedPreferences
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/** The level every song is brought to, how far it may be changed, and how fast (dB, dB a second). */
private const val TARGET_DB = -16f
private const val MOST_DOWN_DB = -12f
private const val MOST_UP_DB = 6f
private const val DB_A_SECOND = 3f

/** How loud a song is: the average over its parts, without its silences and quiet intros. */
internal class LoudnessMeter {
    private val blocks = IntArray(200)
    var seconds = 0f
        private set

    /** [power] is the mean square of [length] seconds of sound (1 is full scale). */
    fun add(power: Double, length: Float) {
        if (power <= 1e-6) return
        val db = 10 * log10(power)
        blocks[((db + 60) * 3).toInt().coerceIn(0, blocks.lastIndex)]++
        seconds += length
    }

    /** Null until enough of the song was heard. */
    fun level(): Float? {
        if (seconds < 3f) return null
        fun mean(from: Int): Double {
            var sum = 0.0
            var count = 0L
            for (i in from..blocks.lastIndex) { sum += blocks[i] * 10.0.pow((i / 3.0 - 60 + .167) / 10); count += blocks[i] }
            return if (count == 0L) -60.0 else 10 * log10(sum / count)
        }
        val quiet = mean(0) - 10
        return mean(((quiet + 60) * 3).toInt().coerceIn(0, blocks.lastIndex)).toFloat()
    }

    fun reset() { blocks.fill(0); seconds = 0f }
}

/** What a song of [level] dB needs to sound like the others. */
internal fun gainFor(level: Float): Float = (TARGET_DB - level).coerceIn(MOST_DOWN_DB, MOST_UP_DB)

/** The levels measured before, so a known song starts right. */
internal class SongLevels(private val prefs: SharedPreferences) {
    fun of(id: String): Float? = if (prefs.contains(id)) prefs.getFloat(id, 0f) else null

    fun keep(id: String, level: Float) {
        if (id.isBlank() || of(id)?.let { abs(it - level) < .5f } == true) return
        val full = prefs.all.size > 3_000
        prefs.edit().apply { if (full) clear() }.putFloat(id, level).apply()
    }

    companion object {
        fun open(context: Context) = SongLevels(context.getSharedPreferences("nuvio_music_levels", Context.MODE_PRIVATE))
    }
}

/**
 * Brings songs to about the same loudness. It listens to the song as it plays: the first time its volume is corrected slowly in the first
 * seconds, after that the song starts right. Works for every source, as nothing but the sound itself is needed.
 */
@UnstableApi
internal class EvenVolume(private val levels: SongLevels?, private val on: () -> Boolean) : BaseAudioProcessor() {
    private class Track(val id: String, val known: Float?)

    @Volatile private var next: Track? = null
    @Volatile var gainDb = 0f
        private set
    private var track: Track? = null
    private val meter = LoudnessMeter()
    private var gain = 1f
    private var power = 0.0
    private var frames = 0
    private var before = FloatArray(0)
    private var cleaned = FloatArray(0)
    private var kept = 0f

    /** The song whose sound comes next. */
    fun song(id: String) { next = Track(id, levels?.of(id)) }

    /** For the end of a song on another player: goes on at the volume it had. */
    fun startAt(db: Float) { gainDb = db; gain = 10f.pow(db / 20) }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET

    override fun onFlush() {
        before = FloatArray(inputAudioFormat.channelCount.coerceAtLeast(1))
        cleaned = FloatArray(before.size)
        power = 0.0
        frames = 0
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        next?.let {
            next = null
            track = it
            meter.reset()
            kept = 0f
            it.known?.let { level -> startAt(gainFor(level)) }
        }
        val out = replaceOutputBuffer(inputBuffer.remaining())
        val channels = inputAudioFormat.channelCount
        if (channels <= 0) { out.put(inputBuffer); out.flip(); return }
        val rate = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        val block = rate * 2 / 5
        // Deep bass counts for more in the numbers than for the ear.
        val keep = exp(-2 * Math.PI * 100 / rate).toFloat()
        val step = 10f.pow(DB_A_SECOND / 20f / rate)
        val wanted = 10f.pow(wanted() / 20f)
        while (inputBuffer.remaining() >= 2 * channels) {
            if (gain < wanted) gain = (gain * step).coerceAtMost(wanted) else if (gain > wanted) gain = (gain / step).coerceAtLeast(wanted)
            for (c in 0 until channels) {
                val x = inputBuffer.short / 32768f
                cleaned[c] = keep * (cleaned[c] + x - before[c])
                before[c] = x
                power += cleaned[c] * cleaned[c] / channels
                out.putShort((soft(x * gain) * 32768f).roundToInt().coerceIn(-32768, 32767).toShort())
            }
            if (++frames >= block) measured(rate)
        }
        while (inputBuffer.hasRemaining()) out.put(inputBuffer.get())
        gainDb = 20 * log10(gain)
        out.flip()
    }

    private fun wanted(): Float {
        if (!on()) return 0f
        val song = track ?: return gainDb
        // What was measured before holds until most of a verse was heard again.
        val heard = meter.level()?.takeIf { song.known == null || meter.seconds > 30f }
        return (heard ?: song.known)?.let(::gainFor) ?: gainDb.coerceAtMost(0f)
    }

    private fun measured(rate: Int) {
        meter.add(power / frames, frames / rate.toFloat())
        power = 0.0
        frames = 0
        if (meter.seconds - kept >= 30f) {
            kept = meter.seconds
            val id = track?.id ?: return
            meter.level()?.let { levels?.keep(id, it) }
        }
    }

    /** Straight up to 80%, then bent, so a raised song doesn't crackle at its peaks. */
    private fun soft(x: Float): Float {
        val a = abs(x)
        if (gain <= 1f || a <= .8f) return x.coerceIn(-1f, 1f)
        val bent = .8f + .2f * (1 - exp(-(a - .8f) / .2f))
        return if (x < 0) -bent else bent
    }
}
