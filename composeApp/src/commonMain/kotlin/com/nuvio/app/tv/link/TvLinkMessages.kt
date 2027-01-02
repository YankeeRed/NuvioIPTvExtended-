package com.nuvio.app.tv.link

import com.nuvio.app.features.player.PersistedPlayerTrackPreference
import com.nuvio.app.features.player.PlayerLaunch
import com.nuvio.app.features.player.SubtitleRequestExtras
import com.nuvio.app.features.streams.StreamSubtitle
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal val tvLinkJson = Json { ignoreUnknownKeys = true; encodeDefaults = false; classDiscriminator = "kind" }

/** What the phone and the TV say to each other, once they know it is them. */
@Serializable
internal sealed interface TvLinkMessage {
    /** The phone, first. */
    @Serializable @SerialName("hello")
    data class Hello(val phone: String) : TvLinkMessage

    /** The TV's answer. [canPlay] once a profile is open there. */
    @Serializable @SerialName("status")
    data class Status(
        val tv: String,
        val signedIn: Boolean = false,
        val canPlay: Boolean = false,
        /** False for a phone that is being set up by another one. */
        val isTv: Boolean = true,
        val playing: Playing? = null,
        /** The text box the remote is on, with what it holds. */
        val field: Field? = null,
        /** Just installed, and waiting for a phone to copy from. */
        val fresh: Boolean = false,
    ) : TvLinkMessage

    @Serializable @SerialName("key")
    data class Key(val key: TvKey) : TvLinkMessage

    @Serializable @SerialName("seek")
    data class Seek(val positionMs: Long) : TvLinkMessage

    @Serializable @SerialName("text")
    data class Text(val text: String, val done: Boolean = false) : TvLinkMessage

    /** A video with its source, to go on with on the TV. */
    @Serializable @SerialName("play")
    data class Play(val id: Int, val video: TvVideo) : TvLinkMessage

    /** A title of which the TV finds the source itself. */
    @Serializable @SerialName("open")
    data class Open(val id: Int, val title: TvTitle) : TvLinkMessage

    @Serializable @SerialName("started")
    data class Started(val id: Int, val ok: Boolean) : TvLinkMessage

    /** The server the phone is signed in to; no address means Nuvio's own. */
    @Serializable @SerialName("server")
    data class Server(val address: String?) : TvLinkMessage

    /** The TV's sign-in code, for the phone to say yes to. */
    @Serializable @SerialName("sign-in")
    data class SignIn(val code: String?) : TvLinkMessage

    /** A piece of the phone's setup, keys and sign-ins included. */
    @Serializable @SerialName("copy")
    data class Copy(val at: Int, val of: Int, val text: String) : TvLinkMessage {
        override fun toString(): String = "Copy(<redacted>)"
    }

    @Serializable @SerialName("copied")
    data class Copied(val ok: Boolean) : TvLinkMessage

    /** Nothing, now and then: the phone is still there. */
    @Serializable @SerialName("here")
    data object Here : TvLinkMessage

    /** The TV no longer wants to know this phone, or the other way round. */
    @Serializable @SerialName("forget")
    data object Forget : TvLinkMessage
}

@Serializable
internal enum class TvKey { UP, DOWN, LEFT, RIGHT, OK, BACK, PLAY_PAUSE, BACK_10, FORWARD_10, LOUDER, QUIETER, MUTE }

@Serializable
internal data class Playing(
    val title: String,
    val line: String? = null,
    val poster: String? = null,
    val on: Boolean = false,
    val live: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
)

@Serializable
internal data class Field(val text: String, val secret: Boolean = false)

/** What Play on a title's page would play. */
@Serializable
internal data class TvTitle(
    val type: String,
    val videoId: String,
    val metaId: String,
    val metaType: String,
    val title: String,
    val logo: String? = null,
    val poster: String? = null,
    val background: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val episodeTitle: String? = null,
    val thumbnail: String? = null,
    val resumeMs: Long? = null,
)

/** A [PlayerLaunch] as far as another device can use it, and the picked audio and subtitles. */
@Serializable
internal data class TvVideo(
    val title: String,
    val url: String,
    val audioUrl: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val responseHeaders: Map<String, String> = emptyMap(),
    val subtitles: List<StreamSubtitle> = emptyList(),
    val streamType: String? = null,
    val logo: String? = null,
    val poster: String? = null,
    val background: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val episodeTitle: String? = null,
    val thumbnail: String? = null,
    val streamTitle: String = "",
    val streamLine: String? = null,
    val bingeGroup: String? = null,
    val about: String? = null,
    val provider: String = "",
    val providerId: String? = null,
    val contentType: String? = null,
    val videoId: String? = null,
    val metaId: String,
    val metaType: String,
    val torrentHash: String? = null,
    val torrentFile: Int? = null,
    val torrentName: String? = null,
    val trackers: List<String> = emptyList(),
    val positionMs: Long = 0,
    val language: String? = null,
    val fileName: String? = null,
    val fileSize: Long? = null,
    val fileHash: String? = null,
    /** A channel of Live TV, which the TV takes from its own list when it has it. */
    val live: Boolean = false,
    val tracks: TvTracks? = null,
) {
    override fun toString(): String = "TvVideo(<redacted>)"

    /** To find a source for it on the TV. */
    fun asTitle() = TvTitle(
        type = contentType ?: metaType, videoId = videoId ?: metaId, metaId = metaId, metaType = metaType, title = title, logo = logo,
        poster = poster, background = background, season = season, episode = episode, episodeTitle = episodeTitle, thumbnail = thumbnail,
        resumeMs = positionMs.takeIf { it > 0 },
    )

    fun launch(profileId: Int) = PlayerLaunch(
        profileId = profileId, title = title, sourceUrl = url, sourceAudioUrl = audioUrl, sourceHeaders = headers,
        sourceResponseHeaders = responseHeaders, externalSubtitles = subtitles, streamType = streamType, logo = logo,
        poster = poster, background = background, seasonNumber = season, episodeNumber = episode, episodeTitle = episodeTitle,
        episodeThumbnail = thumbnail, streamTitle = streamTitle, streamSubtitle = streamLine, bingeGroup = bingeGroup,
        pauseDescription = about, providerName = provider, providerAddonId = providerId, contentType = contentType,
        videoId = videoId, parentMetaId = metaId, parentMetaType = metaType, torrentInfoHash = torrentHash,
        torrentFileIdx = torrentFile, torrentFilename = torrentName, torrentTrackers = trackers, initialPositionMs = positionMs,
        contentLanguage = language, sourceFilename = fileName,
        subtitleExtras = if (fileName == null && fileSize == null && fileHash == null) null else SubtitleRequestExtras(fileName, fileSize, fileHash),
    )
}

@Serializable
internal data class TvTracks(
    val audioLanguage: String? = null,
    val audioName: String? = null,
    val subtitles: String? = null,
    val subtitleLanguage: String? = null,
    val subtitleName: String? = null,
    val subtitleForced: Boolean? = null,
    val subtitleId: String? = null,
    val subtitleUrl: String? = null,
    val subtitleAddon: String? = null,
) {
    fun preference() = PersistedPlayerTrackPreference(
        subtitleType = subtitles, subtitleLanguage = subtitleLanguage, subtitleName = subtitleName, subtitleIsForced = subtitleForced,
        addonSubtitleId = subtitleId, addonSubtitleUrl = subtitleUrl, addonSubtitleAddonName = subtitleAddon,
        audioLanguage = audioLanguage, audioName = audioName,
    )
}

internal fun PersistedPlayerTrackPreference.forTv() = TvTracks(
    audioLanguage, audioName, subtitleType, subtitleLanguage, subtitleName, subtitleIsForced, addonSubtitleId, addonSubtitleUrl, addonSubtitleAddonName,
)

/** Why the TV can't take a video over. */
internal enum class TvCant { ON_PHONE, PORTAL }

/** Null when a TV can play it. A file on the phone stays there, and a portal's link works once. */
internal fun PlayerLaunch.cantGoToTv(live: Boolean): TvCant? {
    // The TV has the portal's channel too, and gets a link of its own for it.
    if (stalkerMediaPolicy != null) return if (live) null else TvCant.PORTAL
    if (torrentInfoHash != null) return null
    val host = sourceUrl.substringAfter("://", "").substringBefore('/').substringAfterLast('@').substringBefore(':').lowercase()
    val scheme = sourceUrl.substringBefore("://", "").lowercase()
    return if (scheme !in setOf("http", "https", "rtmp", "rtsp", "udp", "rtp") || host.isBlank() || host == "localhost" || host.startsWith("127.") || host.startsWith("[::1")) TvCant.ON_PHONE else null
}

internal fun PlayerLaunch.forTv(live: Boolean, tracks: TvTracks?) = TvVideo(
    title = title,
    // A torrent is served from the phone itself; the TV gets it on its own.
    url = if (torrentInfoHash != null || stalkerMediaPolicy != null) "" else sourceUrl,
    audioUrl = sourceAudioUrl.takeIf { torrentInfoHash == null }, headers = sourceHeaders, responseHeaders = sourceResponseHeaders,
    subtitles = externalSubtitles.filter { it.url.startsWith("http", ignoreCase = true) }, streamType = streamType, logo = logo, poster = poster,
    background = background, season = seasonNumber, episode = episodeNumber, episodeTitle = episodeTitle, thumbnail = episodeThumbnail,
    streamTitle = streamTitle, streamLine = streamSubtitle, bingeGroup = bingeGroup, about = pauseDescription, provider = providerName,
    providerId = providerAddonId, contentType = contentType, videoId = videoId, metaId = parentMetaId, metaType = parentMetaType,
    torrentHash = torrentInfoHash, torrentFile = torrentFileIdx, torrentName = torrentFilename, trackers = torrentTrackers,
    positionMs = if (live) 0 else initialPositionMs, language = contentLanguage, fileName = sourceFilename ?: subtitleExtras?.filename,
    fileSize = subtitleExtras?.videoSize, fileHash = subtitleExtras?.videoHash, live = live, tracks = tracks,
)
