package ripper.domain

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.nio.file.Path
import kotlin.math.abs
import kotlin.math.roundToInt

interface MediaInspector {
    suspend fun probe(path: Path): MediaFile

    /** Checksums of the picture data within a time window. */
    suspend fun videoHashes(
        path: Path,
        startSec: Double,
        lengthSec: Int,
    ): Set<String>
}

data class MatchedFile(
    val file: MediaFile,
    val similarity: Double,
)

data class FileOrder(
    val playAll: MediaFile,
    val episodes: List<MatchedFile>,
    val otherFiles: List<MediaFile>,
)

/** Orders finished rips by searching for their picture data in the large "Play all" file. */
class FileOrderMatcher(
    private val inspector: MediaInspector,
) {
    suspend fun match(files: List<MediaFile>): FileOrder {
        if (files.size < 3) throw RipperException(Problem.TooFewFiles)
        val playAll = files.maxBy(MediaFile::durationSec)
        val [episodes, others] = (files - playAll).partition { it.discName == playAll.discName }
        val difference = playAll.durationSec - episodes.sumOf(MediaFile::durationSec)
        if (abs(difference) > SUM_TOLERANCE_SEC) {
            throw RipperException(Problem.FilesLengthMismatch(episodes.size, "${playAll.path.fileName}", difference.roundToInt()))
        }
        return FileOrder(playAll, order(playAll, episodes), others)
    }

    private suspend fun order(
        playAll: MediaFile,
        episodes: List<MediaFile>,
    ): List<MatchedFile> {
        val samples =
            parallel(episodes) { file ->
                file to
                    parallel(SAMPLE_POINTS) { inspector.videoHashes(file.path, file.durationSec * it, SAMPLE_SEC) }
            }.toMap()
        if (samples.values.flatten().any { it.size < MIN_PACKETS }) throw RipperException(Problem.NoVideoData)

        val open = episodes.toMutableList()
        val ordered = mutableListOf<MatchedFile>()
        var start = 0.0
        while (open.isNotEmpty()) {
            val scores =
                parallel(open) { file ->
                    file to
                        parallel(SAMPLE_POINTS.withIndex().toList()) { [i, point] ->
                            val sample = samples.getValue(file)[i]
                            val window = inspector.videoHashes(playAll.path, start + file.durationSec * point - WINDOW_LEAD_SEC, WINDOW_SEC)
                            sample.count(window::contains).toDouble() / sample.size
                        }
                }
            val [hits, misses] = scores.partition { [_, score] -> score.all { it >= HIT } }
            if (hits.size != 1 || misses.any { [_, score] -> score.any { it > NOISE } }) {
                throw RipperException(Problem.AmbiguousPosition(ordered.size + 1, start))
            }
            val [file, score] = hits.single()
            ordered += MatchedFile(file, score.min())
            open -= file
            start += file.durationSec
        }
        return ordered
    }

    private suspend fun <T, R> parallel(
        items: List<T>,
        block: suspend (T) -> R,
    ): List<R> = coroutineScope { items.map { async { block(it) } }.awaitAll() }

    private companion object {
        const val SUM_TOLERANCE_SEC = 60
        val SAMPLE_POINTS = listOf(0.3, 0.5, 0.7)
        const val SAMPLE_SEC = 4
        const val WINDOW_SEC = 16
        const val WINDOW_LEAD_SEC = 6
        const val MIN_PACKETS = 20
        const val HIT = 0.8
        const val NOISE = 0.2
    }
}
