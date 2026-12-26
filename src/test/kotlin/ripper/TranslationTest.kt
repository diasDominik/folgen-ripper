package ripper

import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Both languages must offer the same texts with the same arguments. */
class TranslationTest {
    private fun texts(folder: String): Map<String, String> {
        val document =
            DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(
                File("src/main/composeResources/$folder/strings.xml"),
            )

        fun elements(name: String) = document.getElementsByTagName(name).let { list -> List(list.length) { list.item(it) as Element } }
        return elements("string").associate { it.getAttribute("name") to it.textContent } +
            elements("item").associate {
                "${(it.parentNode as Element).getAttribute("name")}/${it.getAttribute("quantity")}" to
                    it.textContent
            }
    }

    private fun arguments(text: String) =
        Regex("""%\d+\$[sd]""")
            .findAll(text)
            .map { it.value }
            .sorted()
            .toList()

    @Test
    fun `German and English match`() {
        val english = texts("values")
        val german = texts("values-de")
        assertEquals(english.keys, german.keys)
        assertEquals(english.mapValues { arguments(it.value) }, german.mapValues { arguments(it.value) })
        assertTrue((english.values + german.values).none(String::isBlank))
    }

    @Test
    fun `every text is used`() {
        val code = File("src/main/kotlin").walk().filter { it.extension == "kt" }.joinToString("\n") { it.readText() }
        val unused =
            texts("values")
                .keys
                .map {
                    it.substringBefore('/')
                }.distinct()
                .filterNot { Regex("""Res\.(string|plurals)\.$it\b""").containsMatchIn(code) }
        assertEquals(emptyList(), unused)
    }
}
