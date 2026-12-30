/*
 * Originally developed for Nuvio + IPTV
 * https://github.com/homelessbrian/NuvioPlusIPTV-Mobile
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.nuvio.mobilemedia.music

import android.content.Context
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.nuvio.mobilemedia.music.MusicFilters.isUsable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** A channel the YouTube account subscribes to: an artist, or anybody else. */
internal data class AccountChannel(val name: String, val thumbnailUrl: String?)

/** What the YouTube account tells about somebody's taste, besides the liked songs. Kept on this phone only. */
@Serializable
internal data class AccountTaste(
    /** Songs from the watch history, newest first. */
    val history: List<StoredSong> = emptyList(),
    /** The subscriptions that are artists in YouTube Music. */
    val followed: List<SavedLibraryItem> = emptyList(),
    /** Subscriptions that turned out to be no artist, so they aren't looked up again. */
    val others: Set<String> = emptySet(),
    /** The album and artist pages of the account's songs, by video id: YouTube's lists leave them out. */
    val links: Map<String, SongLinks> = emptyMap(),
    val historyAt: Long = 0L,
    val followedAt: Long = 0L,
)

/** All empty for a song without an album, so it isn't looked up again. */
@Serializable
internal data class SongLinks(val artistId: String? = null, val albumId: String? = null, val albumName: String? = null)

internal fun Song.with(links: SongLinks?): Song = if (links == null) this else copy(
    artistId = links.artistId ?: artistId, albumId = albumId ?: links.albumId, albumName = albumName ?: links.albumName,
)

/** An album that belongs in the library by itself: two of its songs are there, or one that isn't just a single. */
internal fun isLibraryAlbum(songs: List<Song>): Boolean {
    val first = songs.first()
    fun plain(text: String) = MusicFilters.cleanSongTitle(text, null).lowercase()
    val album = first.albumName.orEmpty()
    return songs.size >= 2 || (plain(album) != plain(first.title) && !album.endsWith(" - Single", ignoreCase = true))
}

private val musicTitle = Regex("""\bofficial (?:music |lyrics? )?(?:video|audio|visuali[sz]er)\b|\blyrics? video\b|\bofficial lyrics?\b""", RegexOption.IGNORE_CASE)

/** The songs among [watched]: from a music channel, called an official video, or by one of [artists] (normalized names). */
internal fun songsIn(watched: List<Song>, artists: Set<String>): List<Song> = watched.filter { song ->
    val channel = song.artist.trim()
    val byKnown = MusicFilters.normalizeArtistName(channel) in artists && song.durationMillis().let { it == 0L || it in 60_000L..480_000L }
    song.isUsable() && (channel.endsWith(" - Topic", ignoreCase = true) || channel.endsWith("VEVO", ignoreCase = true) ||
        musicTitle.containsMatchIn(song.title) || byKnown)
}.distinctBy { it.videoId }

/** An artist known only by the name on [songs]. */
internal data class NamedArtist(val name: String, val songs: List<Song>)

/** The lead artists of [songs], without those in [known] (normalized names). */
internal fun namedArtists(songs: List<Song>, known: Set<String>): List<NamedArtist> = songs
    .groupBy { MusicFilters.normalizeArtistName(leadArtist(it)) }
    .filterKeys { it.isNotBlank() && it !in known }
    .values.map { NamedArtist(leadArtist(it.first()), it) }

internal fun leadArtist(song: Song): String =
    MusicFilters.cleanArtistName(MusicFilters.splitArtistNames(song.artist).firstOrNull() ?: song.artist)

internal fun Song.toStoredSong() = StoredSong(
    videoId = videoId, title = title, artist = artist, thumbnailUrl = thumbnailUrl, durationText = durationText,
    artistId = artistId, albumId = albumId, albumName = albumName, isVideo = isVideo, localUri = localUri, localPath = localPath,
)

/** Reads the account's watch history and subscriptions for Music, now and then. */
internal class MusicAccountTasteStore(private val library: MusicRuntime) {
    private val json = Json { ignoreUnknownKeys = true }
    private val reading = Mutex()
    private val following = Mutex()
    private val linking = Mutex()
    private val _taste = MutableStateFlow(AccountTaste())
    val taste: StateFlow<AccountTaste> = _taste.asStateFlow()
    private var loaded = false
    /** Goes up with every [clear], so an answer for the account before isn't kept. */
    @Volatile private var account = 0

    private fun file(context: Context) = File(context.filesDir, library.name(FILE))

    @Synchronized
    fun load(context: Context) {
        if (loaded) return
        loaded = true
        runCatching { json.decodeFromString<AccountTaste>(file(context).readText()) }.getOrNull()?.let { _taste.value = it }
    }

    @Synchronized
    private fun keep(context: Context, forAccount: Int, change: (AccountTaste) -> AccountTaste) {
        if (forAccount != account) return
        _taste.value = change(_taste.value)
        runCatching { file(context).writeText(json.encodeToString(_taste.value)) }
    }

    @Synchronized
    fun clear(context: Context) {
        account++
        loaded = true
        _taste.value = AccountTaste()
        runCatching { file(context).delete() }
    }

    /** The history again once it is a few hours old. [artists]: normalized names known from the library. */
    suspend fun readHistory(context: Context, artists: Set<String>) = withContext(Dispatchers.IO) {
        load(context)
        reading.withLock {
            val now = System.currentTimeMillis()
            if (now - _taste.value.historyAt < FRESH_MS) return@withLock
            val from = account
            val watched = runCatching { library.musicAccountRepository.history() }.getOrNull() ?: return@withLock
            val followed = _taste.value.followed.map { MusicFilters.normalizeArtistName(it.title) }
            val songs = songsIn(watched, artists + followed).take(MAX_SONGS).map { it.toStoredSong() }
            keep(context, from) { it.copy(history = songs, historyAt = now) }
        }
    }

    /**
     * The artists among the subscriptions. YouTube doesn't say which channels are artists, so every new one is looked up
     * in YouTube Music once.
     */
    suspend fun readFollowed(context: Context) = withContext(Dispatchers.IO) {
        load(context)
        if (following.isLocked) return@withContext
        following.withLock {
            val now = System.currentTimeMillis()
            if (now - _taste.value.followedAt < FRESH_MS) return@withLock
            val from = account
            val channels = runCatching { library.musicAccountRepository.subscriptions() }.getOrNull() ?: return@withLock
            val names = channels.mapTo(HashSet()) { MusicFilters.normalizeArtistName(it.name) }
            keep(context, from) { old ->
                old.copy(followed = old.followed.filter { MusicFilters.normalizeArtistName(it.title) in names }, others = old.others.filterTo(HashSet()) { it in names })
            }
            val done = _taste.value.let { old -> old.others + old.followed.map { MusicFilters.normalizeArtistName(it.title) } }
            var failures = 0
            var lookups = 0
            for (channel in channels.distinctBy { MusicFilters.normalizeArtistName(it.name) }) {
                val key = MusicFilters.normalizeArtistName(channel.name)
                if (key.isBlank() || key in done) continue
                // The rest comes the next time Music opens.
                if (from != account || failures >= 3 || lookups >= MAX_LOOKUPS) return@withLock
                lookups++
                val page = YtMusicRepository.searchPage(channel.name, SearchFilter.ARTISTS).getOrNull()
                if (page == null) { failures++; continue }
                failures = 0
                val artist = page.rows.filterIsInstance<SearchResult.Browse>().map { it.item }
                    .firstOrNull { it.type == BrowseType.ARTIST && it.browseId.isNotBlank() && MusicFilters.normalizeArtistName(it.title) == key }
                keep(context, from) { old ->
                    if (artist == null) old.copy(others = old.others + key)
                    else old.copy(followed = old.followed + SavedLibraryItem(artist.browseId, artist.title, thumbnailUrl = artist.thumbnailUrl ?: channel.thumbnailUrl))
                }
            }
            if (failures == 0) keep(context, from) { it.copy(followedAt = now) }
        }
    }

    /** Finds the album and artist pages of [songs] that aren't known yet, one after the other so YouTube doesn't mind. */
    suspend fun readLinks(context: Context, songs: List<Song>) = withContext(Dispatchers.IO) {
        load(context)
        if (!linking.tryLock()) return@withContext
        try {
            val from = account
            val open = songs.filter { it.albumId == null && it.videoId.isNotBlank() && it.localUri == null && it.videoId !in _taste.value.links }
                .distinctBy { it.videoId }.take(MAX_LINKS)
            var failures = 0
            for (batch in open.chunked(10)) {
                val found = HashMap<String, SongLinks>()
                for (song in batch) {
                    if (from != account || failures >= 3) break
                    val answer = YtMusicRepository.trackLinks(song.videoId).getOrNull()
                    if (answer == null) failures++ else {
                        failures = 0
                        found[song.videoId] = SongLinks(answer.artistId, answer.albumId, answer.albumName)
                    }
                    delay(250L)
                }
                if (found.isNotEmpty()) keep(context, from) { it.copy(links = it.links + found) }
                if (from != account || failures >= 3) return@withContext
            }
        } finally {
            linking.unlock()
        }
    }

    private companion object {
        const val FILE = "music_account_taste.json"
        const val FRESH_MS = 3 * 3_600_000L
        const val MAX_SONGS = 300
        const val MAX_LOOKUPS = 150
        /** The rest comes the next time the library opens. */
        const val MAX_LINKS = 600
    }
}
