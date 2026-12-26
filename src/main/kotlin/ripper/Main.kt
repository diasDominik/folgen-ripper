package ripper

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sun.jna.Function
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.openDirectoryPicker
import ripper.data.CommandLine
import ripper.data.DiscRipper
import ripper.data.EpisodeFiles
import ripper.data.FfprobeInspector
import ripper.data.Os
import ripper.data.Platform
import ripper.data.PlaylistReader
import ripper.data.SettingsStore
import ripper.domain.Drive
import ripper.domain.FileOrderMatcher
import ripper.presentation.RipperViewModel
import ripper.ui.DarkPalette
import ripper.ui.Palette
import ripper.ui.ProvideLanguage
import ripper.ui.RipperScreen
import ripper.ui.RipperTheme
import ripper.ui.palette
import java.awt.Dimension
import java.io.File

/** Puts the parts of the app together. */
class AppContainer {
    private val commandLine = CommandLine()
    private val platform = Platform(commandLine)
    private val inspector = FfprobeInspector(commandLine, platform)
    private val settings = SettingsStore(platform.settingsFile, platform.defaultVideoFolder)

    fun createViewModel(fixedDrive: Drive?) =
        RipperViewModel(
            DiscRipper(commandLine, platform, PlaylistReader(), inspector),
            inspector,
            FileOrderMatcher(inspector),
            EpisodeFiles(),
            settings,
            platform,
            fixedDrive,
        )
}

/** Optional argument: a disc folder (BDMV) as the source instead of a drive. */
fun main(args: Array<String>) {
    FileKit.init(appId = "Folgen-Ripper")
    val container = AppContainer()
    val discFolder = args.firstOrNull()?.let { Drive("file:$it", File(it).name, "") }
    application {
        val viewModel = remember { container.createViewModel(discFolder) }
        val windowState = rememberWindowState(size = DpSize(1280.dp, 820.dp), position = WindowPosition(Alignment.Center))
        Window(viewModel::onCloseRequest, windowState, title = "Folgen-Ripper", icon = DiscIcon) {
            LaunchedEffect(Unit) {
                window.minimumSize = Dimension(1120, 700)
            }
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            RipperTheme(state.appearance) {
                val colors = palette
                LaunchedEffect(colors) { if (Os.current == Os.WINDOWS) colorTitleBar(window.windowHandle, colors) }
                ProvideLanguage(state.language) { RipperScreen(state, viewModel, ::pickFolder, ::exitApplication) }
            }
        }
    }
}

private suspend fun pickFolder(
    title: String,
    start: String,
): String? {
    val folder = generateSequence(File(start)) { it.parentFile }.firstOrNull(File::isDirectory)
    return FileKit.openDirectoryPicker(folder?.let(::PlatformFile), FileKitDialogSettings(title))?.file?.path
}

/** Title bar in the colour of the app (Windows 11; older versions ignore the call). */
private fun colorTitleBar(
    windowHandle: Long,
    palette: Palette,
) {
    fun set(
        attribute: Int,
        value: Int,
    ) {
        Function
            .getFunction(
                "dwmapi",
                "DwmSetWindowAttribute",
            ).invokeInt(arrayOf(Pointer(windowHandle), attribute, IntByReference(value), Int.SIZE_BYTES))
    }
    val _ =
        runCatching {
            set(DWMWA_USE_IMMERSIVE_DARK_MODE, if (palette.isDark) 1 else 0)
            set(DWMWA_CAPTION_COLOR, palette.ground.toColorRef())
        }
}

/** Windows expects 0x00BBGGRR. */
private fun Color.toColorRef(): Int {
    val argb = toArgb()
    return (argb and 0xFF shl 16) or (argb and 0xFF00) or (argb shr 16 and 0xFF)
}

private const val DWMWA_USE_IMMERSIVE_DARK_MODE = 20
private const val DWMWA_CAPTION_COLOR = 35

private object DiscIcon : Painter() {
    override val intrinsicSize = Size(64f, 64f)

    override fun DrawScope.onDraw() {
        val r = size.minDimension / 2
        drawCircle(DarkPalette.laser, r * 0.96f)
        drawCircle(DarkPalette.ground, r * 0.34f, Offset(size.width / 2, size.height / 2))
    }
}
