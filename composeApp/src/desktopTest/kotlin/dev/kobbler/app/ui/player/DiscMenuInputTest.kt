package dev.kobbler.app.ui.player

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.kobplayer.DiscMenu
import dev.kobbler.kobplayer.DiscStart
import kotlin.test.Test
import kotlin.test.assertEquals

/** Who gets the keys and the pointer while a disc plays with its own menus; the rules are DiscControls'. */
@OptIn(ExperimentalTestApi::class)
class DiscMenuInputTest {

    private val arrowsAndOk = listOf(Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight, Key.Enter)
    private val asDiscKeys = listOf("disc:Up", "disc:Down", "disc:Left", "disc:Right", "disc:Select")
    private val everywhere = listOf(FormFactor.TV, FormFactor.Desktop, FormFactor.Phone)

    private fun playing(formFactor: FormFactor, menu: DiscMenu, lengthMs: Long = 3_240_000, film: Boolean = false, onBack: () -> Unit = {}, check: ComposeUiTest.(FakePlayer) -> Unit) =
        StubServer(SceneRoutes).use { stub ->
            runUiTest(width = 960, height = 600) {
                val player = scenePlayer(Scene.Film).apply {
                    discMenu.value = menu
                    durationMs.value = lengthMs
                    videoSize.value = 1920 to 1080
                }
                val state = sceneState(Scene.Film).apply {
                    discStart = DiscStart.Menus
                    discPlaysFilm = film
                    skipSegments = emptyList()
                }
                setContent { ScenePlayer(Scene.Film, state, stub.url, formFactor, player, onBack = onBack) }
                mainClock.advanceTimeBy(6_000)
                waitForIdle()
                player.calls.clear()
                check(player)
            }
        }

    private fun ComposeUiTest.press(keys: List<Key>) {
        onRoot().performKeyInput { keys.forEach { pressKey(it) } }
        waitForIdle()
    }

    private fun FakePlayer.discCalls() = calls.filter { it.startsWith("disc:") || it.startsWith("seek") || it == "pause" }

    @Test
    fun `arrows and OK go to a menu on screen`() = everywhere.forEach { formFactor ->
        playing(formFactor, DiscMenu.Showing) { player ->
            press(arrowsAndOk)
            assertEquals(asDiscKeys, player.discCalls(), "$formFactor")
        }
    }

    @Test
    fun `a disc with nothing to seek in has them too`() = everywhere.forEach { formFactor ->
        playing(formFactor, DiscMenu.Hidden, lengthMs = 0) { player ->
            press(arrowsAndOk)
            assertEquals(asDiscKeys, player.discCalls(), "$formFactor")
        }
    }

    @Test
    fun `over the film the arrows seek, and the menus are a key or a button away`() = everywhere.forEach { formFactor ->
        playing(formFactor, DiscMenu.Hidden) { player ->
            press(listOf(Key.DirectionRight))
            assertEquals(1, player.calls.count { it.startsWith("seek") }, "$formFactor ${player.calls}")
            player.calls.clear()
            press(listOf(Key.D, Key.T))
            assertEquals(listOf("disc:PopupMenu", "disc:TopMenu"), player.discCalls(), "$formFactor")
            player.calls.clear()
            press(listOf(Key.DirectionRight))
            onNodeWithContentDescription("Pop-up menu").performClick()
            waitForIdle()
            assertEquals(listOf("disc:PopupMenu"), player.calls.filter { it.startsWith("disc:") }, "$formFactor")
        }
    }

    @Test
    fun `the player's controls come up over a menu when asked and take the keys`() = playing(FormFactor.TV, DiscMenu.Showing) { player ->
        press(listOf(Key.K))
        onNodeWithContentDescription("Top menu").assertIsDisplayed()
        player.calls.clear()
        press(listOf(Key.DirectionLeft))
        assertEquals(emptyList(), player.discCalls())
    }

    // Android 16 sends one press both as a key and as a back gesture.
    @Test
    fun `one back press that arrives twice closes a popup and no more`() = listOf(false, true).forEach { closesFirst ->
        var left = 0
        playing(FormFactor.TV, DiscMenu.Showing, film = true, onBack = { left++ }) { player ->
            press(listOf(Key.Escape))
            if (closesFirst) player.discMenu.value = DiscMenu.Hidden
            press(listOf(Key.Escape))
            assertEquals(listOf("disc:PopupMenu"), player.discCalls())
            assertEquals(0, left)
            mainClock.advanceTimeBy(2_000)
            press(listOf(Key.Escape))
            assertEquals(if (closesFirst) 1 else 0, left)
        }
    }

    @Test
    fun `back closes a popup over the film`() = playing(FormFactor.TV, DiscMenu.Showing, film = true) { player ->
        press(listOf(Key.Escape))
        assertEquals(listOf("disc:PopupMenu"), player.discCalls())
    }

    // 960 by 600 letterboxes 16:9 to 540 lines, 30 down.
    @Test
    fun `a tap reaches the menu where the picture was touched`() = playing(FormFactor.Phone, DiscMenu.Showing) { player ->
        onRoot().performTouchInput { click(Offset(240f, 300f)) }
        waitForIdle()
        assertEquals(listOf("point:0.25,0.50:press"), player.calls.filter { it.startsWith("point") })
        onNodeWithContentDescription("Back").assertIsDisplayed()
        player.calls.clear()
        onRoot().performTouchInput { click(Offset(480f, 590f)) }
        waitForIdle()
        assertEquals(emptyList(), player.calls.filter { it.startsWith("point") }, "a tap on the black bar")
    }

    @Test
    fun `the mouse moves the highlight and a click selects`() = playing(FormFactor.Desktop, DiscMenu.Showing) { player ->
        onRoot().performMouseInput { moveTo(Offset(480f, 300f)) }
        waitForIdle()
        assertEquals("point:0.50,0.50", player.calls.last { it.startsWith("point") })
        onRoot().performMouseInput { click(Offset(720f, 165f)) }
        waitForIdle()
        assertEquals("point:0.75,0.25:press", player.calls.last { it.startsWith("point") })
        assertEquals(emptyList(), player.discCalls())
    }

    @Test
    fun `a tap over the film is the player's`() = playing(FormFactor.Phone, DiscMenu.Hidden) { player ->
        onAllNodesWithContentDescription("Top menu").assertCountEquals(0)
        onRoot().performTouchInput { click(Offset(480f, 300f)) }
        mainClock.advanceTimeBy(500)
        waitForIdle()
        onNodeWithContentDescription("Top menu").assertIsDisplayed()
        assertEquals(emptyList(), player.calls.filter { it.startsWith("point") })
    }
}
