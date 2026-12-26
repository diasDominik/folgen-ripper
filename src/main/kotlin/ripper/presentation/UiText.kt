package ripper.presentation

import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource

/** Text that only becomes a string in the user interface, so it follows the selected language. */
sealed interface UiText {
    data class Raw(
        val value: String,
    ) : UiText

    /** [args] may contain further [UiText]s. */
    data class Resource(
        val id: StringResource,
        val args: List<Any>,
    ) : UiText

    data class Plural(
        val id: PluralStringResource,
        val count: Int,
    ) : UiText

    /** Several sentences in a row. */
    data class Sentences(
        val parts: List<UiText>,
    ) : UiText
}

fun text(
    id: StringResource,
    vararg args: Any,
): UiText = UiText.Resource(id, args.toList())

fun plural(
    id: PluralStringResource,
    count: Int,
): UiText = UiText.Plural(id, count)

fun sentences(vararg parts: UiText): UiText = UiText.Sentences(parts.toList())
