package com.nuvio.app.features.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.NuvioModalBottomSheet
import com.nuvio.app.features.curio.engine.CurioAnimeIds
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.components.HomeCatalogRowSection
import com.nuvio.app.features.home.stableKey
import com.nuvio.app.features.watching.application.WatchingState
import kotlinx.coroutines.CancellationException
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.search_anime_season
import nuvio.composeapp.generated.resources.search_anime_seasons
import nuvio.composeapp.generated.resources.search_anime_specials
import nuvio.composeapp.generated.resources.search_anime_titles
import org.jetbrains.compose.resources.stringResource

/** One season in the search results. [season] is 0 for specials, and null when nothing says which one it is. */
internal data class AnimeSeason(val item: MetaPreview, val season: Int?)

/** A show with its seasons in order; the first one stands for the show. */
internal class AnimeShow(val seasons: List<AnimeSeason>) {
    val first: MetaPreview get() = seasons.first().item
}

/** What the public anime list knows about a title: the show it belongs to, and which season it is. */
internal class AnimeListEntry(val show: String, val season: Int?)

/**
 * Puts the seasons of an anime together: anime catalogs list each season as a title of its own.
 *
 * The public list decides when it knows a title. Names only decide for the rest, such as a season that is too new.
 */
internal object AnimeSeasons {
    private val sites = setOf("kitsu", "mal", "anilist", "anidb")

    fun isAnime(item: MetaPreview): Boolean =
        item.id.substringBefore(':', "").lowercase() in sites && !item.type.contains("movie", ignoreCase = true)

    fun group(items: List<MetaPreview>, known: Map<String, AnimeListEntry> = emptyMap()): List<AnimeShow> {
        val names = items.map { if (isAnime(it)) AnimeName.of(it.name) else null }
        val bases = names.mapNotNull { it?.base }.toSet()
        // "KonoSuba 2" is a second season only when "KonoSuba" is there too: "Mob Psycho 100" and "Kaiju No. 8" aren't.
        val read = names.map { name -> name?.let { it.numbered?.takeIf { numbered -> numbered.base in bases } ?: it } }
        val showOfName = HashMap<String, String>()
        items.forEachIndexed { index, item ->
            val name = read[index] ?: return@forEachIndexed
            // Of two shows with one name, a new season is most likely of the later one in the list.
            known[item.id]?.let { showOfName[name.base] = it.show }
        }
        val shows = LinkedHashMap<String, MutableList<Pair<AnimeSeason, Int>>>()
        items.forEachIndexed { index, item ->
            val name = read[index]
            val entry = known[item.id].takeIf { name != null }
            val key = when {
                name == null -> "item:$index"
                entry != null -> entry.show
                else -> showOfName[name.base] ?: "name:${name.base}"
            }
            val season = when {
                entry?.season == 0 -> 0
                name?.season != null -> name.season
                else -> entry?.season
            }
            shows.getOrPut(key) { mutableListOf() } += AnimeSeason(item, season) to when {
                season == 0 -> if (SMALL_EXTRA.containsMatchIn(item.name)) SMALL_EXTRAS else SPECIALS
                season == null -> if (name?.isFinal == true) FINAL else FIRST
                else -> season * 10
            } + (name?.part ?: 0)
        }
        return shows.values.map { seasons ->
            AnimeShow(seasons.sortedBy { it.second }.map { it.first }.distinctBy { it.item.stableKey() })
        }
    }

    private const val FIRST = 10
    private const val FINAL = 5_000
    private const val SPECIALS = 9_000
    private const val SMALL_EXTRAS = 9_500

    /** What few people look for: these come after the OVAs that tell a story of their own. */
    private val SMALL_EXTRA = Regex(
        """\b(?:specials?|recaps?|reviews?|previews?|digest|summary|compilation|endings?|openings?|trailers?|promos?|promotion(?:al)?|commercials?|picture drama|mini|shorts?|omake)\b""",
        RegexOption.IGNORE_CASE,
    )
}

/** A title without what says which season it is. */
internal class AnimeName(val base: String, val season: Int?, val part: Int, val isFinal: Boolean, val numbered: AnimeName?) {
    companion object {
        private val seasonNumber = Regex("""\bseason\s*(\d{1,2})\b|\bs(\d{1,2})\b|\b(\d{1,2})(?:st|nd|rd|th)\s+season\b""")
        private val seasonWord = Regex("""\b(first|second|third|fourth|fifth|sixth)\s+season\b""")
        private val finalSeason = Regex("""\b(?:the\s+)?final\s+season\b""")
        private val partNumber = Regex("""\b(?:part|cour)\s*(\d{1,2}|iii|ii|iv|i)\b|\b(\d)(?:nd|rd|th)\s+(?:part|cour)\b""")
        private val lastNumber = Regex("""^(.*\S)\s+([2-9]|ii|iii|iv|v|vi)$""")
        private val words = listOf("first", "second", "third", "fourth", "fifth", "sixth")
        private val roman = listOf("i", "ii", "iii", "iv", "v", "vi")

        fun of(title: String): AnimeName {
            val name = title.lowercase().trim()
            val number = seasonNumber.find(name)
            val word = seasonWord.find(name)
            val final = finalSeason.find(name)
            val part = partNumber.find(name)
            val start = listOfNotNull(number, word, final, part).minOfOrNull { it.range.first } ?: name.length
            val base = plain(name.take(start)).ifEmpty { plain(name) }
            val season = number?.firstGroup()?.toIntOrNull() ?: word?.let { words.indexOf(it.groupValues[1]) + 1 }
            val numbered = if (start < name.length) null else lastNumber.find(name)?.let { match ->
                AnimeName(plain(match.groupValues[1]), numberOf(match.groupValues[2]), 0, false, null)
            }
            return AnimeName(base, season, part?.firstGroup()?.let(::numberOf) ?: 0, final != null, numbered)
        }

        private fun MatchResult.firstGroup(): String? = groupValues.drop(1).firstOrNull { it.isNotEmpty() }

        private fun numberOf(text: String): Int = text.toIntOrNull() ?: (roman.indexOf(text) + 1)

        private fun plain(text: String): String = text.filter { it.isLetterOrDigit() }
    }
}

/** A row of search results in which an anime is there once, with its seasons behind the poster. */
@Composable
internal fun SearchCatalogRow(
    section: HomeCatalogSection,
    watchedKeys: Set<String>,
    fullyWatchedSeriesKeys: Set<String>,
    onPosterClick: ((MetaPreview) -> Unit)?,
    onPosterLongClick: ((MetaPreview) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val shows = rememberAnimeShows(section.items)
    var open by remember(section.key) { mutableStateOf<AnimeShow?>(null) }
    val combined = shows.filter { it.seasons.size > 1 }.associateBy { it.first.stableKey() }

    fun isWatched(item: MetaPreview) = WatchingState.isPosterWatched(watchedKeys, item, fullyWatchedSeriesKeys)

    HomeCatalogRowSection(
        section = section,
        modifier = modifier,
        entries = shows.map { show ->
            if (show.seasons.size == 1) show.first else show.first.copy(releaseInfo = show.sizeLabel())
        },
        // The tick means the whole show, not just its first season.
        isWatched = { item -> combined[item.stableKey()]?.seasons?.all { isWatched(it.item) } ?: isWatched(item) },
        onPosterClick = { item -> combined[item.stableKey()]?.let { open = it } ?: onPosterClick?.invoke(item) },
        onPosterLongClick = { item -> combined[item.stableKey()]?.let { open = it } ?: onPosterLongClick?.invoke(item) },
    )
    open?.let { show ->
        SeasonsSheet(
            show = show,
            onDismiss = { open = null },
            onPick = { item ->
                open = null
                onPosterClick?.invoke(item)
            },
        )
    }
}

/** [items] with the seasons of an anime put together. */
@Composable
internal fun rememberAnimeShows(items: List<MetaPreview>): List<AnimeShow> {
    val byName = remember(items) { AnimeSeasons.group(items) }
    val shows by produceState(byName, items) {
        value = byName
        val anime = items.filter(AnimeSeasons::isAnime)
        if (anime.size < 2) return@produceState
        val known = CurioAnimeIds.showsOf(anime.map { it.id })
        if (known.isNotEmpty()) value = AnimeSeasons.group(items, known)
    }
    return shows
}

@Composable
internal fun AnimeShow.sizeLabel(): String {
    val numbered = seasons.mapNotNull { it.season }.filter { it > 0 }.distinct().size
    return if (numbered > 1) stringResource(Res.string.search_anime_seasons, numbered)
    else stringResource(Res.string.search_anime_titles, seasons.size)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SeasonsSheet(show: AnimeShow, onDismiss: () -> Unit, onPick: (MetaPreview) -> Unit) {
    NuvioModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Text(
            text = show.first.name,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        )
        val (extras, seasons) = show.seasons.partition { it.season == 0 }
        LazyColumn(Modifier.heightIn(max = 480.dp)) {
            items(seasons, key = { it.item.stableKey() }) { SeasonRow(it, onPick) }
            if (extras.isNotEmpty()) {
                item(key = "extras") {
                    Text(
                        text = stringResource(Res.string.search_anime_specials),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp),
                    )
                }
            }
            items(extras, key = { it.item.stableKey() }) { SeasonRow(it, onPick) }
        }
    }
}

@Composable
private fun SeasonRow(season: AnimeSeason, onPick: (MetaPreview) -> Unit) {
    val number = season.season?.takeIf { it > 0 }
    val item = season.item
    // Anime catalogs mostly leave the year out, but the details of a title have it.
    val year by produceState(yearOf(item.releaseInfo), item.stableKey()) {
        if (value == null) value = firstYear(item)
    }
    val name = nameWithYear(item.name, year)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onPick(season.item) }
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = season.item.poster ?: season.item.rawPosterUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(48.dp, 72.dp).clip(RoundedCornerShape(8.dp)),
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = if (number == null) name else stringResource(Res.string.search_anime_season, number),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (number != null) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private val YEAR = Regex("""(?:19|20)\d{2}""")

internal fun yearOf(text: String?): String? = YEAR.find(text.orEmpty())?.value

/** "Kenshin (1996)"; a name that already has the year stays as it is. */
internal fun nameWithYear(name: String, year: String?): String = if (year == null || year in name) name else "$name ($year)"

private suspend fun firstYear(item: MetaPreview): String? = try {
    MetaDetailsRepository.fetch(type = item.type, id = item.id)?.let { meta ->
        yearOf(meta.releaseInfo) ?: meta.videos.mapNotNull { yearOf(it.released) }.minOrNull()
    }
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}
