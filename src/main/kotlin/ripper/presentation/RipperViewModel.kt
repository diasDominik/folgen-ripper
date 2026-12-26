package ripper.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ripper.data.DiscRipper
import ripper.data.EpisodeFiles
import ripper.data.Platform
import ripper.data.Rename
import ripper.data.SettingsStore
import ripper.domain.Appearance
import ripper.domain.DiscContent
import ripper.domain.DiscTitle
import ripper.domain.Drive
import ripper.domain.EpisodeOrder
import ripper.domain.EpisodeOrderResolver
import ripper.domain.FileNamePattern
import ripper.domain.FileOrder
import ripper.domain.FileOrderMatcher
import ripper.domain.Language
import ripper.domain.MediaInspector
import ripper.domain.Problem
import ripper.domain.RipperException
import ripper.domain.guessSeries
import ripper.domain.seriesFromFiles
import ripper.resources.*
import java.io.IOException
import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.isDirectory
import kotlin.io.path.name
import kotlin.math.roundToInt
import kotlin.time.TimeSource

class RipperViewModel(
    private val ripper: DiscRipper,
    private val inspector: MediaInspector,
    private val matcher: FileOrderMatcher,
    private val files: EpisodeFiles,
    private val settings: SettingsStore,
    private val platform: Platform,
    /** Fixed source instead of a drive search, such as a disc folder. */
    private val fixedDrive: Drive? = null,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope),
    RipperActions {
    private val state =
        MutableStateFlow(
            settings.load().let {
                RipperState(
                    baseFolder = it.baseFolder,
                    naming = NamingForm(pattern = it.pattern),
                    minMinutes = "${it.minMinutes}",
                    notice = idleNotice(Mode.RIP_DISC),
                    drives = listOfNotNull(fixedDrive),
                    language = it.language ?: Language.system,
                    appearance = it.appearance,
                )
            },
        )
    val uiState: StateFlow<UiState> =
        state
            .map(RipperState::toUiState)
            .stateIn(viewModelScope, SharingStarted.Eagerly, state.value.toUiState())

    private val eventChannel = Channel<UiEvent>(Channel.BUFFERED)
    val events: Flow<UiEvent> = eventChannel.receiveAsFlow()

    private var activeJob: Job? = null
    private var folderJob: Job? = null

    init {
        onRefreshDrives()
    }

    // region Preferences

    override fun onLanguageChange(language: Language) {
        state.update { it.copy(language = language) }
        settings.update { it.copy(language = language) }
    }

    override fun onAppearanceChange(appearance: Appearance) {
        state.update { it.copy(appearance = appearance) }
        settings.update { it.copy(appearance = appearance) }
    }

    // endregion
    // region Source

    override fun onModeChange(mode: Mode) =
        whenIdle {
            state.update { it.copy(mode = mode, episodes = emptyList(), lastGuess = null, notice = idleNotice(mode)) }
        }

    override fun onDriveSelect(index: Int) = whenIdle { state.update { it.copy(selectedDrive = index) } }

    override fun onMinMinutesChange(value: String) = state.update { it.copy(minMinutes = value) }

    override fun onRipFolderChange(value: String) = state.update { it.copy(ripFolder = value) }

    override fun onRefreshDrives() {
        if (fixedDrive != null) return
        runExclusive(text(Res.string.working_drives), canCancel = true) { showDrives(ripper.drives()) }
    }

    override fun onLoad() =
        when (state.value.mode) {
            Mode.RIP_DISC -> runExclusive(text(Res.string.working_disc), canCancel = true) { loadDisc() }
            Mode.RENAME_FILES -> runExclusive(text(Res.string.working_files), canCancel = true) { loadFolder() }
        }

    private fun showDrives(drives: List<Drive>) =
        state.update { current ->
            val index =
                current.selectedDrive.takeIf { drives.getOrNull(it)?.discName?.isNotEmpty() == true }
                    ?: drives.indexOfFirst { it.discName.isNotEmpty() }.coerceAtLeast(0)
            val notice =
                if (drives.isEmpty()) {
                    Notice(
                        text(Res.string.no_drive_title),
                        text(Res.string.no_drive_text),
                        Tone.ERROR,
                    )
                } else {
                    current.notice
                }
            current.copy(drives = drives, selectedDrive = index, notice = notice)
        }

    private suspend fun loadDisc() {
        val minSeconds =
            state.value.minMinutes
                .trim()
                .toIntOrNull()
                ?.takeIf { it > 0 }
                ?.times(60)
                ?: throw RipperException(Problem.MinLengthInvalid)
        state.update { it.copy(episodes = emptyList()) }
        if (fixedDrive == null) showDrives(ripper.drives()) // the disc may have been changed
        val drive = state.value.run { drives.getOrNull(selectedDrive) } ?: throw RipperException(Problem.NoDrive)
        val disc = ripper.scan(drive)
        val titles = disc.titles.filter { it.durationSec >= minSeconds }
        val order = EpisodeOrderResolver.resolve(titles, disc.playlists)

        state.update { it.withNamingFrom(disc).copy(discSource = drive.source) }
        val existing = namesInTarget()
        state.update {
            it
                .copy(
                    episodes =
                        when (order) {
                            is EpisodeOrder.Secured -> order.episodes.map { title -> title.toEpisode(selected = true) }
                            is EpisodeOrder.Unsecured -> titles.map { title -> title.toEpisode(selected = false) }
                        },
                    orderSecured = order is EpisodeOrder.Secured,
                    notice = noticeFor(disc, order, titles.size),
                ).withFilesInTarget(existing)
        }
    }

    /** Same series as on the previous disc: name, season and folder stay as they are. */
    private fun RipperState.withNamingFrom(disc: DiscContent): RipperState {
        val guess = guessSeries(disc.name)
        val base = copy(discName = disc.name, lastGuess = guess, followFirstEpisode = true)
        if (guess == lastGuess && naming.targetFolder.isNotBlank()) return base
        return base
            .copy(
                naming = naming.copy(series = guess.series, season = "${guess.season ?: 1}"),
                followTarget = true,
            ).withSuggestedTarget()
    }

    private suspend fun loadFolder() {
        val folder =
            state.value.ripFolder
                .trim()
                .trim('"')
                .takeIf(String::isNotEmpty)
                ?.let { runCatching { Path(it) }.getOrNull() }
        if (folder == null || !folder.isDirectory()) throw RipperException(Problem.RipFolderMissing)
        state.update { it.copy(episodes = emptyList()) }
        val videos = files.videos(folder)
        val order = matcher.match(coroutineScope { videos.map { async { inspector.probe(it) } }.awaitAll() })
        val guess = seriesFromFiles(videos.map(Path::name)) ?: guessSeries(order.playAll.discName.ifEmpty { folder.name })
        state.update {
            it
                .copy(
                    discName = order.playAll.discName,
                    lastGuess = null,
                    naming = it.naming.copy(series = guess.series, season = "${guess.season ?: 1}", targetFolder = "$folder"),
                    followTarget = false,
                    followFirstEpisode = true,
                    episodes =
                        order.episodes.map { match ->
                            Episode(
                                match.file.path.name,
                                EpisodeSource.FromFile(match.file.path),
                                match.file.durationSec.roundToInt(),
                                selected = true,
                            )
                        },
                    orderSecured = true,
                    notice = noticeFor(order),
                ).withFilesInTarget(videos.map(Path::name))
        }
    }

    private fun DiscTitle.toEpisode(selected: Boolean) = Episode("title-$id", EpisodeSource.FromDisc(this), durationSec, selected)

    // endregion
    // region Naming

    override fun onSeriesChange(value: String) = changeNaming { it.copy(series = value) }

    override fun onSeasonChange(value: String) = changeNaming { it.copy(season = value) }

    override fun onPatternChange(value: String) = changeNaming { it.copy(pattern = value) }

    override fun onFirstEpisodeChange(value: String) =
        state.update { it.copy(naming = it.naming.copy(firstEpisode = value), followFirstEpisode = false) }

    override fun onTargetFolderChange(value: String) {
        state.update { it.copy(naming = it.naming.copy(targetFolder = value), followTarget = false) }
        refreshTargetFiles(continueSeries = state.value.mode == Mode.RIP_DISC)
    }

    private fun changeNaming(change: (NamingForm) -> NamingForm) {
        val before = state.value.naming.targetFolder
        state.update { it.copy(naming = change(it.naming)).withSuggestedTarget().withSuggestedFirstEpisode() }
        if (state.value.naming.targetFolder != before) refreshTargetFiles()
    }

    /** Looks up which episodes already exist in the target folder. */
    private fun refreshTargetFiles(continueSeries: Boolean = false) {
        folderJob?.cancel()
        folderJob =
            viewModelScope.launch {
                val names = namesInTarget()
                state.update { current ->
                    val known = if (continueSeries) seriesFromFiles(names) else null
                    val naming = known?.let { current.naming.copy(series = it.series, season = "${it.season}") } ?: current.naming
                    current.copy(naming = naming).withFilesInTarget(names)
                }
            }
    }

    private suspend fun namesInTarget(): List<String> =
        try {
            state.value.targetPath
                ?.let { files.videos(it) }
                .orEmpty()
                .map(Path::name)
        } catch (_: IOException) {
            emptyList()
        }

    // endregion
    // region Episodes

    override fun onToggle(key: String) =
        whenIdle {
            val isRipping = state.value.mode == Mode.RIP_DISC
            if (isRipping) {
                state.update { it.updateEpisode(key) { episode -> episode.copy(selected = !episode.selected) } }
            }
        }

    override fun onTitleChange(
        key: String,
        title: String,
    ) = whenIdle {
        state.update { it.updateEpisode(key) { episode -> episode.copy(title = title) } }
    }

    override fun onTitleEntered(key: String) {
        val current = state.value
        if (current.episodes.any { it.key == key && it.title.isNotBlank() } && !patternContainsTitle(current.naming.pattern)) {
            eventChannel.trySend(UiEvent.Message(text(Res.string.title_not_in_pattern)))
        }
    }

    private fun patternContainsTitle(pattern: String) = runCatching { FileNamePattern.parse(pattern).containsTitle }.getOrDefault(false)

    override fun onMove(
        key: String,
        step: Int,
    ) = whenIdle {
        state.update { current ->
            val from = current.episodes.indexOfFirst { it.key == key }
            val to = from + step
            if (current.orderSecured || from < 0 || to !in current.episodes.indices) return@update current
            current.copy(episodes = current.episodes.toMutableList().apply { add(to, removeAt(from)) })
        }
    }

    // endregion
    // region Actions

    override fun onStart() =
        runExclusive(text(Res.string.working_check)) {
            state.update { it.withFilesInTarget(namesInTarget()) }
            val current = state.value
            val renaming = current.mode == Mode.RENAME_FILES
            val plan = if (renaming) current.plan() else current.pending()
            if (plan.isEmpty()) throw RipperException(Problem.NothingToDo)
            val changes = plan.map { it.episode.source.label to it.destination.name }
            when {
                renaming -> confirm(Confirmation(ConfirmationKind.RENAME, changes))
                !current.orderSecured -> confirm(Confirmation(ConfirmationKind.RIP_UNSECURED, changes))
                else -> rip(plan)
            }
        }

    override fun onCancel() =
        when (val activity = state.value.activity) {
            is Activity.Ripping -> confirm(Confirmation(ConfirmationKind.CANCEL_RIP))
            is Activity.Working -> if (activity.canCancel) activeJob?.cancel() ?: Unit else Unit
            Activity.Idle -> Unit
        }

    fun onCloseRequest() {
        if (state.value.activity is Activity.Ripping) {
            confirm(Confirmation(ConfirmationKind.CLOSE))
        } else {
            close()
        }
    }

    override fun onDismissConfirmation() = state.update { it.copy(confirmation = null) }

    override fun onConfirm() {
        val kind = state.value.confirmation?.kind ?: return
        onDismissConfirmation()
        when (kind) {
            ConfirmationKind.RENAME -> runExclusive(text(Res.string.working_rename)) { rename(state.value.plan()) }
            ConfirmationKind.RIP_UNSECURED -> runExclusive(text(Res.string.working_start)) { rip(state.value.pending()) }
            ConfirmationKind.CANCEL_RIP -> if (state.value.activity is Activity.Ripping) activeJob?.cancel()
            ConfirmationKind.CLOSE -> close()
        }
    }

    private fun confirm(confirmation: Confirmation) = state.update { it.copy(confirmation = confirmation) }

    private fun close() {
        viewModelScope.launch {
            activeJob?.cancel()
            activeJob?.join() // close only after the unfinished file has been removed
            eventChannel.send(UiEvent.CloseWindow)
        }
    }

    private suspend fun rename(plan: List<PlannedEpisode>) {
        val log =
            files.rename(
                plan.mapNotNull { item ->
                    (item.episode.source as? EpisodeSource.FromFile)?.let { Rename(it.path, item.destination) }
                },
            )
        saveSettings()
        state.update {
            it.copy(
                episodes = emptyList(),
                notice = Notice(plural(Res.plurals.renamed_title, plan.size), text(Res.string.renamed_text, log.name), Tone.SUCCESS),
            )
        }
    }

    private suspend fun rip(plan: List<PlannedEpisode>) {
        val source = state.value.discSource
        val jobs = plan.map { it to (it.episode.source as EpisodeSource.FromDisc).title }
        val totalBytes = jobs.sumOf { [_, title] -> title.sizeBytes }.coerceAtLeast(1)
        files.prepareTarget(plan.first().destination.parent, totalBytes)
        if (source.startsWith("disc:")) ripper.requireMakeMkvIdle()
        saveSettings()

        val keys = plan.map { it.episode.key }.toSet()
        state.update { current ->
            current.copy(
                followFirstEpisode = false, // the numbers of this disc are fixed from now on
                episodes = current.episodes.map { it.copy(status = if (it.key in keys) EpisodeStatus.Waiting else EpisodeStatus.Idle) },
            )
        }
        val failed = platform.keepingAwake { ripAll(source, jobs, totalBytes) }
        val saved = plan.size - failed.size
        state.update {
            it.copy(
                notice =
                    if (failed.isEmpty()) {
                        Notice(plural(Res.plurals.saved_title, saved), text(Res.string.saved_text, it.naming.targetFolder), Tone.SUCCESS)
                    } else {
                        Notice(
                            text(Res.string.saved_partly_title, saved, plan.size),
                            text(Res.string.saved_partly_text, failed.joinToString()),
                            Tone.ERROR,
                        )
                    },
            )
        }
    }

    private suspend fun ripAll(
        source: String,
        jobs: List<Pair<PlannedEpisode, DiscTitle>>,
        totalBytes: Long,
    ): List<String> {
        val started = TimeSource.Monotonic.markNow()
        val failed = mutableListOf<String>()
        var finishedBytes = 0L
        jobs.forEachIndexed { index, [item, title] ->
            fun setStatus(status: EpisodeStatus) =
                state.update { it.updateEpisode(item.episode.key) { episode -> episode.copy(status = status) } }

            fun report(progress: Float) {
                val total = ((finishedBytes + progress.toDouble() * title.sizeBytes) / totalBytes).toFloat()
                val minutesLeft =
                    if (total <
                        0.02f
                    ) {
                        null
                    } else {
                        (started.elapsedNow().inWholeSeconds * (1 - total) / total / 60).roundToInt().coerceAtLeast(1)
                    }
                state.update { it.copy(activity = Activity.Ripping(index + 1, jobs.size, total, minutesLeft)) }
                setStatus(EpisodeStatus.Ripping(progress))
            }
            report(0f)
            try {
                ripper.rip(source, title, item.destination, ::report)
                setStatus(EpisodeStatus.Done)
            } catch (e: RipperException) {
                failed += item.destination.name
                setStatus(EpisodeStatus.Failed(e.problem.toText()))
            } catch (e: IOException) {
                failed += item.destination.name
                setStatus(EpisodeStatus.Failed(Problem.FileAccess(e.message.orEmpty()).toText()))
            }
            finishedBytes += title.sizeBytes
        }
        return failed
    }

    private fun saveSettings() {
        val current = state.value
        val base = if (current.mode == Mode.RIP_DISC) current.targetPath?.parent ?: current.baseFolder else current.baseFolder
        state.update { it.copy(baseFolder = base) }
        settings.update {
            it.copy(
                baseFolder = base,
                pattern = current.naming.pattern,
                minMinutes =
                    current.minMinutes.toIntOrNull() ?: it.minMinutes,
            )
        }
    }

    // endregion

    /** Waits for the running operation, including the lookup in the target folder. For tests. */
    internal suspend fun awaitIdle(): UiState {
        activeJob?.join()
        folderJob?.join()
        return state.value.toUiState()
    }

    private fun whenIdle(action: () -> Unit) {
        if (state.value.activity == Activity.Idle) action()
    }

    /** At most one operation runs at a time; errors end up as a notice in the user interface. */
    private fun runExclusive(
        text: UiText,
        canCancel: Boolean = false,
        block: suspend () -> Unit,
    ) {
        if (state.value.activity != Activity.Idle) return
        state.update { it.copy(activity = Activity.Working(text, canCancel)) }
        activeJob =
            viewModelScope.launch {
                try {
                    block()
                } catch (e: CancellationException) {
                    if (canCancel) {
                        state.update {
                            it.copy(
                                notice = Notice(text(Res.string.cancelled_title), text(Res.string.cancelled_unchanged), Tone.WARNING),
                            )
                        }
                    } else {
                        state.update { current ->
                            current.copy(
                                notice = Notice(text(Res.string.cancelled_title), text(Res.string.cancelled_rip), Tone.WARNING),
                                episodes =
                                    current.episodes.map {
                                        val isDone = it.status == EpisodeStatus.Done
                                        if (isDone) it else it.copy(status = EpisodeStatus.Idle)
                                    },
                            )
                        }
                    }
                    throw e
                } catch (e: RipperException) {
                    showError(e.problem)
                } catch (e: IOException) {
                    showError(Problem.FileAccess(e.message.orEmpty()))
                } finally {
                    state.update { it.copy(activity = Activity.Idle) }
                    if (state.value.episodes.isNotEmpty()) refreshTargetFiles()
                }
            }
    }

    private fun showError(problem: Problem) =
        state.update {
            it.copy(notice = Notice(text(Res.string.error_title), problem.toText(), Tone.ERROR))
        }

    private companion object {
        fun idleNotice(mode: Mode) =
            when (mode) {
                Mode.RIP_DISC -> Notice(text(Res.string.idle_disc_title), text(Res.string.idle_disc_text))
                Mode.RENAME_FILES -> Notice(text(Res.string.idle_files_title), text(Res.string.idle_files_text))
            }

        fun noticeFor(
            disc: DiscContent,
            order: EpisodeOrder,
            titleCount: Int,
        ): Notice {
            val name = if (disc.name.isEmpty()) text(Res.string.disc_fallback_name) else UiText.Raw(disc.name)
            return when (order) {
                is EpisodeOrder.Secured -> {
                    Notice(
                        text(Res.string.secured_disc_title, name, plural(Res.plurals.episodes, order.episodes.size)),
                        text(Res.string.secured_disc_text, order.evidence),
                        Tone.SUCCESS,
                    )
                }

                is EpisodeOrder.Unsecured -> {
                    Notice(
                        text(Res.string.unsecured_title, name),
                        sentences(
                            order.reason.toText(),
                            text(
                                if (titleCount >
                                    0
                                ) {
                                    Res.string.unsecured_choose
                                } else {
                                    Res.string.unsecured_too_short
                                },
                            ),
                        ),
                        Tone.WARNING,
                    )
                }
            }
        }

        fun noticeFor(order: FileOrder) =
            Notice(
                text(Res.string.secured_files_title, plural(Res.plurals.episodes, order.episodes.size)),
                text(Res.string.secured_files_text, order.playAll.path.name, (order.episodes.minOf { it.similarity } * 100).roundToInt()),
                Tone.SUCCESS,
            )
    }
}
