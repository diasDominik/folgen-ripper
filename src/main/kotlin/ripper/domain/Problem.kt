package ripper.domain

/** Everything that can go wrong or is still missing. Carries facts only; the user interface turns them into text. */
sealed interface Problem {
    // Order on the disc
    data object NoPlayAll : Problem

    data object ContradictingPlaylists : Problem

    data object EpisodeRepeated : Problem

    data object TitlesOverlap : Problem

    data class LengthMismatch(
        val differenceSec: Int,
    ) : Problem

    data class EpisodesLeftOut(
        val count: Int,
    ) : Problem

    // Order of finished rips
    data object TooFewFiles : Problem

    data class FilesLengthMismatch(
        val episodeCount: Int,
        val playAll: String,
        val differenceSec: Int,
    ) : Problem

    data object NoVideoData : Problem

    data class AmbiguousPosition(
        val position: Int,
        val startSec: Double,
    ) : Problem

    data class UnreadableFile(
        val name: String,
    ) : Problem

    // User input
    data class UnknownPlaceholder(
        val token: String,
    ) : Problem

    data object EpisodeNumberMissing : Problem

    data object IllegalCharacters : Problem

    data object SeasonInvalid : Problem

    data object FirstEpisodeInvalid : Problem

    data object SeriesMissing : Problem

    data object TargetMissing : Problem

    data object MinLengthInvalid : Problem

    data object RipFolderMissing : Problem

    data object NothingToDo : Problem

    // Drive and MakeMKV
    data object NoDrive : Problem

    data class ProgramMissing(
        val name: String,
    ) : Problem

    data object DriveNotResponding : Problem

    data class NoTitles(
        val details: String,
    ) : Problem

    data object MakeMkvBusy : Problem

    data class NotSaved(
        val details: String,
    ) : Problem

    data class WrongLength(
        val actualSec: Double,
        val expectedSec: Int,
        val folder: String,
    ) : Problem

    // Files
    data class LocationMissing(
        val folder: String,
    ) : Problem

    data class FolderNotCreated(
        val details: String,
    ) : Problem

    data class NotEnoughSpace(
        val neededGigabytes: Int,
    ) : Problem

    data object NamesAlreadyCorrect : Problem

    data class NamesTaken(
        val names: List<String>,
    ) : Problem

    data object DifferentDrives : Problem

    data class RenameFailed(
        val details: String,
    ) : Problem

    data class FileAccess(
        val details: String,
    ) : Problem
}

class RipperException(
    val problem: Problem,
) : Exception(problem.toString())
