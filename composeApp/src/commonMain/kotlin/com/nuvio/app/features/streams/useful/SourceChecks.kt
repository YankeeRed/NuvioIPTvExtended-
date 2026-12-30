package com.nuvio.app.features.streams.useful

import com.nuvio.app.features.cloud.ReleaseName
import com.nuvio.app.features.streams.StreamItem
import kotlin.math.abs
import kotlinx.serialization.Serializable

/** The movie or episode that was searched for. [season] is null when it isn't known, as for some anime ids. */
internal data class WantedVideo(
    val names: List<String>,
    val year: Int?,
    val isMovie: Boolean,
    val season: Int? = null,
    val episode: Int? = null,
)

/** Why a source is, or may be, something else than what was searched for. */
@Serializable
internal enum class SourceProblem(val certain: Boolean) {
    /** An opening, trailer, sample and so on. */
    EXTRA(true),
    WRONG_EPISODE(true),
    /** An episode where a movie was wanted. */
    NOT_A_MOVIE(true),
    WRONG_YEAR(true),
    TOO_SMALL(false),
    /** Another season or a running number: may be the same episode, counted differently. */
    OTHER_NUMBERING(false),
    OTHER_NAME(false),
}

private const val MB = 1_048_576L
private const val TINY_EPISODE = 5 * MB
private const val TINY_MOVIE = 50 * MB

/** "S01E01", with the last episode of "S01E01-E03" and "S01E01E02" too. */
private val NUMBERED = Regex("""(?i)\bs(\d{1,2})\s*e(\d{1,4})(?:\s*-?\s*e(\d{1,4})|-(\d{1,3})\b)?""")
private val CREDITLESS = Regex("""(?i)\bnc\s?(?:op|ed)\s?\d*[a-z]?\b|\bcreditless\b""")
private val EXTRA = Regex("""(?i)\b(?:sample|trailer|teaser|featurette|behind the scenes)\b""")
/** "OP1", "ED 02" and "PV3" as anime releases write them. */
private val ANIME_EXTRA = Regex("""\b(?:OP|ED|PV|CM)\s?\d{1,2}[a-z]?\b""")
private val FILE = Regex("""(?i)\.(?:mkv|mp4|avi|m4v|mov|wmv|ts|m2ts|webm)$""")
private val SMALL_WORDS = setOf("the", "an", "of", "and", "no", "to", "in", "on", "wa", "ni", "de", "la")

/** The name of the video's file; a torrent that wasn't opened yet only has its own name. */
internal fun sourceFile(stream: StreamItem): String? {
    val named = stream.behaviorHints.filename?.takeIf { it.isNotBlank() }
        ?: stream.description.orEmpty().lines().map { it.trim() }.lastOrNull { FILE.containsMatchIn(it) }
        ?: return null
    return named.substringAfterLast('/').trim()
}

/**
 * What is wrong with [file], or null when it fits or doesn't say. Only certain about what the name states
 * itself: a torrent's own name, or one in another language, is not held against it.
 */
internal fun problemOf(file: String, size: Long?, wanted: WantedVideo): SourceProblem? {
    val text = file.replace(FILE, "").replace(Regex("""[._]+"""), " ").replace(Regex("""\s+"""), " ")
    val special = wanted.season == 0
    val numbered = NUMBERED.find(text)
    if (!special && CREDITLESS.containsMatchIn(text)) return SourceProblem.EXTRA
    // An episode can be called "The Trailer", and so can a movie.
    if (!special && numbered == null &&
        listOf(EXTRA, ANIME_EXTRA).any { it.containsMatchIn(text) && wanted.names.none { name -> it.containsMatchIn(name) } }
    ) return SourceProblem.EXTRA

    val release = ReleaseName.parse(file)
    if (wanted.isMovie) {
        if (numbered != null) return SourceProblem.NOT_A_MOVIE
        val year = release?.year
        if (year != null && wanted.year != null && abs(year - wanted.year) > 1) return SourceProblem.WRONG_YEAR
    } else {
        episodeProblem(numbered, release, wanted)?.let { return it }
    }
    if (size != null && size in 1 until (if (wanted.isMovie) TINY_MOVIE else TINY_EPISODE)) return SourceProblem.TOO_SMALL
    return null
}

private fun episodeProblem(numbered: MatchResult?, release: ReleaseName?, wanted: WantedVideo): SourceProblem? {
    val episode = wanted.episode ?: return null
    if (numbered != null) {
        val season = numbered.groupValues[1].toInt()
        val first = numbered.groupValues[2].toInt()
        val last = (numbered.groupValues[3].ifEmpty { numbered.groupValues[4] }).toIntOrNull() ?: first
        val fits = episode in first..maxOf(first, last)
        return when {
            wanted.season == null -> SourceProblem.OTHER_NUMBERING.takeUnless { fits }
            season != wanted.season -> SourceProblem.OTHER_NUMBERING
            fits -> null
            else -> SourceProblem.WRONG_EPISODE
        }
    }
    val number = release?.episode ?: return null
    if (number == episode) return null
    // "Show - 14" can count on from an earlier season, but the first one has none before it.
    return if (wanted.season == 1 && release.season in listOf(null, 1) && episode <= 12) SourceProblem.WRONG_EPISODE
    else SourceProblem.OTHER_NUMBERING
}

private fun words(name: String): Set<String> =
    name.lowercase().split(Regex("""[^\p{L}\p{N}]+""")).filterTo(LinkedHashSet()) { it.length > 1 && it !in SMALL_WORDS }

/**
 * What is wrong with each of [streams]; null for nothing. A name that has nothing in common with the title is
 * only suspicious when hardly any other source uses it: anime goes by its Japanese name as well.
 */
internal fun problemsOf(streams: List<StreamItem>, wanted: WantedVideo): List<SourceProblem?> {
    val files = streams.map(::sourceFile)
    val known = wanted.names.map(::words).filter { it.isNotEmpty() }
    val joined = known.map { it.joinToString("") }
    val titles = files.map { file -> file?.let(ReleaseName::parse)?.title?.let(::words).orEmpty() }
    fun isKnown(title: Set<String>): Boolean {
        val text = title.joinToString("")
        return known.any { name -> name.any { it in title } } || joined.any { it in text || text in it }
    }
    val namedRight = titles.count { it.isNotEmpty() && isKnown(it) }
    return streams.indices.map { i ->
        val file = files[i] ?: return@map null
        problemOf(file, streams[i].behaviorHints.videoSize, wanted) ?: SourceProblem.OTHER_NAME.takeIf {
            val title = titles[i]
            namedRight >= 5 && title.any { word -> word.length > 2 && word.all { it in 'a'..'z' } } && !isKnown(title) &&
                titles.count { other -> other.any { it in title } } < 3
        }
    }
}
