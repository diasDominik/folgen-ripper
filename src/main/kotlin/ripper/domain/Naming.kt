package ripper.domain

private const val ILLEGAL_CHARS = """[<>:"/\\|?*\x00-\x1f]"""

/** Makes a text usable as part of a file name on every system. */
fun cleanFileNamePart(text: String): String =
    text
        .replace(Regex("""\s*:\s*"""), " - ")
        .replace(Regex(ILLEGAL_CHARS), "")
        .replace(Regex("""\s+"""), " ")
        .trim()

data class SeriesGuess(
    val series: String,
    val season: Int?,
)

/** Derives series and season from a disc name such as "House - Season 8 Disc 1". */
fun guessSeries(discName: String): SeriesGuess {
    val name =
        discName
            .replace('_', ' ')
            .replace(Regex(ILLEGAL_CHARS), " ")
            .replace(Regex("""[\s-]*\b(disc|disk|d|vol\.?|volume)\s*\d+\b""", RegexOption.IGNORE_CASE), "")

    fun tidy(s: String) = s.replace(Regex("""\s+"""), " ").trim(' ', '.', '-')

    Regex("""\s(\d{1,2})[\s-]\d{1,2}$""").find(name)?.let {
        // "ROSEANNE_1_2" = season 1, disc 2
        return SeriesGuess(tidy(name.substring(0, it.range.first)), it.groupValues[1].toInt())
    }
    val season =
        Regex("""[\s.-]*\b(?:season|staffel|s)\s*(\d{1,3})\b""", RegexOption.IGNORE_CASE).find(name)
            ?: return SeriesGuess(tidy(name), null)
    return SeriesGuess(tidy(name.removeRange(season.range)), season.groupValues[1].toInt())
}

/** Series and season taken from files that already exist in a folder. */
fun seriesFromFiles(fileNames: List<String>): SeriesGuess? =
    fileNames.sorted().firstNotNullOfOrNull { name ->
        Regex("""(.+?)[ .]+S(\d{1,3})\.?E\d+""", RegexOption.IGNORE_CASE)
            .matchAt(name, 0)
            ?.let { SeriesGuess(it.groupValues[1].trim(' ', '-', '.'), it.groupValues[2].toInt()) }
    }

data class EpisodeInfo(
    val series: String,
    val season: Int,
    val number: Int,
    val title: String = "",
    val disc: String = "",
)

/** File name pattern such as `<name>.S<ss>E<ee>`; also understands `<name><.>S<0-9>.E<0-9>`. */
class FileNamePattern private constructor(
    private val pattern: String,
) {
    val containsTitle: Boolean get() = TITLE_TOKEN in pattern

    fun fileName(episode: EpisodeInfo): String {
        val title = cleanFileNamePart(episode.title)
        // Without a title, do not leave a stray separator behind
        val template = if (title.isEmpty()) pattern.replace(Regex("""[\s._-]*$TITLE_TOKEN"""), "") else pattern
        return PLACEHOLDER
            .replace(template) { match ->
                when (match.groupValues[1].lowercase()) {
                    "name" -> cleanFileNamePart(episode.series)
                    "s" -> "${episode.season}"
                    "ss" -> "%02d".format(episode.season)
                    "e" -> "${episode.number}"
                    "ee" -> "%02d".format(episode.number)
                    "eee" -> "%03d".format(episode.number)
                    "title" -> title
                    else -> cleanFileNamePart(episode.disc)
                }
            }.trim(' ', '.') + ".mkv"
    }

    /** Episode numbers of this season that already occur in [fileNames]. */
    fun existingNumbers(
        fileNames: Collection<String>,
        series: String,
        season: Int,
    ): Set<Int> {
        val own = Regex(matcher(series, season), RegexOption.IGNORE_CASE)
        val common = Regex("""\bS0*$season\.?E(\d{1,5})""", RegexOption.IGNORE_CASE)
        return fileNames.mapNotNullTo(mutableSetOf()) { name ->
            val match = own.matchEntire(name.removeSuffix(".mkv")) ?: common.find(name)
            match?.groupValues?.get(1)?.toIntOrNull()
        }
    }

    private fun matcher(
        series: String,
        season: Int,
    ): String {
        val regex = StringBuilder()
        var numberSeen = false
        var last = 0

        fun literal(text: String) {
            if (text.isNotEmpty()) regex.append(Regex.escape(text))
        }
        for (match in PLACEHOLDER.findAll(pattern)) {
            val token = match.groupValues[1].lowercase()
            val before = pattern.substring(last, match.range.first)
            val optional = token == "title" || token == "disc"
            literal(if (optional) before.trimEnd(' ', '.', '_', '-') else before)
            regex.append(
                when {
                    token == "name" -> Regex.escape(cleanFileNamePart(series))
                    token.startsWith("s") -> "0*$season"
                    optional -> ".*"
                    numberSeen -> "\\d+"
                    else -> "(\\d{1,5})".also { numberSeen = true }
                },
            )
            last = match.range.last + 1
        }
        literal(pattern.substring(last))
        return regex.toString()
    }

    companion object {
        const val DEFAULT = "<name>.S<ss>E<ee>"
        private const val TITLE_TOKEN = "<title>"
        private val PLACEHOLDER = Regex("<([^<>]*)>")
        private val TOKENS = setOf("name", "s", "ss", "e", "ee", "eee", "title", "disc")

        /** @throws RipperException if the pattern does not produce usable names. */
        fun parse(text: String): FileNamePattern {
            val pattern =
                text
                    .trim()
                    .replace(Regex("<([ ._-])>"), "$1")
                    .replace(Regex("S<0-9>", RegexOption.IGNORE_CASE), "S<ss>")
                    .replace(Regex("E<0-9>", RegexOption.IGNORE_CASE), "E<ee>")
                    .replace(Regex("<(title|titel)>", RegexOption.IGNORE_CASE), TITLE_TOKEN) // German and English spelling
                    .replace(Regex("""\.mkv$""", RegexOption.IGNORE_CASE), "")
            val tokens = PLACEHOLDER.findAll(pattern).map { it.groupValues[1].lowercase() }.toList()
            tokens.firstOrNull { it !in TOKENS }?.let { throw RipperException(Problem.UnknownPlaceholder(it)) }
            if (tokens.none { it.startsWith("e") }) throw RipperException(Problem.EpisodeNumberMissing)
            if (Regex(ILLEGAL_CHARS).containsMatchIn(PLACEHOLDER.replace(pattern, ""))) {
                throw RipperException(Problem.IllegalCharacters)
            }
            return FileNamePattern(pattern)
        }
    }
}
