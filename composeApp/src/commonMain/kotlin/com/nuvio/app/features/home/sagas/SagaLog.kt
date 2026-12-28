package com.nuvio.app.features.home.sagas

import com.nuvio.app.features.livetv.data.LiveTvDirs
import com.nuvio.app.features.livetv.data.LiveTvFiles
import com.nuvio.app.features.livetv.model.LiveTvClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** One request to a model and what came back, as it was written. */
@Serializable
internal data class SagaLogTry(val model: String, val seconds: Long, val answer: String)

/** A question about a saga: the text Gemini got, its answers, and what the app made of them. */
@Serializable
internal data class SagaLogEntry(
    val profileId: Int,
    val at: Long,
    val title: String,
    val question: String,
    val tries: List<SagaLogTry> = emptyList(),
    val saga: MySaga? = null,
    /** Why there is no [saga]. */
    val problem: String? = null,
)

/** The last questions to Gemini, kept on this device only and never with the key. */
internal object SagaLog {
    private const val FILE = "saga_log.json"
    private const val MOST = 10
    private const val LONGEST_ANSWER = 60_000
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()
    private var loaded = false
    private val _entries = MutableStateFlow<List<SagaLogEntry>>(emptyList())

    /** Newest first, of every profile. */
    val entries: StateFlow<List<SagaLogEntry>> = _entries.asStateFlow()

    suspend fun load() = withContext(Dispatchers.Default) { lock.withLock { read() } }

    fun add(entry: SagaLogEntry, key: String) = change { listOf(entry.tidied(key)) + it }

    fun clear(profileId: Int) = change { entries -> entries.filter { it.profileId != profileId } }

    fun clearAll() = change { emptyList() }

    /** Google's messages can repeat the key. */
    internal fun SagaLogEntry.tidied(key: String): SagaLogEntry {
        fun String.withoutKey() = if (key.isEmpty()) this else replace(key, "[key]")
        return copy(
            title = title.withoutKey(),
            question = question.withoutKey(),
            tries = tries.map { it.copy(answer = it.answer.withoutKey().take(LONGEST_ANSWER)) },
            problem = problem?.withoutKey(),
        )
    }

    private fun change(edit: (List<SagaLogEntry>) -> List<SagaLogEntry>) {
        scope.launch {
            lock.withLock {
                read()
                _entries.update { edit(it).take(MOST) }
                runCatching { LiveTvFiles.writeSmall(LiveTvDirs.STATE, FILE, json.encodeToString(_entries.value)) }
            }
        }
    }

    private fun read() {
        if (loaded) return
        loaded = true
        _entries.value = runCatching { LiveTvFiles.readSmall(LiveTvDirs.STATE, FILE)?.let { json.decodeFromString<List<SagaLogEntry>>(it) } }.getOrNull().orEmpty()
    }
}

/** Collects a question while it runs. */
internal class SagaLogBook(private val profileId: Int, private val title: String, private val question: String, private val key: String) {
    private val at = LiveTvClock.nowMs()
    private val tries = mutableListOf<SagaLogTry>()

    fun tried(model: String, since: Long, answer: String) {
        tries += SagaLogTry(model, (LiveTvClock.nowMs() - since) / 1_000, answer)
    }

    fun close(saga: MySaga?, problem: String?) = SagaLog.add(SagaLogEntry(profileId, at, title, question, tries.toList(), saga, problem), key)
}

/** The whole entry to read or copy. [answers]: what the app found by now, see [SagaTitles.answers]. */
internal fun SagaLogEntry.asText(time: String, answers: Map<String, SagaAnswer>): String = buildString {
    appendLine("$title, $time")
    appendLine(if (saga != null) "Result: a list" else "Result: ${problem ?: "stopped"}")
    saga?.let { saga ->
        saga.orders.forEach { order ->
            appendLine("\n== KEPT BY THE APP: ${order.name} ==")
            order.parts.forEach { part ->
                appendLine("[${part.name}]")
                part.stops.forEach { appendLine("- $it") }
            }
        }
        appendLine("\n== FOUND IN YOUR ADD-ONS ==")
        saga.stops.distinctBy { it.titleKey }.forEach { stop ->
            val answer = answers[stop.titleKey]
            val title = answer?.title
            val found = when {
                answer == null -> "not looked up"
                title == null -> "NOT FOUND"
                else -> "${title.name} (${title.year ?: "no year"}), ${title.type} ${title.id}" + title.special?.let { ", special $it" }.orEmpty()
            }
            appendLine("- ${stop.copy(seasons = null, episodes = null).line} -> $found")
        }
    }
    tries.forEachIndexed { i, one ->
        appendLine("\n== ANSWER ${i + 1}: ${one.model}, ${one.seconds} s ==")
        appendLine(one.answer)
    }
    appendLine("\n== QUESTION ==")
    append(question)
}
