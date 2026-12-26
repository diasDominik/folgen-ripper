package ripper.presentation

import ripper.domain.Problem
import ripper.domain.formatDuration
import ripper.resources.*

fun Problem.toText(): UiText =
    when (this) {
        Problem.NoPlayAll -> {
            text(Res.string.problem_no_play_all)
        }

        Problem.ContradictingPlaylists -> {
            text(Res.string.problem_contradicting_playlists)
        }

        Problem.EpisodeRepeated -> {
            text(Res.string.problem_episode_repeated)
        }

        Problem.TitlesOverlap -> {
            text(Res.string.problem_titles_overlap)
        }

        is Problem.LengthMismatch -> {
            text(Res.string.problem_length_mismatch, signed(differenceSec))
        }

        is Problem.EpisodesLeftOut -> {
            plural(Res.plurals.problem_episodes_left_out, count)
        }

        Problem.TooFewFiles -> {
            text(Res.string.problem_too_few_files)
        }

        is Problem.FilesLengthMismatch -> {
            text(Res.string.problem_files_length_mismatch, plural(Res.plurals.episodes, episodeCount), playAll, signed(differenceSec))
        }

        Problem.NoVideoData -> {
            text(Res.string.problem_no_video_data)
        }

        is Problem.AmbiguousPosition -> {
            text(Res.string.problem_ambiguous_position, position, formatDuration(startSec))
        }

        is Problem.UnreadableFile -> {
            text(Res.string.problem_unreadable_file, name)
        }

        is Problem.UnknownPlaceholder -> {
            text(Res.string.problem_unknown_placeholder, token)
        }

        Problem.EpisodeNumberMissing -> {
            text(Res.string.problem_episode_number_missing)
        }

        Problem.IllegalCharacters -> {
            text(Res.string.problem_illegal_characters)
        }

        Problem.SeasonInvalid -> {
            text(Res.string.problem_season_invalid)
        }

        Problem.FirstEpisodeInvalid -> {
            text(Res.string.problem_first_episode_invalid)
        }

        Problem.SeriesMissing -> {
            text(Res.string.problem_series_missing)
        }

        Problem.TargetMissing -> {
            text(Res.string.problem_target_missing)
        }

        Problem.MinLengthInvalid -> {
            text(Res.string.problem_min_length_invalid)
        }

        Problem.RipFolderMissing -> {
            text(Res.string.problem_rip_folder_missing)
        }

        Problem.NothingToDo -> {
            text(Res.string.problem_nothing_to_do)
        }

        Problem.NoDrive -> {
            text(Res.string.no_drive_text)
        }

        is Problem.ProgramMissing -> {
            text(Res.string.problem_program_missing, name)
        }

        Problem.DriveNotResponding -> {
            text(Res.string.problem_drive_not_responding)
        }

        is Problem.NoTitles -> {
            text(Res.string.problem_no_titles, details)
        }

        Problem.MakeMkvBusy -> {
            text(Res.string.problem_makemkv_busy)
        }

        is Problem.NotSaved -> {
            text(Res.string.problem_not_saved, details)
        }

        is Problem.WrongLength -> {
            text(Res.string.problem_wrong_length, formatDuration(actualSec), formatDuration(expectedSec), folder)
        }

        is Problem.LocationMissing -> {
            text(Res.string.problem_location_missing, folder)
        }

        is Problem.FolderNotCreated -> {
            text(Res.string.problem_folder_not_created, details)
        }

        is Problem.NotEnoughSpace -> {
            text(Res.string.problem_not_enough_space, neededGigabytes)
        }

        Problem.NamesAlreadyCorrect -> {
            text(Res.string.problem_names_already_correct)
        }

        is Problem.NamesTaken -> {
            text(Res.string.problem_names_taken, names.joinToString())
        }

        Problem.DifferentDrives -> {
            text(Res.string.problem_different_drives)
        }

        is Problem.RenameFailed -> {
            text(Res.string.problem_rename_failed, details)
        }

        is Problem.FileAccess -> {
            text(Res.string.problem_file_access, details)
        }
    }

private fun signed(seconds: Int) = "%+d".format(seconds)
