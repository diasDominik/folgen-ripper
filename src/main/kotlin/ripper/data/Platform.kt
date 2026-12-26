package ripper.data

import com.sun.jna.platform.win32.Kernel32
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread
import kotlin.io.path.Path
import kotlin.io.path.div

enum class Os {
    WINDOWS,
    MAC,
    LINUX,
    ;

    companion object {
        val current: Os =
            System.getProperty("os.name").lowercase().let {
                when {
                    "win" in it && "darwin" !in it -> WINDOWS
                    "mac" in it || "darwin" in it -> MAC
                    else -> LINUX
                }
            }
    }
}

/** Everything that differs between Windows, macOS and Linux. */
class Platform(
    private val commandLine: CommandLine,
    private val os: Os = Os.current,
) {
    private val home = Path(System.getProperty("user.home"))

    val makeMkv: String =
        firstExisting(
            "C:/Program Files (x86)/MakeMKV/makemkvcon64.exe",
            "C:/Program Files/MakeMKV/makemkvcon64.exe",
            "/Applications/MakeMKV.app/Contents/MacOS/makemkvcon",
        ) ?: "makemkvcon"

    // Apps started from the Finder do not know the PATH of the shell, hence the usual Homebrew locations
    val ffprobe: String = firstExisting("/opt/homebrew/bin/ffprobe", "/usr/local/bin/ffprobe") ?: "ffprobe"

    val defaultVideoFolder: Path = home / if (os == Os.MAC) "Movies" else "Videos"

    val settingsFile: Path =
        when (os) {
            Os.WINDOWS -> System.getenv("APPDATA")?.let(::Path) ?: home
            Os.MAC -> home / "Library" / "Application Support"
            Os.LINUX -> System.getenv("XDG_CONFIG_HOME")?.takeIf(String::isNotBlank)?.let(::Path) ?: (home / ".config")
        } / "Folgen-Ripper" / "settings.properties"

    /** Folder where the inserted disc appears in the file system, if it is mounted. */
    suspend fun mountPoint(device: String): Path? =
        when {
            device.isBlank() -> null
            os == Os.WINDOWS -> Path("${device.trimEnd('\\', '/')}/")
            else -> parseMountPoint(commandLine.lines(listOf("mount")), device)?.let(::Path)
        }

    fun isMakeMkvRunning(): Boolean =
        ProcessHandle.allProcesses().anyMatch { process ->
            process
                .info()
                .command()
                .map { Path(it).fileName.toString().startsWith("makemkv", ignoreCase = true) }
                .orElse(false)
        }

    /** Keeps the computer awake while [block] is running. */
    suspend fun <T> keepingAwake(block: suspend () -> T): T {
        val release = withContext(Dispatchers.IO) { preventSleep() }
        return try {
            block()
        } finally {
            release()
        }
    }

    private fun preventSleep(): () -> Unit =
        when (os) {
            // The setting only lasts as long as the thread that made it
            Os.WINDOWS -> {
                CountDownLatch(1).let { done ->
                    thread(isDaemon = true, name = "keep-awake") {
                        Kernel32.INSTANCE.SetThreadExecutionState(ES_CONTINUOUS or ES_SYSTEM_REQUIRED)
                        done.await()
                        Kernel32.INSTANCE.SetThreadExecutionState(ES_CONTINUOUS)
                    }
                    done::countDown
                }
            }

            Os.MAC -> {
                helperProcess("caffeinate", "-i", "-w", "${ProcessHandle.current().pid()}")
            }

            Os.LINUX -> {
                helperProcess("systemd-inhibit", "--what=idle:sleep", "--why=Ripping a disc", "sleep", "infinity")
            }
        }

    /** Convenience only: if the helper program is missing, everything else still works. */
    private fun helperProcess(vararg command: String): () -> Unit {
        val process = runCatching { ProcessBuilder(*command).start() }.getOrNull()
        return { process?.destroy() }
    }

    private fun firstExisting(vararg paths: String): String? = paths.firstOrNull { Files.isExecutable(Path(it)) }

    private companion object {
        const val ES_CONTINUOUS = 0x80000000.toInt()
        const val ES_SYSTEM_REQUIRED = 0x00000001
    }
}

/** Searches the output of `mount`; on macOS, MakeMKV reports the raw device (/dev/rdisk4 instead of /dev/disk4). */
internal fun parseMountPoint(
    mountOutput: List<String>,
    device: String,
): String? {
    val block = device.replace("/dev/rdisk", "/dev/disk")
    return mountOutput.firstNotNullOfOrNull { line ->
        Regex("""^(\S+) on (.+?) (?:type \S+ )?\(.*$""")
            .find(line)
            ?.takeIf { it.groupValues[1] == block || it.groupValues[1].startsWith(block + "s") }
            ?.groupValues
            ?.get(2)
    }
}
