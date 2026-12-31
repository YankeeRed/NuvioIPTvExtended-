package com.nuvio.app.features.livetv.model

/** Country tags and names that say what a channel most likely speaks. Tags that are ordinary words as well are left out. */
private val languagesOfCode: Map<String, Set<String>> = buildMap {
    fun of(codes: String, vararg languages: String) = codes.split(' ').forEach { put(it, languages.toSet()) }
    of("US USA UK GB GBR AU AUS NZ NZL IE IRL EN ENG", "en")
    of("CA CAN", "en", "fr")
    of("ES ESP MX MEX ARG CL CHL COL PER VEN LAT LATAM", "es")
    of("PT POR PRT BR BRA", "pt")
    of("FR FRA", "fr")
    of("DE GER DEU AT AUT", "de")
    of("CH SUI CHE", "de", "fr", "it")
    of("IT ITA", "it")
    of("NL NED NLD", "nl")
    of("BE BEL", "nl", "fr")
    of("PL POL", "pl")
    of("TR TUR", "tr")
    of("GR GRE GRC", "el")
    of("RU RUS", "ru")
    of("UA UKR", "uk")
    of("RO ROU", "ro")
    of("BG BGR", "bg")
    of("HU HUN", "hu")
    of("CZ CZE", "cs")
    of("SK SVK", "sk")
    of("RS SRB", "sr")
    of("HR HRV", "hr")
    of("SVN", "sl")
    of("ALB", "sq")
    of("SE SWE", "sv")
    of("NO NOR", "no")
    of("DK DEN DNK", "da")
    of("FI FIN", "fi")
    of("AR ARA AE ARE SA SAU EG EGY QA QAT KWT MAR DZA TUN IRQ LBN JOR", "ar")
    of("IL ISR", "he")
    of("IR IRN", "fa")
    of("IN IND", "hi")
    of("PK PAK", "ur")
    of("CN CHN TW", "zh")
    of("JP JPN", "ja")
    of("KR KOR", "ko")
    of("VN VNM", "vi")
    of("TH THA", "th")
}

private val languagesOfName: Map<String, Set<String>> = buildMap {
    fun of(code: String, names: String) = names.split(',').forEach { put(it, languagesOfCode.getValue(code)) }
    of("US", "usa,united states,uk,united kingdom,great britain,england,scotland,ireland,australia,new zealand,english")
    of("CA", "canada")
    of("ES", "spain,españa,espana,spanish,español,mexico,méxico,argentina,colombia,chile,latino,latinos,latin america,latam")
    of("PT", "portugal,brazil,brasil,portuguese,português")
    of("FR", "france,french,français,francais")
    of("DE", "germany,deutschland,german,deutsch,austria,österreich")
    of("CH", "switzerland")
    of("IT", "italy,italia,italian,italiano")
    of("NL", "netherlands,nederland,holland,dutch")
    of("BE", "belgium,belgië,belgie,belgique")
    of("PL", "poland,polska,polish,polski")
    of("TR", "turkey,turkiye,türkiye,turkish,türkçe")
    of("GR", "greece,greek")
    of("RU", "russia,russian")
    of("UA", "ukraine,ukrainian")
    of("RO", "romania,românia,romanian")
    of("BG", "bulgaria,bulgarian")
    of("HU", "hungary,hungarian,magyar")
    of("CZ", "czech,czechia,czech republic")
    of("SK", "slovakia,slovak")
    of("RS", "serbia,serbian,srbija")
    of("HR", "croatia,croatian,hrvatska")
    of("SVN", "slovenia")
    of("ALB", "albania,albanian,shqip")
    of("SE", "sweden,swedish,sverige")
    of("NO", "norway,norwegian,norge")
    of("DK", "denmark,danish,danmark")
    of("FI", "finland,finnish,suomi")
    of("AR", "arabic,arab,saudi arabia,emirates,egypt,qatar,morocco,algeria,tunisia")
    of("IL", "israel,hebrew")
    of("IR", "iran,persian")
    of("IN", "india,indian,hindi")
    of("PK", "pakistan,urdu")
    of("CN", "china,chinese")
    of("JP", "japan,japanese")
    of("KR", "korea,korean")
    of("VN", "vietnam,vietnamese")
    of("TH", "thailand,thai")
}

/** Safe behind a name with only a space before them ("Cartoon Network DE"), in capitals. */
private val bareCodes = setOf("US", "USA", "UK", "GB", "AU", "NZ", "FR", "ES", "PT", "PL", "NL", "TR", "GR", "RO", "HU", "CZ", "BG", "RU", "BR", "MX", "GER", "ESP", "ITA", "FRA", "POR")

/** "DE: name", "|DE| name", "[DE] name", "Germany | name", "DE - name". */
private val leading = Regex("""^[^\p{L}\p{N}]*([\p{L} ]{2,20}?)\s*(?:[\])}|:]|\s[-–—]\s)""")
private val bracketed = Regex("""[\[(|]\s*([\p{L} ]{2,20}?)\s*[\])|]""")
/** "name | DE", "name - Germany". */
private val trailing = Regex("""(?:[|:]|\s[-–—]\s)\s*([\p{L} ]{2,20}?)\s*$""")
private val quality = Regex("""(?:\s+|[\[(]\s*)(?:hd|fhd|uhd|sd|4k|8k|hevc|h\.?26[45]|raw|backup|vip|\d{2,3}\s?fps|(?:1080|720|576|480)[pi])[\])]?\s*$""", RegexOption.IGNORE_CASE)
private val guideId = Regex("""\.([a-z]{2,3})(?:@.*)?$""", RegexOption.IGNORE_CASE)

/** "Spain vs Germany", "Spain - Germany", "French Open": countries that play, not what is spoken. */
private val match = Regex("""\b(?:vs?\.?|versus|open|cup|league|liga|football|soccer|rugby|cricket|championships?|grand prix|gp|masters|tour)(?=\s|$)""", RegexOption.IGNORE_CASE)
private fun namesCountriesThatPlay(text: String): Boolean = match.containsMatchIn(text) ||
    (leading.find(text)?.groupValues?.get(1)?.trim()?.lowercase() in languagesOfName && trailing.find(text)?.groupValues?.get(1)?.trim()?.lowercase() in languagesOfName)

private fun languagesOfTag(tag: String): Set<String>? =
    // In capitals only: "no", "in" and "it" are words.
    languagesOfCode[tag.trim()] ?: languagesOfName[tag.trim().lowercase()]

private fun ending(name: String): Set<String>? {
    val last = name.trim().substringAfterLast(' ', "")
    return if (last in bareCodes) languagesOfCode[last] else languagesOfName[last.lowercase()]
}

/**
 * What a channel most likely speaks, for choosing channels by language: what it says itself
 * ([guideChannelLanguages]), else the country it or its group is tagged with ("DE: Cartoon Network", "ES | Kids",
 * "Cartoon Network Poland"). Empty when nothing says so.
 */
internal fun likelyChannelLanguages(channel: LiveChannel): Set<String> {
    guideChannelLanguages(channel).takeIf { it.isNotEmpty() }?.let { return it }
    // Without "FHD", "(HEVC)" and the like behind it.
    val name = generateSequence(channel.name.take(512).trim()) { said -> quality.replace(said, "").trim().takeIf { it.isNotEmpty() && it != said } }.last()
    val group = channel.group.take(256).trim()
    val game = namesCountriesThatPlay(name)
    val competition = namesCountriesThatPlay(group)
    // A code in front is a tag in any case: "DE: Bundesliga".
    return leading.find(name)?.let { if (game) languagesOfCode[it.groupValues[1].trim()] else languagesOfTag(it.groupValues[1]) }
        ?: (if (game) null else bracketed.findAll(name).firstNotNullOfOrNull { languagesOfTag(it.groupValues[1]) } ?: trailing.find(name)?.let { languagesOfTag(it.groupValues[1]) })
        ?: leading.find(group)?.let { languagesOfTag(it.groupValues[1]) }
        ?: languagesOfTag(group)
        ?: (if (competition) null else languagesOfName[group.lowercase().substringBefore(' ')])
        ?: (if (game) null else ending(name))
        ?: (if (competition) null else ending(group))
        ?: channel.tvgId?.let { guideId.find(it.trim()) }?.let { languagesOfCode[it.groupValues[1].uppercase()] }
        ?: emptySet()
}
