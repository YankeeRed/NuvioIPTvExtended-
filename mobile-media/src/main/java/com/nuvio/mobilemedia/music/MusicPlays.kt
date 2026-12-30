/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import android.content.Context
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** One time a song was listened to. */
@Serializable
internal data class MusicPlay(
    /** When it counted as a play, which also tells plays apart. */
    val at: Long,
    val id: String,
    val title: String,
    val artist: String,
    val artistId: String? = null,
    val album: String? = null,
    val albumId: String? = null,
    val art: String? = null,
    val length: String? = null,
    /** How long it was heard. */
    val ms: Long = 0L,
    val uri: String? = null,
    val path: String? = null,
    /** Plays counted before each one was kept with its time: only the number and the last time are known. */
    val before: Int = 0,
    /** Skipped soon after it began: not a play, but it says something about the listener's taste. */
    val skipped: Boolean = false,
) {
    val plays: Int get() = if (before > 0) before else 1

    fun toSong() = Song(videoId = id, title = title, artist = artist, thumbnailUrl = art, durationText = length, artistId = artistId,
        albumId = albumId, albumName = album, localUri = uri, localPath = path)
}

/**
 * Every play with its time and length, for the listening page. Kept in a file on this phone, a line for each play:
 * a longer listen adds a newer line for the same play, and the last one counts.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class MusicPlaysStore(private val library: MusicRuntime) {
    private val json = Json { ignoreUnknownKeys = true }
    // One at a time and in order; a play that just ended is still written when the page or profile closes.
    private val writer = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val _plays = MutableStateFlow<List<MusicPlay>>(emptyList())
    /** Oldest first. */
    val plays: StateFlow<List<MusicPlay>> = _plays.asStateFlow()

    private var file: File? = null
    private var current: MusicPlay? = null
    private var written = 0L

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        val target = File(context.applicationContext.filesDir, library.name("music_plays.jsonl"))
        file = target
        writer.launch {
            val lines = runCatching { if (target.exists()) target.readLines() else null }.getOrNull()
            val read = if (lines == null) countedBefore() else readPlays(lines, json)
            _plays.value = read.takeLast(MAX)
            if (lines == null || lines.size > read.size + 500 || read.size > MAX) rewrite(target)
        }
    }

    /** The number of plays each song already had, so "All time" doesn't begin at zero. */
    private fun countedBefore(): List<MusicPlay> {
        val known = (library.musicLibrary.recents.value + library.musicLibrary.liked.value).associateBy { it.videoId }
        return library.musicListeningStore.trackStats().values.map {
            val song = known[it.videoId]
            MusicPlay(it.lastPlayedMs, it.videoId, it.title, tidyArtist(it.artist), it.artistId, song?.albumName, song?.albumId, song?.thumbnailUrl,
                song?.durationText, before = it.plays)
        }.sortedBy { it.at }
    }

    /** [song] was heard long enough to count. */
    @Synchronized
    fun start(song: Song, heardMs: Long, now: Long = System.currentTimeMillis()) {
        finish()
        if (song.videoId.isBlank() || song.title.isBlank()) return
        val play = MusicPlay(now, song.videoId, song.title, tidyArtist(song.artist), song.artistId, song.albumName, song.albumId,
            song.thumbnailUrl, song.durationText, heardMs, song.localUri, song.localPath)
        current = play
        written = heardMs
        writer.launch {
            _plays.update { it + play }
            append(play)
        }
    }

    /** The listener moved on from [song] before it counted. */
    @Synchronized
    fun skipped(song: Song, heardMs: Long, now: Long = System.currentTimeMillis()) {
        if (song.videoId.isBlank() || song.title.isBlank()) return
        val skip = MusicPlay(now, song.videoId, song.title, tidyArtist(song.artist), length = song.durationText, ms = heardMs, skipped = true)
        writer.launch {
            _plays.update { it + skip }
            append(skip)
        }
    }

    /** The song that counted is still playing. */
    @Synchronized
    fun heard(heardMs: Long) {
        val play = current ?: return
        if (heardMs <= play.ms) return
        current = play.copy(ms = heardMs)
        if (heardMs - written >= SAVE_EVERY_MS) save()
    }

    /** The song stopped, ended or made way for another. */
    @Synchronized
    fun finish() {
        if ((current?.ms ?: 0L) > written) save()
        current = null
    }

    private fun save() {
        val play = current ?: return
        written = play.ms
        writer.launch {
            _plays.update { all ->
                val at = all.indexOfLast { it.at == play.at && it.id == play.id }
                if (at < 0) all else all.toMutableList().apply { set(at, play) }
            }
            append(play)
        }
    }

    @Synchronized
    fun clear() {
        current = null
        writer.launch {
            _plays.value = emptyList()
            // An empty file, not none: the old counts must not come back.
            file?.let(::rewrite)
        }
    }

    /** Every play, once what is being written now is done. */
    suspend fun saved(): List<MusicPlay> = writer.async { _plays.value }.await()

    /** Adds the plays of a backup this phone doesn't have. */
    suspend fun add(saved: List<MusicPlay>): Boolean = writer.async {
        val own = _plays.value
        val all = withPlays(own, saved)
        if (all.size == own.size) return@async false
        _plays.value = all.takeLast(MAX)
        file?.let(::rewrite)
        true
    }.await()

    private fun append(play: MusicPlay) {
        if (!library.removed) runCatching { file?.appendText(json.encodeToString(MusicPlay.serializer(), play) + "\n") }
    }

    private fun rewrite(target: File) {
        if (library.removed) return
        runCatching {
            val temp = File(target.parentFile, target.name + ".tmp")
            temp.writeText(_plays.value.joinToString("") { json.encodeToString(MusicPlay.serializer(), it) + "\n" })
            if (!temp.renameTo(target)) { target.delete(); temp.renameTo(target) }
        }
    }

    private companion object {
        const val MAX = 30_000
        const val SAVE_EVERY_MS = 30_000L
    }
}

/** [own] plays and those of a backup in one line of time. The same play is in both when its time and song are. */
internal fun withPlays(own: List<MusicPlay>, saved: List<MusicPlay>): List<MusicPlay> {
    // Counts without a time come once for each song.
    fun key(play: MusicPlay) = (if (play.before > 0) 0L else play.at) to play.id
    val known = own.mapTo(HashSet(), ::key)
    return (own + saved.filter { known.add(key(it)) }).sortedBy { it.at }
}

/** The plays in [lines]: the last line of each, without the ones cut off by a crash. */
internal fun readPlays(lines: List<String>, json: Json = Json { ignoreUnknownKeys = true }): List<MusicPlay> =
    lines.mapNotNull { runCatching { json.decodeFromString(MusicPlay.serializer(), it) }.getOrNull() }
        .associateBy { it.at to it.id }.values.sortedBy { it.at }

internal enum class StatsRange(val labelRes: Int, val days: Long) {
    WEEK(com.nuvio.mobilemedia.R.string.mstats_week, 7), MONTH(com.nuvio.mobilemedia.R.string.mstats_month, 30),
    YEAR(com.nuvio.mobilemedia.R.string.mstats_year, 365), ALL(com.nuvio.mobilemedia.R.string.mstats_all, 0)
}

internal data class RankedMusic(
    val name: String, val by: String, val art: String?, val plays: Int, val ms: Long,
    /** The artist's or the album's page, when known. */
    val pageId: String?, val song: Song,
)

/** One bar: a day or a month. */
internal data class StatsBar(val from: LocalDate, val month: Boolean, val ms: Long, val plays: Int)

internal data class ListeningStats(
    val plays: Int = 0, val ms: Long = 0L,
    val artistCount: Int = 0, val songCount: Int = 0,
    val songs: List<RankedMusic> = emptyList(), val artists: List<RankedMusic> = emptyList(), val albums: List<RankedMusic> = emptyList(),
    val bars: List<StatsBar> = emptyList(),
    /** The hour with the most listening, 0 to 23. */
    val hour: Int? = null,
    /** Days in a row with music, up to today. */
    val streak: Int = 0,
    /** Artists never played before this time. */
    val newArtists: Int = 0,
    /** Time listened in the days before these, when the log goes back that far. */
    val msBefore: Long? = null,
    /** Some plays are from before listening time was kept. */
    val counted: Boolean = false,
)

private fun artistKey(play: MusicPlay): String =
    MusicFilters.normalizeArtistName(MusicFilters.splitArtistNames(play.artist).firstOrNull() ?: play.artist)

/** Two names joined into one, without a guest. */
private val pair = Regex("(?i)(?!.*\\b(feat|ft|featuring)\\b)[^,&]+ & [^,&]+")

/** What was listened to in [range], ending with today. */
internal fun listeningStats(log: List<MusicPlay>, range: StatsRange, now: Long, zone: ZoneId = ZoneId.systemDefault()): ListeningStats {
    val plays = log.filterNot { it.skipped }
    fun day(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    fun LocalDate.ms(): Long = atStartOfDay(zone).toInstant().toEpochMilli()
    val today = day(now)
    val from = if (range == StatsRange.ALL) 0L else today.minusDays(range.days - 1).ms()
    val dated = plays.filter { it.before == 0 }
    val inside = if (range == StatsRange.ALL) plays else dated.filter { it.at >= from }

    fun rank(key: (MusicPlay) -> String, name: (MusicPlay) -> String, by: (MusicPlay) -> String, page: (MusicPlay) -> String?): List<RankedMusic> =
        inside.groupBy(key).filterKeys { it.isNotBlank() }.values.map { group ->
            val top = group.groupBy { it.id }.values.maxBy { own -> own.sumOf { it.plays } }.last()
            RankedMusic(name(top), by(top), top.art ?: group.lastOrNull { it.art != null }?.art, group.sumOf { it.plays }, group.sumOf { it.ms },
                group.lastOrNull { !page(it).isNullOrBlank() }?.let(page), top.toSong())
        }.sortedWith(compareByDescending<RankedMusic> { it.plays }.thenByDescending { it.ms })

    val songs = rank({ sameSongKey(it.title, it.artist).ifEmpty { it.id } }, { it.title }, { it.artist }, { null })
    // A duet counts for its first artist. But "Brooks & Dunn" is one name: that is how it reads when they are never without the other.
    val credits = plays.groupBy(::artistKey) { it.artist.trim() }.mapValues { (_, names) -> names.distinct().singleOrNull()?.takeIf { pair.matches(it) } }
    fun leading(play: MusicPlay) = credits[artistKey(play)] ?: MusicFilters.cleanArtistName(MusicFilters.splitArtistNames(play.artist).firstOrNull() ?: play.artist)
    val artists = rank(::artistKey, ::leading, { "" },
        { play -> play.artistId.takeIf { credits[artistKey(play)] != null || MusicFilters.splitArtistNames(play.artist).size <= 1 } })
    val albums = rank({ it.albumId ?: it.album?.let { album -> artistKey(it) + "|" + album.lowercase() }.orEmpty() }, { it.album.orEmpty() }, { it.artist }, { it.albumId })
        .filter { it.name.isNotBlank() }

    val monthly = range == StatsRange.YEAR || range == StatsRange.ALL
    val bars = if (monthly) {
        val byMonth = dated.groupBy { YearMonth.from(day(it.at)) }
        (11L downTo 0L).map { YearMonth.from(today).minusMonths(it) }.map { month ->
            StatsBar(month.atDay(1), true, byMonth[month].orEmpty().sumOf { it.ms }, byMonth[month].orEmpty().size)
        }
    } else {
        val byDay = inside.groupBy { day(it.at) }
        (range.days - 1 downTo 0L).map { today.minusDays(it) }.map { date ->
            StatsBar(date, false, byDay[date].orEmpty().sumOf { it.ms }, byDay[date].orEmpty().size)
        }
    }
    val days = dated.mapTo(HashSet()) { day(it.at) }
    var last = if (today in days) today else today.minusDays(1)
    var streak = 0
    while (last in days) { streak++; last = last.minusDays(1) }
    val hours = LongArray(24)
    inside.filter { it.before == 0 }.forEach { hours[Instant.ofEpochMilli(it.at).atZone(zone).hour] += it.ms.coerceAtLeast(1L) }
    val known = plays.filter { it.at < from }.mapTo(HashSet(), ::artistKey)
    val previous = if (range == StatsRange.ALL) 0L else today.minusDays(range.days * 2 - 1).ms()
    return ListeningStats(
        plays = inside.sumOf { it.plays }, ms = inside.sumOf { it.ms }, artistCount = artists.size, songCount = songs.size,
        songs = songs, artists = artists, albums = albums, bars = bars,
        hour = hours.indices.maxByOrNull { hours[it] }?.takeIf { hours[it] > 0L }, streak = streak,
        newArtists = if (range == StatsRange.ALL) 0 else inside.mapTo(HashSet(), ::artistKey).count { it.isNotBlank() && it !in known },
        msBefore = if (range != StatsRange.ALL && dated.any { it.at < previous }) dated.filter { it.at in previous until from }.sumOf { it.ms } else null,
        counted = inside.any { it.before > 0 },
    )
}
