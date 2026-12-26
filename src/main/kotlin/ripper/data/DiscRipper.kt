package ripper.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import ripper.domain.DiscContent
import ripper.domain.DiscPlaylists
import ripper.domain.DiscTitle
import ripper.domain.Drive
import ripper.domain.MediaInspector
import ripper.domain.Problem
import ripper.domain.RipperException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.Path
import kotlin.io.path.deleteIfExists
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.nameWithoutExtension
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Reads discs and rips single titles through the command line of MakeMKV. */
class DiscRipper(
    private val commandLine: CommandLine,
    private val platform: Platform,
    private val playlistReader: PlaylistReader,
    private val inspector: MediaInspector,
) {
    suspend fun drives(): List<Drive> {
        requireMakeMkvIdle()
        val lines =
            withTimeoutOrNull(DRIVE_TIMEOUT) { commandLine.lines(listOf(platform.makeMkv, "-r", "--cache=1", "info", "disc:9999")) }
                ?: throw RipperException(Problem.DriveNotResponding)
        return MakeMkvOutput.drives(lines)
    }

    suspend fun scan(drive: Drive): DiscContent {
        if (drive.isPhysical) requireMakeMkvIdle()
        val lines = commandLine.lines(makeMkv(drive.source, "info", drive.source))
        val titles = MakeMkvOutput.titles(lines)
        if (titles.isEmpty()) {
            val details = lines.mapNotNull(MakeMkvOutput::message).takeLast(2).joinToString(" ")
            throw RipperException(Problem.NoTitles(details))
        }
        val root = if (drive.isPhysical) platform.mountPoint(drive.device) else Path(drive.source.removePrefix("file:"))
        val playlists = root?.let { withContext(Dispatchers.IO) { runCatching { playlistReader.read(it) }.getOrNull() } }
        return DiscContent(MakeMkvOutput.discName(lines), titles, playlists ?: DiscPlaylists())
    }

    /** Never interferes with a rip that the user is running in MakeMKV itself. */
    suspend fun requireMakeMkvIdle() {
        if (withContext(Dispatchers.IO) { platform.isMakeMkvRunning() }) {
            throw RipperException(Problem.MakeMkvBusy)
        }
    }

    /** Rips into a temporary folder, checks the length and only then gives the file its name. */
    @OptIn(ExperimentalPathApi::class)
    suspend fun rip(
        source: String,
        title: DiscTitle,
        destination: Path,
        onProgress: (Float) -> Unit,
    ) {
        val workDir =
            withContext(Dispatchers.IO) { Files.createTempDirectory(destination.parent, "_rip_${destination.nameWithoutExtension}_") }
        try {
            val messages = mutableListOf<String>()
            val exitCode =
                commandLine.run(
                    makeMkv(source, "--progress=-same", "mkv", source, "${title.id}", "$workDir"),
                ) { line ->
                    MakeMkvOutput.progress(line)?.let(onProgress) ?: MakeMkvOutput.message(line)?.let(messages::add)
                }
            withContext(Dispatchers.IO) {
                val file = workDir.listDirectoryEntries("*.mkv").singleOrNull()
                if (exitCode != 0 || file == null) {
                    throw RipperException(Problem.NotSaved(messages.takeLast(2).joinToString(" ")))
                }
                val duration = inspector.probe(file).durationSec
                if (abs(duration - title.durationSec) > LENGTH_TOLERANCE_SEC) {
                    throw RipperException(Problem.WrongLength(duration, title.durationSec, workDir.name))
                }
                Files.move(file, destination) // without REPLACE_EXISTING: existing files are never overwritten
                workDir.deleteIfExists()
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable + Dispatchers.IO) {
                repeat(10) {
                    // Windows sometimes releases the partial file with a delay
                    val _ = runCatching { workDir.deleteRecursively() }
                    if (!workDir.exists()) return@withContext
                    delay(300.milliseconds)
                }
            }
            throw e
        } catch (e: RipperException) {
            withContext(Dispatchers.IO) { runCatching { workDir.deleteIfExists() } } // only if empty
            throw e
        }
    }

    /** For folders, --noscan skips querying the drives. */
    private fun makeMkv(
        source: String,
        vararg arguments: String,
    ) = buildList {
        add(platform.makeMkv)
        add("-r")
        if (!source.startsWith("disc:")) add("--noscan")
        add(MIN_LENGTH)
        addAll(arguments)
    }

    private val Drive.isPhysical get() = source.startsWith("disc:")

    private companion object {
        /** Title numbers depend on this limit, so the same value is used everywhere. */
        const val MIN_LENGTH = "--minlength=60"
        const val LENGTH_TOLERANCE_SEC = 3
        val DRIVE_TIMEOUT = 90.seconds
    }
}
