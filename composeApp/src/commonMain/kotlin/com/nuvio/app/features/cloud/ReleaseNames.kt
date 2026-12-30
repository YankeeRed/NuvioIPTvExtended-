package com.nuvio.app.features.cloud

private val BRACKETS = Regex("""[(（]([^()（）]{3,})[)）]""")
private val HAN_SEASON = Regex("""第\s*([一二三四五六七八九十]|\d{1,2})\s*[季期]""")
private val WORD_GAP = Regex("""\s+""")
private const val HAN_DIGITS = "一二三四五六七八九十"

/** Only what a season is really numbered with: "Persona 5", "Mob Psycho 100" and "Zom 100" are names. */
private val SEASON_AT_END = Regex("""^(.*\S)\s+(II|III|IV|[2-4])$""")
private val NUMBER_AT_END = Regex("""^(.*\S)\s+(?:II|III|IV|[2-9]|0\d)$""")
private val NUMBERED_THING = Regex("""(?i)\b(?:no|part|vol|volume|number|episode|chapter)\.?$""")

/** Words that say what kind of file it is, not what it is called. */
private val TAG = Regex(
    """(?i)(?:seasons?|s\d+|e\d+|eps?|episodes?|ovas?|oads?|batch|complete|dual|multi|audio|subs?|subbed|subtitles?|dub|dubbed|uncut|uncensored|censored|cut|edition|version|""" +
        """remaster(?:ed)?|tv|bd|web|hd|aac|flac|opus|ac3|ddp?|eng|english|jpn|japanese|specials?|movies?|weekly|fixed|v\d|mini|series)""",
)

/** "Show II - 11" and "第二季": the season a title ends with. Only a guess for a plain number, as a show can be called that. */
internal val ReleaseName.seasonInTitle: Int?
    get() {
        HAN_SEASON.find(title)?.groupValues?.get(1)?.let { number -> return number.toIntOrNull() ?: (HAN_DIGITS.indexOf(number) + 1) }
        if (episode == null) return null
        val match = SEASON_AT_END.matchEntire(title.replace(BRACKETS, " ").trim()) ?: return null
        if (NUMBERED_THING.containsMatchIn(match.groupValues[1])) return null
        return when (val number = match.groupValues[2]) { "II" -> 2; "III" -> 3; "IV" -> 4; else -> number.toInt() }
    }

/**
 * Every way [raw] writes its title, the most telling first: an English name in brackets, then the name in front of it,
 * a Chinese and a Latin name apart, a Russian one also in Latin letters.
 */
internal fun namesIn(raw: String): List<String> {
    val brackets = mutableListOf<String>()
    val latin = mutableListOf<String>()
    val others = mutableListOf<String>()
    // "中文名 / English name", but not the folders of a path.
    val pieces = if (" / " in raw || '|' in raw) raw.split(" / ", "|") else listOf(raw.substringAfterLast('/'))
    for (piece in pieces) {
        val release = ReleaseName.parse(piece) ?: continue
        val text = piece.replace('_', ' ').replace('`', '\'')
        BRACKETS.findAll(text).forEachIndexed { place, match ->
            val name = match.groupValues[1].let { if (' ' in it) it else it.replace('.', ' ') }.trim()
            if (isName(name, isFirst = place == 0 && match.range.first > 0)) brackets += tidy(name)
        }
        val bare = release.title.replace('`', '\'').replace(BRACKETS, " ").replace(HAN_SEASON, " ")
        val (foreign, western) = bare.split(WORD_GAP).filter { word -> word.any(Char::isLetterOrDigit) }.partition { word -> word.any(::isForeign) }
        if (foreign.isEmpty()) {
            latin += tidy(bare)
        } else {
            // A number or a short word between foreign ones belongs to them.
            if (western.sumOf { word -> word.count(Char::isLetter) } >= 5) {
                latin += tidy(western.joinToString(" "))
                others += tidy(foreign.joinToString(" "))
            } else {
                others += tidy(bare)
            }
        }
        if (release.episode != null) {
            latin.lastOrNull()?.let { NUMBER_AT_END.matchEntire(it) }?.groupValues?.get(1)
                ?.takeUnless(NUMBERED_THING::containsMatchIn)?.let { latin += it }
        }
    }
    val inLatinLetters = others.filter { name -> name.any { it.lowercaseChar() in CYRILLIC } }.map(::latinLetters)
    return (brackets + latin + inLatinLetters + others).filter { name -> name.any(Char::isLetterOrDigit) }
        .distinctBy { name -> name.lowercase().filter(Char::isLetterOrDigit) }
}

private fun tidy(name: String): String = name.replace(WORD_GAP, " ").trim(' ', '-', ':', '|', ',', '.', '~', '。', '，')

/** The first brackets can hold a single word ("(Bofuri)"); later ones have to look like a name. */
private fun isName(text: String, isFirst: Boolean): Boolean {
    if (text.count(Char::isLetter) < 4 || ReleaseName.hasDetails(text)) return false
    val words = text.split(Regex("""[\s+,&_-]+""")).filter { word -> word.any(Char::isLetterOrDigit) }
    val tags = words.count(TAG::matches)
    val real = words.count { word -> !TAG.matches(word) && word.any(Char::isLetter) }
    return real >= 3 || (isFirst && tags == 0)
}

/** Neither Latin letters nor accents on them: Chinese, Japanese, Korean, Russian and so on. */
internal fun isForeign(letter: Char): Boolean = letter.isLetter() && letter.code > 0x24F && letter.code !in 0x1E00..0x1EFF

private val CYRILLIC = mapOf(
    'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e", 'ё' to "e", 'ж' to "zh", 'з' to "z", 'и' to "i",
    'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t",
    'у' to "u", 'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch", 'ш' to "sh", 'щ' to "shch", 'ъ' to "", 'ы' to "y", 'ь' to "",
    'э' to "e", 'ю' to "yu", 'я' to "ya",
)

private fun latinLetters(name: String): String = buildString {
    name.forEach { letter ->
        val written = CYRILLIC[letter.lowercaseChar()]
        append(if (written == null) letter else if (letter.isUpperCase()) written.replaceFirstChar(Char::uppercaseChar) else written)
    }
}
