package com.nuvio.app.features.home.ticket

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nuvio.app.core.media.isEpisodicType
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.HomeCatalogSettingsItem
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.stableKey
import com.nuvio.app.features.livetv.home.HomeLiveRow
import com.nuvio.app.features.livetv.ondemand.VodKind
import com.nuvio.app.features.player.isAnimeContent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.media_anime
import nuvio.composeapp.generated.resources.media_movies
import nuvio.composeapp.generated.resources.media_series
import nuvio.composeapp.generated.resources.ticket_page_all
import nuvio.composeapp.generated.resources.ticket_page_live
import org.jetbrains.compose.resources.StringResource

/** The pages of Home in the ticket look. */
internal enum class HomePage(val label: StringResource) {
    All(Res.string.ticket_page_all),
    Movies(Res.string.media_movies),
    Series(Res.string.media_series),
    Anime(Res.string.media_anime),
    Live(Res.string.ticket_page_live);

    companion object {
        /** The page Home is on. The app starts on All. */
        var current by mutableStateOf(All)
    }
}

/** Shows that turned out to be anime once their details were read. */
internal object AnimeTitles {
    private val _ids = MutableStateFlow<Set<String>>(emptySet())
    val ids: StateFlow<Set<String>> = _ids.asStateFlow()

    fun learn(id: String, genres: List<String>, country: String?) {
        if (id !in _ids.value && isAnimeContent(id, genres, country)) _ids.update { it + id }
    }
}

/** Says on which page of Home a title belongs. Each title is on one page besides All. */
internal class HomeSorter(private val anime: Set<String>) {
    fun pageOf(type: String, id: String, genres: List<String> = emptyList()): HomePage? = when {
        isBroadcast(type, id) -> HomePage.Live
        type.trim().equals("anime", ignoreCase = true) || id in anime || id.startsWith("anidb:") || isAnimeContent(id, genres, null) -> HomePage.Anime
        type.trim().equals("movie", ignoreCase = true) || type.trim().equals("film", ignoreCase = true) -> HomePage.Movies
        type.isEpisodicType() -> HomePage.Series
        else -> null
    }

    fun pageOf(item: MetaPreview): HomePage? = pageOf(item.type, item.id, item.genres)

    fun fits(page: HomePage, type: String, id: String): Boolean = page == HomePage.All || pageOf(type, id) == page
}

private val broadcastTypes = setOf("tv", "channel", "channels", "live", "event", "events", "sport", "sports")
private val titleId = Regex("""^(tt\d|(tmdb|tvdb|trakt|imdb|simkl|kitsu|mal|anilist|anidb|tvmaze)[:/_-])""", RegexOption.IGNORE_CASE)

/** A channel or a game of an add-on. Some add-ons call their shows "tv" as well; those have the id of a title. */
internal fun isBroadcast(type: String, id: String): Boolean = type.trim().lowercase() in broadcastTypes && !titleId.containsMatchIn(id.trim())

/** Everything in a row called anime is anime, whatever type its add-on gives it. */
internal fun animeIds(sections: List<HomeCatalogSection>, learned: Set<String>): Set<String> = learned +
    sections.filter { it.title.contains("anime", ignoreCase = true) }.flatMap { section -> section.items.map { it.id } }

/** What the rows of [page] show, by row key. A row with nothing for it is left out. */
internal fun sectionsFor(page: HomePage, sections: List<HomeCatalogSection>, sorter: HomeSorter): Map<String, HomeCatalogSection> = when (page) {
    HomePage.All -> sections
    else -> sections.map { section -> section.copy(items = section.items.filter { sorter.pageOf(it) == page }) }
}.filter { it.items.isNotEmpty() }.associateBy { it.key }

/** Whether a row of Live TV, Sports, On Demand or saved files is on [page]. */
internal fun liveRowFits(page: HomePage, row: HomeLiveRow): Boolean = when (page) {
    HomePage.All -> true
    HomePage.Live -> row.kind == HomeLiveRow.KIND_CHANNELS || row.kind == HomeLiveRow.KIND_SPORTS || row.kind == HomeLiveRow.KIND_RECORDINGS
    HomePage.Movies, HomePage.Series -> row.kind == HomeLiveRow.KIND_VOD && row.vodPage == page
    HomePage.Anime -> false
}

private val HomeLiveRow.vodPage: HomePage?
    get() = when {
        source == HomeLiveRow.VOD_RECENT_MOVIES -> HomePage.Movies
        source == HomeLiveRow.VOD_RECENT_SERIES -> HomePage.Series
        source.startsWith(HomeLiveRow.VOD_GROUP_PREFIX) ->
            if (VodKind.of(source.removePrefix(HomeLiveRow.VOD_GROUP_PREFIX).substringBefore(':')) == VodKind.SERIES) HomePage.Series else HomePage.Movies
        else -> null
    }

/** The titles on the big ticket: the chosen ones that belong on [page], filled up from its rows. */
internal fun featuredFor(page: HomePage, chosen: List<MetaPreview>, rows: List<HomeCatalogSection>, sorter: HomeSorter): List<MetaPreview> {
    if (page == HomePage.Live) return emptyList()
    val own = if (page == HomePage.All) chosen else chosen.filter { sorter.pageOf(it) == page }
    if (own.size >= ENOUGH_FEATURED || (page == HomePage.All && own.isNotEmpty())) return own
    return (own + rows.flatMap { it.items }.filter { !it.banner.isNullOrBlank() }).distinctBy { it.stableKey() }.take(maxOf(own.size, FEATURED))
}

private const val ENOUGH_FEATURED = 3
private const val FEATURED = 6

private val ranked = Regex("""\b(trending|popular|top)\b""", RegexOption.IGNORE_CASE)

/** The row that gets the big numbers: what is popular, or else the first one. */
internal fun numberedRow(order: List<HomeCatalogSettingsItem>, shown: Map<String, HomeCatalogSection>): String? {
    val rows = order.mapNotNull { shown[it.key] }
    return (rows.firstOrNull { ranked.containsMatchIn(it.title) } ?: rows.firstOrNull())?.key
}
