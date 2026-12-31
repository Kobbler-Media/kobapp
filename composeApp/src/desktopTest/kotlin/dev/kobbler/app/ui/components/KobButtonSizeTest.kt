package dev.kobbler.app.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class KobButtonSizeTest {

    @Test
    fun `every button of a size is one height, whatever is in it`() {
        val expected: Map<FormFactor, Map<KobButtonSize, Dp>> = mapOf(
            FormFactor.Phone to mapOf(KobButtonSize.Small to 36.dp, KobButtonSize.Default to 44.dp, KobButtonSize.Big to 44.dp),
            FormFactor.Desktop to mapOf(KobButtonSize.Small to 36.dp, KobButtonSize.Default to 44.dp, KobButtonSize.Big to 48.dp),
            FormFactor.TV to mapOf(KobButtonSize.Small to 36.dp, KobButtonSize.Default to 40.dp, KobButtonSize.Big to 44.dp),
        )
        for ((formFactor, sizes) in expected) for ((size, height) in sizes) runUiTest {
            setContent {
                KobappTheme(formFactor = formFactor) {
                    Row {
                        KobButton("Cancel", {}, Modifier.testTag("text"), size = size)
                        KobButton("Search now", {}, Modifier.testTag("icon"), KobButtonStyle.Primary, size, icon = Lucide.Search)
                        KobButton({}, Modifier.testTag("own"), KobButtonStyle.Danger, size) { Text("Remove") }
                        KobButton("Off", {}, Modifier.testTag("off"), KobButtonStyle.Bare, size, enabled = false)
                    }
                }
            }
            for (tag in listOf("text", "icon", "own", "off")) {
                val bounds = onNodeWithTag(tag).getUnclippedBoundsInRoot()
                assertEquals(height.value, (bounds.bottom - bounds.top).value, 0.6f, "$formFactor $size $tag")
            }
        }
    }
}
