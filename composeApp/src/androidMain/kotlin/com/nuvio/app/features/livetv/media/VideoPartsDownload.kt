/*
 * Copyright (C) 2026 ghbarker
 * Originally developed for Nuvio + IPTV
 * https://github.com/homelessbrian/NuvioPlusIPTV-Mobile
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.nuvio.app.features.livetv.media

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import com.nuvio.app.core.network.IPv4FirstDns
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** A video's picture file and sound file (YouTube keeps them apart); sizes are 0 when not known. */
internal class VideoParts(
    val client: String,
    val userAgent: String,
    val videoUrl: String,
    val videoBytes: Long,
    val audioUrl: String,
    val audioBytes: Long,
)

/** Why a video can't be downloaded, in words to show. [final]: looking another way won't help. */
internal class VideoDownloadProblem(message: String, val final: Boolean = false) : IOException(message)

/** YouTube refused a download link (or it expired): another client's link may work. */
internal class VideoLinkRefused(code: Int, atBytes: Long) : IOException("YouTube answered $code at ${atBytes / 1024} KB")

/** Downloads the two files and puts them into one MP4 without changing either. */
internal object VideoPartsDownload {
    /** A few megabytes per request: YouTube slows down one long request. */
    private const val CHUNK = 8L * 1024 * 1024
    private const val MAX_TRIES = 4
    private const val MIN_BUFFER = 2 * 1024 * 1024

    private val http by lazy {
        OkHttpClient.Builder().dns(IPv4FirstDns()).readTimeout(30, TimeUnit.SECONDS).build()
    }

    /** Saves both files next to [part], joins them into it, and removes them again. */
    suspend fun save(parts: VideoParts, part: File, progress: (Int) -> Unit) = withContext(Dispatchers.IO) {
        val picture = File(part.parentFile, part.nameWithoutExtension + ".video.part")
        val sound = File(part.parentFile, part.nameWithoutExtension + ".audio.part")
        val total = if (parts.videoBytes > 0L && parts.audioBytes > 0L) parts.videoBytes + parts.audioBytes else 0L
        fun show(bytes: Long) { if (total > 0L) progress((bytes * 98 / total).toInt().coerceIn(0, 98)) }
        try {
            fetch(parts.videoUrl, parts.userAgent, parts.videoBytes, picture) { show(it) }
            fetch(parts.audioUrl, parts.userAgent, parts.audioBytes, sound) { show(parts.videoBytes + it) }
            if (total > 0L) progress(99)
            val job = currentCoroutineContext()
            join(picture, sound, part) { job.ensureActive() }
        } finally {
            picture.delete()
            sound.delete()
        }
    }

    private suspend fun fetch(url: String, userAgent: String, bytes: Long, file: File, onBytes: (Long) -> Unit) {
        var at = 0L
        var total = bytes
        var tries = 0
        var done = false
        FileOutputStream(file).use { out ->
            while (!done && (total <= 0L || at < total)) {
                currentCoroutineContext().ensureActive()
                val before = at
                try {
                    val end = if (total > 0L) minOf(at + CHUNK, total) - 1 else at + CHUNK - 1
                    val request = Request.Builder().url(url).header("Range", "bytes=$at-$end")
                        .apply { if (userAgent.isNotBlank()) header("User-Agent", userAgent) }
                        .build()
                    http.newCall(request).execute().use { response ->
                        if (response.code == 403 || response.code == 410) throw VideoLinkRefused(response.code, at)
                        if (response.code == 416 && total <= 0L && at > 0L) {
                            done = true
                        } else {
                            if (!response.isSuccessful) throw IOException("YouTube answered ${response.code}")
                            // A server that ignored the range sends the whole file: write it from the start.
                            val whole = response.code == 200
                            if (whole && at > 0L) {
                                out.channel.truncate(0L)
                                out.channel.position(0L)
                                at = 0L
                            }
                            if (total <= 0L) {
                                total = response.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull() ?: 0L
                            }
                            val input = checkNotNull(response.body).byteStream()
                            val buffer = ByteArray(64 * 1024)
                            var got = 0L
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val n = input.read(buffer)
                                if (n < 0) break
                                out.write(buffer, 0, n)
                                at += n
                                got += n
                                com.nuvio.app.features.datause.DataUseMeter.add(com.nuvio.app.features.datause.DataKind.DOWNLOADS, n.toLong())
                                onBytes(at)
                            }
                            if (got <= 0L) throw IOException("YouTube sent nothing")
                            if (whole || (total <= 0L && at < end + 1)) done = true
                        }
                    }
                    tries = 0
                } catch (refused: VideoLinkRefused) {
                    throw refused
                } catch (error: IOException) {
                    // A dropped connection carries on from what's already saved.
                    if (at > before) tries = 0
                    if (++tries >= MAX_TRIES) throw error
                    delay(1_500L * tries)
                }
            }
        }
        if (at <= 0L) throw IOException("Nothing was downloaded")
    }

    /** Copies the samples of both files over as they are, in time order. */
    private fun join(videoFile: File, audioFile: File, target: File, check: () -> Unit) {
        val video = MediaExtractor()
        val audio = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            video.setDataSource(videoFile.path)
            audio.setDataSource(audioFile.path)
            val v = track(video, "video/") ?: throw IOException("The picture file can't be read")
            val a = track(audio, "audio/") ?: throw IOException("The sound file can't be read")
            video.selectTrack(v)
            audio.selectTrack(a)
            val videoFormat = video.getTrackFormat(v)
            val audioFormat = audio.getTrackFormat(a)
            val into = MediaMuxer(target.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = into
            val outVideo = into.addTrack(videoFormat)
            val outAudio = into.addTrack(audioFormat)
            val buffer = ByteBuffer.allocateDirect(maxOf(MIN_BUFFER, maxInput(videoFormat), maxInput(audioFormat)))
            val info = MediaCodec.BufferInfo()
            into.start()
            var videoDone = false
            var audioDone = false
            var samples = 0
            while (!videoDone || !audioDone) {
                if (++samples % 256 == 0) check()
                val videoTime = if (videoDone) Long.MAX_VALUE else video.sampleTime
                val audioTime = if (audioDone) Long.MAX_VALUE else audio.sampleTime
                if (!videoDone && videoTime < 0) { videoDone = true; continue }
                if (!audioDone && audioTime < 0) { audioDone = true; continue }
                val takeVideo = videoTime <= audioTime
                val from = if (takeVideo) video else audio
                buffer.clear()
                val size = from.readSampleData(buffer, 0)
                if (size < 0) {
                    if (takeVideo) videoDone = true else audioDone = true
                    continue
                }
                val flags = if (from.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                info.set(0, size, from.sampleTime, flags)
                into.writeSampleData(if (takeVideo) outVideo else outAudio, buffer, info)
                from.advance()
            }
            check()
            into.stop()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: IllegalStateException) {
            // MediaMuxer refuses tracks it can't hold, or a stop with nothing written.
            throw IOException("Picture and sound couldn't be joined", error)
        } catch (error: IllegalArgumentException) {
            throw IOException("Picture and sound couldn't be joined", error)
        } finally {
            runCatching { muxer?.release() }
            video.release()
            audio.release()
        }
    }

    private fun track(extractor: MediaExtractor, kind: String): Int? =
        (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith(kind) == true }

    private fun maxInput(format: MediaFormat): Int =
        if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0
}
