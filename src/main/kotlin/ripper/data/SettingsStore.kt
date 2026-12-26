package ripper.data

import ripper.domain.Appearance
import ripper.domain.FileNamePattern
import ripper.domain.Language
import java.nio.file.Path
import java.util.Properties
import kotlin.io.path.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.reader
import kotlin.io.path.writer

data class Settings(
    val baseFolder: Path,
    val pattern: String = FileNamePattern.DEFAULT,
    val minMinutes: Int = 10,
    /** null follows the system. */
    val language: Language? = null,
    val appearance: Appearance = Appearance.SYSTEM,
)

/** Remembers entries between starts. Convenience only, so failures have no consequences. */
class SettingsStore(
    private val file: Path,
    private val defaultFolder: Path,
) {
    fun load(): Settings {
        val values = Properties()
        val _ = runCatching { file.reader().use(values::load) }
        val defaults = Settings(defaultFolder)
        return Settings(
            baseFolder = values.getProperty("baseFolder")?.let { runCatching { Path(it) }.getOrNull() } ?: defaults.baseFolder,
            pattern = values.getProperty("pattern") ?: defaults.pattern,
            minMinutes = values.getProperty("minMinutes")?.toIntOrNull() ?: defaults.minMinutes,
            language = Language.fromTag(values.getProperty("language")),
            appearance = Appearance.entries.find { it.name == values.getProperty("appearance") } ?: defaults.appearance,
        )
    }

    fun update(change: (Settings) -> Settings) {
        val settings = change(load())
        val values = Properties()
        values["baseFolder"] = "${settings.baseFolder}"
        values["pattern"] = settings.pattern
        values["minMinutes"] = "${settings.minMinutes}"
        settings.language?.let { values["language"] = it.tag }
        values["appearance"] = settings.appearance.name
        val _ =
            runCatching {
                file.parent.createDirectories()
                file.writer().use { values.store(it, null) }
            }
    }
}
