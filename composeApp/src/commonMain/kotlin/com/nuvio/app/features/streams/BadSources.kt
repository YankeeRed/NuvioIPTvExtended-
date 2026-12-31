package com.nuvio.app.features.streams

import com.nuvio.app.features.livetv.data.LiveTvDirs
import com.nuvio.app.features.livetv.data.LiveTvFiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Sources the user marked as wrong or broken: still in the list, but never picked by the app itself. */
internal object BadSources {
    private const val FILE = "bad_sources.txt"
    private const val MOST = 1_000
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()
    private val _marked by lazy { MutableStateFlow(read()) }

    /** What the marked sources are known by, see [namesOf]. */
    val marked: StateFlow<Set<String>> get() = _marked.asStateFlow()

    fun isBad(stream: StreamItem): Boolean = _marked.value.let { marks -> marks.isNotEmpty() && namesOf(stream).any { it in marks } }

    fun isBad(kept: CachedStreamLink): Boolean = _marked.value.let { marks ->
        marks.isNotEmpty() && names(kept.filename, kept.infoHash, kept.fileIdx, kept.videoSize, null).any { it in marks }
    }

    /** Marks [stream], or takes the mark back. True when it is marked now. */
    fun toggle(stream: StreamItem): Boolean {
        val names = namesOf(stream)
        val bad = names.none { it in _marked.value }
        _marked.value = if (bad) (_marked.value + names).toList().takeLast(MOST).toSet() else _marked.value - names
        save()
        return bad
    }

    fun clear() {
        _marked.value = emptySet()
        save()
    }

    /** The same release from another add-on or with a new link is known again by its file name or torrent. */
    internal fun namesOf(stream: StreamItem): Set<String> = names(
        stream.behaviorHints.filename ?: stream.clientResolve?.filename, stream.p2pInfoHash, stream.p2pFileIdx,
        stream.behaviorHints.videoSize, "${stream.addonId}|${stream.streamLabel}|${stream.streamSubtitle.orEmpty()}",
    )

    private fun names(file: String?, hash: String?, index: Int?, size: Long?, otherwise: String?): Set<String> = buildSet {
        val name = file?.trim()?.lowercase()?.substringAfterLast('/')?.takeIf { it.isNotEmpty() }
        // "video.mp4" could be anything, so a short name only counts with its size.
        if (name != null && name.length >= 12) add("f:$name") else if (name != null && size != null) add("f:$name:$size")
        // Without a file number the torrent may be a whole season, of which this is one file.
        hash?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let { if (index != null) add("h:$it:$index") else if (isEmpty()) add("h:$it") }
        if (isEmpty() && otherwise != null) add("n:" + otherwise.replace('\n', ' '))
    }

    private fun read(): Set<String> = runCatching { LiveTvFiles.readSmall(LiveTvDirs.STATE, FILE) }.getOrNull()?.lines()?.filter { it.isNotBlank() }?.toSet().orEmpty()

    private fun save() {
        scope.launch { lock.withLock { runCatching { LiveTvFiles.writeSmall(LiveTvDirs.STATE, FILE, _marked.value.joinToString("\n")) } } }
    }
}
