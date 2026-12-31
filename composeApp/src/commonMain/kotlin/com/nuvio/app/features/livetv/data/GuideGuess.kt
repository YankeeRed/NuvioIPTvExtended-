package com.nuvio.app.features.livetv.data

/**
 * A second look for channels no guide lists under their id or exact name: "Bloomberg TV" for a channel called
 * "Bloomberg", and one of a big American network's own stations for a channel that is just called "ABC". The
 * stations show the network's programmes at the same hours, except their local news and shows.
 */
internal object GuideGuess {
    private val split = Regex("""[^\p{L}\p{N}]+""")
    private val filler = setOf("tv", "television", "network", "channel", "east", "us", "usa")
    /** What is left of these says nothing about which channel it is. */
    private val anyones = setOf("news", "sport", "sports", "movie", "movies", "music", "kids", "local", "live", "first", "one", "family", "world", "usa", "the", "now")
    private val same = mapOf("cspan1" to "cspan", "bloombergbusiness" to "bloomberg", "thecw" to "cw", "weatherus" to "weather")
    private val networks = setOf("abc", "cbs", "nbc", "fox", "cw", "pbs")

    /** A station with one of these words is another channel than the network, or from another country. */
    private val others = setOf(
        "news", "sport", "sports", "business", "kids", "deportes", "soccer", "universo", "localish", "now", "esp", "spanish", "radio", "uk", "australia",
        "world", "family", "reality", "drama", "movies", "weather", "racing", "life", "plus", "golf", "nature", "international", "america", "extra", "crime", "4k",
    )
    private val easternWords = setOf(
        "east", "york", "nyc", "boston", "philadelphia", "washington", "baltimore", "atlanta", "miami", "detroit", "cleveland", "cincinnati", "columbus", "dayton",
        "pittsburgh", "buffalo", "tampa", "orlando", "charlotte", "raleigh", "hartford", "louisville", "indianapolis", "jacksonville", "savannah", "greenville", "wilmington",
    )
    private val newYork = setOf("wabc", "wcbs", "wnbc", "wnyw", "wpix", "wnet")
    private val westernWords = setOf("west", "pacific", "angeles", "francisco", "diego", "seattle", "portland", "vegas", "sacramento", "phoenix", "denver", "hawaii", "alaska")

    private fun words(plain: String): List<String> = plain.lowercase().split(split).filter { it.isNotEmpty() }

    /** A name without the words some lists add and others leave out. [plain] has no quality or country tag any more. */
    fun key(plain: String): String {
        var words = words(plain)
        while (words.size > 1 && (words.first() == "the" || (words.first() in setOf("us", "usa") && words[1] !in filler))) words = words.drop(1)
        while (words.size > 1 && words.last() in filler) words = words.dropLast(1)
        return words.joinToString("").let { same[it] ?: it }
    }

    /** [key], when it is telling enough to match by. Networks have their own way: other countries have an "ABC" as well. */
    fun loose(plain: String): String? = key(plain).takeIf { it.length >= 3 && it !in anyones && it !in networks }

    /** The network a channel is, when it is called nothing else. */
    fun network(plain: String): String? = key(plain).takeIf { it in networks }

    /** The network a guide's station belongs to, and how well it stands in for it: 0 is best. Null for any other channel. */
    fun station(plainNames: List<String>): Pair<String, Int>? {
        val names = plainNames.map { words(it) }
        val all = names.flatten().toSet()
        val network = names.firstNotNullOfOrNull { name ->
            // "ABC 7 Detroit", "US - NBC Chicago": the network comes first.
            val rest = if (name.firstOrNull() in setOf("us", "usa", "the")) name.drop(1) else name
            rest.firstOrNull()?.takeIf { it in networks }
        } ?: return null
        val eastern = all.any { it in easternWords }
        // "FOX News Detroit" is the station of Detroit.
        if (all.any { it in others && !(it == "news" && eastern) }) return null
        return network to when {
            all.any { it in newYork } || "york" in all || ("east" in all && "stream" in all) -> 0
            eastern -> 1
            all.any { it in westernWords } -> 4
            // Only the network's name: its own schedule, often without the local hours.
            names.any { key(it.joinToString(" ")) == network } -> 2
            else -> 3
        }
    }
}
