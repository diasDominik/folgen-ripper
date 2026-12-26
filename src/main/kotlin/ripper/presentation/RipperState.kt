package ripper.presentation

import ripper.domain.Appearance
import ripper.domain.DiscTitle
import ripper.domain.Drive
import ripper.domain.EpisodeInfo
import ripper.domain.FileNamePattern
import ripper.domain.Language
import ripper.domain.Problem
import ripper.domain.RipperException
import ripper.domain.SeriesGuess
import ripper.domain.cleanFileNamePart
import ripper.resources.Res
import ripper.resources.episode_source
import java.nio.file.InvalidPathException
import java.nio.file.Path
import kotlin.io.path.Path

/** Where an episode comes from: the disc or a finished rip. */
sealed interface EpisodeSource {
    val label: UiText

    data class FromDisc(
        val title: DiscTitle,
    ) : EpisodeSource {
        override val label get() = text(Res.string.episode_source, title.id, title.segmentMap)
    }

    data class FromFile(
        val path: Path,
    ) : EpisodeSource {
        override val label get() = UiText.Raw("${path.fileName}")
    }
}

data class Episode(
    val key: String,
    val source: EpisodeSource,
    val durationSec: Int,
    val selected: Boolean,
    val title: String = "",
    val status: EpisodeStatus = EpisodeStatus.Idle,
)

data class PlannedEpisode(
    val episode: Episode,
    val number: Int,
    val destination: Path,
)

/** Complete state of the ViewModel. Changes are pure functions and therefore easy to test. */
data class RipperState(
    val baseFolder: Path,
    val naming: NamingForm,
    val minMinutes: String,
    val notice: Notice,
    val mode: Mode = Mode.RIP_DISC,
    val drives: List<Drive> = emptyList(),
    val selectedDrive: Int = 0,
    val ripFolder: String = "",
    val episodes: List<Episode> = emptyList(),
    val orderSecured: Boolean = false,
    val discName: String = "",
    val discSource: String = "",
    val lastGuess: SeriesGuess? = null,
    val filesInTarget: List<String> = emptyList(),
    val followTarget: Boolean = false,
    val followFirstEpisode: Boolean = false,
    val activity: Activity = Activity.Idle,
    val confirmation: Confirmation? = null,
    val language: Language = Language.system,
    val appearance: Appearance = Appearance.SYSTEM,
) {
    private val season get() = naming.season.trim().toIntOrNull()
    private val firstEpisode get() = naming.firstEpisode.trim().toIntOrNull()

    val targetPath: Path?
        get() =
            naming.targetFolder
                .trim()
                .trim('"')
                .takeIf(String::isNotEmpty)
                ?.let {
                    try {
                        Path(it)
                    } catch (_: InvalidPathException) {
                        null
                    }
                }

    private val existingNumbers: Set<Int>
        get() {
            val season = season ?: return emptySet()
            val ownSources =
                episodes
                    .mapNotNull { (it.source as? EpisodeSource.FromFile)?.path }
                    .filter { it.parent == targetPath }
                    .map { "${it.fileName}" }
                    .toSet()
            val pattern = patternOrNull() ?: FileNamePattern.parse(FileNamePattern.DEFAULT)
            return pattern.existingNumbers(filesInTarget - ownSources, naming.series, season)
        }

    /** Suggests a target folder as long as the user has not chosen one. */
    fun withSuggestedTarget(): RipperState =
        if (!followTarget) {
            this
        } else {
            val series = cleanFileNamePart(naming.series).ifEmpty { SERIES_PLACEHOLDER }
            copy(naming = naming.copy(targetFolder = "${baseFolder.resolve("$series S%02d".format(season ?: 0))}"))
        }

    fun withFilesInTarget(files: List<String>): RipperState = copy(filesInTarget = files).withSuggestedFirstEpisode()

    fun withSuggestedFirstEpisode(): RipperState =
        if (followFirstEpisode) copy(naming = naming.copy(firstEpisode = "${(existingNumbers.maxOrNull() ?: 0) + 1}")) else this

    fun updateEpisode(
        key: String,
        change: (Episode) -> Episode,
    ): RipperState = copy(episodes = episodes.map { if (it.key == key) change(it) else it })

    /** Which episode gets which name. @throws RipperException if an entry is missing. */
    fun plan(): List<PlannedEpisode> {
        val season = season?.takeIf { it >= 0 } ?: throw RipperException(Problem.SeasonInvalid)
        val first = firstEpisode?.takeIf { it >= 0 } ?: throw RipperException(Problem.FirstEpisodeInvalid)
        val pattern = FileNamePattern.parse(naming.pattern)
        if (naming.series.isBlank() && "<name>" in naming.pattern.lowercase()) throw RipperException(Problem.SeriesMissing)
        val target = targetPath ?: throw RipperException(Problem.TargetMissing)
        // Secured: deselected episodes keep their number too. Otherwise only the selection counts.
        return episodes.filter { it.selected || orderSecured }.mapIndexed { index, episode ->
            val number = first + index
            val name = pattern.fileName(EpisodeInfo(naming.series, season, number, episode.title, discName))
            PlannedEpisode(episode, number, target.resolve(name))
        }
    }

    /** Selected episodes that do not exist yet. */
    fun pending(): List<PlannedEpisode> {
        val existing = existingNumbers
        return plan().filter { it.episode.selected && it.number !in existing }
    }

    fun toUiState(): UiState {
        val plan = runCatching { plan() }
        val planned = plan.getOrDefault(emptyList()).associateBy { it.episode.key }
        val existing = if (episodes.isEmpty()) emptySet() else existingNumbers
        val known = existing + planned.values.map(PlannedEpisode::number)
        return UiState(
            mode = mode,
            drives = drives,
            selectedDrive = selectedDrive,
            minMinutes = minMinutes,
            ripFolder = ripFolder,
            naming = naming,
            exampleName = exampleName(),
            namingError = namingProblem(plan)?.toText(),
            episodes =
                episodes.map { episode ->
                    val target = planned[episode.key]
                    EpisodeUi(
                        episode.key,
                        target?.number,
                        target?.destination?.fileName?.toString(),
                        episode.source.label,
                        episode.durationSec,
                        episode.title,
                        episode.selected,
                        target != null && target.number in existing,
                        episode.status,
                    )
                },
            orderSecured = orderSecured,
            missingEpisodes = if (mode == Mode.RIP_DISC) gapsIn(existing, known) else emptyList(),
            notice = notice,
            activity = activity,
            confirmation = confirmation,
            language = language,
            appearance = appearance,
        )
    }

    private fun gapsIn(
        existing: Set<Int>,
        known: Set<Int>,
    ): List<Int> = (1 until (existing.maxOrNull() ?: 1)).filter { it !in known }

    /** Before anything is loaded, only the pattern can be wrong. */
    private fun namingProblem(plan: Result<List<PlannedEpisode>>): Problem? {
        val error =
            runCatching { FileNamePattern.parse(naming.pattern) }.exceptionOrNull()
                ?: plan.exceptionOrNull().takeIf { episodes.isNotEmpty() }
        return (error as? RipperException)?.problem
    }

    private fun patternOrNull(): FileNamePattern? = runCatching { FileNamePattern.parse(naming.pattern) }.getOrNull()

    private fun exampleName(): String? =
        patternOrNull()?.fileName(
            EpisodeInfo(
                naming.series.ifBlank {
                    SERIES_PLACEHOLDER
                },
                season ?: 1,
                firstEpisode ?: 1,
                TITLE_PLACEHOLDER.getValue(language),
                discName.ifEmpty { "Disc" },
            ),
        )

    private companion object {
        /** Reads the same in both languages. */
        const val SERIES_PLACEHOLDER = "Name"
        val TITLE_PLACEHOLDER = mapOf(Language.GERMAN to "Titel", Language.ENGLISH to "Title")
    }
}
