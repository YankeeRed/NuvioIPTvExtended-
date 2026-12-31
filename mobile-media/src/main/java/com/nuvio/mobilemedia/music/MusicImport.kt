/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import android.content.Context
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.sources.TrackMatcher
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal enum class ImportState { WAITING, FOUND, UNSURE, MISSING, SKIPPED }

/** One song of an imported playlist and what YouTube Music has for it. */
@Serializable
internal data class ImportSong(
    val track: ImportTrack, val state: ImportState = ImportState.WAITING, val song: StoredSong? = null,
    /** Songs it may be, for the person to pick from. */
    val choices: List<StoredSong> = emptyList(),
)

@Serializable
internal data class ImportJob(val id: String, val name: String, val songs: List<ImportSong>) {
    fun count(state: ImportState) = songs.count { it.state == state }
    val done: Boolean get() = songs.none { it.state == ImportState.WAITING }
}

/** [paused]: YouTube Music stopped answering; it goes on by itself later or with Continue. */
internal data class ImportStatus(val jobs: List<ImportJob> = emptyList(), val running: Boolean = false, val paused: Boolean = false)

/** What [track] is among [songs] and [videos] from the search. */
internal fun decide(track: ImportTrack, songs: List<Song>, videos: List<Song>): ImportSong {
    val target = track.target()
    for (found in listOf(songs, videos)) {
        // The matcher also takes a song credited to somebody else, such as its writer. That is for the person to say.
        TrackMatcher.best(found.filter { TrackMatcher.sharesArtist(track.artist, it.artist) }, target)
            ?.let { return ImportSong(track, ImportState.FOUND, it.toStoredSong()) }
    }
    val near = (TrackMatcher.ranked(songs + videos, target) + songs.take(4) + videos.take(2)).distinctBy { it.videoId }.take(6)
    return ImportSong(track, if (near.isEmpty()) ImportState.MISSING else ImportState.UNSURE, choices = near.map { it.toStoredSong() })
}

internal fun ImportTrack.target() = TrackMatcher.Target(title, artist, seconds, album.ifBlank { null })

/** The songs of [job] before the one at [index] come first: puts it into the playlist [now] at that place. */
internal fun placed(now: List<StoredSong>, job: ImportJob, index: Int): List<StoredSong> {
    val song = job.songs[index].song ?: return now
    if (now.any { it.videoId == song.videoId }) return now
    val before = job.songs.take(index).asReversed().mapNotNull { it.song?.videoId }
    val after = before.firstNotNullOfOrNull { id -> now.indexOfFirst { it.videoId == id }.takeIf { it >= 0 } } ?: -1
    return now.take(after + 1) + song + now.drop(after + 1)
}

/** A list brought in again keeps what was found for its songs the last time. */
internal fun jobFor(list: ImportList, before: ImportJob?): ImportJob {
    val known = before?.songs.orEmpty().associateBy { it.track.key }
    return ImportJob(before?.id ?: "${MusicImportStore.LIST_ID}${java.util.UUID.randomUUID()}", list.name, list.tracks.distinctBy { it.key }.map { known[it.key] ?: ImportSong(it) })
}

/** Finds the songs of playlists from elsewhere in YouTube Music, one after the other, and fills playlists with them. */
internal class MusicImportStore(private val library: MusicRuntime) {
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(library.job + Dispatchers.IO)
    private val _state = MutableStateFlow(ImportStatus())
    val state: StateFlow<ImportStatus> = _state.asStateFlow()
    private var file: File? = null
    private var work: Job? = null

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        val own = File(context.filesDir, library.name("music_import") + ".json").also { file = it }
        _state.value = ImportStatus(runCatching { json.decodeFromString<List<ImportJob>>(own.readText()) }.getOrDefault(emptyList()))
    }

    /** Brings in [lists] and goes on with whatever wasn't finished. */
    fun add(lists: List<ImportList>) {
        val filled = lists.filter { it.tracks.isNotEmpty() }
        if (filled.isEmpty()) return
        synchronized(this) {
            for (list in filled) {
                val before = _state.value.jobs.firstOrNull { it.name.equals(list.name, ignoreCase = true) }
                val job = jobFor(list, before)
                _state.update { state -> state.copy(jobs = listOf(job) + state.jobs.filterNot { it.id == job.id }) }
                // Also brings back songs of a playlist that was deleted since.
                if (library.musicLibrary.playlists.value.none { it.id == job.id }) fill(job, job.songs.indices.toList())
            }
            save()
        }
        resume()
    }

    @Synchronized
    fun resume() {
        if (work?.isActive == true || _state.value.jobs.all { it.done }) return
        _state.update { it.copy(running = true, paused = false) }
        work = scope.launch {
            var paused = false
            try {
                paused = !run()
            } finally {
                synchronized(this@MusicImportStore) { save() }
                _state.update { it.copy(running = false, paused = paused) }
            }
        }
    }

    /** False when YouTube Music doesn't answer any more. */
    private suspend fun run(): Boolean {
        var sinceSave = 0
        while (true) {
            val job = _state.value.jobs.firstOrNull { !it.done } ?: return true
            val at = job.songs.indexOfFirst { it.state == ImportState.WAITING }
            val track = job.songs[at].track
            var answer = find(track)
            for (pause in WAITS) {
                if (answer != null) break
                delay(pause)
                answer = find(track)
            }
            put(job.id, answer ?: return false)
            if (++sinceSave >= 10) { sinceSave = 0; synchronized(this) { save() } }
            delay(EVERY_MS)
        }
    }

    private suspend fun find(track: ImportTrack): ImportSong? {
        val query = TrackMatcher.queries(track.target()).firstOrNull() ?: "${track.artist} ${track.title}"
        val songs = search(query, SearchFilter.SONGS) ?: return null
        decide(track, songs, emptyList()).takeIf { it.state == ImportState.FOUND }?.let { return it }
        delay(EVERY_MS)
        return decide(track, songs, search(query, SearchFilter.VIDEOS) ?: return null)
    }

    private suspend fun search(query: String, filter: SearchFilter): List<Song>? = YtMusicRepository.search(query, filter).getOrNull()?.mapNotNull {
        when (it) { is SearchResult.Track -> it.song; is SearchResult.TopTrack -> it.song; is SearchResult.Browse -> null }
    }

    /** The person says which song it is, or that it isn't there ([song] null). */
    fun pick(jobId: String, track: ImportTrack, song: StoredSong?) {
        put(jobId, ImportSong(track, if (song == null) ImportState.SKIPPED else ImportState.FOUND, song))
        synchronized(this) { save() }
    }

    @Synchronized
    private fun put(jobId: String, answer: ImportSong) {
        val job = _state.value.jobs.firstOrNull { it.id == jobId } ?: return
        val index = job.songs.indexOfFirst { it.track.key == answer.track.key }
        if (index < 0) return
        val next = job.copy(songs = job.songs.toMutableList().also { it[index] = answer })
        _state.update { state -> state.copy(jobs = state.jobs.map { if (it.id == jobId) next else it }) }
        if (answer.song != null) fill(next, listOf(index))
    }

    private fun fill(job: ImportJob, indexes: List<Int>) {
        if (indexes.none { job.songs[it].song != null }) return
        library.musicLibrary.editPlaylist(job.id, job.name) { now -> indexes.fold(now) { songs, index -> placed(songs, job, index) } }
    }

    /** Takes the import off the list; its playlist stays. */
    @Synchronized
    fun forget(jobId: String) {
        _state.update { state -> state.copy(jobs = state.jobs.filterNot { it.id == jobId }) }
        save()
    }

    private fun save() {
        if (library.removed) return
        val target = file ?: return
        runCatching { target.writeText(json.encodeToString(_state.value.jobs)) }
    }

    companion object {
        /** What the ids of brought in playlists start with. */
        const val LIST_ID = "import-"
        private const val EVERY_MS = 700L
        private val WAITS = listOf(10_000L, 30_000L, 90_000L)
    }
}
