package ripper.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

object Icons {
    val Folder = icon("M3 7a2 2 0 0 1 2-2h4l2 2.500h8a2 2 0 0 1 2 2V17a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z")
    val Refresh = icon("M20 12a8 8 0 1 1-2.500-5.800M20 4v5h-5")
    val Settings =
        icon(
            "M4 7h8M20 7h-2M4 17h2M20 17h-8M15 4.500a2.500 2.500 0 1 0 0 5a2.500 2.500 0 1 0 0-5M9 14.500a2.500 2.500 0 1 0 0 5a2.500 2.500 0 1 0 0-5",
        )
    val Check = icon("M5 12.500l4.500 4.500L19 7.500")
    val Up = icon("M6 15l6-6 6 6")
    val Down = icon("M6 9l6 6 6-6")

    private fun icon(path: String) =
        ImageVector
            .Builder(defaultWidth = 20.dp, defaultHeight = 20.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                addPathNodes(path),
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ).build()
}

val FieldShape = RoundedCornerShape(8.dp)

/**
 * Text field with its own buffer, so the cursor does not jump while the state catches up with typing.
 * [onValueChange] only reports what the user types, never a value set from outside.
 */
@Composable
fun PlainField(
    value: String,
    onValueChange: (String) -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    placeholder: String = "",
    background: Color = palette.well,
    onFocusLost: () -> Unit = {},
) {
    val field = rememberTextFieldState(value)
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    SyncText(field, value, focused, onValueChange)

    var hadFocus by remember { mutableStateOf(false) }
    LaunchedEffect(focused) {
        if (hadFocus && !focused) onFocusLost()
        hadFocus = focused
    }
    BasicTextField(
        state = field,
        modifier = modifier.height(38.dp).semantics { contentDescription = description },
        enabled = enabled,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = if (enabled) palette.text else palette.soft),
        lineLimits = TextFieldLineLimits.SingleLine,
        interactionSource = interactions,
        cursorBrush = SolidColor(palette.laser),
        decorator = { innerField ->
            Box(
                Modifier
                    .clip(
                        FieldShape,
                    ).background(
                        background,
                    ).border(1.5.dp, if (focused) palette.laser else Color.Transparent, FieldShape)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (field.text.isEmpty()) {
                    Text(
                        placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.soft.copy(alpha = 0.75f),
                        maxLines = 1,
                    )
                }
                innerField()
            }
        },
    )
}

@Composable
private fun SyncText(
    field: TextFieldState,
    value: String,
    focused: Boolean,
    onValueChange: (String) -> Unit,
) {
    val report by rememberUpdatedState(onValueChange)
    var synced by remember { mutableStateOf(value) } // last text known to both sides
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.collect { text ->
            if (text != synced) {
                synced = text
                report(text)
            }
        }
    }
    LaunchedEffect(value, focused) {
        val text = field.text.toString()
        if (!focused && text == synced && text != value) {
            synced = value
            field.setTextAndPlaceCursorAtEnd(value)
        }
    }
}

@Composable
fun LabeledField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Column(modifier) {
        FieldLabel(label)
        PlainField(value, onValueChange, label, Modifier.fillMaxWidth(), enabled)
    }
}

@Composable
fun FieldLabel(text: String) = Text(text, Modifier.padding(bottom = 5.dp), style = MaterialTheme.typography.bodySmall, color = palette.soft)

@Composable
fun MainButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) = Button(
    onClick,
    modifier.height(48.dp),
    enabled,
    shape = CircleShape,
    colors = ButtonDefaults.buttonColors(disabledContainerColor = palette.raised, disabledContentColor = palette.soft),
) { Text(text, style = MaterialTheme.typography.labelLarge) }

@Composable
fun QuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) = OutlinedButton(
    onClick,
    modifier.height(48.dp),
    enabled,
    shape = CircleShape,
    border = BorderStroke(1.5.dp, palette.episode),
    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.text, disabledContentColor = palette.soft.copy(alpha = 0.6f)),
    contentPadding = PaddingValues(horizontal = 20.dp),
) { Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1) }

@Composable
fun SmallIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) = IconButton(
    onClick,
    Modifier.size(38.dp),
    enabled,
    colors = IconButtonDefaults.iconButtonColors(contentColor = palette.text, disabledContentColor = palette.soft.copy(alpha = 0.4f)),
) { Icon(icon, description) }
