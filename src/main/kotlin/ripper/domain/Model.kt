package ripper.domain

import java.nio.file.Path
import kotlin.math.roundToInt

data class Drive(
    val source: String,
    val discName: String,
    val device: String,
)

/** A title as reported by MakeMKV. [segments] is null if the segment list could not be read. */
data class DiscTitle(
    val id: Int,
    val durationSec: Int,
    val segments: List<Int>?,
    val segmentMap: String,
    val playlist: String,
    val sizeBytes: Long,
)

/** A playlist read directly from the Blu-ray, without short separator clips. */
data class Playlist(
    val name: String,
    val segments: List<Int>,
    val durationSec: Double,
)

/** [bumpers] are clips of a few seconds that play between the episodes. */
data class DiscPlaylists(
    val playlists: List<Playlist> = emptyList(),
    val bumpers: Set<Int> = emptySet(),
)

data class DiscContent(
    val name: String,
    val titles: List<DiscTitle>,
    val playlists: DiscPlaylists,
)

data class MediaFile(
    val path: Path,
    val durationSec: Double,
    val discName: String,
)

fun formatDuration(seconds: Number): String {
    val s = seconds.toDouble().roundToInt()
    return "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
}
