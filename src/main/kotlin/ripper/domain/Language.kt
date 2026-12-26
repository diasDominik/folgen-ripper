package ripper.domain

import java.util.Locale

/** Languages of the user interface, each named in its own language. */
enum class Language(
    val tag: String,
    val nativeName: String,
) {
    GERMAN("de", "Deutsch"),
    ENGLISH("en", "English"),
    ;

    companion object {
        /** Read once at startup, because switching the language changes the default locale. */
        val system: Language = fromTag(Locale.getDefault().language) ?: ENGLISH

        fun fromTag(tag: String?): Language? = entries.find { it.tag == tag }
    }
}
