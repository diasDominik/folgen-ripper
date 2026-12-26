package ripper.presentation

import ripper.domain.Appearance
import ripper.domain.Drive
import ripper.domain.Language

enum class Mode { RIP_DISC, RENAME_FILES }

enum class Tone { NEUTRAL, SUCCESS, WARNING, ERROR }

data class Notice(
    val title: UiText,
    val text: UiText,
    val tone: Tone = Tone.NEUTRAL,
)

sealed interface Activity {
    data object Idle : Activity

    data class Working(
        val text: UiText,
        val canCancel: Boolean = false,
    ) : Activity

    data class Ripping(
        val current: Int,
        val count: Int,
        val progress: Float,
        val minutesLeft: Int?,
    ) : Activity
}

sealed interface EpisodeStatus {
    data object Idle : EpisodeStatus

    data object Waiting : EpisodeStatus

    data class Ripping(
        val progress: Float,
    ) : EpisodeStatus

    data object Done : EpisodeStatus

    data class Failed(
        val reason: UiText,
    ) : EpisodeStatus
}

data class EpisodeUi(
    val key: String,
    val number: Int?,
    val fileName: String?,
    val source: UiText,
    val durationSec: Int,
    val title: String,
    val selected: Boolean,
    val alreadyExists: Boolean,
    val status: EpisodeStatus,
) {
    val isPending get() = selected && !alreadyExists && status != EpisodeStatus.Done
}

/** Number fields stay text so that intermediate states are allowed while typing. */
data class NamingForm(
    val series: String = "",
    val season: String = "1",
    val firstEpisode: String = "1",
    val targetFolder: String = "",
    val pattern: String,
)

enum class ConfirmationKind { RENAME, RIP_UNSECURED, CANCEL_RIP, CLOSE }

data class Confirmation(
    val kind: ConfirmationKind,
    /** Old and new file names. */
    val changes: List<Pair<UiText, String>> = emptyList(),
)

data class UiState(
    val mode: Mode,
    val drives: List<Drive>,
    val selectedDrive: Int,
    val minMinutes: String,
    val ripFolder: String,
    val naming: NamingForm,
    val exampleName: String?,
    val namingError: UiText?,
    val episodes: List<EpisodeUi>,
    val orderSecured: Boolean,
    val missingEpisodes: List<Int>,
    val notice: Notice,
    val activity: Activity,
    val confirmation: Confirmation?,
    val language: Language,
    val appearance: Appearance,
) {
    val isBusy get() = activity != Activity.Idle
    val pendingCount get() = episodes.count(EpisodeUi::isPending)
}

/** One-off events that are not state. */
sealed interface UiEvent {
    data class Message(
        val text: UiText,
    ) : UiEvent

    data object CloseWindow : UiEvent
}
