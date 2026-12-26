package ripper

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import ripper.data.CommandLine
import ripper.data.DiscRipper
import ripper.data.EpisodeFiles
import ripper.data.FfprobeInspector
import ripper.data.Platform
import ripper.data.PlaylistReader
import ripper.data.SettingsStore
import ripper.domain.Drive
import ripper.domain.FileOrderMatcher
import ripper.presentation.ConfirmationKind
import ripper.presentation.EpisodeStatus
import ripper.presentation.Mode
import ripper.presentation.RipperViewModel
import ripper.presentation.Tone
import ripper.presentation.UiState
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteExisting
import kotlin.io.path.div
import kotlin.io.path.fileSize
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/**
 * Complete runs with the real MakeMKV, only with -PtestDisc. The disc contains four episodes
 * that MakeMKV reports out of order, and "Play all" with the segments 9,4,10,6.
 */
@Execution(ExecutionMode.CONCURRENT)
class RipperFlowTest {
    @TempDir lateinit var temp: Path
    private val disc: String? = System.getProperty("testDisc")
    private val commandLine = CommandLine()
    private val platform = Platform(commandLine)
    private val expectedSizes = listOf(2125028326, 2134886581, 2163470631, 2132716916)

    private fun viewModel(source: String): RipperViewModel {
        val inspector = FfprobeInspector(commandLine, platform)
        return RipperViewModel(
            DiscRipper(commandLine, platform, PlaylistReader(), inspector),
            inspector,
            FileOrderMatcher(inspector),
            EpisodeFiles(),
            SettingsStore(temp / "settings.properties", temp / "videos"),
            platform,
            Drive("file:$source", "", ""),
            CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1)),
        )
    }

    private suspend fun RipperViewModel.await(condition: (UiState) -> Boolean): UiState =
        withTimeout(4.minutes) { uiState.first(condition) }

    private suspend fun RipperViewModel.finish(action: () -> Unit): UiState {
        action()
        return awaitIdle()
    }

    private fun Path.sizes() = listDirectoryEntries("*.mkv").sortedBy { it.name }.map { it.fileSize() }

    /** MakeMKV writes the same episode a byte longer or shorter at times; different episodes are megabytes apart here. */
    private fun assertEpisodeOrder(sizes: List<Long>) =
        assertTrue(
            sizes.size == 4 &&
                sizes.zip(expectedSizes).all { [actual, expected] ->
                    abs(actual - expected) < 1000
                },
            "$sizes instead of $expectedSizes",
        )

    @Test fun `rip, resume and cancel`() =
        runBlocking {
            assumeTrue(disc != null)
            val vm = viewModel(disc!!)
            var state = vm.finish(vm::onLoad)
            assertTrue(state.orderSecured, state.notice.toString())
            assertEquals(listOf("title-2", "title-0", "title-3", "title-1"), state.episodes.map { it.key })

            vm.onSeriesChange("Test Serie")
            vm.onSeasonChange("4")
            vm.onPatternChange("<name><.>S<0-9>.E<0-9>")
            state = vm.await { it.naming.targetFolder.endsWith("Test Serie S04") && it.exampleName == "Test Serie.S04.E01.mkv" }
            val target = Path(state.naming.targetFolder)
            state = vm.finish(vm::onStart)
            assertEquals(Tone.SUCCESS, state.notice.tone, state.notice.toString())
            assertEpisodeOrder(target.sizes())
            assertEquals(4, target.listDirectoryEntries().size)

            (target / "Test Serie.S04.E03.mkv").deleteExisting()
            state = vm.finish(vm::onLoad)
            assertEquals("5", state.naming.firstEpisode)
            assertEquals(listOf(3), state.missingEpisodes)
            vm.onFirstEpisodeChange("1")
            state = vm.await { it.naming.firstEpisode == "1" && it.pendingCount == 1 }
            assertEquals(listOf(true, true, false, true), state.episodes.map { it.alreadyExists })

            vm.onStart()
            vm.await { (it.episodes[2].status as? EpisodeStatus.Ripping)?.progress?.let { p -> p > 0.05f } == true }
            vm.onCancel()
            state = vm.finish(vm::onConfirm)
            assertEquals(Tone.WARNING, state.notice.tone)
            assertEquals(3, target.listDirectoryEntries().size, "leftovers after cancelling")

            vm.finish(vm::onStart)
            assertEpisodeOrder(target.sizes())
            assertEquals(Tone.ERROR, vm.finish(vm::onStart).notice.tone) // everything is already there
        }

    @Test fun `unsecured order asks before ripping`() =
        runBlocking {
            assumeTrue(disc != null)
            // The same disc without "Play all"
            val copy = (temp / "disc" / "BDMV").createDirectories()
            listOf("STREAM", "CLIPINF", "PLAYLIST").forEach { folder ->
                (copy / folder).createDirectories()
                (Path(disc!!) / folder).listDirectoryEntries().filter { it.name != "00100.mpls" }.forEach {
                    Files.createLink(copy / folder / it.name, it)
                }
            }
            listOf("index.bdmv", "MovieObject.bdmv").forEach { Files.copy(Path(disc!!) / it, copy / it) }
            val vm = viewModel("$copy")
            var state = vm.finish(vm::onLoad)
            assertEquals(false, state.orderSecured)
            assertEquals(0, state.pendingCount)
            vm.onSeriesChange("X")
            val [first, second] = state.episodes.map { it.key }
            vm.onToggle(second)
            vm.onToggle(first)
            vm.onMove(second, -1)
            state = vm.await { it.episodes[0].key == second && it.pendingCount == 2 }
            assertEquals(listOf(1, 2, null, null), state.episodes.map { it.number })
            assertEquals(ConfirmationKind.RIP_UNSECURED, vm.finish(vm::onStart).confirmation?.kind)
        }

    @Test fun `finished rips are ordered by picture`() =
        runBlocking {
            assumeTrue(disc != null)
            val rips = (temp / "rips").createDirectories()
            commandLine.run(listOf(platform.makeMkv, "-r", "--noscan", "--minlength=600", "mkv", "file:$disc", "all", "$rips")) {}
            val playAll = rips.listDirectoryEntries("*.mkv").maxBy { it.fileSize() }
            // Files that are already numbered wrongly: names must be swapped
            rips.listDirectoryEntries("*.mkv").filter { it != playAll }.sortedBy { it.name }.forEachIndexed { i, file ->
                Files.move(
                    file,
                    rips / "Test.S02E0${i + 1}.mkv",
                )
            }

            val vm = viewModel(disc!!)
            vm.onModeChange(Mode.RENAME_FILES)
            vm.onRipFolderChange("$rips")
            val state = vm.finish(vm::onLoad)
            assertTrue(state.orderSecured, state.notice.toString())
            assertEquals("1", state.naming.firstEpisode)
            assertEquals(listOf("Test.S02E03.mkv", "Test.S02E01.mkv", "Test.S02E04.mkv", "Test.S02E02.mkv"), state.episodes.map { it.key })
            assertEquals(4, assertNotNull(vm.finish(vm::onStart).confirmation).changes.size)
            assertEquals(Tone.SUCCESS, vm.finish(vm::onConfirm).notice.tone)
            assertEpisodeOrder(rips.sizes() - playAll.fileSize())
        }
}
