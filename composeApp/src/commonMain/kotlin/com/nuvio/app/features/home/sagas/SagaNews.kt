package com.nuvio.app.features.home.sagas

import co.touchlab.kermit.Logger
import com.nuvio.app.core.deeplink.buildSagaDeepLinkUrl
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.livetv.data.LiveTvDirs
import com.nuvio.app.features.livetv.data.LiveTvFiles
import com.nuvio.app.features.livetv.model.LiveTvClock
import com.nuvio.app.features.notifications.EpisodeReleaseNotificationPlatform
import com.nuvio.app.features.notifications.EpisodeReleaseNotificationRequest
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.watched.releasedMainSeasonEpisodes
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.getString

/** What is known about one saga since it was last looked at. */
@Serializable
internal data class SagaNews(
    val checkedAt: Long = 0L,
    /** The newest season that is out of each show, by [SagaStop.titleKey]. */
    val seasons: Map<String, Int> = emptyMap(),
    /** Seasons that came out since the check before, one line each, until the user has seen them. */
    val out: List<String> = emptyList(),
    /** What Gemini listed last, without titles nobody knows. Only for the user's own sagas. */
    val fresh: MySaga? = null,
)

@Serializable
internal data class SagaNewsState(val on: Boolean = true, val ranAt: Long = 0L, val sagas: Map<String, SagaNews> = emptyMap())

private const val DAY_MS = 24 * 3_600_000L
private const val WEEK_DAYS = 7

/**
 * The sagas to look at now: each about once a week, a few a day, so there is never a burst of requests.
 * The one that waited longest comes first. Days the app stayed closed are caught up with, so a round takes a week.
 */
internal fun SagaNewsState.due(ids: List<String>, now: Long): List<String> {
    // Not quite a day, or it would be a little later every day.
    if (!on || now - ranAt in 0 until DAY_MS * 5 / 6) return emptyList()
    val perDay = (ids.size + WEEK_DAYS - 1) / WEEK_DAYS
    val days = if (ranAt == 0L) 1 else ((now - ranAt + DAY_MS / 2) / DAY_MS).coerceIn(1L, WEEK_DAYS.toLong()).toInt()
    return ids.filter { now - (sagas[it]?.checkedAt ?: 0L) >= WEEK_DAYS * DAY_MS - DAY_MS / 2 }.sortedBy { sagas[it]?.checkedAt ?: 0L }.take(perDay * days)
}

/** Takes in the newest season that is out of each show. What was out at the first look isn't news. */
internal fun SagaNews.withSeasons(stops: List<SagaStop>, newest: Map<String, Int>): SagaNews {
    val new = stops.filter { it.isShow }.distinctBy { it.titleKey }.flatMap { show ->
        val before = seasons[show.titleKey] ?: return@flatMap emptyList()
        (before + 1..(newest[show.titleKey] ?: before)).map { show.copy(seasons = it..it, episodes = null).line }
    }
    return copy(seasons = seasons + newest, out = (out + new).distinct())
}

/** Seasons that are out but not on the list, though the ones before are. A show listed as a whole has them all. */
private fun MySaga.missingSeasons(news: SagaNews): List<SagaStop> = stops.filter { it.isShow }.groupBy { it.titleKey }.flatMap { (key, listed) ->
    val last = listed.maxOf { it.seasons?.last ?: SagaStop.LAST_SEASON }
    (last + 1..(news.seasons[key] ?: 0)).map { listed.first().copy(seasons = it..it, episodes = null) }
}.filter { it.key !in removed }

private fun MySaga.withSeason(stop: SagaStop): MySaga = copy(orders = orders.map { order ->
    val part = order.parts.indexOfLast { part -> part.stops.any { sagaStopOrNull(it)?.titleKey == stop.titleKey } }
    if (part < 0) return@map order
    order.copy(parts = order.parts.mapIndexed { i, old ->
        if (i != part) return@mapIndexed old
        val at = old.stops.indexOfLast { sagaStopOrNull(it)?.titleKey == stop.titleKey } + 1
        old.copy(stops = old.stops.take(at) + stop.line + old.stops.drop(at))
    })
})

/** The user's own saga with everything new put where it belongs. */
internal fun MySaga.withNews(news: SagaNews): MySaga {
    val filled = news.fresh?.let(::updatedWith) ?: this
    return missingSeasons(news).fold(filled) { saga, season -> saga.withSeason(season) }
}

/** What [withNews] would add. */
internal fun MySaga.additions(news: SagaNews): List<SagaStop> {
    val known = stops.map { it.key }.toSet()
    return withNews(news).stops.filter { it.key !in known }
}

/** Everything to tell about a saga; [own] is null for one that is built in. */
internal fun SagaNews.items(own: MySaga?): List<SagaStop> =
    (own?.additions(this).orEmpty() + out.mapNotNull(::sagaStopOrNull).filter { it.key !in own?.removed.orEmpty() }).distinctBy { it.key }

/**
 * Looks for new titles and seasons of the sagas on Home, while the app is open. Seasons come from the user's
 * add-ons or TMDB; Gemini is asked, once, only about the user's own sagas.
 */
internal object SagaNewsCheck {
    private val log = Logger.withTag("SagaNews")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()
    private var job: Job? = null
    private var openProfile: Int? = null
    private val _state = MutableStateFlow(SagaNewsState())
    val state: StateFlow<SagaNewsState> = _state.asStateFlow()

    suspend fun open(profileId: Int) = withContext(Dispatchers.Default) { lock.withLock { read(profileId) } }

    fun setOn(on: Boolean) = edit { it.copy(on = on) }

    /** The user has seen the news of a saga, whatever they did with it. */
    fun seen(sagaId: String) = edit { state -> state.sagas[sagaId]?.let { state.copy(sagas = state.sagas + (sagaId to it.copy(out = emptyList(), fresh = null))) } ?: state }

    private fun edit(change: (SagaNewsState) -> SagaNewsState) {
        val profileId = ProfileRepository.activeProfileId
        scope.launch { lock.withLock { write(profileId, change) } }
    }

    /** [sagas] are the ones on Home. Goes on when Home is left. */
    fun start(profileId: Int, sagas: List<Saga>) {
        if (job?.isActive == true) return
        job = scope.launch {
            // The app has enough to do when it opens.
            delay(30_000)
            try {
                run(profileId, sagas)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                log.w { "Couldn't look for saga news: ${error::class.simpleName}" }
            }
        }
    }

    private suspend fun run(profileId: Int, sagas: List<Saga>) {
        open(profileId)
        MySagas.open(profileId)
        val now = LiveTvClock.nowMs()
        val due = _state.value.due(sagas.map { it.id }, now)
        if (due.isEmpty()) return
        lock.withLock { write(profileId) { it.copy(ranAt = now) } }
        for (id in due) {
            // The add-ons belong to the active profile.
            if (ProfileRepository.activeProfileId != profileId || !_state.value.on) return
            check(profileId, sagas.first { it.id == id }, now)
        }
    }

    private suspend fun check(profileId: Int, saga: Saga, now: Long) {
        val own = MySagas.sagas.value?.firstOrNull { it.id == saga.id }
        val old = _state.value.sagas[saga.id] ?: SagaNews()
        val stops = saga.orders.flatMap { it.stops }.distinctBy { it.titleKey }
        val newest = newestSeasons(stops.filter { it.isShow })
        // Not at the first look: a saga that was just made comes from Gemini anyway.
        var asked = true
        val fresh = if (own == null || old.checkedAt == 0L) null else {
            SagaAi.ensureLoaded()
            if (SagaAi.key.value == null) null else try {
                SagaAi.ask(own.name, own.wish, once = true, told = findToldEpisodes(own.name, own.stops), profileId = profileId).onlyFound(own)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: SagaAiException) {
                asked = false
                null
            }
        }
        // Without an answer it is asked again tomorrow, behind the sagas that wait longer.
        val checkedAt = if (asked) now else now - (WEEK_DAYS - 1) * DAY_MS
        var new = old
        lock.withLock {
            write(profileId) { state ->
                // What the user has seen meanwhile stays seen.
                val current = state.sagas[saga.id] ?: SagaNews()
                new = current.withSeasons(stops, newest).copy(checkedAt = checkedAt, fresh = fresh ?: current.fresh)
                state.copy(sagas = state.sagas + (saga.id to new))
            }
        }
        val told = old.items(own).map { it.key }.toSet()
        val news = new.items(own).filter { it.key !in told }
        if (news.isNotEmpty()) notify(profileId, saga, news)
    }

    /** Without what no add-on knows: an AI can make up a title. */
    private suspend fun MySaga.onlyFound(own: MySaga): MySaga {
        val extra = own.additions(SagaNews(fresh = this))
        if (extra.isEmpty()) return this
        SagaTitles.find(extra, episodes = false, line = own.stops + extra)
        fun titleOf(stop: SagaStop) = SagaTitles.answers.value[stop.titleKey]?.title
        // An OVA that is on the line already can be written with another year.
        val here = own.stops.filter { !it.isShow }.mapNotNull { titleOf(it)?.ref }.toSet()
        val lost = extra.filter { stop -> titleOf(stop).let { it == null || (!stop.isShow && it.ref in here) } }
        return without(lost)
    }

    private suspend fun newestSeasons(shows: List<SagaStop>): Map<String, Int> {
        SagaTitles.find(shows, episodes = false)
        val today = CurrentDateProvider.todayIsoDate()
        return shows.mapNotNull { show ->
            val title = SagaTitles.answers.value[show.titleKey]?.title ?: return@mapNotNull null
            val meta = try {
                MetaDetailsRepository.fetch(type = title.type, id = title.id, cacheResult = false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            meta?.releasedMainSeasonEpisodes(today)?.mapNotNull { it.season }?.maxOrNull()?.let { show.titleKey to it }
        }.toMap()
    }

    private suspend fun notify(profileId: Int, saga: Saga, news: List<SagaStop>) {
        val first = news.first()
        val season = first.seasons
        val name = if (season == null) first.name else getString(Res.string.sagas_news_season, first.name, season.first)
        val body = if (news.size == 1) getString(Res.string.sagas_news_one, name) else getString(Res.string.sagas_news_several, name, news.size - 1)
        EpisodeReleaseNotificationPlatform.notifyNow(
            EpisodeReleaseNotificationRequest(
                requestId = "saga-news-$profileId-${saga.id}",
                notificationTitle = saga.name,
                notificationBody = body,
                releaseDateIso = "",
                deepLinkUrl = buildSagaDeepLinkUrl(saga.id),
                backdropUrl = SagaTitles.answers.value[first.titleKey]?.title?.banner,
            ),
        )
    }

    private fun read(profileId: Int) {
        if (openProfile == profileId) return
        _state.value = load(profileId)
        openProfile = profileId
    }

    private fun load(profileId: Int): SagaNewsState = LiveTvFiles.readSmall(LiveTvDirs.STATE, MySagas.newsFile(profileId))
        ?.let { runCatching { json.decodeFromString<SagaNewsState>(it) }.getOrNull() } ?: SagaNewsState()

    /** The profile may have been changed since the work for it began. */
    private fun write(profileId: Int, change: (SagaNewsState) -> SagaNewsState) {
        val new = change(if (openProfile == profileId) _state.value else load(profileId))
        LiveTvFiles.writeSmall(LiveTvDirs.STATE, MySagas.newsFile(profileId), json.encodeToString(new))
        if (openProfile == profileId) _state.value = new
    }

    fun forget() {
        job?.cancel()
        openProfile = null
        _state.value = SagaNewsState()
    }
}
