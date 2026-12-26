package ripper.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import ripper.domain.Appearance
import ripper.domain.Language
import ripper.presentation.RipperActions
import ripper.resources.*

/** Language and appearance, available at any time, even while ripping. */
@Composable
fun PreferencesMenu(
    language: Language,
    appearance: Appearance,
    actions: RipperActions,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        SmallIconButton(Icons.Settings, stringResource(Res.string.settings), { open = true })
        DropdownMenu(open, { open = false }, Modifier.widthIn(min = 210.dp)) {
            SectionLabel(stringResource(Res.string.language))
            Language.entries.forEach {
                Choice(it.nativeName, it == language) {
                    open = false
                    actions.onLanguageChange(it)
                }
            }
            SectionLabel(stringResource(Res.string.appearance))
            APPEARANCES.forEach { [item, label] ->
                Choice(stringResource(label), item == appearance) {
                    open = false
                    actions.onAppearanceChange(item)
                }
            }
        }
    }
}

private val APPEARANCES =
    listOf(
        Appearance.SYSTEM to Res.string.appearance_system,
        Appearance.LIGHT to Res.string.appearance_light,
        Appearance.DARK to Res.string.appearance_dark,
    )

@Composable
private fun SectionLabel(text: String) =
    Text(
        text,
        Modifier.padding(start = 12.dp, top = 10.dp, bottom = 2.dp),
        style = MaterialTheme.typography.bodySmall,
        color = palette.soft,
    )

@Composable
private fun Choice(
    label: String,
    chosen: Boolean,
    onClick: () -> Unit,
) = DropdownMenuItem(
    text = { Text(label, style = MaterialTheme.typography.bodyLarge) },
    onClick = onClick,
    modifier = Modifier.semantics { selected = chosen },
    trailingIcon = { if (chosen) Icon(Icons.Check, null, tint = palette.laser) },
)
