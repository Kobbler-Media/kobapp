package dev.kobbler.app.ui.components

import dev.kobbler.app.runUiTest
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.test.ExperimentalTestApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class CardTitleSizeTest {

    @Test
    fun `continue cards title a step above the posters beside them`() {
        for (formFactor in listOf(FormFactor.Phone, FormFactor.Desktop, FormFactor.TV)) {
            runUiTest(width = 1200, height = 800) {
                setContent {
                    KobappTheme(formFactor = formFactor) {
                        Row {
                            WideCard(title = "Wide", subtitle = "Wide sub", imageUrl = "", progress = 0.4f)
                            PosterCard(title = "Poster", imageUrl = "", subtitle = "Poster sub")
                        }
                    }
                }
                assertTrue(fontSize("Wide").value - fontSize("Poster").value in 0f..3f, "title on $formFactor")
                assertTrue(fontSize("Wide sub").value - fontSize("Poster sub").value in 0f..3f, "subtitle on $formFactor")
            }
        }
    }
}
