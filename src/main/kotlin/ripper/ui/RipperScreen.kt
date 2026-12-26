package ripper.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import ripper.presentation.Confirmation
import ripper.presentation.ConfirmationKind
import ripper.presentation.RipperActions
import ripper.presentation.RipperViewModel
import ripper.presentation.UiEvent
import ripper.presentation.UiState
import ripper.presentation.UiText
import ripper.resources.*

typealias FolderPicker = suspend (title: String, start: String) -> String?

@Composable
fun RipperScreen(
    state: UiState,
    viewModel: RipperViewModel,
    pickFolder: FolderPicker,
    onClose: () -> Unit,
) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.Message -> launch { snackbar.showSnackbar(event.text.load()) }
                UiEvent.CloseWindow -> onClose()
            }
        }
    }

    fun pick(
        title: String,
        start: String,
        onPicked: (String) -> Unit,
    ) {
        focus.clearFocus() // otherwise an active field would not show the new folder
        scope.launch { pickFolder(title, start)?.let(onPicked) }
    }
    val pickRipsTitle = stringResource(Res.string.rip_folder)
    val pickTargetTitle = stringResource(Res.string.field_target)
    RipperContent(
        state,
        viewModel,
        snackbar,
        onPickRips = { pick(pickRipsTitle, state.ripFolder, viewModel::onRipFolderChange) },
        onPickTarget = { pick(pickTargetTitle, state.naming.targetFolder, viewModel::onTargetFolderChange) },
    )
}

/** Stateless, so the user interface can be rendered without a ViewModel. */
@Composable
fun RipperContent(
    state: UiState,
    actions: RipperActions,
    snackbar: SnackbarHostState,
    onPickRips: () -> Unit,
    onPickTarget: () -> Unit,
) {
    var highlighted by remember { mutableStateOf<String?>(null) }
    Surface(Modifier.fillMaxSize(), color = palette.ground, contentColor = palette.text) {
        Box {
            Row(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 26.dp), horizontalArrangement = Arrangement.spacedBy(44.dp)) {
                SourcePane(state, actions, highlighted, onPickRips, Modifier.width(372.dp).fillMaxHeight())
                EpisodePane(state, actions, { highlighted = it }, onPickTarget, Modifier.weight(1f).fillMaxHeight())
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(20.dp))
        }
        state.confirmation?.let { ConfirmationDialog(it, actions) }
    }
}

@Composable
private fun ConfirmationDialog(
    confirmation: Confirmation,
    actions: RipperActions,
) {
    val [title, text, action] =
        when (confirmation.kind) {
            ConfirmationKind.RENAME -> {
                Triple(
                    pluralStringResource(Res.plurals.confirm_rename_title, confirmation.changes.size, confirmation.changes.size),
                    Res.string.confirm_rename_text,
                    Res.string.confirm_rename_action,
                )
            }

            ConfirmationKind.RIP_UNSECURED -> {
                Triple(
                    stringResource(Res.string.confirm_unsecured_title),
                    Res.string.confirm_unsecured_text,
                    Res.string.confirm_unsecured_action,
                )
            }

            ConfirmationKind.CANCEL_RIP -> {
                Triple(stringResource(Res.string.confirm_cancel_title), Res.string.confirm_cancel_text, Res.string.confirm_cancel_action)
            }

            ConfirmationKind.CLOSE -> {
                Triple(stringResource(Res.string.confirm_close_title), Res.string.confirm_cancel_text, Res.string.confirm_close_action)
            }
        }
    AlertDialog(
        onDismissRequest = actions::onDismissConfirmation,
        confirmButton = { MainButton(stringResource(action), actions::onConfirm) },
        dismissButton = { QuietButton(stringResource(Res.string.action_back), actions::onDismissConfirmation) },
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
                if (confirmation.changes.isNotEmpty()) ChangeList(confirmation.changes)
            }
        },
        shape = RoundedCornerShape(18.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

@Composable
private fun ChangeList(changes: List<Pair<UiText, String>>) {
    Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        changes.forEach { [from, to] ->
            Column {
                Text(to, style = MaterialTheme.typography.bodyLarge, color = palette.text)
                Text(stringResource(Res.string.confirm_change_from, from.resolve()), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
