package ripper.data

import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import ripper.domain.MediaFile
import ripper.domain.MediaInspector
import ripper.domain.Problem
import ripper.domain.RipperException
import java.nio.file.Path
import java.util.Locale
import kotlin.io.path.name

class FfprobeInspector(
    private val commandLine: CommandLine,
    private val platform: Platform,
) : MediaInspector {
    private val slots = Semaphore(4)

    override suspend fun probe(path: Path): MediaFile {
        val values =
            ffprobe("-show_entries", "format=duration:format_tags=title", "-of", "default=noprint_wrappers=1", "$path")
                .associate { it.substringBefore('=') to it.substringAfter('=') }
        val duration = values["duration"]?.toDoubleOrNull() ?: throw RipperException(Problem.UnreadableFile(path.name))
        return MediaFile(path, duration, values["TAG:title"].orEmpty())
    }

    override suspend fun videoHashes(
        path: Path,
        startSec: Double,
        lengthSec: Int,
    ): Set<String> =
        ffprobe(
            "-select_streams",
            "v:0",
            "-read_intervals",
            "%.3f%%+%d".format(Locale.ROOT, startSec.coerceAtLeast(0.0), lengthSec),
            "-show_data_hash",
            "md5",
            "-show_entries",
            "packet=data_hash",
            "-of",
            "csv=p=0",
            "$path",
        ).map { it.trim(' ', ',') }.filterTo(mutableSetOf(), String::isNotEmpty)

    private suspend fun ffprobe(vararg arguments: String): List<String> =
        slots.withPermit { commandLine.lines(listOf(platform.ffprobe, "-v", "error") + arguments) }
}
