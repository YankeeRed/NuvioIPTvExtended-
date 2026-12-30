package com.nuvio.app.features.streams.useful

import com.nuvio.app.features.streams.StreamItem
import kotlinx.serialization.Serializable

@Serializable
internal data class DoubtfulSource(val problem: SourceProblem, val file: String, val title: String)

/** What one add-on inside AIOStreams did for one movie or episode. */
@Serializable
internal data class AddonPull(
    val name: String,
    /** What it returned, before AIOStreams filtered and removed duplicates. */
    val found: Int = 0,
    val ms: Long? = null,
    val error: String? = null,
    /** What was left of it in the source list. */
    val kept: Int = 0,
    val wrong: Int = 0,
    val unsure: Int = 0,
    val examples: List<DoubtfulSource> = emptyList(),
) {
    val good: Int get() = kept - wrong
}

@Serializable
internal data class SourceSearch(
    val key: String,
    val profileId: Int,
    val at: Long,
    val isMovie: Boolean,
    val pulls: List<AddonPull>,
    /** Sources whose add-on couldn't be told. */
    val unnamed: Int = 0,
)

internal enum class AddonAdvice { KEEP, EXTRA, TURN_OFF, WAIT }

internal enum class AddonReason { PICKED, ONLY_ONE, MANY, ERRORS, NOTHING, NOTHING_LEFT, WRONG, REPEATS, FEW_SEARCHES }

/** Everything known about one add-on, and what to do with it. */
internal data class AddonReport(
    val name: String,
    val searches: Int,
    val found: Int,
    val kept: Int,
    val wrong: Int,
    val unsure: Int,
    val failed: Int,
    /** Searches in which nobody else had a good source. */
    val alone: Int,
    val picked: Int,
    val typicalMs: Long?,
    val lastError: String?,
    val examples: List<DoubtfulSource>,
    val advice: AddonAdvice,
    val reason: AddonReason,
)

/** Fewer searches than this say little about an add-on. */
internal const val ENOUGH_SEARCHES = 5
/** AIOStreams answers from its own memory below this, which says nothing about the add-on. */
private const val FROM_MEMORY_MS = 200L

private val SUMMARY = Regex("""^\S+\s*\[(.+)]\s*Scrape Summary\s*$""", RegexOption.IGNORE_CASE)
private val FAILED = Regex("""^\s*\[❌]\s*(.+?)\s*$""")
private val FOUND = Regex("""(?i)\bStreams\s*:\s*(\d+)""")
private val TIME = Regex("""(?i)\bTime\s*:\s*(.+)""")
private val TIME_PART = Regex("""(?i)([\d.]+)\s*(ms|h|m|s)""")
private val PROBLEM_LINE = Regex("""(?m)^\s*•\s*(.+)$""")
/** "TB", "|", "HTTP", "(P2P)": what AIOStreams adds to an add-on's own name. */
private val SUFFIX = Regex("""\s+[A-Z0-9|+&,/()\-]+$""")

private fun durationMs(text: String): Long? = TIME_PART.findAll(text).toList().ifEmpty { return null }.sumOf { part ->
    val number = part.groupValues[1].toDoubleOrNull() ?: 0.0
    (number * when (part.groupValues[2].lowercase()) { "ms" -> 1.0; "s" -> 1_000.0; "m" -> 60_000.0; else -> 3_600_000.0 }).toLong()
}

/** What AIOStreams' statistics say about each of its add-ons; empty when they are off. */
internal fun pullsFrom(notices: List<StreamItem>): List<AddonPull> {
    val pulls = LinkedHashMap<String, AddonPull>()
    for (notice in notices) {
        val name = SUMMARY.find(notice.name.orEmpty())?.groupValues?.get(1) ?: continue
        val text = notice.description.orEmpty()
        pulls[name] = AddonPull(
            name = name,
            found = FOUND.find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 0,
            ms = TIME.find(text)?.groupValues?.get(1)?.let(::durationMs),
            error = PROBLEM_LINE.find(text)?.groupValues?.get(1)?.trim()?.take(200),
        )
    }
    if (pulls.isEmpty()) return emptyList()
    for (notice in notices) {
        val name = FAILED.find(notice.name.orEmpty())?.groupValues?.get(1) ?: continue
        if (name !in pulls) pulls[name] = AddonPull(name = name, error = notice.description?.trim()?.take(200)?.ifEmpty { null } ?: "?")
    }
    return pulls.values.toList()
}

private fun ownName(name: String): String {
    var short = name
    while (true) short = short.replace(SUFFIX, "").takeIf { it.isNotBlank() && it != short } ?: return short.trim()
}

/** Which of the add-ons [names] a source is from, as its label or AIOStreams' own data says. */
internal fun addonOf(stream: StreamItem, names: List<String>): String? {
    stream.sourceAddon?.trim()?.takeIf { it.isNotEmpty() }?.let { origin ->
        names.firstOrNull { it.equals(origin, true) }?.let { return it }
        names.firstOrNull { it.startsWith("$origin ", true) }?.let { return it }
    }
    val label = stream.name.orEmpty()
    return names.filter { name ->
        Regex("(?i)(?<![\\p{L}\\p{N}])" + Regex.escape(ownName(name)) + "(?![\\p{L}\\p{N}])").containsMatchIn(label)
    }.maxByOrNull { ownName(it).length }
}

/** One finished answer of AIOStreams, taken apart; null when it came without statistics. */
internal fun searchOf(streams: List<StreamItem>, wanted: WantedVideo, key: String, profileId: Int, at: Long): SourceSearch? {
    val (notices, sources) = streams.partition { it.isNotice }
    val pulls = pullsFrom(notices).ifEmpty { return null }
    val names = pulls.map { it.name }
    val problems = problemsOf(sources, wanted)
    val byAddon = sources.indices.groupBy { addonOf(sources[it], names) }
    val title = wanted.names.firstOrNull().orEmpty() + if (wanted.isMovie || wanted.episode == null) "" else
        " " + listOfNotNull(wanted.season?.let { "S$it" }, "E${wanted.episode}").joinToString(" ")
    return SourceSearch(
        key = key, profileId = profileId, at = at, isMovie = wanted.isMovie, unnamed = byAddon[null].orEmpty().size,
        pulls = pulls.map { pull ->
            val own = byAddon[pull.name].orEmpty()
            val doubtful = own.mapNotNull { i -> problems[i]?.let { it to i } }.sortedByDescending { it.first.certain }
            pull.copy(
                kept = own.size,
                wrong = doubtful.count { it.first.certain },
                unsure = doubtful.count { !it.first.certain },
                examples = doubtful.take(3).map { (problem, i) -> DoubtfulSource(problem, sourceFile(sources[i]).orEmpty().take(200), title.trim()) },
            )
        },
    )
}

/** Every add-on of the last search with its advice. [picks]: how often a source of it was tapped. */
internal fun addonReports(searches: List<SourceSearch>, picks: Map<String, Int>): List<AddonReport> {
    val newest = searches.maxByOrNull { it.at } ?: return emptyList()
    // One that was switched off since needs no advice any more.
    return newest.pulls.map { pull -> report(pull.name, searches, picks[pull.name] ?: 0) }
        .sortedWith(compareBy<AddonReport> { it.advice.ordinal }.thenByDescending { it.picked }.thenByDescending { it.alone }.thenByDescending { it.kept - it.wrong })
}

private fun report(name: String, searches: List<SourceSearch>, picked: Int): AddonReport {
    val own = searches.sortedByDescending { it.at }.mapNotNull { search -> search.pulls.firstOrNull { it.name == name }?.let { search to it } }
    val pulls = own.map { it.second }
    val kept = pulls.sumOf { it.kept }
    val wrong = pulls.sumOf { it.wrong }
    val failed = pulls.count { it.error != null && it.found == 0 }
    val alone = own.count { (search, pull) -> pull.good > 0 && search.pulls.none { it.name != name && it.good > 0 } && search.unnamed == 0 }
    val everyone = own.sumOf { (search, _) -> search.pulls.sumOf { it.good } }
    // Without names on the sources, an add-on whose sources are in the list looks like one without any.
    val canTell = own.sumOf { it.first.unnamed } * 4 <= own.sumOf { (search, _) -> search.unnamed + search.pulls.sumOf { it.kept } }
    val times = pulls.mapNotNull { it.ms }.sorted()
    val (advice, reason) = when {
        picked > 0 -> AddonAdvice.KEEP to AddonReason.PICKED
        alone > 0 -> AddonAdvice.KEEP to AddonReason.ONLY_ONE
        pulls.size < ENOUGH_SEARCHES -> AddonAdvice.WAIT to AddonReason.FEW_SEARCHES
        failed * 2 >= pulls.size -> AddonAdvice.TURN_OFF to AddonReason.ERRORS
        pulls.all { it.found == 0 } -> AddonAdvice.TURN_OFF to AddonReason.NOTHING
        kept > 0 && wrong * 2 >= kept -> AddonAdvice.TURN_OFF to AddonReason.WRONG
        !canTell -> AddonAdvice.EXTRA to AddonReason.REPEATS
        kept == 0 -> AddonAdvice.TURN_OFF to AddonReason.NOTHING_LEFT
        everyone > 0 && (kept - wrong) * 10 >= everyone -> AddonAdvice.KEEP to AddonReason.MANY
        else -> AddonAdvice.EXTRA to AddonReason.REPEATS
    }
    return AddonReport(
        name = name, searches = pulls.size, found = pulls.sumOf { it.found }, kept = kept, wrong = wrong,
        unsure = pulls.sumOf { it.unsure }, failed = failed, alone = alone, picked = picked,
        typicalMs = times.filter { it >= FROM_MEMORY_MS }.let { real -> real.getOrNull(real.size / 2) },
        lastError = pulls.firstNotNullOfOrNull { it.error },
        examples = pulls.flatMap { it.examples }.sortedByDescending { it.problem.certain }.distinctBy { it.file }.take(5),
        advice = advice, reason = reason,
    )
}
