package ripper.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.future.await
import kotlinx.coroutines.withContext
import ripper.domain.Problem
import ripper.domain.RipperException
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread

/**
 * Runs programs and reads their output line by line. Cancelling the coroutine ends the process.
 * Reading happens on a separate thread: if a drive is stuck, the process cannot be ended right away,
 * and cancelling must not wait for it.
 */
class CommandLine {
    suspend fun run(
        command: List<String>,
        onLine: (String) -> Unit,
    ): Int {
        var process: Process? = null
        try {
            return withContext(Dispatchers.IO) {
                val started = start(command).also { process = it }
                for (line in outputOf(started)) onLine(line)
                started.onExit().await().exitValue()
            }
        } finally {
            process?.takeIf(Process::isAlive)?.destroyForcibly()
        }
    }

    suspend fun lines(command: List<String>): List<String> = buildList { run(command, ::add) }

    private fun outputOf(process: Process): Channel<String> {
        val lines = Channel<String>(Channel.UNLIMITED)
        thread(isDaemon = true, name = "process-output") {
            try {
                process.inputStream.bufferedReader(Charsets.UTF_8).forEachLine { lines.trySend(it) }
            } catch (_: IOException) {
                // The process was ended
            } finally {
                lines.close()
            }
        }
        return lines
    }

    private fun start(command: List<String>): Process =
        try {
            ProcessBuilder(command)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
                .also { it.outputStream.close() }
        } catch (_: IOException) {
            throw RipperException(Problem.ProgramMissing(File(command.first()).name))
        }
}
