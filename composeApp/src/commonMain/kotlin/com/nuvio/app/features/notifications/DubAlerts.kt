package com.nuvio.app.features.notifications

import co.touchlab.kermit.Logger
import com.nuvio.app.core.deeplink.buildMetaDeepLinkUrl
import com.nuvio.app.core.time.EpisodeReleaseDatePlatform
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.buildAddonResourceUrl
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.addons.httpGetText
import com.nuvio.app.features.calendar.CalendarSeries
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.livetv.data.LiveTvDirs
import com.nuvio.app.features.livetv.data.LiveTvFiles
import com.nuvio.app.features.player.isAnimeContent
import com.nuvio.app.features.streams.StreamParser
import com.nuvio.app.features.streams.supportsStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.getString

/**
 * Says when the English dub of an anime episode is out. No service announces that for every show, so
 * the profile's own add-ons are asked for the episode's sources until one of them is dubbed: when
 * the app is opened, and a few times a day in the background.
 */
internal object DubAlerts {
    private const val PREFIX = "dub_alerts_"
    private const val LOOKUPS_PER_RUN = 12
    private const val SHOWS_PER_RUN = 15
    private const val SOURCE_WAIT_MS = 30_000L
    private val log = Logger.withTag("DubAlerts")
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Mutex()

    private fun load(profileId: Int): DubAlertState =
        LiveTvFiles.readSmall(LiveTvDirs.STATE, file(profileId))
            ?.let { runCatching { json.decodeFromString<DubAlertState>(it) }.getOrNull() } ?: DubAlertState()

    private fun save(profileId: Int, state: DubAlertState) =
        LiveTvFiles.writeSmall(LiveTvDirs.STATE, file(profileId), json.encodeToString(state))

    private fun file(profileId: Int) = "$PREFIX$profileId.json"

    fun forget(profileId: Int) = LiveTvFiles.delete(LiveTvDirs.STATE, file(profileId))

    fun forgetAll() = LiveTvFiles.list(LiveTvDirs.STATE).filter { it.startsWith(PREFIX) }
        .forEach { LiveTvFiles.delete(LiveTvDirs.STATE, it) }

    /** With the app open: takes in what is followed now, then looks. */
    suspend fun update(profileId: Int, series: List<CalendarSeries>) = withContext(Dispatchers.Default) {
        val waiting = lock.withLock {
            var state = load(profileId)
            state = state.copy(anime = state.anime + findAnime(series, state.anime)).following(series, now())
            val addons = AddonRepository.uiState.value.addons.enabledAddons().mapNotNull { it.manifest }
                .filter { manifest -> state.waiting.any { manifest.supportsStream(it.contentType, it.videoId) } }
                .map { it.transportUrl }.distinct()
            // Their manifests may still be loading: keep the ones from last time.
            if (addons.isNotEmpty()) state = state.copy(addons = addons)
            save(profileId, state)
            state.waiting.isNotEmpty() && state.addons.isNotEmpty()
        }
        EpisodeReleaseNotificationPlatform.setDubChecks(waiting)
        if (waiting) check(profileId)
    }

    private suspend fun findAnime(series: List<CalendarSeries>, known: Map<String, Boolean>): Map<String, Boolean> =
        series.filter { it.contentId !in known && it.episodes.isNotEmpty() }.take(SHOWS_PER_RUN).mapNotNull { show ->
            if (isAnimeContent(show.contentId, emptyList(), null)) return@mapNotNull show.contentId to true
            val meta = try {
                MetaDetailsRepository.fetch(show.contentType, show.contentId, cacheResult = false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            } ?: return@mapNotNull null
            show.contentId to isAnimeContent(meta.id, meta.genres, meta.country)
        }.toMap()

    /** Also run on its own in the background, so nothing here may need the rest of the app. */
    suspend fun check(profileId: Int) = withContext(Dispatchers.Default) {
        lock.withLock {
            var state = load(profileId)
            val looked = HashSet<String>()
            val news = ArrayList<DubWait>()
            while (looked.size < LOOKUPS_PER_RUN) {
                val wait = state.nextToCheck(now(), looked) ?: break
                looked += wait.videoId
                val dubbed = isDubbed(wait, state.addons) ?: continue
                if (dubbed && wait.isNews(now())) news += wait
                state = state.checked(wait, dubbed, now())
                save(profileId, state)
            }
            news.groupBy { it.contentId }.values.forEach { notify(profileId, it.sortedWith(compareBy({ it.season }, { it.episode }))) }
        }
    }

    /** Null when no add-on answered. */
    private suspend fun isDubbed(wait: DubWait, addons: List<String>): Boolean? = coroutineScope {
        val answers = addons.map { addon ->
            async {
                try {
                    withTimeoutOrNull(SOURCE_WAIT_MS) {
                        val url = buildAddonResourceUrl(addon, "stream", wait.contentType, wait.videoId)
                        hasEnglishDub(StreamParser.parse(httpGetText(url), addonName = "", addonId = ""))
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
            }
        }.awaitAll().filterNotNull()
        if (answers.isEmpty()) null else answers.any { it }
    }

    private suspend fun notify(profileId: Int, episodes: List<DubWait>) {
        val first = episodes.first()
        val code = getString(Res.string.compose_player_episode_code_full, first.season, first.episode)
        val body = if (episodes.size == 1) getString(Res.string.notifications_dub_body, listOfNotNull(code, first.title?.takeIf { it.isNotBlank() }).joinToString(" · "))
        else getString(Res.string.notifications_dub_body_several, code, episodes.size - 1)
        runCatching {
            EpisodeReleaseNotificationPlatform.notifyNow(
                EpisodeReleaseNotificationRequest(
                    requestId = "episode-dub-$profileId-${first.videoId}",
                    notificationTitle = first.show,
                    notificationBody = body,
                    releaseDateIso = "",
                    deepLinkUrl = buildMetaDeepLinkUrl(type = first.contentType, id = first.contentId),
                    backdropUrl = first.image,
                ),
            )
        }.onFailure { log.w(it) { "Couldn't show a dub notification" } }
    }

    private fun now(): Long = EpisodeReleaseDatePlatform.nowEpochMs()
}
