package dev.kobbler.app.ui.player

import androidx.compose.ui.test.ComposeUiTest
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
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ChapterStripTest {

    private val phones = listOf(640 to 360, 780 to 360, 915 to 412)

    private fun opened(size: Pair<Int, Int>, count: Int, atMs: Long, check: ComposeUiTest.(where: String) -> Unit) {
        val state = sceneState(Scene.Film).apply { chapters = (0 until count).map { SessionChapter(it, "Part ${it + 1}", it * 200.0, (it + 1) * 200.0) } }
        StubServer(SceneRoutes).use { stub ->
            runUiTest(width = size.first, height = size.second) {
                val player = scenePlayer(Scene.Film).apply { currentMs.value = atMs }
                setContent { ScenePlayer(Scene.Film, state, stub.url, FormFactor.Phone, player) }
                waitForIdle()
                revealControls(FormFactor.Phone)
                onNodeWithContentDescription("Chapters").performClick()
                waitForIdle()
                check("$size, $count chapters at $atMs")
            }
        }
    }

    private fun ComposeUiTest.card(number: Int) = onNode(hasClickAction() and hasText("Part $number")).getUnclippedBoundsInRoot()

    @Test
    fun `at the start the chapters run from the left edge across the screen`() {
        for (size in phones) for (count in listOf(1, 3, 12)) opened(size, count, atMs = 0) { where ->
            val shown = minOf(count, size.first / 170)
            val cards = (1..shown).map { card(it) }
            assertTrue(cards.first().left in 0.dp..30.dp, "$where: $cards")
            assertTrue(cards.all { it.right <= size.first.dp && it.width >= 149.dp }, "$where: $cards")
        }
    }

    @Test
    fun `further in the playing chapter is on screen, with no gap beside the last`() {
        for (size in phones) for (playing in listOf(6, 12)) opened(size, 12, atMs = (playing - 1) * 200_000L + 1_000) { where ->
            val card = card(playing)
            assertTrue(card.left >= 0.dp && card.right <= size.first.dp, "$where: $card")
            if (playing == 12) assertTrue(card.right >= (size.first - 30).dp, "$where: $card")
        }
    }
}
