package ripper

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import org.jetbrains.skia.EncodedImageFormat
import ripper.domain.Appearance
import ripper.domain.Drive
import ripper.domain.Language
import ripper.domain.Problem
import ripper.presentation.Activity
import ripper.presentation.Confirmation
import ripper.presentation.ConfirmationKind
import ripper.presentation.EpisodeStatus
import ripper.presentation.EpisodeUi
import ripper.presentation.Mode
import ripper.presentation.NamingForm
import ripper.presentation.Notice
import ripper.presentation.RipperActions
import ripper.presentation.Tone
import ripper.presentation.UiState
import ripper.presentation.UiText
import ripper.presentation.plural
import ripper.presentation.sentences
import ripper.presentation.text
import ripper.presentation.toText
import ripper.resources.*
import ripper.ui.ProvideLanguage
import ripper.ui.RipperContent
import ripper.ui.RipperTheme
import java.io.File
import java.lang.reflect.Proxy
import kotlin.test.Test

/** Renders the user interface in typical states to build/screens, in both languages and appearances. */
class ScreenshotTest {
    private val actions =
        Proxy.newProxyInstance(
            javaClass.classLoader,
            arrayOf(RipperActions::class.java),
        ) { _, _, _ -> null } as RipperActions
    private val empty =
        UiState(
            mode = Mode.RIP_DISC,
            drives = listOf(Drive("disc:0", "DRAGON BALL 1_1", "I:")),
            selectedDrive = 0,
            minMinutes = "10",
            ripFolder = "",
            naming = NamingForm(pattern = "<name>.S<ss>E<ee>"),
            exampleName = "Name.S01E01.mkv",
            namingError = null,
            episodes = emptyList(),
            orderSecured = false,
            missingEpisodes = emptyList(),
            notice = Notice(text(Res.string.idle_disc_title), text(Res.string.idle_disc_text)),
            activity = Activity.Idle,
            confirmation = null,
            language = Language.GERMAN,
            appearance = Appearance.DARK,
        )
    private val episodes =
        listOf(4, 2, 0, 5, 3, 1, 6, 7, 8, 9).mapIndexed { i, id ->
            EpisodeUi(
                key = "$id",
                number = i + 1,
                fileName = "Dragon Ball.S01E%02d.mkv".format(i + 1),
                source = text(Res.string.episode_source, id, "${if (i < 7) i + 1 else i + 2}"),
                durationSec = 1480,
                title = if (i == 0) "Das Geheimnis der Dragonballs" else "",
                selected = true,
                alreadyExists = false,
                status = EpisodeStatus.Idle,
            )
        }
    private val discName = UiText.Raw("Dragon Ball 1-1")
    private val loaded =
        empty.copy(
            naming = NamingForm("Dragon Ball", "1", "1", "G:\\Video\\Dragon Ball S01", "<name>.S<ss>E<ee>"),
            exampleName = "Dragon Ball.S01E01.mkv",
            episodes = episodes,
            orderSecured = true,
            notice =
                Notice(
                    text(Res.string.secured_disc_title, discName, plural(Res.plurals.episodes, 10)),
                    text(Res.string.secured_disc_text, "00001.mpls"),
                    Tone.SUCCESS,
                ),
        )
    private val states =
        mapOf(
            "empty" to empty,
            "reading" to empty.copy(activity = Activity.Working(text(Res.string.working_disc), canCancel = true)),
            "loaded" to loaded,
            "ripping" to
                loaded.copy(
                    activity = Activity.Ripping(4, 10, 0.36f, 23),
                    episodes =
                        episodes.mapIndexed { i, episode ->
                            episode.copy(
                                status =
                                    if (i < 3) {
                                        EpisodeStatus.Done
                                    } else if (i == 3) {
                                        EpisodeStatus.Ripping(0.6f)
                                    } else {
                                        EpisodeStatus.Waiting
                                    },
                            )
                        },
                ),
            "unsecured" to
                loaded.copy(
                    orderSecured = false,
                    missingEpisodes = listOf(29),
                    episodes =
                        episodes.mapIndexed { i, episode ->
                            if (i in listOf(2, 5, 8)) {
                                episode.copy(selected = false, number = null, fileName = null)
                            } else {
                                episode.copy(alreadyExists = i == 0)
                            }
                        },
                    notice =
                        Notice(
                            text(Res.string.unsecured_title, discName),
                            sentences(Problem.NoPlayAll.toText(), text(Res.string.unsecured_choose)),
                            Tone.WARNING,
                        ),
                ),
            "confirmation" to
                loaded.copy(
                    confirmation =
                        Confirmation(
                            ConfirmationKind.RENAME,
                            List(4) { UiText.Raw("title_t0$it.mkv") to "Dragon Ball.S01E0${it + 1}.mkv" },
                        ),
                ),
        )

    @Test
    fun `render typical states`() {
        val folder =
            File("build/screens").apply {
                deleteRecursively()
                mkdirs()
            }
        for (language in Language.entries) {
            for (appearance in listOf(Appearance.LIGHT, Appearance.DARK)) {
                for ((name, state) in states) {
                    val (width, height) = if (name == "unsecured") 1104 to 660 else 1264 to 780 // minimum and default window size
                    val image =
                        ImageComposeScene(width, height, Density(1f)) {
                            RipperTheme(appearance) {
                                ProvideLanguage(language) {
                                    RipperContent(
                                        state.copy(language = language, appearance = appearance),
                                        actions,
                                        SnackbarHostState(),
                                        {},
                                        {},
                                    )
                                }
                            }
                        }.use { scene ->
                            scene.render(0)
                            scene.render(16_000_000)
                            scene.render(900_000_000)
                        }
                    File(
                        folder,
                        "$name-${language.tag}-${appearance.name.lowercase()}.png",
                    ).writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
                }
            }
        }
    }
}
