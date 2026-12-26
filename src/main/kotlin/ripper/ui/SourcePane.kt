package ripper.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import ripper.domain.Drive
import ripper.presentation.Activity
import ripper.presentation.Mode
import ripper.presentation.RipperActions
import ripper.presentation.UiState
import ripper.resources.*

/** Left side: choose the source, look at the disc, get going. */
@Composable
fun SourcePane(
    state: UiState,
    actions: RipperActions,
    highlighted: String?,
    onPickFolder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        ModeSwitch(state.mode, !state.isBusy, actions::onModeChange)
        Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 20.dp), contentAlignment = Alignment.Center) {
            DiscView(state, highlighted, Modifier.widthIn(max = 380.dp))
        }
        when (state.mode) {
            Mode.RIP_DISC -> DiscSource(state, actions)
            Mode.RENAME_FILES -> FolderSource(state, actions, onPickFolder)
        }
        Spacer(Modifier.height(16.dp))
        MainAction(state, actions)
    }
}

@Composable
private fun ModeSwitch(
    mode: Mode,
    enabled: Boolean,
    onChange: (Mode) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(palette.well)
            .padding(4.dp),
    ) {
        listOf(Mode.RIP_DISC to Res.string.mode_rip, Mode.RENAME_FILES to Res.string.mode_rename).forEach { (item, label) ->
            val selected = item == mode
            Box(
                Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(if (selected) palette.raised else palette.well)
                    .selectable(selected, enabled, Role.Tab) { onChange(item) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(label),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) palette.text else palette.soft,
                )
            }
        }
    }
}

@Composable
private fun DiscSource(
    state: UiState,
    actions: RipperActions,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DrivePicker(state.drives, state.selectedDrive, !state.isBusy, actions::onDriveSelect, Modifier.weight(1f))
            SmallIconButton(Icons.Refresh, stringResource(Res.string.drive_refresh), actions::onRefreshDrives, !state.isBusy)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(stringResource(Res.string.min_length_before), style = MaterialTheme.typography.bodyMedium, color = palette.soft)
            PlainField(
                state.minMinutes,
                actions::onMinMinutesChange,
                stringResource(Res.string.min_length),
                Modifier.width(58.dp),
                !state.isBusy,
            )
            Text(stringResource(Res.string.min_length_after), style = MaterialTheme.typography.bodyMedium, color = palette.soft)
        }
    }
}

@Composable
private fun DrivePicker(
    drives: List<Drive>,
    selected: Int,
    enabled: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(FieldShape)
                .background(palette.well)
                .clickable(enabled, role = Role.DropdownList) { open = true }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                drives.getOrNull(selected)?.label() ?: stringResource(Res.string.drive_none),
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (drives.size > 1) Icon(Icons.Down, null, tint = palette.soft)
        }
        DropdownMenu(open && drives.isNotEmpty(), { open = false }) {
            drives.forEachIndexed { index, drive ->
                DropdownMenuItem({ Text(drive.label()) }, {
                    open = false
                    onSelect(index)
                })
            }
        }
    }
}

@Composable
private fun Drive.label() = "$device  ${discName.ifEmpty { stringResource(Res.string.drive_without_disc) }}".trim()

@Composable
private fun FolderSource(
    state: UiState,
    actions: RipperActions,
    onPick: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        FieldLabel(stringResource(Res.string.rip_folder))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PlainField(
                state.ripFolder,
                actions::onRipFolderChange,
                stringResource(Res.string.rip_folder),
                Modifier.weight(1f),
                !state.isBusy,
            )
            SmallIconButton(Icons.Folder, stringResource(Res.string.rip_folder_choose), onPick, !state.isBusy)
        }
    }
}

/** One main button that always offers the next step. */
@Composable
private fun MainAction(
    state: UiState,
    actions: RipperActions,
) {
    val load = stringResource(if (state.mode == Mode.RIP_DISC) Res.string.action_read_disc else Res.string.action_find_order)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        when (val activity = state.activity) {
            is Activity.Ripping -> {
                QuietButton(stringResource(Res.string.action_cancel_rip), actions::onCancel, Modifier.weight(1f))
            }

            is Activity.Working -> {
                if (activity.canCancel) {
                    QuietButton(stringResource(Res.string.action_cancel), actions::onCancel, Modifier.weight(1f))
                } else {
                    MainButton(stringResource(Res.string.action_wait), {}, Modifier.weight(1f), enabled = false)
                }
            }

            Activity.Idle -> {
                if (state.pendingCount == 0) {
                    MainButton(load, actions::onLoad, Modifier.weight(1f))
                } else {
                    QuietButton(stringResource(Res.string.action_read_again), actions::onLoad)
                    val start = if (state.mode == Mode.RIP_DISC) Res.plurals.action_rip else Res.plurals.action_rename
                    MainButton(pluralStringResource(start, state.pendingCount, state.pendingCount), actions::onStart, Modifier.weight(1f))
                }
            }
        }
    }
}
