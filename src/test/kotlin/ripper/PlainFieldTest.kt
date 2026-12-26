package ripper

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import ripper.ui.PlainField
import ripper.ui.RipperTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PlainFieldTest {
    @Test fun `only typing is reported and outside changes are shown`() =
        runComposeUiTest {
            var value by mutableStateOf("alt")
            val reported = mutableListOf<String>()
            var focusLost = 0
            setContent {
                RipperTheme {
                    Column {
                        PlainField(value, {
                            reported += it
                            value = it
                        }, "Feld", onFocusLost = { focusLost++ })
                        PlainField("", {}, "Anderes")
                    }
                }
            }
            value = "Vorschlag"
            onNodeWithContentDescription("Feld").assertTextEquals("Vorschlag")
            assertEquals(emptyList(), reported)

            onNodeWithContentDescription("Feld").performClick()
            onNodeWithContentDescription("Feld").performTextInput("X")
            waitForIdle()
            assertEquals(value, reported.last())
            assertEquals("Vorschlag".length + 1, value.length)
            val typed = value

            onNodeWithContentDescription("Anderes").performClick()
            waitForIdle()
            assertEquals(1, focusLost)
            onNodeWithContentDescription("Feld").assertTextEquals(typed)

            value = "Neu"
            onNodeWithContentDescription("Feld").assertTextEquals("Neu")
            assertEquals(listOf(typed), reported)
        }
}
