package com.nuvio.app.features.anilist

import co.touchlab.kermit.Logger
import com.nuvio.app.core.media.isEpisodicType
import com.nuvio.app.core.time.isoEpochDay
import com.nuvio.app.core.time.parseIsoCalendarDate
import com.nuvio.app.features.addons.httpRequestRaw
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.tracking.TRACKING_COMPLETION_BAR_PERCENT
import com.nuvio.app.features.tracking.TrackingMediaReference
import com.nuvio.app.features.tracking.TrackingScrobbleAction
import com.nuvio.app.features.tracking.TrackingScrobbleEvent
import com.nuvio.app.features.tracking.extractTrackingYear
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/** The last thing AniList was told, shown on its card. [episode] is 0 for a film. */
internal data class AniListNews(val profileId: Int, val title: String, val episode: Int, val kind: Kind) {
    enum class Kind { Sent, NotFound, Failed }
}

/** Puts watched anime on the user's AniList. Only forward, and only when it is clear what was watched. */
internal object AniListProgress {
    private const val API = "https://graphql.anilist.co"
    private const val MAX_BYTES = 2 * 1024 * 1024
    private const val MAX_SEASONS = 15
    private const val FIELDS =
        "id format episodes startDate{year month day} title{romaji english} synonyms relations{edges{relationType node{id type}}}"

    private val log = Logger.withTag("AniList")
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** One at a time: AniList allows few requests a minute. */
    private val lock = Mutex()
    private val entries = mutableMapOf<Int, AniListEntry>()
    private val beginnings = mutableMapOf<String, Int>()
    private val _news = MutableStateFlow<AniListNews?>(null)
    val news: StateFlow<AniListNews?> = _news.asStateFlow()

    private class Refused : Exception()
    private class Unreachable(message: String) : Exception(message)

    fun signedIn(profileId: Int) {
        _news.value = null
        scope.launch {
            val account = AniListAccounts.load(profileId) ?: return@launch
            attempt(profileId, account) {
                val data = ask(account.token, "query{Viewer{name}}", JsonObject(emptyMap()))
                data["Viewer"].at("name").text?.let { AniListAccounts.setName(profileId, account.token, it) }
            }
        }
    }

    /** Called with everything the trackers hear about a playback. */
    fun onPlayback(profileId: Int, action: TrackingScrobbleAction, event: TrackingScrobbleEvent) {
        if (action == TrackingScrobbleAction.START || !isWatched(event.progressPercent, event.contentEndPercent)) return
        scope.launch {
            val account = AniListAccounts.load(profileId) ?: return@launch
            val title = event.media.title ?: return@launch
            for (wait in listOf(20_000L, 180_000L, 0L)) {
                val sent = lock.withLock { attempt(profileId, account) { record(profileId, account.token, event.media, title) } }
                if (sent != null || AniListAccounts.load(profileId)?.token != account.token) return@launch
                delay(wait)
            }
            _news.value = AniListNews(profileId, title, event.media.episode?.number ?: 0, AniListNews.Kind.Failed)
        }
    }

    fun isWatched(percent: Double, contentEndPercent: Double?): Boolean =
        percent >= TRACKING_COMPLETION_BAR_PERCENT || (contentEndPercent != null && percent >= contentEndPercent)

    /** Null when it failed and may work later. */
    private suspend fun attempt(profileId: Int, account: AniListAccount, block: suspend () -> Unit): Unit? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Refused) {
        AniListAccounts.signOut(profileId, account.token)
        null
    } catch (error: Exception) {
        log.w { "AniList: ${error.message}" }
        null
    }

    private suspend fun record(profileId: Int, token: String, media: TrackingMediaReference, title: String) {
        val number = media.episode?.number
        val (entry, episode) = find(token, media, title) ?: return
        fun news(kind: AniListNews.Kind) {
            _news.value = AniListNews(profileId, title, number ?: 0, kind)
        }
        if (entry == null) return news(AniListNews.Kind.NotFound)
        val variables = buildJsonObject { put("id", entry.id) }
        val listed = ask(token, "query(\$id:Int){Media(id:\$id){mediaListEntry{status progress}}}", variables)["Media"].at("mediaListEntry")
        val now = (listed as? JsonObject)?.let { AniListState(it["status"].text, it["progress"].number ?: 0) }
        AniListMatching.change(now, episode, entry.episodes)?.let { change ->
            ask(
                token,
                "mutation(\$id:Int,\$progress:Int,\$status:MediaListStatus){SaveMediaListEntry(mediaId:\$id,progress:\$progress,status:\$status){id}}",
                buildJsonObject { put("id", entry.id); put("progress", change.progress); put("status", change.status) },
            )
        }
        news(AniListNews.Kind.Sent)
    }

    /** Null when it is no anime; an entry of null when it is one that wasn't found. */
    private suspend fun find(token: String, media: TrackingMediaReference, title: String): Pair<AniListEntry?, Int>? {
        val episode = media.episode
        if (media.ids.anilist != null || media.ids.mal != null) {
            // These ids already mean one season, and its episodes are counted from 1.
            val key = if (media.ids.anilist != null) "id" else "idMal"
            val variables = buildJsonObject { put("id", (media.ids.anilist ?: media.ids.mal)!!) }
            return parseEntry(ask(token, "query(\$id:Int){Media($key:\$id,type:ANIME){$FIELDS}}", variables)["Media"]) to (episode?.number ?: 1)
        }
        val catalog = media.catalog ?: return null
        val meta = MetaDetailsRepository.fetch(type = catalog.contentType, id = catalog.contentId) ?: return null
        if (media.ids.kitsu == null && meta.genres.none { it.equals("animation", ignoreCase = true) || it.equals("anime", ignoreCase = true) }) return null
        if (episode == null || !catalog.contentType.isEpisodicType()) {
            if (episode != null) return null
            val film = AniListMatching.film(search(token, meta.name), meta.name, extractTrackingYear(meta.releaseInfo) ?: media.year)
            return film to 1
        }
        val aired = meta.airedEpisodes()
        val season = episode.season ?: 1
        val target = aired.firstOrNull { it.season == season && it.number == episode.number }?.day
        val firstDay = aired.filter { it.season > 0 }.mapNotNull { it.day }.minOrNull()
        if (target == null || firstDay == null) return null to episode.number
        val first = beginnings[meta.id]?.let { entries[it] }
            ?: AniListMatching.firstSeason(search(token, meta.name), meta.name, firstDay)?.also { beginnings[meta.id] = it.id }
            ?: return null to episode.number
        return AniListMatching.place(seasonsFrom(token, first, target), aired, season, episode.number) ?: (null to episode.number)
    }

    private fun MetaDetails.airedEpisodes(): List<AiredEpisode> = videos.mapNotNull { video ->
        val number = video.episode ?: return@mapNotNull null
        val day = parseIsoCalendarDate(video.released?.take(10))?.let { date -> runCatching { isoEpochDay(date) }.getOrNull() }
        AiredEpisode(video.season ?: 1, number, day)
    }

    /** [first] and what follows it, films in between included, as far as [untilDay]. */
    private suspend fun seasonsFrom(token: String, first: AniListEntry, untilDay: Long): List<AniListEntry> {
        val found = linkedMapOf(first.id to first)
        val next = ArrayDeque(first.sequels)
        while (next.isNotEmpty() && found.size < MAX_SEASONS) {
            val id = next.removeFirst()
            if (id in found) continue
            val entry = entries[id] ?: fetchEntry(token, id) ?: continue
            entries[id] = entry
            found[id] = entry
            if (entry.startDay == null || entry.startDay <= untilDay + 2) next += entry.sequels
        }
        return found.values.toList()
    }

    private suspend fun fetchEntry(token: String, id: Int): AniListEntry? {
        delay(700)
        return parseEntry(ask(token, "query(\$id:Int){Media(id:\$id){$FIELDS}}", buildJsonObject { put("id", id) })["Media"])
    }

    private suspend fun search(token: String, name: String): List<AniListEntry> {
        val query = "query(\$name:String){Page(perPage:12){media(search:\$name,type:ANIME){$FIELDS}}}"
        val found = ask(token, query, buildJsonObject { put("name", name) })["Page"].at("media") as? JsonArray
        return found.orEmpty().mapNotNull(::parseEntry).onEach { entries[it.id] = it }
    }

    internal fun parseEntry(element: JsonElement?): AniListEntry? {
        val media = element as? JsonObject ?: return null
        val start = media["startDate"]
        val year = start.at("year").number
        val month = start.at("month").number
        val day = start.at("day").number
        val names = listOfNotNull(media["title"].at("english").text, media["title"].at("romaji").text) +
            (media["synonyms"] as? JsonArray).orEmpty().mapNotNull { it.text }
        return AniListEntry(
            id = media["id"].number ?: return null,
            format = media["format"].text,
            episodes = media["episodes"].number,
            startDay = if (year == null || month == null || day == null) null else {
                isoEpochDay("$year-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}")
            },
            year = year,
            names = names,
            sequels = (media["relations"].at("edges") as? JsonArray).orEmpty()
                .filter { it.at("relationType").text == "SEQUEL" && it.at("node").at("type").text == "ANIME" }
                .mapNotNull { it.at("node").at("id").number },
        )
    }

    private suspend fun ask(token: String, query: String, variables: JsonObject): JsonObject {
        val response = httpRequestRaw(
            method = "POST",
            url = API,
            headers = mapOf("Content-Type" to "application/json", "Accept" to "application/json", "Authorization" to "Bearer $token"),
            body = buildJsonObject { put("query", query); put("variables", variables) }.toString(),
            maxResponseBodyBytes = MAX_BYTES,
        )
        val answer = runCatching { json.parseToJsonElement(response.body) as? JsonObject }.getOrNull()
        if (response.status in 200..299 && answer?.get("data") is JsonObject) return answer.getValue("data") as JsonObject
        val problem = (answer?.get("errors") as? JsonArray)?.firstOrNull().at("message").text.orEmpty()
        if (response.status == 401 || problem.contains("invalid token", ignoreCase = true)) throw Refused()
        // Asked for something that isn't there: an empty answer, not a failure.
        if (response.status == 404) return JsonObject(emptyMap())
        throw Unreachable("${response.status} $problem")
    }

    private fun JsonElement?.at(name: String): JsonElement? = (this as? JsonObject)?.get(name)
    private val JsonElement?.text: String? get() = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
    private val JsonElement?.number: Int? get() = (this as? JsonPrimitive)?.intOrNull
}
