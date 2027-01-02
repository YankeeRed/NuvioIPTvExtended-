package com.nuvio.app.tv.link

import com.nuvio.app.ContentPlayAction
import com.nuvio.app.features.livetv.model.LiveChannel
import com.nuvio.app.features.livetv.player.LiveTvPlayback
import com.nuvio.app.features.livetv.ui.LiveTvViewState
import com.nuvio.app.tv.TvMode

/** This device can send videos to a TV. */
internal val canPlayOnTv: Boolean get() = TvLinkNet.available && !TvMode.on

/** Play, but on the TV, which finds the source itself. */
internal val playTitleOnTv: ContentPlayAction = { type, videoId, metaId, metaType, title, logo, poster, background, season, episode, episodeTitle, thumbnail, _, resumeMs ->
    TvLinkPhone.open(
        TvLinkPlan(
            name = if (episode == null) title else "$title S${season ?: 1}E$episode",
            title = TvTitle(type, videoId, metaId, metaType, title, logo, poster, background, season, episode, episodeTitle, thumbnail, resumeMs),
        ),
    )
}

internal fun playChannelOnTv(channel: LiveChannel) = TvLinkPhone.open(TvLinkPlan(channel.name, video = { channel.forTv() }))

internal fun LiveChannel.forTv() = TvVideo(
    // A portal's link is made for one device.
    title = name, url = if (stalker != null) "" else url, headers = headers, logo = logo, poster = logo, streamTitle = name, streamLine = group,
    provider = sourceName, providerId = LiveTvPlayback.PROVIDER_ID, contentType = LiveTvPlayback.CONTENT_TYPE, videoId = key, metaId = key,
    metaType = LiveTvPlayback.CONTENT_TYPE, live = true,
)

/** The TV's own channel for what the phone sent: the same one, or else the one with its name. */
internal fun channelFor(video: TvVideo): LiveChannel? = channelFor(video, LiveTvViewState.list.value.visible)

internal fun channelFor(video: TvVideo, channels: List<LiveChannel>): LiveChannel? =
    channels.firstOrNull { it.key == video.videoId } ?: channels.firstOrNull { it.name.equals(video.streamTitle.ifBlank { video.title }, ignoreCase = true) }
