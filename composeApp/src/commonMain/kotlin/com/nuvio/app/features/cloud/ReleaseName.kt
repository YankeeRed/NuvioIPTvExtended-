package com.nuvio.app.features.cloud

/** What a cloud file or torrent is called, taken apart: "Show.Name.2019.S01E02.1080p.WEB-DL.x264-GRP.mkv". */
internal data class ReleaseName(
    val title: String,
    val year: Int? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val isSeries: Boolean = false,
) {
    companion object {
        private val EXTENSION = Regex("""(?i)\.(mkv|mp4|avi|m4v|mov|wmv|ts|m2ts|webm|mpg|mpeg|iso|nzb|rar|zip)$""")
        private val SITE = Regex("""(?i)^\s*(?:\[\s*)?www\.[^\s\]]+(?:\s*])?\s*-?\s*""")
        private val LEADING_GROUP = Regex("""^\s*(?:\[[^\]]*]\s*)+""")
        private val SEASON_EPISODE = Regex("""(?i)\bs(\d{1,2})\s*[ex](\d{1,4})""")
        private val CROSS = Regex("""(?i)\b(\d{1,2})x(\d{2,3})\b""")
        private val SEASON = Regex("""(?i)\bs(\d{1,2})(?:\s*-\s*s?\d{1,2})?\b|\b(?:complete\s+)?seasons?\s*(\d{1,2})|\b(\d{1,2})(?:st|nd|rd|th)\s+season\b""")
        private val COMPLETE = Regex("""(?i)\b(?:the\s+)?complete\s+(?:tv\s+)?series\b""")
        private val DASH_EPISODE = Regex("""\s-\s(\d{1,4})(?:v\d)?(?=\s|$|[\[(])""")
        private val YEAR = Regex("""(?<!\d)(?:19|20)\d{2}(?![\dp])""")
        private val DETAILS = Regex(
            """(?i)\b(?:2160p|1440p|1080[pi]|720p|576p|480p|4k|uhd|blu-?ray|b[dr]rip|web-?dl|web-?rip|hdtv|hdrip|dvd(?:rip)?|remux|""" +
                """x26[45]|h ?26[45]|hevc|av1|xvid|10bit|hdr(?:10)?|proper|repack|extended|unrated|remastered|dual audio)\b""",
        )

        /** Whether [text] says how a file was made ("1080p HEVC"). */
        fun hasDetails(text: String): Boolean = DETAILS.containsMatchIn(text)

        /** "[Group] Show - 01" without the group; in "[Group][Show][01]" everything after it is in brackets too. */
        private fun withoutGroup(text: String): String {
            val rest = text.replace(LEADING_GROUP, "")
            if (rest.any(Char::isLetterOrDigit)) return rest
            return text.trim().removePrefix("[").removeSuffix("]").split(Regex("""]\s*\[""")).drop(1).joinToString(" - ")
        }

        fun parse(raw: String): ReleaseName? {
            val text = raw.substringAfterLast('/')
                .replace(EXTENSION, "")
                .replace(SITE, "")
                .let(::withoutGroup)
                .replace(Regex("""[._]+"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (text.isEmpty()) return null

            val episode = SEASON_EPISODE.find(text) ?: CROSS.find(text)
            val season = if (episode == null) SEASON.find(text) else null
            val complete = COMPLETE.find(text)
            // "S2 - 05" is an episode, "Season 1 - 2" isn't.
            val dash = if (episode == null) DASH_EPISODE.find(text)?.takeIf { season == null || it.groupValues[1].length > 1 } else null
            val details = DETAILS.find(text)?.range?.first ?: text.length
            // A year may be the title itself ("1917 2019", "2012"): the last one before the details, not the first word.
            val year = YEAR.findAll(text).lastOrNull { it.range.first in 1..details }
            val end = listOfNotNull(
                episode?.range?.first, season?.range?.first, complete?.range?.first, dash?.range?.first,
                year?.range?.first, details,
            ).filter { it > 0 }.minOrNull() ?: text.length
            val title = text.take(end).trim(' ', '-', '(', '[', '{', ':', '|')
            if (title.none(Char::isLetterOrDigit)) return null
            return ReleaseName(
                title = title,
                year = year?.value?.toInt(),
                season = (episode?.groupValues?.get(1) ?: season?.groupValues?.drop(1)?.firstOrNull(String::isNotEmpty))?.toIntOrNull(),
                episode = (episode?.groupValues?.get(2) ?: dash?.groupValues?.get(1))?.toIntOrNull(),
                isSeries = episode != null || season != null || complete != null || dash != null,
            )
        }
    }
}
