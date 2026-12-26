package ripper

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import org.junit.jupiter.api.io.TempDir
import ripper.data.SettingsStore
import ripper.domain.Appearance
import ripper.domain.Language
import ripper.domain.Problem
import ripper.presentation.RipperActions
import ripper.presentation.toText
import ripper.ui.PreferencesMenu
import ripper.ui.ProvideLanguage
import ripper.ui.resolve
import java.lang.reflect.Proxy
import java.nio.file.Path
import kotlin.io.path.div
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PreferencesTest {
    @TempDir
    lateinit var temp: Path

    /** A message that is already on screen must change its language as well. */
    @Test
    fun `texts follow the selected language`() =
        runComposeUiTest {
            var language by mutableStateOf(Language.ENGLISH)
            val problems = listOf(Problem.FilesLengthMismatch(3, "a.mkv", 1279), Problem.EpisodesLeftOut(1))
            setContent { ProvideLanguage(language) { problems.forEach { Message(it) } } }
            val english =
                "3 episodes and the large file “a.mkv” differ in length (+1279 s). " +
                    "An episode is missing, or there are extras in the folder."
            onNodeWithText(english).assertExists()
            onNodeWithText("1 title is as long as an episode but does not appear in “Play all”.").assertExists()

            language = Language.GERMAN
            onNodeWithText(
                "3 Folgen und die große Datei „a.mkv“ sind unterschiedlich lang (+1279 s). " +
                    "Es fehlt eine Folge, oder Extras liegen mit im Ordner.",
            ).assertExists()
            onNodeWithText("1 Titel ist so lang wie eine Folge, kommt aber in „Alle abspielen“ nicht vor.").assertExists()

            language = Language.ENGLISH
            onNodeWithText(english).assertExists()
        }

    @Composable
    private fun Message(problem: Problem) = Text(problem.toText().resolve())

    @Test
    fun `menu reports the choice`() =
        runComposeUiTest {
            val calls = mutableListOf<String>()
            val ignoring =
                Proxy.newProxyInstance(
                    javaClass.classLoader,
                    arrayOf(RipperActions::class.java),
                ) { _, _, _ -> null } as RipperActions
            val actions =
                object : RipperActions by ignoring {
                    override fun onLanguageChange(language: Language) = calls.plusAssign("$language")

                    override fun onAppearanceChange(appearance: Appearance) = calls.plusAssign("$appearance")
                }
            setContent { ProvideLanguage(Language.GERMAN) { PreferencesMenu(Language.GERMAN, Appearance.SYSTEM, actions) } }
            onNodeWithContentDescription("Einstellungen").performClick()
            onNodeWithText("English").performClick()
            onNodeWithContentDescription("Einstellungen").performClick()
            onNodeWithText("Hell").performClick()
            assertEquals(listOf("ENGLISH", "LIGHT"), calls)
        }

    @Test
    fun `settings are remembered one by one`() {
        val file = temp / "folder" / "settings.properties"
        val store = SettingsStore(file, temp)
        assertEquals(null, store.load().language)
        store.update { it.copy(minMinutes = 7) }
        assertEquals(null, store.load().language) // still follows the system
        store.update { it.copy(language = Language.ENGLISH) }
        store.update { it.copy(appearance = Appearance.LIGHT) }
        val settings = SettingsStore(file, temp).load()
        assertEquals(
            listOf(7, Language.ENGLISH, Appearance.LIGHT, temp),
            listOf(settings.minMinutes, settings.language, settings.appearance, settings.baseFolder),
        )
    }
}
