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
    /** The songs of the account's playlists, by playlist id. */
    val lists: Map<String, AccountListSongs> = emptyMap(),
    /** No lookups in the background before this time. */
    val pausedUntil: Long = 0L,
    val historyAt: Long = 0L,
    val followedAt: Long = 0L,
)

@Serializable
internal data class AccountListSongs(val songs: List<StoredSong> = emptyList(), val at: Long = 0L,
    /** How many entries it has, and how many are clearly videos; below zero when it was read before that counted. */
    val total: Int = 0, val videos: Int = -1) {
    /** A playlist of videos: no song among them. */
    val isVideos: Boolean get() = songs.isEmpty() && total > 0 && videos * 2 >= total
}

/** Every song in the account's playlists, once. */
internal fun AccountTaste.listSongs(): List<Song> = lists.values.flatMap { it.songs }.distinctBy { it.videoId }.map { it.toSong() }

/** All empty for a song without an album, so it isn't looked up again. */
@Serializable
internal data class SongLinks(val artistId: String? = null, val albumId: String? = null, val albumName: String? = null,
    /** Whether YouTube Music calls it a song or an artist's own video; null when it didn't say. */
    val official: Boolean? = null,
    /** Which lookup this is from. Older ones didn't ask whether it is official. */
    val asked: Int = 0)

private const val LINKS_ASKED = 1
private val officialTypes = setOf("MUSIC_VIDEO_TYPE_ATV", "MUSIC_VIDEO_TYPE_OMV", "MUSIC_VIDEO_TYPE_OFFICIAL_SOURCE_MUSIC")

internal fun Song.with(links: SongLinks?): Song = if (links == null) this else copy(
    artistId = links.artistId ?: artistId, albumId = albumId ?: links.albumId, albumName = albumName ?: links.albumName,
)

/** What [found] says about the tracks [asked] for; empty links for those YouTube Music doesn't know. */
internal fun linksOf(asked: List<String>, found: List<Song>, types: Map<String, String> = emptyMap()): Map<String, SongLinks> {
    val byId = found.associateBy { it.videoId }
    return asked.associateWith { id ->
        // An answer without any kind says nothing about those that miss it.
        val official = if (types.isEmpty()) null else types[id] in officialTypes
        byId[id]?.let { SongLinks(it.artistId, it.albumId, it.albumName, official, LINKS_ASKED) } ?: SongLinks(official = official, asked = LINKS_ASKED)
    }
}

/** An album that belongs in the library by itself: two of its songs are there, or one that isn't just a single. */
internal fun isLibraryAlbum(songs: List<Song>): Boolean {
    val first = songs.first()
    fun plain(text: String) = MusicFilters.cleanSongTitle(text, null).lowercase()
    val album = first.albumName.orEmpty()
    return songs.size >= 2 || (plain(album) != plain(first.title) && !album.endsWith(" - Single", ignoreCase = true))
}

internal val musicTitle = Regex("""\bofficial (?:music |lyrics? )?(?:video|audio|visuali[sz]er)\b|\blyrics? video\b|\bofficial lyrics?\b""", RegexOption.IGNORE_CASE)

/** The songs among [watched]: from a music channel, called an official video, or by one of [artists] (normalized names). */
internal fun songsIn(watched: List<Song>, artists: Set<String>): List<Song> = watched.filter { song ->
    val channel = song.artist.trim()
    val byKnown = MusicFilters.normalizeArtistName(channel) in artists && song.durationMillis().let { it == 0L || it in 60_000L..480_000L }
    song.isUsable() && !isClearlyVideo(song) && (channel.endsWith(" - Topic", ignoreCase = true) || channel.endsWith("VEVO", ignoreCase = true) ||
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

/** A song by the artist who made most of an album's [songs]; null when they are by many. */
internal fun albumArtist(songs: List<Song>): Song? = songs.filter { leadArtist(it).isNotBlank() }
    .groupBy { MusicFilters.normalizeArtistName(leadArtist(it)) }.values.maxByOrNull { it.size }
    ?.takeIf { it.size * 2 > songs.size }?.let { mine -> mine.firstOrNull { pageIdOf(listOf(it)).isNotEmpty() } ?: mine.first() }

internal fun Song.toStoredSong() = StoredSong(
    videoId = videoId, title = title, artist = artist, thumbnailUrl = thumbnailUrl, durationText = durationText,
    artistId = artistId, albumId = albumId, albumName = albumName, isVideo = isVideo, localUri = localUri, localPath = localPath, isEpisode = isEpisode,
)

/** Reads the account's watch history and subscriptions for Music, now and then. */
internal class MusicAccountTasteStore(private val library: MusicRuntime) {
    private val json = Json { ignoreUnknownKeys = true }
    private val reading = Mutex()
    private val following = Mutex()
    private val linking = Mutex()
    private val listing = Mutex()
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
     * The artists among the subscriptions. YouTube doesn't say which channels are artists, so one that isn't among
     * [artists] is looked up in YouTube Music once, slowly: many requests in a row make it refuse all others too.
     */
    suspend fun readFollowed(context: Context, artists: Set<String>) = withContext(Dispatchers.IO) {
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
            fun open() = _taste.value.let { old -> old.others + old.followed.map { MusicFilters.normalizeArtistName(it.title) } }
                .let { done -> channels.filter { MusicFilters.normalizeArtistName(it.name).let { key -> key.isNotBlank() && key !in done } } }
                .distinctBy { MusicFilters.normalizeArtistName(it.name) }
            // Whoever has songs in the library or the history is an artist. That needs no lookup.
            val sure = open().filter { MusicFilters.normalizeArtistName(it.name) in artists }
            if (sure.isNotEmpty()) keep(context, from) { old ->
                old.copy(followed = old.followed + sure.map { SavedLibraryItem("", it.name, thumbnailUrl = it.thumbnailUrl) })
            }
            val unsure = open()
            for (channel in unsure.take(MAX_LOOKUPS)) {
                if (from != account || paused()) return@withLock
                val key = MusicFilters.normalizeArtistName(channel.name)
                val page = YtMusicRepository.searchPage(channel.name, SearchFilter.ARTISTS).getOrElse { return@withLock pause(context, it) }
                val artist = page.rows.filterIsInstance<SearchResult.Browse>().map { it.item }
                    .firstOrNull { it.type == BrowseType.ARTIST && it.browseId.isNotBlank() && MusicFilters.normalizeArtistName(it.title) == key }
                keep(context, from) { old ->
                    if (artist == null) old.copy(others = old.others + key)
                    else old.copy(followed = old.followed + SavedLibraryItem(artist.browseId, artist.title, thumbnailUrl = artist.thumbnailUrl ?: channel.thumbnailUrl))
                }
                delay(LOOKUP_EVERY_MS)
            }
            // The next few when Music is open in an hour, or all of it again once it is a few hours old.
            keep(context, from) { it.copy(followedAt = if (unsure.size > MAX_LOOKUPS) now - FRESH_MS + 3_600_000L else now) }
        }
    }

    /** Reads the songs in the account's [playlists], each at most once a day. [artists]: normalized names known from the likes. */
    suspend fun readLists(context: Context, playlists: List<MusicAccountPlaylist>, artists: Set<String>) = withContext(Dispatchers.IO) {
        load(context)
        val wanted = playlists.map { it.id }.filter(::isMusicList).take(MAX_LISTS)
        if (wanted.isEmpty() || !listing.tryLock()) return@withContext
        try {
            val from = account
            if (_taste.value.lists.keys.any { it !in wanted }) keep(context, from) { old -> old.copy(lists = old.lists.filterKeys { it in wanted }) }
            for (id in wanted) {
                if (from != account || paused()) return@withContext
                val known = _taste.value.lists[id]
                if (known != null && known.videos >= 0 && System.currentTimeMillis() - known.at < LIST_FRESH_MS) continue
                val songs = library.musicAccountRepository.playlistSongs(id).getOrNull() ?: continue
                val music = musicOfList(songs, artists).map { it.toStoredSong() }
                keep(context, from) { it.copy(lists = it.lists + (id to AccountListSongs(music, System.currentTimeMillis(), songs.size, songs.count(::isClearlyVideo)))) }
                delay(LISTS_EVERY_MS)
            }
        } finally {
            listing.unlock()
        }
    }

    /** Finds the album and artist pages of [songs] that aren't known yet, many with each request. */
    suspend fun readLinks(context: Context, songs: List<Song>) = withContext(Dispatchers.IO) {
        load(context)
        if (!linking.tryLock()) return@withContext
        try {
            val from = account
            val open = songs.filter { it.albumId == null && it.videoId.isNotBlank() && it.localUri == null &&
                _taste.value.links[it.videoId].let { link -> link == null || (link.albumId == null && link.asked < LINKS_ASKED) } }
                .map { it.videoId }.distinct()
            for (batch in open.chunked(LINKS_AT_ONCE)) {
                if (from != account || paused()) return@withContext
                val found = YtMusicRepository.tracksLinks(batch).getOrElse { return@withContext pause(context, it) }
                // An answer without any song says nothing about them.
                if (found.songs.isEmpty()) return@withContext
                keep(context, from) { it.copy(links = it.links + linksOf(batch, found.songs, found.types)) }
                delay(LINKS_EVERY_MS)
            }
        } finally {
            linking.unlock()
        }
    }

    private fun paused() = System.currentTimeMillis() < _taste.value.pausedUntil

    /** YouTube Music said no, or there is no connection: leave it alone, so searching and playing keep working. */
    private fun pause(context: Context, reason: Throwable) {
        val limited = listOf("403", "429").any { it in reason.message.orEmpty() }
        keep(context, account) { it.copy(pausedUntil = System.currentTimeMillis() + if (limited) LIMITED_MS else 15 * 60_000L) }
    }

    private companion object {
        const val FILE = "music_account_taste.json"
        const val FRESH_MS = 3 * 3_600_000L
        const val MAX_SONGS = 300
        const val MAX_LOOKUPS = 20
        const val LOOKUP_EVERY_MS = 10_000L
        const val LINKS_AT_ONCE = 50
        const val LINKS_EVERY_MS = 2_000L
        const val MAX_LISTS = 100
        const val LISTS_EVERY_MS = 3_000L
        const val LIST_FRESH_MS = 24 * 3_600_000L
        const val LIMITED_MS = 6 * 3_600_000L
    }
}
