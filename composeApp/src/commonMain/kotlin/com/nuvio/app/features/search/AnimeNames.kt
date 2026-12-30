package com.nuvio.app.features.search

import com.nuvio.app.features.addons.httpRequestRaw
import com.nuvio.app.features.livetv.model.LiveTvClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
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
import kotlinx.serialization.json.put

/** What an anime is called in English, Japanese and other languages, asked of AniList. It needs no account. */
internal object AnimeNames {
    private const val API = "https://graphql.anilist.co"
    private const val QUERY = "query(\$name:String){Page(perPage:6){media(search:\$name,type:ANIME){title{english romaji native} synonyms}}}"

    /** AniList answers about thirty questions a minute. */
    private const val BETWEEN_MS = 2_100L
    private const val REST_MS = 60_000L
    private const val MAX_REMEMBERED = 300

    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Mutex()
    private val remembered = LinkedHashMap<String, List<List<String>>>()
    private var nextAt = 0L
    private var restUntil = 0L

    /** The names of each anime found for [name], English first. Null when AniList didn't answer. */
    suspend fun search(name: String): List<List<String>>? = lock.withLock {
        remembered[name]?.let { return it }
        if (LiveTvClock.nowMs() < restUntil) return null
        delay((nextAt - LiveTvClock.nowMs()).coerceIn(0L, BETWEEN_MS))
        val response = try {
            httpRequestRaw(
                method = "POST",
                url = API,
                headers = mapOf("Content-Type" to "application/json", "Accept" to "application/json"),
                body = buildJsonObject {
                    put("query", QUERY)
                    put("variables", buildJsonObject { put("name", name) })
                }.toString(),
                silenceMs = 10_000L,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return null
        } finally {
            nextAt = LiveTvClock.nowMs() + BETWEEN_MS
        }
        if (response.status !in 200..299) {
            restUntil = LiveTvClock.nowMs() + REST_MS
            return null
        }
        val found = parse(response.body) ?: return null
        if (remembered.size >= MAX_REMEMBERED) remembered.remove(remembered.keys.first())
        remembered[name] = found
        return found
    }

    internal fun parse(body: String): List<List<String>>? {
        val answer = runCatching { json.parseToJsonElement(body) }.getOrNull()
        val media = answer.at("data").at("Page").at("media") as? JsonArray ?: return null
        return media.map { anime ->
            val title = anime.at("title")
            (listOf("english", "romaji", "native").map { title.at(it).text } + (anime.at("synonyms") as? JsonArray).orEmpty().map { it.text }).filterNotNull()
        }.filter { it.isNotEmpty() }
    }

    /** All names of the anime that one of [names] is, and whether AniList answered. */
    suspend fun of(names: List<String>): Pair<List<String>?, Boolean> {
        for (name in names.take(MAX_NAMES)) {
            val whole = withoutSeason(name)
            val words = whole.split(' ')
            // Romaji is spelled in many ways, and only a shorter piece is then found.
            val start = words.take(4).joinToString(" ").takeIf { words.size > 5 }
            for (query in listOfNotNull(whole, start)) {
                val found = search(query) ?: return null to false
                found.firstOrNull { isOneOf(name, it) }?.let { return it to true }
            }
        }
        return null to true
    }

    /** Whether [name] is one of [names], whatever season either of them is and with some room for spelling. */
    internal fun isOneOf(name: String, names: List<String>): Boolean {
        val wanted = withoutSeason(name)
        val plain = TitleLookup.plain(wanted)
        if (plain.length < 3) return false
        val words = TitleLookup.wordsOf(wanted)
        return names.map(::withoutSeason).any { other ->
            if (TitleLookup.plain(other) == plain) return@any true
            if (words.size < 4) return@any false
            val others = TitleLookup.wordsOf(other)
            val shared = words.intersect(others).size
            fun numbers(all: Set<String>) = all.filter { word -> word.all(Char::isDigit) }
            // Some releases leave out half of a long name.
            (words.size >= 5 && shared == words.size && words.size * 2 >= others.size) ||
                (numbers(words) == numbers(others) && 2.0 * shared / (words.size + others.size) >= 0.75)
        }
    }

    internal fun withoutSeason(name: String): String =
        name.replace(SEASON, "").replace(LAST_NUMBER, "").trim().ifEmpty { name.trim() }

    private val SEASON = Regex("""(?i)[\s:,(-]*(?:\bseason\s*\d+|\b\d+(?:st|nd|rd|th)\s+season|\bS\d{1,2}\b|第\s*.{1,2}\s*[季期]|\b(?:part|cour)\s*\d+).*$""")
    private val LAST_NUMBER = Regex("""\s+(?:II|III|IV|[2-9]|0\d)$""")
    private const val MAX_NAMES = 2

    private fun JsonElement?.at(name: String): JsonElement? = (this as? JsonObject)?.get(name)
    private val JsonElement?.text: String? get() = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
}
