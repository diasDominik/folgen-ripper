package ripper.data

import ripper.domain.DiscPlaylists
import ripper.domain.Playlist
import java.nio.ByteBuffer
import java.nio.file.Path
import kotlin.io.path.div
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readBytes

/**
 * Reads the playlists (*.mpls) directly from the Blu-ray. This is needed because MakeMKV sometimes
 * splits "Play all" into parts and then does not report it as a title.
 */
class PlaylistReader {
    private class Item(
        val clip: Int,
        val durationSec: Double,
    )

    fun read(discRoot: Path): DiscPlaylists {
        val folder =
            listOf(discRoot / "BDMV" / "PLAYLIST", discRoot / "PLAYLIST").firstOrNull { it.isDirectory() } ?: return DiscPlaylists()
        val playlists =
            folder
                .listDirectoryEntries("*.mpls")
                .sortedBy { it.name }
                .mapNotNull { file -> runCatching { file.name to parse(file.readBytes()) }.getOrNull() } // skip broken playlists
        val bumpers =
            playlists
                .flatMap { it.second }
                .groupBy(Item::clip)
                .filterValues { uses -> uses.maxOf(Item::durationSec) < BUMPER_MAX_SEC }
                .keys
        return DiscPlaylists(
            playlists.map { [name, items] ->
                val content = items.filter { it.clip !in bumpers }
                Playlist(name, content.map(Item::clip), content.sumOf(Item::durationSec))
            },
            bumpers,
        )
    }

    private fun parse(bytes: ByteArray): List<Item> {
        val data = ByteBuffer.wrap(bytes)
        val start = data.getInt(8)
        val count = data.getShort(start + 6).toInt() and 0xFFFF
        var offset = start + 10
        return List(count) {
            val length = data.getShort(offset).toInt() and 0xFFFF
            val clip = String(bytes, offset + 2, 5, Charsets.US_ASCII).toInt()
            val ticks = Integer.toUnsignedLong(data.getInt(offset + 18)) - Integer.toUnsignedLong(data.getInt(offset + 14))
            offset += 2 + length
            Item(clip, ticks / TICKS_PER_SEC)
        }
    }

    private companion object {
        const val TICKS_PER_SEC = 45_000.0
        const val BUMPER_MAX_SEC = 10
    }
}
