package com.nuvio.app.features.home.sagas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nuvio.app.core.media.isEpisodicType
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.features.insights.TitleFacts
import com.nuvio.app.features.insights.TitleFactsRepository
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watched.WatchedUiState
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import kotlin.concurrent.Volatile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** What the player has on. [number] counts a show's episodes from its very first one, without specials. */
internal data class SagaPlaying(
    /** The [SagaTitle.ref] of it. */
    val id: String,
    val name: String,
    val isShow: Boolean,
    val season: Int? = null,
    val number: Int = 0,
    /** The season of the episode after this one; null when there is none, or only one of a season that isn't out. */
    val nextSeason: Int? = null,
    val nextVideoId: String? = null,
)

/** What comes after the video that is on. [auto]: the user is playing this saga, so it may go on by itself. */
internal data class SagaNext(val sagaId: String, val sagaName: String, val item: ContinueWatchingItem, val auto: Boolean)

/** Where [playing] is on the line; null when it isn't on it. */
internal fun SagaOrder.placeOf(playing: SagaPlaying, titleId: (SagaStop) -> String?): Int? {
    fun here(stop: SagaStop) = !playing.isShow || stop.has(playing.season, playing.number)
    // Another add-on can have another id for it. Then its name has to do, if only one title is called that.
    val its = stops.filter { titleId(it) == playing.id }.ifEmpty {
        val wanted = plainTitle(playing.name)
        stops.filter { stop -> stop.isShow == playing.isShow && stop.names.any { plainTitle(it) == wanted } }
            .takeIf { same -> wanted.isNotEmpty() && same.distinctBy { it.titleKey }.size == 1 }.orEmpty()
    }
    return its.firstOrNull(::here)?.let(stops::indexOf)
}

/** The stops that can follow [playing], the nearest first; empty while its own stop, or simply the next episode, goes on. */
internal fun SagaOrder.after(playing: SagaPlaying, place: Int): List<SagaStop> {
    fun hasNextEpisode(stop: SagaStop) = playing.nextSeason != null && stop.has(playing.nextSeason, playing.number + 1)
    val stop = stops[place]
    if (playing.isShow && hasNextEpisode(stop)) return emptyList()
    val rest = stops.drop(place + 1)
    return if (playing.isShow && rest.firstOrNull()?.let { it.titleKey == stop.titleKey && hasNextEpisode(it) } == true) emptyList() else rest
}

internal fun Saga.order(picked: Map<String, String>): SagaOrder = orders.firstOrNull { it.name == picked[id] } ?: orders.first()

internal fun sagaKnowledge(answers: Map<String, SagaAnswer>, facts: Map<String, TitleFacts>, watched: WatchedUiState, fullyWatched: Set<String>) = SagaKnowledge(
    answers = answers,
    facts = facts,
    watched = watched.items,
    watchedKeys = watched.watchedKeys,
    fullyWatchedKeys = fullyWatched,
    thisYear = CurrentDateProvider.todayIsoDate().take(4).toInt(),
)

/** Makes a saga a playlist: the player goes on with the next stop of the order that is picked. */
internal object SagaPlaylist {
    /** The saga that is being played since the app was opened. */
    @Volatile private var session: String? = null

    /** Videos that started by themselves without anybody touching the player, handed to the player that opens next. */
    @Volatile private var unattended: Int = 0

    fun takeUnattended(): Int = unattended.also { unattended = 0 }

    suspend fun start(profileId: Int, sagaId: String) {
        session = sagaId
        unattended = 0
        SagaTitles.setPlaying(profileId, sagaId)
    }

    suspend fun goOn(profileId: Int, next: SagaNext, unattended: Int) {
        start(profileId, next.sagaId)
        this.unattended = unattended
    }

    /**
     * What follows [playing]: in the saga that was played last, and otherwise in one the user made. Those that are
     * built in have to be started first, or every well-known film would come with a next one.
     */
    suspend fun next(profileId: Int, playing: SagaPlaying): SagaNext? = withContext(Dispatchers.Default) {
        SagaTitles.load()
        MySagas.open(profileId)
        val own = MySagas.sagas.value.orEmpty().mapNotNull { it.toSaga() }
        val last = SagaTitles.playing.value[profileId.toString()]
        val sagas = ((own + builtInSagas(MySagas.deleted.value)).filter { it.id == last } + own).distinctBy { it.id }
        fun idOf(stop: SagaStop) = SagaTitles.answers.value[stop.titleKey]?.title?.ref
        for (saga in sagas) {
            val order = saga.order(SagaTitles.orders.value)
            val place = order.placeOf(playing, ::idOf) ?: continue
            for (stop in order.after(playing, place)) {
                SagaTitles.find(listOf(stop), line = order.stops)
                val title = SagaTitles.answers.value[stop.titleKey]?.title ?: continue
                val status = sagaKnowledge(
                    SagaTitles.answers.value, TitleFactsRepository.facts.value, WatchedRepository.uiState.value, WatchedRepository.fullyWatchedSeriesKeys.value,
                ).status(stop)
                // What was seen before is skipped.
                if (status.state != StopState.Ahead && status.state != StopState.Started) continue
                val item = playItem(stop, title) ?: if (title.type.isEpisodicType()) continue else title.asItem()
                // Simply the next episode: the player goes on with that anyway.
                if (item.parentMetaId == playing.id && item.videoId == playing.nextVideoId) return@withContext null
                return@withContext SagaNext(saga.id, saga.name, item, auto = saga.id == session)
            }
            return@withContext null
        }
        null
    }

    private fun SagaTitle.asItem() = ContinueWatchingItem(
        parentMetaId = id, parentMetaType = type, videoId = id, title = name, subtitle = "", imageUrl = banner ?: poster,
        poster = poster, background = banner, resumePositionMs = 0L, durationMs = 0L, progressFraction = 0f,
    )
}

/** Offers the next stop over the video. [countdown]: it starts by itself in so many seconds. */
@Composable
internal fun SagaNextCard(
    next: SagaNext,
    countdown: Int?,
    /** "S4 E6", when the show itself goes on with another episode. */
    nextEpisode: String?,
    onPlay: () -> Unit,
    onNextEpisode: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PlatformBackHandler(enabled = true, onBack = onDismiss)
    val shape = RoundedCornerShape(16.dp)
    val item = next.item
    Column(
        modifier.widthIn(max = 340.dp).clip(shape).background(Color(0xFF191919).copy(alpha = 0.93f)).border(1.dp, Color.White.copy(alpha = 0.12f), shape).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AsyncImage(
                model = item.imageUrl ?: item.poster, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(width = 78.dp, height = 44.dp).clip(RoundedCornerShape(9.dp)).background(Color.White.copy(alpha = 0.08f)),
            )
            Column(Modifier.weight(1f)) {
                CardText(stringResource(Res.string.sagas_next_in, next.sagaName), small = true)
                CardText(item.title, small = false)
                if (item.seasonNumber != null && item.episodeNumber != null) {
                    CardText(stringResource(Res.string.sagas_next_episode, item.seasonNumber, item.episodeNumber), small = true)
                }
                if (countdown != null) CardText(stringResource(Res.string.sagas_next_countdown, countdown), small = true)
            }
            Icon(
                Icons.Rounded.Close, stringResource(Res.string.action_close), tint = Color.White.copy(alpha = 0.75f),
                modifier = Modifier.clip(CircleShape).clickable(onClick = onDismiss).padding(6.dp).size(18.dp),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CardButton(stringResource(Res.string.detail_btn_play), filled = true, onClick = onPlay)
            if (nextEpisode != null) CardButton(stringResource(Res.string.sagas_next_skip, nextEpisode), filled = false, onClick = onNextEpisode)
        }
    }
}

@Composable
private fun CardText(text: String, small: Boolean) = Text(
    text, color = Color.White.copy(alpha = if (small) 0.8f else 1f), fontSize = if (small) 11.sp else 13.sp,
    fontWeight = if (small) FontWeight.Medium else FontWeight.SemiBold, maxLines = if (small) 1 else 2, overflow = TextOverflow.Ellipsis,
)

@Composable
private fun CardButton(text: String, filled: Boolean, onClick: () -> Unit) = Text(
    text, color = if (filled) Color.Black else Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
    modifier = Modifier.clip(CircleShape).background(if (filled) Color.White else Color.White.copy(alpha = 0.12f)).clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 8.dp),
)
