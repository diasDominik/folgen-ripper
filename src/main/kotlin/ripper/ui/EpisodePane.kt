package ripper.ui

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.defaultScrollbarStyle
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import ripper.domain.formatDuration
import ripper.presentation.Activity
import ripper.presentation.EpisodeStatus
import ripper.presentation.EpisodeUi
import ripper.presentation.Mode
import ripper.presentation.NamingForm
import ripper.presentation.Notice
import ripper.presentation.RipperActions
import ripper.presentation.Tone
import ripper.presentation.UiState
import ripper.presentation.UiText
import ripper.presentation.text
import ripper.resources.*
import kotlin.math.roundToInt

/** Right side: what was found, how it should be named, and the episodes themselves. */
@Composable
fun EpisodePane(
    state: UiState,
    actions: RipperActions,
    onHighlight: (String?) -> Unit,
    onPickTarget: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            NoticeText(state.currentNotice(), Modifier.weight(1f))
            PreferencesMenu(state.language, state.appearance, actions)
        }
        NamingFields(state, actions, onPickTarget, Modifier.padding(top = 24.dp, bottom = 14.dp))
        if (state.missingEpisodes.isNotEmpty() && state.episodes.isNotEmpty()) {
            Text(
                stringResource(Res.string.missing_episodes, state.missingEpisodes.joinToString { "E%02d".format(it) }),
                Modifier.padding(bottom = 10.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.warning,
            )
        }
        EpisodeList(state, actions, onHighlight, Modifier.weight(1f))
    }
}

/** During longer operations this says what is happening, otherwise it shows the latest result. */
private fun UiState.currentNotice(): Notice =
    when (val activity = activity) {
        is Activity.Ripping -> {
            Notice(text(Res.string.ripping_title, activity.current, activity.count), text(Res.string.ripping_text))
        }

        is Activity.Working -> {
            if (activity.canCancel) {
                val readsDisc = mode == Mode.RIP_DISC
                Notice(activity.text, if (readsDisc) text(Res.string.working_disc_hint) else UiText.Raw(""))
            } else {
                notice
            }
        }

        Activity.Idle -> {
            notice
        }
    }

@Composable
private fun NoticeText(
    notice: Notice,
    modifier: Modifier,
) {
    val color =
        when (notice.tone) {
            Tone.NEUTRAL -> palette.text
            Tone.SUCCESS -> palette.success
            Tone.WARNING -> palette.warning
            Tone.ERROR -> palette.error
        }
    Column(modifier) {
        Text(notice.title.resolve(), style = MaterialTheme.typography.headlineMedium, color = color)
        Text(
            notice.text.resolve(),
            Modifier.padding(top = 5.dp).widthIn(max = 640.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = palette.soft,
        )
    }
}

@Composable
private fun NamingFields(
    state: UiState,
    actions: RipperActions,
    onPickTarget: () -> Unit,
    modifier: Modifier,
) {
    val form: NamingForm = state.naming
    val enabled = !state.isBusy
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            LabeledField(stringResource(Res.string.field_series), form.series, actions::onSeriesChange, Modifier.weight(1f), enabled)
            LabeledField(stringResource(Res.string.field_season), form.season, actions::onSeasonChange, Modifier.width(84.dp), enabled)
            LabeledField(
                stringResource(Res.string.field_first_episode),
                form.firstEpisode,
                actions::onFirstEpisodeChange,
                Modifier.width(136.dp),
                enabled,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
                LabeledField(
                    stringResource(Res.string.field_target),
                    form.targetFolder,
                    actions::onTargetFolderChange,
                    Modifier.weight(1f),
                    enabled,
                )
                SmallIconButton(Icons.Folder, stringResource(Res.string.target_folder_choose), onPickTarget, enabled)
            }
            Column(Modifier.weight(1f)) {
                LabeledField(
                    stringResource(Res.string.field_file_name),
                    form.pattern,
                    actions::onPatternChange,
                    Modifier.fillMaxWidth(),
                    enabled,
                )
            }
        }
        PatternHelp(state)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PatternHelp(state: UiState) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        val error = state.namingError
        Text(
            error?.resolve() ?: stringResource(Res.string.example_name, state.exampleName.orEmpty()),
            style = MaterialTheme.typography.bodyMedium,
            color = if (error == null) palette.text else palette.error,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            PLACEHOLDERS.forEach { placeholder ->
                Text(stringResource(placeholder), style = MaterialTheme.typography.bodySmall, color = palette.soft)
            }
        }
    }
}

private val PLACEHOLDERS =
    listOf(
        Res.string.placeholder_name,
        Res.string.placeholder_season_padded,
        Res.string.placeholder_season,
        Res.string.placeholder_episode_padded,
        Res.string.placeholder_episode_padded_3,
        Res.string.placeholder_title,
        Res.string.placeholder_disc,
    )

@Composable
private fun EpisodeList(
    state: UiState,
    actions: RipperActions,
    onHighlight: (String?) -> Unit,
    modifier: Modifier,
) {
    val list = rememberLazyListState()
    val active = state.episodes.indexOfFirst { it.status is EpisodeStatus.Ripping }
    LaunchedEffect(active) { if (active >= 0) list.animateScrollToItem((active - 1).coerceAtLeast(0)) }
    Box(modifier.fillMaxWidth()) {
        LazyColumn(Modifier.fillMaxSize().padding(end = 12.dp), list) {
            items(state.episodes, key = EpisodeUi::key) { EpisodeRow(it, state, actions, onHighlight, Modifier.animateItem()) }
        }
        VerticalScrollbar(
            rememberScrollbarAdapter(list),
            Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
            style = defaultScrollbarStyle().copy(unhoverColor = palette.raised, hoverColor = palette.episode),
        )
    }
}

@Composable
private fun EpisodeRow(
    episode: EpisodeUi,
    state: UiState,
    actions: RipperActions,
    onHighlight: (String?) -> Unit,
    modifier: Modifier,
) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    LaunchedEffect(hovered) { onHighlight(if (hovered) episode.key else null) }
    val source = episode.source.resolve()
    val selectLabel = stringResource(Res.string.episode_select, source)
    val dimmed = !episode.isPending && episode.status == EpisodeStatus.Idle
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (hovered) palette.raised else Color.Transparent)
            .hoverable(interactions)
            .padding(end = 12.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (state.mode == Mode.RIP_DISC) {
            Checkbox(
                episode.selected,
                { actions.onToggle(episode.key) },
                Modifier.semantics { contentDescription = selectLabel },
                enabled = !state.isBusy,
                colors =
                    CheckboxDefaults.colors(
                        uncheckedColor = palette.soft,
                        disabledCheckedColor = palette.episode,
                        checkmarkColor = palette.onLaser,
                    ),
            )
        }
        Text(
            episode.number?.toString().orEmpty(),
            Modifier.width(44.dp).padding(end = 14.dp),
            textAlign = TextAlign.End,
            maxLines = 1,
            style = MaterialTheme.typography.titleLarge,
            color = if (dimmed) palette.soft else palette.text,
        )
        Column(Modifier.weight(1.5f)) {
            Text(
                episode.fileName
                    ?: stringResource(if (episode.selected) Res.string.episode_name_incomplete else Res.string.episode_not_selected),
                style = MaterialTheme.typography.bodyLarge,
                color = if (dimmed) palette.soft else palette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "$source, ${formatDuration(episode.durationSec)}",
                style = MaterialTheme.typography.bodySmall,
                color = palette.soft,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        PlainField(
            episode.title,
            {
                actions.onTitleChange(episode.key, it)
            },
            stringResource(Res.string.episode_title_of, source),
            Modifier.weight(1f).padding(horizontal = 12.dp),
            enabled = !state.isBusy,
            placeholder = stringResource(Res.string.episode_title),
            background = if (hovered) palette.well else Color.Transparent,
            onFocusLost = { actions.onTitleEntered(episode.key) },
        )
        StatusText(episode, state.mode)
        if (!state.orderSecured) {
            SmallIconButton(Icons.Up, stringResource(Res.string.episode_move_up), { actions.onMove(episode.key, -1) }, !state.isBusy)
            SmallIconButton(Icons.Down, stringResource(Res.string.episode_move_down), { actions.onMove(episode.key, 1) }, !state.isBusy)
        }
    }
}

@Composable
private fun StatusText(
    episode: EpisodeUi,
    mode: Mode,
) {
    val [text, color] =
        when (val status = episode.status) {
            EpisodeStatus.Done -> {
                stringResource(Res.string.status_saved) to palette.laser
            }

            EpisodeStatus.Waiting -> {
                stringResource(Res.string.status_waiting) to palette.soft
            }

            is EpisodeStatus.Ripping -> {
                "${(status.progress * 100).roundToInt()} %" to palette.laser
            }

            is EpisodeStatus.Failed -> {
                status.reason.resolve() to palette.error
            }

            EpisodeStatus.Idle -> {
                when {
                    !episode.alreadyExists -> "" to palette.soft
                    mode == Mode.RIP_DISC -> stringResource(Res.string.status_exists) to palette.soft
                    else -> stringResource(Res.string.status_number_taken) to palette.warning
                }
            }
        }
    Text(
        text,
        Modifier.widthIn(min = 84.dp, max = 210.dp),
        textAlign = TextAlign.End,
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
    )
}
