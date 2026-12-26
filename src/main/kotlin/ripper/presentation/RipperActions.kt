package ripper.presentation

import ripper.domain.Appearance
import ripper.domain.Language

/** All inputs of the user interface. Separates the composables from the ViewModel. */
interface RipperActions {
    fun onLanguageChange(language: Language)

    fun onAppearanceChange(appearance: Appearance)

    fun onModeChange(mode: Mode)

    fun onDriveSelect(index: Int)

    fun onRefreshDrives()

    fun onMinMinutesChange(value: String)

    fun onRipFolderChange(value: String)

    fun onLoad()

    fun onSeriesChange(value: String)

    fun onSeasonChange(value: String)

    fun onFirstEpisodeChange(value: String)

    fun onTargetFolderChange(value: String)

    fun onPatternChange(value: String)

    fun onToggle(key: String)

    fun onTitleChange(
        key: String,
        title: String,
    )

    fun onTitleEntered(key: String)

    fun onMove(
        key: String,
        step: Int,
    )

    fun onStart()

    fun onCancel()

    fun onConfirm()

    fun onDismissConfirmation()
}
