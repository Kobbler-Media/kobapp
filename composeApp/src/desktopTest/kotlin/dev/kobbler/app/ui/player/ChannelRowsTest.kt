package dev.kobbler.app.ui.player

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.dashboard.livetv.GuideShow
import dev.kobbler.app.ui.dashboard.livetv.guideCells
import dev.kobbler.app.ui.dashboard.livetv.localHhMm
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalTestApi::class)
class ChannelRowsTest {

    private val now = Clock.System.now()
    private val long = "Mission: Impossible, The Final Reckoning"
    private val next = GuideShow("n", "Saint-Pierre", now + 51.minutes, now + 111.minutes)
    private val column = (18..22).map { n ->
        PlayerChannel("c$n", "Channel $n", "$n", null, guideCells(listOf(GuideShow("s$n", if (n % 2 == 0) long else "A (Very) Musical Christmas Evening", now - 20.minutes, now + 51.minutes, imageUrl = "/art.jpg"), next.copy(id = "n$n"))))
    }

    @AfterTest
    fun forget() = DataCache.clear()

    private fun watching(formFactor: FormFactor, width: Int, height: Int, tweak: GlobalPlayerState.() -> Unit = {}, test: ComposeUiTest.(GlobalPlayerState) -> Unit) {
        DataCache.clear()
        val state = sceneState(Scene.Tuner)
        DataCache.put("livetv-rail", column)
        state.live.tuned(column[0])
        state.live.tuned(column[2])
        state.tweak()
        StubServer(SceneRoutes).use { stub ->
            runUiTest(width = width, height = height) {
                setContent { ScenePlayer(Scene.Tuner, state, stub.url, formFactor) }
                waitForIdle()
                test(state)
            }
        }
    }

    private fun ComposeUiTest.count(text: String, substring: Boolean = false) = onAllNodesWithText(text, substring = substring, useUnmergedTree = true).fetchSemanticsNodes().size

    private fun ComposeUiTest.lines(text: String): List<TextLayoutResult> = onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().flatMap { node ->
        buildList { node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(this) }
    }

    @Test
    fun `a phone's list gives a title two lines and says watching beside the time left`() {
        for ((width, height) in listOf(640 to 360, 780 to 360, 915 to 412)) watching(FormFactor.Phone, width, height) {
            revealControls(FormFactor.Phone)
            onNodeWithContentDescription("Channels").performClick()
            mainClock.advanceTimeBy(500)
            waitForIdle()
            val title = lines("A (Very) Musical Christmas Evening")
            assertTrue(title.isNotEmpty() && title.all { it.lineCount == 2 }, "$width: ${title.map { it.lineCount }}")
            assertEquals(0, count("WATCHING"))
            val timing = lines("Watching, 51 min left").single { it.layoutInput.text.spanStyles.isNotEmpty() }
            assertFalse(timing.isLineEllipsized(0), "$width: the time left is cut off")
        }
    }

    @Test
    fun `the close button keeps its place and covers no channel's name`() {
        for ((width, height) in listOf(640 to 360, 780 to 360, 891 to 412, 915 to 412)) watching(FormFactor.Phone, width, height) {
            DataCache.put("livetv-rail", column.map { PlayerChannel(it.id, "TNT SPORT 2 FHD", null, null, it.cells) })
            revealControls(FormFactor.Phone)
            onNodeWithContentDescription("Channels").performClick()
            mainClock.advanceTimeBy(500)
            waitForIdle()
            val close = onNodeWithContentDescription("Close channels").getUnclippedBoundsInRoot()
            assertEquals((width.dp - sidePanelWidth(FormFactor.Phone, width.dp)).value, close.left.value, 0.5f)
            val names = onAllNodesWithText("TNT SPORT 2 FHD", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot.left }.filter { it >= close.left.value }
            assertTrue(names.isNotEmpty() && names.all { it >= close.right.value + 3f }, "${width}x$height: names from ${names.minOrNull()}, the button to ${close.right}")
        }
    }

    @Test
    fun `the channel about to be tuned says what comes next, and the ones beside it don't`() {
        for (formFactor in listOf(FormFactor.TV, FormFactor.Desktop)) watching(formFactor, 960, 540) {
            mainClock.advanceTimeBy(5_500)
            waitForIdle()
            mainClock.autoAdvance = false
            onRoot().performKeyInput { pressKey(Key.DirectionUp) }
            mainClock.advanceTimeBy(100)
            waitForIdle()
            assertEquals(1, count("Next ${next.start.localHhMm()} Saint-Pierre"), formFactor.name)
            assertFalse(lines("Next ${next.start.localHhMm()} Saint-Pierre").single().didOverflowHeight)
            assertFalse(lines("A (Very) Musical Christmas Evening").first().didOverflowHeight)
        }
    }

    @Test
    fun `a channel on its way in is named once, as the one being changed to`() {
        for (formFactor in FormFactor.entries) watching(formFactor, 960, 540, tweak = { isStarting = true; live.tuned(column[1]) }) { state ->
            assertEquals(1, count("Changing to"), formFactor.name)
            assertEquals(1, count("A (Very) Musical Christmas Evening"), formFactor.name)
            runOnIdle { state.isStarting = false }
            waitForIdle()
            assertEquals(0, count("Changing to"), formFactor.name)
        }
    }
}
