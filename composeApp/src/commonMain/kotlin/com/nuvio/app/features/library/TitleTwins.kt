package com.nuvio.app.features.library

import com.nuvio.app.core.media.isEpisodicType
import com.nuvio.app.features.home.sagas.plainTitle
import com.nuvio.app.features.search.AnimeName
import com.nuvio.app.features.servers.ServerItemRef
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watched.watchedItemKey
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watchprogress.buildPlaybackVideoId
import com.nuvio.app.features.watchprogress.withResolvedProgressKey
import kotlinx.serialization.Serializable

/** A title under one of its ids. */
@Serializable
internal data class KnownTitle(
    val id: String,
    val type: String,
    val name: String = "",
    val year: String? = null,
    val imdbId: String? = null,
    val tmdbId: Int? = null,
) {
    val key: String get() = twinKey(type, id)
}

/** What the public anime list says about an anime: the show it is a [season] of. */
@Serializable
internal data class AnimeLink(val imdbId: String? = null, val tmdbTv: Int? = null, val tmdbMovie: Int? = null, val season: Int? = null)

/**
 * The titles that are known under more than one id, because every source of titles numbers them its own way. The first
 * of each group is the one the app goes by.
 */
internal class TitleTwins(val groups: List<List<KnownTitle>>) {
    private val groupOf: Map<String, List<KnownTitle>> = buildMap { groups.forEach { group -> group.forEach { put(it.key, group) } } }

    val isEmpty: Boolean get() = groups.isEmpty()

    /** The id the app goes by, or null when [id] is the only one known. */
    fun main(type: String, id: String): KnownTitle? = groupOf[twinKey(type, id)]?.first()

    /** All ids of the title, [id] included. */
    fun of(type: String, id: String): List<KnownTitle> = groupOf[twinKey(type, id)] ?: listOf(KnownTitle(id, type))

    /** As [of], for when nobody knows whether [id] is a film or a series. */
    fun of(id: String): List<String> =
        (listOf(id) + (groupOf["s:$id"].orEmpty() + groupOf["m:$id"].orEmpty()).map { it.id }).distinct()

    /** [items] with every title once. */
    fun library(items: List<LibraryItem>): List<LibraryItem> {
        if (isEmpty) return items
        return items.groupBy { item -> main(item.type, item.id)?.key ?: "${item.type}|${item.id}" }.values.map { same ->
            val main = same.first().let { main(it.type, it.id) } ?: return@map same.first()
            val shown = same.minBy { item -> rank(item.id) }
            val newest = same.maxBy { it.statusUpdatedAt }
            shown.copy(
                id = main.id,
                type = main.type,
                savedAtEpochMs = same.maxOf { it.savedAtEpochMs },
                status = newest.status,
                statusUpdatedAt = newest.statusUpdatedAt,
            )
        }
    }

    /** [entry] under the id the app goes by. Its progress key stays, so it is still found to be changed or removed. */
    fun progress(entry: WatchProgressEntry): WatchProgressEntry {
        val episodic = entry.parentMetaType.isEpisodicType()
        if (episodic && (entry.seasonNumber == null || entry.episodeNumber == null)) return entry
        val main = main(entry.parentMetaType, entry.parentMetaId)?.takeIf { it.id != entry.parentMetaId } ?: return entry
        return entry.withResolvedProgressKey().copy(
            parentMetaId = main.id,
            parentMetaType = main.type,
            videoId = if (episodic) buildPlaybackVideoId(main.id, entry.seasonNumber, entry.episodeNumber) else main.id,
        )
    }

    /** [entries] with every episode and film once, the one played last. */
    fun progress(entries: List<WatchProgressEntry>): List<WatchProgressEntry> {
        if (isEmpty) return entries
        val (twins, others) = entries.partition { main(it.parentMetaType, it.parentMetaId) != null }
        if (twins.isEmpty()) return entries
        return others + twins.map(::progress)
            .groupBy { Triple(twinKey(it.parentMetaType, it.parentMetaId), it.seasonNumber, it.episodeNumber) }
            .values.map { same -> same.maxBy { it.lastUpdatedEpochMs } }
    }

    fun watched(item: WatchedItem): WatchedItem {
        val main = main(item.type, item.id)?.takeIf { it.id != item.id } ?: return item
        // The whole of an anime can be one season of the show.
        if (item.type.isEpisodicType() && item.season == null && isAnimeId(item.id)) return item
        return item.copy(id = main.id, type = main.type)
    }

    /** [items], newest first, with every episode and film once. */
    fun watched(items: List<WatchedItem>): List<WatchedItem> {
        if (isEmpty) return items
        return items.map(::watched).distinctBy { watchedItemKey(it.type, it.id, it.season, it.episode) }
    }

    /** The keys of [items], which went through [watched], under the other ids of their titles. */
    fun otherKeys(items: List<WatchedItem>): List<String> {
        if (isEmpty) return emptyList()
        return items.flatMap { item ->
            val main = main(item.type, item.id)?.takeIf { it.id == item.id } ?: return@flatMap emptyList()
            of(main.type, main.id).drop(1).map { watchedItemKey(it.type, it.id, item.season, item.episode) }
        }
    }

    /** What is fully watched under the id the app goes by is so under the others too. */
    fun otherSeriesKeys(keys: Set<String>): List<String> = groups.flatMap { group ->
        if (watchedItemKey(group.first().type, group.first().id) in keys) group.drop(1).map { watchedItemKey(it.type, it.id) } else emptyList()
    }

    override fun equals(other: Any?): Boolean = other is TitleTwins && other.groups == groups
    override fun hashCode(): Int = groups.hashCode()

    companion object {
        val NONE = TitleTwins(emptyList())
        private val ANIME = setOf("kitsu", "mal", "anilist", "anidb")
        private val YEAR = Regex("""(?:19|20)\d{2}""")

        fun yearOf(releaseInfo: String?): String? = YEAR.find(releaseInfo.orEmpty())?.value

        fun isAnimeId(id: String): Boolean = siteOf(id) in ANIME

        /** Who gave out [id]. One of these never gives two ids to one title. */
        private fun siteOf(id: String): String = if (IMDB.matches(id)) "tt" else id.substringBefore(':', "").lowercase()

        private val IMDB = Regex("""tt\d+""")

        /** Ids that most add-ons understand come first; those of an anime can stand for a single season. */
        private fun rank(id: String): Int = when (val site = siteOf(id)) {
            "tt" -> 0
            "tmdb" -> 1
            "tvdb" -> 2
            in ANIME -> 4
            else -> if (site.isEmpty()) 5 else 3
        }

        private class Group {
            val titles = mutableListOf<KnownTitle>()
            val ids = mutableMapOf<String, String>()

            fun fits(other: Group): Boolean = other.ids.all { (site, id) -> ids[site]?.let { it == id } ?: true }
        }

        /** Finds the titles that are the same: by the ids they share, or else by kind, name and first year. */
        fun find(titles: Collection<KnownTitle>, anime: Map<String, AnimeLink> = emptyMap()): TitleTwins {
            val groupOf = LinkedHashMap<String, Group>()
            val byId = HashMap<String, Group>()
            val byName = HashMap<String, Group>()

            fun join(group: Group, index: MutableMap<String, Group>, key: String): Group {
                val other = index[key]
                if (other == null || other === group) {
                    index[key] = group
                    return group
                }
                if (!other.fits(group)) return group
                other.titles += group.titles
                other.ids += group.ids
                group.titles.forEach { groupOf[it.key] = other }
                listOf(byId, byName).forEach { map -> map.entries.forEach { if (it.value === group) it.setValue(other) } }
                return other
            }

            val known = titles.filter { it.id.isNotBlank() && (it.type.isEpisodicType() || it.type.equals("movie", true)) && !ServerItemRef.isServerId(it.id) }
                .distinctBy { it.key }
                // Of two halves of a season the first is the one the show starts with.
                .sortedWith(compareBy({ rank(it.id) }, { it.year ?: "9999" }, { it.id.length }, { it.id }))
            val named = mutableListOf<KnownTitle>()
            known.forEach { title ->
                val episodic = title.type.isEpisodicType()
                val kind = title.key.take(2)
                val link = anime[title.id]
                val name = AnimeName.of(title.name)
                val isLaterPart = isAnimeId(title.id) && episodic &&
                    ((link?.season ?: 1) != 1 || (name.season ?: 1) != 1 || name.part > 1 || name.isFinal)
                val sure = link?.takeIf { !isLaterPart && (!episodic || it.season == 1) }
                val imdb = title.id.takeIf(IMDB::matches) ?: title.imdbId?.takeIf { !isLaterPart && IMDB.matches(it) } ?: sure?.imdbId
                val tmdb = title.id.takeIf { siteOf(it) == "tmdb" }?.substringAfter(':') ?: title.tmdbId?.takeIf { !isLaterPart }?.toString()
                    ?: (if (episodic) sure?.tmdbTv else sure?.tmdbMovie)?.toString()
                var group = Group()
                group.titles += title
                siteOf(title.id).takeIf { it.isNotEmpty() && it != "tmdb" }?.let { group.ids[it] = title.id }
                if (imdb != null) group.ids["tt"] = imdb
                if (tmdb != null) group.ids["tmdb"] = tmdb
                groupOf[title.key] = group
                if (imdb != null) group = join(group, byId, "$kind$imdb")
                if (tmdb != null) join(group, byId, "${kind}tmdb:$tmdb")
                if (!isLaterPart && title.year != null) named += title
            }
            named.forEach { title ->
                val name = plainTitle(title.name).ifEmpty { return@forEach }
                join(groupOf.getValue(title.key), byName, "${title.key.take(2)}$name ${title.year}")
            }
            val groups = groupOf.values.distinct().filter { it.titles.size > 1 }.map { group -> group.titles.sortedBy { rank(it.id) } }
            return if (groups.isEmpty()) NONE else TitleTwins(groups)
        }
    }
}

private fun twinKey(type: String, id: String): String = (if (type.isEpisodicType()) "s:" else "m:") + id.trim()
