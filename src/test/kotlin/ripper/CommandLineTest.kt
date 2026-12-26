package ripper

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import ripper.data.CommandLine
import ripper.data.Os
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

class CommandLineTest {
    private fun shell(script: String) = if (Os.current == Os.WINDOWS) listOf("cmd", "/c", script) else listOf("sh", "-c", script)

    @Test fun `output and exit code are returned`() =
        runBlocking {
            val lines = mutableListOf<String>()
            assertEquals(3, CommandLine().run(shell("echo one&& echo two&& exit 3"), lines::add))
            assertEquals(listOf("one", "two"), lines.map(String::trim))
        }

    /** A child process keeps the output open, like a MakeMKV that is stuck on the drive. */
    @Test fun `cancelling does not wait for a stuck process`() =
        runBlocking {
            val script = if (Os.current == Os.WINDOWS) "ping -n 12 127.0.0.1" else "echo go; sleep 12; true"
            val running = CompletableDeferred<Unit>()
            val job = launch(Dispatchers.Default) { CommandLine().run(shell(script)) { running.complete(Unit) } }
            withTimeout(5.seconds) { running.await() }
            assertTrue(measureTime { job.cancelAndJoin() } < 2.seconds)
        }
}
