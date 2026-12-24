package dev.kobbler.app.ui.player

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import dev.kobbler.app.data.SessionChapter
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ChapterStripTest {

    @Test
    fun `chapters that fit across a phone are all shown whole, near their button`() {
        for ((width, height) in listOf(640 to 360, 780 to 360, 915 to 412)) for (count in 1..3) {
            val state = sceneState(Scene.Film).apply { chapters = (0 until count).map { SessionChapter(it, "Part ${it + 1}", it * 900.0, (it + 1) * 900.0) } }
            StubServer(SceneRoutes).use { stub ->
                runUiTest(width = width, height = height) {
                    setContent { ScenePlayer(Scene.Film, state, stub.url, FormFactor.Phone) }
                    waitForIdle()
                    revealControls(FormFactor.Phone)
                    val button = onNodeWithContentDescription("Chapters").getUnclippedBoundsInRoot()
                    onNodeWithContentDescription("Chapters").performClick()
                    waitForIdle()
                    val cards = (1..count).map { onNode(hasClickAction() and hasText("Part $it")).getUnclippedBoundsInRoot() }
                    assertTrue(cards.all { it.left >= 0.dp && it.right <= width.dp && it.width >= 149.dp }, "${width}x$height, $count: $cards")
                    val nearest = cards.minOf { abs(((it.left + it.right) / 2 - (button.left + button.right) / 2).value) }
                    assertTrue(nearest <= 120f, "${width}x$height, $count: the nearest card is $nearest from the button")
                }
            }
        }
    }
}
