package ripper.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import ripper.domain.Language
import ripper.presentation.UiText
import java.util.Locale

/** Compose resources follow the default locale of the JVM, so switching it and rebuilding the content changes the language. */
@Composable
fun ProvideLanguage(
    language: Language,
    content: @Composable () -> Unit,
) {
    remember(language) { Locale.setDefault(Locale.forLanguageTag(language.tag)) }
    key(language) { content() }
}

@Composable
fun UiText.resolve(): String =
    when (this) {
        is UiText.Raw -> value
        is UiText.Resource -> stringResource(id, *args.map { if (it is UiText) it.resolve() else it }.toTypedArray()).trim()
        is UiText.Plural -> pluralStringResource(id, count, count)
        is UiText.Sentences -> parts.map { it.resolve() }.joinToString(" ")
    }

/** For places outside of a composition, such as event handlers. */
suspend fun UiText.load(): String =
    when (this) {
        is UiText.Raw -> value
        is UiText.Resource -> getString(id, *args.map { if (it is UiText) it.load() else it }.toTypedArray()).trim()
        is UiText.Plural -> getPluralString(id, count, count)
        is UiText.Sentences -> parts.map { it.load() }.joinToString(" ")
    }
