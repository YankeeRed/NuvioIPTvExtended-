package com.nuvio.app.features.downloads

import com.nuvio.app.features.home.sagas.plainTitle
import com.nuvio.app.features.library.SameTitles

/** An episode to look for in Downloads, with the names that find it when its show was saved under another id. */
internal data class EpisodeLookup(
    val showId: String,
    val season: Int?,
    val episode: Int?,
    val showName: String? = null,
    val episodeName: String? = null,
)

/**
 * The saved episodes that are [wanted], those under its own id first. Search, catalogs and sagas can open the same
 * show under the id of another service (tt… or tmdb:…), and its downloads belong to it there too.
 */
internal fun List<DownloadItem>.savedCopies(wanted: EpisodeLookup): List<DownloadItem> {
    if (wanted.episode == null) return emptyList()
    val numbered = filter {
        it.status == DownloadStatus.Completed && it.seasonNumber == wanted.season && it.episodeNumber == wanted.episode
    }
    val ids = SameTitles.twins.value.of(wanted.showId)
    val (own, others) = numbered.partition { it.parentMetaId in ids }
    return own + others.filter { it.isUnderAnotherId(wanted) }
}

private fun DownloadItem.isUnderAnotherId(wanted: EpisodeLookup): Boolean {
    // Two ids of one service are two shows, whatever they are called.
    if (seasonNumber == null || idService(parentMetaId) == idService(wanted.showId)) return false
    val show = wanted.showName?.let(::plainTitle).orEmpty()
    if (show.isEmpty() || plainTitle(title) != show) return false
    // A remake has the name of the original, but not the names of its episodes.
    val ours = episodeTitle?.let(::plainTitle).orEmpty()
    val theirs = wanted.episodeName?.let(::plainTitle).orEmpty()
    return ours.isNotEmpty() && ours == theirs || isNumberOnly(ours) || isNumberOnly(theirs)
}

private fun isNumberOnly(plainName: String) = NUMBER_ONLY.matches(plainName)

/** No name at all, or just "Episode 5". */
private val NUMBER_ONLY = Regex("""(?:episode|ep|e)?\d*""")

private fun idService(id: String): String = if (':' in id) id.substringBefore(':').lowercase() else "imdb"
