package ripper.data

import ripper.domain.DiscTitle
import ripper.domain.Drive

/** Turns the lines of `makemkvcon -r` into models. */
internal object MakeMkvOutput {
    private const val NO_DRIVE = "256"
    private const val DISC_NAME = "2"
    private const val DURATION = 9
    private const val SIZE_BYTES = 11
    private const val SOURCE_FILE = 16
    private const val SEGMENT_MAP = 26

    fun drives(lines: List<String>): List<Drive> =
        lines
            .filter { it.startsWith("DRV:") }
            .map(::fields)
            .filter { it.size > 5 && it[1] != NO_DRIVE && it[4].isNotEmpty() }
            .map { Drive("disc:${it[0]}", it[5], it.getOrElse(6) { "" }) }

    fun discName(lines: List<String>): String =
        lines
            .filter { it.startsWith("CINFO:") }
            .map(::fields)
            .firstOrNull { it[0] == DISC_NAME }
            ?.get(2)
            .orEmpty()

    fun titles(lines: List<String>): List<DiscTitle> =
        lines
            .filter { it.startsWith("TINFO:") }
            .map(::fields)
            .groupBy({ it[0].toInt() }, { it[1].toInt() to it[3] })
            .map { (id, attributes) ->
                val values = attributes.toMap()
                DiscTitle(
                    id = id,
                    durationSec =
                        values[DURATION]
                            .orEmpty()
                            .split(
                                ':',
                            ).mapNotNull(String::toIntOrNull)
                            .fold(0) { sum, part -> sum * 60 + part },
                    segments = parseSegments(values[SEGMENT_MAP].orEmpty()),
                    segmentMap = values[SEGMENT_MAP].orEmpty(),
                    playlist = values[SOURCE_FILE].orEmpty(),
                    sizeBytes = values[SIZE_BYTES]?.toLongOrNull() ?: 0,
                )
            }.sortedBy(DiscTitle::id)

    fun message(line: String): String? = if (line.startsWith("MSG:")) fields(line).getOrNull(3) else null

    /** Overall progress 0..1 from `PRGV:current,total,maximum`. */
    fun progress(line: String): Float? {
        if (!line.startsWith("PRGV:")) return null
        val (_, total, max) = fields(line).mapNotNull(String::toFloatOrNull).takeIf { it.size == 3 } ?: return null
        return if (max > 0) total / max else 0f
    }

    /** "1,2,5-7" becomes [1,2,5,6,7]; null if the format is unknown. */
    fun parseSegments(text: String): List<Int>? =
        text.replace(" ", "").split(',').flatMap { part ->
            val match = Regex("""(\d{1,6})(?:-(\d{1,6}))?""").matchEntire(part) ?: return null
            val first = match.groupValues[1].toInt()
            val last = match.groupValues[2].toIntOrNull() ?: first
            if (last < first) return null
            first..last
        }

    private fun fields(line: String): List<String> {
        val result = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        val text = line.substringAfter(':')
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '\\' && text.getOrNull(i + 1) == '"' -> {
                    field.append('"')
                    i++
                }

                c == '"' -> {
                    quoted = !quoted
                }

                c == ',' && !quoted -> {
                    result += field.toString()
                    field.clear()
                }

                else -> {
                    field.append(c)
                }
            }
            i++
        }
        return result + field.toString()
    }
}
