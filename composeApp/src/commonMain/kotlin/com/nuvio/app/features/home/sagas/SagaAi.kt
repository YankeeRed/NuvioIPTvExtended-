package com.nuvio.app.features.home.sagas

import com.nuvio.app.features.addons.RawHttpResponse
import com.nuvio.app.features.addons.httpRequestRaw
import com.nuvio.app.features.livetv.model.LiveTvClock
import com.nuvio.app.features.torrentsearch.TorrentSearchStorage
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

internal enum class SagaAiProblem { Key, Limit, Busy, Unreachable, Answer, NoSuchSaga }

/** [detail]: a technical word or two to find the cause with, never the key. */
internal class SagaAiException(val problem: SagaAiProblem, val detail: String? = null) : Exception(problem.name)

/** Asks Google's Gemini, with the user's own key, what belongs to a franchise and in which order. */
internal object SagaAi {
    const val KEY_PAGE = "https://aistudio.google.com/apikey"
    private const val API = "https://generativelanguage.googleapis.com/v1beta"
    private const val BEST = "gemini-flash-latest"
    private const val LIGHT = "gemini-flash-lite-latest"
    private const val SILENCE_MS = 60_000L
    /**
     * Which model to ask, and how long to wait before it when Google was too busy. The light one goes first: with the
     * seasons and OVAs it is told it answers as well, and the other is hardly ever free for a key that costs nothing.
     * Two models draw the line around a franchise differently, so a short wait comes before the other one.
     */
    private val TRIES = listOf(0L to LIGHT, 3_000L to LIGHT, 10_000L to LIGHT, 0L to BEST, 20_000L to LIGHT, 40_000L to LIGHT)
    /** Waits this long are only worth it for a busy one. */
    private const val LONG_MS = 10_000L
    private const val MAX_BYTES = 4 * 1024 * 1024
    /** The key shares the encrypted storage of the torrent searches, in a place no profile has. */
    private const val KEY_SLOT = -100
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val _key = MutableStateFlow<String?>(null)
    private var loaded = false

    /** The user's key, for every profile on this device. It is never synced. */
    val key: StateFlow<String?> = _key.asStateFlow()

    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        _key.value = runCatching { TorrentSearchStorage.load(KEY_SLOT) }.getOrNull()
    }

    fun saveKey(key: String?) {
        loaded = true
        _key.value = key?.let(::cleanKey)?.takeIf { it.isNotEmpty() }
        runCatching { TorrentSearchStorage.save(KEY_SLOT, _key.value) }
    }

    /** Copying can bring along spaces, line breaks and invisible characters, which no request can carry. */
    internal fun cleanKey(key: String): String = key.filter { it in '!'..'~' }

    fun clearLocalState() {
        loaded = false
        _key.value = null
    }

    /** [wish]: anything the user added, like "without the OVAs". [told]: from [findToldEpisodes]. [once]: only the light model. Throws [SagaAiException]. */
    suspend fun ask(name: String, wish: String, once: Boolean = false, told: ToldEpisodes = ToldEpisodes(), profileId: Int): MySaga = withContext(Dispatchers.Default) {
        val key = _key.value ?: throw SagaAiException(SagaAiProblem.Key)
        val prompt = sagaPrompt(name, wish, CurrentDateProvider.todayIsoDate(), told.specials, told.seasons, told.titles)
        val book = SagaLogBook(profileId, name, prompt, key)
        var saga: MySaga? = null
        var failure: String? = null
        try {
            val answer = askModels(key, prompt, once, book)
            // It can skip titles it was told, and it was told none when the name alone led to no show with them.
            (if (!once && wish.isBlank()) withListedOvas(answer, told) else told.shows.fold(answer) { its, (show, videos) -> its.withSeasonsOf(show, videos).let { if (wish.isBlank()) it.withoutDoubles(show, videos) else it } }).let { if (wish.isBlank()) it.withDates(told.shows) else it }.withPlaces(told.shows).also { saga = it }
        } catch (error: SagaAiException) {
            failure = listOfNotNull(error.problem.name, error.detail).joinToString(": ")
            throw error
        } finally {
            book.close(saga, failure)
        }
    }

    private suspend fun askModels(key: String, prompt: String, once: Boolean, book: SagaLogBook): MySaga {
        var problem = SagaAiProblem.Unreachable
        var missing = 0
        var asked = 0
        var busy = false
        var wait = 0L
        // Not every model takes the setting for its thoughts.
        val withoutThoughts = mutableSetOf<String>()
        var detail: String? = null
        var tooSlow: String? = null
        for ((pause, model) in if (once) TRIES.take(2) else TRIES) {
            if (pause >= LONG_MS && !busy) continue
            wait += pause
            if (model == tooSlow) continue
            if (busy) delay(wait)
            wait = 0
            asked++
            val response = try {
                generate(model, key, prompt, model !in withoutThoughts, book)
            } catch (error: SagaAiException) {
                // No use waiting for the same model again, but the other one may be quick.
                tooSlow = model
                problem = error.problem
                detail = error.detail
                continue
            }
            if (response.status in 200..299) return readAnswer(response.body)
            problem = problemOf(response)
            detail = detailOf(response)
            busy = response.status >= 500
            if (response.status == 400) withoutThoughts += model
            if (problem == SagaAiProblem.Key) throw SagaAiException(problem, detail)
            if (response.status == 404) missing++
        }
        if (missing == asked) {
            // Google renamed its models: whichever it offers now.
            val model = newestFlash(key) ?: throw SagaAiException(SagaAiProblem.Busy)
            val response = generate(model, key, prompt, thoughts = false, book)
            if (response.status in 200..299) return readAnswer(response.body)
            problem = problemOf(response)
            detail = detailOf(response)
        }
        throw SagaAiException(problem, detail)
    }

    /** Gemini's answer to any other [prompt], for Music. Null without a key; throws [SagaAiException]. */
    suspend fun write(prompt: String): String? = withContext(Dispatchers.Default) {
        ensureLoaded()
        val key = _key.value ?: return@withContext null
        var failure = SagaAiException(SagaAiProblem.Unreachable)
        for ((pause, model) in listOf(0L to LIGHT, 3_000L to LIGHT, 0L to BEST)) {
            delay(pause)
            try {
                val response = generate(model, key, prompt, thoughts = false, book = null)
                if (response.status in 200..299) return@withContext writtenIn(response.body)
                failure = SagaAiException(problemOf(response), detailOf(response))
            } catch (error: SagaAiException) {
                failure = error
            }
            if (failure.problem == SagaAiProblem.Key) break
        }
        throw failure
    }

    /** Streamed, so a long answer isn't taken for a dead connection. */
    private suspend fun generate(model: String, key: String, prompt: String, thoughts: Boolean, book: SagaLogBook?): RawHttpResponse {
        val body = buildJsonObject {
            put("contents", buildJsonArray { add(buildJsonObject { put("role", "user"); put("parts", buildJsonArray { add(buildJsonObject { put("text", prompt) }) }) }) })
            put("generationConfig", buildJsonObject {
                put("responseMimeType", "application/json")
                put("temperature", 0.2)
                // The same question is to get the same answer, as far as the model can.
                put("seed", 1)
                if (thoughts) put("thinkingConfig", buildJsonObject { put("includeThoughts", true); put("thinkingBudget", 8192) })
            })
        }
        val since = LiveTvClock.nowMs()
        var answer = "Stopped before an answer came."
        try {
            val response = request("POST", "$API/models/$model:streamGenerateContent?alt=sse", key, body.toString(), SILENCE_MS)
            answer = if (response.status in 200..299) writtenIn(response.body).ifBlank { "Empty answer: ${response.body.takeLast(500)}" } else detailOf(response)
            return response
        } catch (error: SagaAiException) {
            answer = "No answer: ${error.detail ?: error.problem.name}"
            throw error
        } finally {
            book?.tried(model, since, answer)
        }
    }

    /** What is wrong with [key]; null when Google takes it. Only asks for the models, which counts towards no limit. */
    suspend fun check(key: String): SagaAiProblem? = withContext(Dispatchers.Default) {
        try {
            val response = request("GET", "$API/models?pageSize=1", cleanKey(key), "")
            if (response.status in 200..299) null else problemOf(response)
        } catch (error: SagaAiException) {
            error.problem
        }
    }

    private suspend fun newestFlash(key: String): String? {
        val response = request("GET", "$API/models?pageSize=200", key, "")
        if (response.status !in 200..299) return null
        return flashModelOf(response.body)
    }

    internal fun flashModelOf(body: String): String? =
        ((runCatching { json.parseToJsonElement(body) }.getOrNull() as? JsonObject)?.get("models") as? JsonArray).orEmpty()
            .mapNotNull { it as? JsonObject }
            .filter { model -> (model["supportedGenerationMethods"] as? JsonArray).orEmpty().any { it.text == "generateContent" } }
            .mapNotNull { it["name"].text?.removePrefix("models/") }
            .filter { Regex("""gemini-[\d.]+-flash""").matches(it) }
            .maxByOrNull { it.removePrefix("gemini-").removeSuffix("-flash").toDoubleOrNull() ?: 0.0 }

    private suspend fun request(method: String, url: String, key: String, body: String, silenceMs: Long? = null): RawHttpResponse = try {
        httpRequestRaw(
            method = method,
            url = url,
            headers = mapOf("x-goog-api-key" to key, "Content-Type" to "application/json", "Cache-Control" to "no-store"),
            body = body,
            followRedirects = false,
            maxResponseBodyBytes = MAX_BYTES,
            silenceMs = silenceMs,
        )
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        // Its kind only: the message could repeat what was sent.
        throw SagaAiException(SagaAiProblem.Unreachable, error::class.simpleName)
    }

    internal fun problemOf(response: RawHttpResponse): SagaAiProblem = when {
        response.status == 401 || response.status == 403 || "API_KEY_INVALID" in response.body || "API key not valid" in response.body -> SagaAiProblem.Key
        response.status == 429 -> SagaAiProblem.Limit
        else -> SagaAiProblem.Busy
    }

    /** Google's own words, like "503 The model is overloaded". */
    internal fun detailOf(response: RawHttpResponse): String {
        val answer = runCatching { json.parseToJsonElement(response.body) }.getOrNull()
        val error = ((if (answer is JsonArray) answer.firstOrNull() else answer) as? JsonObject)?.get("error") as? JsonObject
        return "${response.status} ${error?.get("message").text.orEmpty().take(200)}".trim()
    }

    /** What Gemini wrote, without its thoughts. [body] is what the stream sent: one "data: {…}" line for every piece. */
    internal fun writtenIn(body: String): String =
        body.lineSequence().filter { it.startsWith("data:") }
            .mapNotNull { line -> runCatching { json.parseToJsonElement(line.removePrefix("data:").trim()) }.getOrNull() as? JsonObject }
            .flatMap { piece ->
                val candidate = (piece["candidates"] as? JsonArray)?.firstOrNull() as? JsonObject
                (((candidate?.get("content") as? JsonObject)?.get("parts") as? JsonArray).orEmpty()).asSequence()
            }
            .mapNotNull { it as? JsonObject }
            .filter { it["thought"].text != "true" }
            .mapNotNull { it["text"].text }
            .joinToString("")

    internal fun readAnswer(body: String): MySaga {
        val written = writtenIn(body)
        val from = written.indexOf('{')
        val to = written.lastIndexOf('}')
        if (from < 0 || to < from) throw SagaAiException(SagaAiProblem.Answer)
        val saga = runCatching { json.decodeFromString<MySaga>(written.substring(from, to + 1)) }.getOrNull()
            ?: throw SagaAiException(SagaAiProblem.Answer)
        // The id and colour are the app's own, whatever was answered.
        val tidy = MySaga(name = saga.name, short = saga.short, orders = saga.orders, places = placesIn(written.substring(from, to + 1))).tidied().withOpenEnds()
        if (tidy.orders.isEmpty()) throw SagaAiException(if (saga.orders.isEmpty()) SagaAiProblem.NoSuchSaga else SagaAiProblem.Answer)
        return tidy
    }

    @Serializable
    private data class Places(val between: List<WrittenPlace> = emptyList())

    /** Read by themselves, so a mistake in them doesn't cost the list. */
    private fun placesIn(answer: String): List<WrittenPlace> = runCatching { json.decodeFromString<Places>(answer) }.getOrNull()?.between.orEmpty()

    private val JsonElement?.text: String? get() = (this as? JsonPrimitive)?.contentOrNull
}

internal fun sagaPrompt(name: String, wish: String, today: String, specials: List<String> = emptyList(), seasons: List<String> = emptyList(), titles: List<String> = emptyList()): String = """
You know films, TV series and anime very well. List everything that belongs to the franchise below, for somebody who wants to watch all of it.
The name may be that of a single film, show or season. Then the franchise is everything around it, not just that one: for "Fate/stay night: Unlimited Blade Works" it is all of Fate. When it is part of a shared universe, the franchise is that whole universe, not only what has the same name: for "Avengers: Doomsday" it is every film and series of the Marvel Cinematic Universe, from Iron Man (2008) on, and not just the Avengers films. Leave out other cartoons and films that have the same heroes but no part in that universe. Include the prequels, sequels, spin-offs and stories in other universes${if (wish.isBlank()) "" else ", unless the viewer's wishes say otherwise"}.

Franchise: ${name.trim().take(200)}
${if (wish.isBlank()) "" else "The viewer's wishes: ${wish.trim().take(500)}\n"}Today is $today.
${if (titles.isEmpty()) "" else "\nA search in the viewer's app finds these films and shows of that name:\n${titles.joinToString("\n") { "- $it" }}\nEach that belongs to the franchise is a stop: films, sequels and spin-offs. Leave out what only has a similar name, and documentaries about it. One listed here with a later year can be a season of a show, which stays a season. A film that is named after a story arc and came out when a season of that arc began only shows its episodes in cinemas: leave it out. The search doesn't find everything: add what you know is missing, also under quite different names. It only shows what has the same name, so of a shared universe it shows just a small part.\n"}${if (specials.isEmpty()) "" else "\nThe viewer's app lists these specials of it:\n${specials.joinToString("\n") { "- $it" }}\nEvery one of them that is an OVA or tells a story of its own is a stop, as a film: with exactly the title and year written here and without its minutes, also when you know it under another title. Where it says \"year not known\", write the year it came out instead. List each only once. Where it says \"wrong name\", the year is right but the name is not: write the real title it was released under in that year. If you aren't sure of it, write the name given here. The newer one that really has that name is a stop of its own, too. OVAs that came out together are each a stop of their own, never one for all of them, also when a film of its own shows just these OVAs together in cinemas. Each goes where it was released or fits the story, like an OVA between the season before it and what came next. Leave out recaps, promotional clips and shorts of a few minutes.\n"}${if (seasons.isEmpty()) "" else "\nThe viewer's app lists these seasons, with the day each began:\n${seasons.joinToString("\n") { "- $it" }}\nUse these days for the release order. A later season that isn't listed is only a stop when its release date is set.\n"}
Answer only with JSON of this shape:
{"name":"Franchise name","short":"up to 4 letters","between":[{"title":"Film (2012)","show":"Show (2011) show","after":31}],"orders":[{"name":"Release order","parts":[{"name":"Part name","stops":["Title (2008)","Show (2011) show"]}]},{"name":"Story order","parts":[...]}]}

Go through these kinds one after the other, so nothing is forgotten: TV series, remakes, animated films for cinemas, OVAs and OVA series (also ones that tell a part of the story again), TV specials, live-action films, live-action series. Then go through the years once more, from the first title until today, and add what came out in each and is still missing: the newest ones are forgotten most often.

"between" comes before the orders. Go through every film, OVA and special of your list and ask yourself: does it take place in the middle of a series, or do fans watch it there? Then write it down with its title, that series and the number of the episode it goes behind, counted from the very first episode through all seasons: {"title":"Black Clover: Sword of the Wizard King (2023)","show":"Black Clover (2017) show","after":157}. When it came out doesn't matter for this. Leave out what goes before or behind the whole series and what you don't know the episode of; when nothing is left, write [].

Rules for every stop, which is one line of text:
- A film, special or single OVA: Title (year)
- A series: Title (year) show. The year is always the one the series began in, for every season.
- Never write a season into the title. Wrong: "Title S3 (2024) show" or "Title Season 3 (2024) show". Right: "Title (2016) show S3", with the year the series began in.
- A later season isn't a series of its own with its own year. Wrong: "KonoSuba (2016) show", then "KonoSuba (2017) show". Right: "KonoSuba (2016) show S1", then "KonoSuba (2016) show S2".
- Only when something else of the franchise is watched between its seasons, split a series: Title (year) show S1 or Title (year) show S2-4. Otherwise list a series once. The stops of a split series must cover all its seasons.
- Check every film and OVA that belongs to a series: between which of its episodes does it take place, or do fans watch it? When that is in the middle of the series, split the series by episodes there, in the story order and in "No spoilers": Black Clover (2017) show E1-157, then Black Clover: Sword of the Wizard King (2023), then Black Clover (2017) show E158+. One before the last of its episodes doesn't go behind the whole series. The release order keeps the series in one piece or in seasons. Count on from its very first episode through all seasons, without specials. Then every stop of that series in that order has episodes and none has seasons, and together they cover all of it. If you don't know between which episodes something goes, don't split for it.
- Use the title as listed on IMDb or TMDB, in English when there is one, and in full with its subtitle, also for the first of several films: "Rurouni Kenshin Part I: Origins (2012)". If it is also well known under another title, add it after " / ": Title / Other title (year)
- Only titles that really exist and are out or have a set release date. If you aren't sure one exists, leave it out: never guess the title of an OVA.
- An OVA or special that IMDb or TMDB only list as an extra episode (season 0) of its show is a stop too, with the title and year of that very episode: "God's Blessing on This Wonderful Choker! (2016)" for the first OVA of KonoSuba and "God's Blessing on These Wonderful Works of Art! (2017)" for the second. Leave out recaps, promotional clips and shorts of a few minutes.
- Never write "show S0", and no stop for "the specials" or "the OVAs" of a show as a whole: every OVA is a stop of its own, under its own title.
- No games, books, stage shows or short clips.

"Release order" is by first release: a season goes by when that season began, not by the year of its show, so a season from 2024 goes before an OVA from 2025. Of two titles from one year the one that came out first that year goes first. Its parts follow each other in time, too. "Story order" is by when the story takes place: a prequel goes before what it leads up to, a holiday or other special goes behind the last film whose events it follows, and side stories go where they fit best; leave it out if it is the same as the release order, which it isn't when a series is split in it. Add a third order named "No spoilers" only if fans clearly recommend newcomers another order than these two, for example because a prequel gives away what comes later; spin-offs go last there. All must hold the same titles, except retellings and stories outside the main timeline, which only go in the release order and in "No spoilers". Split each order into 1 to 8 parts with short names that spoil nothing.
If the text above isn't a film, TV or anime franchise you know, answer {"name":"","short":"","orders":[]}.
""".trim()
