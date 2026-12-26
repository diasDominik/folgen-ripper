package ripper.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ripper.domain.Problem
import ripper.domain.RipperException
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.io.path.createDirectories
import kotlin.io.path.div
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.writeLines
import kotlin.math.ceil

data class Rename(
    val from: Path,
    val to: Path,
)

/** Access to the video files of a folder. */
class EpisodeFiles {
    suspend fun videos(folder: Path): List<Path> =
        withContext(Dispatchers.IO) {
            if (folder.isDirectory()) folder.listDirectoryEntries("*.mkv").sortedBy { it.name } else emptyList()
        }

    suspend fun prepareTarget(
        folder: Path,
        neededBytes: Long,
    ) = withContext(Dispatchers.IO) {
        if (!folder.isAbsolute || folder.root?.exists() != true) throw RipperException(Problem.LocationMissing("$folder"))
        try {
            folder.createDirectories()
        } catch (e: IOException) {
            throw RipperException(Problem.FolderNotCreated(e.message.orEmpty()))
        }
        if (Files.getFileStore(folder).usableSpace < neededBytes * 1.05) {
            throw RipperException(Problem.NotEnoughSpace(ceil(neededBytes / 1e9).toInt()))
        }
    }

    /** Renames without ever overwriting anything. Returns the log file with old and new names. */
    suspend fun rename(all: List<Rename>): Path =
        withContext(Dispatchers.IO) {
            val renames = all.filter { it.from != it.to }
            if (renames.isEmpty()) throw RipperException(Problem.NamesAlreadyCorrect)
            val sources = renames.map(Rename::from).toSet()
            renames.filter { it.to !in sources && it.to.exists() }.takeIf { it.isNotEmpty() }?.let { taken ->
                throw RipperException(Problem.NamesTaken(taken.map { it.to.name }))
            }
            val folder = renames.first().from.parent
            val target =
                renames
                    .first()
                    .to.parent
                    .createDirectories()
            if (Files.getFileStore(folder) != Files.getFileStore(target)) {
                throw RipperException(Problem.DifferentDrives)
            }
            val log = folder / "renamed-${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))}.txt"
            log.writeLines(renames.map { "${it.from}\t${it.to}" })
            moveAll(renames)
            log
        }

    /** In two steps, so that swapped names do not collide; if anything fails, everything is put back. */
    private fun moveAll(renames: List<Rename>) {
        val temporary = renames.mapIndexed { i, it -> it.from.resolveSibling("_tmp${i}_${it.from.name}") }
        val steps =
            renames.zip(temporary) { rename, temp -> Rename(rename.from, temp) } +
                renames.zip(temporary) { rename, temp -> Rename(temp, rename.to) }
        val done = ArrayDeque<Rename>()
        try {
            steps.forEach {
                Files.move(it.from, it.to)
                done.addFirst(it)
            }
        } catch (e: IOException) {
            done.forEach { Files.move(it.to, it.from) }
            throw RipperException(Problem.RenameFailed(e.message.orEmpty()))
        }
    }
}
